import {
    AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL,
    AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL,
    AI_HUB_CLOSED_REQUESTS_QUERY_KEY,
    AI_HUB_CLOSED_REQUESTS_SHORT_POLL_DURATION,
    AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION,
    isWebhookBridgedChat,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {aiHubChatsStore, useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    getUndecidedWorkflowApprovalIds,
    hasOpenWorkflowApproval,
} from '@/ee/pages/automation/ai-hub/chats/workflowApproval';
import {
    aiHubRunStateStore,
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    FollowAiHubWorkflowChatRequestsDocument,
    FollowAiHubWorkflowChatRequestsMutation,
    FollowAiHubWorkflowChatRequestsMutationVariables,
} from '@/shared/middleware/graphql';
import {GraphQLHttpError, GraphQLResponseError, fetcher} from '@/shared/middleware/graphqlFetcher';
import {useQuery} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';
import {useShallow} from 'zustand/react/shallow';

const REFUSED_CLASSIFICATIONS: ReadonlySet<string> = new Set(['FORBIDDEN', 'NOT_FOUND']);

interface UseFollowWorkflowChatRequestsProps {
    onChanged: (threadId: string) => Promise<boolean>;
}

function isRefused(error: Error | null): boolean {
    if (error instanceof GraphQLHttpError) {
        return error.status === 403 || error.status === 404;
    }

    return (
        error instanceof GraphQLResponseError &&
        REFUSED_CLASSIFICATIONS.has(String(error.extensions?.classification ?? ''))
    );
}

export function useFollowWorkflowChatRequests({onChanged}: UseFollowWorkflowChatRequestsProps): void {
    const openedAtRef = useRef<number | null>(null);
    const reloadedResumeIdsRef = useRef(new Set<string>());
    const reloadingRef = useRef(false);
    const unknownSinceRef = useRef(new Map<string, number>());

    const threadId = useAiHubStore((state) => state.chatId);
    const messagesLoading = useAiHubStore((state) => state.messagesLoading);
    const undecidedResumeIds = useAiHubStore(useShallow((state) => getUndecidedWorkflowApprovalIds(state.messages)));
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const running = useAiHubRunStateStore((state) => isChatRunning(state, threadId));
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const currentChat = useCurrentAiHubChat();

    const {data, dataUpdatedAt} = useQuery({
        enabled:
            isWorkspaceIdKnown(currentWorkspaceId) &&
            isWebhookBridgedChat(currentChat?.kind) &&
            currentChat?.threadId === threadId &&
            !messagesLoading &&
            !running &&
            undecidedResumeIds.length > 0,
        gcTime: 0,
        queryFn: async () => {
            const {followAiHubWorkflowChatRequests} = await fetcher<
                FollowAiHubWorkflowChatRequestsMutation,
                FollowAiHubWorkflowChatRequestsMutationVariables
            >(FollowAiHubWorkflowChatRequestsDocument, {
                id: String(currentChatId),
                workspaceId: String(currentWorkspaceId),
            })();

            const {closedResumeIds, openResumeIds, workingResumeIds} = followAiHubWorkflowChatRequests;

            const knownResumeIds = new Set([...closedResumeIds, ...openResumeIds, ...workingResumeIds]);

            undecidedResumeIds.forEach((resumeId) => {
                if (knownResumeIds.has(resumeId)) {
                    unknownSinceRef.current.delete(resumeId);
                } else if (!unknownSinceRef.current.has(resumeId)) {
                    unknownSinceRef.current.set(resumeId, Date.now());
                }
            });

            return {...followAiHubWorkflowChatRequests, threadId};
        },
        queryKey: [...AI_HUB_CLOSED_REQUESTS_QUERY_KEY, currentWorkspaceId, currentChatId, undecidedResumeIds],
        refetchInterval: ({state}) => {
            if (isRefused(state.error)) {
                return false;
            }

            const awaitingUnknownRequest = undecidedResumeIds.some((resumeId) => {
                const unknownSince = unknownSinceRef.current.get(resumeId);

                return (
                    unknownSince !== undefined &&
                    Date.now() - unknownSince < AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION
                );
            });

            if (
                state.data &&
                !awaitingUnknownRequest &&
                !state.data.openResumeIds.length &&
                !state.data.workingResumeIds.length &&
                !state.data.closedResumeIds.some(
                    (resumeId) => undecidedResumeIds.includes(resumeId) && !reloadedResumeIdsRef.current.has(resumeId)
                )
            ) {
                return false;
            }

            const openDuration = openedAtRef.current == null ? 0 : Date.now() - openedAtRef.current;

            return openDuration < AI_HUB_CLOSED_REQUESTS_SHORT_POLL_DURATION
                ? AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL
                : AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL;
        },
        retry: false,
    });

    useEffect(() => {
        openedAtRef.current = Date.now();
    }, [currentChatId]);

    useEffect(() => {
        const {chatId, markWorkflowApprovalDecided, messages} = aiHubStore.getState();

        if (
            reloadingRef.current ||
            !data?.threadId ||
            data.threadId !== chatId ||
            isChatRunning(aiHubRunStateStore.getState(), chatId)
        ) {
            return;
        }

        const shownResumeIds = getUndecidedWorkflowApprovalIds(messages);

        const closedResumeIds = data.closedResumeIds.filter(
            (resumeId) => shownResumeIds.includes(resumeId) && !reloadedResumeIdsRef.current.has(resumeId)
        );

        if (closedResumeIds.length > 0) {
            reloadingRef.current = true;

            void onChanged(chatId)
                .then((reloaded) => {
                    if (reloaded) {
                        const stillShownResumeIds = getUndecidedWorkflowApprovalIds(aiHubStore.getState().messages);

                        closedResumeIds
                            .filter((resumeId) => stillShownResumeIds.includes(resumeId))
                            .forEach((resumeId) => reloadedResumeIdsRef.current.add(resumeId));
                    }
                })
                .finally(() => {
                    reloadingRef.current = false;
                });

            return;
        }

        const workingResumeIds = data.workingResumeIds.filter((resumeId) => shownResumeIds.includes(resumeId));

        if (workingResumeIds.length === 0) {
            return;
        }

        workingResumeIds.forEach((resumeId) => markWorkflowApprovalDecided({resumeId, working: true}));

        if (!hasOpenWorkflowApproval(aiHubStore.getState().messages, Date.now())) {
            aiHubChatsStore.getState().clearActivityState(chatId);
        }
    }, [data, dataUpdatedAt, onChanged]);
}
