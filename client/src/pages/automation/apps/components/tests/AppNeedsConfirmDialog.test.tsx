import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {toAgentAbilities, toAgentTool, toAppAgent} from '@/pages/automation/apps/tests/appAgentFixtures';
import {AppAgentSource, AppAgentState, AppNeedChoicesInput} from '@/shared/middleware/graphql';
import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {type ComponentProps} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppNeedsConfirmDialog from '../AppNeedsConfirmDialog';

const hoisted = vi.hoisted(() => ({
    agentsFailing: false,
    agentsRefetchFailing: false,
    appInstanceAgents: [] as AppAgentType[],
    bindableAgents: [] as Record<string, unknown>[],
    bindableAgentsFailing: false,
    dataTables: [] as {baseName: string; columns: {name: string; type: string}[]; id: string}[],
    failing: false,
    getInstanceAgents: undefined as ((choices?: AppNeedChoicesInput) => AppAgentType[]) | undefined,
    listScopes: {
        apiCollections: true,
        connections: true,
        editTables: true,
        failed: false,
        loading: false,
        projectDeployments: true,
        projects: true,
        tables: true,
    },
    refetchBindableAgents: vi.fn(),
    refetchInstanceAgents: vi.fn(),
}));

vi.mock('@/pages/automation/apps/hooks/useAppNeedListScopes', () => ({
    default: vi.fn(() => hoisted.listScopes),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppAgentsQuery: vi.fn(() => ({data: undefined, isError: false})),
    useAppBindableAgentsQuery: vi.fn(() => ({
        data: hoisted.bindableAgentsFailing ? undefined : {appBindableAgents: hoisted.bindableAgents},
        isError: hoisted.bindableAgentsFailing,
        refetch: hoisted.refetchBindableAgents,
    })),
    useAppConfirmedNeedsQuery: vi.fn(() => ({
        data: {
            appConfirmedNeeds: {
                appInstanceId: '13',
                needs: [
                    {
                        fillingId: null,
                        key: 'approve',
                        kind: 'WORKFLOW',
                        need: {projectUuid: 'project-3', workflowUuid: 'approve-old'},
                        needHash: 'hash-approve-old',
                        usedByLiveVersion: true,
                    },
                ],
            },
        },
    })),
    useAppInstanceAgentsQuery: vi.fn(({choices}: {choices?: AppNeedChoicesInput}) =>
        hoisted.agentsFailing
            ? {data: undefined, isError: true, refetch: hoisted.refetchInstanceAgents}
            : {
                  data: {appInstanceAgents: hoisted.getInstanceAgents?.(choices) ?? hoisted.appInstanceAgents},
                  isError: hoisted.agentsRefetchFailing,
                  refetch: hoisted.refetchInstanceAgents,
              }
    ),
    useConfirmAppNeedsMutation: vi.fn(),
    useDataTablesQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options?.enabled === false || hoisted.failing ? undefined : {dataTables: hoisted.dataTables},
        isError: hoisted.failing,
    })),
}));

vi.mock('@/shared/queries/automation/projects.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projects.queries')),
    useGetWorkspaceProjectsQuery: vi.fn(() => ({
        data: hoisted.failing
            ? undefined
            : [
                  {id: 3, name: 'Billing', uuid: 'project-3'},
                  {id: 4, name: 'Shared', uuid: 'project-4'},
                  {id: 5, name: 'Reports', uuid: 'project-5'},
              ],
        isError: hoisted.failing,
    })),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectDeployments.queries')),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(() => ({
        data: [
            {id: 90, name: 'Billing Production', projectId: 3},
            {id: 91, name: 'Shared Production', projectId: 4},
            {id: 93, name: 'Reports Production', projectId: 5},
            {id: 94, name: 'Reports EU', projectId: 5},
        ],
    })),
}));

vi.mock('@/shared/queries/automation/connections.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/connections.queries')),
    useGetWorkspaceConnectionsQuery: vi.fn(() => ({
        data: hoisted.failing
            ? undefined
            : [
                  {componentName: 'slack', id: 5, name: 'Team Slack'},
                  {componentName: 'gmail', id: 6, name: 'Team Mail'},
              ],
        isError: hoisted.failing,
    })),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: vi.fn(() => ({
        data: hoisted.failing ? undefined : [],
        isError: hoisted.failing,
    })),
}));

const {
    AppHostingTarget,
    AppNeedKind,
    AppUserAuthMode,
    useAppInstanceAgentsQuery,
    useConfirmAppNeedsMutation,
    useDataTablesQuery,
} = await import('@/shared/middleware/graphql');

const OTHER_DEPLOYMENT_TEXT = 'The deployment that is chosen for this agent can have other tools.';

const bindableAgent = (
    projectDeploymentId: string,
    projectDeploymentName: string,
    workflowUuid = 'support-agent',
    projectUuid = 'project-4'
) => ({projectDeploymentId, projectDeploymentName, projectName: 'Shared', projectUuid, workflowUuid});

const confirmMutation = stubMutation(vi.mocked(useConfirmAppNeedsMutation));

const appInstance: ComponentProps<typeof AppNeedsConfirmDialog>['appInstance'] = {
    app: {id: '2', name: 'Customer portal'},
    environmentId: '2',
    hostingTarget: AppHostingTarget.Bytechef,
    id: '13',
    userAuthMode: AppUserAuthMode.None,
    workspaceId: '7',
};

const standaloneInstance = {...appInstance, hostingTarget: AppHostingTarget.Vercel};

const workflowNeed = (key: string, projectUuid: string) => ({
    key,
    kind: AppNeedKind.Workflow,
    label: `workflow ${key}`,
    linkColumn: null,
    need: {inputSchema: null, outputSchema: null, projectUuid, workflowUuid: `${key}-workflow`},
    needHash: `hash-${key}`,
});

const TABLE_NEED = {
    key: 'stock',
    kind: AppNeedKind.Table,
    label: 'table stock',
    linkColumn: null,
    need: {columns: {}, operations: ['READ'], tableName: 'inventory', writableColumns: []},
    needHash: 'hash-stock',
};

const CONNECTION_NEED = {
    key: 'chat',
    kind: AppNeedKind.Connection,
    label: 'connection chat',
    linkColumn: null,
    need: {actionNames: ['sendMessage'], componentName: 'slack', connectionVersion: 1},
    needHash: 'hash-chat',
};

const FIRST_NEEDS = [
    workflowNeed('approve', 'project-3'),
    workflowNeed('notify', 'project-4'),
    TABLE_NEED,
    CONNECTION_NEED,
];

const renderDialog = (
    canManage: boolean,
    missingNeeds: ComponentProps<typeof AppNeedsConfirmDialog>['missingNeeds'] = FIRST_NEEDS,
    shownAppInstance = appInstance
) =>
    render(
        <AppNeedsConfirmDialog
            appInstance={shownAppInstance}
            canManage={canManage}
            missingNeeds={missingNeeds}
            onOpenChange={vi.fn()}
            projectId={3}
            projectVersion={8}
        />
    );

const chooseOption = async (comboboxName: string, optionText: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByText(optionText));
};

const NOT_LOADED_TEXT = 'The needs can be confirmed when what the agents can do is shown here. It could not be loaded.';

describe('AppNeedsConfirmDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        hoisted.dataTables = [
            {baseName: 'orders', columns: [], id: '41'},
            {baseName: 'Inventory', columns: [], id: '40'},
            {baseName: 'stock', columns: [], id: '42'},
        ];
        hoisted.agentsFailing = false;
        hoisted.bindableAgentsFailing = false;
        hoisted.agentsRefetchFailing = false;
        hoisted.appInstanceAgents = [];
        hoisted.bindableAgents = [bindableAgent('91', 'Shared Production')];
        hoisted.getInstanceAgents = undefined;
        hoisted.failing = false;
        hoisted.listScopes = {
            apiCollections: true,
            connections: true,
            editTables: true,
            failed: false,
            loading: false,
            projectDeployments: true,
            projects: true,
            tables: true,
        };

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }
    });

    describe('with agents', () => {
        const agentNeed = (key: string, projectUuid: string) => ({
            ...workflowNeed(key, projectUuid),
            kind: AppNeedKind.Agent,
            label: `agent ${key}`,
            need: {label: `${key} agent`, projectUuid, workflowUuid: `${key}-agent`},
        });

        it('confirms an agent of the own project without a choice and another one with its deployment', async () => {
            renderDialog(true, [agentNeed('dunning', 'project-3'), agentNeed('support', 'project-4')]);

            const ownItem = screen.getByRole('listitem', {name: 'agent "dunning"'});

            expect(within(ownItem).getByText('Runs in this deployment.')).toBeInTheDocument();
            expect(within(ownItem).queryByRole('combobox')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
            expect(
                screen.getByText('The agent is in the project Shared: choose its deployment in Production.')
            ).toBeInTheDocument();

            await chooseOption('Agent deployment for "support"', 'Shared Production');
            await userEvent.click(screen.getByRole('button', {name: 'Confirm'}));

            expect(confirmMutation.mutate).toHaveBeenCalledWith({
                appInstanceId: '13',
                choices: {
                    agents: [{id: '91', key: 'support'}],
                    apiCollections: [],
                    connections: [],
                    projectDeployments: [],
                    tables: [],
                },
                projectVersion: 8,
            });
        });

        it('confirms an app that misses only an agent of its own project', async () => {
            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            await userEvent.click(screen.getByRole('button', {name: 'Confirm'}));

            expect(confirmMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({choices: expect.objectContaining({agents: []})})
            );
        });

        it.each([true, false])('shows what the agent can do, also to a person who may not confirm: %s', (canManage) => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    abilities: toAgentAbilities({source: AppAgentSource.Published}),
                    key: 'dunning',
                    projectUuid: 'project-3',
                    workflowUuid: 'dunning-agent',
                }),
            ];

            renderDialog(canManage, [agentNeed('dunning', 'project-3')]);

            const ownItem = screen.getByRole('listitem', {name: 'agent "dunning"'});

            expect(within(ownItem).getByText('Support agent')).toBeInTheDocument();
            expect(within(ownItem).getByText('Slack: Send message')).toBeInTheDocument();
            expect(within(ownItem).queryByText(OTHER_DEPLOYMENT_TEXT)).not.toBeInTheDocument();
            expect(useAppInstanceAgentsQuery).toHaveBeenLastCalledWith(
                {appInstanceId: '13', choices: {agents: [], projectDeployments: []}, projectVersion: 8},
                {enabled: true}
            );
        });

        it('shows the tools of the deployment that is chosen', async () => {
            hoisted.bindableAgents = [
                bindableAgent('91', 'Shared Production'),
                bindableAgent('92', 'Shared EU'),
                bindableAgent('93', 'Reports Production', 'reports-agent'),
            ];
            hoisted.getInstanceAgents = (choices) => [
                toAppAgent({
                    abilities: toAgentAbilities({
                        source: choices?.agents?.length ? AppAgentSource.Deployed : AppAgentSource.Published,
                        tools: [toAgentTool({label: `Tool of ${choices?.agents?.[0]?.id ?? 'the published version'}`})],
                    }),
                    workflowUuid: 'support-agent',
                }),
            ];

            renderDialog(true, [agentNeed('support', 'project-4')]);

            expect(screen.getByText('Choose a deployment to see what the agent can do there.')).toBeInTheDocument();
            expect(screen.queryByText('Tool of the published version')).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('combobox', {name: 'Agent deployment for "support"'}));

            expect(screen.queryByText('Reports Production')).not.toBeInTheDocument();

            await userEvent.click(await screen.findByText('Shared Production'));

            expect(screen.getByText('Tool of 91')).toBeInTheDocument();

            await chooseOption('Agent deployment for "support"', 'Shared EU');

            expect(screen.getByText('Tool of 92')).toBeInTheDocument();
            expect(screen.queryByText('Tool of 91')).not.toBeInTheDocument();
        });

        it('says that no deployment runs the agent when each one has it switched off', () => {
            hoisted.bindableAgents = [];

            renderDialog(true, [agentNeed('support', 'project-4')]);

            expect(
                screen.getByText(
                    'No switched-on deployment of the project Shared in Production runs this agent for you to choose.'
                )
            ).toBeInTheDocument();
            expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
        });

        it('tells a person who may not confirm that the chosen deployment can have other tools', () => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    abilities: toAgentAbilities({source: AppAgentSource.Published}),
                    workflowUuid: 'support-agent',
                }),
            ];

            renderDialog(false, [agentNeed('support', 'project-4')]);

            expect(screen.getByText('Slack: Send message')).toBeInTheDocument();
            expect(screen.getByText(OTHER_DEPLOYMENT_TEXT)).toBeInTheDocument();
        });

        it('does not confirm an own agent that is gone', () => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    abilities: toAgentAbilities({state: AppAgentState.Unavailable, tools: []}),
                    key: 'dunning',
                    projectUuid: 'project-3',
                    workflowUuid: 'dunning-agent',
                }),
            ];

            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            expect(screen.getByText('This agent is not available.')).toBeInTheDocument();
            expect(screen.queryByText('Runs in this deployment.')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
        });

        it('does not confirm what it could not load and offers to load it again', async () => {
            hoisted.agentsFailing = true;

            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            expect(screen.getByText('What this agent can do could not be loaded.')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
            expect(screen.getByRole('alert')).toHaveTextContent(NOT_LOADED_TEXT);

            await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

            expect(hoisted.refetchInstanceAgents).toHaveBeenCalledTimes(1);
        });

        it('loads the deployments of agents again too when they could not be loaded', async () => {
            hoisted.agentsFailing = true;
            hoisted.bindableAgentsFailing = true;

            renderDialog(true, [agentNeed('support', 'project-4')]);

            await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

            expect(hoisted.refetchInstanceAgents).toHaveBeenCalledTimes(1);
            expect(hoisted.refetchBindableAgents).toHaveBeenCalledTimes(1);
        });

        it('does not confirm an agent whose list could not be loaded again', () => {
            hoisted.agentsRefetchFailing = true;

            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
            expect(screen.getByRole('button', {name: 'Try again'})).toBeInTheDocument();
        });

        it('does not confirm an agent whose definition could not be read', async () => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    abilities: toAgentAbilities({state: AppAgentState.Unreadable, tools: []}),
                    key: 'dunning',
                    projectUuid: 'project-3',
                    workflowUuid: 'dunning-agent',
                }),
            ];

            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();

            await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

            expect(hoisted.refetchInstanceAgents).toHaveBeenCalledTimes(1);
        });

        it('confirms an agent that the person cannot see', () => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    abilities: toAgentAbilities({state: AppAgentState.Hidden, tools: []}),
                    key: 'dunning',
                    projectUuid: 'project-3',
                    workflowUuid: 'dunning-agent',
                }),
            ];

            renderDialog(true, [agentNeed('dunning', 'project-3')]);

            expect(screen.getByRole('button', {name: 'Confirm'})).toBeEnabled();
            expect(screen.queryByRole('button', {name: 'Try again'})).not.toBeInTheDocument();
        });

        it('offers nothing to try again to a person who may not confirm', () => {
            hoisted.agentsFailing = true;

            renderDialog(false, [agentNeed('dunning', 'project-3')]);

            expect(screen.queryByRole('button', {name: 'Try again'})).not.toBeInTheDocument();
        });

        it('says that the person cannot see an agent that is not in the answer', () => {
            renderDialog(true, [agentNeed('dunning', 'project-3'), workflowNeed('approve', 'project-3')]);

            expect(screen.getAllByText('You cannot see what this agent can do.')).toHaveLength(1);
        });

        it('shows what an agent can do that the app calls as a workflow', () => {
            hoisted.appInstanceAgents = [
                toAppAgent({
                    key: 'approve',
                    projectUuid: 'project-3',
                    usedAsWorkflow: true,
                    workflowUuid: 'approve-workflow',
                }),
            ];

            renderDialog(true, [workflowNeed('approve', 'project-3')]);

            expect(screen.getByText('Slack: Send message')).toBeInTheDocument();
        });
    });

    describe('with a link column', () => {
        const readSentence = "With each row, the app also shows name of its entry in 'customers' (column 'customer').";

        const writeSentence =
            "Everyone who can use the app can search and see every entry in 'customers' (name), to choose one.";

        const movedSentence =
            "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.";

        const toLinkedNeed = (
            operations: string[],
            writableColumns: string[] = [],
            linkColumn: string | null = null
        ) => ({
            ...TABLE_NEED,
            linkColumn,
            need: {
                ...TABLE_NEED.need,
                columns: {customer: 'LINK'},
                links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                operations,
                writableColumns,
            },
        });

        it.each([
            [['READ'], [], [readSentence], [writeSentence]],
            [['READ', 'CREATE'], ['customer'], [readSentence, writeSentence], []],
            [['UPDATE'], ['customer'], [writeSentence], [readSentence]],
            [['CREATE'], [], [], [readSentence, writeSentence]],
        ])(
            'says under the table only what the link opens (%s, writable: %s)',
            (operations, writableColumns, sentences, missingSentences) => {
                renderDialog(true, [toLinkedNeed(operations, writableColumns)]);

                const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

                sentences.forEach((sentence) => expect(within(tableNeed).getByText(sentence)).toBeInTheDocument());
                missingSentences.forEach((sentence) =>
                    expect(within(tableNeed).queryByText(sentence)).not.toBeInTheDocument()
                );
                expect(within(tableNeed).queryByText(movedSentence)).not.toBeInTheDocument();
            }
        );

        it('says that the link moved', () => {
            renderDialog(true, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(movedSentence).parentElement).toHaveClass('text-content-warning-primary');
            expect(screen.getByText(/so someone has to confirm them again\.$/)).toBeInTheDocument();
            expect(screen.queryByText(/nobody confirmed them there yet/)).not.toBeInTheDocument();
        });

        it('says the same when the tables cannot be listed and to a person who may not confirm', () => {
            hoisted.listScopes = {...hoisted.listScopes, tables: false};

            const {unmount} = renderDialog(true, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(readSentence)).toBeInTheDocument();
            expect(screen.getByText(movedSentence)).toBeInTheDocument();

            unmount();

            renderDialog(false, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(readSentence)).toBeInTheDocument();
            expect(screen.getByText(movedSentence)).toBeInTheDocument();
        });
    });

    describe('for a standalone app', () => {
        const visitorSentence = 'Whoever the app lets in can see these rows.';

        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const toTableNeed = (overrides: Record<string, unknown>) => ({
            ...TABLE_NEED,
            need: {...TABLE_NEED.need, ...overrides},
        });

        it.each([true, false])('says under the table who reaches its rows (manager: %s)', (canManage) => {
            renderDialog(canManage, [TABLE_NEED], standaloneInstance);

            const text = within(screen.getByRole('listitem', {name: 'table "stock"'})).getByText(visitorSentence);

            expect(text.parentElement).toHaveClass('text-content-warning-primary');
            expect(
                text.compareDocumentPosition(
                    screen.getAllByRole('button', {name: canManage ? 'Confirm' : 'Close'}).at(-1)!
                ) & Node.DOCUMENT_POSITION_FOLLOWING
            ).toBeTruthy();
        });

        it('says that a table needs sign-in, and still lets a manager confirm it', async () => {
            renderDialog(true, [toTableNeed({ownerColumn: 'owner_id'})], standaloneInstance);

            expect(screen.getByText(signInSentence)).toBeInTheDocument();
            expect(screen.queryByText(visitorSentence)).not.toBeInTheDocument();

            await chooseOption('Data table for "stock"', 'stock');

            expect(screen.getByRole('button', {name: 'Confirm'})).toBeEnabled();
        });

        it.each([AppUserAuthMode.Optional, AppUserAuthMode.Required])(
            'does not ask for sign-in while it is %s',
            (userAuthMode) => {
                renderDialog(true, [toTableNeed({ownerColumn: 'owner_id'})], {...standaloneInstance, userAuthMode});

                expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
            }
        );

        it('says both of a table that stores who calls', () => {
            renderDialog(true, [toTableNeed({serverSetValues: {created_by: {type: 'CALLER_ID'}}})], standaloneInstance);

            expect(screen.getByText(visitorSentence)).toBeInTheDocument();
            expect(screen.getByText(signInSentence)).toBeInTheDocument();
        });

        it.each([true, false])(
            'says that whoever the app lets in can search a linked table, also after the link moved (manager: %s)',
            (canManage) => {
                const linkedNeed = {
                    ...toTableNeed({
                        columns: {customer: 'LINK'},
                        links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                        operations: ['CREATE'],
                        writableColumns: ['customer'],
                    }),
                    linkColumn: 'customer',
                };

                renderDialog(canManage, [linkedNeed], standaloneInstance);

                expect(screen.getByText('Whoever the app lets in can add rows to this table.')).toBeInTheDocument();
                expect(
                    screen.getByText(
                        "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one."
                    )
                ).toBeInTheDocument();
                expect(screen.getByText(/^The column 'customer' no longer links to the table/)).toBeInTheDocument();
            }
        );

        it('says nothing about visitors or sign-in for an app ByteChef runs', () => {
            renderDialog(true, [toTableNeed({serverSetValues: {created_by: {type: 'CALLER_ID'}}})]);

            expect(screen.queryByText(visitorSentence)).not.toBeInTheDocument();
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it.each([
            [
                {editTables: false, tables: false},
                ['READ'],
                'You need the right to see data tables in Production to connect one to this app.',
            ],
            [
                {editTables: false, tables: true},
                ['UPDATE'],
                'The app writes to this table, so you need the right to edit data tables in Production to connect it.',
            ],
        ])('names the right that is missing with %o for %s', (scopes, operations, sentence) => {
            hoisted.listScopes = {...hoisted.listScopes, ...scopes};

            renderDialog(true, [toTableNeed({operations})], standaloneInstance);

            expect(screen.getByText(sentence)).toBeInTheDocument();
            expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
        });

        it.each([
            [{failed: false, loading: true}, 'Loading…'],
            [{failed: true, loading: false}, 'The data tables could not be loaded.'],
        ])('names no missing right while it does not know the rights (%o)', (state, text) => {
            hoisted.listScopes = {...hoisted.listScopes, editTables: false, tables: false, ...state};

            const {unmount} = renderDialog(true, [TABLE_NEED], standaloneInstance);

            expect(screen.getByText(text)).toBeInTheDocument();
            expect(screen.queryByText(/you need the right/i)).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();

            unmount();

            renderDialog(true, [TABLE_NEED]);

            expect(screen.getByText('You cannot list tables here.')).toBeInTheDocument();
        });

        it('needs no right to edit tables for a table the app only reads, or for an app ByteChef runs', () => {
            hoisted.listScopes = {...hoisted.listScopes, editTables: false};

            const {unmount} = renderDialog(true, [TABLE_NEED], standaloneInstance);

            expect(screen.getByRole('combobox', {name: 'Data table for "stock"'})).toBeInTheDocument();

            unmount();

            renderDialog(true, [toTableNeed({operations: ['UPDATE']})]);

            expect(screen.getByRole('combobox', {name: 'Data table for "stock"'})).toBeInTheDocument();
        });
    });

    describe('with a file column', () => {
        const addSentence = "People can add a file to 'photo'. Files are not checked for viruses.";

        const openSentence = 'Whoever the app lets in can open these files.';

        const ownSentence = 'Through this use of the table, only the person whose row it is can open the file.';

        const rowSentence = 'Everyone who can see a row can also open its file.';

        const toFileNeed = (overrides: Record<string, unknown> = {}) => ({
            ...TABLE_NEED,
            need: {...TABLE_NEED.need, columns: {owner_id: 'NUMBER', photo: 'FILE'}, ...overrides},
        });

        it.each([
            [standaloneInstance, openSentence, true],
            [appInstance, rowSentence, true],
            [standaloneInstance, openSentence, false],
            [appInstance, rowSentence, false],
        ])('warns who can open the files, hosting target %#', (shownAppInstance, sentence, canManage) => {
            renderDialog(canManage, [toFileNeed()], shownAppInstance);

            const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

            expect(within(tableNeed).getByText(sentence).parentElement).toHaveClass('text-content-warning-primary');
            expect(within(tableNeed).queryByText(addSentence)).not.toBeInTheDocument();
        });

        it.each([standaloneInstance, appInstance])(
            'notes that only the person of a row can open its file, hosting target %#',
            (shownAppInstance) => {
                renderDialog(true, [toFileNeed({ownerColumn: 'owner_id'})], shownAppInstance);

                expect(screen.getByText(ownSentence).parentElement).not.toHaveClass('text-content-warning-primary');
                expect(screen.queryByText(openSentence)).not.toBeInTheDocument();
                expect(screen.queryByText(rowSentence)).not.toBeInTheDocument();
            }
        );

        it.each([standaloneInstance, appInstance])(
            'warns that files are not checked for viruses, hosting target %#',
            (shownAppInstance) => {
                renderDialog(
                    true,
                    [toFileNeed({operations: ['CREATE'], writableColumns: ['photo']})],
                    shownAppInstance
                );

                expect(screen.getByText(addSentence).parentElement).toHaveClass('text-content-warning-primary');
                expect(screen.queryByText(openSentence)).not.toBeInTheDocument();
                expect(screen.queryByText(rowSentence)).not.toBeInTheDocument();
            }
        );
    });

    it('works from the needs of the version on a first confirmation and chooses nothing by itself', async () => {
        renderDialog(true);

        const dialog = screen.getByRole('dialog');

        expect(within(dialog).getByText(/Version V8 of Customer portal needs these in Production/)).toBeInTheDocument();
        expect(
            within(dialog).getByText(
                'Confirming gives the app what you choose at once. The version that is online now may use it too, wherever its own needs fit within it.'
            )
        ).toBeInTheDocument();

        expect(
            within(within(dialog).getByRole('listitem', {name: 'workflow "approve"'})).getByText(
                'Runs in this deployment.'
            )
        ).toBeInTheDocument();

        const notifyNeed = within(dialog).getByRole('listitem', {name: 'workflow "notify"'});

        expect(within(notifyNeed).getByText('Suggested: Shared Production')).toBeInTheDocument();
        expect(within(notifyNeed).getByRole('combobox', {name: 'Deployment for "notify"'})).toHaveTextContent(/Select/);

        const tableNeed = within(dialog).getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText('Suggested: Inventory')).toBeInTheDocument();
        expect(within(tableNeed).getByRole('combobox', {name: 'Data table for "stock"'})).toHaveTextContent(/Select/);

        expect(within(dialog).getByRole('button', {name: 'Confirm'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Connection for "chat"'}));

        expect(await screen.findByText('Team Slack')).toBeInTheDocument();
        expect(screen.queryByText('Team Mail')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('Team Slack'));

        await chooseOption('Data table for "stock"', 'Inventory');
        await chooseOption('Deployment for "notify"', 'Shared Production');

        await userEvent.click(within(dialog).getByRole('button', {name: 'Confirm'}));

        expect(confirmMutation.mutate).toHaveBeenCalledWith({
            appInstanceId: '13',
            choices: {
                agents: [],
                apiCollections: [],
                connections: [{id: '5', key: 'chat'}],
                projectDeployments: [{id: '91', key: 'notify'}],
                tables: [{id: '40', key: 'stock'}],
            },
            projectVersion: 8,
        });
    });

    it('asks for a deployment of the other project when the version moved a workflow there, whatever was confirmed before', async () => {
        renderDialog(true, [workflowNeed('approve', 'project-5')]);

        const approveNeed = screen.getByRole('listitem', {name: 'workflow "approve"'});

        expect(within(approveNeed).queryByText('Runs in this deployment.')).not.toBeInTheDocument();
        expect(
            within(approveNeed).getByText(
                'The workflow is in the project Reports: choose its deployment in Production.'
            )
        ).toBeInTheDocument();
        expect(within(approveNeed).queryByText(/Suggested:/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Deployment for "approve"'}));

        expect(await screen.findByText('Reports EU')).toBeInTheDocument();
        expect(screen.queryByText('Billing Production')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('Reports EU'));

        await userEvent.click(screen.getByRole('button', {name: 'Confirm'}));

        expect(confirmMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                choices: expect.objectContaining({projectDeployments: [{id: '94', key: 'approve'}]}),
            })
        );
    });

    it('says the tables cannot be listed instead of offering an empty picker', () => {
        hoisted.listScopes = {...hoisted.listScopes, tables: false};

        renderDialog(true, [TABLE_NEED]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText('You cannot list tables here.')).toBeInTheDocument();
        expect(within(tableNeed).queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            expect.anything(),
            expect.objectContaining({enabled: false})
        );
    });

    it('says what to do when the environment has no data table', () => {
        hoisted.dataTables = [];

        renderDialog(true, [TABLE_NEED]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(
            within(tableNeed).getByText(
                'No data table in Production has the columns this app needs. Promote the table to Production first, or create it there.'
            )
        ).toBeInTheDocument();
        expect(within(tableNeed).queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
    });

    it.each([
        ['the name', [{name: 'amount', type: 'STRING'}]],
        ['the type', [{name: 'quantity', type: 'STRING'}]],
    ])('says what to do when no data table has the needed column by %s', (_difference, columns) => {
        hoisted.dataTables = [{baseName: 'Inventory', columns, id: '40'}];

        renderDialog(true, [{...TABLE_NEED, need: {...TABLE_NEED.need, columns: {quantity: 'NUMBER'}}}]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText(/^No data table in Production has the columns/)).toBeInTheDocument();
        expect(within(tableNeed).getByRole('combobox', {name: 'Data table for "stock"'})).toBeInTheDocument();
        expect(within(tableNeed).queryByText(/Suggested:/)).not.toBeInTheDocument();
    });

    it('offers the data tables without a note when one has the needed columns, whatever the case of their names', () => {
        hoisted.dataTables = [{baseName: 'Inventory', columns: [{name: 'Quantity', type: 'NUMBER'}], id: '40'}];

        renderDialog(true, [{...TABLE_NEED, need: {...TABLE_NEED.need, columns: {quantity: 'NUMBER'}}}]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).queryByText(/^No data table in/)).not.toBeInTheDocument();
        expect(within(tableNeed).getByText('Suggested: Inventory')).toBeInTheDocument();
    });

    it('does not speak of a promotion in Development, where tables start', () => {
        hoisted.dataTables = [];

        renderDialog(true, [TABLE_NEED], {...appInstance, environmentId: '0'});

        expect(
            screen.getByText('No data table in Development has the columns this app needs. Create it there first.')
        ).toBeInTheDocument();
    });

    it('says which lists could not be loaded instead of loading forever or offering an empty picker', () => {
        hoisted.failing = true;

        renderDialog(true, [
            workflowNeed('notify', 'project-4'),
            TABLE_NEED,
            CONNECTION_NEED,
            {
                key: 'orders',
                kind: AppNeedKind.ApiCollection,
                label: 'API collection orders',
                linkColumn: null,
                need: {endpoints: [], name: 'orders'},
                needHash: 'hash-orders',
            },
        ]);

        const notifyNeed = screen.getByRole('listitem', {name: 'workflow "notify"'});

        expect(
            within(notifyNeed).getByText('The projects and their deployments could not be loaded.')
        ).toBeInTheDocument();
        expect(screen.getByText('The data tables could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The connections could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The API collections could not be loaded.')).toBeInTheDocument();
        expect(screen.queryByText('Loading…')).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
    });

    it.each([true, false])('keeps what it says inside the body of the dialog, canManage %s', (canManage) => {
        renderDialog(canManage);

        const dialogBody = screen.getByRole('dialog').querySelector('[data-slot="dialog-body"]');

        expect(dialogBody).toContainElement(screen.getByRole('list'));
        expect(dialogBody).toContainElement(
            screen.getByText(canManage ? /^Confirming gives the app/ : /^Only someone who may manage apps/)
        );
    });

    it('shows someone without APP_MANAGE the needs and who can confirm them, and asks for nothing to choose from', () => {
        renderDialog(false);

        const dialog = screen.getByRole('dialog');

        expect(within(dialog).getByRole('listitem', {name: 'table "stock"'})).toBeInTheDocument();
        expect(
            within(dialog).getByText(
                'Only someone who may manage apps in Production can confirm them: a workspace admin there, or a member whose role includes APP_MANAGE there.'
            )
        ).toBeInTheDocument();
        expect(within(dialog).queryByRole('button', {name: 'Confirm'})).not.toBeInTheDocument();
        expect(within(dialog).queryByRole('combobox')).not.toBeInTheDocument();
        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            expect.anything(),
            expect.objectContaining({enabled: false})
        );
    });
});
