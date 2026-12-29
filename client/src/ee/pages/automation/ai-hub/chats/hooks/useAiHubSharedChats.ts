import {AI_HUB_CHATS_STALE_TIME, toSharedChats} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiHubSharedChatsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export default function useAiHubSharedChats(refetchInterval: number | false = false) {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    return useAiHubSharedChatsQuery(
        {environment: currentEnvironmentId, workspaceId: String(currentWorkspaceId)},
        {
            enabled: isWorkspaceIdKnown(currentWorkspaceId),
            refetchInterval,
            select: toSharedChats,
            staleTime: AI_HUB_CHATS_STALE_TIME,
        }
    );
}
