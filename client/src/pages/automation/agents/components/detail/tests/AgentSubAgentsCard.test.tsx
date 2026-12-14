import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentSubAgentsCard from '../AgentSubAgentsCard';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
    Element.prototype.scrollIntoView = vi.fn();
});

const {addAgentElementMutate, deleteAgentElementMutate, invalidateAgentQueriesMock, mutationOptions, toastErrorMock} =
    vi.hoisted(() => ({
        addAgentElementMutate: vi.fn(),
        deleteAgentElementMutate: vi.fn(),
        invalidateAgentQueriesMock: vi.fn(),
        mutationOptions: {} as Record<string, {onError: (error: unknown) => void; onSuccess: () => void}>,
        toastErrorMock: vi.fn(),
    }));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: (options: never) => {
        mutationOptions.add = options;

        return {isPending: false, mutate: addAgentElementMutate};
    },
    useAiAgentsQuery: vi.fn(),
    useDeleteAiAgentElementMutation: (options: never) => {
        mutationOptions.delete = options;

        return {isPending: false, mutate: deleteAgentElementMutate};
    },
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({default: invalidateAgentQueriesMock}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 4})),
}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock}}));

const {useAiAgentsQuery} = await import('@/shared/middleware/graphql');

const mockUseAiAgentsQuery = vi.mocked(useAiAgentsQuery);

const AGENTS = [
    {id: 'agent-1', title: 'Support Agent'},
    {id: 'agent-2', title: 'Billing Agent'},
    {id: 'agent-3', title: 'Shipping Agent'},
    null,
];

const SUB_AGENT_ELEMENT = {
    connectionId: null,
    id: 'element-1',
    kind: 'SUB_AGENT',
    parameters: {},
    position: 0,
    referenceId: 'agent-2',
};

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
};

beforeEach(() => {
    addAgentElementMutate.mockReset();
    deleteAgentElementMutate.mockReset();
    invalidateAgentQueriesMock.mockReset();
    toastErrorMock.mockReset();
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    mockUseAiAgentsQuery.mockReset().mockReturnValue({data: {aiAgents: AGENTS}} as any);
});

describe('AgentSubAgentsCard', () => {
    it('queries the agents of the current workspace', () => {
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[]} />);

        expect(mockUseAiAgentsQuery).toHaveBeenCalledWith({workspaceId: '4'});
    });

    it('shows the empty state when other agents exist but none is attached', () => {
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No sub-agents added yet.')).toBeInTheDocument();
    });

    it('explains that there is nothing to add when the agent is alone in the workspace', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        mockUseAiAgentsQuery.mockReturnValue({data: {aiAgents: [AGENTS[0]]}} as any);

        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No other agents available in this workspace yet.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add sub-agent'})).toBeDisabled();
    });

    it('adds the chosen agent as a sub-agent, never offering the agent itself or an attached one', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[SUB_AGENT_ELEMENT] as any} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add sub-agent'}));
        await userEvent.click(screen.getByLabelText('Agent'));

        expect(screen.queryByRole('option', {name: 'Support Agent'})).not.toBeInTheDocument();
        expect(screen.queryByRole('option', {name: 'Billing Agent'})).not.toBeInTheDocument();

        await userEvent.click(await screen.findByRole('option', {name: 'Shipping Agent'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAgentElementMutate).toHaveBeenCalledWith({
            input: {agentId: 'agent-1', kind: 'SUB_AGENT', referenceId: 'agent-3'},
        });
    });

    it('says no agents are left once every other agent is attached', async () => {
        wrap(
            <AgentSubAgentsCard
                agentId="agent-1"
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                elements={[SUB_AGENT_ELEMENT, {...SUB_AGENT_ELEMENT, id: 'element-2', referenceId: 'agent-3'}] as any}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Add sub-agent'}));

        expect(screen.getByText('No agents left to add')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add'})).toBeDisabled();
    });

    it('refreshes the agent and closes the picker once the sub-agent is added', async () => {
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add sub-agent'}));

        act(() => {
            mutationOptions.add.onSuccess();
        });

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
        expect(screen.queryByRole('button', {name: 'Add'})).not.toBeInTheDocument();
    });

    it('deletes an attached sub-agent and refreshes the agent', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[SUB_AGENT_ELEMENT] as any} />);

        expect(screen.getByText('Billing Agent')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete Billing Agent'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'element-1'});

        mutationOptions.delete.onSuccess();

        expect(invalidateAgentQueriesMock).toHaveBeenCalled();
    });

    it('shows the reference id of a sub-agent that is no longer in the workspace', () => {
        wrap(
            <AgentSubAgentsCard
                agentId="agent-1"
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                elements={[{...SUB_AGENT_ELEMENT, referenceId: 'agent-gone'}] as any}
            />
        );

        expect(screen.getByText('agent-gone')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Delete sub-agent'})).toBeInTheDocument();
    });

    it('shows the error of a failed add or delete, or a generic message', () => {
        wrap(<AgentSubAgentsCard agentId="agent-1" elements={[]} />);

        mutationOptions.add.onError(new Error('Cycle detected'));
        mutationOptions.add.onError('boom');
        mutationOptions.delete.onError('boom');

        expect(toastErrorMock).toHaveBeenCalledWith('Cycle detected');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to add the sub-agent.');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to remove the sub-agent.');
    });
});
