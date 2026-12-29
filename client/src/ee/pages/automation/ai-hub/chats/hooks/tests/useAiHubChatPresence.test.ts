import {type AiHubChatStatusI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {
    AI_HUB_CHAT_PRESENCE_HEARTBEAT_INTERVAL,
    useAiHubChatPresence,
} from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubChatPresence';
import {
    AI_HUB_CHAT_TYPING_INTERVAL,
    useNotifyAiHubChatTyping,
} from '@/ee/pages/automation/ai-hub/chats/hooks/useNotifyAiHubChatTyping';
import {aiHubChatPresenceStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatPresenceStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const fetchMock = vi.fn<(url: string, init: RequestInit) => Promise<Response>>(
    async () => new Response(null, {status: 204})
);

const STATUS_1: AiHubChatStatusI = {eventVersion: 1, pendingApproval: false, threadId: 'thread-1'};
const STATUS_2: AiHubChatStatusI = {...STATUS_1, threadId: 'thread-2'};

const getSentStates = () =>
    fetchMock.mock.calls.map(([url, init]) => `${url.split('/').at(-2)} ${JSON.parse(init.body as string).state}`);

const setVisibility = (visibilityState: DocumentVisibilityState) => {
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(visibilityState);

    document.dispatchEvent(new Event('visibilitychange'));
};

describe('AI Hub chat presence', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.stubGlobal('fetch', fetchMock);

        fetchMock.mockClear();
        aiHubChatPresenceStore.setState({chatStatus: undefined});
        authenticationStore.setState({authenticated: true});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('announces me while the chat is open and says goodbye when I leave it', () => {
        const {rerender, unmount} = renderHook(({chatStatus}) => useAiHubChatPresence(chatStatus), {
            initialProps: {chatStatus: STATUS_1},
        });

        vi.advanceTimersByTime(AI_HUB_CHAT_PRESENCE_HEARTBEAT_INTERVAL);

        rerender({chatStatus: STATUS_2});
        unmount();

        expect(getSentStates()).toEqual([
            'thread-1 VIEWING',
            'thread-1 VIEWING',
            'thread-1 LEFT',
            'thread-2 VIEWING',
            'thread-2 LEFT',
        ]);
        expect(aiHubChatPresenceStore.getState().chatStatus).toBeUndefined();
    });

    it('sends nothing more once the session has ended', () => {
        const {unmount} = renderHook(() => useAiHubChatPresence(STATUS_1));

        authenticationStore.setState({authenticated: false});

        unmount();

        expect(getSentStates()).toEqual(['thread-1 VIEWING']);
    });

    it('sends the same client id with every request of a tab', () => {
        const {unmount} = renderHook(() => useAiHubChatPresence(STATUS_1));

        unmount();

        const clientIds = fetchMock.mock.calls.map(([, init]) => JSON.parse(init.body as string).clientId);

        expect(clientIds).toHaveLength(2);
        expect(clientIds[0]).toBeTruthy();
        expect(clientIds[1]).toBe(clientIds[0]);
    });

    it('sends nothing for a chat that is not shared', () => {
        renderHook(() => useAiHubChatPresence(undefined));

        const {result} = renderHook(() => useNotifyAiHubChatTyping());

        result.current();

        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('leaves while the tab is hidden and returns with it', () => {
        renderHook(() => useAiHubChatPresence(STATUS_1));

        act(() => setVisibility('hidden'));

        vi.advanceTimersByTime(AI_HUB_CHAT_PRESENCE_HEARTBEAT_INTERVAL);

        act(() => setVisibility('visible'));

        expect(getSentStates()).toEqual(['thread-1 VIEWING', 'thread-1 LEFT', 'thread-1 VIEWING']);
    });

    it('reports typing once per interval', () => {
        aiHubChatPresenceStore.setState({chatStatus: STATUS_1});

        const {result} = renderHook(() => useNotifyAiHubChatTyping());

        result.current();
        result.current();

        vi.advanceTimersByTime(AI_HUB_CHAT_TYPING_INTERVAL);

        result.current();

        expect(getSentStates()).toEqual(['thread-1 TYPING', 'thread-1 TYPING']);
    });
});
