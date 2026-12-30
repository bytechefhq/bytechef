import AgentSettingsCard from '@/pages/automation/agents/components/detail/AgentSettingsCard';
import {AiAgentRespondent, AiAgentRespondentPlace} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {updateAiAgentSettingsMutate} = vi.hoisted(() => ({updateAiAgentSettingsMutate: vi.fn()}));

vi.mock('@/pages/automation/agents/components/detail/AgentApprovalSettings', () => ({
    default: ({respondents}: {respondents: unknown[]}) => <div>{`respondents: ${respondents.length}`}</div>,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    AiAgentRespondentPlace: {Bytechef: 'BYTECHEF'},
    useAddAiAgentElementMutation: () => ({isPending: false, mutate: vi.fn()}),
    useDeleteAiAgentElementMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateAiAgentSettingsMutation: () => ({isPending: false, mutate: updateAiAgentSettingsMutate}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));

const renderCard = (settings: unknown, respondents: AiAgentRespondent[] = []) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AgentSettingsCard
                agentId="agent-1"
                channels={[]}
                elements={[]}
                respondents={respondents}
                settings={settings}
            />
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
    it('passes the people who can answer to the approval settings', () => {
        renderCard({}, [{activeAccount: true, id: 'ana@example.com', place: AiAgentRespondentPlace.Bytechef}]);

        expect(screen.getByText('respondents: 1')).toBeInTheDocument();
    });

    it('does not send the list with the other settings', () => {
        renderCard({}, [{activeAccount: true, id: 'ana@example.com', place: AiAgentRespondentPlace.Bytechef}]);

        enterMaxToolCalls('30');

        expect(updateAiAgentSettingsMutate).toHaveBeenCalledTimes(1);
        expect(updateAiAgentSettingsMutate.mock.calls[0][0].settings).not.toHaveProperty('respondents');
    });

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

    it('shows the settings of a change made elsewhere without closing the approval settings', () => {
        const createCard = (settings: unknown, externalChangeRevision: number) => (
            <AgentSettingsCard
                agentId="agent-1"
                channels={[]}
                elements={[]}
                externalChangeRevision={externalChangeRevision}
                respondents={[]}
                settings={settings}
            />
        );

        const queryClient = new QueryClient();

        const {rerender} = render(createCard({maxToolCalls: 30, thinking: false}, 0), {
            wrapper: ({children}) => <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>,
        });

        const approvalSettings = screen.getByText('respondents: 0');

        rerender(createCard({maxToolCalls: 40, thinking: true}, 1));

        expect(screen.getByLabelText('Max tool calls')).toHaveValue(40);
        expect(screen.getByRole('switch', {name: 'Thinking'})).toBeChecked();
        expect(screen.getByText('respondents: 0')).toBe(approvalSettings);
    });

    it('clears a max tool calls value below 1', () => {
        renderCard({maxToolCalls: 30});

        const input = enterMaxToolCalls('0');

        expect(input).toHaveValue(null);
        expect(updateAiAgentSettingsMutate.mock.calls[0][0].settings).not.toHaveProperty('maxToolCalls');
    });
});
