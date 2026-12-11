import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {type ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useAiSkillCreateWithAi from '../useAiSkillCreateWithAi';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    navigate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useCreateAiSkillFromInstructionsMutation: () => ({isPending: false, mutate: hoisted.mutate}),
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

        queryClient = new QueryClient();
    });

    afterEach(() => {
        useCopilotStore.setState({globalPanelConversationToken: null, pendingPrompt: undefined});
        useCopilotPanelStore.getState().setCopilotPanelOpen(false);
    });

    const renderCreateWithAi = (onCreated?: () => void) => {
        const wrapper = ({children}: {children: ReactNode}) => (
            <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
        );

        return renderHook(() => useAiSkillCreateWithAi({onCreated}), {wrapper});
    };

    it('saves a draft skill from the brief before Copilot opens', () => {
        const {result} = renderCreateWithAi();

        act(() => {
            result.current.createWithAi('pero peric');
        });

        expect(hoisted.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                description: 'pero peric',
                instructions: 'pero peric',
                name: expect.stringMatching(/^pero-peric-[a-z0-9]+$/),
            }),
            expect.anything()
        );
        expect(hoisted.navigate).not.toHaveBeenCalled();
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
    });

    it('opens the saved skill, then Copilot with the brief and the draft skill id', () => {
        const onCreated = vi.fn();

        const {result} = renderCreateWithAi(onCreated);

        act(() => {
            result.current.createWithAi('pero peric');
        });

        const [, {onSuccess}] = hoisted.mutate.mock.calls[0];

        act(() => {
            onSuccess({createAiSkillFromInstructions: {id: '1062'}});
        });

        const {context, pendingPrompt} = useCopilotStore.getState();

        expect(onCreated).toHaveBeenCalled();
        expect(hoisted.navigate).toHaveBeenCalledWith('/settings/ai/skills/1062');
        expect(context).toEqual({
            mode: MODE.BUILD,
            parameters: {intent: 'create_skill', skillId: '1062'},
            source: Source.SKILLS,
        });
        expect(pendingPrompt).toBe('pero peric');
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(true);
    });
});
