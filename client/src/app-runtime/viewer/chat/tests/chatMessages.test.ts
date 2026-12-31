import {describe, expect, it} from 'vitest';

import {getEndText} from '../../../shared/chat/chatTexts';
import {CallError} from '../../callSender';
import {getErrorText} from '../chatMessages';

import type {ChatMessageI} from '../../../shared/chat/chatTypes';

describe('getEndText', () => {
    it.each<[ChatMessageI['state'], ChatMessageI['endReason'], string | undefined]>([
        ['RUNNING', null, undefined],
        ['COMPLETED', null, undefined],
        ['COMPLETED', 'TOO_LONG', 'Stopped: the answer became too long.'],
        ['FAILED', null, 'The agent could not finish this answer. Try again.'],
        ['FAILED', 'PAYMENT_REQUIRED', 'This chat is not available right now. Ask the person who manages this app.'],
        ['STOPPED', 'PERSON', 'Stopped'],
        ['STOPPED', null, 'Stopped'],
        ['STOPPED', 'TIME_LIMIT', 'Stopped: the answer took too long.'],
        ['STOPPED', 'TOO_LONG', 'Stopped: the answer became too long.'],
        ['STOPPED', 'APPROVAL', 'Stopped: the agent needed an approval, which this chat cannot ask for yet.'],
        ['STOPPED', 'QUESTION', 'Stopped: the agent asked a question, which this chat cannot show yet.'],
    ])('names the end %s %s', (state, endReason, text) => {
        expect(getEndText({endReason, id: 'm2', role: 'ASSISTANT', state, text: ''})).toBe(text);
    });
});

describe('getErrorText', () => {
    it.each([
        ['APP_CALL_LIMIT_EXCEEDED', 'Too many messages. Try again in a moment.'],
        ['APP_CHAT_ANSWER_RUNNING', 'Wait until the running answer is finished.'],
        ['APP_CHAT_DAILY_LIMIT_REACHED', 'The daily limit of messages is reached. Try again tomorrow.'],
        ['APP_CHAT_MESSAGE_INVALID', 'The message is too long. It can have up to 100 characters.'],
        ['OTHER', 'Something else'],
    ])('says what a person can do about %s', (code, text) => {
        const error = new CallError('Something else', code);

        expect(getErrorText(error, {agentKey: 'helper', isPreview: false, maxMessageLength: 100})).toBe(text);
    });
});
