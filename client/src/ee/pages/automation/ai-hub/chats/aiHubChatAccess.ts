import {type AiHubChatI, type AiHubChatUserI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore, useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {useMemo} from 'react';

export interface AiHubChatAccessI {
    canParticipate: boolean;
    isOwner: boolean;
    owner?: AiHubChatUserI | null;
}

const OWNER_ACCESS: AiHubChatAccessI = {canParticipate: true, isOwner: true};

const toChatAccess = (currentChatId: number | undefined, sharedChat: AiHubChatI | undefined): AiHubChatAccessI => {
    if (sharedChat == null || sharedChat.id !== currentChatId) {
        return OWNER_ACCESS;
    }

    return {canParticipate: sharedChat.canParticipate === true, isOwner: false, owner: sharedChat.owner};
};

export function getAiHubChatAccess(): AiHubChatAccessI {
    const {currentChatId, sharedChat} = aiHubChatsStore.getState();

    return toChatAccess(currentChatId, sharedChat);
}

export function useAiHubChatAccess(): AiHubChatAccessI {
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const sharedChat = useAiHubChatsStore((state) => state.sharedChat);

    return useMemo(() => toChatAccess(currentChatId, sharedChat), [currentChatId, sharedChat]);
}
