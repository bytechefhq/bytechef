import {sendAiHubChatPresence} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {aiHubChatPresenceStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatPresenceStore';
import {useCallback, useRef} from 'react';

export const AI_HUB_CHAT_TYPING_INTERVAL = 5_000;

export function useNotifyAiHubChatTyping(): () => void {
    const lastSentRef = useRef<{sentAt: number; threadId: string} | null>(null);

    return useCallback(() => {
        const threadId = aiHubChatPresenceStore.getState().chatStatus?.threadId;
        const lastSent = lastSentRef.current;
        const now = Date.now();

        if (
            threadId == null ||
            (lastSent?.threadId === threadId && now - lastSent.sentAt < AI_HUB_CHAT_TYPING_INTERVAL)
        ) {
            return;
        }

        lastSentRef.current = {sentAt: now, threadId};

        void sendAiHubChatPresence(threadId, 'TYPING');
    }, []);
}
