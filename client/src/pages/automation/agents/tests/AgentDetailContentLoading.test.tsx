import AgentDetailContent from '@/pages/automation/agents/AgentDetailContent';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    queryRef: {current: {data: undefined, error: null as Error | null, isLoading: true}},
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiAgentQuery: () => hoisted.queryRef.current,
}));

const renderAgentDetailContent = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AgentDetailContent agentId="agent-1" className="max-w-none p-0" />
        </QueryClientProvider>
    );

describe('AgentDetailContent loading', () => {
    beforeEach(() => {
        hoisted.queryRef.current = {data: undefined, error: null, isLoading: true};
    });

    it('shows a skeleton with the page sections in the layout of the caller while the agent loads', () => {
        renderAgentDetailContent();

        expect(screen.getByTestId('agent-detail-content-skeleton')).toHaveClass('max-w-none', 'p-0');
        expect(screen.getAllByRole('heading', {level: 2}).map((heading) => heading.textContent)).toEqual([
            'Instructions',
            'Model',
            'Channels',
            'Tools',
            'Skills',
            'Knowledge base',
            'Sub-agents',
            'Schedules',
        ]);
    });

    it('shows the error instead of the skeleton when the agent cannot be loaded', () => {
        hoisted.queryRef.current = {data: undefined, error: new Error('failed'), isLoading: false};

        renderAgentDetailContent();

        expect(screen.getByText('Some error occurred.')).toBeInTheDocument();
        expect(screen.queryByTestId('agent-detail-content-skeleton')).not.toBeInTheDocument();
    });
});
