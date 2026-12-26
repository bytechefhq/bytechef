import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ProjectHeader from '@/pages/automation/project/components/project-header/ProjectHeader';
import useProjectHeaderDialogsStore from '@/pages/automation/project/stores/useProjectHeaderDialogsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowEditorReadOnlyContext} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {COMMAND_SHORTCUTS} from '@/shared/command-bar/commandShortcuts';
import {type CommandType} from '@/shared/command-bar/types';
import {useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {WorkspaceScopePermissionStateType, permissionStore} from '@/shared/stores/usePermissionStore';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {act, fireEvent, render, resetAll, screen} from '@/shared/util/test-utils';
import {onlineManager} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    appPublishReview: {
        acknowledgedContentKeys: [] as string[],
        acknowledgedUnreadKeys: [] as string[],
        blocked: false,
        handlePublishError: vi.fn(),
        reviews: [] as Array<Record<string, unknown>>,
        toggleContentKey: vi.fn(),
    },
    handlePublishProjectSubmit: vi.fn(),
    handleRunClick: vi.fn(),
    isMutating: vi.fn(() => 0),
    navigate: vi.fn(),
    project: {id: 5, name: 'Brokers'} as {id: number; name: string} | undefined,
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => hoisted.navigate,
}));

vi.mock('@tanstack/react-query', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@tanstack/react-query')>()),
    useIsMutating: () => hoisted.isMutating(),
}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({
    default: () => ({agents: []}),
}));

vi.mock('@/pages/automation/project/components/project-header/hooks/useProjectHeader', () => ({
    useProjectHeader: () => ({
        handleProjectWorkflowValueChange: vi.fn(),
        handlePublishProjectSubmit: hoisted.handlePublishProjectSubmit,
        handleRunClick: () => hoisted.handleRunClick(),
        handleShowOutputClick: vi.fn(),
        handleStopClick: vi.fn(),
        hasUnpublishedChanges: true,
        project: hoisted.project,
        projectWorkflows: [{label: 'Workflow 1', projectWorkflowId: 11}],
        publishProjectMutationIsPending: false,
    }),
}));

vi.mock('@/pages/automation/project/components/project-header/components/LeftSidebarButton', () => ({
    default: () => <button>See projects</button>,
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectBreadcrumb', () => ({
    default: ({itemSelect}: {itemSelect: React.ReactNode}) => <nav>{itemSelect}</nav>,
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowActionsButton', () => ({
    default: ({readOnly}: {readOnly?: boolean}) => (readOnly ? null : <button>Test</button>),
}));

vi.mock('@/shared/components/PublishPopover', () => ({
    default: ({
        children,
        onPublishSubmit,
        submitDisabled,
    }: {
        children?: React.ReactNode;
        onPublishSubmit: (values: {description?: string; onSuccess: () => void}) => void;
        submitDisabled?: boolean;
    }) => (
        <>
            <button>Publish</button>

            {children}

            <button
                disabled={submitDisabled}
                onClick={() => onPublishSubmit({description: 'Release', onSuccess: () => undefined})}
            >
                Submit publish
            </button>
        </>
    ),
}));

vi.mock('@/pages/automation/apps/hooks/useProjectAppPublishReview', () => ({
    default: vi.fn(() => hoisted.appPublishReview),
}));

vi.mock('@/pages/automation/project/components/project-header/components/DeployButton', () => ({
    default: ({
        onDeploymentSaved,
    }: {
        onDeploymentSaved: (projectDeploymentId: number, environmentId?: number) => void;
    }) => (
        <>
            <button>Deploy</button>

            <button onClick={() => onDeploymentSaved(42, 0)}>Save deployment</button>

            <button onClick={() => onDeploymentSaved(43, 2)}>Save production deployment</button>
        </>
    ),
}));

vi.mock('@/pages/automation/project/components/project-header/components/OutputButton', () => ({
    default: () => <button>Output</button>,
}));

vi.mock('@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu', () => ({
    default: () => <button>Settings</button>,
}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({
    default: () => false,
}));

vi.mock('@/pages/automation/project/components/project-header/components/ProjectDeploymentsButton', () => ({
    default: ({onClick}: {onClick: () => void}) => <button onClick={onClick}>Project Deployments</button>,
}));

vi.mock('@/pages/automation/project/components/ProjectDeploymentsSheet', () => ({
    default: ({
        expandedProjectDeploymentId,
        onSheetOpenChange,
    }: {
        expandedProjectDeploymentId?: number;
        onSheetOpenChange: (open: boolean) => void;
    }) => (
        <div>
            <span>{`Deployments sheet ${expandedProjectDeploymentId ?? 'none'}`}</span>

            <button onClick={() => onSheetOpenChange(false)}>Close sheet</button>
        </div>
    ),
}));

vi.mock('@/pages/automation/project/components/project-header/components/OutputButton', () => ({
    default: () => <button>Output</button>,
}));

vi.mock('@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu', () => ({
    default: () => <button>Settings</button>,
}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({
    default: () => false,
}));

const renderProjectHeader = (
    headerProps: Partial<
        Pick<React.ComponentProps<typeof ProjectHeader>, 'chatTrigger' | 'embedded' | 'runDisabled'>
    > = {},
    projectId = 5,
    projectWorkflowId = 11
) =>
    render(
        <TooltipProvider>
            <ProjectHeader
                bottomResizablePanelRef={{current: null}}
                projectId={projectId}
                projectWorkflowId={projectWorkflowId}
                runDisabled={false}
                updateWorkflowMutation={{} as UpdateWorkflowMutationType}
                {...headerProps}
            />
        </TooltipProvider>
    );

const getCommands = (): CommandType[] =>
    useCommandSourceRegistry.getState().sources.flatMap((source) => source.getCommands({} as never));

const runCommand = (command: CommandType) => {
    const action = command.actions![0];

    if (action.type !== 'callback') {
        throw new Error(`Expected a callback action, got "${action.type}".`);
    }

    void action.run({} as never);
};

beforeEach(() => {
    applicationInfoStore.setState({application: {edition: EditionType.CE}});
    hoisted.appPublishReview = {
        acknowledgedContentKeys: [],
        acknowledgedUnreadKeys: [],
        blocked: false,
        handlePublishError: vi.fn(),
        reviews: [],
        toggleContentKey: vi.fn(),
    };
    hoisted.handlePublishProjectSubmit.mockReset();
    hoisted.handleRunClick.mockReset();
    hoisted.isMutating.mockReturnValue(0);
    hoisted.project = {id: 5, name: 'Brokers'};

    useCommandSourceRegistry.getState().reset();
    useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: false});
    useWorkflowEditorStore.setState({workflowIsRunning: false});

    onlineManager.setOnline(true);
});

afterEach(() => {
    onlineManager.setOnline(true);
});

it('orders the header actions Output, Test, Publish, Deploy, Settings', () => {
    renderProjectHeader();

    const actionLabels = screen
        .getAllByRole('button')
        .map((button) => button.textContent)
        .filter((label) => ['Deploy', 'Output', 'Publish', 'Settings', 'Test'].includes(label ?? ''));

    expect(actionLabels).toEqual(['Output', 'Test', 'Publish', 'Deploy', 'Settings']);
});

it('lists the apps the editor publish would refuse and keeps Publish off until each is ticked', () => {
    hoisted.appPublishReview = {
        ...hoisted.appPublishReview,
        blocked: true,
        reviews: [
            {
                appId: '5',
                contentKey: 'app:u5:outdated',
                details: 'The needs changed since the app was accepted',
                name: 'Invoice approvals',
                state: 'CHANGED',
            },
        ],
    };

    renderProjectHeader();

    expect(screen.getByText('Invoice approvals')).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Submit publish'})).toBeDisabled();
});

it('publishes from the editor with the acknowledged app keys and hands a refusal to the app review', () => {
    hoisted.appPublishReview = {
        ...hoisted.appPublishReview,
        acknowledgedContentKeys: ['app:u5:outdated'],
        acknowledgedUnreadKeys: ['app:u6:unread:1'],
    };

    renderProjectHeader();

    fireEvent.click(screen.getByRole('button', {name: 'Submit publish'}));

    expect(hoisted.handlePublishProjectSubmit).toHaveBeenCalledWith(
        expect.objectContaining({
            acknowledgedContentKeys: ['app:u5:outdated'],
            acknowledgedUnreadKeys: ['app:u6:unread:1'],
            description: 'Release',
        })
    );

    const [{onError}] = hoisted.handlePublishProjectSubmit.mock.calls[0];
    const refusal = new Error('refused');

    onError(refusal);

    expect(hoisted.appPublishReview.handlePublishError).toHaveBeenCalledWith(refusal);
});

it('asks for the app review of the project only while the publish popover is open', async () => {
    const {default: useProjectAppPublishReview} =
        await import('@/pages/automation/apps/hooks/useProjectAppPublishReview');

    useProjectHeaderDialogsStore.setState({publishPopoverOpen: false});

    renderProjectHeader();

    expect(vi.mocked(useProjectAppPublishReview)).toHaveBeenLastCalledWith(5, false);

    act(() => useProjectHeaderDialogsStore.setState({publishPopoverOpen: true}));

    expect(vi.mocked(useProjectAppPublishReview)).toHaveBeenLastCalledWith(5, true);
});

it('shows the current workflow in the breadcrumb switcher', () => {
    useWorkflowDataStore.setState({workflow: {...useWorkflowDataStore.getState().workflow, label: 'Workflow 1'}});

    renderProjectHeader();

    expect(screen.getByLabelText('Project item select')).toHaveTextContent('Workflow 1');
});

it('hides the save indicator while nothing is being saved and the app is online', () => {
    renderProjectHeader();

    expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
});

it('shows the save indicator while a mutation is saving', () => {
    hoisted.isMutating.mockReturnValue(1);

    renderProjectHeader();

    expect(screen.getByLabelText('Loading indicator')).toBeInTheDocument();
});

it('shows the save indicator as soon as the app goes offline', () => {
    renderProjectHeader();

    expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();

    act(() => {
        onlineManager.setOnline(false);
    });

    expect(screen.getByLabelText('Loading indicator')).toBeInTheDocument();

    act(() => {
        onlineManager.setOnline(true);
    });

    expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
});

it('opens the project deployments sheet from the deployments button and closes it', () => {
    renderProjectHeader();

    expect(screen.queryByText(/Deployments sheet/)).not.toBeInTheDocument();

    fireEvent.click(screen.getByText('Project Deployments'));

    expect(screen.getByText('Deployments sheet none')).toBeInTheDocument();

    fireEvent.click(screen.getByText('Close sheet'));

    expect(screen.queryByText(/Deployments sheet/)).not.toBeInTheDocument();
});

it('opens the project deployments sheet on the saved deployment after deploying', () => {
    renderProjectHeader();

    fireEvent.click(screen.getByText('Save deployment'));

    expect(screen.getByText('Deployments sheet 42')).toBeInTheDocument();
});

it('opens the deployments page in production after deploying to production', () => {
    environmentStore.setState({currentEnvironmentId: 0});
    hoisted.navigate.mockReset();

    renderProjectHeader();

    fireEvent.click(screen.getByText('Save production deployment'));

    expect(environmentStore.getState().currentEnvironmentId).toBe(2);
    expect(hoisted.navigate).toHaveBeenCalledWith(expect.stringContaining('/automation/deployments?projectId='), {
        state: {projectDeploymentId: 43},
    });
    expect(screen.queryByText(/Deployments sheet/)).not.toBeInTheDocument();
});

it('clears the publish and deploy open flags when the header unmounts', () => {
    useProjectHeaderDialogsStore.setState({deployDialogOpen: true, publishPopoverOpen: true});

    const {unmount} = renderProjectHeader();

    unmount();

    expect(useProjectHeaderDialogsStore.getState().deployDialogOpen).toBe(false);
    expect(useProjectHeaderDialogsStore.getState().publishPopoverOpen).toBe(false);
});

it('clears the publish and deploy open flags when the workflow changes', () => {
    const {rerender} = renderProjectHeader();

    useProjectHeaderDialogsStore.setState({deployDialogOpen: true, publishPopoverOpen: true});

    rerender(
        <TooltipProvider>
            <ProjectHeader
                bottomResizablePanelRef={{current: null}}
                projectId={5}
                projectWorkflowId={12}
                runDisabled={false}
                updateWorkflowMutation={{} as UpdateWorkflowMutationType}
            />
        </TooltipProvider>
    );

    expect(useProjectHeaderDialogsStore.getState().deployDialogOpen).toBe(false);
    expect(useProjectHeaderDialogsStore.getState().publishPopoverOpen).toBe(false);
});

it('shows the sidebar toggle, breadcrumb, Publish, Deploy and Settings on the project page', () => {
    renderProjectHeader();

    expect(screen.getByRole('button', {name: 'See projects'})).toBeInTheDocument();
    expect(screen.getByRole('navigation')).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Publish'})).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Deploy'})).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Settings'})).toBeInTheDocument();
});

it('shows where the workflow belongs without links or selects and keeps Publish and Deploy when embedded', () => {
    useWorkflowDataStore.setState({workflow: {label: 'Hello World Logger', nodeNames: []}});

    renderProjectHeader({embedded: true});

    expect(screen.queryByRole('button', {name: 'See projects'})).not.toBeInTheDocument();
    expect(screen.getByRole('navigation', {name: 'breadcrumb'})).toHaveTextContent(/Brokers.*Hello World Logger/);
    expect(screen.queryByLabelText('Project item select')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', {name: 'Settings'})).not.toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Publish'})).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Deploy'})).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Test'})).toBeInTheDocument();
    expect(screen.getByRole('button', {name: 'Output'})).toBeInTheDocument();
});

it('registers a Test workflow command that runs the workflow like the Test button', () => {
    const {unmount} = renderProjectHeader();

    const commands = getCommands();

    expect(commands).toHaveLength(1);
    expect(commands[0]).toMatchObject({
        group: 'Workflow Editor',
        id: 'workflowEditor.runTest',
        shortcut: COMMAND_SHORTCUTS['workflowEditor.runTest'],
        title: 'Test workflow',
    });

    runCommand(commands[0]);

    expect(hoisted.handleRunClick).toHaveBeenCalledTimes(1);

    unmount();

    expect(getCommands()).toEqual([]);
});

it('names the test command after the chat with a chat trigger', () => {
    renderProjectHeader({chatTrigger: true});

    expect(getCommands().map((command) => command.title)).toEqual(['Open test chat']);
});

it('withdraws the test command while a test is running', () => {
    renderProjectHeader();

    expect(getCommands()).toHaveLength(1);

    act(() => useWorkflowEditorStore.getState().setWorkflowIsRunning(true));

    expect(getCommands()).toEqual([]);

    act(() => useWorkflowEditorStore.getState().setWorkflowIsRunning(false));

    expect(getCommands()).toHaveLength(1);
});

it('withdraws the test command while a read-only sheet covers the editor', () => {
    renderProjectHeader();

    const [testCommand] = getCommands();

    act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: true}));

    expect(getCommands()).toEqual([]);

    runCommand(testCommand);

    expect(hoisted.handleRunClick).not.toHaveBeenCalled();

    act(() => useWorkflowDataStore.setState({isBorrowedByReadOnlyCanvas: false}));

    expect(getCommands()).toHaveLength(1);
});

it.each([
    ['the run is disabled', {runDisabled: true}],
    ['the header is embedded', {embedded: true}],
])('registers no test command while %s', (_reason, headerProps) => {
    renderProjectHeader(headerProps);

    expect(getCommands()).toEqual([]);
});

it('registers no test command before the project and its Test button are there', () => {
    hoisted.project = undefined;

    renderProjectHeader();

    expect(screen.queryByRole('button', {name: 'Test'})).not.toBeInTheDocument();
    expect(getCommands()).toEqual([]);
});

it('keeps the registered test command when the header renders again', () => {
    renderProjectHeader();

    const {sources} = useCommandSourceRegistry.getState();

    expect(getCommands()).toHaveLength(1);

    act(() => onlineManager.setOnline(false));

    expect(screen.getByLabelText('Loading indicator')).toBeInTheDocument();
    expect(useCommandSourceRegistry.getState().sources).toBe(sources);
});

const renderHeader = (readOnly: boolean) =>
    render(
        <WorkflowEditorReadOnlyContext.Provider value={readOnly}>
            <TooltipProvider>
                <ProjectHeader
                    bottomResizablePanelRef={{current: null}}
                    projectId={5}
                    projectWorkflowId={11}
                    runDisabled={false}
                    updateWorkflowMutation={{isPending: false, mutate: vi.fn()} as never}
                />
            </TooltipProvider>
        </WorkflowEditorReadOnlyContext.Provider>
    );

const WORKSPACE_ID = 1049;

const setWorkflowEditScopeState = (workspaceScopeState: WorkspaceScopePermissionStateType) =>
    permissionStore.setState({
        workspaceScopeStates: {[WORKSPACE_ID]: {[DEVELOPMENT_ENVIRONMENT]: workspaceScopeState}},
    });

describe('ProjectHeader', () => {
    beforeEach(() => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});
        authenticationStore.setState({
            account: {authorities: ['ROLE_USER'], login: 'viewer'} as never,
            authenticated: true,
        });
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        setWorkflowEditScopeState({scopes: ['WORKFLOW_VIEW'], status: 'loaded'});
        useWorkflowEditorStore.setState({workflowIsRunning: false});
        useWorkspaceStore.setState({currentWorkspaceId: WORKSPACE_ID});
    });

    afterEach(() => {
        resetAll();
    });

    it('offers Test and no View only badge when the workflow is editable', () => {
        renderHeader(false);

        expect(screen.getByRole('button', {name: 'Test'})).toBeInTheDocument();
        expect(screen.queryByRole('status', {name: 'View only'})).not.toBeInTheDocument();
    });

    it('shows the View only badge and no Test button in read-only mode', () => {
        renderHeader(true);

        expect(screen.getByRole('status', {name: 'View only'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Test'})).not.toBeInTheDocument();
    });

    it('shows no View only badge while the scopes load, and still no Test button', () => {
        setWorkflowEditScopeState({status: 'loading'});

        renderHeader(true);

        expect(screen.queryByRole('status', {name: 'View only'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Test'})).not.toBeInTheDocument();
    });

    it('shows the View only badge when the scopes failed to load', () => {
        setWorkflowEditScopeState({status: 'error'});

        renderHeader(true);

        expect(screen.getByRole('status', {name: 'View only'})).toBeInTheDocument();
    });

    it('hides the project deployments button without DEPLOYMENT_VIEW', () => {
        renderHeader(false);

        expect(screen.queryByText('Project Deployments')).not.toBeInTheDocument();
    });

    it('shows the project deployments button with DEPLOYMENT_VIEW', () => {
        setWorkflowEditScopeState({scopes: ['DEPLOYMENT_VIEW', 'WORKFLOW_VIEW'], status: 'loaded'});

        renderHeader(false);

        expect(screen.getByText('Project Deployments')).toBeInTheDocument();
    });

    it('never shows the View only badge on Community', () => {
        applicationInfoStore.setState({application: {edition: EditionType.CE}});
        setWorkflowEditScopeState({status: 'error'});

        renderHeader(true);

        expect(screen.queryByRole('status', {name: 'View only'})).not.toBeInTheDocument();
    });
});
