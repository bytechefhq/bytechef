import isArtifactOfTab from '@/ee/pages/automation/ai-hub/artifacts/isArtifactOfTab';
import {AI_HUB_CHAT_ARTIFACTS_STALE_TIME, isWebhookBridgedChat} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {type AiHubTabType, aiHubTabsStore, getTabDraftKey} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiHubChatArtifactsByAiHubChatQuery} from '@/shared/middleware/graphql';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {useCallback} from 'react';

export default function useRemoveContextTab() {
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const currentChat = useCurrentAiHubChat();

    const {data: artifacts} = useAiHubChatArtifactsByAiHubChatQuery(
        {id: String(currentChatId), workspaceId: String(currentWorkspaceId)},
        {
            enabled:
                currentChatId != null &&
                isWorkspaceIdKnown(currentWorkspaceId) &&
                !isWebhookBridgedChat(currentChat?.kind),
            select: (data) => data.aiHubChatArtifactsByAiHubChat,
            staleTime: AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
        }
    );

    return useCallback(
        (tab: AiHubTabType) => {
            const draftKey = getTabDraftKey(tab);

            const hasUnsavedDraft = draftKey !== undefined && draftKey in useSourceDraftStore.getState().drafts;

            if (hasUnsavedDraft || artifacts?.some((artifact) => isArtifactOfTab(artifact, tab))) {
                aiHubTabsStore.getState().removeTabFromContext(tab.id);
            } else {
                aiHubTabsStore.getState().closeTab(tab.id);
            }
        },
        [artifacts]
    );
}
