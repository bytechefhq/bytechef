import {CallError} from '../callSender';

import type {ChatMessageI} from './chatClient';

export const CONNECTING_TEXT = 'Connecting again';
export const FAILED_ANSWER_TEXT = 'The agent could not finish this answer. Try again.';
export const LOADING_CHAT_TEXT = 'The chat is loading.';
export const NO_MEMORY_TEXT = 'This agent does not remember earlier messages.';
export const WORKING_TEXT = 'Working';

const NO_ACCESS_TEXT = 'You no longer have access to this app.';
const UNAVAILABLE_TEXT = 'This chat is not available right now. Ask the person who manages this app.';

const STOPPED_TEXTS: Record<string, string> = {
    APPROVAL: 'Stopped: the agent needed an approval, which this chat cannot ask for yet.',
    QUESTION: 'Stopped: the agent asked a question, which this chat cannot show yet.',
    TIME_LIMIT: 'Stopped: the answer took too long.',
    TOO_LONG: 'Stopped: the answer became too long.',
};

interface ChatErrorContextI {
    agentKey: string;
    isPreview: boolean;
    maxMessageLength?: number;
}

export function getEndText({endReason, state}: ChatMessageI) {
    if (state === 'FAILED') {
        return endReason === 'PAYMENT_REQUIRED' ? UNAVAILABLE_TEXT : FAILED_ANSWER_TEXT;
    }

    if (state === 'STOPPED') {
        return STOPPED_TEXTS[endReason ?? ''] ?? 'Stopped';
    }

    return endReason === 'TOO_LONG' ? STOPPED_TEXTS.TOO_LONG : undefined;
}

export function getErrorText(error: unknown, {agentKey, isPreview, maxMessageLength}: ChatErrorContextI) {
    if (!(error instanceof CallError)) {
        return error instanceof Error ? error.message : FAILED_ANSWER_TEXT;
    }

    switch (error.code) {
        case 'ACCESS_DENIED':
            return NO_ACCESS_TEXT;
        case 'APP_AGENT_NOT_FOUND':
            return isPreview
                ? `The app asks for the agent "${agentKey}", which is not among its confirmed agents.`
                : 'This chat is not ready yet. Ask the person who manages this app.';
        case 'APP_AGENT_UNAVAILABLE':
            return isPreview ? 'This agent cannot run yet. Deploy its project first.' : UNAVAILABLE_TEXT;
        case 'APP_CALL_LIMIT_EXCEEDED':
            return 'Too many messages. Try again in a moment.';
        case 'APP_CHAT_ANSWER_RUNNING':
            return 'Wait until the running answer is finished.';
        case 'APP_CHAT_DAILY_LIMIT_REACHED':
            return 'The daily limit of messages is reached. Try again tomorrow.';
        case 'APP_CHAT_MESSAGE_INVALID':
            return maxMessageLength === undefined ? error.message : getTooLongText(maxMessageLength);
        case 'APP_CONVERSATION_NOT_FOUND':
            return 'This chat was deleted.';
        case 'APP_DISABLED':
            return UNAVAILABLE_TEXT;
        default:
            return error.message;
    }
}

export function getTooLongText(maxMessageLength: number) {
    return `The message is too long. It can have up to ${maxMessageLength} characters.`;
}
