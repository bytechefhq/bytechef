import {type AiHubChatStatusI, sendAiHubChatPresence} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {aiHubChatPresenceStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatPresenceStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useEffect} from 'react';

export const AI_HUB_CHAT_PRESENCE_HEARTBEAT_INTERVAL = 20_000;

export function useAiHubChatPresence(chatStatus: AiHubChatStatusI | undefined): void {
    const threadId = chatStatus?.threadId;

    useEffect(() => {
        aiHubChatPresenceStore.getState().setChatStatus(chatStatus);

        return () => aiHubChatPresenceStore.getState().setChatStatus(undefined);
    }, [chatStatus]);

    useEffect(() => {
        if (threadId == null) {
            return;
        }

        const sendViewing = () => {
            if (document.visibilityState === 'visible') {
                void sendAiHubChatPresence(threadId, 'VIEWING');
            }
        };

        const handleVisibilityChange = () => {
            if (document.visibilityState === 'visible') {
                sendViewing();
            } else {
                void sendAiHubChatPresence(threadId, 'LEFT');
            }
        };

        sendViewing();

        const heartbeatInterval = setInterval(sendViewing, AI_HUB_CHAT_PRESENCE_HEARTBEAT_INTERVAL);

        document.addEventListener('visibilitychange', handleVisibilityChange);

        return () => {
            clearInterval(heartbeatInterval);

            document.removeEventListener('visibilitychange', handleVisibilityChange);

            if (authenticationStore.getState().authenticated) {
                void sendAiHubChatPresence(threadId, 'LEFT');
            }
        };
    }, [threadId]);
}
