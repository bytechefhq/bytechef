import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {
    fireEvent,
    mockScrollIntoView,
    render,
    screen,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode, useState} from 'react';
import {Link, MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppDetail from '../App';

const {useAppPreviewQuery, useMyWorkspaceScopesQuery} = await import('@/shared/middleware/graphql');

const hoisted = vi.hoisted(() => ({
    kind: 'BYTECHEF',
    name: 'Invoice approvals',
    navigate: vi.fn(),
    prepareAppIcon: vi.fn(async (file: File) => file),
    scopes: ['APP_VIEW', 'APP_MANAGE'] as string[],
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => hoisted.navigate,
}));

vi.mock('@/pages/automation/apps/appIcon', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/pages/automation/apps/appIcon')>()),
    prepareAppIcon: hoisted.prepareAppIcon,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppCategoriesQuery: vi.fn(() => ({data: {appCategories: []}, isLoading: false})),
    useAppPreviewQuery: vi.fn(() => ({
        data: {appPreview: {appInstance: {environmentId: '0', id: '77', workspaceId: '7'}}},
    })),
    useAppQuery: vi.fn(({id}: {id: string}) => ({
        data: {
            app: {
                description: 'Approves invoices',
                id,
                instances: [],
                kind: hoisted.kind,
                name: hoisted.name,
                ownerUserId: '1',
                projectId: '3',
                status: 'ACTIVE',
                workspaceId: '7',
            },
        },
        dataUpdatedAt: 1,
        error: null,
        isLoading: false,
    })),
    useAppTagsQuery: vi.fn(() => ({data: {appTags: []}})),
    useMyWorkspaceScopesQuery: vi.fn(() => ({data: {myWorkspaceScopes: hoisted.scopes}})),
}));

vi.mock('@/pages/automation/project/hooks/useProjectOfItem', () => ({
    default: () => ({id: 3, name: 'Billing', workspaceId: 7}),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectWorkflows.queries')),
    useGetProjectWorkflowsQuery: vi.fn(() => ({data: [{label: 'Approve', projectWorkflowId: 31}]})),
}));

vi.mock('@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar', () => ({
    default: ({currentAppId, projectId}: {currentAppId?: string; projectId: number}) => (
        <aside>{`Sidebar of project ${projectId} at app ${currentAppId}`}</aside>
    ),
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectBreadcrumb', () => ({
    default: ({itemSelect}: {itemSelect: ReactNode}) => <nav>{itemSelect}</nav>,
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectItemSelect', () => ({
    default: ({currentAppId, currentLabel}: {currentAppId?: string; currentLabel?: string}) => (
        <span>{`Switcher at app ${currentAppId}: ${currentLabel}`}</span>
    ),
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectHistoryButton', () => ({
    default: ({
        onProjectRestored,
        project,
    }: {
        onProjectRestored: (restoredProject: {projectWorkflowIds: number[]}, projectVersion: number) => void;
        project: {name: string};
    }) => (
        <>
            <div>{`History of ${project.name}`}</div>

            {[1, 2].map((projectVersion) => (
                <button
                    key={projectVersion}
                    onClick={() => onProjectRestored({projectWorkflowIds: [32]}, projectVersion)}
                >
                    {`Apply V${projectVersion}`}
                </button>
            ))}
        </>
    ),
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons', () => ({
    default: ({project}: {project: {name: string}}) => <div>{`Publish and deploy ${project.name}`}</div>,
}));

vi.mock('@/pages/automation/apps/components/AppStatusSwitch', () => ({
    default: () => <div>Status switch</div>,
}));

vi.mock('@/pages/automation/apps/components/AppDraftPanel', () => ({
    default: ({canDeploy}: {canDeploy: boolean}) => <div>{`Draft panel, can deploy: ${canDeploy}`}</div>,
}));

vi.mock('@/pages/automation/apps/components/AppDeleteDialog', () => ({
    default: ({onDeleted}: {onDeleted: () => void}) => <button onClick={onDeleted}>Confirm delete</button>,
}));

vi.mock('@/pages/automation/apps/components/AppNeedsEditor', () => ({
    default: function NeedsEditor({app}: {app: {id: string}}) {
        const [editedAppId, setEditedAppId] = useState<string | undefined>();

        return (
            <div>
                <div>Needs editor</div>

                <button onClick={() => setEditedAppId(app.id)}>Edit needs</button>

                {editedAppId && <p>{`Unsaved needs of app ${editedAppId}`}</p>}
            </div>
        );
    },
}));

vi.mock('@/pages/automation/apps/components/AppPreviewTab', () => ({
    default: () => <div>Preview choices</div>,
}));

vi.mock('@/pages/automation/apps/components/AppVersionsTab', () => ({
    default: () => <div>Versions list</div>,
}));

vi.mock('@/pages/automation/apps/components/AppActivityTab', () => ({
    default: ({appInstance}: {appInstance: {id: string}}) => <div>{`Activity of ${appInstance.id}`}</div>,
}));

const createPage = (queryClient = new QueryClient()) => (
    <QueryClientProvider client={queryClient}>
        <TooltipProvider>
            <MemoryRouter initialEntries={['/automation/projects/3/apps/5']}>
                <Link to="/automation/projects/3/apps/6">Other app</Link>

                <Routes>
                    <Route element={<AppDetail />} path="/automation/projects/:projectId/apps/:appId" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    </QueryClientProvider>
);

const renderPage = () => render(createPage());

const editAppInDialog = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'App actions'}));
    await userEvent.click(await screen.findByRole('menuitem', {name: 'Edit'}));

    await userEvent.clear(await screen.findByLabelText('Name'));
    await userEvent.type(screen.getByLabelText('Name'), 'Changed');

    fireEvent.change(screen.getByLabelText('Icon file'), {target: {files: [new File(['icon'], 'photo.jpg')]}});

    await screen.findByText('Selected: photo.jpg');
};

describe('AppDetail', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        URL.createObjectURL = vi.fn(() => 'blob:icon');
        URL.revokeObjectURL = vi.fn();

        hoisted.kind = 'BYTECHEF';
        hoisted.name = 'Invoice approvals';
        hoisted.scopes = ['APP_VIEW', 'APP_MANAGE'];
    });

    it('opens the app inside its project with the project sidebar and switcher', () => {
        renderPage();

        expect(screen.getByText('Sidebar of project 3 at app 5')).toBeInTheDocument();
        expect(screen.getByText('Switcher at app 5: Invoice approvals')).toBeInTheDocument();
    });

    it('publishes, deploys and shows the history of the project of the app from the header', () => {
        renderPage();

        expect(screen.getByText('Publish and deploy Billing')).toBeInTheDocument();
        expect(screen.getByText('History of Billing')).toBeInTheDocument();
    });

    it('leaves the page only after applying a version that the app is not in', async () => {
        const queryClient = new QueryClient();

        queryClient.setQueryData(['appVersions', {appId: '5'}], {appVersions: [{projectVersion: 2}]});

        render(createPage(queryClient));

        await userEvent.click(screen.getByRole('button', {name: 'Apply V2'}));

        expect(hoisted.navigate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Apply V1'}));

        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/3/project-workflows/32');
    });

    it('shows the draft first, and the needs, preview, versions and activity of a standalone app on their tabs', async () => {
        hoisted.kind = 'STANDALONE';

        renderPage();

        expect(screen.getByText('Draft panel, can deploy: false')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Needs'}));

        expect(screen.getByText('Needs editor')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Preview'}));

        expect(screen.getByText('Preview choices')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Versions'}));

        expect(screen.getByText('Versions list')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Activity'}));

        expect(screen.getByText('Activity of 77')).toBeInTheDocument();
    });

    it('leaves the versions of an app that runs in ByteChef to the project history', () => {
        renderPage();

        expect(screen.getByRole('tab', {name: 'Activity'})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'Versions'})).not.toBeInTheDocument();
        expect(screen.getByText('History of Billing')).toBeInTheDocument();
    });

    it('reads the scopes of the Development environment, where the draft and the preview live', () => {
        hoisted.scopes = ['APP_VIEW', 'APP_MANAGE', 'APP_DEPLOY'];

        renderPage();

        expect(vi.mocked(useMyWorkspaceScopesQuery)).toHaveBeenCalledWith(
            {environment: 'DEVELOPMENT', workspaceId: '7'},
            {enabled: true}
        );
        expect(screen.getByText('Draft panel, can deploy: true')).toBeInTheDocument();
        expect(vi.mocked(useAppPreviewQuery)).toHaveBeenLastCalledWith({appId: '5'}, {enabled: true});
    });

    it('shows someone without APP_MANAGE the versions, and asks the server for nothing it would refuse', () => {
        hoisted.scopes = ['APP_VIEW'];

        renderPage();

        expect(screen.getByText('Versions list')).toBeInTheDocument();
        expect(screen.getByText(/Only people who can manage apps in Development/)).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'Draft'})).not.toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'Needs'})).not.toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'Preview'})).not.toBeInTheDocument();
        expect(screen.queryByText(/Draft panel/)).not.toBeInTheDocument();
        expect(screen.queryByText(/Publish and deploy/)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'App actions'})).not.toBeInTheDocument();
        expect(vi.mocked(useAppPreviewQuery)).not.toHaveBeenCalledWith({appId: '5'}, {enabled: true});
    });

    it('carries nothing over to another app that is already cached', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('tab', {name: 'Needs'}));
        await userEvent.click(screen.getByRole('button', {name: 'Edit needs'}));

        expect(screen.getByText('Unsaved needs of app 5')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('link', {name: 'Other app'}));

        expect(screen.getByText('Switcher at app 6: Invoice approvals')).toBeInTheDocument();
        expect(screen.getByText('Needs editor')).toBeInTheDocument();
        expect(screen.queryByText(/Unsaved needs/)).not.toBeInTheDocument();
    });

    it('starts the open dialog fresh for another app', async () => {
        renderPage();

        await editAppInDialog();

        fireEvent.click(screen.getByText('Other app'));

        await waitFor(() => expect(screen.getByLabelText('Name')).toHaveValue('Invoice approvals'));

        expect(screen.getByText('Switcher at app 6: Invoice approvals')).toBeInTheDocument();
        expect(screen.queryByText(/Selected:/)).not.toBeInTheDocument();
    });

    it('keeps the open dialog as it is when the app is loaded again', async () => {
        const {rerender} = renderPage();

        await editAppInDialog();

        const dialog = screen.getByRole('dialog');

        hoisted.name = 'Renamed by someone';

        rerender(createPage());

        expect(screen.getByText('Switcher at app 5: Renamed by someone')).toBeInTheDocument();
        expect(screen.getByRole('dialog')).toBe(dialog);
        expect(screen.getByLabelText('Name')).toHaveValue('Changed');
        expect(screen.getByText('Selected: photo.jpg')).toBeInTheDocument();
    });

    it('goes back to the project of the app after deleting it', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'App actions'}));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));
        await userEvent.click(screen.getByRole('button', {name: 'Confirm delete'}));

        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/3/project-workflows/31');
    });
});
