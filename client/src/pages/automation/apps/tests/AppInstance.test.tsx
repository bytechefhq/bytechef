import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, onTestFinished, vi} from 'vitest';

import AppInstanceDetail from '../AppInstance';

const hoisted = vi.hoisted(() => ({
    canDeploy: true,
    canManage: true,
}));

vi.mock('@/pages/automation/apps/components/AppInstancePromotionDialog', () => ({
    default: ({appInstance}: {appInstance: {id: string}}) => <div>{`Promotion dialog for ${appInstance.id}`}</div>,
}));

vi.mock('@/pages/automation/apps/hooks/useAppDeployScopes', () => ({
    default: vi.fn(() => () => hoisted.canDeploy),
}));

vi.mock('@/pages/automation/apps/hooks/useAppManageScopes', () => ({
    default: vi.fn(() => () => hoisted.canManage),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppApiCollectionsQuery: vi.fn(() => ({data: {appApiCollections: []}, error: null, isLoading: false})),
    useAppBindableApiCollectionsQuery: vi.fn(() => ({data: {appBindableApiCollections: []}})),
    useAppBindableConnectionsQuery: vi.fn(() => ({data: {appBindableConnections: []}})),
    useAppBindableWorkflowsQuery: vi.fn(() => ({data: {appBindableWorkflows: []}})),
    useAppBindingsQuery: vi.fn(() => ({data: {appBindings: []}, error: null, isLoading: false})),
    useAppComponentOperationsQuery: vi.fn(() => ({data: undefined})),
    useAppDataTablesQuery: vi.fn(() => ({data: {appDataTables: []}, error: null, isLoading: false})),
    useAppDeploymentsQuery: vi.fn(() => ({data: {appDeployments: []}, error: null, isLoading: false})),
    useAppInstanceDeploymentSettingsQuery: vi.fn(() => ({data: undefined})),
    useAppInstanceDeploymentSummaryQuery: vi.fn(() => ({
        data: {appInstance: {currentDeployment: null, deployments: [], id: '21'}},
        isLoading: false,
    })),
    useAppInstanceQuery: vi.fn(() => ({
        data: {
            appInstance: {
                app: {description: 'Shared CRM', id: '5', name: 'group-crm', status: 'ACTIVE'},
                deploymentConnectionId: '31',
                deploymentProviderAvailable: true,
                environmentId: '2',
                hostingTarget: 'SELF_HOSTED',
                id: '21',
                name: 'group-crm-sales',
                secretKeyHint: 'qrstuvwx',
                status: 'ACTIVE',
                url: null,
                workspaceId: '7',
            },
        },
        error: null,
        isLoading: false,
    })),
    useAppInstanceVersionsQuery: vi.fn(() => ({
        data: {appInstanceVersions: [{id: '1', name: 'v1'}]},
        isLoading: false,
    })),
    useAppWorkflowsQuery: vi.fn(() => ({data: {appWorkflows: []}, error: null, isLoading: false})),
    useBindAppApiCollectionMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useBindAppConnectionMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useBindAppDataTableMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useBindAppWorkflowMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useByteChefAppSourceDiffQuery: vi.fn(() => ({data: {byteChefAppSourceDiff: null}, isLoading: false})),
    useCancelAppDeploymentMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useDataTablesQuery: vi.fn(() => ({data: {dataTables: []}, isLoading: false})),
    useDeployAppInstanceMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useGetAssetFilesQuery: vi.fn(() => ({data: {assetFiles: []}, isLoading: false})),
    useRollbackAppInstanceMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useUnbindAppApiCollectionMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useUnbindAppConnectionMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useUnbindAppDataTableMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useUnbindAppWorkflowMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
    useUpdateAppInstanceDeploymentSettingsMutation: vi.fn(() => ({isPending: false, mutate: vi.fn()})),
}));

const renderPage = () =>
    render(
        <MemoryRouter initialEntries={['/automation/apps/instances/21']}>
            <Routes>
                <Route element={<AppInstanceDetail />} path="/automation/apps/instances/:id" />
            </Routes>
        </MemoryRouter>
    );

describe('AppInstanceDetail', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.canDeploy = true;
        hoisted.canManage = true;
    });

    it('loads the instance and renders the three binding tabs and no activity tab', async () => {
        const {useAppInstanceQuery} = await import('@/shared/middleware/graphql');

        renderPage();

        expect(vi.mocked(useAppInstanceQuery)).toHaveBeenCalledWith({id: '21'}, {enabled: true});
        expect(screen.getByRole('tab', {name: /Connections/})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: /API Collections/})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: /Workflows/})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: /Activity/})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Bind Connection'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: /Workflows/}));

        expect(await screen.findByRole('button', {name: 'Bind Workflow'})).toBeInTheDocument();
    });

    it('shows the parent app read-only, without edit controls', () => {
        renderPage();

        const parentApp = screen.getByRole('region', {name: 'App'});

        expect(within(parentApp).getByText('group-crm')).toBeInTheDocument();
        expect(within(parentApp).getByText('Shared CRM')).toBeInTheDocument();
        expect(within(parentApp).queryByRole('button')).not.toBeInTheDocument();
        expect(within(parentApp).queryByRole('switch')).not.toBeInTheDocument();
        expect(within(parentApp).queryByRole('link')).not.toBeInTheDocument();
    });

    it('hides the manage controls without APP_MANAGE in the instance workspace and environment', async () => {
        const useAppManageScopes = (await import('@/pages/automation/apps/hooks/useAppManageScopes')).default;

        hoisted.canManage = false;

        renderPage();

        expect(vi.mocked(useAppManageScopes)).toHaveBeenCalledWith([{environmentId: '2', workspaceId: '7'}]);
        expect(screen.getByRole('tab', {name: /Connections/})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Bind Connection'})).not.toBeInTheDocument();
    });

    it('opens the promote dialog from the instance actions', async () => {
        renderPage();

        expect(screen.queryByText('Promotion dialog for 21')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Promote'}));

        expect(await screen.findByText('Promotion dialog for 21')).toBeInTheDocument();
    });

    it('hides the promote action without APP_DEPLOY', () => {
        hoisted.canDeploy = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'Promote'})).not.toBeInTheDocument();
    });

    it('offers the deployment settings to an APP_MANAGE holder', () => {
        renderPage();

        expect(screen.getByRole('button', {name: 'Deployment'})).toBeInTheDocument();
    });

    it('hides the deployment settings without APP_MANAGE', () => {
        hoisted.canManage = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'Deployment'})).not.toBeInTheDocument();
    });

    it('offers Deploy on the deployments tab with APP_DEPLOY in the instance workspace and environment', async () => {
        const useAppDeployScopes = (await import('@/pages/automation/apps/hooks/useAppDeployScopes')).default;

        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: /Deployments/}));

        expect(await screen.findByRole('button', {name: 'Deploy'})).toBeEnabled();
        expect(vi.mocked(useAppDeployScopes)).toHaveBeenCalledWith([{environmentId: '2', workspaceId: '7'}]);
    });

    it('hides Deploy without APP_DEPLOY', async () => {
        hoisted.canDeploy = false;

        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: /Deployments/}));

        expect(await screen.findByRole('heading', {name: 'No deployments yet'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Deploy'})).not.toBeInTheDocument();
    });

    it('shows an instance run by ByteChef with its source and data tables, without key, URL or connections', async () => {
        const {useAppInstanceQuery} = await import('@/shared/middleware/graphql');

        vi.mocked(useAppInstanceQuery).mockReturnValue({
            data: {
                appInstance: {
                    app: {description: null, id: '5', name: 'requests', status: 'ACTIVE'},
                    deploymentConnectionId: null,
                    deploymentProviderAvailable: true,
                    environmentId: '0',
                    hostingTarget: 'BYTECHEF',
                    id: '21',
                    name: 'requests-dev',
                    secretKeyHint: null,
                    status: 'ACTIVE',
                    url: null,
                    workspaceId: '7',
                },
            },
            error: null,
            isLoading: false,
        } as never);
        onTestFinished(() => {
            vi.mocked(useAppInstanceQuery).mockReset();
        });

        renderPage();

        const instance = screen.getByRole('region', {name: 'Instance'});

        expect(within(instance).getByText('ByteChef')).toBeInTheDocument();
        expect(within(instance).queryByText('URL')).not.toBeInTheDocument();
        expect(within(instance).queryByText('Key hint')).not.toBeInTheDocument();
        expect(screen.getByRole('region', {name: 'Source'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Deployment'})).not.toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: /Connections/})).not.toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: /API Collections/})).not.toBeInTheDocument();
        expect(screen.getByRole('tab', {name: /Data Tables/})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Bind Data Table'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: /Deployments/}));

        expect(await screen.findByRole('heading', {name: 'No deployments yet'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Deploy'})).not.toBeInTheDocument();
    });

    it('keeps the source and binding changes of an app run by ByteChef off its instances outside Development', async () => {
        const {useAppInstanceQuery} = await import('@/shared/middleware/graphql');

        vi.mocked(useAppInstanceQuery).mockReturnValue({
            data: {
                appInstance: {
                    app: {description: null, id: '5', name: 'requests', status: 'ACTIVE'},
                    deploymentConnectionId: null,
                    deploymentProviderAvailable: true,
                    environmentId: '2',
                    hostingTarget: 'BYTECHEF',
                    id: '21',
                    name: 'requests-prod',
                    secretKeyHint: null,
                    status: 'ACTIVE',
                    url: null,
                    workspaceId: '7',
                },
            },
            error: null,
            isLoading: false,
        } as never);
        onTestFinished(() => {
            vi.mocked(useAppInstanceQuery).mockReset();
        });

        renderPage();

        expect(screen.queryByRole('region', {name: 'Source'})).not.toBeInTheDocument();
        expect(screen.getByRole('tab', {name: /Data Tables/})).toBeInTheDocument();
        expect(screen.getByRole('heading', {name: 'No data tables bound'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Bind Data Table'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: /Workflows/}));

        expect(await screen.findByRole('heading', {name: 'No workflows bound'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Bind Workflow'})).not.toBeInTheDocument();
    });
});
