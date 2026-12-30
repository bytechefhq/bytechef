import {MAXIMUM_CHAT_SUGGESTION_LENGTH, isSuggestion} from '../shared/chatRequest';
import {reportError} from './errors';
import {PROTOCOL_VERSION} from './protocol';

import type {ChatOpeningI, ChatRequestI} from '../shared/chatRequest';
import type {ChatClosedMessageI, ChatMessageI} from './protocol';

const CLOSED_MESSAGE: ChatClosedMessageI = {kind: 'chatClosed', version: PROTOCOL_VERSION};
const NO_CHAT_MESSAGE = 'There is no chat to open. Show a Chat on this page first.';
const OPENING_WAIT_TIME = 1000;
const TWO_CHATS_MESSAGE = 'An app can show one chat at a time. The last one is shown.';

const answeredCallbacks = new Set<() => void>();
const requests = new Map<string, ChatRequestI>();

let isScheduled = false;
let opening: ChatOpeningI | undefined;
let openingAgent: string | undefined;
let openingCount = 0;
let openingTimeoutId: ReturnType<typeof setTimeout> | undefined;
let sentText = JSON.stringify(CLOSED_MESSAGE);

export function addAnsweredCallback(callback: () => void) {
    answeredCallbacks.add(callback);

    return () => {
        answeredCallbacks.delete(callback);
    };
}

export function openChat({draft}: {draft?: string} = {}) {
    if (draft !== undefined && !isSuggestion(draft)) {
        reportError(
            new Error(
                `The draft of a chat is a text of up to ${MAXIMUM_CHAT_SUGGESTION_LENGTH} characters on one line.`
            ),
            'event'
        );

        return;
    }

    opening = {count: ++openingCount, ...(draft !== undefined && {draft})};
    openingAgent = undefined;

    clearTimeout(openingTimeoutId);

    openingTimeoutId = setTimeout(() => {
        if (opening && openingAgent === undefined) {
            opening = undefined;

            reportError(new Error(NO_CHAT_MESSAGE), 'event');
        }
    }, OPENING_WAIT_TIME);

    scheduleChat();
}

export function receiveChatAnswered() {
    for (const callback of [...answeredCallbacks]) {
        try {
            callback();
        } catch (error) {
            reportError(error, 'event');
        }
    }
}

export function setChat(id: string, request: ChatRequestI | undefined) {
    if (request) {
        requests.set(id, request);
    } else {
        requests.delete(id);
    }

    scheduleChat();
}

function scheduleChat() {
    if (!isScheduled) {
        isScheduled = true;

        queueMicrotask(sendChat);
    }
}

function sendChat() {
    isScheduled = false;

    if (requests.size > 1) {
        reportError(new Error(TWO_CHATS_MESSAGE), 'render');
    }

    const request = [...requests.values()].at(-1);

    const currentOpening = takeOpening(request?.agent);

    const message: ChatClosedMessageI | ChatMessageI = request
        ? {...request, ...(currentOpening && {opening: currentOpening}), kind: 'chat', version: PROTOCOL_VERSION}
        : CLOSED_MESSAGE;

    const text = JSON.stringify(message);

    if (text !== sentText) {
        sentText = text;

        self.postMessage(message);
    }
}

function takeOpening(agent: string | undefined) {
    if (openingAgent !== undefined && openingAgent !== agent) {
        opening = undefined;
        openingAgent = undefined;
    }

    if (opening && agent !== undefined) {
        openingAgent = agent;
    }

    return opening;
}
