import {getAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';
import {beforeEach, describe, expect, it} from 'vitest';

const SHARED_CHAT = {
    canParticipate: true,
    id: 7,
    isOwner: false,
    kind: AiHubChatKind.Standard,
    owner: {displayName: 'Ana Horvat', id: '2'},
    status: AiHubChatStatus.Active,
    threadId: 'thread-7',
};

describe('getAiHubChatAccess', () => {
    beforeEach(() => {
        aiHubChatsStore.getState().reset();
    });

    it('treats a new chat and an own chat as owned', () => {
        expect(getAiHubChatAccess()).toEqual({canParticipate: true, isOwner: true});

        aiHubChatsStore.setState({currentChatId: 8, sharedChat: SHARED_CHAT});

        expect(getAiHubChatAccess()).toEqual({canParticipate: true, isOwner: true});
    });

    it('reports the owner and the participation of an open shared chat', () => {
        aiHubChatsStore.setState({currentChatId: 7, sharedChat: SHARED_CHAT});

        expect(getAiHubChatAccess()).toEqual({
            canParticipate: true,
            isOwner: false,
            owner: {displayName: 'Ana Horvat', id: '2'},
        });
    });

    it('is view only unless the server says the user can participate', () => {
        aiHubChatsStore.setState({currentChatId: 7, sharedChat: {...SHARED_CHAT, canParticipate: undefined}});

        expect(getAiHubChatAccess().canParticipate).toBe(false);
    });
});
