import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {toAppAgent} from '@/pages/automation/apps/tests/appAgentFixtures';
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

import AppPreviewTab from '../AppPreviewTab';

const emptyNeeds = {agents: [], apiCollections: [], connections: [], tables: [], workflows: []};

const {RENAMED_LINK_COLUMNS} = vi.hoisted(() => ({
    RENAMED_LINK_COLUMNS: [
        {link: {targetDataTableName: 'clients'}, name: 'customer', type: 'LINK'},
        {link: {targetDataTableName: 'suppliers'}, name: 'supplier', type: 'LINK'},
    ],
}));

const hoisted = vi.hoisted(() => ({
    acceptedNeeds: undefined as Record<string, unknown> | undefined,
    acceptedNeedsSha256: 'shown-hash',
    agentsFailing: false,
    appInstanceAgents: [] as AppAgentType[],
    bindableAgents: [] as Record<string, unknown>[],
    preview: undefined as Record<string, unknown> | undefined,
    scopes: [] as string[],
    scopesLoading: false,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppAgentsQuery: vi.fn(() => ({data: {appAgents: []}, isError: false})),
    useAppBindableAgentsQuery: vi.fn(() => ({data: {appBindableAgents: hoisted.bindableAgents}, isError: false})),
    useAppDraftQuery: vi.fn(() => ({
        data: {
            appDraft: {
                acceptedNeeds: hoisted.acceptedNeeds,
                acceptedNeedsSha256: hoisted.acceptedNeedsSha256,
                appId: '5',
            },
        },
    })),
    useAppInstanceAgentsQuery: vi.fn(() => ({
        data: hoisted.agentsFailing ? undefined : {appInstanceAgents: hoisted.appInstanceAgents},
        isError: hoisted.agentsFailing,
    })),
    useAppPreviewQuery: vi.fn(() => ({data: {appPreview: hoisted.preview}, error: null, isLoading: false})),
    useAppUserAuthAvailableQuery: vi.fn(() => ({data: {appUserAuthAvailable: true}, isLoading: false})),
    useDataTablesQuery: vi.fn((_variables: unknown, options?: {enabled?: boolean}) =>
        projectsHoisted.failing || options?.enabled === false
            ? {data: undefined, isError: projectsHoisted.failing}
            : {data: {dataTables: [{baseName: 'requests', columns: RENAMED_LINK_COLUMNS, id: '40'}]}}
    ),
    useMyWorkspaceScopesQuery: vi.fn(() => ({
        data: hoisted.scopesLoading ? undefined : {myWorkspaceScopes: hoisted.scopes},
        isLoading: hoisted.scopesLoading,
    })),
    useRotateAppPreviewKeyMutation: vi.fn(),
    useSetAppPreviewChoicesMutation: vi.fn(),
    useUpdateAppPreviewUserAuthMutation: vi.fn(),
}));

const projectsHoisted = vi.hoisted(() => ({failing: false, loading: false}));

vi.mock('@/shared/queries/automation/projects.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projects.queries')),
    useGetWorkspaceProjectsQuery: vi.fn(() =>
        projectsHoisted.loading || projectsHoisted.failing
            ? {data: undefined, isError: projectsHoisted.failing, isLoading: projectsHoisted.loading}
            : {
                  data: [
                      {id: 3, name: 'Billing', uuid: 'project-3'},
                      {id: 4, name: 'Shared', uuid: 'project-4'},
                  ],
                  isLoading: false,
              }
    ),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectDeployments.queries')),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(() => ({
        data: [
            {id: 90, name: 'Billing dev', projectId: 3},
            {id: 91, name: 'Shared dev', projectId: 4},
        ],
    })),
}));

vi.mock('@/shared/queries/automation/connections.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/connections.queries')),
    useGetWorkspaceConnectionsQuery: vi.fn(() =>
        projectsHoisted.failing
            ? {data: undefined, isError: true}
            : {data: [{componentName: 'slack', id: 5, name: 'Team Slack'}]}
    ),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: vi.fn(() => (projectsHoisted.failing ? {data: undefined, isError: true} : {data: []})),
}));

const {
    useDataTablesQuery,
    useRotateAppPreviewKeyMutation,
    useSetAppPreviewChoicesMutation,
    useUpdateAppPreviewUserAuthMutation,
} = await import('@/shared/middleware/graphql');

const setChoicesMutation = stubMutation(vi.mocked(useSetAppPreviewChoicesMutation));
const rotateKeyMutation = stubMutation(vi.mocked(useRotateAppPreviewKeyMutation));
const updateUserAuthMutation = stubMutation(vi.mocked(useUpdateAppPreviewUserAuthMutation));

const previewInstance = {
    environmentId: '0',
    id: '77',
    secretKeyHint: null,
    secretKeyLastUsedDate: null,
    userAuthMode: 'NONE',
    workspaceId: '7',
};

const chooseOption = async (comboboxName: string, optionText: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByText(optionText));
};

describe('AppPreviewTab', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        hoisted.acceptedNeedsSha256 = 'shown-hash';
        hoisted.agentsFailing = false;
        hoisted.appInstanceAgents = [];
        hoisted.bindableAgents = [
            {
                projectDeploymentId: '91',
                projectDeploymentName: 'Shared dev',
                projectName: 'Shared',
                projectUuid: 'project-4',
                workflowUuid: 'support-agent',
            },
            {
                projectDeploymentId: '92',
                projectDeploymentName: 'Shared test',
                projectName: 'Shared',
                projectUuid: 'project-4',
                workflowUuid: 'support-agent',
            },
        ];
        hoisted.scopes = ['APP_MANAGE', 'DATA_TABLE_VIEW', 'DATA_TABLE_EDIT'];
        hoisted.scopesLoading = false;
        projectsHoisted.failing = false;
        projectsHoisted.loading = false;

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }

        hoisted.acceptedNeeds = {
            ...emptyNeeds,
            tables: [
                {
                    columns: [],
                    key: 'requests',
                    links: [],
                    operations: ['READ'],
                    ownerColumn: null,
                    serverSetValues: [],
                    tableName: 'requests',
                    writableColumns: [],
                },
            ],
            workflows: [
                {inputSchema: null, key: 'approve', outputSchema: null, projectUuid: 'project-3', workflowUuid: 'w1'},
                {inputSchema: null, key: 'notify', outputSchema: null, projectUuid: 'project-4', workflowUuid: 'w2'},
            ],
        };
        hoisted.preview = {
            appInstance: previewInstance,
            choices: {appInstanceId: '77', needs: []},
            missingNeeds: ['table requests'],
            workflowProjectDeploymentId: null,
        };
    });

    it('chooses what fills each accepted need in the preview and saves the choices', async () => {
        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.getByText('table requests')).toBeInTheDocument();

        await chooseOption('Data table for requests', 'requests');
        await chooseOption('Deployment for notify', 'Shared dev');
        await chooseOption('Development deployment of this project', 'Billing dev');
        await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

        expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
            acceptedNeedsSha256: 'shown-hash',
            appId: '5',
            choices: {
                agents: [],
                apiCollections: [],
                connections: [],
                projectDeployments: [{id: '91', key: 'notify'}],
                tables: [{id: '40', key: 'requests'}],
            },
            workflowProjectDeploymentId: '90',
        });
    });

    describe('with agents', () => {
        const agentNeed = (key: string, projectUuid: string) => ({
            key,
            label: `${key} agent`,
            projectUuid,
            workflowUuid: `${key}-agent`,
        });

        const renderTab = () =>
            render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        it('asks for the deployment of this project when only an agent of it is needed', async () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('dunning', 'project-3')]};

            renderTab();

            expect(screen.queryByRole('combobox', {name: 'Deployment for the agent dunning'})).not.toBeInTheDocument();

            await chooseOption('Development deployment of this project', 'Billing dev');
            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
                acceptedNeedsSha256: 'shown-hash',
                appId: '5',
                choices: {agents: [], apiCollections: [], connections: [], projectDeployments: [], tables: []},
                workflowProjectDeploymentId: '90',
            });
        });

        it('asks for the deployment of an agent of another project', async () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('support', 'project-4')]};

            renderTab();

            expect(
                screen.queryByRole('combobox', {name: 'Development deployment of this project'})
            ).not.toBeInTheDocument();

            await chooseOption('Deployment for the agent support', 'Shared dev');
            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
                acceptedNeedsSha256: 'shown-hash',
                appId: '5',
                choices: {
                    agents: [{id: '91', key: 'support'}],
                    apiCollections: [],
                    connections: [],
                    projectDeployments: [],
                    tables: [],
                },
            });
        });

        it('starts from the saved deployment of an agent and shows what the agent can do for real', () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('support', 'project-4')]};
            hoisted.appInstanceAgents = [toAppAgent({workflowUuid: 'support-agent'})];
            hoisted.preview = {
                ...hoisted.preview,
                choices: {
                    appInstanceId: '77',
                    needs: [{fillingId: '91', key: 'support', kind: 'AGENT', movedLinkColumns: [], needHash: 'h'}],
                },
                missingNeeds: [],
            };

            renderTab();

            expect(screen.getByRole('combobox', {name: 'Deployment for the agent support'})).toHaveTextContent(
                'Shared dev'
            );
            expect(screen.getByText('Shared / Support agent')).toBeInTheDocument();
            expect(screen.getByText('Slack: Send message')).toBeInTheDocument();
            expect(screen.getByText("In the preview the agent's tools act for real.")).toBeInTheDocument();
        });

        it('does not show the tools of the saved deployment for one that is chosen but not saved', async () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('support', 'project-4')]};
            hoisted.appInstanceAgents = [toAppAgent({workflowUuid: 'support-agent'})];
            hoisted.preview = {
                ...hoisted.preview,
                choices: {
                    appInstanceId: '77',
                    needs: [{fillingId: '91', key: 'support', kind: 'AGENT', movedLinkColumns: [], needHash: 'h'}],
                },
                missingNeeds: [],
            };

            renderTab();

            await chooseOption('Deployment for the agent support', 'Shared test');

            expect(screen.getByText('Save the choices to see what the agent can do there.')).toBeInTheDocument();
            expect(screen.queryByText('Slack: Send message')).not.toBeInTheDocument();
        });

        it('says that no switched-on deployment runs the agent', () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('support', 'project-4')]};
            hoisted.bindableAgents = [];

            renderTab();

            expect(
                screen.getByText('No switched-on Development deployment runs this agent for you to choose.')
            ).toBeInTheDocument();
        });

        it('says that it could not load what the agent can do', () => {
            hoisted.acceptedNeeds = {...emptyNeeds, agents: [agentNeed('dunning', 'project-3')]};
            hoisted.agentsFailing = true;

            renderTab();

            expect(screen.getByText('What this agent can do could not be loaded.')).toBeInTheDocument();
        });

        it('shows what an agent can do that the app calls as a workflow', () => {
            hoisted.appInstanceAgents = [toAppAgent({workflowUuid: 'w2'})];

            renderTab();

            expect(screen.getByText('Slack: Send message')).toBeInTheDocument();
        });
    });

    it('starts from the choices the preview already has', () => {
        hoisted.preview = {
            ...hoisted.preview,
            choices: {
                appInstanceId: '77',
                needs: [{fillingId: '40', key: 'requests', kind: 'TABLE', movedLinkColumns: [], needHash: 'h'}],
            },
            missingNeeds: [],
        };

        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.getByRole('combobox', {name: 'Data table for requests'})).toHaveTextContent('requests');
    });

    describe('with a link column', () => {
        const toLinkNeed = (column: string, tableName: string) => ({
            column,
            columns: [{name: 'name', type: 'STRING'}],
            labelColumn: 'name',
            tableName,
        });

        const useTableNeed = (
            links: ReturnType<typeof toLinkNeed>[],
            saved: boolean,
            movedLinkColumns: string[] = []
        ) => {
            hoisted.acceptedNeeds = {
                ...emptyNeeds,
                tables: [
                    {
                        columns: links.map(({column}) => ({name: column, type: 'LINK'})),
                        key: 'requests',
                        links,
                        operations: ['READ'],
                        ownerColumn: null,
                        serverSetValues: [],
                        tableName: 'requests',
                        writableColumns: [],
                    },
                ],
            };
            hoisted.preview = {
                ...hoisted.preview,
                choices: {
                    appInstanceId: '77',
                    needs: saved
                        ? [{fillingId: '40', key: 'requests', kind: 'TABLE', movedLinkColumns, needHash: 'h'}]
                        : [],
                },
                missingNeeds: !saved || movedLinkColumns.length > 0 ? ['table requests'] : [],
            };
        };

        const renderTab = () =>
            render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        it('says what the link opens where the table is chosen', () => {
            useTableNeed([toLinkNeed('customer', 'customers')], false);

            renderTab();

            expect(
                screen.getByText(
                    "With each row, the app also shows name of its entry in 'customers' (column 'customer')."
                )
            ).toBeInTheDocument();
            expect(screen.queryByText(/no longer links to the table/)).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save choices'})).toBeDisabled();
        });

        it('says that the link moved and saves the same choice again', async () => {
            useTableNeed([toLinkNeed('customer', 'customers')], true, ['customer']);

            renderTab();

            expect(
                screen.getByText(
                    "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first."
                )
            ).toBeInTheDocument();
            expect(screen.queryByText(/of its entry in 'customers'/)).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
                acceptedNeedsSha256: 'shown-hash',
                appId: '5',
                choices: {
                    agents: [],
                    apiCollections: [],
                    connections: [],
                    projectDeployments: [],
                    tables: [{id: '40', key: 'requests'}],
                },
            });
        });

        it.each([
            ['says that the needs changed while only the moved link can be saved', ['customer'], 1],
            ['says nothing of changed needs once the link fits again', [], 0],
        ])('%s', (_label, movedLinkColumns, alertCount) => {
            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            useTableNeed([toLinkNeed('customer', 'customers')], true, ['customer']);

            const {rerender} = render(<AppPreviewTab app={app} />);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            useTableNeed([toLinkNeed('customer', 'clients')], true, movedLinkColumns);

            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            expect(screen.queryAllByRole('alert')).toHaveLength(alertCount);
        });

        it('names the moved one of several links and says no longer what it opened', () => {
            useTableNeed([toLinkNeed('customer', 'customers'), toLinkNeed('supplier', 'suppliers')], true, [
                'supplier',
            ]);

            renderTab();

            expect(
                screen.getByText(
                    "The column 'supplier' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first."
                )
            ).toBeInTheDocument();
            expect(screen.getByText(/of its entry in 'customers'/)).toBeInTheDocument();
            expect(screen.queryByText(/of its entry in 'suppliers'/)).not.toBeInTheDocument();
            expect(screen.queryByText(/The column 'customer' no longer/)).not.toBeInTheDocument();
        });

        it('says nothing of a moved link while the table is filled', () => {
            useTableNeed([toLinkNeed('customer', 'customers')], true);

            renderTab();

            expect(screen.queryByText(/no longer links to the table/)).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save choices'})).toBeDisabled();
        });
    });

    describe('of a standalone app with a data table', () => {
        const visitorSentence = 'Whoever the app lets in can see these rows.';

        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const useTableNeed = (
            overrides: Record<string, unknown> = {},
            savedTableId?: string,
            movedLinkColumns: string[] = []
        ) => {
            hoisted.acceptedNeeds = {
                ...emptyNeeds,
                connections: [
                    {
                        actionNames: [],
                        componentName: 'slack',
                        connectionVersion: 1,
                        key: 'chat',
                        proxyAllowedMethods: [],
                        proxyEnabled: false,
                        toolNames: [],
                    },
                ],
                tables: [
                    {
                        columns: [],
                        key: 'requests',
                        links: [],
                        operations: ['READ'],
                        ownerColumn: null,
                        serverSetValues: [],
                        tableName: 'requests',
                        writableColumns: [],
                        ...overrides,
                    },
                ],
            };
            hoisted.preview = {
                ...hoisted.preview,
                choices: {
                    appInstanceId: '77',
                    needs: savedTableId
                        ? [
                              {
                                  fillingId: savedTableId,
                                  key: 'requests',
                                  kind: 'TABLE',
                                  movedLinkColumns,
                                  needHash: 'h',
                              },
                          ]
                        : [],
                },
            };
        };

        const renderTab = (kind = 'STANDALONE') =>
            render(<AppPreviewTab app={{id: '5', kind, projectId: '3', workspaceId: '7'} as never} />);

        it('lists the data tables of Development and saves the choice', async () => {
            useTableNeed();

            renderTab();

            await chooseOption('Data table for requests', 'requests');

            expect(screen.getByText(visitorSentence).parentElement).toHaveClass('text-content-warning-primary');

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(vi.mocked(useDataTablesQuery)).toHaveBeenLastCalledWith(
                {environmentId: '0', workspaceId: '7'},
                {enabled: true}
            );
            expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({
                    choices: expect.objectContaining({tables: [{id: '40', key: 'requests'}]}),
                })
            );
        });

        it.each([
            ['NONE', {ownerColumn: 'owner_id'}, [signInSentence], [visitorSentence]],
            ['REQUIRED', {ownerColumn: 'owner_id'}, [], [visitorSentence, signInSentence]],
            [
                'NONE',
                {serverSetValues: [{column: 'created_by', type: 'CALLER_ID', value: null}]},
                [visitorSentence, signInSentence],
                [],
            ],
        ])('says what fits the sign-in %s and the need %o', (userAuthMode, overrides, sentences, missingSentences) => {
            useTableNeed(overrides);

            hoisted.preview = {...hoisted.preview, appInstance: {...previewInstance, userAuthMode}};

            renderTab();

            sentences.forEach((sentence) => expect(screen.getByText(sentence)).toBeInTheDocument());
            missingSentences.forEach((sentence) => expect(screen.queryByText(sentence)).not.toBeInTheDocument());
        });

        it('says nothing about visitors or sign-in for an app ByteChef runs', () => {
            useTableNeed({serverSetValues: [{column: 'created_by', type: 'CALLER_ID', value: null}]});

            renderTab('BYTECHEF');

            expect(screen.queryByText(visitorSentence)).not.toBeInTheDocument();
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('says who can open and add files for an app ByteChef runs', () => {
            useTableNeed({
                columns: [{name: 'photo', type: 'FILE'}],
                operations: ['CREATE', 'READ'],
                writableColumns: ['photo'],
            });

            renderTab('BYTECHEF');

            const texts = within(screen.getByRole('list', {name: 'Who reaches the rows'}));

            expect(texts.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
                'Everyone who can see a row can also open its file.',
                "People can add a file to 'photo'. Files are not checked for viruses.",
            ]);
        });

        it('asks for no data tables before it knows the rights of the person', () => {
            useTableNeed();

            hoisted.scopesLoading = true;

            renderTab();

            expect(vi.mocked(useDataTablesQuery)).toHaveBeenLastCalledWith(
                {environmentId: '0', workspaceId: '7'},
                {enabled: false}
            );
        });

        it.each([
            ['known', false],
            ['loading', true],
        ])('asks for no table rights for an app ByteChef runs while the cached rights are %s', (_label, loading) => {
            useTableNeed({operations: ['READ', 'DELETE']});

            hoisted.scopes = ['APP_MANAGE'];
            hoisted.scopesLoading = loading;

            renderTab('BYTECHEF');

            expect(screen.getByRole('combobox', {name: 'Data table for requests'})).toBeInTheDocument();
            expect(screen.queryByText(/you need the right/i)).not.toBeInTheDocument();
            expect(vi.mocked(useDataTablesQuery)).toHaveBeenLastCalledWith(
                {environmentId: '0', workspaceId: '7'},
                {enabled: true}
            );
        });

        it('asks for no data tables for a person who may not see them', () => {
            useTableNeed();

            hoisted.scopes = ['APP_MANAGE'];

            renderTab();

            expect(vi.mocked(useDataTablesQuery)).toHaveBeenLastCalledWith(
                {environmentId: '0', workspaceId: '7'},
                {enabled: false}
            );
        });

        it('says that whoever the app lets in can search a linked table', () => {
            useTableNeed({
                links: [
                    {
                        column: 'customer',
                        columns: [{name: 'name', type: 'STRING'}],
                        labelColumn: 'name',
                        tableName: 'customers',
                    },
                ],
                operations: ['CREATE'],
                writableColumns: ['customer'],
            });

            renderTab();

            expect(
                screen.getByText(
                    "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one."
                )
            ).toBeInTheDocument();
        });

        it.each([
            ['the right is missing', ['APP_MANAGE', 'DATA_TABLE_VIEW'], false],
            ['the rights are not known yet', ['APP_MANAGE', 'DATA_TABLE_VIEW', 'DATA_TABLE_EDIT'], true],
        ])('leaves out a table with a moved link while %s', async (_label, scopes, loading) => {
            useTableNeed({operations: ['DELETE']}, '40', ['customer']);

            hoisted.scopes = scopes;
            hoisted.scopesLoading = loading;

            renderTab();

            expect(screen.getByRole('button', {name: 'Save choices'})).toBeDisabled();

            await chooseOption('Connection for chat', 'Team Slack');
            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({
                    choices: expect.objectContaining({connections: [{id: '5', key: 'chat'}], tables: []}),
                })
            );
        });

        it.each(['STANDALONE', 'BYTECHEF'])(
            'does not send back a table someone else changed meanwhile (%s)',
            async (kind) => {
                useTableNeed({}, '40');

                const {rerender} = renderTab(kind);

                await chooseOption('Connection for chat', 'Team Slack');

                useTableNeed({}, '41');

                rerender(<AppPreviewTab app={{id: '5', kind, projectId: '3', workspaceId: '7'} as never} />);

                await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

                expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                    expect.objectContaining({
                        choices: expect.objectContaining({connections: [{id: '5', key: 'chat'}], tables: []}),
                    })
                );
            }
        );

        it.each(['STANDALONE', 'BYTECHEF'])(
            'sends the shown table when the person picked it again (%s)',
            async (kind) => {
                useTableNeed({}, '41');

                const {rerender} = renderTab(kind);

                await chooseOption('Data table for requests', 'requests');

                useTableNeed({}, '40');

                rerender(<AppPreviewTab app={{id: '5', kind, projectId: '3', workspaceId: '7'} as never} />);

                await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

                expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                    expect.objectContaining({
                        choices: expect.objectContaining({connections: [], tables: [{id: '40', key: 'requests'}]}),
                    })
                );
            }
        );

        it('sends no unchanged table, so that someone without its right can save another choice', async () => {
            useTableNeed({}, '40');

            hoisted.scopes = ['APP_MANAGE'];

            renderTab();

            await chooseOption('Connection for chat', 'Team Slack');
            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({
                    choices: expect.objectContaining({connections: [{id: '5', key: 'chat'}], tables: []}),
                })
            );
        });

        it('sends the same table again after its link moved', async () => {
            useTableNeed({}, '40', ['customer']);

            renderTab();

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({
                    choices: expect.objectContaining({tables: [{id: '40', key: 'requests'}]}),
                })
            );
        });

        it.each([
            [
                ['APP_MANAGE'],
                ['READ'],
                'You need the right to see data tables in Development to connect one to this app.',
            ],
            [
                ['APP_MANAGE', 'DATA_TABLE_VIEW'],
                ['DELETE'],
                'The app writes to this table, so you need the right to edit data tables in Development to connect it.',
            ],
        ])('names the right that is missing with %s for %s', (scopes, operations, sentence) => {
            useTableNeed({operations});

            hoisted.scopes = scopes;

            renderTab();

            expect(screen.getByText(sentence)).toBeInTheDocument();
            expect(screen.queryByRole('combobox', {name: 'Data table for requests'})).not.toBeInTheDocument();
        });
    });

    it('sends only the connection, collection and deployment that were edited', async () => {
        hoisted.acceptedNeeds = {
            ...emptyNeeds,
            apiCollections: [{endpoints: [], key: 'billing', name: 'Billing'}],
            connections: ['chat', 'team'].map((key) => ({
                actionNames: [],
                componentName: 'slack',
                connectionVersion: 1,
                key,
                proxyAllowedMethods: [],
                proxyEnabled: false,
                toolNames: [],
            })),
            workflows: [
                {inputSchema: null, key: 'approve', outputSchema: null, projectUuid: 'project-3', workflowUuid: 'w1'},
                {inputSchema: null, key: 'notify', outputSchema: null, projectUuid: 'project-4', workflowUuid: 'w2'},
            ],
        };
        hoisted.preview = {
            ...hoisted.preview,
            choices: {
                appInstanceId: '77',
                needs: [
                    {fillingId: '8', key: 'billing', kind: 'API_COLLECTION', movedLinkColumns: [], needHash: 'a'},
                    {fillingId: '6', key: 'team', kind: 'CONNECTION', movedLinkColumns: [], needHash: 'b'},
                    {fillingId: '91', key: 'notify', kind: 'WORKFLOW', movedLinkColumns: [], needHash: 'c'},
                ],
            },
            workflowProjectDeploymentId: '90',
        };

        render(<AppPreviewTab app={{id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never} />);

        await chooseOption('Connection for chat', 'Team Slack');
        await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

        expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
            acceptedNeedsSha256: 'shown-hash',
            appId: '5',
            choices: {
                agents: [],
                apiCollections: [],
                connections: [{id: '5', key: 'chat'}],
                projectDeployments: [],
                tables: [],
            },
        });
    });

    it('saves the deployment of this project alone', async () => {
        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.getByRole('button', {name: 'Save choices'})).toBeDisabled();

        await chooseOption('Development deployment of this project', 'Billing dev');
        await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

        expect(setChoicesMutation.mutate).toHaveBeenCalledWith({
            acceptedNeedsSha256: 'shown-hash',
            appId: '5',
            choices: {agents: [], apiCollections: [], connections: [], projectDeployments: [], tables: []},
            workflowProjectDeploymentId: '90',
        });
    });

    it('loads the needs again after a save and then sends only what is picked next', async () => {
        const invalidateQueries = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        await chooseOption('Data table for requests', 'requests');
        await chooseOption('Development deployment of this project', 'Billing dev');
        await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

        expect(invalidateQueries).not.toHaveBeenCalled();

        act(() => setChoicesMutation.triggerOnSuccess(undefined, undefined));

        expect(invalidateQueries).toHaveBeenCalledWith({queryKey: ['appDraft']});
        expect(screen.getByRole('button', {name: 'Save choices'})).toBeDisabled();

        await chooseOption('Deployment for notify', 'Shared dev');
        await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

        const [lastVariables] = vi.mocked(setChoicesMutation.mutate).mock.lastCall ?? [];

        expect(lastVariables).toStrictEqual({
            acceptedNeedsSha256: 'shown-hash',
            appId: '5',
            choices: {
                agents: [],
                apiCollections: [],
                connections: [],
                projectDeployments: [{id: '91', key: 'notify'}],
                tables: [],
            },
        });

        invalidateQueries.mockRestore();
    });

    describe('when the needs changed since they were shown', () => {
        const refusal = new GraphQLResponseError('The needs of app 5 changed', {
            entityClass: 'App',
            errorKey: 197,
        });

        const changedSentence =
            'The needs of this app changed since you opened them, so your choices were not saved. The new needs are shown above. Check them and save again.';

        it('says so, loads the new needs and sends the choices that still fit with the new hash', async () => {
            const invalidateQueries = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            const {rerender} = render(<AppPreviewTab app={app} />);

            await chooseOption('Data table for requests', 'requests');
            await chooseOption('Deployment for notify', 'Shared dev');
            await chooseOption('Development deployment of this project', 'Billing dev');
            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            act(() => setChoicesMutation.triggerOnError(refusal, undefined));

            expect(screen.getByRole('alert')).toHaveTextContent(changedSentence);
            expect(screen.getByRole('alert').nextElementSibling).toBe(
                screen.getByRole('button', {name: 'Save choices'})
            );
            expect(invalidateQueries).toHaveBeenCalledWith({queryKey: ['appDraft']});
            expect(invalidateQueries).toHaveBeenCalledWith({queryKey: ['appPreview']});

            hoisted.acceptedNeeds = {...hoisted.acceptedNeeds, workflows: []};
            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenLastCalledWith({
                acceptedNeedsSha256: 'new-hash',
                appId: '5',
                choices: {
                    agents: [],
                    apiCollections: [],
                    connections: [],
                    projectDeployments: [],
                    tables: [{id: '40', key: 'requests'}],
                },
            });

            act(() => setChoicesMutation.triggerOnSuccess(undefined, undefined));

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            invalidateQueries.mockRestore();
        });

        it.each([
            ['Data table for requests', 'requests'],
            ['Development deployment of this project', 'Billing dev'],
        ])('says so before a save when they changed after the first pick of %s', async (label, option) => {
            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            const {rerender} = render(<AppPreviewTab app={app} />);

            await chooseOption(label, option);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            expect(screen.getByRole('alert')).toHaveTextContent(
                'The needs of this app changed since you opened them. The new needs are shown above. Check them and save again.'
            );

            await chooseOption('Deployment for notify', 'Shared dev');

            expect(screen.getByRole('alert')).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenLastCalledWith(
                expect.objectContaining({acceptedNeedsSha256: 'new-hash'})
            );

            act(() => setChoicesMutation.triggerOnSuccess(undefined, undefined));

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        });

        it('says so again when they change a second time', async () => {
            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            const {rerender} = render(<AppPreviewTab app={app} />);

            await chooseOption('Data table for requests', 'requests');

            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            const firstAlert = screen.getByRole('alert');

            rerender(<AppPreviewTab app={app} />);

            expect(screen.getByRole('alert')).toBe(firstAlert);

            hoisted.acceptedNeedsSha256 = 'newest-hash';

            rerender(<AppPreviewTab app={app} />);

            expect(screen.getByRole('alert')).not.toBe(firstAlert);
        });

        it('says nothing when the needs change after a save, before the next pick', async () => {
            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            const {rerender} = render(<AppPreviewTab app={app} />);

            await chooseOption('Data table for requests', 'requests');

            act(() => setChoicesMutation.triggerOnSuccess(undefined, undefined));

            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        });

        it.each([
            ['another reason', [new Error('down')]],
            ['changed needs and then for another reason', [refusal, new Error('down')]],
        ])('still says so before the next save when a save failed for %s', async (_label, errors) => {
            const app = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

            const {rerender} = render(<AppPreviewTab app={app} />);

            await chooseOption('Data table for requests', 'requests');

            errors.forEach((error) => act(() => setChoicesMutation.triggerOnError(error, undefined)));

            hoisted.acceptedNeedsSha256 = 'new-hash';

            rerender(<AppPreviewTab app={app} />);

            expect(screen.getByRole('alert')).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Save choices'}));

            expect(setChoicesMutation.mutate).toHaveBeenLastCalledWith(
                expect.objectContaining({acceptedNeedsSha256: 'new-hash'})
            );
        });

        it('says nothing of changed needs for another error', async () => {
            render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

            act(() => setChoicesMutation.triggerOnError(new Error('down'), undefined));

            expect(screen.queryByText(changedSentence)).not.toBeInTheDocument();
        });
    });

    it('has no Development key for an app ByteChef runs', () => {
        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.queryByRole('button', {name: 'Create Development key'})).not.toBeInTheDocument();
    });

    it('creates the Development key of a standalone app and shows it once, and sets its sign-in', async () => {
        hoisted.acceptedNeeds = emptyNeeds;

        render(<AppPreviewTab app={{id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never} />);

        await userEvent.click(screen.getByRole('button', {name: 'Create Development key'}));

        expect(rotateKeyMutation.mutate).toHaveBeenCalledWith({appId: '5'});

        act(() => {
            rotateKeyMutation.triggerOnSuccess(
                {rotateAppPreviewKey: {appInstance: {id: '77', secretKeyHint: 'abcd'}, secretKey: 'secret-key-1'}},
                {appId: '5'}
            );
        });

        expect(screen.getByRole('textbox', {name: 'Secret key'})).toHaveValue('secret-key-1');

        await userEvent.click(screen.getByRole('combobox', {name: 'Sign-in'}));
        await userEvent.click(await screen.findByRole('option', {name: 'Required'}));

        expect(updateUserAuthMutation.mutate).toHaveBeenCalledWith({appId: '5', userAuthMode: 'REQUIRED'});
    });

    it('asks before it replaces a Development key that is in use', async () => {
        hoisted.acceptedNeeds = emptyNeeds;
        hoisted.preview = {...hoisted.preview, appInstance: {...previewInstance, secretKeyHint: 'abcd'}};

        render(<AppPreviewTab app={{id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never} />);

        await userEvent.click(screen.getByRole('button', {name: 'Rotate Development key'}));

        expect(rotateKeyMutation.mutate).not.toHaveBeenCalled();

        const dialog = screen.getByRole('alertdialog', {name: 'Rotate Development key?'});

        await userEvent.click(within(dialog).getByRole('button', {name: 'Rotate key'}));

        expect(rotateKeyMutation.mutate).toHaveBeenCalledWith({appId: '5'});

        act(() => {
            rotateKeyMutation.triggerOnSuccess(
                {rotateAppPreviewKey: {appInstance: {id: '77', secretKeyHint: 'wxyz'}, secretKey: 'secret-key-2'}},
                {appId: '5'}
            );
        });

        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(screen.getByRole('textbox', {name: 'Secret key'})).toHaveValue('secret-key-2');
    });

    it('says which lists could not be loaded instead of offering empty choices', () => {
        projectsHoisted.failing = true;

        hoisted.acceptedNeeds = {
            ...hoisted.acceptedNeeds,
            apiCollections: [{endpoints: [], key: 'orders', name: 'orders'}],
            connections: [
                {
                    actionNames: [],
                    componentName: 'slack',
                    connectionVersion: 1,
                    key: 'chat',
                    proxyAllowedMethods: [],
                    proxyEnabled: false,
                    toolNames: [],
                },
            ],
        };

        render(<AppPreviewTab app={{id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.getAllByText('The projects and their deployments could not be loaded.')).toHaveLength(2);
        expect(screen.getByText('The data tables could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The connections could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The API collections could not be loaded.')).toBeInTheDocument();
        expect(screen.queryByRole('combobox', {name: / for /})).not.toBeInTheDocument();
    });

    it('waits for the projects before telling the workflows of this project from those of others', () => {
        projectsHoisted.loading = true;

        render(<AppPreviewTab app={{id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never} />);

        expect(screen.queryByRole('combobox', {name: 'Deployment for approve'})).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox', {name: 'Deployment for notify'})).not.toBeInTheDocument();
    });
});
