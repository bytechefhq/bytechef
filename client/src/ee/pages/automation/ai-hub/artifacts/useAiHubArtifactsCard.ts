import {AI_HUB_CHAT_ARTIFACTS_STALE_TIME, AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiHubChatArtifactsByAiHubChatQuery} from '@/shared/middleware/graphql';

export interface AiHubArtifactsCardStateI {
    artifacts: AiHubChatArtifactI[];
    visible: boolean;
}

export default function useAiHubArtifactsCard(): AiHubArtifactsCardStateI {
    const rightPanelOpen = useAiHubTabsStore((state) => state.rightPanelOpen);
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const enabled = currentChatId != null && isWorkspaceIdKnown(currentWorkspaceId) && !rightPanelOpen;

    const {data: artifacts} = useAiHubChatArtifactsByAiHubChatQuery(
        {id: String(currentChatId), workspaceId: String(currentWorkspaceId)},
        {
            enabled,
            select: (data): AiHubChatArtifactI[] => data.aiHubChatArtifactsByAiHubChat,
            staleTime: AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
        }
    );

    return {
        artifacts: artifacts ?? [],
        visible: enabled && !!artifacts && artifacts.length > 0,
    };
}
