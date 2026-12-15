import {DropdownMenu, DropdownMenuContent} from '@/components/DropdownMenu/DropdownMenu';
import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DataSyncDetailHeader from '../DataSyncDetailHeader';

const {
    deleteDataSyncMutate,
    deleteDataSyncOptions,
    navigateMock,
    projectWorkflowsState,
    savePendingDataSyncChangesMock,
    toastErrorMock,
} = vi.hoisted(() => ({
    deleteDataSyncMutate: vi.fn(),
    deleteDataSyncOptions: {value: {onSuccess: () => {}}},
    navigateMock: vi.fn(),
    projectWorkflowsState: {value: [] as {projectWorkflowId: number}[]},
    savePendingDataSyncChangesMock: vi.fn(),
    toastErrorMock: vi.fn(),
}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock, success: vi.fn()}}));
vi.mock('@/pages/automation/data-syncs/utils/savePendingDataSyncChanges', () => ({
    default: savePendingDataSyncChangesMock,
}));
vi.mock('@/pages/automation/data-syncs/components/DataSyncDialog', () => ({default: () => null}));
vi.mock('@/pages/automation/project/components/ProjectVersionHistorySheet', () => ({
    default: ({projectVersions, title}: {projectVersions: {version: number}[]; title: string}) => (
        <div data-testid="version-history-sheet">
            {title}: {projectVersions.map((projectVersion) => `V${projectVersion.version}`).join(', ')}
        </div>
    ),
}));
vi.mock('@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons', () => ({
    default: ({onBeforePublish, project}: {onBeforePublish?: () => Promise<boolean>; project: {name: string}}) => (
        <button onClick={() => void onBeforePublish?.()}>{`Publish and deploy ${project.name}`}</button>
    ),
}));

vi.mock('@/shared/components/copilot/CopilotButton', () => ({
    default: ({parameters, source}: {parameters: {dataSyncId: string}; source: string}) => (
        <button>{`Copilot ${source} ${parameters.dataSyncId}`}</button>
    ),
}));

const mockSettingsMenu = vi.fn();

vi.mock('@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu', () => ({
    default: (props: {
        firstTab?: {
            ariaLabel: string;
            content: () => ReactNode;
            label: string;
            value: string;
        };
        project: {id?: number};
    }) => {
        mockSettingsMenu(props);

        return <div data-testid="settings-menu" />;
    },
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDataSyncVersionsQuery: () => ({
        data: {
            dataSyncVersions: [
                {description: 'First release', publishedDate: '2026-09-01T00:00:00Z', status: 'PUBLISHED', version: 1},
                {description: null, publishedDate: null, status: 'DRAFT', version: 2},
            ],
        },
    }),
    useDeleteDataSyncMutation: (options: {onSuccess: () => void}) => {
        deleteDataSyncOptions.value = options;

        return {isPending: false, mutate: deleteDataSyncMutate};
    },
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectWorkflowsQuery: () => ({data: projectWorkflowsState.value}),
}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');

    return {...actual, useNavigate: () => navigateMock};
});

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter>
                <TooltipProvider>{ui}</TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );
};

const renderHeader = (project?: {id: number; name: string; workspaceId: number}) =>
    wrap(<DataSyncDetailHeader id="10" project={project} projectId="7" title="CRM to DB" />);

const openDataSyncTab = () => {
    const {firstTab} = mockSettingsMenu.mock.calls.at(-1)![0] as {
        firstTab: {content: () => ReactNode};
    };

    wrap(
        <DropdownMenu open>
            <DropdownMenuContent>{firstTab.content()}</DropdownMenuContent>
        </DropdownMenu>
    );
};

describe('DataSyncDetailHeader', () => {
    beforeEach(() => {
        deleteDataSyncMutate.mockClear();
        navigateMock.mockClear();
        savePendingDataSyncChangesMock.mockReset().mockResolvedValue(true);
        toastErrorMock.mockClear();
        projectWorkflowsState.value = [];
    });

    it('does not render a data-sync-only version badge', () => {
        renderHeader();

        expect(screen.queryByText('DRAFT')).not.toBeInTheDocument();
        expect(screen.queryByText('V4')).not.toBeInTheDocument();
    });

    it('shows a settings menu with a Data Sync tab once the project has loaded', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.getByTestId('settings-menu')).toBeInTheDocument();
        expect(mockSettingsMenu).toHaveBeenCalledWith(
            expect.objectContaining({
                firstTab: expect.objectContaining({
                    ariaLabel: 'Data Sync tab',
                    label: 'Data Sync',
                    value: 'dataSync',
                }),
                project: {id: 7, name: 'Support Project', workspaceId: 1},
            })
        );
    });

    it('puts the settings menu after the Deploy button', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        const deployButton = screen.getByRole('button', {name: 'Publish and deploy Support Project'});
        const position = deployButton.compareDocumentPosition(screen.getByTestId('settings-menu'));

        expect(position).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    });

    it('does not render the settings menu before the project has loaded', () => {
        renderHeader();

        expect(screen.queryByTestId('settings-menu')).not.toBeInTheDocument();
    });

    it('no longer renders its own data sync menu', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.queryByLabelText('Data Sync menu')).not.toBeInTheDocument();
    });

    it('renders no Run now control', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.queryByRole('button', {name: /run now/i})).not.toBeInTheDocument();
    });

    it('offers Edit and Delete in the settings menu Data Sync tab', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        openDataSyncTab();

        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
    });

    it('wires the settings menu Data Sync tab to delete the data sync, guarded by a confirmation dialog', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        openDataSyncTab();

        fireEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(deleteDataSyncMutate).not.toHaveBeenCalled();
        expect(screen.getByText(/This will permanently delete the data sync CRM to DB/)).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Confirm Data Sync Deletion'}));

        expect(deleteDataSyncMutate).toHaveBeenCalledWith({id: '10'});
    });

    it('navigates to the project first workflow after the deleted sync page is gone', () => {
        projectWorkflowsState.value = [{projectWorkflowId: 41}, {projectWorkflowId: 42}];

        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        deleteDataSyncOptions.value.onSuccess();

        expect(navigateMock).toHaveBeenCalledWith('/automation/projects/7/project-workflows/41');
    });

    it('navigates to the projects list when the project has no workflow left', () => {
        projectWorkflowsState.value = [];

        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        deleteDataSyncOptions.value.onSuccess();

        expect(navigateMock).toHaveBeenCalledWith('/automation/projects');
    });

    it('opens the data sync history sheet from the Data Sync tab, filled from the sync versions', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        openDataSyncTab();

        expect(screen.queryByTestId('version-history-sheet')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('menuitem', {name: 'Data Sync History'}));

        expect(screen.getByTestId('version-history-sheet')).toHaveTextContent('Data Sync History: V1, V2');
    });

    it.each([
        [true, 0],
        [false, 1],
    ])('saves pending edits before publishing and reports when that fails (saved: %s)', async (saved, errorCount) => {
        savePendingDataSyncChangesMock.mockResolvedValue(saved);

        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        fireEvent.click(screen.getByRole('button', {name: 'Publish and deploy Support Project'}));

        await waitFor(() => expect(savePendingDataSyncChangesMock).toHaveBeenCalledWith(expect.anything(), '10'));
        await waitFor(() => expect(toastErrorMock).toHaveBeenCalledTimes(errorCount));
    });

    it('opens the Data Sync Copilot on the open Data Sync', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.getByRole('button', {name: 'Copilot DATA_SYNC 10'})).toBeInTheDocument();
    });

    it('shows no indicator while nothing is being saved', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
    });
});
