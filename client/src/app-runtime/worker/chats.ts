import {reportError} from './errors';
import {PROTOCOL_VERSION} from './protocol';

import type {ChatRequestI} from '../shared/chatRequest';
import type {ChatClosedMessageI, ChatMessageI} from './protocol';

const CLOSED_MESSAGE: ChatClosedMessageI = {kind: 'chatClosed', version: PROTOCOL_VERSION};
const TWO_CHATS_MESSAGE = 'An app can show one chat at a time. The last one is shown.';

const answeredCallbacks = new Set<() => void>();
const requests = new Map<string, ChatRequestI>();

let isScheduled = false;
let sentText = JSON.stringify(CLOSED_MESSAGE);

export function addAnsweredCallback(callback: () => void) {
    answeredCallbacks.add(callback);

    return () => {
        answeredCallbacks.delete(callback);
    };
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

    const message: ChatClosedMessageI | ChatMessageI = request
        ? {...request, kind: 'chat', version: PROTOCOL_VERSION}
        : CLOSED_MESSAGE;

    const text = JSON.stringify(message);

    if (text !== sentText) {
        sentText = text;

        self.postMessage(message);
    }
}
