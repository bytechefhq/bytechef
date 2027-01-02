import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {EVERYONE_TEXT, toAppAgent} from '@/pages/automation/apps/tests/appAgentFixtures';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {
    act,
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppNeedsEditor from '../AppNeedsEditor';

const SHOWN_SHA256 = 'a'.repeat(64);

const emptyNeeds = {agents: [], apiCollections: [], connections: [], tables: [], workflows: []};

const hoisted = vi.hoisted(() => ({
    acceptedNeeds: null as Record<string, unknown> | null,
    agentsFailing: false,
    aiAgents: [] as Record<string, unknown>[],
    appAgents: [] as AppAgentType[],
    draftNeeds: undefined as Record<string, unknown> | undefined,
    missingNeeds: [] as string[],
    needsAccepted: true,
    needsWithSchemasSha256: '',
    proposal: null as {proposedBy: string; proposedDate: string} | null,
    unsavedAgents: [] as AppAgentType[],
    workspaceAgents: [] as Record<string, unknown>[],
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAiAgentsQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options.enabled === false ? undefined : {aiAgents: hoisted.aiAgents},
    })),
    useAppAgentsQuery: vi.fn(({agents}: {agents?: unknown[]}, options: {enabled?: boolean}) => {
        if (options.enabled === false || hoisted.agentsFailing) {
            return {data: undefined, isError: hoisted.agentsFailing};
        }

        return {data: {appAgents: agents ? hoisted.unsavedAgents : hoisted.appAgents}, isError: false};
    }),
    useAppComponentOperationsQuery: vi.fn(() => ({
        data: {appComponentOperations: {actionNames: ['sendMessage', 'listChannels'], toolNames: []}},
    })),
    useAppDraftQuery: vi.fn(() => ({
        data: {
            appDraft: {
                acceptedNeeds: hoisted.acceptedNeeds,
                appId: '5',
                needs: hoisted.draftNeeds,
                needsAccepted: hoisted.needsAccepted,
                needsWithSchemasSha256: hoisted.needsWithSchemasSha256,
                proposal: hoisted.proposal,
            },
        },
        error: null,
        isLoading: false,
    })),
    useAppPreviewQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options.enabled === false ? undefined : {appPreview: {missingNeeds: hoisted.missingNeeds}},
    })),
    useDataTablesQuery: vi.fn(() => ({
        data: {
            dataTables: [
                {
                    baseName: 'requests',
                    columns: [
                        {id: '1', link: null, name: 'title', type: 'STRING'},
                        {id: '2', link: null, name: 'owner_id', type: 'NUMBER'},
                    ],
                    id: '40',
                },
                {
                    baseName: 'archive',
                    columns: [{id: '3', link: null, name: 'owner_id', type: 'NUMBER'}],
                    id: '41',
                },
                {
                    baseName: 'customers',
                    columns: [
                        {id: '4', link: null, name: 'code', type: 'STRING'},
                        {id: '5', link: null, name: 'name', type: 'STRING'},
                        {id: '6', link: null, name: 'size', type: 'INTEGER'},
                    ],
                    id: '42',
                },
                {
                    baseName: 'counters',
                    columns: [{id: '7', link: null, name: 'total', type: 'INTEGER'}],
                    id: '43',
                },
                {
                    baseName: 'orders',
                    columns: [
                        {id: '8', link: null, name: 'title', type: 'STRING'},
                        {
                            id: '9',
                            link: {
                                displayColumnName: 'name',
                                onDelete: 'RESTRICT',
                                targetDataTableId: '42',
                                targetDataTableName: 'customers',
                            },
                            name: 'customer',
                            type: 'LINK',
                        },
                        {
                            id: '10',
                            link: {
                                displayColumnName: null,
                                onDelete: 'RESTRICT',
                                targetDataTableId: '43',
                                targetDataTableName: 'counters',
                            },
                            name: 'counter',
                            type: 'LINK',
                        },
                    ],
                    id: '44',
                },
                {
                    baseName: 'people',
                    columns: [
                        {id: '11', link: null, name: 'name', type: 'STRING'},
                        {id: '12', link: null, name: 'photo', type: 'FILE'},
                        {id: '13', link: null, name: 'contract', type: 'FILE'},
                    ],
                    id: '45',
                },
            ],
        },
    })),
    useDiscardAppNeedsProposalMutation: vi.fn(),
    useUpdateAppNeedsMutation: vi.fn(),
    useWorkspaceAppAgentsQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options.enabled === false ? undefined : {workspaceAppAgents: hoisted.workspaceAgents},
        isLoading: false,
    })),
}));

vi.mock('@/shared/queries/automation/projects.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projects.queries')),
    useGetWorkspaceProjectsQuery: vi.fn(() => ({
        data: [
            {id: 3, name: 'Billing', projectWorkflowIds: [31], uuid: 'project-3'},
            {id: 4, name: 'Shared', projectWorkflowIds: [41], uuid: 'project-4'},
        ],
    })),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectWorkflows.queries')),
    useGetWorkspaceWorkflowsQuery: vi.fn(() => ({
        data: [
            {label: 'Approve invoice', projectWorkflowId: 31, workflowUuid: 'workflow-31'},
            {label: 'Notify finance', projectWorkflowId: 41, workflowUuid: 'workflow-41'},
        ],
    })),
}));

vi.mock('@/shared/queries/automation/connections.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/connections.queries')),
    useGetWorkspaceConnectionsQuery: vi.fn(() => ({
        data: [{componentName: 'slack', connectionVersion: 1, id: 70, name: 'Team Slack'}],
    })),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: vi.fn(() => ({data: [{name: 'slack', title: 'Slack', version: 2}]})),
}));

const {
    useAiAgentsQuery,
    useAppAgentsQuery,
    useAppComponentOperationsQuery,
    useDiscardAppNeedsProposalMutation,
    useUpdateAppNeedsMutation,
    useWorkspaceAppAgentsQuery,
} = await import('@/shared/middleware/graphql');

const discardProposalMutation = stubMutation(vi.mocked(useDiscardAppNeedsProposalMutation));

const updateNeedsMutation = stubMutation(vi.mocked(useUpdateAppNeedsMutation));

const byteChefApp = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

const standaloneApp = {id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never;

const supportAgent = {
    label: 'Support agent',
    projectId: '4',
    projectName: 'Shared',
    projectUuid: 'project-4',
    workflowUuid: 'agent-41',
};

const billingAgent = {
    label: 'Dunning agent',
    projectId: '3',
    projectName: 'Billing',
    projectUuid: 'project-3',
    workflowUuid: 'agent-31',
};

const chooseOption = async (comboboxName: string, optionText: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByRole('option', {name: optionText}));
};

describe('AppNeedsEditor', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        hoisted.agentsFailing = false;
        hoisted.aiAgents = [];
        hoisted.appAgents = [];
        hoisted.draftNeeds = emptyNeeds;
        hoisted.missingNeeds = [];
        hoisted.needsAccepted = true;
        hoisted.needsWithSchemasSha256 = SHOWN_SHA256;
        hoisted.proposal = null;
        hoisted.unsavedAgents = [];
        hoisted.workspaceAgents = [supportAgent, billingAgent];
    });

    describe('with agents', () => {
        const chatText = 'The app shows the chat with its own code. The README of @bytechef/app explains how.';

        const savedAgent = {key: 'support', label: 'Support agent', projectUuid: 'project-4', workflowUuid: 'agent-41'};

        it.each([
            ['an app that ByteChef runs, without a word about chats', byteChefApp, 0],
            ['a standalone app, with a word about its chat', standaloneApp, 1],
        ])('adds an agent to %s, and saves it', async (_label, app, chatTextCount) => {
            render(<AppNeedsEditor app={app} />);

            expect(screen.queryByText(chatText)).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'support');
            await userEvent.click(screen.getByRole('combobox', {name: 'Agent'}));

            expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
                'Billing / Dunning agent',
                'Shared / Support agent',
            ]);

            await userEvent.click(screen.getByRole('option', {name: 'Shared / Support agent'}));

            expect(screen.queryAllByText(chatText)).toHaveLength(chatTextCount);
            expect(
                within(screen.getByRole('region', {name: 'What saving accepts'})).getByText('Shared / Support agent')
            ).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                expectedNeedsSha256: SHOWN_SHA256,
                needs: {
                    ...emptyNeeds,
                    agents: [{key: 'support', projectUuid: 'project-4', workflowUuid: 'agent-41'}],
                },
            });
        });

        it('tells agents with the same name apart by their last change', async () => {
            const firstDate = new Date('2026-09-22T07:58:07Z');
            const secondDate = new Date('2026-09-23T09:10:11Z');

            hoisted.workspaceAgents = [supportAgent, {...supportAgent, workflowUuid: 'agent-42'}, billingAgent];
            hoisted.aiAgents = [
                {lastModifiedDate: firstDate.toISOString(), projectWorkflowUuid: 'agent-41'},
                {lastModifiedDate: secondDate.toISOString(), projectWorkflowUuid: 'agent-42'},
                {lastModifiedDate: secondDate.toISOString(), projectWorkflowUuid: 'agent-31'},
            ];

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));
            await userEvent.click(screen.getByRole('combobox', {name: 'Agent'}));

            const toModified = (date: Date) => `modified at ${date.toLocaleDateString()} ${date.toLocaleTimeString()}`;

            expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
                'Billing / Dunning agent',
                `Shared / Support agent (${toModified(firstDate)})`,
                `Shared / Support agent (${toModified(secondDate)})`,
            ]);
        });

        it('asks for the last changes only when names collide', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));
            await userEvent.click(screen.getByRole('combobox', {name: 'Agent'}));

            expect(useAiAgentsQuery).not.toHaveBeenCalledWith(expect.anything(), {enabled: true});
        });

        it('shows what a saved agent can do and removes it', async () => {
            hoisted.appAgents = [toAppAgent()];
            hoisted.draftNeeds = {...emptyNeeds, agents: [savedAgent]};

            render(<AppNeedsEditor app={byteChefApp} />);

            const agents = screen.getByRole('region', {name: 'Agent'});

            expect(within(agents).getByRole('combobox', {name: 'Agent'})).toHaveTextContent('Shared / Support agent');
            expect(within(agents).getByText('Slack: Send message')).toBeInTheDocument();
            expect(within(agents).getByText(EVERYONE_TEXT)).toBeInTheDocument();

            await userEvent.click(within(agents).getByRole('button', {name: 'Remove need'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                expectedNeedsSha256: SHOWN_SHA256,
                needs: emptyNeeds,
            });
        });

        it('names a saved agent that the person can no longer choose', () => {
            hoisted.draftNeeds = {...emptyNeeds, agents: [savedAgent]};
            hoisted.workspaceAgents = [billingAgent];

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('combobox', {name: 'Agent'})).toHaveTextContent('Shared / Support agent');
        });

        it('names an agent of a project that the person cannot see without the project', () => {
            hoisted.draftNeeds = {...emptyNeeds, agents: [{...savedAgent, projectUuid: 'project-9'}]};

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('combobox', {name: 'Agent'})).toHaveTextContent(/^Support agent$/);
        });

        it('names an agent that an older app calls as a workflow', () => {
            hoisted.appAgents = [toAppAgent({key: 'ask', usedAsWorkflow: true})];
            hoisted.draftNeeds = {
                ...emptyNeeds,
                workflows: [{key: 'ask', projectUuid: 'project-4', workflowUuid: 'agent-41'}],
            };

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('combobox', {name: 'Workflow'})).toHaveTextContent('Shared / Support agent');
        });

        it('shows what a newly chosen agent can do before it is saved', async () => {
            hoisted.unsavedAgents = [toAppAgent({key: 'agent-41'})];

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));

            expect(screen.queryByText('Slack: Send message')).not.toBeInTheDocument();

            await chooseOption('Agent', 'Shared / Support agent');

            expect(screen.getByText('Slack: Send message')).toBeInTheDocument();
            expect(useAppAgentsQuery).toHaveBeenLastCalledWith(
                {agents: [{key: 'agent-41', projectUuid: 'project-4', workflowUuid: 'agent-41'}], appId: '5'},
                {enabled: true}
            );
        });

        it('says that it could not load what the agent can do', () => {
            hoisted.agentsFailing = true;
            hoisted.draftNeeds = {...emptyNeeds, agents: [savedAgent]};

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByText('What this agent can do could not be loaded.')).toBeInTheDocument();
        });

        it('moves the focus to an added entry and, after saving, to a sentence about it', async () => {
            const scrollIntoView = vi.spyOn(Element.prototype, 'scrollIntoView');

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));

            expect(screen.getByRole('textbox', {name: 'Key'})).toHaveFocus();

            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'support');
            await chooseOption('Agent', 'Shared / Support agent');
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            act(() => updateNeedsMutation.triggerOnSuccess(undefined, {appId: '5', needs: emptyNeeds}));

            expect(screen.getByText('The needs are saved and accepted.')).toHaveFocus();
            expect(scrollIntoView.mock.contexts).toContain(screen.getByText('The needs are saved and accepted.'));
        });

        it.each(['Add agent', 'Add workflow'])('lists no change for an empty entry of %s', async (buttonName) => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: buttonName}));

            const changes = within(screen.getByRole('region', {name: 'What saving accepts'}));

            expect(changes.queryByText('Added')).not.toBeInTheDocument();

            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'support');

            expect(changes.getByText('Added')).toBeInTheDocument();
        });

        it('shows what an agent can do that the app calls as a workflow', () => {
            hoisted.appAgents = [toAppAgent({key: 'ask', usedAsWorkflow: true})];
            hoisted.draftNeeds = {
                ...emptyNeeds,
                workflows: [
                    {
                        inputSchema: null,
                        key: 'ask',
                        outputSchema: null,
                        projectUuid: 'project-4',
                        workflowUuid: 'agent-41',
                    },
                ],
            };

            render(<AppNeedsEditor app={standaloneApp} />);

            const workflows = screen.getByRole('region', {name: 'Workflow'});

            expect(within(workflows).getByText('Slack: Send message')).toBeInTheDocument();
            expect(screen.queryByText(chatText)).not.toBeInTheDocument();
        });

        it('says that there is no agent to add, and asks for the agents only then', async () => {
            hoisted.workspaceAgents = [];

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add agent'}));

            expect(useWorkspaceAppAgentsQuery).not.toHaveBeenCalledWith(expect.anything(), {enabled: true});

            await userEvent.click(screen.getByRole('combobox', {name: 'Agent'}));

            expect(useWorkspaceAppAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '7'}, {enabled: true});
            expect(
                screen.getByText('There is no agent you can use. Create one under Agents first.')
            ).toBeInTheDocument();
        });
    });

    it('offers workflows and data tables to every app, and connections and API collections to a standalone app only', () => {
        const {unmount} = render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByRole('button', {name: 'Add data table'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add workflow'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add connection'})).not.toBeInTheDocument();

        unmount();

        render(<AppNeedsEditor app={standaloneApp} />);

        expect(screen.getByRole('button', {name: 'Add data table'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add connection'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add API collection'})).toBeInTheDocument();
    });

    it('fills a data table need from the table picker and saves it', async () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
        await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'requests');
        await chooseOption('Data table', 'requests');
        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'Writable title'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
            appId: '5',
            expectedNeedsSha256: SHOWN_SHA256,
            needs: {
                agents: [],
                apiCollections: [],
                connections: [],
                tables: [
                    {
                        columns: [
                            {name: 'title', type: 'STRING'},
                            {name: 'owner_id', type: 'NUMBER'},
                        ],
                        key: 'requests',
                        links: [],
                        operations: ['READ'],
                        ownerColumn: null,
                        serverSetValues: [],
                        tableName: 'requests',
                        writableColumns: ['title'],
                    },
                ],
                workflows: [],
            },
        });
    });

    it('says under a table of a standalone app who reaches its rows, as the need changes', async () => {
        render(<AppNeedsEditor app={standaloneApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
        await chooseOption('Data table', 'requests');

        const tableSection = within(screen.getByRole('region', {name: 'Data table'}));

        expect(tableSection.queryByRole('list', {name: 'Who reaches the rows'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'Delete'}));

        const sentence = 'Whoever the app lets in can see and delete these rows.';

        expect(tableSection.getByText(sentence).parentElement).toHaveClass('text-content-warning-primary');
        expect(
            within(screen.getByRole('region', {name: 'What saving accepts'})).getByText(sentence)
        ).toBeInTheDocument();
        expect(
            tableSection
                .getByText(sentence)
                .compareDocumentPosition(screen.getByRole('button', {name: 'Save and accept needs'}))
        ).toBe(Node.DOCUMENT_POSITION_FOLLOWING);

        await chooseOption('Owner column', 'owner_id');

        expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();
        expect(screen.queryByText(/needs sign-in/)).not.toBeInTheDocument();
    });

    it('says nothing about visitors under a table of an app ByteChef runs', async () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
        await chooseOption('Data table', 'requests');
        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));

        expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();
    });

    it('fills a workflow need from the workflows of the workspace, this project or another', async () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add workflow'}));
        await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'notify');
        await chooseOption('Workflow', 'Shared / Notify finance');
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                needs: expect.objectContaining({
                    workflows: [
                        {
                            inputSchema: null,
                            key: 'notify',
                            outputSchema: null,
                            projectUuid: 'project-4',
                            workflowUuid: 'workflow-41',
                        },
                    ],
                }),
            })
        );
    });

    it('drops the schemas of the old workflow when another workflow is chosen', async () => {
        hoisted.draftNeeds = {
            ...emptyNeeds,
            workflows: [
                {
                    inputSchema: {properties: {invoice: {type: 'string'}}, type: 'object'},
                    key: 'approve',
                    outputSchema: {type: 'object'},
                    projectUuid: 'project-3',
                    workflowUuid: 'workflow-31',
                },
            ],
        };

        render(<AppNeedsEditor app={byteChefApp} />);

        await chooseOption('Workflow', 'Shared / Notify finance');
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                needs: expect.objectContaining({
                    workflows: [
                        {
                            inputSchema: null,
                            key: 'approve',
                            outputSchema: null,
                            projectUuid: 'project-4',
                            workflowUuid: 'workflow-41',
                        },
                    ],
                }),
            })
        );
    });

    it('fills a connection need from the connection picker with the operations of its component', async () => {
        render(<AppNeedsEditor app={standaloneApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add connection'}));
        await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'slack');
        await chooseOption('Connection', 'Team Slack (slack)');

        expect(vi.mocked(useAppComponentOperationsQuery)).toHaveBeenLastCalledWith(
            {componentName: 'slack', componentVersion: 2},
            {enabled: true}
        );

        await userEvent.click(screen.getByRole('checkbox', {name: 'Action sendMessage'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                needs: expect.objectContaining({
                    connections: [
                        {
                            actionNames: ['sendMessage'],
                            componentName: 'slack',
                            connectionVersion: 1,
                            key: 'slack',
                            proxyAllowedMethods: [],
                            proxyEnabled: false,
                            toolNames: [],
                        },
                    ],
                }),
            })
        );
    });

    it('refuses what the server refuses and sends nothing', async () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
        await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'Requests');
        await chooseOption('Data table', 'requests');
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        const errors = screen.getByRole('alert');

        expect(errors).toHaveTextContent(/key 'Requests' must start with a lowercase letter/);
        expect(errors).toHaveTextContent("'Requests' needs at least one operation.");
        expect(updateNeedsMutation.mutate).not.toHaveBeenCalled();
    });

    it('says that saving accepts the needs and lists what saving changes against the accepted needs', async () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByText(/Saving accepts the needs/)).toBeInTheDocument();
        expect(screen.queryByRole('region', {name: 'What saving accepts'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Add workflow'}));
        await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'notify');
        await chooseOption('Workflow', 'Shared / Notify finance');

        const review = screen.getByRole('region', {name: 'What saving accepts'});

        expect(within(review).getByText('notify')).toBeInTheDocument();
        expect(within(review).getByText('Added')).toBeInTheDocument();
        expect(within(review).getByText('Shared / Notify finance')).toBeInTheDocument();
    });

    it('accepts unchanged needs that nobody accepted yet, after listing them', async () => {
        const workflowNeed = {
            inputSchema: null,
            key: 'notify',
            outputSchema: null,
            projectUuid: 'project-4',
            workflowUuid: 'workflow-41',
        };

        hoisted.draftNeeds = {...emptyNeeds, workflows: [workflowNeed]};
        hoisted.needsAccepted = false;

        render(<AppNeedsEditor app={byteChefApp} />);

        const review = screen.getByRole('region', {name: 'What saving accepts'});

        expect(within(review).getByText('notify')).toBeInTheDocument();
        expect(within(review).getByText('Added')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Discard changes'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
            appId: '5',
            expectedNeedsSha256: SHOWN_SHA256,
            needs: {...emptyNeeds, workflows: [workflowNeed]},
        });
    });

    it('accepts that an app needs nothing', async () => {
        hoisted.needsAccepted = false;

        render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByText('The app needs nothing from ByteChef.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
            appId: '5',
            expectedNeedsSha256: SHOWN_SHA256,
            needs: emptyNeeds,
        });
    });

    describe('with needs that changed elsewhere', () => {
        const LATER_SHA256 = 'b'.repeat(64);

        const variables = {appId: '5', needs: emptyNeeds};

        const needsChangedError = () =>
            new GraphQLResponseError('The needs changed', {
                entityClass: 'App',
                errorCode: 'NEEDS_CHANGED',
                errorKey: 197,
            });

        it('saves with the needs that were shown at the first edit', async () => {
            const {rerender} = render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add workflow'}));

            hoisted.needsWithSchemasSha256 = LATER_SHA256;

            rerender(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Remove need'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                expectedNeedsSha256: SHOWN_SHA256,
                needs: emptyNeeds,
            });
        });

        it('keeps the edits when they are refused, and drops them only when asked', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add workflow'}));

            act(() => updateNeedsMutation.triggerOnError(needsChangedError(), variables));

            expect(screen.getByRole('alert')).toHaveTextContent('Your changes are still here.');
            expect(screen.getByRole('textbox', {name: 'Key'})).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Drop my changes and show the current needs'}));

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
            expect(screen.queryByRole('textbox', {name: 'Key'})).not.toBeInTheDocument();
        });

        it('asks to review the needs again when nothing was edited', () => {
            hoisted.needsAccepted = false;

            render(<AppNeedsEditor app={byteChefApp} />);

            act(() => updateNeedsMutation.triggerOnError(needsChangedError(), variables));

            expect(screen.getByRole('alert')).toHaveTextContent('Review them again.');
            expect(
                screen.queryByRole('button', {name: 'Drop my changes and show the current needs'})
            ).not.toBeInTheDocument();
        });

        it('says nothing about changed needs after another failure', () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            act(() => updateNeedsMutation.triggerOnError(new Error('Access denied'), variables));

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        });
    });

    describe('with proposed needs', () => {
        beforeEach(() => {
            hoisted.needsAccepted = false;
            hoisted.proposal = {proposedBy: 'dana@localhost.com', proposedDate: '2026-12-31T03:00:00Z'};
        });

        it('says who proposed them, and discards them by keyboard after a question', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            const notice = screen.getByRole('region', {name: 'Proposed needs'});

            expect(notice).toHaveTextContent('Proposed over MCP by dana@localhost.com at');

            within(notice).getByRole('button', {name: 'Discard proposal'}).focus();

            await userEvent.keyboard('{Enter}');

            const dialog = await screen.findByRole('alertdialog', {name: 'Discard proposal?'});

            expect(discardProposalMutation.mutate).not.toHaveBeenCalled();

            within(dialog).getByRole('button', {name: 'Discard'}).focus();

            await userEvent.keyboard('{Enter}');

            expect(discardProposalMutation.mutate).toHaveBeenCalledWith({
                appId: '5',
                expectedNeedsSha256: SHOWN_SHA256,
            });

            hoisted.needsAccepted = true;
            hoisted.proposal = null;

            act(() =>
                discardProposalMutation.triggerOnSuccess(undefined, {appId: '5', expectedNeedsSha256: SHOWN_SHA256})
            );

            const discardedText = await screen.findByText('The proposal was discarded.');

            expect(discardedText).toHaveAttribute('role', 'status');
        });

        it('shows the same proposal again when it is made again after a discard', async () => {
            const {rerender} = render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Discard proposal'}));

            const dialog = await screen.findByRole('alertdialog', {name: 'Discard proposal?'});

            await userEvent.click(within(dialog).getByRole('button', {name: 'Discard'}));

            act(() =>
                discardProposalMutation.triggerOnSuccess(undefined, {appId: '5', expectedNeedsSha256: SHOWN_SHA256})
            );

            expect(await screen.findByText('The proposal was discarded.')).toBeInTheDocument();

            hoisted.proposal = {proposedBy: 'dana@localhost.com', proposedDate: '2026-12-31T04:00:00Z'};

            rerender(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.queryByText('The proposal was discarded.')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Discard proposal'})).toBeInTheDocument();
        });

        it('asks to review a proposal that replaced the shown one before it is accepted', async () => {
            const {rerender} = render(<AppNeedsEditor app={byteChefApp} />);

            hoisted.proposal = {proposedBy: 'dana@localhost.com', proposedDate: '2026-12-31T04:00:00Z'};

            rerender(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(updateNeedsMutation.mutate).not.toHaveBeenCalled();
            expect(screen.getByRole('alert')).toHaveTextContent('Review them again.');

            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(updateNeedsMutation.mutate).toHaveBeenCalledTimes(1);
        });

        it('says before the discard that unsaved changes are lost', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add workflow'}));
            await userEvent.click(screen.getByRole('button', {name: 'Discard proposal'}));

            expect(await screen.findByText(/Your unsaved changes are lost too/)).toBeInTheDocument();
        });

        it('says after the accept what the preview still misses', async () => {
            hoisted.missingNeeds = ['requests'];

            render(<AppNeedsEditor app={byteChefApp} />);

            act(() => updateNeedsMutation.triggerOnSuccess(undefined, {appId: '5', needs: emptyNeeds}));

            expect(await screen.findByText(/The preview still misses requests/)).toHaveAttribute('role', 'status');
        });
    });

    it('has nothing to save while the accepted needs are unchanged', () => {
        render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByRole('button', {name: 'Save and accept needs'})).toBeDisabled();
    });

    it('refreshes the draft, the publish review and the preview after saving', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(<AppNeedsEditor app={byteChefApp} />);

        act(() => {
            updateNeedsMutation.triggerOnSuccess(undefined, {appId: '5', needs: emptyNeeds});
        });

        for (const queryKey of [
            ['appDraft'],
            ['projectAppPublishReview'],
            ['appPreview'],
            ['byteChefAppBuilderState'],
        ]) {
            expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey});
        }
    });

    it('drops the server-set values of columns the newly picked table does not have', async () => {
        hoisted.draftNeeds = {
            ...emptyNeeds,
            tables: [
                {
                    columns: [
                        {name: 'title', type: 'STRING'},
                        {name: 'owner_id', type: 'NUMBER'},
                    ],
                    key: 'requests',
                    links: [],
                    operations: ['READ'],
                    ownerColumn: null,
                    serverSetValues: [
                        {column: 'title', type: 'CONSTANT', value: 'draft'},
                        {column: 'owner_id', type: 'CALLER_ID', value: null},
                    ],
                    tableName: 'requests',
                    writableColumns: [],
                },
            ],
        };

        render(<AppNeedsEditor app={byteChefApp} />);

        await chooseOption('Data table', 'archive');
        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                needs: expect.objectContaining({
                    tables: [
                        expect.objectContaining({
                            serverSetValues: [{column: 'owner_id', type: 'CALLER_ID', value: null}],
                            tableName: 'archive',
                        }),
                    ],
                }),
            })
        );
    });

    describe('with a file column', () => {
        const peopleNeed = {
            columns: [{name: 'name', type: 'STRING'}],
            key: 'people',
            links: [],
            operations: ['READ'],
            ownerColumn: null,
            serverSetValues: [],
            tableName: 'people',
            writableColumns: [],
        };

        const fileColumn = {name: 'photo', type: 'FILE'};

        const fileColumns = [fileColumn, {name: 'contract', type: 'FILE'}];

        const addPeopleNeed = async () => {
            await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'people');
            await chooseOption('Data table', 'people');
        };

        const usePeopleNeed = (overrides: Record<string, unknown> = {}) => {
            hoisted.draftNeeds = {
                ...emptyNeeds,
                tables: [{...peopleNeed, columns: [...peopleNeed.columns, fileColumn], ...overrides}],
            };
            hoisted.needsAccepted = false;
        };

        const saveAndGetTables = async () => {
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            return updateNeedsMutation.mutate.mock.calls[0][0].needs.tables;
        };

        it.each([
            [true, 'Whoever the app lets in can open these files.'],
            [false, 'Everyone who can see a row can also open its file.'],
        ])(
            'offers them, also to write, and says what that means (standalone: %s)',
            async (isStandalone, openFilesText) => {
                const addFilesText = "People can add a file to 'photo'. Files are not checked for viruses.";

                render(<AppNeedsEditor app={isStandalone ? standaloneApp : byteChefApp} />);

                await addPeopleNeed();

                expect(screen.queryByText(/^(File|Link) columns/)).not.toBeInTheDocument();
                expect(screen.getByRole('checkbox', {name: 'Writable photo'})).not.toBeChecked();
                expect(screen.getByRole('checkbox', {name: 'Writable contract'})).not.toBeChecked();

                await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
                await userEvent.click(screen.getByRole('checkbox', {name: 'Create'}));

                const [visitorTexts] = screen.getAllByRole('list', {name: 'Who reaches the rows'});

                expect(within(visitorTexts).getByText(openFilesText)).toBeInTheDocument();
                expect(within(visitorTexts).queryByText(addFilesText)).not.toBeInTheDocument();

                await userEvent.click(screen.getByRole('checkbox', {name: 'Writable photo'}));

                const acceptedChanges = screen.getByRole('region', {name: 'What saving accepts'});

                for (const text of [openFilesText, addFilesText]) {
                    expect(within(visitorTexts).getByText(text)).toBeInTheDocument();
                    expect(within(acceptedChanges).getByText(text)).toBeInTheDocument();
                }

                expect(await saveAndGetTables()).toEqual([
                    {
                        ...peopleNeed,
                        columns: [...peopleNeed.columns, ...fileColumns],
                        operations: ['READ', 'CREATE'],
                        writableColumns: ['photo'],
                    },
                ]);
            }
        );

        it('keeps one that is writable when an app run by ByteChef chooses the table again', async () => {
            usePeopleNeed({writableColumns: ['photo']});

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('checkbox', {name: 'Writable photo'})).toBeChecked();

            await chooseOption('Data table', 'people');

            expect(await saveAndGetTables()).toEqual([
                {...peopleNeed, columns: [...peopleNeed.columns, ...fileColumns], writableColumns: ['photo']},
            ]);
        });

        it.each([true, false])(
            'adds one missing column on its own, readable and writable only when ticked (standalone: %s)',
            async (isStandalone) => {
                usePeopleNeed({columns: [fileColumn], operations: ['READ', 'CREATE'], writableColumns: ['photo']});

                render(<AppNeedsEditor app={isStandalone ? standaloneApp : byteChefApp} />);

                const missingColumns = screen.getByRole('group', {name: 'Columns the app does not have'});

                expect(within(missingColumns).getAllByRole('button')).toHaveLength(2);
                expect(
                    within(missingColumns).getByText('Choosing the data table again adds all of them.')
                ).toBeInTheDocument();
                expect(screen.queryByRole('checkbox', {name: 'Writable contract'})).not.toBeInTheDocument();

                await userEvent.click(within(missingColumns).getByRole('button', {name: 'Add contract'}));

                expect(screen.getByRole('checkbox', {name: 'Writable contract'})).not.toBeChecked();
                expect(screen.getByRole('checkbox', {name: 'Writable photo'})).toBeChecked();
                expect(within(missingColumns).queryByRole('button', {name: 'Add contract'})).not.toBeInTheDocument();
                expect(within(missingColumns).getByRole('button', {name: 'Add name'})).toBeInTheDocument();

                expect(await saveAndGetTables()).toEqual([
                    {
                        ...peopleNeed,
                        columns: fileColumns,
                        operations: ['READ', 'CREATE'],
                        writableColumns: ['photo'],
                    },
                ]);
            }
        );

        it('offers nothing to add when the need has every column or its table is gone', () => {
            usePeopleNeed({columns: [...peopleNeed.columns, ...fileColumns]});

            const {unmount} = render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.queryByRole('group', {name: 'Columns the app does not have'})).not.toBeInTheDocument();

            unmount();

            usePeopleNeed({tableName: 'former_people'});

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('checkbox', {name: 'Writable photo'})).toBeInTheDocument();
            expect(screen.queryByRole('group', {name: 'Columns the app does not have'})).not.toBeInTheDocument();
        });

        it('does not offer a column that the need writes with other capital letters', () => {
            usePeopleNeed({columns: [{name: 'Photo', type: 'FILE'}]});

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('button', {name: 'Add contract'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Add photo'})).not.toBeInTheDocument();
        });

        it('keeps a column that the table no longer has when another one is added', async () => {
            usePeopleNeed({columns: [{name: 'nickname', type: 'STRING'}], writableColumns: ['nickname']});

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add photo'}));

            expect(screen.getByRole('checkbox', {name: 'Writable nickname'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'Writable photo'})).not.toBeChecked();
        });

        it('moves the focus to the write tick of an added column, also of the last one', async () => {
            usePeopleNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add contract'}));

            expect(screen.queryByRole('group', {name: 'Columns the app does not have'})).not.toBeInTheDocument();
            expect(screen.getByRole('checkbox', {name: 'Writable contract'})).toHaveFocus();
        });

        it('removes only a column that was added since the last save and moves the focus to its Add button', async () => {
            usePeopleNeed({writableColumns: ['photo']});

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.queryByRole('button', {name: /^Remove (name|photo|contract)$/})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Add contract'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'Writable contract'}));

            expect(screen.queryByRole('button', {name: /^Remove (name|photo)$/})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Remove contract'}));

            expect(screen.queryByRole('checkbox', {name: 'Writable contract'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Add contract'})).toHaveFocus();
            expect(await saveAndGetTables()).toEqual([
                {...peopleNeed, columns: [...peopleNeed.columns, fileColumn], writableColumns: ['photo']},
            ]);
        });

        it('removes a column that came with choosing the table again, also as the owner column', async () => {
            usePeopleNeed({columns: [fileColumn]});

            render(<AppNeedsEditor app={byteChefApp} />);

            await chooseOption('Data table', 'people');
            await chooseOption('Owner column', 'name');

            expect(screen.queryByRole('button', {name: 'Remove photo'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Remove name'}));

            expect(await saveAndGetTables()).toEqual([{...peopleNeed, columns: fileColumns}]);
        });

        it('knows the saved columns after the key changed and a need above was removed', async () => {
            usePeopleNeed();

            hoisted.draftNeeds = {
                ...emptyNeeds,
                tables: [
                    {...peopleNeed, columns: [], key: 'first'},
                    ...(hoisted.draftNeeds as {tables: unknown[]}).tables,
                ],
            };

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getAllByRole('button', {name: 'Remove need'})[0]);
            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), '2');
            await userEvent.click(screen.getByRole('button', {name: 'Add contract'}));

            expect(screen.getByRole('button', {name: 'Remove contract'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: /^Remove (name|photo)$/})).not.toBeInTheDocument();
        });

        it('says that the app can read all its columns, not only the ones it writes', async () => {
            usePeopleNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByText('The app can read all of these columns.')).toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));

            expect(screen.queryByText('The app can read all of these columns.')).not.toBeInTheDocument();
        });

        it.each([true, false])('never offers one as the owner column (standalone: %s)', async (isStandalone) => {
            usePeopleNeed();

            render(<AppNeedsEditor app={isStandalone ? standaloneApp : byteChefApp} />);

            await userEvent.click(screen.getByRole('combobox', {name: 'Owner column'}));

            expect(await screen.findByRole('option', {name: 'name'})).toBeInTheDocument();
            expect(screen.queryByRole('option', {name: 'photo'})).not.toBeInTheDocument();
        });
    });

    describe('with a link column', () => {
        const nameColumn = {name: 'name', type: 'STRING'};

        const customerLink = {
            column: 'customer',
            columns: [nameColumn],
            labelColumn: 'name',
            tableName: 'customers',
        };

        const ordersNeed = {
            columns: [
                {name: 'title', type: 'STRING'},
                {name: 'customer', type: 'LINK'},
            ],
            key: 'orders',
            links: [customerLink],
            operations: ['READ'],
            ownerColumn: null,
            serverSetValues: [],
            tableName: 'orders',
            writableColumns: [],
        };

        const useOrdersNeed = (overrides: Record<string, unknown> = {}) => {
            hoisted.draftNeeds = {...emptyNeeds, tables: [{...ordersNeed, ...overrides}]};
        };

        const saveAndGetTable = async () => {
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            return updateNeedsMutation.mutate.mock.calls[0][0].needs.tables[0];
        };

        const readSentence = /^With each row, the app also shows name of its entry in 'customers'/;

        const writeSentence = /^Everyone who can use the app can search and see every entry in 'customers'/;

        it('adds the link with the column the data table shows, and leaves out a link without a text column', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
            await userEvent.type(screen.getByRole('textbox', {name: 'Key'}), 'orders');
            await chooseOption('Data table', 'orders');

            expect(screen.getByRole('checkbox', {name: 'Linked customer name'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'Linked customer code'})).not.toBeChecked();
            expect(screen.queryByRole('checkbox', {name: 'Writable counter'})).not.toBeInTheDocument();
            expect(
                screen.getByText('Link columns of the data table that an app cannot use: counter')
            ).toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));

            expect(await saveAndGetTable()).toEqual(ordersNeed);
        });

        it('adds and removes linked columns and moves the label with them', async () => {
            useOrdersNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('checkbox', {name: 'Linked customer code'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'Linked customer name'}));

            expect(screen.getByText('Label: code')).toBeInTheDocument();

            expect((await saveAndGetTable()).links).toEqual([
                {...customerLink, columns: [{name: 'code', type: 'STRING'}], labelColumn: 'code'},
            ]);
        });

        it('keeps a label that was set elsewhere', async () => {
            useOrdersNeed({
                links: [{...customerLink, columns: [{name: 'code', type: 'STRING'}, nameColumn], labelColumn: 'code'}],
            });

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('checkbox', {name: 'Linked customer size'}));

            expect((await saveAndGetTable()).links[0]).toMatchObject({
                columns: [{name: 'code'}, {name: 'name'}, {name: 'size'}],
                labelColumn: 'code',
            });
        });

        it('refuses a link without a column', async () => {
            useOrdersNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('checkbox', {name: 'Linked customer name'}));
            await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

            expect(screen.getByRole('alert')).toHaveTextContent(
                "The link column 'customer' lists no column of data table 'customers'."
            );
            expect(updateNeedsMutation.mutate).not.toHaveBeenCalled();
        });

        it('says what the link opens as the operations and writable columns change', async () => {
            useOrdersNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            const links = screen.getByRole('group', {name: 'Linked columns'});

            expect(within(links).getByText(readSentence)).toBeInTheDocument();
            expect(within(links).queryByText(writeSentence)).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Create'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'Writable customer'}));

            expect(within(links).getByText(readSentence)).toBeInTheDocument();
            expect(within(links).getByText(writeSentence)).toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));

            expect(within(links).queryByText(readSentence)).not.toBeInTheDocument();
            expect(within(links).getByText(writeSentence)).toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Writable customer'}));

            expect(within(links).queryByText(writeSentence)).not.toBeInTheDocument();
        });

        it('says that whoever a standalone app lets in can search the linked table', () => {
            useOrdersNeed({operations: ['READ', 'CREATE'], writableColumns: ['customer']});

            render(<AppNeedsEditor app={standaloneApp} />);

            const links = within(screen.getByRole('group', {name: 'Linked columns'}));

            expect(
                links.getByText(
                    "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one."
                )
            ).toBeInTheDocument();
            expect(links.queryByText(writeSentence)).not.toBeInTheDocument();
        });

        it('offers no link column as the owner column', async () => {
            useOrdersNeed();

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('combobox', {name: 'Owner column'}));

            expect(await screen.findByRole('option', {name: 'title'})).toBeInTheDocument();
            expect(screen.queryByRole('option', {name: 'customer'})).not.toBeInTheDocument();
        });

        it('keeps the owner column, the writable columns and the links when the same table is chosen again', async () => {
            const editedNeed = {
                columns: ordersNeed.columns,
                links: [{...customerLink, columns: [{name: 'code', type: 'STRING'}, nameColumn], labelColumn: 'code'}],
                ownerColumn: 'title',
                writableColumns: ['customer'],
            };

            useOrdersNeed({...editedNeed, operations: ['READ', 'CREATE']});

            render(<AppNeedsEditor app={byteChefApp} />);

            await chooseOption('Data table', 'orders');

            expect(await saveAndGetTable()).toMatchObject(editedNeed);
        });

        it('leaves a link column out and takes it back', async () => {
            useOrdersNeed({operations: ['READ', 'CREATE'], writableColumns: ['customer']});

            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('checkbox', {name: 'Use link customer'}));

            expect(screen.queryByRole('checkbox', {name: 'Linked customer name'})).not.toBeInTheDocument();
            expect(screen.queryByRole('checkbox', {name: 'Writable customer'})).not.toBeInTheDocument();
            expect(screen.queryByText(readSentence)).not.toBeInTheDocument();
            expect(screen.queryByRole('checkbox', {name: 'Use link counter'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Use link customer'}));

            expect(screen.getByRole('checkbox', {name: 'Linked customer name'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'Writable customer'})).not.toBeChecked();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Use link customer'}));

            expect(await saveAndGetTable()).toMatchObject({
                columns: [{name: 'title', type: 'STRING'}],
                links: [],
                writableColumns: [],
            });
        });

        it('offers no Remove for a link column that was not saved yet', async () => {
            render(<AppNeedsEditor app={byteChefApp} />);

            await userEvent.click(screen.getByRole('button', {name: 'Add data table'}));
            await chooseOption('Data table', 'orders');

            expect(screen.getByRole('button', {name: 'Remove title'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Remove customer'})).not.toBeInTheDocument();
        });

        it('leaves link columns to their own checkboxes when other columns are missing', () => {
            useOrdersNeed({columns: [], links: []});

            render(<AppNeedsEditor app={byteChefApp} />);

            const missingColumns = screen.getByRole('group', {name: 'Columns the app does not have'});

            expect(within(missingColumns).getAllByRole('button')).toHaveLength(1);
            expect(within(missingColumns).getByRole('button', {name: 'Add title'})).toBeInTheDocument();
            expect(screen.getByRole('checkbox', {name: 'Use link customer'})).not.toBeChecked();
        });

        it('offers no columns of another table once the link moved, and says how to follow it', () => {
            useOrdersNeed({links: [{...customerLink, tableName: 'clients'}]});

            render(<AppNeedsEditor app={byteChefApp} />);

            expect(screen.getByRole('checkbox', {name: 'Linked customer name'})).toBeChecked();
            expect(screen.queryByRole('checkbox', {name: 'Linked customer code'})).not.toBeInTheDocument();
            expect(
                screen.getByText(
                    "The column 'customer' now links to 'customers'. Choose the data table again to use it."
                )
            ).toBeInTheDocument();
        });
    });
});
