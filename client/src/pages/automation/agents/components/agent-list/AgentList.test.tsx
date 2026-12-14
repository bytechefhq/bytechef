import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {AiAgent} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AgentList from './AgentList';

const {agentListItemMock, projectDeploymentDialogMock, projectDeploymentsRefetchMock, projectsQueryDataMock} =
    vi.hoisted(() => ({
        agentListItemMock: vi.fn(),
        projectDeploymentDialogMock: vi.fn(),
        projectDeploymentsRefetchMock: vi.fn(),
        projectsQueryDataMock: [
            {id: 2, lastProjectVersion: 3, lastPublishedDate: new Date('2026-01-05T10:00:00Z'), name: 'Zeta Project'},
            {id: 1, lastProjectVersion: 1, lastStatus: 'DRAFT', name: 'Alpha Project'},
        ] as unknown[],
    }));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 7})),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({
        data: projectsQueryDataMock,
    }),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', () => ({
    useGetWorkspaceProjectDeploymentsQuery: () => ({
        data: [],
        isFetching: false,
        refetch: projectDeploymentsRefetchMock,
    }),
}));

vi.mock('@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog', () => ({
    default: (props: {triggerNode?: ReactNode}) => {
        projectDeploymentDialogMock(props);

        return <div data-testid="project-deployment-dialog">{props.triggerNode}</div>;
    },
}));

vi.mock('./AgentListItem', () => ({
    default: (props: {agent: {id: string}}) => {
        agentListItemMock(props);

        return <li data-testid={`agent-item-${props.agent.id}`} />;
    },
}));

const renderList = (agents: Partial<AiAgent>[]) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <TooltipProvider>
                    <AgentList agents={agents as unknown as AiAgent[]} />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

describe('AgentList', () => {
    beforeEach(() => {
        agentListItemMock.mockClear();
    });

    it('groups agents under a heading for their project, sorted alphabetically by project name', () => {
        renderList([
            {id: 'agent-zeta', projectId: '2', title: 'Zeta Agent'},
            {id: 'agent-alpha', projectId: '1', title: 'Alpha Agent'},
        ]);

        const headings = screen.getAllByRole('link');

        expect(headings.map((heading) => heading.textContent)).toEqual(['Alpha Project', 'Zeta Project']);
    });

    it('keeps agents in their given order within a project', () => {
        renderList([
            {id: 'agent-second', projectId: '1', title: 'Second'},
            {id: 'agent-first', projectId: '1', title: 'First'},
        ]);

        expect(agentListItemMock.mock.calls.map((call) => call[0].agent.id)).toEqual(['agent-second', 'agent-first']);
    });

    it('shows the agent count next to the group’s expand/collapse control', () => {
        renderList([
            {id: 'agent-1', projectId: '1', title: 'First'},
            {id: 'agent-2', projectId: '1', title: 'Second'},
        ]);

        expect(screen.getByText('2 agents')).toBeInTheDocument();
    });

    it('links the project heading to the group’s first agent, matching the row badge’s own link shape', () => {
        renderList([
            {id: 'agent-1', projectId: '1', title: 'First'},
            {id: 'agent-2', projectId: '1', title: 'Second'},
        ]);

        expect(screen.getByRole('link')).toHaveAttribute('href', '/automation/projects/1/agents/agent-1');
    });

    it('lists the group’s agents expanded by default', () => {
        renderList([{id: 'agent-1', projectId: '1', title: 'Solo'}]);

        expect(screen.getByTestId('agent-item-agent-1')).toBeInTheDocument();
    });

    it('shows the published version and a Deploy button on the project row', () => {
        renderList([{id: 'agent-zeta', projectId: '2', title: 'Zeta Agent'}]);

        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.getByText('PUBLISHED')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Deploy'})).toBeInTheDocument();
        expect(screen.getByText(/Published at/)).toBeInTheDocument();
    });

    it('shows a draft badge and no Deploy button for a project with no published version', () => {
        renderList([{id: 'agent-alpha', projectId: '1', title: 'Alpha Agent'}]);

        expect(screen.getByText('V1')).toBeInTheDocument();
        expect(screen.getByText('DRAFT')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Deploy'})).not.toBeInTheDocument();
        expect(screen.getByText('Not yet published')).toBeInTheDocument();
    });

    it('invokes the project deployment dialog with the same props the Projects page uses', () => {
        renderList([{id: 'agent-zeta', projectId: '2', title: 'Zeta Agent'}]);

        expect(projectDeploymentDialogMock).toHaveBeenCalledWith(
            expect.objectContaining({
                showTabs: true,
            })
        );

        const [props] = projectDeploymentDialogMock.mock.calls[0];

        expect(props.projectDeployment).toEqual({name: 'Zeta Project', projectId: 2});
    });

    it('shows no folder icon beside the project row heading', () => {
        const {container} = renderList([{id: 'agent-1', projectId: '1', title: 'Solo'}]);

        expect(container.querySelector('.lucide-folder')).not.toBeInTheDocument();
    });

    it('collapses and expands the group from its agent count control, which covers the whole project row', () => {
        renderList([{id: 'agent-1', projectId: '1', title: 'Solo'}]);

        const trigger = screen.getByRole('button', {name: '1 agent'});

        expect(trigger).toHaveClass('after:absolute', 'after:inset-0');
        expect(screen.getByRole('link')).toHaveClass('relative', 'z-10');

        fireEvent.click(trigger);

        expect(screen.queryByTestId('agent-item-agent-1')).not.toBeInTheDocument();

        fireEvent.click(trigger);

        expect(screen.getByTestId('agent-item-agent-1')).toBeInTheDocument();
    });

    it('loads the project deployments when Deploy is clicked, without collapsing the group', async () => {
        projectDeploymentsRefetchMock.mockClear();

        renderList([{id: 'agent-zeta', projectId: '2', title: 'Zeta Agent'}]);

        fireEvent.click(screen.getByRole('button', {name: 'Deploy'}));

        await waitFor(() => expect(projectDeploymentsRefetchMock).toHaveBeenCalledTimes(1));

        expect(screen.getByTestId('agent-item-agent-zeta')).toBeInTheDocument();
    });

    it('does not load deployments for an agent whose project is not in the workspace list', () => {
        projectDeploymentsRefetchMock.mockClear();

        renderList([{id: 'agent-orphan', projectId: '99', title: 'Orphan'}]);

        expect(screen.getByRole('link')).toHaveTextContent('Untitled Project');
        expect(screen.queryByRole('button', {name: 'Deploy'})).not.toBeInTheDocument();
        expect(projectDeploymentsRefetchMock).not.toHaveBeenCalled();
    });
});
