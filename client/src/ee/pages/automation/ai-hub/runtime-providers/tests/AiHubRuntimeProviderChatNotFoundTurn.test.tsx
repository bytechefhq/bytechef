import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {AppendMessage, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const {setTextMock} = vi.hoisted(() => ({setTextMock: vi.fn()}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: setTextMock}}})),
}));

const hoisted = vi.hoisted(() => ({generateChatTitleMock: vi.fn(), updateChatMock: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useGenerateAiHubChatTitleMutation: () => ({mutate: hoisted.generateChatTitleMock}),
    useUpdateAiHubChatMutation: () => ({mutate: hoisted.updateChatMock}),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), info: vi.fn()},
}));

function getRuntimeOptions() {
    return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
        isRunning: boolean;
        onNew: (message: AppendMessage) => Promise<void>;
    };
}

const runErrorParts = (messages: ThreadMessageLike[]) =>
    messages.flatMap((message) =>
        Array.isArray(message.content)
            ? (message.content as unknown as Array<{data?: {code?: string; message: string}; type: string}>).filter(
                  (part) => part.type === 'data-run-error'
              )
            : []
    );

describe('AiHubRuntimeProvider when the chat of the turn no longer exists', () => {
    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(5);
        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubStore.setState({chatId: 'thread-1', messages: []});
        aiChatRetryableErrorStore.setState({currentError: undefined});

        vi.spyOn(globalThis, 'fetch').mockImplementation(
            async () =>
                new Response(JSON.stringify({detail: 'CHAT_NOT_FOUND', status: 404, title: 'Not Found'}), {
                    headers: {'Content-Type': 'application/json'},
                    status: 404,
                })
        );
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('tells the user to start a new chat and gives the typed text back to the composer', async () => {
        render(
            <QueryClientProvider client={new QueryClient()}>
                <AiHubRuntimeProvider>child</AiHubRuntimeProvider>
            </QueryClientProvider>
        );

        await act(async () => {
            await getRuntimeOptions().onNew({
                content: [{text: 'Build me a workflow', type: 'text'}],
            } as unknown as AppendMessage);
        });

        expect(runErrorParts(aiHubStore.getState().messages)).toEqual([
            {
                data: {
                    code: 'CHAT_NOT_FOUND',
                    message: 'This chat no longer exists. Start a new chat to continue.',
                },
                type: 'data-run-error',
            },
        ]);
        expect(setTextMock).toHaveBeenCalledWith('Build me a workflow');
        expect(toast.error).not.toHaveBeenCalled();
        expect(aiChatRetryableErrorStore.getState().currentError).toBeUndefined();
        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(hoisted.updateChatMock).not.toHaveBeenCalled();
        expect(hoisted.generateChatTitleMock).not.toHaveBeenCalled();
    });
});
