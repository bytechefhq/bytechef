import {AI_HUB_CHATS_STALE_TIME, AiHubChatI, toChats} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiHubChatStatus, useAiHubChatsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export default function useCurrentAiHubChat(): AiHubChatI | undefined {
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const sharedChat = useAiHubChatsStore((state) => state.sharedChat);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const chatsQueryOptions = {
        enabled: isWorkspaceIdKnown(currentWorkspaceId),
        select: toChats,
        staleTime: AI_HUB_CHATS_STALE_TIME,
    };

    const {data: activeChats} = useAiHubChatsQuery(
        {environment: currentEnvironmentId, status: AiHubChatStatus.Active, workspaceId: String(currentWorkspaceId)},
        chatsQueryOptions
    );
    const {data: archivedChats} = useAiHubChatsQuery(
        {environment: currentEnvironmentId, status: AiHubChatStatus.Archived, workspaceId: String(currentWorkspaceId)},
        chatsQueryOptions
    );

    if (currentChatId == null) {
        return undefined;
    }

    const ownChat = [...(activeChats ?? []), ...(archivedChats ?? [])].find((chat) => chat.id === currentChatId);

    return ownChat ?? (sharedChat?.id === currentChatId ? sharedChat : undefined);
}
