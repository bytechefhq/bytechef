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

        aiHubChatsStore.getState().setOwnChatId(8);
        aiHubChatsStore.getState().setCurrentChatId(8);

        expect(getAiHubChatAccess()).toEqual({canParticipate: true, isOwner: true});
    });

    it('gives no access to a chat that is neither known as own nor as shared', () => {
        aiHubChatsStore.setState({currentChatId: 8, sharedChat: SHARED_CHAT});

        expect(getAiHubChatAccess()).toEqual({canParticipate: false, isOwner: false});
    });

    it('forgets the own chat when a shared chat opens, and the other way round', () => {
        aiHubChatsStore.getState().setOwnChatId(7);
        aiHubChatsStore.getState().setSharedChat(SHARED_CHAT);
        aiHubChatsStore.getState().setCurrentChatId(7);

        expect(getAiHubChatAccess().isOwner).toBe(false);

        aiHubChatsStore.getState().setOwnChatId(7);

        expect(aiHubChatsStore.getState().sharedChat).toBeUndefined();
        expect(getAiHubChatAccess().isOwner).toBe(true);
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
