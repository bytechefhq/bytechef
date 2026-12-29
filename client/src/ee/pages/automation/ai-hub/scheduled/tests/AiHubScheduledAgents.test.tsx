import {TooltipProvider} from '@/components/ui/tooltip';
import AiHubScheduledAgents from '@/ee/pages/automation/ai-hub/scheduled/AiHubScheduledAgents';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {agentListMock, useAgentsMock} = vi.hoisted(() => ({agentListMock: vi.fn(), useAgentsMock: vi.fn()}));

vi.mock('@/pages/automation/agents/hooks/useAgents', () => ({default: useAgentsMock}));
vi.mock('@/pages/automation/agents/components/agent-list/AgentList', () => ({
    default: (props: {agents: {id: string}[]}) => {
        agentListMock(props.agents);

        return <div data-testid="agent-list" />;
    },
}));
vi.mock('@/pages/automation/agents/components/AgentDialog', () => ({
    default: ({triggerNode}: {triggerNode?: React.ReactNode}) => <>{triggerNode}</>,
}));
vi.mock('@/ee/pages/automation/ai-hub/chats/AiHubChatsSidebar', () => ({
    default: () => <div data-testid="ai-hub-chats-sidebar" />,
}));

const scheduledAgent = {
    channels: [{channelType: 'schedule', id: 'schedule-1', parameters: {frequencyKind: 'DAILY', timeOfDay: '09:00'}}],
    id: 'agent-1',
    title: 'Digest',
};
const renderPage = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter initialEntries={['/automation/ai-hub/scheduled']}>
                <TooltipProvider>
                    <Routes>
                        <Route element={<AiHubScheduledAgents />} path="/automation/ai-hub/scheduled" />

                        <Route element={<div>AI Hub home</div>} path="/automation/ai-hub" />
                    </Routes>
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

describe('AiHubScheduledAgents', () => {
    beforeEach(() => {
        agentListMock.mockReset();
        environmentStore.setState({currentEnvironmentId: 0});
        useAgentsMock.mockReturnValue({agents: [], agentsError: undefined, agentsIsLoading: false});
    });

    it('lists scheduled agents through the Agents list, so a row reads the same on both pages', () => {
        useAgentsMock.mockReturnValue({
            agents: [scheduledAgent],
            agentsError: undefined,
            agentsIsLoading: false,
        });

        renderPage();

        expect(screen.getByTestId('agent-list')).toBeInTheDocument();
        expect(agentListMock).toHaveBeenCalledWith([scheduledAgent]);
    });
    it('leaves out agents that carry no schedule', () => {
        useAgentsMock.mockReturnValue({
            agents: [
                {channels: [{channelType: 'slack', id: 'slack-1', parameters: {}}], id: 'agent-2', title: 'Chatty'},
            ],
            agentsError: undefined,
            agentsIsLoading: false,
        });

        renderPage();

        expect(agentListMock).not.toHaveBeenCalled();
        expect(screen.getByText('No scheduled tasks')).toBeInTheDocument();
    });
    it('opens the AI Hub instead outside the Development environment', () => {
        environmentStore.setState({currentEnvironmentId: 2});

        renderPage();

        expect(screen.getByText('AI Hub home')).toBeInTheDocument();
        expect(screen.queryByText('No scheduled tasks')).not.toBeInTheDocument();
    });

    it('keeps the AI Hub sidebar', () => {
        renderPage();

        expect(screen.getByTestId('ai-hub-chats-sidebar')).toBeInTheDocument();
    });

    it('offers the create action from the empty state when nothing is scheduled', () => {
        renderPage();

        expect(screen.getByText('No scheduled tasks')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Task'})).toBeInTheDocument();
    });
});
