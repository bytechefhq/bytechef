import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import AiHubChatPresence from '@/ee/pages/automation/ai-hub/chats/AiHubChatPresence';
import {type AiHubChatPresenceI, type AiHubChatStatusI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {aiHubChatPresenceStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatPresenceStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

const buildPerson = (userId: number, displayName: string, typing = false): AiHubChatPresenceI => ({
    displayName,
    typing,
    userId,
});

const renderPresence = (presence: AiHubChatPresenceI[], status: Partial<AiHubChatStatusI> = {}) => {
    aiHubChatPresenceStore.setState({
        chatStatus: {eventVersion: 1, pendingApproval: false, presence, threadId: 'thread-9', ...status},
    });

    return render(
        <TooltipProvider>
            <AiHubChatPresence />
        </TooltipProvider>
    );
};

describe('AiHubChatPresence', () => {
    beforeEach(() => {
        aiHubStore.setState({chatId: 'thread-9'});
        authenticationStore.setState({account: {id: 1} as never});
    });

    it('shows nothing when nobody else is in the chat', () => {
        renderPresence([]);

        expect(screen.queryByRole('list')).not.toBeInTheDocument();
        expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });

    it('shows nothing for a status of another chat', () => {
        const {container} = renderPresence([buildPerson(2, 'Ana Doe')], {threadId: 'thread-8'});

        expect(container).toBeEmptyDOMElement();
    });

    it('shows the initials and the name of each person', () => {
        renderPresence([buildPerson(2, 'Ana Doe'), buildPerson(3, 'bob')]);

        expect(screen.getByLabelText('Ana Doe')).toHaveTextContent('AD');
        expect(screen.getByLabelText('bob')).toHaveTextContent('B');
        expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });

    it('counts the people who do not fit', () => {
        renderPresence([2, 3, 4, 5, 6, 7].map((userId) => buildPerson(userId, `Person ${userId}`)));

        expect(screen.getAllByRole('listitem')).toHaveLength(5);
        expect(screen.getByRole('button', {name: 'Person 6, Person 7'})).toHaveTextContent('+2');
    });

    it('says who is typing', () => {
        renderPresence([buildPerson(2, 'Ana Doe', true), buildPerson(3, 'bob')]);

        expect(screen.getByRole('status')).toHaveTextContent('Ana Doe is typing');
    });

    it('says when several people are typing', () => {
        renderPresence([buildPerson(2, 'Ana Doe', true), buildPerson(3, 'bob', true)]);

        expect(screen.getByRole('status')).toHaveTextContent('Several people are typing');
    });

    it('says whose message is being answered', () => {
        renderPresence([buildPerson(3, 'bob', true)], {
            activeRunId: 'run-1',
            activeRunUserId: 2,
            activeRunUserName: 'Ana Doe',
        });

        expect(screen.getByRole('status')).toHaveTextContent('Replying to Ana Doe');
    });

    it('says whose message is being answered after that person left', () => {
        renderPresence([], {activeRunId: 'run-1', activeRunUserId: 2, activeRunUserName: 'Ana Doe'});

        expect(screen.getByRole('status')).toHaveTextContent('Replying to Ana Doe');
        expect(screen.queryByRole('list')).not.toBeInTheDocument();
    });

    it('does not name me as the person being answered', () => {
        renderPresence([buildPerson(3, 'bob')], {activeRunId: 'run-1', activeRunUserId: 1, activeRunUserName: 'Me'});

        expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });
});
