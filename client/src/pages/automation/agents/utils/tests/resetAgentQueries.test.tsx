import {QueryClient, QueryClientProvider, useQuery} from '@tanstack/react-query';
import {act, render, screen, waitFor} from '@testing-library/react';
import {useState} from 'react';
import {describe, expect, it, vi} from 'vitest';

import AgentDetailContent from '../../AgentDetailContent';
import resetAgentQueries from '../resetAgentQueries';

const hoisted = vi.hoisted(() => ({
    fetchAgent: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAiAgentQuery: (variables: {id: string}) =>
        useQuery({queryFn: () => hoisted.fetchAgent(variables), queryKey: ['aiAgent', variables]}),
}));

vi.mock('@/pages/automation/agents/components/detail/AgentInstructionsCard', () => {
    const SeededInstructionsCard = ({instructions}: {instructions: string | null}) => {
        const [value] = useState(instructions ?? '');

        return <div data-testid="instructions">{value}</div>;
    };

    return {default: SeededInstructionsCard};
});

vi.mock('@/pages/automation/agents/components/detail/AgentChannelsCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentKnowledgeBaseCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentModelCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentScheduleCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentSettingsCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentSkillsCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentSubAgentsCard', () => ({default: () => null}));
vi.mock('@/pages/automation/agents/components/detail/AgentToolsCard', () => ({default: () => null}));

const agent = (instructions: string) => ({
    aiAgent: {channels: [], elements: [], id: 'agent-1', instructions, settings: {}},
});

describe('resetAgentQueries', () => {
    it('reseeds the cards from the server after the agent queries are reset', async () => {
        const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        hoisted.fetchAgent.mockResolvedValueOnce(agent('Draft instructions'));

        render(
            <QueryClientProvider client={queryClient}>
                <AgentDetailContent agentId="agent-1" />
            </QueryClientProvider>
        );

        expect(await screen.findByTestId('instructions')).toHaveTextContent('Draft instructions');

        let resolveRestoredAgent: (value: ReturnType<typeof agent>) => void = () => {};

        hoisted.fetchAgent.mockReturnValueOnce(
            new Promise((resolve) => {
                resolveRestoredAgent = resolve;
            })
        );

        act(() => resetAgentQueries(queryClient));

        await waitFor(() => expect(screen.queryByTestId('instructions')).not.toBeInTheDocument());

        act(() => resolveRestoredAgent(agent('Restored instructions')));

        expect(await screen.findByText('Restored instructions')).toBeInTheDocument();
    });
});
