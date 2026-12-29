import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';

export function leaveCurrentChat(): void {
    aiHubChatsStore.getState().setCurrentChatId(undefined);
    aiHubStore.getState().resetMessages();
    aiHubStore.getState().generateChatId();
}
