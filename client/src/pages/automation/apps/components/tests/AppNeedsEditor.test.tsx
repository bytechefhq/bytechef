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

const emptyNeeds = {apiCollections: [], connections: [], tables: [], workflows: []};

const hoisted = vi.hoisted(() => ({
    acceptedNeeds: null as Record<string, unknown> | null,
    draftNeeds: undefined as Record<string, unknown> | undefined,
    needsAccepted: true,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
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
            },
        },
        error: null,
        isLoading: false,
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
            ],
        },
    })),
    useUpdateAppNeedsMutation: vi.fn(),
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

const {useAppComponentOperationsQuery, useUpdateAppNeedsMutation} = await import('@/shared/middleware/graphql');

const updateNeedsMutation = stubMutation(vi.mocked(useUpdateAppNeedsMutation));

const byteChefApp = {id: '5', kind: 'BYTECHEF', projectId: '3', workspaceId: '7'} as never;

const standaloneApp = {id: '5', kind: 'STANDALONE', projectId: '3', workspaceId: '7'} as never;

const chooseOption = async (comboboxName: string, optionText: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByRole('option', {name: optionText}));
};

describe('AppNeedsEditor', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        hoisted.draftNeeds = emptyNeeds;
        hoisted.needsAccepted = true;
    });

    it('offers workflows and data tables to an app ByteChef runs, and connections and API collections to a standalone app', () => {
        const {unmount} = render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByRole('button', {name: 'Add data table'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add workflow'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add connection'})).not.toBeInTheDocument();

        unmount();

        render(<AppNeedsEditor app={standaloneApp} />);

        expect(screen.queryByRole('button', {name: 'Add data table'})).not.toBeInTheDocument();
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
            needs: {
                apiCollections: [],
                connections: [],
                tables: [
                    {
                        columns: [
                            {name: 'title', type: 'STRING'},
                            {name: 'owner_id', type: 'NUMBER'},
                        ],
                        key: 'requests',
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
            needs: {...emptyNeeds, workflows: [workflowNeed]},
        });
    });

    it('accepts that an app needs nothing', async () => {
        hoisted.needsAccepted = false;

        render(<AppNeedsEditor app={byteChefApp} />);

        expect(screen.getByText('The app needs nothing from ByteChef.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save and accept needs'}));

        expect(updateNeedsMutation.mutate).toHaveBeenCalledWith({appId: '5', needs: emptyNeeds});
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
});
