import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {type ReactNode} from 'react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useAiSkillCreateWithAi from '../useAiSkillCreateWithAi';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    mutationOptions: {current: undefined as {onError: (error: Error) => void} | undefined},
    navigate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useCreateAiSkillWithAiMutation: (options: {onError: (error: Error) => void}) => {
        hoisted.mutationOptions.current = options;

        return {isPending: false, mutate: hoisted.mutate};
    },
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => hoisted.navigate,
}));

vi.mock('sonner', () => ({toast: {error: vi.fn()}}));

describe('useAiSkillCreateWithAi', () => {
    let queryClient: QueryClient;

    beforeEach(() => {
        vi.clearAllMocks();

        environmentStore.setState({currentEnvironmentId: 2});

        queryClient = new QueryClient();
    });

    afterEach(() => {
        useAiSkillsStore.setState({copilotPendingSkillId: null});
        useCopilotStore.setState({keepConversationOnNavigation: false});
        useCopilotPanelStore.getState().setCopilotPanelOpen(false);
    });

    const renderCreateWithAi = (onCreated?: () => void) => {
        const wrapper = ({children}: {children: ReactNode}) => (
            <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
        );

        return renderHook(() => useAiSkillCreateWithAi({onCreated}), {wrapper});
    };

    const completeCreation = (skillId: string) => {
        const [, {onSuccess}] = hoisted.mutate.mock.calls[0];

        act(() => {
            onSuccess({createAiSkillWithAi: {id: skillId}});
        });
    };

    it('asks the server to write the skill from the brief without navigating or opening Copilot yet', () => {
        const {result} = renderCreateWithAi();

        act(() => {
            result.current.createWithAi('pero peric');
        });

        expect(hoisted.mutate).toHaveBeenCalledWith({brief: 'pero peric', environmentId: '2'}, expect.anything());
        expect(hoisted.navigate).not.toHaveBeenCalled();
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
    });

    it('opens the written skill and asks its page to open Copilot', () => {
        const onCreated = vi.fn();

        const {result} = renderCreateWithAi(onCreated);

        act(() => {
            result.current.createWithAi('pero peric');
        });

        completeCreation('1062');

        expect(onCreated).toHaveBeenCalled();
        expect(useAiSkillsStore.getState().copilotPendingSkillId).toBe('1062');
        expect(hoisted.navigate).toHaveBeenCalledWith('/settings/ai/skills/1062');
        expect(useCopilotStore.getState().keepConversationOnNavigation).toBe(false);
    });

    it('keeps an already open panel from resetting when it follows the navigation', () => {
        useCopilotPanelStore.getState().setCopilotPanelOpen(true);

        const {result} = renderCreateWithAi();

        act(() => {
            result.current.createWithAi('pero peric');
        });

        completeCreation('1064');

        expect(useCopilotStore.getState().keepConversationOnNavigation).toBe(true);
    });

    it('reports a failed creation and leaves Copilot closed', () => {
        renderCreateWithAi();

        act(() => {
            hoisted.mutationOptions.current?.onError(new Error('Skill generation failed'));
        });

        expect(toast.error).toHaveBeenCalledWith('Failed to create skill', {description: 'Skill generation failed'});
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
    });
});
