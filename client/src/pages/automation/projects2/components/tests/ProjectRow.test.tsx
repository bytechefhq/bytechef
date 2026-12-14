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
    activeTab?: 'agents' | 'workflows',
    agentCount = 2,
    {firstAgentPath, rowProject = project}: {firstAgentPath?: string; rowProject?: Project} = {}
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
                        dateKind="modified"
                        deploymentsContent={<div>Deployment list</div>}
                        firstAgentPath={firstAgentPath}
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

    it('keeps the workflow actions on the workflows tab', () => {
        renderRow('workflows');

        expect(screen.getByText('Workflow list')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Workflow actions'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Agent actions'})).not.toBeInTheDocument();
    });
});
