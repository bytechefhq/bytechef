import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import ProjectListItem from '@/pages/automation/projects/components/project-list/ProjectListItem';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {Project, ProjectStatus} from '@/shared/middleware/automation/configuration';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {fireEvent, render, screen, windowResizeObserver} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, expect, it, vi} from 'vitest';

const ALL_SCOPES = [
    'DEPLOYMENT_CREATE',
    'PROJECT_CREATE',
    'PROJECT_DELETE',
    'PROJECT_PUBLISH',
    'PROJECT_PULL',
    'PROJECT_SETTINGS',
    'WORKFLOW_CREATE',
    'WORKFLOW_EDIT',
    'WORKSPACE_MANAGE',
];

const hoisted = vi.hoisted(() => ({
    navigate: vi.fn(),
}));

const hoistedQueries = vi.hoisted(() => ({
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(() => ({data: [], isFetching: false, refetch: vi.fn()})),
}));

const hoistedScope = vi.hoisted(() => ({grantedScopes: [] as string[]}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => hoisted.navigate,
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/projectDeployments.queries')>()),
    useGetWorkspaceProjectDeploymentsQuery: hoistedQueries.useGetWorkspaceProjectDeploymentsQuery,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        hoistedScope.grantedScopes.includes(scope),
}));

vi.mock('@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog', () => ({
    default: ({
        onSuccess,
        redirectOnSubmit,
        showTabs,
        triggerNode,
    }: {
        onSuccess: (deploymentId: number, environmentId?: number) => void;
        redirectOnSubmit?: boolean;
        showTabs?: boolean;
        triggerNode: React.ReactNode;
    }) => (
        <>
            {triggerNode}

            {showTabs && <span>New or Change Version tabs</span>}

            <button onClick={() => onSuccess(42, 0)}>{`Save deployment ${redirectOnSubmit}`}</button>

            <button onClick={() => onSuccess(43, 2)}>{`Save production deployment ${redirectOnSubmit}`}</button>
        </>
    ),
}));

const project = {
    developmentDeploymentCount: 2,
    id: 7,
    lastProjectVersion: 2,
    lastPublishedDate: new Date(),
    name: 'Orders',
    projectWorkflowIds: [1],
} as Project;

const onTabChange = vi.fn();

const renderProjectListItem = (
    activeTab?: ProjectListItemTabType,
    projectOverrides: Partial<Project> = {},
    {
        agentCount = 0,
        dataSyncCount = 0,
        defaultTab,
        firstAgentPath,
        firstAppPath,
        firstDataSyncPath,
    }: {
        agentCount?: number;
        dataSyncCount?: number;
        defaultTab?: ProjectListItemTabType;
        firstAgentPath?: string;
        firstAppPath?: string;
        firstDataSyncPath?: string;
    } = {}
) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <Collapsible open={!!activeTab}>
                    <ProjectListItem
                        activeTab={activeTab}
                        agentCount={agentCount}
                        agentsContent={<div>Agents content</div>}
                        dataSyncCount={dataSyncCount}
                        dataSyncsContent={<div>Data Syncs content</div>}
                        defaultTab={defaultTab}
                        deploymentsContent={<div>Deployments content</div>}
                        firstAgentPath={firstAgentPath}
                        firstAppPath={firstAppPath}
                        firstDataSyncPath={firstDataSyncPath}
                        onTabChange={onTabChange}
                        project={{...project, ...projectOverrides}}
                        remainingTags={[]}
                        workflowsContent={<div>Workflows content</div>}
                    />
                </Collapsible>
            </TooltipProvider>
        </MemoryRouter>
    );

const openProjectActionsMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'More Project Actions'}));
};

beforeEach(() => {
    applicationInfoStore.setState({workflowTemplates: {enabled: true}});
    hoisted.navigate.mockReset();
    hoistedScope.grantedScopes = [...ALL_SCOPES];
    onTabChange.mockReset();

    windowResizeObserver();
});

it('summarizes workflows and deployments and hides the tabs while collapsed', () => {
    renderProjectListItem();

    expect(screen.getByText('1 workflow')).toBeInTheDocument();
    expect(screen.getByText('2 deployments')).toBeInTheDocument();
    expect(screen.queryByRole('tab')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Project Deployments')).not.toBeInTheDocument();
});

it('shows deployments without a number when the server did not send a count', () => {
    renderProjectListItem(undefined, {developmentDeploymentCount: undefined});

    expect(screen.getByText('deployments')).toBeInTheDocument();
    expect(screen.queryByText('0 deployments')).not.toBeInTheDocument();
});

it('shows the tabs and the active tab content when expanded', () => {
    renderProjectListItem('deployments');

    expect(screen.getByRole('tab', {name: 'Deployments'})).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText('Deployments content')).toBeInTheDocument();
});

it('switches tabs', async () => {
    renderProjectListItem('workflows');

    await userEvent.click(screen.getByRole('tab', {name: 'Deployments'}));

    expect(onTabChange).toHaveBeenCalledWith('deployments');
});

it('opens the workflows tab when a collapsed row is clicked', () => {
    renderProjectListItem();

    fireEvent.click(screen.getByLabelText('Orders_container'));

    expect(onTabChange).toHaveBeenCalledWith('workflows');
    expect(hoisted.navigate).not.toHaveBeenCalled();
});

it('opens the workflows tab of an empty project', () => {
    renderProjectListItem(undefined, {developmentDeploymentCount: 0, projectWorkflowIds: []});

    expect(screen.getByRole('button', {name: 'Toggle project'})).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText('Orders_container'));

    expect(onTabChange).toHaveBeenCalledWith('workflows');
});

it('offers the agents and data syncs tabs of an empty project so the first one can be created', async () => {
    renderProjectListItem('workflows', {developmentDeploymentCount: 0, projectWorkflowIds: []});

    await userEvent.click(screen.getByRole('tab', {name: /^Agents \(0\)/}));

    expect(onTabChange).toHaveBeenCalledWith('agents');

    await userEvent.click(screen.getByRole('tab', {name: /^Data Syncs \(0\)/}));

    expect(onTabChange).toHaveBeenCalledWith('dataSyncs');
});

it('offers to expand a project without workflows that still has deployments', () => {
    renderProjectListItem(undefined, {projectWorkflowIds: []});

    expect(screen.getByRole('button', {name: 'Toggle project'})).toBeInTheDocument();
});

it('offers to expand a project that only has agents', () => {
    renderProjectListItem(undefined, {developmentDeploymentCount: 0, projectWorkflowIds: []}, {agentCount: 1});

    expect(screen.getByRole('button', {name: 'Toggle project'})).toBeInTheDocument();
});

it('offers to expand an empty project in the agents view so an agent can be created', () => {
    renderProjectListItem(undefined, {developmentDeploymentCount: 0, projectWorkflowIds: []}, {defaultTab: 'agents'});

    expect(screen.getByRole('button', {name: 'Toggle project'})).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText('Orders_container'));

    expect(onTabChange).toHaveBeenCalledWith('agents');
});

it('offers to expand a project that only has data syncs', () => {
    renderProjectListItem(undefined, {developmentDeploymentCount: 0, projectWorkflowIds: []}, {dataSyncCount: 1});

    expect(screen.getByRole('button', {name: 'Toggle project'})).toBeInTheDocument();
});

it('offers to expand an empty project in the data syncs view so a data sync can be created', () => {
    renderProjectListItem(
        undefined,
        {developmentDeploymentCount: 0, projectWorkflowIds: []},
        {defaultTab: 'dataSyncs'}
    );

    fireEvent.click(screen.getByLabelText('Orders_container'));

    expect(onTabChange).toHaveBeenCalledWith('dataSyncs');
});

it('collapses an open row when it is clicked', () => {
    renderProjectListItem('workflows');

    fireEvent.click(screen.getByLabelText('Orders_container'));

    expect(onTabChange).toHaveBeenCalledWith(undefined);
});

it('links the title to the project with its first workflow without toggling the row', () => {
    renderProjectListItem();

    const titleLink = screen.getByLabelText('Project title link');

    expect(titleLink).toHaveAttribute('href', '/automation/projects/7/project-workflows/1');

    fireEvent.click(titleLink);

    expect(onTabChange).not.toHaveBeenCalled();
});

it('shows a plain title for a project without workflows', () => {
    renderProjectListItem(undefined, {projectWorkflowIds: []});

    expect(screen.queryByLabelText('Project title link')).not.toBeInTheDocument();
});

it('links the title of a project that only has agents to its first agent', () => {
    renderProjectListItem(
        undefined,
        {projectWorkflowIds: []},
        {agentCount: 2, firstAgentPath: '/automation/projects/7/agents/22'}
    );

    expect(screen.getByLabelText('Project title link')).toHaveAttribute('href', '/automation/projects/7/agents/22');
});

it('links the title of a project that only has data syncs to its first data sync', () => {
    renderProjectListItem(
        undefined,
        {projectWorkflowIds: []},
        {dataSyncCount: 1, firstDataSyncPath: '/automation/projects/7/data-syncs/31'}
    );

    expect(screen.getByLabelText('Project title link')).toHaveAttribute('href', '/automation/projects/7/data-syncs/31');
});

it('links the title of a project that only has apps to its first app', () => {
    renderProjectListItem(undefined, {projectWorkflowIds: []}, {firstAppPath: '/automation/projects/7/apps/5'});

    expect(screen.getByLabelText('Project title link')).toHaveAttribute('href', '/automation/projects/7/apps/5');
});

it('prefers the first agent over the first data sync for a project without workflows', () => {
    renderProjectListItem(
        undefined,
        {projectWorkflowIds: []},
        {
            agentCount: 1,
            dataSyncCount: 1,
            firstAgentPath: '/automation/projects/7/agents/22',
            firstDataSyncPath: '/automation/projects/7/data-syncs/31',
        }
    );

    expect(screen.getByLabelText('Project title link')).toHaveAttribute('href', '/automation/projects/7/agents/22');
});

it('offers New Workflow on the workflows tab', () => {
    renderProjectListItem('workflows');

    expect(screen.getByLabelText('Create Workflow')).toHaveTextContent('New Workflow');
    expect(screen.queryByLabelText('Create Deployment')).not.toBeInTheDocument();
});

it('offers creating a workflow from a template on the workflows tab', async () => {
    renderProjectListItem('workflows');

    await userEvent.click(screen.getByLabelText('More Workflow Creation Actions'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Create Workflow from Template'}));

    expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/7/templates');
});

it('hides creating a workflow from a template when workflow templates are turned off', async () => {
    applicationInfoStore.setState({workflowTemplates: {enabled: false}});

    renderProjectListItem('workflows');

    await userEvent.click(screen.getByLabelText('More Workflow Creation Actions'));

    expect(screen.getByRole('menuitem', {name: 'Import Workflow'})).toBeInTheDocument();
    expect(screen.queryByRole('menuitem', {name: 'Create Workflow from Template'})).not.toBeInTheDocument();
});

it('offers New Deployment on the deployments tab and opens the saved deployment', () => {
    renderProjectListItem('deployments');

    expect(screen.getByLabelText('Create Deployment')).toBeEnabled();

    fireEvent.click(screen.getByText('Save deployment false'));

    expect(onTabChange).toHaveBeenCalledWith('deployments', 42);
});

it('hides New Workflow while the project has no workflows', () => {
    renderProjectListItem('workflows', {projectWorkflowIds: []});

    expect(screen.queryByLabelText('Create Workflow')).not.toBeInTheDocument();
});

it('hides New Deployment while the project has no deployments', () => {
    renderProjectListItem('deployments', {developmentDeploymentCount: 0});

    expect(screen.queryByLabelText('Create Deployment')).not.toBeInTheDocument();
});

it('hides New Deployment until the project is published', () => {
    renderProjectListItem('deployments', {lastPublishedDate: undefined});

    expect(screen.queryByLabelText('Create Deployment')).not.toBeInTheDocument();
});

const openNewDeploymentFromMenu = async () => {
    await userEvent.click(screen.getByLabelText('More Project Actions'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'New Deployment'}));
};

it('removes the Deploy button from the project row', () => {
    renderProjectListItem();

    expect(screen.queryByRole('button', {name: 'Deploy'})).not.toBeInTheDocument();
});

it('groups the project, workflow and deployment actions in the menu', async () => {
    renderProjectListItem();

    await userEvent.click(screen.getByLabelText('More Project Actions'));

    expect(screen.getByRole('group', {name: 'Project Actions'})).toHaveTextContent('EditPublish');
    expect(screen.getByRole('group', {name: 'Workflow Actions'})).toHaveTextContent(
        'New WorkflowImport WorkflowView Workflows'
    );
    expect(screen.getByRole('group', {name: 'Deployment Actions'})).toHaveTextContent('New Deployment');
});

it('opens the workflow dialog from the New Workflow menu item', async () => {
    renderProjectListItem();

    await userEvent.click(screen.getByLabelText('More Project Actions'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'New Workflow'}));

    expect(await screen.findByRole('dialog')).toBeInTheDocument();
});

it('opens the file picker from the Import Workflow menu item', async () => {
    renderProjectListItem();

    const fileInput = screen.getByTestId('7-importWorkflowHiddenInput') as HTMLInputElement;
    const clickSpy = vi.spyOn(fileInput, 'click');

    await userEvent.click(screen.getByLabelText('More Project Actions'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Import Workflow'}));

    expect(clickSpy).toHaveBeenCalled();
});

it('opens New Deployment from the menu without offering to change the version of an existing deployment', async () => {
    renderProjectListItem();

    await openNewDeploymentFromMenu();

    expect(screen.getByText('Save deployment false')).toBeInTheDocument();
    expect(screen.queryByText('New or Change Version tabs')).not.toBeInTheDocument();
});

it('opens the deployments tab on a saved development deployment', async () => {
    renderProjectListItem();

    await openNewDeploymentFromMenu();

    fireEvent.click(screen.getByText('Save deployment false'));

    expect(onTabChange).toHaveBeenCalledWith('deployments', 42);
});

it('opens the deployments page in production after deploying to production', async () => {
    environmentStore.setState({currentEnvironmentId: 0});
    hoisted.navigate.mockReset();

    renderProjectListItem();

    await openNewDeploymentFromMenu();

    fireEvent.click(screen.getByText('Save production deployment false'));

    expect(environmentStore.getState().currentEnvironmentId).toBe(2);
    expect(hoisted.navigate).toHaveBeenCalledWith('/automation/deployments?projectId=7', {
        state: {projectDeploymentId: 43},
    });
    expect(onTabChange).not.toHaveBeenCalledWith('deployments', 43);
});

it('shows the published version when the draft matches it', () => {
    renderProjectListItem(undefined, {
        lastProjectVersion: 3,
        lastStatus: ProjectStatus.Draft,
        unpublishedChanges: false,
    });

    expect(screen.getByText('PUBLISHED').parentElement).toHaveTextContent('V2PUBLISHED');
});

it('shows the draft version when the draft has unpublished changes', () => {
    renderProjectListItem(undefined, {
        lastProjectVersion: 3,
        lastStatus: ProjectStatus.Draft,
        unpublishedChanges: true,
    });

    expect(screen.getByText('DRAFT').parentElement).toHaveTextContent('V3DRAFT');
    expect(screen.queryByText('PUBLISHED')).not.toBeInTheDocument();
});

it('shows every gated project action when all scopes are granted', async () => {
    renderProjectListItem();

    await openProjectActionsMenu();

    for (const name of ['Publish Project', 'Edit Project', 'Duplicate Project', 'Share Project', 'Delete Project']) {
        expect(screen.getByRole('menuitem', {name})).toBeInTheDocument();
    }
});

it('hides every gated project action when no scope is granted, leaving Export', async () => {
    hoistedScope.grantedScopes = [];

    renderProjectListItem();

    await openProjectActionsMenu();

    expect(screen.getByRole('menuitem', {name: 'Export Project'})).toBeInTheDocument();

    for (const name of ['Publish Project', 'Edit Project', 'Duplicate Project', 'Share Project', 'Delete Project']) {
        expect(screen.queryByRole('menuitem', {name})).not.toBeInTheDocument();
    }
});

it('hides Publish and Edit when WORKFLOW_EDIT is missing even with PROJECT_PUBLISH', async () => {
    hoistedScope.grantedScopes = ALL_SCOPES.filter((scope) => scope !== 'WORKFLOW_EDIT');

    renderProjectListItem();

    await openProjectActionsMenu();

    expect(screen.queryByRole('menuitem', {name: 'Publish Project'})).not.toBeInTheDocument();
    expect(screen.queryByRole('menuitem', {name: 'Edit Project'})).not.toBeInTheDocument();
    expect(screen.getByRole('menuitem', {name: 'Delete Project'})).toBeInTheDocument();
});

it('hides New Workflow without WORKFLOW_CREATE', () => {
    hoistedScope.grantedScopes = ALL_SCOPES.filter((scope) => scope !== 'WORKFLOW_CREATE');

    renderProjectListItem('workflows');

    expect(screen.queryByLabelText('Create Workflow')).not.toBeInTheDocument();
});

it('hides deploying without DEPLOYMENT_CREATE', () => {
    hoistedScope.grantedScopes = ALL_SCOPES.filter((scope) => scope !== 'DEPLOYMENT_CREATE');

    renderProjectListItem('deployments');

    expect(screen.queryByLabelText('Create Deployment')).not.toBeInTheDocument();
    expect(screen.queryByText('Save deployment false')).not.toBeInTheDocument();
});

it('looks up the project deployments of the current environment', () => {
    environmentStore.setState({currentEnvironmentId: 2});

    renderProjectListItem();

    expect(hoistedQueries.useGetWorkspaceProjectDeploymentsQuery).toHaveBeenCalledWith(
        expect.objectContaining({environmentId: 2, projectId: 7}),
        false
    );
});
