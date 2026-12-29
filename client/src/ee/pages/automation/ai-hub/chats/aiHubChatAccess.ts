import {type AiHubChatI, type AiHubChatUserI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore, useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {useMemo} from 'react';

export interface AiHubChatAccessI {
    canParticipate: boolean;
    isOwner: boolean;
    owner?: AiHubChatUserI | null;
}

interface OpenChatI {
    currentChatId: number | undefined;
    ownChatId: number | undefined;
    sharedChat: AiHubChatI | undefined;
}

const NO_ACCESS: AiHubChatAccessI = {canParticipate: false, isOwner: false};

const OWNER_ACCESS: AiHubChatAccessI = {canParticipate: true, isOwner: true};

const toChatAccess = ({currentChatId, ownChatId, sharedChat}: OpenChatI): AiHubChatAccessI => {
    if (currentChatId == null || currentChatId === ownChatId) {
        return OWNER_ACCESS;
    }

    if (sharedChat?.id !== currentChatId) {
        return NO_ACCESS;
    }

    return {canParticipate: sharedChat.canParticipate === true, isOwner: false, owner: sharedChat.owner};
};

export function getAiHubChatAccess(): AiHubChatAccessI {
    return toChatAccess(aiHubChatsStore.getState());
}

export function useAiHubChatAccess(): AiHubChatAccessI {
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const ownChatId = useAiHubChatsStore((state) => state.ownChatId);
    const sharedChat = useAiHubChatsStore((state) => state.sharedChat);

    return useMemo(() => toChatAccess({currentChatId, ownChatId, sharedChat}), [currentChatId, ownChatId, sharedChat]);
}
