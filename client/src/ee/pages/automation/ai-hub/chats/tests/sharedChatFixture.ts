import {type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';

export const openSharedChat = (overrides: Partial<AiHubChatI> = {}): AiHubChatI => {
    const sharedChat: AiHubChatI = {
        canParticipate: true,
        id: 9,
        isOwner: false,
        kind: AiHubChatKind.Standard,
        owner: {displayName: 'Ana Horvat', id: '2'},
        status: AiHubChatStatus.Active,
        threadId: 'thread-9',
        title: 'Shared',
        ...overrides,
    };

    aiHubChatsStore.setState({currentChatId: sharedChat.id, sharedChat});

    return sharedChat;
};
