import {type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {type AiHubChatStatusI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {
    aiHubRunStateStore,
    isOwnRun,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {AiHubChatVisibility} from '@/shared/middleware/graphql';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {QueryClient, QueryClientProvider, focusManager} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode, createElement} from 'react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const {grantsRef, ownChatRef, refreshChatMock, sharedChatsQueryRef} = vi.hoisted(() => ({
    grantsRef: {current: [] as Array<{displayName: string; id: string}>},
    ownChatRef: {current: undefined as AiHubChatI | undefined},
    refreshChatMock: vi.fn(),
    sharedChatsQueryRef: {
        current: {data: undefined, dataUpdatedAt: 0, isSuccess: false} as {
            data: AiHubChatI[] | undefined;
            dataUpdatedAt: number;
            isSuccess: boolean;
        },
    },
}));

vi.mock('sonner', () => ({toast: {error: vi.fn(), info: vi.fn()}}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 3}),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat', () => ({refreshChat: refreshChatMock}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useAiHubSharedChats', () => ({
    default: () => sharedChatsQueryRef.current,
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', async () => {
    const {useAiHubChatsStore} = await import('@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore');

    const useCurrentAiHubChat = () => useAiHubChatsStore((state) => state.sharedChat) ?? ownChatRef.current;

    return {default: useCurrentAiHubChat};
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubChatGrantsQuery: (_variables: unknown, {enabled}: {enabled: boolean}) => ({
        data: enabled ? {aiHubChatGrants: grantsRef.current} : undefined,
    }),
}));

const {AI_HUB_CHAT_STATUS_POLL_INTERVAL, useAiHubChatStatusPoll} = await import('../useAiHubChatStatusPoll');

let chatStatuses: AiHubChatStatusI[] = [];

const fetchMock = vi.fn<(url: string) => Promise<Response>>(
    async () => new Response(JSON.stringify(chatStatuses), {status: 200})
);

const buildStatus = (overrides: Partial<AiHubChatStatusI> = {}): AiHubChatStatusI => ({
    activeRunId: null,
    activeRunUserId: null,
    eventVersion: 4,
    pendingApproval: false,
    threadId: 'thread-9',
    ...overrides,
});

const renderPoll = async () => {
    const queryClient = new QueryClient();

    renderHook(() => useAiHubChatStatusPoll(), {
        wrapper: ({children}: {children: ReactNode}) =>
            createElement(QueryClientProvider, {client: queryClient}, children),
    });

    await act(() => vi.advanceTimersByTimeAsync(SETTLE_TIME));
};

const SETTLE_TIME = 10;

const pollAgain = () => act(() => vi.advanceTimersByTimeAsync(AI_HUB_CHAT_STATUS_POLL_INTERVAL + SETTLE_TIME));

describe('useAiHubChatStatusPoll', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.clearAllMocks();
        vi.stubGlobal('fetch', fetchMock);

        chatStatuses = [buildStatus()];
        grantsRef.current = [];
        ownChatRef.current = undefined;
        sharedChatsQueryRef.current = {data: undefined, dataUpdatedAt: 0, isSuccess: false};

        refreshChatMock.mockResolvedValue('refreshed');

        authenticationStore.setState({account: {id: 1} as never});
        aiHubChatsStore.getState().reset();
        aiHubRunStateStore.getState().reset();
        aiHubStore.setState({chatId: 'thread-9', messages: [], messagesLoading: false});
    });

    afterEach(() => {
        focusManager.setFocused(undefined);

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    const openOwnChat = (visibility: AiHubChatVisibility) => {
        ownChatRef.current = {...openSharedChat(), isOwner: true, visibility};

        aiHubChatsStore.getState().setOwnChatId(9);
    };

    it('polls a chat of another person and refreshes on a new event version only', async () => {
        openSharedChat();

        await renderPoll();

        expect(fetchMock.mock.calls[0][0]).toBe('/api/platform/internal/ai/chat/ai_hub/status?threadIds=thread-9');

        await pollAgain();

        expect(refreshChatMock).not.toHaveBeenCalled();

        chatStatuses = [buildStatus({eventVersion: 5})];

        await pollAgain();
        await pollAgain();

        expect(refreshChatMock).toHaveBeenCalledTimes(1);
        expect(refreshChatMock.mock.calls[0][0]).toMatchObject({
            activeRunId: null,
            chat: {id: 9, threadId: 'thread-9'},
            workspaceId: 3,
        });
    });

    it('refreshes when a pending approval was decided', async () => {
        chatStatuses = [buildStatus({pendingApproval: true})];
        openSharedChat();

        await renderPoll();

        chatStatuses = [buildStatus()];

        await pollAgain();

        expect(refreshChatMock).toHaveBeenCalledTimes(1);
    });

    it('tries again when a refresh failed', async () => {
        openSharedChat();

        await renderPoll();

        refreshChatMock.mockResolvedValueOnce('failed');
        chatStatuses = [buildStatus({eventVersion: 5})];

        await pollAgain();
        await pollAgain();
        await pollAgain();

        expect(refreshChatMock).toHaveBeenCalledTimes(2);
    });

    it('attaches to the run of another person', async () => {
        chatStatuses = [buildStatus({activeRunId: 'run-ana', activeRunUserId: 2})];
        openSharedChat();

        await renderPoll();

        expect(refreshChatMock.mock.calls[0][0]).toMatchObject({activeRunId: 'run-ana'});
    });

    it('recognizes an own run that this tab did not start', async () => {
        aiHubRunStateStore.setState({runIdByChat: {'thread-9': 'run-mine'}, runningByChat: {'thread-9': true}});
        chatStatuses = [buildStatus({activeRunId: 'run-mine', activeRunUserId: 1})];
        openSharedChat();

        await renderPoll();

        expect(isOwnRun(aiHubRunStateStore.getState(), 'thread-9')).toBe(true);
        expect(refreshChatMock).not.toHaveBeenCalled();
    });

    it.each([
        ['a run', () => aiHubRunStateStore.getState().setChatRunning('thread-9', true)],
        ['an edit', () => aiHubRunStateStore.getState().beginLocalOperation('thread-9')],
        ['the first load', () => aiHubStore.setState({messagesLoading: true})],
    ])('does not refresh during %s', async (_name, start) => {
        openSharedChat();

        await renderPoll();

        start();

        chatStatuses = [buildStatus({eventVersion: 5})];

        await pollAgain();

        expect(refreshChatMock).not.toHaveBeenCalled();
    });

    it('leaves the chat with a message when access is lost', async () => {
        openSharedChat();

        await renderPoll();

        chatStatuses = [];

        await pollAgain();

        expect(toast.info).toHaveBeenCalledWith(
            'This chat is no longer shared with you, or it was archived or deleted.'
        );
        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        expect(aiHubStore.getState().chatId).not.toBe('thread-9');
    });

    it('lets an own run end before it leaves the chat', async () => {
        openSharedChat();
        aiHubRunStateStore.setState({
            ownRunIdByChat: {'thread-9': 'run-mine'},
            runIdByChat: {'thread-9': 'run-mine'},
            runningByChat: {'thread-9': true},
        });
        chatStatuses = [];

        await renderPoll();

        expect(aiHubChatsStore.getState().currentChatId).toBe(9);

        aiHubRunStateStore.getState().setChatRunning('thread-9', false);

        await pollAgain();

        expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
    });

    it('stays in the chat when the status request fails', async () => {
        openSharedChat();
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 503}));

        await renderPoll();

        expect(aiHubChatsStore.getState().currentChatId).toBe(9);
        expect(toast.info).not.toHaveBeenCalled();
    });

    it('pauses while the tab is hidden and polls at once when it is shown again', async () => {
        openSharedChat();

        await renderPoll();

        act(() => focusManager.setFocused(false));

        await pollAgain();
        await pollAgain();

        expect(fetchMock).toHaveBeenCalledTimes(1);

        act(() => focusManager.setFocused(true));

        await act(() => vi.advanceTimersByTimeAsync(SETTLE_TIME));

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('does not poll an own private chat that nobody else can open', async () => {
        openOwnChat(AiHubChatVisibility.Private);

        await renderPoll();
        await pollAgain();

        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('polls an own chat shared with the workspace or with named people', async () => {
        openOwnChat(AiHubChatVisibility.Workspace);

        await renderPoll();

        expect(fetchMock).toHaveBeenCalledTimes(1);

        openOwnChat(AiHubChatVisibility.Private);
        grantsRef.current = [{displayName: 'Ana Horvat', id: '2'}];

        await renderPoll();

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('takes over a changed participation from the shared chats', async () => {
        const sharedChat = openSharedChat();

        sharedChatsQueryRef.current = {
            data: [{...sharedChat, canParticipate: false}],
            dataUpdatedAt: Date.now(),
            isSuccess: true,
        };

        await renderPoll();

        expect(aiHubChatsStore.getState().sharedChat?.canParticipate).toBe(false);
    });

    describe('after an own run', () => {
        const finishOwnRun = () => {
            aiHubRunStateStore.getState().setChatRunId('thread-9', 'run-mine');
            aiHubRunStateStore.getState().setOwnChatRunId('thread-9', 'run-mine');
            aiHubRunStateStore.getState().setChatRunning('thread-9', false);
        };

        it('asks to keep the transcript, takes the new baseline and reloads on the next change', async () => {
            openSharedChat();

            await renderPoll();

            finishOwnRun();

            refreshChatMock.mockResolvedValueOnce('unchanged');
            chatStatuses = [buildStatus({eventVersion: 6})];

            await pollAgain();
            await pollAgain();

            expect(refreshChatMock).toHaveBeenCalledTimes(1);
            expect(refreshChatMock.mock.calls[0][0]).toMatchObject({ownRunEnded: true});

            chatStatuses = [buildStatus({eventVersion: 7})];

            await pollAgain();

            expect(refreshChatMock).toHaveBeenCalledTimes(2);
            expect(refreshChatMock.mock.calls[1][0]).toMatchObject({ownRunEnded: false});
        });

        it('recognizes an own run that was already running at the first status', async () => {
            openSharedChat();
            aiHubRunStateStore.setState({
                ownRunIdByChat: {'thread-9': 'run-mine'},
                runIdByChat: {'thread-9': 'run-mine'},
                runningByChat: {'thread-9': true},
            });

            await renderPoll();

            finishOwnRun();

            chatStatuses = [buildStatus({eventVersion: 6})];

            await pollAgain();

            expect(refreshChatMock.mock.calls[0][0]).toMatchObject({ownRunEnded: true});
        });

        it('tries a postponed reload again when the chat changes or the transcript does', async () => {
            openSharedChat();

            await renderPoll();

            refreshChatMock.mockResolvedValue('postponed');
            chatStatuses = [buildStatus({eventVersion: 6})];

            await pollAgain();
            await pollAgain();

            expect(refreshChatMock).toHaveBeenCalledTimes(1);

            chatStatuses = [buildStatus({eventVersion: 7})];

            await pollAgain();

            expect(refreshChatMock).toHaveBeenCalledTimes(2);

            aiHubStore.setState({messages: [{content: 'The CRM', id: 'event-mine', role: 'user'}]});

            await pollAgain();

            expect(refreshChatMock).toHaveBeenCalledTimes(3);
        });
    });

    describe('when the open shared chat is not in the shared chats', () => {
        const renderWithSharedChats = async (
            sharedChatsQuery: Partial<(typeof sharedChatsQueryRef)['current']>,
            prepare?: () => void
        ) => {
            openSharedChat();
            prepare?.();

            sharedChatsQueryRef.current = {data: [], dataUpdatedAt: 0, isSuccess: true};

            await renderPoll();

            sharedChatsQueryRef.current = {...sharedChatsQueryRef.current, ...sharedChatsQuery};

            await pollAgain();
        };

        it('leaves the chat with a message', async () => {
            await renderWithSharedChats({dataUpdatedAt: Date.now() + 1_000});

            expect(toast.info).toHaveBeenCalledExactlyOnceWith(
                'This chat is no longer shared with you, or it was archived or deleted.'
            );
            expect(aiHubChatsStore.getState().currentChatId).toBeUndefined();
        });

        it.each([
            ['the list was read before the chat was opened', {}],
            ['the list did not load', {data: undefined, isSuccess: false}],
            ['the last read of the list failed', {dataUpdatedAt: Date.now() + 1_000, isSuccess: false}],
        ])('stays in the chat when %s', async (_name, sharedChatsQuery) => {
            await renderWithSharedChats(sharedChatsQuery);

            expect(aiHubChatsStore.getState().currentChatId).toBe(9);
            expect(toast.info).not.toHaveBeenCalled();
        });

        it('lets an own run end first', async () => {
            await renderWithSharedChats({dataUpdatedAt: Date.now() + 1_000}, () =>
                aiHubRunStateStore.setState({
                    ownRunIdByChat: {'thread-9': 'run-mine'},
                    runIdByChat: {'thread-9': 'run-mine'},
                    runningByChat: {'thread-9': true},
                })
            );

            expect(aiHubChatsStore.getState().currentChatId).toBe(9);
        });
    });
});
