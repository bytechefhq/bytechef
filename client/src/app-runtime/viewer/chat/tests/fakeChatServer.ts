import {vi} from 'vitest';

import type {ChatMessageI, ChatRequestI} from '../../../shared/chat/chatTypes';

export const CONVERSATION_ID = '11111111-2222-4333-8444-555555555555';

export const FILE_LIMITS = {maxCount: 2, maxPictureSizeBytes: 4000, maxTextSizeBytes: 100};

export const RUNNING_ANSWER: ChatMessageI = {
    endReason: null,
    id: 'm2',
    role: 'ASSISTANT',
    state: 'RUNNING',
    text: '',
};

export const APPROVAL: ChatRequestI = {
    decider: 'PERSON',
    description: 'Order 7 for <b>20 EUR</b>',
    expiresDate: null,
    id: 'r1',
    kind: 'APPROVAL',
    needsForm: false,
    state: 'OPEN',
    title: 'Refund the order?',
};

export const QUESTION: ChatMessageI = {endReason: null, id: 'm1', role: 'USER', state: 'COMPLETED', text: 'Add'};

export function toProblem(status: number, errorCode: string, detail = 'No') {
    return new Response(JSON.stringify({detail, errorCode, status}), {status});
}

export function createFakeChatServer() {
    const answers = {
        answer: () => Response.json(RUNNING_ANSWER, {status: 202}),
        chat: () =>
            Response.json({
                agentLabel: 'Order helper',
                conversation: null,
                files: FILE_LIMITS,
                maxMessageLength: 100,
                remembers: true,
            }),
        conversation: () => Response.json({id: CONVERSATION_ID, messages: [QUESTION, RUNNING_ANSWER]}),
        conversations: () => Response.json([]),
        delete: () => new Response(null, {status: 204}),
        message: () => Response.json(RUNNING_ANSWER, {status: 202}),
        stop: () => new Response(null, {status: 204}),
    } as Record<
        'answer' | 'chat' | 'conversation' | 'conversations' | 'delete' | 'message' | 'stop',
        () => Promise<Response> | Response
    >;

    const fetchMock = vi.fn<typeof fetch>(async (input, init) => {
        const url = String(input);

        if (init?.method === 'DELETE') {
            return await answers.delete();
        }

        if (url.endsWith('/conversations')) {
            return await answers.conversations();
        }

        if (url.endsWith('/chat')) {
            return await answers.chat();
        }

        if (url.endsWith('/answer')) {
            return await answers.answer();
        }

        if (url.endsWith('/messages')) {
            return await answers.message();
        }

        return await (url.endsWith('/stop') ? answers.stop() : answers.conversation());
    });

    const getRequests = (ending: RegExp) =>
        fetchMock.mock.calls
            .map(([url, init]) => ({body: init?.body && JSON.parse(init.body as string), url: String(url)}))
            .filter(({url}) => ending.test(url));

    return {
        answers,
        fetchMock,
        getAnswers: () => getRequests(/\/answer$/),
        getDeletes: () =>
            fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE').map(([url]) => String(url)),
        getMessages: () => getRequests(/\/messages$/),
        getReads: () => getRequests(/\/conversations\/[^/]+$/),
        getRequests,
        openWith: (messages: ChatMessageI[]) => {
            answers.chat = () =>
                Response.json({
                    agentLabel: 'Order helper',
                    conversation: {id: CONVERSATION_ID, messages},
                    files: FILE_LIMITS,
                    maxMessageLength: 100,
                    remembers: true,
                });
        },
    };
}
