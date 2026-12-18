import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Project} from '@/shared/middleware/automation/configuration';
import useRetainedListStateStore from '@/shared/stores/useRetainedListStateStore';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Projects2 from '../Projects2';

const hoisted = vi.hoisted(() => ({
    agents: [] as {channels?: {channelType: string}[]; projectId: string}[],
    dataSyncs: [] as {id: string; projectId: string; triggerType?: string}[],
    projects: [] as unknown[],
    projectsIsLoading: false,
    tagsIsLoading: false,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/queries/automation/projectCategories.queries', () => ({
    useGetProjectCategoriesQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/shared/queries/automation/projectTags.queries', () => ({
    useGetProjectTagsQuery: () => ({
        data: hoisted.tagsIsLoading ? undefined : [],
        error: null,
        isLoading: hoisted.tagsIsLoading,
    }),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {
        filteredProjects: (filters: object) => ['projects', filters],
        projects: ['projects'],
    },
    useGetWorkspaceProjectsQuery: () => ({
        data: hoisted.projectsIsLoading ? undefined : hoisted.projects,
        error: null,
        isLoading: hoisted.projectsIsLoading,
    }),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/pages/automation/project/loadProject', () => ({default: vi.fn()}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({
    default: () => ({agents: hoisted.agents, agentsError: null, agentsIsLoading: false}),
}));

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({dataSyncs: hoisted.dataSyncs, dataSyncsError: null, dataSyncsIsLoading: false}),
}));

vi.mock('@/pages/automation/data-syncs/components/DataSyncDialog', () => ({
    default: ({triggerNode}: {triggerNode: ReactNode}) => triggerNode,
}));

vi.mock('@/pages/automation/projects/components/useNewProjectActions', () => ({
    FIRST_RUN_JOURNEY: {stage: 'create_project', stepStatuses: {}},
    useNewProjectActions: () => ({
        dialogs: null,
        emptyStateButton: <button type="button">Create Project</button>,
        headerButton: <button type="button">New Project</button>,
    }),
}));

vi.mock('@/pages/automation/journey/automationJourneySteps', () => ({
    PROJECTS_DOCUMENTATION_URL: 'https://docs',
    getAutomationJourneySteps: () => [],
}));

vi.mock('@/components/JourneySteps/JourneySteps', () => ({default: () => null}));

vi.mock('../components/ProjectRow', () => ({
    default: ({
        activeTab,
        agentCount,
        dataSyncCount,
        defaultTab,
        firstDataSyncPath,
        onTabChange,
        project,
    }: {
        activeTab?: string;
        agentCount: number;
        dataSyncCount: number;
        defaultTab?: string;
        firstDataSyncPath?: string;
        onTabChange: (tab?: string) => void;
        project: Project;
    }) => (
        <li
            data-active-tab={activeTab}
            data-agent-count={agentCount}
            data-data-sync-count={dataSyncCount}
            data-default-tab={defaultTab}
            data-first-data-sync-path={firstDataSyncPath}
            data-list2-row=""
            data-testid="project-row"
            onClick={() => onTabChange('workflows')}
        >
            {project.name}
        </li>
    ),
}));

const publishedDate = new Date('2026-01-01');

const project = (overrides: Partial<Project>) =>
    ({
        name: 'Project',
        projectWorkflowIds: [1],
        tags: [],
        unpublishedChanges: false,
        workspaceId: 1,
        ...overrides,
    }) as Project;

const renderPage = () =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={['/automation/projects2']}>
                    <Projects2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowNames = () => screen.queryAllByTestId('project-row').map((row) => row.textContent);

const getScheduledFilterLink = (filterName: 'agents' | 'dataSyncs') =>
    screen.getAllByRole('link', {name: 'Scheduled'})[filterName === 'agents' ? 0 : 1];

beforeEach(() => {
    useRetainedListStateStore.setState({retainedListStates: {}});

    hoisted.agents = [];
    hoisted.dataSyncs = [];
    hoisted.projectsIsLoading = false;
    hoisted.tagsIsLoading = false;
    hoisted.projects = [
        project({id: 1, lastPublishedDate: publishedDate, name: 'Billing sync', unpublishedChanges: true}),
        project({id: 2, lastPublishedDate: publishedDate, name: 'CRM import', unpublishedChanges: true}),
        project({id: 3, lastPublishedDate: publishedDate, name: 'Daily digest'}),
        project({description: 'Weekly report draft', id: 4, name: 'Analytics', unpublishedChanges: true}),
    ];
});

describe('Projects2', () => {
    it('shows a header placeholder above the list placeholder while the projects load', () => {
        hoisted.projectsIsLoading = true;

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'New Project'})).not.toBeInTheDocument();
    });

    it('places the list placeholder exactly where the loaded list goes', () => {
        hoisted.projectsIsLoading = true;

        const {unmount} = renderPage();

        const placeholderClassName = screen.getByLabelText('Loading projects').className;

        unmount();

        hoisted.projectsIsLoading = false;

        renderPage();

        const listBody = screen.getAllByRole('list')[0].closest('[class*="3xl:w-4/5"]');

        expect(listBody?.className).toBe(placeholderClassName);
    });

    it('shows placeholder rows in the sidebar while its tags are still loading', () => {
        hoisted.tagsIsLoading = true;

        renderPage();

        expect(screen.getByTestId('left-sidebar-nav-skeleton')).toBeInTheDocument();
    });

    it('puts the search and the filter menu in the page header', () => {
        renderPage();

        expect(screen.getByRole('searchbox', {name: 'Search projects'}).closest('header')).not.toBeNull();
        expect(screen.getByRole('button', {name: /^Filter and sort/}).closest('header')).not.toBeNull();
    });

    it('shows each status with its count in the filter menu', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));

        expect(screen.getByRole('menuitemradio', {name: /^All\s*4$/})).toBeInTheDocument();
        expect(screen.getByRole('menuitemradio', {name: /^Unpublished changes\s*2$/})).toBeInTheDocument();
        expect(screen.getByRole('menuitemradio', {name: /^Published\s*1$/})).toBeInTheDocument();
        expect(screen.getByRole('menuitemradio', {name: /^Never published\s*1$/})).toBeInTheDocument();
        expect(screen.getByRole('menuitemcheckbox', {name: 'Group by category'})).toBeInTheDocument();
    });

    it('lists only never-published projects under Never published', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /^Never published\s*1$/}));

        await waitFor(() => expect(getRowNames()).toEqual(['Analytics']));
    });

    it('filters by name or description as the user types', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search projects'}), 'report');

        await waitFor(() => expect(getRowNames()).toEqual(['Analytics']));
    });

    it("passes each project's agent count to its row", () => {
        hoisted.agents = [{projectId: '1'}, {projectId: '1'}, {projectId: '3'}];

        renderPage();

        const agentCounts = Object.fromEntries(
            screen.getAllByTestId('project-row').map((row) => [row.textContent, row.getAttribute('data-agent-count')])
        );

        expect(agentCounts).toEqual({
            Analytics: '0',
            'Billing sync': '2',
            'CRM import': '0',
            'Daily digest': '1',
        });
    });

    it("passes each project's data sync count and first data sync to its row", () => {
        hoisted.dataSyncs = [
            {id: '21', projectId: '1'},
            {id: '22', projectId: '1'},
        ];

        renderPage();

        const billingSync = screen.getByText('Billing sync');

        expect(billingSync).toHaveAttribute('data-data-sync-count', '2');
        expect(billingSync).toHaveAttribute('data-first-data-sync-path', '/automation/projects/1/data-syncs/21');
        expect(screen.getByText('CRM import')).toHaveAttribute('data-data-sync-count', '0');
    });

    it('shows the first-run empty state when the workspace has no projects', () => {
        hoisted.projects = [];

        renderPage();

        expect(screen.getByText('Create your first project')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create Project'})).toBeInTheDocument();
    });
});

describe('Projects2 agents filter', () => {
    beforeEach(() => {
        hoisted.agents = [
            {channels: [{channelType: 'chat'}], projectId: '2'},
            {channels: [{channelType: 'chat'}, {channelType: 'schedule'}], projectId: '3'},
        ];
        hoisted.dataSyncs = [{id: '21', projectId: '1', triggerType: 'MANUAL'}];
    });

    it('lists only the projects with a matching agent and opens them on their agents', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('link', {name: 'All Agents'}));

        expect(getRowNames()).toEqual(['CRM import', 'Daily digest']);
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Projects with agents2');
        expect(screen.getByText('CRM import')).toHaveAttribute('data-default-tab', 'agents');

        await userEvent.click(getScheduledFilterLink('agents'));

        expect(getRowNames()).toEqual(['Daily digest']);
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Projects with scheduled agents1');

        await userEvent.click(getScheduledFilterLink('agents'));

        expect(getRowNames()).toHaveLength(4);
    });

    it('replaces the data syncs filter, and the other way around', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('link', {name: 'All Agents'}));
        await userEvent.click(screen.getByRole('link', {name: 'All Data Syncs'}));

        expect(getRowNames()).toEqual(['Billing sync']);

        await userEvent.click(screen.getByRole('link', {name: 'All Agents'}));

        expect(getRowNames()).toEqual(['CRM import', 'Daily digest']);
    });

    it('does not offer to create a data sync when no project has an agent', async () => {
        hoisted.agents = [];

        renderPage();

        await userEvent.click(screen.getByRole('link', {name: 'All Agents'}));

        expect(screen.getByText('No matching projects')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Create Data Sync'})).not.toBeInTheDocument();
    });
});

describe('Projects2 data syncs filter', () => {
    beforeEach(() => {
        hoisted.dataSyncs = [
            {id: '21', projectId: '1', triggerType: 'MANUAL'},
            {id: '22', projectId: '3', triggerType: 'SCHEDULE'},
        ];
    });

    it('lists only the projects with a matching data sync and opens them on their data syncs', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('link', {name: 'All Data Syncs'}));

        expect(getRowNames()).toEqual(['Billing sync', 'Daily digest']);
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Projects with data syncs2');
        expect(screen.getByText('Billing sync')).toHaveAttribute('data-default-tab', 'dataSyncs');

        await userEvent.click(getScheduledFilterLink('dataSyncs'));

        expect(getRowNames()).toEqual(['Daily digest']);
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Projects with scheduled data syncs1');

        await userEvent.click(getScheduledFilterLink('dataSyncs'));

        expect(getRowNames()).toHaveLength(4);
        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All projects4');
    });

    it('moves the open projects to their data syncs when the filter is picked', async () => {
        renderPage();

        await userEvent.click(screen.getByText('Billing sync'));

        expect(screen.getByText('Billing sync')).toHaveAttribute('data-active-tab', 'workflows');

        await userEvent.click(screen.getByRole('link', {name: 'All Data Syncs'}));

        expect(screen.getByText('Billing sync')).toHaveAttribute('data-active-tab', 'dataSyncs');
    });

    it('offers to create a data sync when no project matches', async () => {
        hoisted.dataSyncs = [];

        renderPage();

        await userEvent.click(screen.getByRole('link', {name: 'All Data Syncs'}));

        expect(screen.getByText('No matching projects')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create Data Sync'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'All Data Syncs'})).toBeInTheDocument();
    });
});

describe('Projects2 open projects', () => {
    it('shows the projects the user left open after coming back to the list', async () => {
        hoisted.projects = [project({id: 1, name: 'Alpha'}), project({id: 2, name: 'Beta'})];

        const {unmount} = renderPage();

        await userEvent.click(screen.getByText('Beta'));

        unmount();

        renderPage();

        expect(screen.getByText('Beta')).toHaveAttribute('data-active-tab', 'workflows');
        expect(screen.getByText('Alpha')).not.toHaveAttribute('data-active-tab');
    });
});
