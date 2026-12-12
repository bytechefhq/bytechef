import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import useAgentActions from '../useAgentActions';

const hoisted = vi.hoisted(() => ({
    deleteOptions: undefined as {onSuccess?: () => void} | undefined,
    navigate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDeleteAiAgentMutation: (options: typeof hoisted.deleteOptions) => {
        hoisted.deleteOptions = options;

        return {isPending: false, mutate: vi.fn()};
    },
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => hoisted.navigate,
}));

describe('useAgentActions', () => {
    it('refreshes the agents and their deployments after an agent is deleted', () => {
        const queryClient = new QueryClient();

        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        renderHook(() => useAgentActions({agentId: 'agent-1', navigateOnDelete: false}), {
            wrapper: ({children}: {children: ReactNode}) => (
                <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
            ),
        });

        act(() => {
            hoisted.deleteOptions?.onSuccess?.();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgents']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgentDeployments']});
    });
});
