import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DeploymentRow from '../DeploymentRow';

const hoisted = vi.hoisted(() => ({
    agentDeployments: [] as {agentId: string; id: string; workflows: {workflowId: string}[]}[],
    agents: [] as {id: string; projectWorkflowUuid: string}[],
    appInstances: [] as unknown[],
    appsError: null as Error | null,
    dataSyncDeployments: [] as {dataSyncId: string; id: string; workflowId: string}[],
    dataSyncs: [] as {id: string; projectWorkflowUuid: string}[],
    openChangeProjectVersion: vi.fn(),
    useProjectDeploymentAppsMock: vi.fn(),
}));

vi.mock('@/pages/automation/apps/hooks/useProjectDeploymentApps', () => ({
    default: (projectDeployment: unknown, enabled: boolean) => {
        hoisted.useProjectDeploymentAppsMock(projectDeployment, enabled);

        return {appInstances: hoisted.appInstances, error: enabled ? hoisted.appsError : null};
    },
}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({
    default: () => ({agents: hoisted.agents, agentsError: null, agentsIsLoading: false}),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useAgentDeployments', () => ({
    default: () => ({agentDeployments: hoisted.agentDeployments}),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-agent-list/ProjectDeploymentAgentList',
    () => ({
        default: ({agentDeployments}: {agentDeployments: {agentId: string}[]}) => (
            <div data-testid="deployment-agent-list">
                {agentDeployments.map((agentDeployment) => agentDeployment.agentId).join()}
            </div>
        ),
    })
);

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({dataSyncs: hoisted.dataSyncs, dataSyncsError: null, dataSyncsIsLoading: false}),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useDataSyncDeployments', () => ({
    default: () => ({dataSyncDeployments: hoisted.dataSyncDeployments}),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-data-sync-list/ProjectDeploymentDataSyncList',
    () => ({
        default: ({dataSyncDeployments}: {dataSyncDeployments: {dataSyncId: string}[]}) => (
            <div data-testid="deployment-data-sync-list">
                {dataSyncDeployments.map((dataSyncDeployment) => dataSyncDeployment.dataSyncId).join()}
            </div>
        ),
    })
);

vi.mock('@/pages/automation/apps/components/ProjectDeploymentApps', () => ({
    default: ({projectDeployment, title}: {projectDeployment: {enabled?: boolean; id: number}; title?: string}) => (
        <div data-testid="deployment-apps">
            {`${title} of ${projectDeployment.id}, ${projectDeployment.enabled ? 'on' : 'off'}`}
        </div>
    ),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-list/useProjectDeploymentListItemActions',
    () => ({
        useProjectDeploymentListItemActions: () => ({
            dialogs: null,
            enabledSwitch: null,
            menu: null,
            openChangeProjectVersion: hoisted.openChangeProjectVersion,
            openEdit: vi.fn(),
            updateProjectDeploymentTagsMutation: {mutate: vi.fn()},
        }),
    })
);

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-list/ProjectDeploymentWorkflowList',
    () => ({
        default: ({
            hideOpenInProject,
            hideTitle,
            projectDeploymentWorkflows,
        }: {
            hideOpenInProject?: boolean;
            hideTitle?: boolean;
            projectDeploymentWorkflows: {workflowId?: string}[];
        }) => (
            <div
                data-hide-open-in-project={String(!!hideOpenInProject)}
                data-hide-title={String(!!hideTitle)}
                data-testid="deployment-workflow-list"
            >
                {projectDeploymentWorkflows.map((workflow) => workflow.workflowId).join()}
            </div>
        ),
    })
);

const projectDeployment = {
    enabled: true,
    environmentId: 1,
    id: 5,
    name: 'TextHelper 2',
    projectDeploymentWorkflows: [{enabled: true, workflowId: 'w1'}],
    projectId: 7,
    projectVersion: 3,
} as ProjectDeployment;

const renderRow = (embedded: boolean, open = true, deployment: ProjectDeployment = projectDeployment) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <ul>
                    <DeploymentRow
                        embedded={embedded}
                        latestPublishedVersion={12}
                        onOpenChange={vi.fn()}
                        open={open}
                        project={{id: 7, name: 'TextHelper'}}
                        projectDeployment={deployment}
                    />
                </ul>
            </TooltipProvider>
        </QueryClientProvider>
    );

beforeEach(() => {
    useProjectDeploymentsEnabledStore.setState({projectDeploymentMap: new Map()});

    hoisted.agentDeployments = [];
    hoisted.agents = [];
    hoisted.appInstances = [];
    hoisted.appsError = null;
    hoisted.dataSyncDeployments = [];
    hoisted.dataSyncs = [];
    hoisted.useProjectDeploymentAppsMock.mockClear();
    hoisted.openChangeProjectVersion.mockClear();
});

describe('DeploymentRow', () => {
    it.each([false, true])('frames the open workflow list (embedded: %s)', (embedded) => {
        renderRow(embedded);

        expect(screen.getByTestId('deployment-workflow-list').parentElement).toHaveClass(
            'rounded-md',
            'border',
            'border-stroke-neutral-secondary'
        );
    });

    it.each([false, true])('passes on whether to hide the open workflow in project link (%s)', (hidden) => {
        render(
            <QueryClientProvider client={new QueryClient()}>
                <TooltipProvider>
                    <ul>
                        <DeploymentRow
                            hideOpenWorkflowInProject={hidden}
                            onOpenChange={vi.fn()}
                            open
                            project={{id: 7, name: 'TextHelper'}}
                            projectDeployment={projectDeployment}
                        />
                    </ul>
                </TooltipProvider>
            </QueryClientProvider>
        );

        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute(
            'data-hide-open-in-project',
            String(hidden)
        );
    });

    it('leaves the Workflows heading out of the box, since the row already counts them', () => {
        renderRow(false);

        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute('data-hide-title', 'true');
    });

    it('names the workflows when the deployment lists apps below them', () => {
        hoisted.appInstances = [{id: '11'}];

        renderRow(false);

        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute('data-hide-title', 'false');
    });

    it('lets the box of an open deployment in a project close it off without a divider below', () => {
        renderRow(true);

        expect(screen.getByRole('listitem')).not.toHaveClass('border-b');
    });

    it.each([
        ['a closed deployment in a project', true, false],
        ['an open deployment on the Deployments page', false, true],
    ])('keeps the divider below %s', (_description, embedded, open) => {
        renderRow(embedded, open);

        expect(screen.getByRole('listitem')).toHaveClass('border-b');
    });

    it('shows a running deployment as Running, keeping its start time for the tooltip', async () => {
        renderRow(true, false, {
            ...projectDeployment,
            lastExecutionStartDate: new Date('2026-12-12T15:04:00'),
        } as ProjectDeployment);

        const running = screen.getByText('Running');

        expect(screen.queryByText(/Running since/)).not.toBeInTheDocument();
        expect(running.closest('[class*="grid-area:lastRun"]')).toHaveClass('min-w-0');

        await userEvent.hover(running);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Running since Dec 12, 2026 at 3:04 PM');
    });

    it('lists the data syncs apart from the workflows', () => {
        hoisted.dataSyncDeployments = [
            {dataSyncId: '10', id: '5', workflowId: 'sync1'},
            {dataSyncId: '11', id: '6', workflowId: 'sync1'},
        ];

        renderRow(false, true, {
            ...projectDeployment,
            projectDeploymentWorkflows: [
                {enabled: true, workflowId: 'w1'},
                {enabled: false, workflowId: 'w2'},
                {enabled: true, workflowId: 'sync1'},
            ],
        } as ProjectDeployment);

        expect(screen.getByText('1 of 2 workflows')).toBeInTheDocument();
        expect(screen.getByText('1 data sync')).toBeInTheDocument();
        expect(screen.getByTestId('deployment-workflow-list')).toHaveTextContent('w1,w2');
        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute('data-hide-title', 'false');
        expect(screen.getByRole('region', {name: 'Data Syncs'})).toHaveTextContent('10');
        expect(screen.getByTestId('deployment-data-sync-list')).toHaveTextContent(/^10$/);
    });

    it('shows no workflow list for a deployment that only has data syncs', () => {
        hoisted.dataSyncs = [{id: '10', projectWorkflowUuid: 'uuid-1'}];

        renderRow(false, true, {
            ...projectDeployment,
            projectDeploymentWorkflows: [{enabled: false, workflowId: 'sync1', workflowUuid: 'uuid-1'}],
        } as ProjectDeployment);

        expect(screen.getByText('0 of 1 data sync')).toBeInTheDocument();
        expect(screen.queryByText(/workflow/)).not.toBeInTheDocument();
        expect(screen.queryByTestId('deployment-workflow-list')).not.toBeInTheDocument();
        expect(screen.queryByTestId('deployment-data-sync-list')).not.toBeInTheDocument();
    });

    it('lists the agents apart from the workflows and the data syncs', () => {
        hoisted.agentDeployments = [
            {agentId: '20', id: '5', workflows: [{workflowId: 'agent1'}]},
            {agentId: '21', id: '5', workflows: [{workflowId: 'agent2'}]},
            {agentId: '22', id: '6', workflows: [{workflowId: 'agent1'}]},
        ];
        hoisted.dataSyncDeployments = [{dataSyncId: '10', id: '5', workflowId: 'sync1'}];

        renderRow(false, true, {
            ...projectDeployment,
            projectDeploymentWorkflows: [
                {enabled: true, workflowId: 'w1'},
                {enabled: true, workflowId: 'agent1'},
                {enabled: false, workflowId: 'agent2'},
                {enabled: true, workflowId: 'sync1'},
            ],
        } as ProjectDeployment);

        expect(screen.getByText('1 workflow')).toBeInTheDocument();
        expect(screen.getByText('1 of 2 agents')).toBeInTheDocument();
        expect(screen.getByText('1 data sync')).toBeInTheDocument();
        expect(screen.getByTestId('deployment-workflow-list')).toHaveTextContent(/^w1$/);
        expect(screen.getByTestId('deployment-workflow-list')).toHaveAttribute('data-hide-title', 'false');
        expect(screen.getByRole('region', {name: 'Agents'})).toHaveTextContent('Agents');
        expect(screen.getByTestId('deployment-agent-list')).toHaveTextContent(/^20,21$/);
    });

    it('shows no workflow list for a deployment that only has agents', () => {
        hoisted.agents = [{id: '20', projectWorkflowUuid: 'uuid-1'}];

        renderRow(false, true, {
            ...projectDeployment,
            projectDeploymentWorkflows: [{enabled: false, workflowId: 'agent1', workflowUuid: 'uuid-1'}],
        } as ProjectDeployment);

        expect(screen.getByText('0 of 1 agent')).toBeInTheDocument();
        expect(screen.queryByText(/workflow/)).not.toBeInTheDocument();
        expect(screen.queryByTestId('deployment-workflow-list')).not.toBeInTheDocument();
        expect(screen.queryByTestId('deployment-agent-list')).not.toBeInTheDocument();
    });

    it('shows no Agents section for a deployment without agents', () => {
        renderRow(false);

        expect(screen.queryByText(/agent/)).not.toBeInTheDocument();
        expect(screen.queryByRole('region', {name: 'Agents'})).not.toBeInTheDocument();
    });

    it('shows no Data Syncs section for a deployment without data syncs', () => {
        renderRow(false);

        expect(screen.getByText('1 workflow')).toBeInTheDocument();
        expect(screen.queryByRole('region', {name: 'Data Syncs'})).not.toBeInTheDocument();
    });

    it('offers the newer version as a yellow badge that opens the update to that version', async () => {
        renderRow(false);

        const updateButton = screen.getByRole('button', {name: 'Update TextHelper 2 to V12'});

        expect(updateButton).toHaveTextContent('V12 available');
        expect(updateButton).toHaveClass(
            'rounded-full',
            'bg-surface-warning-secondary',
            'text-content-warning-primary'
        );

        await userEvent.click(updateButton);

        expect(hoisted.openChangeProjectVersion).toHaveBeenCalledExactlyOnceWith(12);
    });

    it('lists the apps of an open deployment under their own heading, and asks for none while it is closed', () => {
        const {unmount} = renderRow(true, false);

        expect(screen.queryByTestId('deployment-apps')).not.toBeInTheDocument();

        unmount();

        renderRow(true);

        expect(screen.getByTestId('deployment-apps')).toHaveTextContent('Apps of 5, on');
    });

    it('tells the apps when the deployment was just switched off', () => {
        useProjectDeploymentsEnabledStore.setState({projectDeploymentMap: new Map([[5, false]])});

        renderRow(true);

        expect(screen.getByTestId('deployment-apps')).toHaveTextContent('Apps of 5, off');
    });

    it('expands a deployment that has only apps, without an empty workflow list', () => {
        hoisted.appInstances = [{id: '11'}];

        renderRow(false, true, {...projectDeployment, projectDeploymentWorkflows: []} as ProjectDeployment);

        expect(screen.getByRole('button', {name: 'Toggle TextHelper 2'})).toBeInTheDocument();
        expect(screen.getByTestId('deployment-apps')).toHaveTextContent('Apps of 5, on');
        expect(screen.queryByTestId('deployment-workflow-list')).not.toBeInTheDocument();
    });

    it('expands a deployment without workflows whose apps could not be loaded', () => {
        hoisted.appsError = new Error('Not available');

        renderRow(false, true, {...projectDeployment, projectDeploymentWorkflows: []} as ProjectDeployment);

        expect(screen.getByTestId('deployment-apps')).toBeInTheDocument();
    });

    it('does not expand a deployment without workflows and apps', () => {
        renderRow(false, true, {...projectDeployment, projectDeploymentWorkflows: []} as ProjectDeployment);

        expect(screen.queryByRole('button', {name: 'Toggle TextHelper 2'})).not.toBeInTheDocument();
        expect(screen.queryByTestId('deployment-apps')).not.toBeInTheDocument();
    });

    it('does not ask for the apps of a deployment that has workflows', () => {
        renderRow(false);

        expect(hoisted.useProjectDeploymentAppsMock).toHaveBeenCalledWith(projectDeployment, false);
    });
});
