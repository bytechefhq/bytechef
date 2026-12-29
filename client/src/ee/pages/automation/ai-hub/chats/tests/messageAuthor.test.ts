import {
    FORMER_MEMBER_AUTHOR,
    canReplaceTurn,
    hasSeveralAuthors,
    toAuthorMetadata,
    withoutAuthor,
} from '@/ee/pages/automation/ai-hub/chats/messageAuthor';
import {describe, expect, it} from 'vitest';

const ME = 1;
const PARTICIPANT = {canParticipate: true, isOwner: false};

const userMessage = (authorId?: string, custom: Record<string, unknown> = {}) => ({
    metadata: {custom: authorId ? {author: {displayName: `User ${authorId}`, id: authorId}, ...custom} : custom},
    role: 'user',
});

const REPLY = {role: 'assistant'};

describe('canReplaceTurn', () => {
    it('lets the owner replace any turn', () => {
        expect(
            canReplaceTurn({
                access: {canParticipate: true, isOwner: true},
                currentUserId: ME,
                messageIndex: 0,
                messages: [userMessage('2'), REPLY, userMessage('3')],
            })
        ).toBe(true);
    });

    it('lets nobody replace a turn in a view only chat', () => {
        expect(
            canReplaceTurn({
                access: {canParticipate: false, isOwner: false},
                currentUserId: ME,
                messageIndex: 0,
                messages: [userMessage('1')],
            })
        ).toBe(false);
    });

    it('lets a participant replace only a range with nobody else in it', () => {
        const messages = [userMessage('2'), REPLY, userMessage('1'), REPLY, userMessage(), REPLY];

        const canReplace = (messageIndex: number) =>
            canReplaceTurn({access: PARTICIPANT, currentUserId: ME, messageIndex, messages});

        expect([0, 1, 2, 3, 4, 5].map(canReplace)).toEqual([false, false, true, true, true, true]);
    });

    it('keeps a participant from replacing an own message that someone answered after', () => {
        expect(
            canReplaceTurn({
                access: PARTICIPANT,
                currentUserId: ME,
                messageIndex: 0,
                messages: [userMessage('1'), REPLY, userMessage('2')],
            })
        ).toBe(false);
    });

    it('keeps a participant from removing a system message', () => {
        expect(
            canReplaceTurn({
                access: PARTICIPANT,
                currentUserId: ME,
                messageIndex: 0,
                messages: [userMessage('1'), userMessage(undefined, {systemMessage: true})],
            })
        ).toBe(false);
    });
});

describe('hasSeveralAuthors', () => {
    it('counts an unsaved own message as mine and ignores system messages', () => {
        expect(
            hasSeveralAuthors([userMessage('1'), userMessage(), userMessage(undefined, {systemMessage: true})], ME)
        ).toBe(false);
        expect(hasSeveralAuthors([userMessage(), userMessage('2')], ME)).toBe(true);
    });
});

describe('author metadata', () => {
    it('names a deleted author and marks a system message', () => {
        expect(toAuthorMetadata(null, false)).toEqual({author: FORMER_MEMBER_AUTHOR});
        expect(toAuthorMetadata(null, true)).toEqual({systemMessage: true});
        expect(toAuthorMetadata(undefined, undefined)).toEqual({});
    });

    it('drops the author and keeps the rest', () => {
        expect(withoutAuthor(userMessage('2', {referencedResources: []}))).toEqual({
            metadata: {custom: {referencedResources: []}},
            role: 'user',
        });
    });
});
