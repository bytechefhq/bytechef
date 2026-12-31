import {followAnswer} from '../../shared/chat/followAnswer';
import {CallError, UnreachableError, getCsrfHeader, getInstanceUrl, postJson, readError} from '../callSender';

import type {
    AnswerListenerI,
    ChatClientI,
    ChatConversationI,
    ChatDecisionType,
    ChatI,
    ChatMessageI,
    ChatSummaryI,
} from '../../shared/chat/chatTypes';

export function createChatClient(instanceId: string): ChatClientI {
    const instanceUrl = getInstanceUrl(instanceId);

    const getConversationUrl = (conversationId: string) =>
        `${instanceUrl}/conversations/${encodeURIComponent(conversationId)}`;

    const getAgentUrl = (agentKey: string) => `${instanceUrl}/agents/${encodeURIComponent(agentKey)}`;

    const getConversation = (conversationId: string) => getJson<ChatConversationI>(getConversationUrl(conversationId));

    return {
        answerRequest: async (
            _agentKey: string,
            conversationId: string,
            requestId: string,
            decision: ChatDecisionType
        ) => {
            const url = `${getConversationUrl(conversationId)}/requests/${encodeURIComponent(requestId)}/answer`;

            return await readJson<ChatMessageI>(await postJson(url, JSON.stringify(decision)));
        },
        deleteConversation: async (conversationId: string) => {
            const response = await request(getConversationUrl(conversationId), {
                headers: getCsrfHeader(),
                method: 'DELETE',
            });

            if (!response.ok) {
                throw await readError(response);
            }
        },
        followAnswer: (conversationId: string, answer: ChatMessageI, listener: AnswerListenerI) =>
            followAnswer({
                answer,
                eventsUrl: `${getConversationUrl(conversationId)}/events`,
                listener,
                readAnswer: async () => {
                    const {messages} = await getConversation(conversationId);

                    return messages.find(({id}) => id === answer.id);
                },
            }),
        getChat: (agentKey: string) => getJson<ChatI>(`${getAgentUrl(agentKey)}/chat`),
        getConversation,
        getConversations: (agentKey: string) => getJson<ChatSummaryI[]>(`${getAgentUrl(agentKey)}/conversations`),
        sendMessage: async (
            agentKey: string,
            conversationId: string,
            {fileIds, id, text}: {fileIds: string[]; id: string; text: string}
        ) => {
            const url = `${getAgentUrl(agentKey)}/conversations/${encodeURIComponent(conversationId)}/messages`;

            const response = await postJson(url, JSON.stringify({clientMessageId: id, fileIds, text}));

            return await readJson<ChatMessageI>(response);
        },
        stopAnswer: async (conversationId: string) => {
            const response = await postJson(`${getConversationUrl(conversationId)}/stop`, '{}');

            if (!response.ok) {
                throw await readError(response);
            }
        },
    };
}

async function getJson<T>(url: string) {
    return await readJson<T>(await request(url, {method: 'GET'}));
}

async function readJson<T>(response: Response) {
    if (!response.ok) {
        throw toUnreachable(await readError(response), response.status);
    }

    try {
        return (await response.json()) as T;
    } catch {
        throw new UnreachableError('The server could not answer the call.');
    }
}

async function request(url: string, init: RequestInit) {
    try {
        return await fetch(url, {credentials: 'same-origin', ...init});
    } catch {
        throw new UnreachableError('The server could not be reached.');
    }
}

function toUnreachable(error: Error, status: number) {
    return error instanceof CallError && !error.code && status >= 500 ? new UnreachableError(error.message) : error;
}
