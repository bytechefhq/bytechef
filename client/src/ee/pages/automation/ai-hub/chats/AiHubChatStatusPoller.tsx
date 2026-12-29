import {useAiHubChatPresence} from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubChatPresence';
import {useAiHubChatStatusPoll} from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubChatStatusPoll';

const AiHubChatStatusPoller = () => {
    const chatStatus = useAiHubChatStatusPoll();

    useAiHubChatPresence(chatStatus);

    return null;
};

export default AiHubChatStatusPoller;
