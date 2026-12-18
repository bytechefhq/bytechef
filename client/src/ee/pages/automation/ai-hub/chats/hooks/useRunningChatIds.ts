import {
    AI_HUB_RUNNING_CHATS_POLL_INTERVAL,
    AI_HUB_RUNNING_CHAT_IDS_QUERY_KEY,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiHubRunningChatIdsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo} from 'react';

export function useRunningChatIds(): ReadonlySet<number> {
    const runningThreadIds = useAiHubRunStateStore((state) =>
        Object.keys(state.runningByChat)
            .filter((threadId) => state.runningByChat[threadId])
            .sort((firstThreadId, secondThreadId) => firstThreadId.localeCompare(secondThreadId))
            .join()
    );
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const {data} = useAiHubRunningChatIdsQuery(
        {environment: currentEnvironmentId, workspaceId: String(currentWorkspaceId)},
        {
            enabled: isWorkspaceIdKnown(currentWorkspaceId),
            refetchInterval: (query) =>
                runningThreadIds || query.state.data?.aiHubRunningChatIds.length
                    ? AI_HUB_RUNNING_CHATS_POLL_INTERVAL
                    : false,
        }
    );

    const aiHubRunningChatIds = data?.aiHubRunningChatIds;

    const runningChatIds = useMemo(() => new Set((aiHubRunningChatIds ?? []).map(Number)), [aiHubRunningChatIds]);

    useEffect(() => {
        void queryClient.invalidateQueries({queryKey: AI_HUB_RUNNING_CHAT_IDS_QUERY_KEY});
    }, [queryClient, runningThreadIds]);

    return runningChatIds;
}
