import {NO_ACCESS_MESSAGE} from '../files/fileTexts';
import {CallError, SessionEndedError, UnreachableError} from '../generated/chat/callErrors';
import type {ChatClientI, ChatConversationI, ChatI, ChatMessageI, ChatSummaryI} from '../generated/chat/chatTypes';
import {followAnswer} from '../generated/chat/followAnswer';
import {CHAT_SERVICE_FAILED_MESSAGE, CHAT_SIGN_IN_MESSAGE, NO_CHAT_SIGN_IN_MESSAGE} from './chatRefusals';

interface RefusalI {
    code?: string;
    message?: string;
}

const ANSWER_TIME = 60_000;

const CODE = /^[A-Z][A-Z_]*$/;

async function readRefusal(response: Response): Promise<RefusalI> {
    try {
        const {code, message} = (await response.json()) as Record<string, unknown>;

        return typeof code === 'string' && CODE.test(code) && typeof message === 'string' ? {code, message} : {};
    } catch {
        return {};
    }
}

async function send(url: string, init: RequestInit): Promise<Response> {
    try {
        return await fetch(url, {
            ...init,
            credentials: 'same-origin',
            redirect: 'manual',
            signal: AbortSignal.timeout(ANSWER_TIME),
        });
    } catch {
        throw new UnreachableError(CHAT_SERVICE_FAILED_MESSAGE);
    }
}

function toError({status, type}: Response, {code, message}: RefusalI): Error {
    if (type === 'opaqueredirect') {
        return new SessionEndedError(CHAT_SIGN_IN_MESSAGE);
    }

    if (status === 401) {
        return code === 'NO_SIGN_IN'
            ? new CallError(NO_CHAT_SIGN_IN_MESSAGE, code)
            : new SessionEndedError(CHAT_SIGN_IN_MESSAGE);
    }

    if (status === 403 && (code === undefined || message === undefined || code === 'APP_USER_FORBIDDEN')) {
        return new CallError(NO_ACCESS_MESSAGE, 'ACCESS_DENIED');
    }

    return code === undefined || message === undefined || status >= 500
        ? new UnreachableError(CHAT_SERVICE_FAILED_MESSAGE)
        : new CallError(message, code);
}

async function request(url: string, init: RequestInit = {}): Promise<Response> {
    for (let hasRepeated = false; ; hasRepeated = true) {
        const response = await send(url, init);

        if (response.ok) {
            return response;
        }

        const refusal = await readRefusal(response);

        if (hasRepeated || refusal.code !== 'APP_USER_TOKEN_INVALID') {
            throw toError(response, refusal);
        }
    }
}

async function requestJson<T>(url: string, init?: RequestInit): Promise<T> {
    const response = await request(url, init);

    try {
        return (await response.json()) as T;
    } catch {
        throw new UnreachableError(CHAT_SERVICE_FAILED_MESSAGE);
    }
}

export function createChatClient(agentKey: string, basePath: string): ChatClientI {
    const agentUrl = `${basePath}/${encodeURIComponent(agentKey)}`;

    const getConversationUrl = (conversationId: string) =>
        `${agentUrl}/conversations/${encodeURIComponent(conversationId)}`;

    const getConversation = (conversationId: string) =>
        requestJson<ChatConversationI>(getConversationUrl(conversationId));

    return {
        answerRequest: (_agentKey, conversationId, requestId, decision) =>
            requestJson<ChatMessageI>(
                `${getConversationUrl(conversationId)}/requests/${encodeURIComponent(requestId)}/answer`,
                {
                    body: JSON.stringify(decision),
                    headers: {'Content-Type': 'application/json'},
                    method: 'POST',
                }
            ),
        deleteConversation: async (conversationId) => {
            await request(getConversationUrl(conversationId), {method: 'DELETE'});
        },
        followAnswer: (conversationId, answer, listener) =>
            followAnswer({
                answer,
                eventsUrl: `${getConversationUrl(conversationId)}/events`,
                listener,
                readAnswer: async () => {
                    const {messages} = await getConversation(conversationId);

                    return messages.find(({id}) => id === answer.id);
                },
            }),
        getChat: () => requestJson<ChatI>(agentUrl),
        getConversation,
        getConversations: () => requestJson<ChatSummaryI[]>(`${agentUrl}/conversations`),
        sendMessage: (_agentKey, conversationId, {fileIds, id, text}) =>
            requestJson<ChatMessageI>(`${getConversationUrl(conversationId)}/messages`, {
                body: JSON.stringify({clientMessageId: id, text, ...(fileIds.length > 0 && {fileIds})}),
                headers: {'Content-Type': 'application/json'},
                method: 'POST',
            }),
        stopAnswer: async (conversationId) => {
            await request(`${getConversationUrl(conversationId)}/stop`, {method: 'POST'});
        },
    };
}
