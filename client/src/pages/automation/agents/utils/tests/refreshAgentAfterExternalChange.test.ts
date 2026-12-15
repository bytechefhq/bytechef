import {useAgentExternalChangeStore} from '@/pages/automation/agents/stores/useAgentExternalChangeStore';
import refreshAgentAfterExternalChange from '@/pages/automation/agents/utils/refreshAgentAfterExternalChange';
import {QueryClient, QueryObserver} from '@tanstack/react-query';
import {waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

describe('refreshAgentAfterExternalChange', () => {
    beforeEach(() => {
        useAgentExternalChangeStore.setState({revision: 0});
    });

    it('bumps the revision only after the agent queries were invalidated', async () => {
        const queryClient = new QueryClient();

        queryClient.setQueryData(['aiAgent', {id: 'agent-1'}], {aiAgent: {instructions: 'Be terse.'}});

        const pendingInvalidations: Array<() => void> = [];

        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries').mockImplementation(
            () =>
                new Promise<void>((resolve) => {
                    pendingInvalidations.push(resolve);
                })
        );

        const refresh = refreshAgentAfterExternalChange(queryClient);

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgent']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgents']});
        expect(useAgentExternalChangeStore.getState().revision).toBe(0);

        queryClient.setQueryData(['aiAgent', {id: 'agent-1'}], {aiAgent: {instructions: 'Be verbose.'}});

        pendingInvalidations.forEach((resolveInvalidation) => resolveInvalidation());

        await refresh;

        expect(useAgentExternalChangeStore.getState().revision).toBe(1);
    });

    it('waits for the refetched agent before it compares it with the previous one', async () => {
        let instructions = 'Be terse.';

        const queryClient = new QueryClient();

        const unsubscribe = new QueryObserver(queryClient, {
            queryFn: async () => {
                await new Promise((resolve) => setTimeout(resolve, 5));

                return {aiAgent: {instructions}};
            },
            queryKey: ['aiAgent', {id: 'agent-1'}],
        }).subscribe(() => {});

        await waitFor(() => {
            expect(queryClient.getQueryData(['aiAgent', {id: 'agent-1'}])).toEqual({aiAgent: {instructions}});
        });

        instructions = 'Be verbose.';

        await refreshAgentAfterExternalChange(queryClient);

        unsubscribe();

        expect(useAgentExternalChangeStore.getState().revision).toBe(1);
    });

    it('leaves the revision alone when the refetched agent did not change', async () => {
        const queryClient = new QueryClient();

        queryClient.setQueryData(['aiAgent', {id: 'agent-1'}], {aiAgent: {instructions: 'Be terse.'}});

        vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue();

        await refreshAgentAfterExternalChange(queryClient);

        expect(useAgentExternalChangeStore.getState().revision).toBe(0);
    });
});
