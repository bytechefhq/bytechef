import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Project} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import ProjectRow from '../ProjectRow';

vi.mock('@/pages/automation/projects/components/project-list/useProjectListItemActions', () => ({
    useProjectListItemActions: () => ({
        deploymentDialogOpen: false,
        dialogs: null,
        menu: null,
        tabActions: <button type="button">Workflow actions</button>,
        updateProjectTagsMutation: {},
    }),
}));

const project = {id: 1, name: 'Billing sync', projectWorkflowIds: [11, 12], workspaceId: 1} as Project;

const renderRow = (
    activeTab?: 'agents' | 'apps' | 'dataSyncs' | 'workflows',
    agentCount = 2,
    {
        appCount,
        dataSyncCount = 0,
        firstAgentPath,
        firstAppPath,
        firstDataSyncPath,
        rowProject = project,
    }: {
        appCount?: number;
        dataSyncCount?: number;
        firstAgentPath?: string;
        firstAppPath?: string;
        firstDataSyncPath?: string;
        rowProject?: Project;
    } = {}
) =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ul>
                    <ProjectRow
                        activeTab={activeTab}
                        agentCount={agentCount}
                        agentsActions={<button type="button">Agent actions</button>}
                        agentsContent={<div>Agent list</div>}
                        appCount={appCount}
                        appsActions={<button type="button">App actions</button>}
                        appsContent={<div>App list</div>}
                        dataSyncCount={dataSyncCount}
                        dataSyncsActions={<button type="button">Data sync actions</button>}
                        dataSyncsContent={<div>Data sync list</div>}
                        dateKind="modified"
                        deploymentsContent={<div>Deployment list</div>}
                        firstAgentPath={firstAgentPath}
                        firstAppPath={firstAppPath}
                        firstDataSyncPath={firstDataSyncPath}
                        onTabChange={vi.fn()}
                        project={rowProject}
                        workflowsContent={<div>Workflow list</div>}
                    />
                </ul>
            </MemoryRouter>
        </TooltipProvider>
    );

describe('ProjectRow', () => {
    it('links the name to the first workflow', () => {
        renderRow(undefined, 1, {firstAgentPath: '/automation/projects/1/agents/22'});

        expect(screen.getByRole('link', {name: 'Billing sync'})).toHaveAttribute(
            'href',
            '/automation/projects/1/project-workflows/11'
        );
    });

    it('links the name of a project that only has agents to its first agent', () => {
        renderRow(undefined, 1, {
            firstAgentPath: '/automation/projects/1/agents/22',
            rowProject: {...project, projectWorkflowIds: []},
        });

        expect(screen.getByRole('link', {name: 'Billing sync'})).toHaveAttribute(
            'href',
            '/automation/projects/1/agents/22'
        );
    });

    it('lists the agents next to the workflows in the contents column', () => {
        renderRow(undefined, 1);

        expect(screen.getByText(/^2 workflows · 1 agent/)).toBeInTheDocument();
    });

    it('leaves the agents out of the contents column when the project has none', () => {
        renderRow(undefined, 0);

        expect(screen.getByText(/^2 workflows/)).toBeInTheDocument();
        expect(screen.queryByText(/agent/)).not.toBeInTheDocument();
    });

    it('shows the workflow and agent counts on the tabs', () => {
        renderRow('workflows');

        expect(screen.getByRole('tab', {name: 'Workflows (2)'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'Agents (2) Beta'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'Deployments'})).toBeInTheDocument();
    });

    it('shows the agent list and its actions on the agents tab', () => {
        renderRow('agents');

        expect(screen.getByText('Agent list')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Agent actions'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Workflow actions'})).not.toBeInTheDocument();
    });

    it('links the name of a project that only has data syncs to its first data sync', () => {
        renderRow(undefined, 0, {
            firstDataSyncPath: '/automation/projects/1/data-syncs/33',
            rowProject: {...project, projectWorkflowIds: []},
        });

        expect(screen.getByRole('link', {name: 'Billing sync'})).toHaveAttribute(
            'href',
            '/automation/projects/1/data-syncs/33'
        );
    });

    it('links the name of a project that only has apps to its first app', () => {
        renderRow(undefined, 0, {
            appCount: 1,
            firstAppPath: '/automation/projects/1/apps/5',
            rowProject: {...project, projectWorkflowIds: []},
        });

        expect(screen.getByRole('link', {name: 'Billing sync'})).toHaveAttribute(
            'href',
            '/automation/projects/1/apps/5'
        );
    });

    it('lists the data syncs in the contents column only when the project has some', () => {
        const {unmount} = renderRow(undefined, 1, {dataSyncCount: 2});

        expect(screen.getByText(/^2 workflows · 1 agent · 2 data syncs/)).toBeInTheDocument();

        unmount();

        renderRow(undefined, 1);

        expect(screen.queryByText(/data sync/)).not.toBeInTheDocument();
    });

    it('leaves out the workflow count when the project only has agents or data syncs', () => {
        const rowProject = {...project, developmentDeploymentCount: 0, projectWorkflowIds: []};

        const {unmount} = renderRow(undefined, 1, {rowProject});

        expect(screen.getByText('1 agent · 0 deployments')).toBeInTheDocument();

        unmount();

        renderRow(undefined, 0, {dataSyncCount: 1, rowProject});

        expect(screen.getByText('1 data sync · 0 deployments')).toBeInTheDocument();
    });

    it('keeps the workflow count of an empty project', () => {
        renderRow(undefined, 0, {
            rowProject: {...project, developmentDeploymentCount: 0, projectWorkflowIds: []},
        });

        expect(screen.getByText('0 workflows · 0 deployments')).toBeInTheDocument();
    });

    it('offers the data syncs tab even without data syncs', () => {
        renderRow('workflows');

        expect(screen.getByRole('tab', {name: 'Data Syncs (0) Beta'})).toBeInTheDocument();
    });

    it('shows the data sync list and its actions on the data syncs tab', () => {
        renderRow('dataSyncs', 2, {dataSyncCount: 1});

        expect(screen.getByText('Data sync list')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Data sync actions'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Workflow actions'})).not.toBeInTheDocument();
    });

    it('keeps the workflow actions on the workflows tab', () => {
        renderRow('workflows');

        expect(screen.getByText('Workflow list')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Workflow actions'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Agent actions'})).not.toBeInTheDocument();
    });

    it('lists the apps in the contents column', () => {
        renderRow(undefined, 0, {appCount: 1});

        expect(screen.getByText(/^2 workflows · 1 app/)).toBeInTheDocument();
    });

    it('shows the Apps tab with the app actions when it is open', () => {
        renderRow('apps', 0, {appCount: 3});

        expect(screen.getByRole('tab', {name: 'Apps (3)'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('App list')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'App actions'})).toBeInTheDocument();
    });
});
