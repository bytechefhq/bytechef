import {type AiHubChatStatusI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface AiHubChatPresenceStateI {
    chatStatus: AiHubChatStatusI | undefined;
    setChatStatus: (chatStatus: AiHubChatStatusI | undefined) => void;
}

export const aiHubChatPresenceStore = create<AiHubChatPresenceStateI>()(
    devtools(
        (set) => ({
            chatStatus: undefined,
            setChatStatus: (chatStatus) => set({chatStatus}),
        }),
        {name: 'bytechef.ai-hub-chat-presence'}
    )
);

export const useAiHubChatPresenceStore = aiHubChatPresenceStore;
