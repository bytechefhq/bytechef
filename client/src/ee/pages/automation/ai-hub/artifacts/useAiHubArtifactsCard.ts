import {
    AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
    AiHubChatArtifactI,
    isWebhookBridgedChat,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiHubChatArtifactsByAiHubChatQuery} from '@/shared/middleware/graphql';

export interface AiHubArtifactsCardStateI {
    artifacts: AiHubChatArtifactI[];
    available: boolean;
    visible: boolean;
}

export default function useAiHubArtifactsCard(): AiHubArtifactsCardStateI {
    const rightPanelOpen = useAiHubTabsStore((state) => state.rightPanelOpen);
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const artifactsCardHidden = useAiHubSettingsStore((state) => state.artifactsCardHidden);

    const currentChat = useCurrentAiHubChat();

    const enabled =
        currentChatId != null &&
        isWorkspaceIdKnown(currentWorkspaceId) &&
        !rightPanelOpen &&
        !isWebhookBridgedChat(currentChat?.kind);

    const {data: artifacts} = useAiHubChatArtifactsByAiHubChatQuery(
        {id: String(currentChatId), workspaceId: String(currentWorkspaceId)},
        {
            enabled,
            select: (data): AiHubChatArtifactI[] => data.aiHubChatArtifactsByAiHubChat,
            staleTime: AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
        }
    );

    const available = enabled && !!artifacts && artifacts.length > 0;

    return {
        artifacts: artifacts ?? [],
        available,
        visible: available && !artifactsCardHidden,
    };
}
