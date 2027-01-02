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
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppPreviewTab from '../AppPreviewTab';

const emptyNeeds = {apiCollections: [], connections: [], tables: [], workflows: []};

const {RENAMED_LINK_COLUMNS} = vi.hoisted(() => ({
    RENAMED_LINK_COLUMNS: [
        {link: {targetDataTableName: 'clients'}, name: 'customer', type: 'LINK'},
        {link: {targetDataTableName: 'suppliers'}, name: 'supplier', type: 'LINK'},
    ],
}));

const hoisted = vi.hoisted(() => ({
    acceptedNeeds: undefined as Record<string, unknown> | undefined,
    preview: undefined as Record<string, unknown> | undefined,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppDraftQuery: vi.fn(() => ({data: {appDraft: {acceptedNeeds: hoisted.acceptedNeeds, appId: '5'}}})),
    useAppPreviewQuery: vi.fn(() => ({data: {appPreview: hoisted.preview}, error: null, isLoading: false})),
    useAppUserAuthAvailableQuery: vi.fn(() => ({data: {appUserAuthAvailable: true}, isLoading: false})),
    useDataTablesQuery: vi.fn(() =>
        projectsHoisted.failing
            ? {data: undefined, isError: true}
            : {data: {dataTables: [{baseName: 'requests', columns: RENAMED_LINK_COLUMNS, id: '40'}]}}
    ),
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
        projectsHoisted.failing ? {data: undefined, isError: true} : {data: []}
    ),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: vi.fn(() => (projectsHoisted.failing ? {data: undefined, isError: true} : {data: []})),
}));

const {useRotateAppPreviewKeyMutation, useSetAppPreviewChoicesMutation, useUpdateAppPreviewUserAuthMutation} =
    await import('@/shared/middleware/graphql');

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
            appId: '5',
            choices: {
                apiCollections: [],
                connections: [],
                projectDeployments: [{id: '91', key: 'notify'}],
                tables: [{id: '40', key: 'requests'}],
            },
            workflowProjectDeploymentId: '90',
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
                appId: '5',
                choices: {
                    apiCollections: [],
                    connections: [],
                    projectDeployments: [],
                    tables: [{id: '40', key: 'requests'}],
                },
            });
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
