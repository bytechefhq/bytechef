import {CallError} from './callErrors';

import type {ChatMessageI, ChatRequestI} from './chatTypes';

export const CONNECTING_TEXT = 'Connecting again';
export const FAILED_ANSWER_TEXT = 'The agent could not finish this answer. Try again.';
export const LOADING_CHAT_TEXT = 'The chat is loading.';
export const NO_MEMORY_TEXT = 'This agent does not remember earlier messages.';
export const WAITING_TEXT = 'The agent needs your answer.';
export const WORKING_TEXT = 'Working';

const NO_ACCESS_TEXT = 'You no longer have access to this app.';
const UNAVAILABLE_TEXT = 'This chat is not available right now. Ask the person who manages this app.';

const STOPPED_TEXTS: Record<string, string> = {
    APPROVAL: 'Stopped: the agent needed an approval, which this chat cannot ask for.',
    EXPIRED: 'Stopped: nobody answered in time.',
    QUESTION: 'Stopped: the agent asked a question, which this chat cannot show.',
    TIME_LIMIT: 'Stopped: the answer took too long.',
    TOO_LONG: 'Stopped: the answer became too long.',
};

const CLOSED_REQUEST_TEXTS = {
    ANSWERED: 'Answered',
    APPROVED: 'Approved',
    CLOSED: 'Closed',
    EXPIRED: 'Expired',
    REJECTED: 'Rejected',
};

export function findOpenRequest(message: ChatMessageI | undefined) {
    return message?.state === 'RUNNING' ? message.requests?.find(({state}) => state === 'OPEN') : undefined;
}

export function getClosedRequestText(request: ChatRequestI) {
    const {questions, state, title} = request;

    return state === 'OPEN'
        ? undefined
        : `${CLOSED_REQUEST_TEXTS[state]}: ${title ?? questions?.[0]?.text ?? getRequestTitle(request)}`;
}

export function isContinuing({requests = [], state, text}: ChatMessageI) {
    return state === 'RUNNING' && (text === '' || (requests.length > 0 && text.endsWith('\n\n')));
}

export function getRequestNote({decider, kind, needsForm}: ChatRequestI) {
    const verb = kind === 'APPROVAL' ? 'approve' : 'answer';

    switch (decider) {
        case 'ADMINISTRATOR':
            return 'Waiting for an administrator.';
        case 'SOMEONE_ELSE':
            return `Someone else has to ${verb} this. Send them the link.`;
        case 'SOMEONE_ELSE_ASKED':
            return `Someone else has to ${verb} this. They have been asked.`;
        default:
            return needsForm ? 'This needs a form, which opens in a new tab.' : undefined;
    }
}

export function getRequestTitle({kind, title}: ChatRequestI) {
    return title ?? (kind === 'APPROVAL' ? 'The agent asks for an approval.' : 'The agent has a question.');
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

export function getErrorText(error: unknown, maxMessageLength?: number) {
    if (!(error instanceof CallError)) {
        return error instanceof Error ? error.message : FAILED_ANSWER_TEXT;
    }

    switch (error.code) {
        case 'ACCESS_DENIED':
            return NO_ACCESS_TEXT;
        case 'APP_AGENT_NOT_FOUND':
            return 'This chat is not ready yet. Ask the person who manages this app.';
        case 'APP_AGENT_UNAVAILABLE':
            return UNAVAILABLE_TEXT;
        case 'APP_CALL_LIMIT_EXCEEDED':
            return 'Too many messages. Try again in a moment.';
        case 'APP_CHAT_ANSWER_RUNNING':
            return 'Wait until the running answer is finished.';
        case 'APP_CHAT_DAILY_LIMIT_REACHED':
            return 'The daily limit of messages is reached. Try again tomorrow.';
        case 'APP_CHAT_MESSAGE_INVALID':
            return maxMessageLength === undefined ? error.message : getTooLongText(maxMessageLength);
        case 'APP_CHAT_REQUEST_CLOSED':
            return 'This request is no longer open.';
        case 'APP_CHAT_REQUEST_FAILED':
            return 'The answer could not be sent. Try again.';
        case 'APP_CHAT_REQUEST_INVALID':
            return 'Check your answer and send it again.';
        case 'APP_CHAT_REQUEST_NOT_ALLOWED':
            return 'You cannot answer this request here.';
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
