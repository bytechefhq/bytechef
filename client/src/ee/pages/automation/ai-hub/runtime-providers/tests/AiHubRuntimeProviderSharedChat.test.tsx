import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {EventType} from '@ag-ui/core';
import {AppendMessage, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const {cancelRunMock, createChatMock, generateChatTitleMock, truncateMock, updateChatMock} = vi.hoisted(() => ({
    cancelRunMock: vi.fn(),
    createChatMock: vi.fn(),
    generateChatTitleMock: vi.fn(),
    truncateMock: vi.fn(),
    updateChatMock: vi.fn(),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCancelAiHubRunMutation: () => ({mutate: cancelRunMock}),
    useCreateAiHubChatMutation: () => ({mutateAsync: createChatMock}),
    useGenerateAiHubChatTitleMutation: () => ({mutate: generateChatTitleMock}),
    useTruncateAiHubChatMessagesMutation: () => ({mutateAsync: truncateMock}),
    useUpdateAiHubChatMutation: () => ({mutate: updateChatMock}),
}));

vi.mock('sonner', () => ({toast: {error: vi.fn(), info: vi.fn()}}));

const OWNER_MESSAGE: ThreadMessageLike = {
    content: 'Score the leads',
    id: 'event-1',
    metadata: {custom: {author: {displayName: 'Ana Horvat', id: '2'}}},
    role: 'user',
};

const MY_MESSAGE: ThreadMessageLike = {
    content: 'And sort them',
    id: 'event-3',
    metadata: {custom: {author: {displayName: 'Me', id: '1'}}},
    role: 'user',
};

const TRANSCRIPT: ThreadMessageLike[] = [
    OWNER_MESSAGE,
    {content: 'Scored.', id: 'event-2', role: 'assistant'},
    MY_MESSAGE,
    {content: 'Sorted.', id: 'event-4', role: 'assistant'},
];

let runBodies: Array<{messages: Array<{content: string; id: string}>}> = [];

const respondWithFinishedRun = () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
        if (!String(input).endsWith('/internal/ai/chat/ai_hub')) {
            throw new Error('offline');
        }

        runBodies.push(JSON.parse(String(init?.body)));

        const events = [EventType.RUN_STARTED, EventType.RUN_FINISHED];

        return new Response(
            events.map((type) => `data: ${JSON.stringify({runId: 'run-1', threadId: 'thread-9', type})}\n\n`).join(''),
            {headers: {'Content-Type': 'text/event-stream'}, status: 200}
        );
    });
};

const getRuntimeOptions = () =>
    vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
        onCancel: () => Promise<void>;
        onEdit: (message: AppendMessage) => Promise<void>;
        onNew: (message: AppendMessage) => Promise<void>;
        onReload: (parentId: string | null) => Promise<void>;
    };

const send = (text: string) =>
    act(() => getRuntimeOptions().onNew({content: [{text, type: 'text'}]} as unknown as AppendMessage));

const renderProvider = () => {
    const queryClient = new QueryClient();

    render(
        <QueryClientProvider client={queryClient}>
            <AiHubRuntimeProvider>child</AiHubRuntimeProvider>
        </QueryClientProvider>
    );

    return queryClient;
};

describe('AiHubRuntimeProvider in a chat that someone else shared', () => {
    beforeEach(() => {
        runBodies = [];

        vi.clearAllMocks();

        truncateMock.mockResolvedValue({truncateAiHubChatMessages: 2});

        authenticationStore.setState({account: {id: 1} as never});
        useWorkspaceStore.setState({currentWorkspaceId: 1});
        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubStore.setState({chatId: 'thread-9', messages: TRANSCRIPT, messagesLoading: false});

        respondWithFinishedRun();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('sends a message without creating, updating or titling the chat', async () => {
        openSharedChat();
        renderProvider();

        await send('Thanks');

        expect(runBodies).toHaveLength(1);
        expect(createChatMock).not.toHaveBeenCalled();
        expect(updateChatMock).not.toHaveBeenCalled();
        expect(generateChatTitleMock).not.toHaveBeenCalled();
    });

    it('still updates and titles an own chat after a turn', async () => {
        aiHubChatsStore.setState({currentChatId: 9, ownChatId: 9});
        renderProvider();

        await send('Thanks');

        expect(updateChatMock).toHaveBeenCalled();
        expect(generateChatTitleMock).toHaveBeenCalled();
    });

    it('sends nothing in a view only chat', async () => {
        openSharedChat({canParticipate: false});
        renderProvider();

        await send('Thanks');

        expect(runBodies).toEqual([]);
        expect(aiHubStore.getState().messages).toBe(TRANSCRIPT);
        expect(toast.info).toHaveBeenCalledWith('You can view this chat but not send messages.');
    });

    it('reads the shared chats again when the server refuses the message', async () => {
        vi.spyOn(globalThis, 'fetch').mockImplementation(
            async () =>
                new Response(JSON.stringify({errorCode: 'ACCESS_DENIED', status: 403}), {
                    headers: {'Content-Type': 'application/json'},
                    status: 403,
                })
        );

        openSharedChat();

        const invalidateQueriesSpy = vi.spyOn(renderProvider(), 'invalidateQueries');

        await send('Thanks');

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiHubSharedChats']});
    });

    it('refuses to edit or refresh a turn of another person', async () => {
        openSharedChat();
        renderProvider();

        await act(() =>
            getRuntimeOptions().onEdit({
                content: [{text: 'Score them again', type: 'text'}],
                sourceId: 'event-1',
            } as unknown as AppendMessage)
        );
        await act(() => getRuntimeOptions().onReload('event-1'));

        expect(truncateMock).not.toHaveBeenCalled();
        expect(runBodies).toEqual([]);
        expect(toast.error).toHaveBeenCalledTimes(2);
    });

    it('refreshes the reply to an own message under the same message id', async () => {
        openSharedChat();
        renderProvider();

        await act(() => getRuntimeOptions().onReload('event-3'));

        expect(truncateMock).toHaveBeenCalledWith(expect.objectContaining({keepMessage: true, messageId: 'event-3'}));
        expect(runBodies[0].messages[0].id).toBe('event-3');
    });

    it('keeps the message id and the author when the owner refreshes the reply to another person', async () => {
        aiHubChatsStore.setState({currentChatId: 9, ownChatId: 9});
        authenticationStore.setState({account: {id: 2} as never});
        renderProvider();

        await act(() => getRuntimeOptions().onReload('event-3'));

        expect(truncateMock).toHaveBeenCalledWith(expect.objectContaining({keepMessage: true, messageId: 'event-3'}));
        expect(runBodies[0].messages[0]).toMatchObject({content: 'And sort them', id: 'event-3'});
        expect(aiHubStore.getState().messages[2]).toBe(MY_MESSAGE);
    });

    it('stops only a run the user started, and names it', async () => {
        openSharedChat();
        aiHubRunStateStore.setState({runIdByChat: {'thread-9': 'run-ana'}});
        renderProvider();

        await act(() => getRuntimeOptions().onCancel());

        expect(cancelRunMock).not.toHaveBeenCalled();

        aiHubRunStateStore.getState().setOwnChatRunId('thread-9', 'run-ana');

        await act(() => getRuntimeOptions().onCancel());

        expect(cancelRunMock).toHaveBeenCalledWith({id: '9', runId: 'run-ana', workspaceId: '1'});
    });

    it('stops an own run that no status has reported yet', async () => {
        openSharedChat();
        renderProvider();

        let finishRun: () => void = () => {};

        vi.spyOn(globalThis, 'fetch').mockImplementation(
            () =>
                new Promise((_, reject) => {
                    finishRun = () => reject(new DOMException('Aborted', 'AbortError'));
                })
        );

        let turn: Promise<void> = Promise.resolve();

        await act(async () => {
            turn = getRuntimeOptions().onNew({content: [{text: 'Hi', type: 'text'}]} as unknown as AppendMessage);
        });

        await act(() => getRuntimeOptions().onCancel());

        const runId = aiHubRunStateStore.getState().runIdByChat['thread-9'];

        expect(runId).toBeTruthy();
        expect(cancelRunMock).toHaveBeenCalledWith({id: '9', runId, workspaceId: '1'});

        await act(async () => {
            finishRun();

            await turn;
        });
    });

    it('marks a refresh as a local operation until its turn ends', async () => {
        const countOperations = () => aiHubRunStateStore.getState().localOperationCountByChat['thread-9'] ?? 0;
        let countDuringTruncate = 0;

        truncateMock.mockImplementation(async () => {
            countDuringTruncate = countOperations();

            return {truncateAiHubChatMessages: 2};
        });

        openSharedChat();
        renderProvider();

        await act(() => getRuntimeOptions().onReload('event-3'));

        expect(countDuringTruncate).toBe(1);
        expect(countOperations()).toBe(0);
    });
});
