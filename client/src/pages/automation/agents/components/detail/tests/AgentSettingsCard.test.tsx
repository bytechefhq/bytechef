import AgentSettingsCard from '@/pages/automation/agents/components/detail/AgentSettingsCard';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {updateAiAgentSettingsMutate} = vi.hoisted(() => ({updateAiAgentSettingsMutate: vi.fn()}));

vi.mock('@/pages/automation/agents/components/detail/AgentApprovalSettings', () => ({default: () => null}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: () => ({isPending: false, mutate: vi.fn()}),
    useDeleteAiAgentElementMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateAiAgentSettingsMutation: () => ({isPending: false, mutate: updateAiAgentSettingsMutate}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));

const renderCard = (settings: unknown) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AgentSettingsCard agentId="agent-1" channels={[]} elements={[]} settings={settings} />
        </QueryClientProvider>
    );

const enterMaxToolCalls = (value: string) => {
    const input = screen.getByLabelText('Max tool calls');

    fireEvent.change(input, {target: {value}});
    fireEvent.blur(input);

    return input;
};

beforeEach(() => {
    updateAiAgentSettingsMutate.mockReset();
});

describe('AgentSettingsCard', () => {
    it('saves the max tool calls', () => {
        renderCard({});

        enterMaxToolCalls('30');

        expect(updateAiAgentSettingsMutate).toHaveBeenCalledWith(
            expect.objectContaining({settings: expect.objectContaining({maxToolCalls: 30})})
        );
    });

    it('lowers a max tool calls value above the upper limit to 1000', () => {
        renderCard({});

        const input = enterMaxToolCalls('5000');

        expect(input).toHaveValue(1000);
        expect(updateAiAgentSettingsMutate).toHaveBeenCalledWith(
            expect.objectContaining({settings: expect.objectContaining({maxToolCalls: 1000})})
        );
    });

    it('clears a max tool calls value below 1', () => {
        renderCard({maxToolCalls: 30});

        const input = enterMaxToolCalls('0');

        expect(input).toHaveValue(null);
        expect(updateAiAgentSettingsMutate.mock.calls[0][0].settings).not.toHaveProperty('maxToolCalls');
    });
});
