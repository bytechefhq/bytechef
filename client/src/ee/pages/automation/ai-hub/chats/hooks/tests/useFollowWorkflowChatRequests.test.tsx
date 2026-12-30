import {
    AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL,
    AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL,
    AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiHubChatKind} from '@/shared/middleware/graphql';
import {GraphQLHttpError, GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {type ThreadMessageLike} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider, focusManager} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useFollowWorkflowChatRequests} from '../useFollowWorkflowChatRequests';

const hoisted = vi.hoisted(() => ({
    chatKindsById: {} as Record<number, string>,
    followMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphqlFetcher', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphqlFetcher')>()),
    fetcher: (_document: unknown, variables: unknown) => () => hoisted.followMock(variables),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', async () => {
    const {useAiHubChatsStore} = await import('@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore');

    const useCurrentAiHubChat = () => {
        const currentChatId = useAiHubChatsStore((state) => state.currentChatId);

        return currentChatId == null
            ? undefined
            : {id: currentChatId, kind: hoisted.chatKindsById[currentChatId], threadId: `thread-${currentChatId}`};
    };

    return {default: useCurrentAiHubChat};
});

const toRequestMessage = (data: Record<string, unknown>) =>
    ({
        content: [{data: {kind: 'approval-request', ...data}, type: 'data-approval-request'}],
        role: 'assistant',
    }) as unknown as ThreadMessageLike;

const toAnswer = (answer: {closed?: string[]; open?: string[]; working?: string[]}) => ({
    followAiHubWorkflowChatRequests: {
        closedResumeIds: answer.closed ?? [],
        openResumeIds: answer.open ?? [],
        workingResumeIds: answer.working ?? [],
    },
});

const showMessages = (chatId: number, ...messages: ThreadMessageLike[]) => {
    aiHubStore.setState({chatId: `thread-${chatId}`, messages, messagesLoading: false});

    aiHubChatsStore.getState().setCurrentChatId(chatId);
};

const getRequestData = () =>
    aiHubStore
        .getState()
        .messages.flatMap((message) => (Array.isArray(message.content) ? [...message.content] : []))
        .map((part) => (part as unknown as {data: Record<string, unknown>}).data);

const advance = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds));

const onChanged = vi.fn();

const renderFollow = () => {
    const queryClient = new QueryClient();

    return renderHook(() => useFollowWorkflowChatRequests({onChanged}), {
        wrapper: ({children}: {children: ReactNode}) => (
            <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
        ),
    });
};

describe('useFollowWorkflowChatRequests', () => {
    beforeEach(() => {
        vi.useFakeTimers();

        hoisted.chatKindsById = {5: AiHubChatKind.WorkflowChat, 6: AiHubChatKind.WorkflowChat};
        hoisted.followMock.mockResolvedValue(toAnswer({open: ['token']}));
        onChanged.mockResolvedValue(true);

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();

        showMessages(5, toRequestMessage({resumeId: 'token'}));
    });

    afterEach(() => {
        focusManager.setFocused(undefined);

        vi.useRealTimers();
        vi.resetAllMocks();
    });

    it('asks when a chat with an open request is opened', async () => {
        renderFollow();

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledExactlyOnceWith({id: '5', workspaceId: '1'});
        expect(onChanged).not.toHaveBeenCalled();
    });

    it('asks about an expired request too', async () => {
        showMessages(5, toRequestMessage({expiresAt: '2020-01-01T00:00:00Z', resumeId: 'token'}));

        renderFollow();

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['without an open request', () => showMessages(5, toRequestMessage({approved: true, resumeId: 'token'}))],
        ['while a turn runs', () => aiHubRunStateStore.getState().setChatRunning('thread-5', true)],
        ['in an assistant chat', () => (hoisted.chatKindsById[5] = AiHubChatKind.Standard)],
        ['while the messages load', () => aiHubStore.setState({messagesLoading: true})],
        ['without a workspace', () => useWorkspaceStore.setState({currentWorkspaceId: undefined})],
    ])('asks nothing %s', async (_name, prepare) => {
        prepare();

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 2);

        expect(hoisted.followMock).not.toHaveBeenCalled();
    });

    it('asks every ten seconds and once a minute after five minutes', async () => {
        renderFollow();

        await advance(0);
        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);

        await advance(5 * 60_000 - AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        const callCount = hoisted.followMock.mock.calls.length;

        expect(callCount).toBe(31);

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL - 1);

        expect(hoisted.followMock).toHaveBeenCalledTimes(callCount);

        await advance(1);

        expect(hoisted.followMock).toHaveBeenCalledTimes(callCount + 1);
    });

    it('asks every ten seconds again in the next chat', async () => {
        renderFollow();

        await advance(6 * 60_000);

        act(() => showMessages(6, toRequestMessage({resumeId: 'token-6'})));

        await advance(0);

        hoisted.followMock.mockClear();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledExactlyOnceWith({id: '6', workspaceId: '1'});
    });

    it('asks nothing while the tab is hidden and asks when it comes back', async () => {
        renderFollow();

        await advance(0);

        act(() => focusManager.setFocused(false));

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);

        act(() => focusManager.setFocused(true));

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);
    });

    it('goes on when the server does not know a new request yet', async () => {
        hoisted.followMock
            .mockResolvedValueOnce(toAnswer({}))
            .mockResolvedValueOnce(toAnswer({open: ['token']}))
            .mockResolvedValue(toAnswer({closed: ['token']}));

        renderFollow();

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);
        expect(onChanged).not.toHaveBeenCalled();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL + 1);

        expect(onChanged).toHaveBeenCalledExactlyOnceWith('thread-5');
    });

    it('goes on for an unknown request when the only other one was closed', async () => {
        showMessages(5, toRequestMessage({resumeId: 'token'}), toRequestMessage({resumeId: 'token-2'}));

        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token']}));

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL * 2 + 1);

        expect(onChanged).toHaveBeenCalledTimes(1);
        expect(hoisted.followMock).toHaveBeenCalledTimes(3);
    });

    it('stops after two minutes when the server never comes to know the request', async () => {
        hoisted.followMock.mockResolvedValue(toAnswer({}));

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION);

        expect(hoisted.followMock).toHaveBeenCalledTimes(13);

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 5);

        expect(hoisted.followMock).toHaveBeenCalledTimes(13);
        expect(onChanged).not.toHaveBeenCalled();
    });

    it('counts the two minutes from the first answer without the request', async () => {
        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION);

        hoisted.followMock.mockResolvedValue(toAnswer({}));
        hoisted.followMock.mockClear();

        await advance(AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION + AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(13);

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 2);

        expect(hoisted.followMock).toHaveBeenCalledTimes(13);
    });

    it('counts the two minutes again when a request was known in between', async () => {
        hoisted.followMock.mockResolvedValueOnce(toAnswer({}));

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION);

        hoisted.followMock.mockResolvedValue(toAnswer({}));
        hoisted.followMock.mockClear();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL * 3);

        expect(hoisted.followMock).toHaveBeenCalledTimes(3);
    });

    it('asks nothing about an unknown request while the tab is hidden', async () => {
        hoisted.followMock.mockResolvedValue(toAnswer({}));

        renderFollow();

        await advance(0);

        act(() => focusManager.setFocused(false));

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);
    });

    it('asks at once about a new request', async () => {
        renderFollow();

        await advance(0);

        act(() => showMessages(5, toRequestMessage({resumeId: 'token'}), toRequestMessage({resumeId: 'token-2'})));

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);
    });

    it('loads the messages again when a card it shows as open was closed', async () => {
        hoisted.followMock
            .mockResolvedValueOnce(toAnswer({open: ['token']}))
            .mockResolvedValue(toAnswer({closed: ['token'], open: ['token-2']}));

        renderFollow();

        await advance(0);

        expect(onChanged).not.toHaveBeenCalled();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL + 1);

        expect(onChanged).toHaveBeenCalledExactlyOnceWith('thread-5');

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL * 2);

        expect(onChanged).toHaveBeenCalledTimes(1);
    });

    it('loads the messages again at the next look when that failed', async () => {
        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token']}));
        onChanged.mockResolvedValueOnce(false);

        renderFollow();

        await advance(0);

        expect(onChanged).toHaveBeenCalledTimes(1);

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL + 1);

        expect(onChanged).toHaveBeenCalledTimes(2);

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 2);

        expect(onChanged).toHaveBeenCalledTimes(2);
    });

    it('loads the messages again when a card is open again after its closure was loaded', async () => {
        const closedCard = toRequestMessage({closed: true, resumeId: 'token'});
        const openCard = toRequestMessage({resumeId: 'token'});

        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token']}));

        onChanged.mockImplementation(async () => {
            showMessages(5, closedCard);

            return true;
        });

        renderFollow();

        await advance(1);

        expect(onChanged).toHaveBeenCalledTimes(1);

        act(() => showMessages(5, openCard));

        await advance(1);

        expect(onChanged).toHaveBeenCalledTimes(2);
        expect(getRequestData()).toEqual([expect.objectContaining({closed: true, resumeId: 'token'})]);

        onChanged.mockResolvedValue(true);

        act(() => showMessages(5, openCard));

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 5);

        expect(onChanged).toHaveBeenCalledTimes(3);
    });

    it('does not load the messages twice at the same time', async () => {
        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token'], open: ['token-2']}));
        onChanged.mockReturnValue(new Promise(() => undefined));

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL * 3);

        expect(hoisted.followMock.mock.calls.length).toBeGreaterThan(2);
        expect(onChanged).toHaveBeenCalledTimes(1);
    });

    it('loads nothing when only cards that are closed here already are named', async () => {
        showMessages(5, toRequestMessage({closed: true, resumeId: 'old'}), toRequestMessage({resumeId: 'token'}));

        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['old'], open: ['token']}));

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);
        expect(onChanged).not.toHaveBeenCalled();
    });

    it('shows that the agent is working without loading messages', async () => {
        aiHubChatsStore.getState().setActivityState('thread-5', 'paused');

        hoisted.followMock.mockResolvedValue(toAnswer({working: ['token']}));

        renderFollow();

        await advance(0);

        expect(getRequestData()).toEqual([expect.objectContaining({resumeId: 'token', working: true})]);
        expect(aiHubChatsStore.getState().chatActivity['thread-5']).toBeUndefined();
        expect(onChanged).not.toHaveBeenCalled();

        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token']}));

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL + 1);

        expect(onChanged).toHaveBeenCalledExactlyOnceWith('thread-5');
    });

    it('ignores an answer for a chat that is no longer open', async () => {
        let resolveFollow: (answer: unknown) => void = () => undefined;

        hoisted.followMock.mockImplementationOnce(
            () =>
                new Promise((resolve) => {
                    resolveFollow = resolve;
                })
        );

        renderFollow();

        await advance(0);

        act(() => showMessages(6, toRequestMessage({resumeId: 'token'})));

        await act(async () => resolveFollow(toAnswer({closed: ['token']})));
        await advance(0);

        expect(onChanged).not.toHaveBeenCalled();
    });

    it('ignores an answer that arrives while a turn runs and asks again after it', async () => {
        let resolveFollow: (answer: unknown) => void = () => undefined;

        hoisted.followMock.mockImplementationOnce(
            () =>
                new Promise((resolve) => {
                    resolveFollow = resolve;
                })
        );

        renderFollow();

        await advance(0);

        act(() => aiHubRunStateStore.getState().setChatRunning('thread-5', true));

        await act(async () => resolveFollow(toAnswer({closed: ['token']})));
        await advance(10);

        expect(onChanged).not.toHaveBeenCalled();

        hoisted.followMock.mockResolvedValue(toAnswer({closed: ['token']}));

        act(() => aiHubRunStateStore.getState().setChatRunning('thread-5', false));

        await advance(10);

        expect(onChanged).toHaveBeenCalledExactlyOnceWith('thread-5');
    });

    it.each([
        ['is not allowed', new GraphQLResponseError('Access denied', {classification: 'FORBIDDEN'})],
        ['finds no chat', new GraphQLResponseError('Not found', {classification: 'NOT_FOUND'})],
        ['gets the status 403', new GraphQLHttpError(403)],
        ['gets the status 404', new GraphQLHttpError(404)],
    ])('stops asking when it %s', async (_name, error) => {
        hoisted.followMock.mockRejectedValue(error);

        renderFollow();

        await advance(AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL * 6);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);
    });

    it('goes on after a failed look', async () => {
        hoisted.followMock.mockRejectedValueOnce(new Error('Not reachable'));

        renderFollow();

        await advance(0);

        expect(hoisted.followMock).toHaveBeenCalledTimes(1);

        await advance(AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL);

        expect(hoisted.followMock).toHaveBeenCalledTimes(2);
    });
});
