import {describe, expect, it, vi} from 'vitest';

import {jsonResponse, lastRequest, mockFetch} from '../test/mockFetch';
import {type AgentsApi, createAgentsApi} from './agents';
import {createRequester} from './request';

const ADDRESS = 'https://bc.example/api/app/v1/agents/support';
const CONVERSATION_ID = '6f1c0a52-3f0e-4c1f-9a51-0b8f6a4f2f10';
const MESSAGE_ID = '0d9b7f0e-8a43-4a2b-8f0a-5a3f1b6f7c21';
const ANSWER = {endReason: null, id: 'm2', role: 'ASSISTANT', state: 'RUNNING', text: ''};
const CHAT = {agentLabel: 'Support', conversation: null, files: {}, maxMessageLength: 10_000, remembers: true};

function agentsWith(...responses: Parameters<typeof mockFetch>) {
    const {calls, fetch} = mockFetch(...responses);
    const config = {
        appKey: 'key-secret',
        baseUrl: 'https://bc.example',
        fetch,
        timeoutMs: 50,
        userToken: 'token-secret',
    };

    return {agents: createAgentsApi(createRequester(() => config)), calls};
}

function eventResponse(body: BodyInit | null, type = 'text/event-stream;charset=UTF-8') {
    return () => new Response(body, {headers: {'content-type': type}});
}

type AgentCallType = [
    name: string,
    call: (agents: AgentsApi) => Promise<unknown>,
    method: string,
    path: string,
    answer: unknown,
];

const ANSWERED_CALLS: AgentCallType[] = [
    ['getChat', (agents) => agents.getChat('support'), 'GET', '/chat', CHAT],
    ['listConversations', (agents) => agents.listConversations('support'), 'GET', '/conversations', []],
    [
        'getConversation',
        (agents) => agents.getConversation('support', CONVERSATION_ID),
        'GET',
        `/conversations/${CONVERSATION_ID}`,
        {id: CONVERSATION_ID, messages: []},
    ],
    [
        'answerRequest',
        (agents) => agents.answerRequest('support', CONVERSATION_ID, 'r 1', {approved: true}),
        'POST',
        `/conversations/${CONVERSATION_ID}/requests/r%201/answer`,
        ANSWER,
    ],
    [
        'sendMessage',
        (agents) => agents.sendMessage('support', CONVERSATION_ID, {clientMessageId: MESSAGE_ID, text: 'Hi'}),
        'POST',
        `/conversations/${CONVERSATION_ID}/messages`,
        ANSWER,
    ],
];

const EMPTY_CALLS: AgentCallType[] = [
    ['deleteFile', (agents) => agents.deleteFile('support', 'f1'), 'DELETE', '/files/f1', undefined],
    [
        'deleteConversation',
        (agents) => agents.deleteConversation('support', CONVERSATION_ID),
        'DELETE',
        `/conversations/${CONVERSATION_ID}`,
        undefined,
    ],
    [
        'stopAnswer',
        (agents) => agents.stopAnswer('support', CONVERSATION_ID),
        'POST',
        `/conversations/${CONVERSATION_ID}/stop`,
        undefined,
    ],
];

describe('agents', () => {
    it.each([...ANSWERED_CALLS, ...EMPTY_CALLS])('calls %s for the person', async (_, call, method, path, answer) => {
        const {agents, calls} = agentsWith(
            answer === undefined ? new Response(null, {status: 204}) : jsonResponse({body: answer})
        );

        await expect(call(agents)).resolves.toEqual(answer);

        const sent = lastRequest(calls);

        expect(sent.method).toBe(method);
        expect(sent.url).toBe(`${ADDRESS}${path}`);
        expect(sent.headers.get('x-bytechef-user-token')).toBe('token-secret');
    });

    it.each(ANSWERED_CALLS)('refuses an answer to %s of another form', async (_, call) => {
        const {agents} = agentsWith(jsonResponse({body: 'other'}));

        await expect(call(agents)).rejects.toMatchObject({code: 'INVALID_RESPONSE'});
    });

    it('names the files of a message only when it has some', async () => {
        const {agents, calls} = agentsWith(jsonResponse({body: ANSWER, status: 202}));

        await agents.sendMessage('support', CONVERSATION_ID, {
            clientMessageId: MESSAGE_ID,
            fileIds: ['f1'],
            text: 'Hi',
        });

        expect(JSON.parse(lastRequest(calls).body as string)).toEqual({
            clientMessageId: MESSAGE_ID,
            fileIds: ['f1'],
            text: 'Hi',
        });
    });

    it('sends only the id and the text of a message without files', async () => {
        const {agents, calls} = agentsWith(jsonResponse({body: ANSWER, status: 202}));
        const message = {clientMessageId: MESSAGE_ID, fileIds: [], other: 1, text: 'Hi'};

        await agents.sendMessage('support', CONVERSATION_ID, message);

        expect(JSON.parse(lastRequest(calls).body as string)).toEqual({clientMessageId: MESSAGE_ID, text: 'Hi'});
    });

    it('writes a key with other characters into the address and refuses one that changes the address', async () => {
        const {agents, calls} = agentsWith(jsonResponse({body: CHAT}));

        await agents.getChat('a/b ž');

        expect(lastRequest(calls).url).toBe('https://bc.example/api/app/v1/agents/a%2Fb%20%C5%BE/chat');

        for (const segment of ['', '.', '..', undefined as unknown as string]) {
            await expect(agents.getChat(segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
            await expect(
                agents.answerRequest('support', CONVERSATION_ID, segment, {approved: true})
            ).rejects.toMatchObject({code: 'INVALID_PATH'});
            await expect(agents.stopAnswer('support', segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
            await expect(agents.getFile('support', segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
        }

        expect(calls).toHaveLength(1);
    });
});

describe('the files of a chat', () => {
    const FILE = {id: 'f1', name: 'čaj.txt', size: 2, type: 'TEXT'};

    const ATTACHMENT = {
        'content-disposition': 'attachment; filename="a.txt"',
        'content-security-policy': 'sandbox',
        'content-type': 'text/plain',
        'x-content-type-options': 'nosniff',
    };

    it('are uploaded as they are, with their name in a header', async () => {
        const {agents, calls} = agentsWith(jsonResponse({body: FILE, status: 201}));

        await expect(agents.uploadFile('support', new File(['Hi'], 'čaj.txt'))).resolves.toEqual(FILE);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${ADDRESS}/files`);
        expect(sent.headers.get('content-type')).toBe('application/octet-stream');
        expect(sent.headers.get('x-bytechef-file-name')).toBe('%C4%8Daj.txt');
        expect(sent.headers.get('x-bytechef-user-token')).toBe('token-secret');

        await expect(agents.uploadFile('support', new Blob(['Hi']))).rejects.toThrow('together with the name option');
        expect(calls).toHaveLength(1);
    });

    it('need an id in the answer to an upload', async () => {
        const {agents} = agentsWith(jsonResponse({body: {name: 'a.txt'}, status: 201}));

        await expect(agents.uploadFile('support', new File(['Hi'], 'a.txt'))).rejects.toMatchObject({
            code: 'INVALID_RESPONSE',
        });
    });

    it('are read as an attachment and refused without the headers that protect a browser', async () => {
        const {agents, calls} = agentsWith(
            () => new Response('Hi', {headers: {...ATTACHMENT, 'set-cookie': 'a=1', 'x-internal': 'yes'}})
        );

        const file = await agents.getFile('support', 'f1');

        expect(lastRequest(calls).url).toBe(`${ADDRESS}/files/f1`);
        expect(await file.text()).toBe('Hi');
        expect(Object.fromEntries(file.headers)).toEqual(ATTACHMENT);

        const {agents: unprotectedAgents} = agentsWith(() => new Response('Hi'));

        await expect(unprotectedAgents.getFile('support', 'f1')).rejects.toMatchObject({code: 'INVALID_RESPONSE'});
    });
});

describe('openEvents', () => {
    it('gives the stream while it is open, longer than the time limit of a call', async () => {
        let send: (text: string) => void = () => undefined;
        let end: () => void = () => undefined;

        const body = new ReadableStream<Uint8Array>({
            start(controller) {
                end = () => controller.close();
                send = (text) => controller.enqueue(new TextEncoder().encode(text));
            },
        });

        const {agents, calls} = agentsWith(eventResponse(body));

        const events = await agents.openEvents('support', CONVERSATION_ID);

        const sent = lastRequest(calls);

        expect(sent.url).toBe(`${ADDRESS}/conversations/${CONVERSATION_ID}/events`);
        expect(sent.headers.get('accept')).toBe('text/event-stream');

        await new Promise((resolve) => setTimeout(resolve, 80));

        expect(calls[0]!.init!.signal!.aborted).toBe(false);

        send('event:working\n\n');
        end();

        expect(await new Response(events).text()).toBe('event:working\n\n');
    });

    it('ends the call when the signal is aborted after the headers', async () => {
        const {agents, calls} = agentsWith(eventResponse(new ReadableStream()));
        const abortController = new AbortController();

        await agents.openEvents('support', CONVERSATION_ID, {signal: abortController.signal});

        expect(calls[0]!.init!.signal!.aborted).toBe(false);

        abortController.abort();

        expect(calls[0]!.init!.signal!.aborted).toBe(true);
    });

    it('stops waiting for the headers after the time limit', async () => {
        const {agents} = agentsWith(
            (_, init) =>
                new Promise<Response>((_resolve, reject) =>
                    init!.signal!.addEventListener('abort', () => reject(init!.signal!.reason))
                )
        );

        await expect(agents.openEvents('support', CONVERSATION_ID)).rejects.toMatchObject({code: 'TIMEOUT'});
    });

    it('throws the error of ByteChef and a redirect like every call', async () => {
        const error = {code: 'APP_CONVERSATION_NOT_FOUND', message: 'Conversation not found'};
        const {agents} = agentsWith(
            jsonResponse({body: error, status: 404}),
            new Response(null, {headers: {location: 'https://other.example/'}, status: 302})
        );

        await expect(agents.openEvents('support', CONVERSATION_ID)).rejects.toMatchObject({...error, status: 404});
        await expect(agents.openEvents('support', CONVERSATION_ID)).rejects.toMatchObject({code: 'REDIRECTED'});
    });

    it('refuses an answer that is no event stream and lets it go', async () => {
        const cancel = vi.fn();
        const {agents} = agentsWith(eventResponse(new ReadableStream({cancel}), 'text/html'), eventResponse(null));

        await expect(agents.openEvents('support', CONVERSATION_ID)).rejects.toMatchObject({code: 'INVALID_RESPONSE'});

        expect(cancel).toHaveBeenCalled();

        await expect(agents.openEvents('support', CONVERSATION_ID)).rejects.toMatchObject({code: 'INVALID_RESPONSE'});
    });
});
