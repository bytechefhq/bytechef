import {
    AI_HUB_CHATS_QUERY_KEY,
    AI_HUB_CHATS_STALE_TIME,
    AI_HUB_SHARED_CHATS_QUERY_KEY,
    isWebhookBridgedChat,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {getAiHubChatAccess, useAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import {type AiHubChatStatusI, fetchAiHubChatStatus} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import useAiHubSharedChats from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubSharedChats';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {refreshChat} from '@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {leaveCurrentChat} from '@/ee/pages/automation/ai-hub/chats/leaveCurrentChat';
import {aiHubChatsStore, useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    hasLocalOperation,
    isChatRunning,
    isOwnRun,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiHubChatVisibility, useAiHubChatGrantsQuery} from '@/shared/middleware/graphql';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {type ThreadMessageLike} from '@assistant-ui/react';
import {useQuery, useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useRef} from 'react';
import {toast} from 'sonner';

export const AI_HUB_CHAT_STATUS_POLL_INTERVAL = 5_000;

export const AI_HUB_SHARED_CHATS_POLL_INTERVAL = 15_000;

interface OpenedChatI {
    chatId: number | undefined;
    openedAt: number;
}

interface PostponedRefreshI {
    eventVersion: number;
    messages: ThreadMessageLike[];
    pendingApproval: boolean;
}

interface ShownStatusI {
    eventVersion: number;
    pendingApproval: boolean;
    settledOwnRunId?: string;
    threadId: string;
}

const isBusyHere = (threadId: string): boolean => {
    const runState = aiHubRunStateStore.getState();

    return hasLocalOperation(runState, threadId) || (isChatRunning(runState, threadId) && isOwnRun(runState, threadId));
};

export function useAiHubChatStatusPoll(): AiHubChatStatusI | undefined {
    const openedChatRef = useRef<OpenedChatI>({chatId: undefined, openedAt: 0});
    const postponedRefreshRef = useRef<PostponedRefreshI | null>(null);
    const refreshingRef = useRef(false);
    const shownStatusRef = useRef<ShownStatusI | null>(null);

    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const setSharedChat = useAiHubChatsStore((state) => state.setSharedChat);
    const threadId = useAiHubStore((state) => state.chatId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {isOwner} = useAiHubChatAccess();
    const currentChat = useCurrentAiHubChat();

    const queryClient = useQueryClient();

    const {
        data: sharedChats,
        dataUpdatedAt: sharedChatsUpdatedAt,
        isSuccess: sharedChatsLoaded,
    } = useAiHubSharedChats(isOwner ? false : AI_HUB_SHARED_CHATS_POLL_INTERVAL);

    const canBeShared = isOwner && currentChat != null && !isWebhookBridgedChat(currentChat.kind);

    const {data: chatGrantsData} = useAiHubChatGrantsQuery(
        {chatId: String(currentChatId), workspaceId: String(currentWorkspaceId)},
        {
            enabled:
                canBeShared &&
                currentChat.visibility === AiHubChatVisibility.Private &&
                isWorkspaceIdKnown(currentWorkspaceId),
            staleTime: AI_HUB_CHATS_STALE_TIME,
        }
    );

    const isSharedByMe =
        canBeShared &&
        (currentChat.visibility === AiHubChatVisibility.Workspace ||
            (currentChat.visibility === AiHubChatVisibility.Private &&
                (chatGrantsData?.aiHubChatGrants ?? []).length > 0));

    const isPolled =
        currentChatId != null && threadId != null && currentChat?.threadId === threadId && (!isOwner || isSharedByMe);

    const {data: chatStatus, dataUpdatedAt} = useQuery({
        enabled: isPolled,
        gcTime: 0,
        queryFn: ({signal}) => fetchAiHubChatStatus(threadId!, signal),
        queryKey: ['aiHubChatStatus', threadId],
        refetchInterval: AI_HUB_CHAT_STATUS_POLL_INTERVAL,
        refetchIntervalInBackground: false,
        refetchOnWindowFocus: 'always',
        retry: false,
        staleTime: 0,
    });

    const leaveUnavailableChat = useCallback(() => {
        toast.info(
            getAiHubChatAccess().isOwner
                ? 'This chat is no longer available.'
                : 'This chat is no longer shared with you, or it was archived or deleted.'
        );

        leaveCurrentChat();

        void queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});
        void queryClient.invalidateQueries({queryKey: AI_HUB_SHARED_CHATS_QUERY_KEY});
    }, [queryClient]);

    const applyStatus = useCallback(
        async (nextStatus: AiHubChatStatusI) => {
            const nextThreadId = nextStatus.threadId;
            const chatId = aiHubChatsStore.getState().currentChatId;

            if (
                nextStatus.activeRunId &&
                nextStatus.activeRunUserId != null &&
                nextStatus.activeRunUserId === authenticationStore.getState().account?.id
            ) {
                aiHubRunStateStore.getState().setOwnChatRunId(nextThreadId, nextStatus.activeRunId);
            }

            const runState = aiHubRunStateStore.getState();
            const ownRunId = runState.ownRunIdByChat[nextThreadId];

            const nextShownStatus: ShownStatusI = {
                eventVersion: nextStatus.eventVersion,
                pendingApproval: nextStatus.pendingApproval,
                settledOwnRunId: isChatRunning(runState, nextThreadId) ? undefined : ownRunId,
                threadId: nextThreadId,
            };

            if (shownStatusRef.current?.threadId !== nextThreadId) {
                shownStatusRef.current = nextShownStatus;
                postponedRefreshRef.current = null;
            }

            const knownRunId = runState.runIdByChat[nextThreadId];

            if (
                chatId == null ||
                !isWorkspaceIdKnown(currentWorkspaceId) ||
                refreshingRef.current ||
                aiHubStore.getState().messagesLoading ||
                hasLocalOperation(runState, nextThreadId) ||
                isChatRunning(runState, nextThreadId) ||
                (nextStatus.activeRunId && nextStatus.activeRunId === knownRunId)
            ) {
                return;
            }

            const shownStatus = shownStatusRef.current;

            if (
                !nextStatus.activeRunId &&
                shownStatus.eventVersion === nextStatus.eventVersion &&
                shownStatus.pendingApproval === nextStatus.pendingApproval
            ) {
                return;
            }

            const {messages} = aiHubStore.getState();
            const postponedRefresh = postponedRefreshRef.current;

            if (
                !nextStatus.activeRunId &&
                postponedRefresh?.messages === messages &&
                postponedRefresh.eventVersion === nextStatus.eventVersion &&
                postponedRefresh.pendingApproval === nextStatus.pendingApproval
            ) {
                return;
            }

            refreshingRef.current = true;

            try {
                const refreshResult = await refreshChat({
                    activeRunId: nextStatus.activeRunId,
                    chat: {id: chatId, threadId: nextThreadId},
                    ownRunEnded: ownRunId !== shownStatus.settledOwnRunId,
                    queryClient,
                    workspaceId: currentWorkspaceId,
                });

                if (shownStatusRef.current?.threadId !== nextThreadId || refreshResult === 'failed') {
                    return;
                }

                if (refreshResult === 'postponed') {
                    postponedRefreshRef.current = {
                        eventVersion: nextStatus.eventVersion,
                        messages,
                        pendingApproval: nextStatus.pendingApproval,
                    };
                } else {
                    postponedRefreshRef.current = null;
                    shownStatusRef.current = nextShownStatus;
                }
            } finally {
                refreshingRef.current = false;
            }
        },
        [currentWorkspaceId, queryClient]
    );

    useEffect(() => {
        if (openedChatRef.current.chatId !== currentChatId) {
            openedChatRef.current = {chatId: currentChatId, openedAt: Date.now()};
        }
    }, [currentChatId]);

    useEffect(() => {
        if (isOwner || aiHubChatsStore.getState().sharedChat?.id !== currentChatId) {
            return;
        }

        const listedChat = sharedChats?.find((chat) => chat.id === currentChatId);

        if (listedChat) {
            setSharedChat(listedChat);
        } else if (
            sharedChatsLoaded &&
            sharedChatsUpdatedAt > openedChatRef.current.openedAt &&
            threadId != null &&
            !isBusyHere(threadId)
        ) {
            leaveUnavailableChat();
        }
    }, [
        currentChatId,
        isOwner,
        leaveUnavailableChat,
        setSharedChat,
        sharedChats,
        sharedChatsLoaded,
        sharedChatsUpdatedAt,
        threadId,
    ]);

    useEffect(() => {
        if (!isPolled) {
            shownStatusRef.current = null;
        }
    }, [isPolled]);

    useEffect(() => {
        if (!isPolled || threadId == null || dataUpdatedAt === 0 || aiHubStore.getState().chatId !== threadId) {
            return;
        }

        if (chatStatus) {
            void applyStatus(chatStatus);
        } else if (chatStatus === null && !isBusyHere(threadId)) {
            leaveUnavailableChat();
        }
    }, [applyStatus, chatStatus, dataUpdatedAt, isPolled, leaveUnavailableChat, threadId]);

    return isPolled ? (chatStatus ?? undefined) : undefined;
}
