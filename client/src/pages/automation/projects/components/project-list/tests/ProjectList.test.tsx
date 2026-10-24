import ProjectList, {ProjectListTabType} from '@/pages/automation/projects/components/project-list/ProjectList';
import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {Project} from '@/shared/middleware/automation/configuration';
import useRetainedListStateStore from '@/shared/stores/useRetainedListStateStore';
import {act, fireEvent, render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/pages/automation/projects/components/project-list/ProjectListItem', () => ({
    default: ({
        activeTab,
        agentCount,
        agentsActions,
        agentsContent,
        dataSyncCount,
        dataSyncsActions,
        dataSyncsContent,
        defaultTab,
        deploymentsContent,
        onTabChange,
        project,
        workflowsContent,
    }: {
        activeTab?: ProjectListItemTabType;
        agentCount: number;
        agentsActions?: React.ReactNode;
        agentsContent: React.ReactNode;
        dataSyncCount: number;
        dataSyncsActions?: React.ReactNode;
        dataSyncsContent: React.ReactNode;
        defaultTab?: ProjectListItemTabType;
        deploymentsContent: React.ReactNode;
        onTabChange: (tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => void;
        project: Project;
        workflowsContent: React.ReactNode;
    }) => (
        <div>
            <span>{`${project.name} tab ${activeTab ?? 'none'}`}</span>

            <span>{`${project.name} agents ${agentCount}`}</span>

            <span>{`${project.name} data syncs ${dataSyncCount}`}</span>

            <button onClick={() => onTabChange('deployments', 9)}>{`Open ${project.name} deployments`}</button>

            <button onClick={() => onTabChange(defaultTab)}>{`Open ${project.name}`}</button>

            {activeTab === 'agents' && agentsActions}

            {activeTab === 'agents' && agentsContent}

            {activeTab === 'dataSyncs' && dataSyncsActions}

            {activeTab === 'dataSyncs' && dataSyncsContent}

            {activeTab === 'deployments' && deploymentsContent}

            {activeTab === 'workflows' && workflowsContent}
        </div>
    ),
}));

vi.mock('@/pages/automation/project/components/ProjectDeploymentsPanel', () => ({
    default: ({expandedProjectDeploymentId, project}: {expandedProjectDeploymentId?: number; project: Project}) => (
        <div>{`${project.name} deployments panel ${expandedProjectDeploymentId ?? 'none'}`}</div>
    ),
}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({
    default: () => ({
        agents: [
            {id: 'a1', projectId: '1', title: 'Support Bot'},
            {id: 'a2', projectId: '1', title: 'Billing Bot'},
        ],
    }),
}));

vi.mock('@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions', () => ({
    default: () => <button aria-label="Create Agent">+ Agent</button>,
}));

vi.mock('@/pages/automation/projects/components/project-agent-list/ProjectAgentList', () => ({
    default: ({project}: {project: Project}) => <div>{`${project.name} agent list`}</div>,
}));

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({
        dataSyncs: [{id: 'ds1', projectId: '1', title: 'CRM Sync'}],
    }),
}));

vi.mock('@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncCreationActions', () => ({
    default: () => <button aria-label="Create Data Sync">+ Data Sync</button>,
}));

vi.mock('@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncList', () => ({
    default: ({project}: {project: Project}) => <div>{`${project.name} data sync list`}</div>,
}));

vi.mock('@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowList', () => ({
    default: ({project}: {project: Project}) => <div>{`${project.name} workflow list`}</div>,
}));

const projects = [
    {id: 1, name: 'Orders', workspaceId: 1},
    {id: 2, name: 'Leads', workspaceId: 1},
] as Project[];

const CurrentSearch = () => {
    const location = useLocation();

    return <div>{`search: ${location.search}`}</div>;
};

const renderProjectList = (
    initialEntry: string | {pathname: string; search: string; state: unknown},
    {
        defaultActiveTab,
        newlyCreatedProjectId,
    }: {defaultActiveTab?: ProjectListTabType; newlyCreatedProjectId?: number} = {}
) =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <ProjectList
                defaultActiveTab={defaultActiveTab}
                newlyCreatedProjectId={newlyCreatedProjectId}
                projectGitConfigurations={[]}
                projects={projects}
                tags={[]}
            />

            <CurrentSearch />
        </MemoryRouter>
    );

describe('ProjectList', () => {
    beforeEach(() => {
        useRetainedListStateStore.setState({retainedListStates: {}});

        Element.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('scrolls the project named in the URL into view and drops the one-off params', () => {
        const scrolledElements: Element[] = [];

        Element.prototype.scrollIntoView = vi.fn(function (this: Element) {
            scrolledElements.push(this);
        });

        renderProjectList({
            pathname: '/automation/projects',
            search: '?categoryId=4&projectId=2&tab=deployments',
            state: null,
        });

        expect(scrolledElements).toHaveLength(1);
        expect(scrolledElements[0]).toHaveTextContent('Leads tab deployments');
        expect(screen.getByText('search: ?categoryId=4')).toBeInTheDocument();
        expect(screen.getByText('Leads tab deployments')).toBeInTheDocument();
    });

    it('opens a newly created project, brings it into view and marks it until the mark fades', () => {
        vi.useFakeTimers();

        const scrolledElements: Element[] = [];

        Element.prototype.scrollIntoView = vi.fn(function (this: Element) {
            scrolledElements.push(this);
        });

        const {container} = renderProjectList('/automation/projects', {newlyCreatedProjectId: 2});

        const newProject = container.querySelector('[data-project-id="2"]');

        expect(screen.getByText('Leads tab workflows')).toBeInTheDocument();
        expect(scrolledElements).toEqual([newProject]);
        expect(newProject).toHaveAttribute('data-arrived', 'true');
        expect(container.querySelector('[data-project-id="1"]')).not.toHaveAttribute('data-arrived');

        act(() => {
            vi.advanceTimersByTime(1600);
        });

        expect(newProject).not.toHaveAttribute('data-arrived');

        vi.useRealTimers();
    });

    it('starts with every row collapsed and no tab selected', () => {
        renderProjectList('/automation/projects');

        expect(screen.getByText('Orders tab none')).toBeInTheDocument();
        expect(screen.getByText('Leads tab none')).toBeInTheDocument();
        expect(screen.queryByText(/deployments panel/)).not.toBeInTheDocument();
    });

    it('opens the deployments tab of the project named in the URL', () => {
        renderProjectList({
            pathname: '/automation/projects',
            search: '?projectId=2&tab=deployments',
            state: {projectDeploymentId: 5},
        });

        expect(screen.getByText('Leads tab deployments')).toBeInTheDocument();
        expect(screen.getByText('Leads deployments panel 5')).toBeInTheDocument();
        expect(screen.getByText('Orders tab none')).toBeInTheDocument();
    });

    it('shows the deployments panel of the tab a row opens', () => {
        renderProjectList('/automation/projects');

        fireEvent.click(screen.getByText('Open Orders deployments'));

        expect(screen.getByText('Orders tab deployments')).toBeInTheDocument();
        expect(screen.getByText('Orders deployments panel 9')).toBeInTheDocument();
    });

    it('shows the rows as they were left when the list mounts again', () => {
        const {unmount} = renderProjectList('/automation/projects');

        fireEvent.click(screen.getByText('Open Orders deployments'));

        unmount();

        renderProjectList('/automation/projects');

        expect(screen.getByText('Orders tab deployments')).toBeInTheDocument();
        expect(screen.getByText('Leads tab none')).toBeInTheDocument();
    });

    it('passes each project its agent count', () => {
        renderProjectList('/automation/projects');

        expect(screen.getByText('Orders agents 2')).toBeInTheDocument();
        expect(screen.getByText('Leads agents 0')).toBeInTheDocument();
    });

    it('opens a row on the Agents tab when that is the default', () => {
        renderProjectList('/automation/projects', {defaultActiveTab: 'agents'});

        fireEvent.click(screen.getByText('Open Orders'));

        expect(screen.getByText('Orders tab agents')).toBeInTheDocument();
        expect(screen.getByText('Orders agent list')).toBeInTheDocument();
    });

    it('offers the tab-row create-agent button only for a project that has agents', () => {
        renderProjectList('/automation/projects', {defaultActiveTab: 'agents'});

        fireEvent.click(screen.getByText('Open Orders'));
        fireEvent.click(screen.getByText('Open Leads'));

        expect(screen.getAllByRole('button', {name: 'Create Agent'})).toHaveLength(1);
    });

    it('passes each project its data sync count', () => {
        renderProjectList('/automation/projects');

        expect(screen.getByText('Orders data syncs 1')).toBeInTheDocument();
        expect(screen.getByText('Leads data syncs 0')).toBeInTheDocument();
    });

    it('opens a row on the Data Syncs tab when that is the default', () => {
        renderProjectList('/automation/projects', {defaultActiveTab: 'dataSyncs'});

        fireEvent.click(screen.getByText('Open Orders'));

        expect(screen.getByText('Orders tab dataSyncs')).toBeInTheDocument();
        expect(screen.getByText('Orders data sync list')).toBeInTheDocument();
    });

    it('offers the tab-row create-data-sync button only for a project that has data syncs', () => {
        renderProjectList('/automation/projects', {defaultActiveTab: 'dataSyncs'});

        fireEvent.click(screen.getByText('Open Orders'));
        fireEvent.click(screen.getByText('Open Leads'));

        expect(screen.getAllByRole('button', {name: 'Create Data Sync'})).toHaveLength(1);
    });

    it('moves the open rows to the new default tab when the default changes', () => {
        const {rerender} = renderProjectList('/automation/projects');

        fireEvent.click(screen.getByText('Open Orders'));

        expect(screen.getByText('Orders tab workflows')).toBeInTheDocument();

        rerender(
            <MemoryRouter initialEntries={['/automation/projects']}>
                <ProjectList defaultActiveTab="agents" projectGitConfigurations={[]} projects={projects} tags={[]} />

                <CurrentSearch />
            </MemoryRouter>
        );

        expect(screen.getByText('Orders tab agents')).toBeInTheDocument();
        expect(screen.getByText('Leads tab none')).toBeInTheDocument();
    });
});
