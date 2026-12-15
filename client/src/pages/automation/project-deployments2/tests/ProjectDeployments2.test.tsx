import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Project, ProjectDeployment, ProjectDeploymentWorkflow} from '@/shared/middleware/automation/configuration';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeployments2 from '../ProjectDeployments2';

const hoisted = vi.hoisted(() => ({
    agentDeployments: [] as {id: string; workflows: {triggers: {type: string}[]}[]}[],
    dataSyncDeployments: [] as {id: string; triggerType: string}[],
    isFetchedAfterMount: true,
    latestPublishedVersions: new Map<number, number>(),
    onChangedByDeploymentId: new Map<number, (() => void) | undefined>(),
    projectDeployments: [] as unknown[],
    projects: [] as unknown[],
    projectsIsLoading: false,
    refetch: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({default: () => ({dataSyncs: []})}));

vi.mock('@/pages/automation/project-deployments/hooks/useAgentDeployments', () => ({
    default: () => ({
        agentDeployments: hoisted.agentDeployments,
        agentDeploymentsError: null,
        agentDeploymentsIsLoading: false,
    }),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useDataSyncDeployments', () => ({
    default: () => ({
        dataSyncDeployments: hoisted.dataSyncDeployments,
        dataSyncDeploymentsError: null,
        dataSyncDeploymentsIsLoading: false,
    }),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {projects: ['projects']},
    useGetWorkspaceProjectsQuery: () => ({
        data: hoisted.projectsIsLoading ? undefined : hoisted.projects,
        error: null,
        isLoading: hoisted.projectsIsLoading,
    }),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', () => ({
    ProjectDeploymentKeys: {projectDeployments: ['projectDeployments']},
    useGetWorkspaceProjectDeploymentsQuery: () => ({
        data: hoisted.projectDeployments,
        error: null,
        isFetchedAfterMount: hoisted.isFetchedAfterMount,
        isFetching: false,
        isLoading: false,
        refetch: hoisted.refetch,
    }),
}));

vi.mock('@/shared/queries/automation/projectDeploymentTags.queries', () => ({
    useGetProjectDeploymentTagsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-list/useProjectDeploymentListItemActions',
    () => ({
        useProjectDeploymentListItemActions: (projectDeployment: {id: number}, onChanged?: () => void) => {
            hoisted.onChangedByDeploymentId.set(projectDeployment.id, onChanged);

            return {
                dialogs: null,
                enabledSwitch: null,
                menu: null,
                openChangeProjectVersion: vi.fn(),
                openEdit: vi.fn(),
                updateProjectDeploymentTagsMutation: {mutate: vi.fn()},
            };
        },
    })
);

vi.mock('../hooks/useLatestPublishedVersions', () => ({
    useLatestPublishedVersions: () => hoisted.latestPublishedVersions,
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowList',
    () => ({default: () => null})
);

vi.mock('@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/project-deployments/components/ProjectDeploymentsEmptyState', () => ({
    default: () => <p>No deployments yet</p>,
}));

const workflow = (overrides: Partial<ProjectDeploymentWorkflow>) =>
    ({enabled: true, workflowId: 'workflow', ...overrides}) as ProjectDeploymentWorkflow;

const deployment = (overrides: Partial<ProjectDeployment>) =>
    ({
        enabled: true,
        environmentId: 2,
        id: 1,
        name: 'Deployment',
        projectDeploymentWorkflows: [workflow({})],
        projectId: 1,
        projectVersion: 2,
        tags: [],
        ...overrides,
    }) as ProjectDeployment;

const failingDeployment = deployment({
    id: 1,
    name: 'Invoices',
    projectDeploymentWorkflows: [workflow({lastExecutionDate: new Date(), lastExecutionStatus: 'FAILED'})],
});

const healthyDeployment = deployment({id: 2, name: 'Reports'});

const PageUnderTest = ({initialEntry = '/automation/project-deployments2'}: {initialEntry?: string}) => (
    <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <ProjectDeployments2 />
            </MemoryRouter>
        </TooltipProvider>
    </QueryClientProvider>
);

const getAttentionList = () => screen.queryByRole('list', {name: 'Needs attention'});

const getScheduledFilterLink = (filterName: 'agents' | 'dataSyncs') =>
    screen.getAllByRole('link', {name: 'Scheduled'})[filterName === 'agents' ? 0 : 1];

beforeEach(() => {
    environmentStore.setState({currentEnvironmentId: 2});
    hoisted.agentDeployments = [];
    hoisted.dataSyncDeployments = [];
    hoisted.isFetchedAfterMount = true;
    hoisted.projectsIsLoading = false;
    hoisted.latestPublishedVersions = new Map([[1, 2]]);
    hoisted.projects = [
        {id: 1, lastProjectVersion: 3, lastPublishedDate: new Date('2026-01-01'), name: 'Billing'} as Project,
    ];
    hoisted.projectDeployments = [failingDeployment, healthyDeployment];
});

describe('ProjectDeployments2', () => {
    it('opens and marks the deployment picked in the Command Bar', () => {
        const {container} = render(
            <PageUnderTest initialEntry="/automation/project-deployments2?projectDeploymentId=2" />
        );

        const arrivedRow = container.querySelector('[data-project-deployment-id="2"]')!;
        const otherRow = container.querySelector('[data-project-deployment-id="1"]')!;

        expect(arrivedRow).toHaveAttribute('data-list-arrival', 'true');
        expect(arrivedRow.querySelector('[data-state="open"]')).not.toBeNull();
        expect(otherRow).not.toHaveAttribute('data-list-arrival');
    });

    it('lists only the deployments with a matching agent under the Agents filter', async () => {
        hoisted.agentDeployments = [
            {id: '1', workflows: [{triggers: [{type: 'chat/v1/newChatRequest'}]}]},
            {id: '2', workflows: [{triggers: [{type: 'schedule/v1/everyDay'}]}]},
        ];
        hoisted.projectDeployments = [failingDeployment, healthyDeployment, deployment({id: 3, name: 'Payroll'})];

        render(<PageUnderTest initialEntry="/automation/project-deployments2?dataSyncs=all" />);

        await userEvent.click(screen.getByRole('link', {name: 'All Agents'}));

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Deployments with agents2');
        expect(screen.getByText('Invoices')).toBeInTheDocument();
        expect(screen.getByText('Reports')).toBeInTheDocument();
        expect(screen.queryByText('Payroll')).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Billing'})).toHaveAttribute(
            'href',
            expect.stringContaining('?projectId=1&agents=all')
        );

        await userEvent.click(getScheduledFilterLink('agents'));

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Deployments with scheduled agents1');
        expect(screen.queryByText('Invoices')).not.toBeInTheDocument();
        expect(screen.getByText('Reports')).toBeInTheDocument();
    });

    it('lists only the deployments with a matching data sync under the Data Syncs filter', async () => {
        hoisted.dataSyncDeployments = [
            {id: '1', triggerType: 'MANUAL'},
            {id: '2', triggerType: 'SCHEDULE'},
        ];
        hoisted.projectDeployments = [failingDeployment, healthyDeployment, deployment({id: 3, name: 'Payroll'})];

        render(<PageUnderTest />);

        await userEvent.click(screen.getByRole('link', {name: 'All Data Syncs'}));

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Deployments with data syncs2');
        expect(screen.getByText('Invoices')).toBeInTheDocument();
        expect(screen.getByText('Reports')).toBeInTheDocument();
        expect(screen.queryByText('Payroll')).not.toBeInTheDocument();

        await userEvent.click(getScheduledFilterLink('dataSyncs'));

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Deployments with scheduled data syncs1');
        expect(screen.queryByText('Invoices')).not.toBeInTheDocument();
        expect(screen.getByText('Reports')).toBeInTheDocument();

        await userEvent.click(getScheduledFilterLink('dataSyncs'));

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All deployments3');
    });

    it('keeps the Data Syncs filter when a project is picked', () => {
        render(<PageUnderTest initialEntry="/automation/project-deployments2?dataSyncs=all" />);

        expect(screen.getByRole('link', {name: 'Billing'})).toHaveAttribute(
            'href',
            expect.stringContaining('?projectId=1&dataSyncs=all')
        );
        expect(screen.getByText('No project deployments match the current filter.')).toBeInTheDocument();
    });

    it('shows a header placeholder while the list loads', () => {
        hoisted.projectsIsLoading = true;

        render(<PageUnderTest />);

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
    });

    it('places the list placeholder exactly where the loaded list goes', () => {
        hoisted.projectsIsLoading = true;

        const {unmount} = render(<PageUnderTest />);

        const placeholderClassName = screen.getByLabelText('Loading deployments').className;

        unmount();

        hoisted.projectsIsLoading = false;

        render(<PageUnderTest />);

        const listBody = screen.getAllByRole('list')[0].closest('[class*="3xl:w-4/5"]');

        expect(listBody?.className).toBe(placeholderClassName);
    });

    it('shows placeholder rows in the sidebar while its projects are still loading', () => {
        hoisted.projectsIsLoading = true;

        render(<PageUnderTest />);

        expect(screen.getByTestId('left-sidebar-nav-skeleton')).toBeInTheDocument();
    });

    it('pins a deployment whose enabled workflow failed under Needs attention', () => {
        render(<PageUnderTest />);

        const attentionList = getAttentionList();

        expect(attentionList).not.toBeNull();
        expect(within(attentionList!).getByText('Invoices')).toBeInTheDocument();
        expect(within(attentionList!).getByText(/Last run failed/)).toBeInTheDocument();
        expect(within(attentionList!).queryByText('Reports')).toBeNull();
    });

    it('keeps a recovered deployment pinned until the person changes the list', async () => {
        const {rerender} = render(<PageUnderTest />);

        hoisted.projectDeployments = [deployment({id: 1, name: 'Invoices'}), healthyDeployment];

        rerender(<PageUnderTest />);

        expect(within(getAttentionList()!).getByText('Invoices')).toBeInTheDocument();
        expect(within(getAttentionList()!).queryByText(/Last run failed/)).toBeNull();

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /^Enabled\s*2$/}));

        expect(getAttentionList()).toBeNull();
    });

    it('counts a deployment on an older version under Update available', async () => {
        hoisted.projectDeployments = [deployment({id: 3, name: 'Old', projectVersion: 1}), healthyDeployment];

        render(<PageUnderTest />);

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));

        expect(screen.getByRole('menuitemradio', {name: /^Update available\s*1$/})).toBeInTheDocument();
    });

    it('groups deployments by project by default', () => {
        render(<PageUnderTest />);

        expect(
            within(screen.getByRole('list', {name: 'Everything else'})).getByRole('list', {name: 'Billing'})
        ).toBeInTheDocument();
    });

    it('releases the pinned group when the person changes a row', () => {
        const {rerender} = render(<PageUnderTest />);

        hoisted.projectDeployments = [deployment({id: 1, name: 'Invoices'}), healthyDeployment];

        rerender(<PageUnderTest />);

        expect(getAttentionList()).not.toBeNull();

        act(() => hoisted.onChangedByDeploymentId.get(1)?.());

        expect(getAttentionList()).toBeNull();
    });

    it('takes the grouping again after the first fetch since the page opened', () => {
        hoisted.isFetchedAfterMount = false;
        hoisted.projectDeployments = [deployment({id: 1, name: 'Invoices'}), healthyDeployment];

        const {rerender} = render(<PageUnderTest />);

        hoisted.isFetchedAfterMount = true;
        hoisted.projectDeployments = [failingDeployment, healthyDeployment];

        rerender(<PageUnderTest />);

        expect(within(getAttentionList()!).getByText('Invoices')).toBeInTheDocument();
    });

    it('holds the grouping of the new environment after switching environments', () => {
        const {rerender} = render(<PageUnderTest />);

        act(() => {
            hoisted.projectDeployments = [
                deployment({
                    id: 5,
                    name: 'Payroll',
                    projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
                }),
            ];

            environmentStore.setState({currentEnvironmentId: 3});
        });

        hoisted.projectDeployments = [deployment({id: 5, name: 'Payroll'})];

        rerender(<PageUnderTest />);

        expect(within(getAttentionList()!).getByText('Payroll')).toBeInTheDocument();
    });
});
