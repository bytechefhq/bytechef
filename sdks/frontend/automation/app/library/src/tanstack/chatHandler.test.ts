import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {AppUserAuthMode} from '../core/types';
import {rotatingTokens, sessionCookieHeader, setCookies} from '../test/authServer';
import {
    type AnswerAgentCallType,
    APP,
    type ChatAppI,
    CONVERSATION_ID,
    createChatApp,
    errorResponse,
} from '../test/chatApp';
import {jsonResponse} from '../test/mockFetch';
import type * as AuthMiddleware from './authMiddleware';
import type {ChatRouteOptionsI} from './chatHandler';
import type * as ChatHandler from './chatHandler';

const CONVERSATION = `/support/conversations/${CONVERSATION_ID}`;
const FILE_ID = '1c0d6a52-3f0e-4c1f-9a51-0b8f6a4f2f11';
const FILES = '/support/files';
const MESSAGE = {clientMessageId: '0d9b7f0e-8a43-4a2b-8f0a-5a3f1b6f7c21', text: 'Hi'};
const OPTIONS: ChatRouteOptionsI = {agents: ['support', 'a b']};
const REQUEST = `${CONVERSATION}/requests/2b0d6a52-3f0e-4c1f-9a51-0b8f6a4f2f11`;
const SAME_ORIGIN = {'sec-fetch-site': 'same-origin'};
const WAIT = {timeout: 5000};

interface CallI {
    body?: BodyInit;
    expiresIn?: number;
    headers?: Record<string, string>;
    login?: string | null;
    options?: ChatRouteOptionsI;
    signal?: AbortSignal;
}

let app: ChatAppI;
let consoleError: ReturnType<typeof vi.spyOn>;
let handlers: typeof ChatHandler;
let middlewares: typeof AuthMiddleware;

function startApp(answer: AnswerAgentCallType, mode?: AppUserAuthMode) {
    app = createChatApp({answer, middlewares, mode, token: rotatingTokens()});
}

async function send(method: string, path: string, call: CallI = {}): Promise<Response> {
    const {body, expiresIn = 300_000, headers = SAME_ORIGIN, login = 'access-1', options = OPTIONS, signal} = call;
    const cookie = login && (await sessionCookieHeader(login, 'refresh-1', Date.now() + expiresIn));

    return app.send(
        handlers.chatHandler(options),
        new Request(`${APP}/api/chat${path}`, {
            body,
            duplex: 'half',
            headers: {
                ...(body !== undefined && {'content-type': 'application/json'}),
                ...headers,
                ...(cookie && {cookie}),
            },
            method,
            signal,
        } as RequestInit)
    );
}

function sendMessage(call: CallI = {}): Promise<Response> {
    return send('POST', `${CONVERSATION}/messages`, {body: JSON.stringify(MESSAGE), ...call});
}

function openEvents(call?: CallI): Promise<Response> {
    return send('GET', `${CONVERSATION}/events`, call);
}

function eventStream(cancel: () => void = () => undefined, text = 'event:working\ndata:{}\n\n'): Response {
    const body = new ReadableStream<Uint8Array>({
        cancel,
        start: (controller) => controller.enqueue(new TextEncoder().encode(text)),
    });

    return new Response(body, {
        headers: {
            'cache-control': 'private',
            'content-type': 'text/event-stream;charset=UTF-8',
            'set-cookie': 'JSESSIONID=1',
            'x-internal': 'yes',
        },
    });
}

async function expectRefusal(response: Response, status: number, code: string, message?: string) {
    expect(response.status).toBe(status);
    expect(response.headers.get('cache-control')).toBe('no-store');
    expect(response.headers.get('x-content-type-options')).toBe('nosniff');
    expect(await response.json()).toEqual({code, message: message ?? expect.any(String)});
}

beforeEach(async () => {
    vi.resetModules();

    consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    handlers = await import('./chatHandler');
    middlewares = await import('./authMiddleware');

    startApp(() => jsonResponse({body: {fine: true}}));
});

afterEach(() => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
});

describe('an answer to a request', () => {
    const sendAnswer = (body: unknown) => send('POST', `${REQUEST}/answer`, {body: JSON.stringify(body)});

    it.each([
        [{approved: false}, {approved: false}],
        [{approved: true, userId: 2}, {approved: true}],
        [
            {
                answers: [
                    {optionIndexes: [1], other: 'More', secret: 1},
                    {optionIndexes: [], other: ''},
                ],
            },
            {answers: [{optionIndexes: [1], other: 'More'}, {optionIndexes: []}]},
        ],
    ])('passes %o on without anything else', async (body, passedBody) => {
        const response = await sendAnswer(body);

        expect(response.status).toBe(202);
        expect(app.agentCalls.at(-1)!.url).toMatch(/\/requests\/2b0d6a52-3f0e-4c1f-9a51-0b8f6a4f2f11\/answer$/);
        expect(JSON.parse(app.agentCalls.at(-1)!.body)).toEqual(passedBody);
    });

    it.each([
        [{}],
        [null],
        [{approved: 'yes'}],
        [{answers: [], approved: true}],
        [{answers: [{}]}],
        [{answers: [{optionIndexes: ['1']}]}],
        [{answers: [{optionIndexes: [], other: 1}]}],
        [{answers: Array.from({length: 51}, () => ({optionIndexes: []}))}],
    ])('refuses %o', async (body) => {
        await expectRefusal(await sendAnswer(body), 400, 'REQUEST_INVALID');

        expect(app.agentCalls).toHaveLength(0);
    });

    it.each([`${CONVERSATION}/requests`, `${CONVERSATION}/requests/r1/answer`, REQUEST, `${REQUEST}/answer/more`])(
        'does not know the address %s',
        async (path) => {
            await expectRefusal(await send('POST', path, {body: '{"approved":true}'}), 404, 'NOT_FOUND');
        }
    );

    it.each([
        [409, 'APP_CHAT_REQUEST_CLOSED'],
        [409, 'APP_CHAT_REQUEST_FAILED'],
        [400, 'APP_CHAT_REQUEST_INVALID'],
        [403, 'APP_CHAT_REQUEST_NOT_ALLOWED'],
    ])('passes on the refusal %s %s', async (status, code) => {
        startApp(() => errorResponse(status, code));

        await expectRefusal(await sendAnswer({approved: true}), status, code);
    });
});

describe('the routes', () => {
    it.each([
        ['GET', '/support', 'support/chat', 200],
        ['GET', '/a%20b', 'a%20b/chat', 200],
        ['GET', CONVERSATION, `support/conversations/${CONVERSATION_ID}`, 200],
        ['POST', `${CONVERSATION}/messages`, `support/conversations/${CONVERSATION_ID}/messages`, 202],
    ])('pass %s %s on with the token of the person', async (method, path, agentPath, status) => {
        const response = await send(method, path, {...(method === 'POST' && {body: JSON.stringify(MESSAGE)})});

        expect(response.status).toBe(status);
        expect(response.headers.get('cache-control')).toBe('no-store');
        expect(await response.json()).toEqual({fine: true});

        const [call] = app.agentCalls;

        expect(app.agentCalls).toHaveLength(1);
        expect(call!.url).toBe(`https://bc.example/api/app/v1/agents/${agentPath}`);
        expect(call!.method).toBe(method);
        expect(call!.userToken).toBe('access-1');
    });

    it('list the conversations', async () => {
        startApp(() => jsonResponse({body: [{id: CONVERSATION_ID}]}));

        expect(await (await send('GET', '/support/conversations')).json()).toEqual([{id: CONVERSATION_ID}]);
        expect(app.agentCalls[0]!.url).toBe('https://bc.example/api/app/v1/agents/support/conversations');
    });

    it.each([
        ['DELETE', CONVERSATION],
        ['POST', `${CONVERSATION}/stop`],
    ])('answer %s %s with nothing', async (method, path) => {
        startApp(() => new Response(null, {status: 204}));

        const response = await send(method, path);

        expect(response.status).toBe(204);
        expect(await response.text()).toBe('');
        expect(app.agentCalls[0]!.method).toBe(method);
        expect(app.agentCalls[0]!.url).toBe(`https://bc.example/api/app/v1/agents${path}`);
    });

    it('live under another path when the app says so', async () => {
        const options = {...OPTIONS, basePath: '/api/chat/v2'};

        expect((await send('GET', '/v2/support', {options})).status).toBe(200);

        await expectRefusal(await send('GET', '/support', {options}), 404, 'NOT_FOUND');
    });

    it.each([
        ['PUT', '/support', 'GET'],
        ['DELETE', '/support/conversations', 'GET'],
        ['POST', CONVERSATION, 'DELETE, GET'],
        ['GET', `${CONVERSATION}/messages`, 'POST'],
        ['GET', `${CONVERSATION}/stop`, 'POST'],
        ['POST', `${CONVERSATION}/events`, 'GET'],
    ])('do not take %s %s', async (method, path, allow) => {
        const response = await send(method, path);

        expect(response.headers.get('allow')).toBe(allow);

        await expectRefusal(response, 405, 'METHOD_NOT_ALLOWED');

        expect(app.agentCalls).toEqual([]);
    });

    it.each([
        '',
        '/support/other',
        '/support/',
        '/support/conversations/',
        '/support/conversations/1',
        '/support/conversations/%2E%2E%2Fchat',
        `${CONVERSATION}/`,
        `${CONVERSATION}/other`,
        `${CONVERSATION}/constructor`,
        `${CONVERSATION}/events/more`,
        '/%E0%A4%A',
    ])('do not know %j', async (path) => {
        await expectRefusal(await send('GET', path), 404, 'NOT_FOUND');

        expect(app.agentCalls).toEqual([]);
    });
});

describe('who may use the chat', () => {
    it.each<[AppUserAuthMode, number, string]>([
        ['OPTIONAL', 401, 'APP_USER_REQUIRED'],
        ['NONE', 401, 'NO_SIGN_IN'],
    ])('a visitor of an app with the sign-in %s gets %s %s', async (mode, status, code) => {
        startApp(() => jsonResponse({body: {}}), mode);

        await expectRefusal(await send('GET', '/support', {login: null}), status, code);
        await expectRefusal(await sendMessage({login: null}), status, code);
        await expectRefusal(await openEvents({login: null}), status, code);

        expect(app.agentCalls).toEqual([]);
    });

    it('nobody reaches an agent that is not in the list, and a developer reads why', async () => {
        for (const path of ['/other', '/Support', '/..%2Ftables', '/']) {
            await expectRefusal(await send('GET', path), 404, 'APP_AGENT_NOT_FOUND', 'This chat does not exist');
        }

        expect(app.agentCalls).toEqual([]);
        expect(consoleError).toHaveBeenCalledWith(
            'The agent "other" is not in the agents of the chat handler, so a chat was refused.'
        );

        consoleError.mockClear();
        vi.stubEnv('NODE_ENV', 'production');

        await send('GET', '/another');

        expect(consoleError).not.toHaveBeenCalled();
    });

    it.each([
        ['POST', `${CONVERSATION}/messages`, {}],
        ['POST', `${CONVERSATION}/stop`, {'sec-fetch-site': 'cross-site'}],
        ['POST', `${CONVERSATION}/stop`, {origin: 'https://evil.example'}],
        ['DELETE', CONVERSATION, {}],
        ['DELETE', CONVERSATION, {'sec-fetch-site': 'same-site'}],
        ['GET', '/support', {'sec-fetch-site': 'cross-site'}],
        ['GET', `${CONVERSATION}/events`, {origin: 'https://evil.example'}],
    ])('another site cannot send %s %s with %j', async (method, path, headers) => {
        await expectRefusal(await send(method, path, {headers}), 403, 'ORIGIN_NOT_ALLOWED');

        expect(app.agentCalls).toEqual([]);
    });

    it('an app behind a proxy names its address', async () => {
        const headers = {origin: 'https://public.example', 'sec-fetch-site': 'same-origin'};

        await expectRefusal(await sendMessage({headers}), 403, 'ORIGIN_NOT_ALLOWED');

        expect(consoleError).toHaveBeenCalledWith(
            'A chat request was refused because its origin is not the address of this app. Set appUrl in the options of the chat handler to the public URL of the app.'
        );

        const options = {...OPTIONS, appUrl: 'https://public.example'};

        expect((await sendMessage({headers, options})).status).toBe(202);
    });

    it.each([
        [{agents: ['']}],
        [{agents: 'support'}],
        [{agents: [], basePath: '/api/chat/'}],
        [{agents: [], basePath: 'api/chat'}],
        [{agents: [], appUrl: 'crm.example.com'}],
    ])('refuses the options %j', (options) => {
        expect(() => handlers.chatHandler(options as ChatRouteOptionsI)).toThrow(/must be/);
    });
});

describe('a message', () => {
    it('brings its files to ByteChef', async () => {
        const message = {...MESSAGE, fileIds: [FILE_ID]};

        await sendMessage({body: JSON.stringify(message)});

        expect(JSON.parse(app.agentCalls[0]!.body)).toEqual(message);
    });

    it('brings only its id and its text to ByteChef', async () => {
        await sendMessage({body: JSON.stringify({...MESSAGE, userId: 2})});

        expect(JSON.parse(app.agentCalls[0]!.body)).toEqual(MESSAGE);
    });

    it.each([
        ['no JSON', '{'],
        ['null', 'null'],
        ['a list', '[]'],
        ['no text', JSON.stringify({clientMessageId: MESSAGE.clientMessageId})],
        ['a text of another type', JSON.stringify({...MESSAGE, text: 1})],
        ['an id that is no UUID', JSON.stringify({...MESSAGE, clientMessageId: '1'})],
        ['files that are no list', JSON.stringify({...MESSAGE, fileIds: FILE_ID})],
        ['a file id that is no UUID', JSON.stringify({...MESSAGE, fileIds: ['1']})],
        ['too many files', JSON.stringify({...MESSAGE, fileIds: Array(21).fill(FILE_ID)})],
    ])('is refused with %s', async (_, body) => {
        await expectRefusal(await sendMessage({body}), 400, 'REQUEST_INVALID');

        expect(app.agentCalls).toEqual([]);
    });

    it('is refused as another type or when it is too large', async () => {
        const headers = {...SAME_ORIGIN, 'content-type': 'text/plain'};

        await expectRefusal(await sendMessage({headers}), 415, 'UNSUPPORTED_MEDIA_TYPE');
        await expectRefusal(
            await sendMessage({body: JSON.stringify({...MESSAGE, text: 'a'.repeat(65_536)})}),
            413,
            'REQUEST_TOO_LARGE'
        );

        expect(app.agentCalls).toEqual([]);
    });
});

describe('the files of a chat', () => {
    const FILE = {id: FILE_ID, name: 'a.txt', size: 2, type: 'TEXT'};

    const ATTACHMENT = {
        'content-disposition': 'attachment; filename="a.txt"',
        'content-security-policy': 'sandbox',
        'content-type': 'text/html',
        'x-content-type-options': 'nosniff',
        'x-internal': 'yes',
    };

    const upload = ({headers, ...call}: CallI = {}) =>
        send('POST', FILES, {
            body: 'Hi',
            headers: {
                ...SAME_ORIGIN,
                'content-type': 'application/octet-stream',
                'x-bytechef-file-name': 'a%20b.txt',
                ...headers,
            },
            ...call,
        });

    it('are passed on with their name', async () => {
        const bodies: string[] = [];

        startApp(async (_path, _call, init) => {
            bodies.push(await new Response(init?.body).text());

            return jsonResponse({body: FILE, status: 201});
        });

        const response = await upload();

        expect(response.status).toBe(201);
        expect(await response.json()).toEqual(FILE);
        expect(bodies).toEqual(['Hi']);
        expect(app.agentCalls[0]).toMatchObject({
            method: 'POST',
            url: 'https://bc.example/api/app/v1/agents/support/files',
            userToken: 'access-1',
        });
    });

    it.each<[string, CallI, number, string]>([
        ['another type', {headers: {'content-type': 'application/json'}}, 415, 'UNSUPPORTED_MEDIA_TYPE'],
        ['no name', {headers: {'x-bytechef-file-name': ''}}, 400, 'APP_FILE_NAME_INVALID'],
        ['no content', {body: ''}, 400, 'APP_FILE_EMPTY'],
        ['more than the host takes', {options: {...OPTIONS, maxFileSizeBytes: 1}}, 413, 'APP_FILE_TOO_LARGE'],
        ['uploads that are off', {options: {...OPTIONS, maxFileSizeBytes: 0}}, 413, 'APP_FILE_TOO_LARGE'],
        [
            'another origin',
            {headers: {origin: 'https://evil.example', 'sec-fetch-site': 'cross-site'}},
            403,
            'ORIGIN_NOT_ALLOWED',
        ],
        ['no sign-in', {login: null}, 401, 'APP_USER_REQUIRED'],
        ['an agent that is not in the list', {options: {agents: ['sales']}}, 404, 'APP_AGENT_NOT_FOUND'],
    ])('are refused with %s before ByteChef is asked', async (_, call, status, code) => {
        await expectRefusal(await upload(call), status, code);

        expect(app.agentCalls).toEqual([]);
    });

    it('are read up to 10 MB when no limit is known', async () => {
        await expectRefusal(await upload({body: 'a'.repeat(10 * 1024 * 1024 + 1)}), 413, 'APP_FILE_TOO_LARGE');

        expect(app.agentCalls).toEqual([]);
    });

    it.each([
        ['an upload', () => upload()],
        ['a download', () => send('GET', `${FILES}/${FILE_ID}`)],
        ['a deletion', () => send('DELETE', `${FILES}/${FILE_ID}`)],
    ])('say so on %s when this ByteChef takes none', async (_, call) => {
        startApp(() => errorResponse(404, 'INVALID_REQUEST'));

        await expectRefusal(
            await call(),
            404,
            'APP_CHAT_FILES_NOT_SUPPORTED',
            "Files can't be sent with this version of ByteChef."
        );
    });

    it.each([
        ['APP_CHAT_FILE_TYPE_NOT_SUPPORTED', 415],
        ['APP_FILE_NOT_FOUND', 404],
        ['APP_FILE_SPACE_EXCEEDED', 507],
        ['APP_FILE_TOO_LARGE', 413],
    ])('bring the reason %s of ByteChef', async (code, status) => {
        startApp(() => errorResponse(status, code));

        await expectRefusal(await upload(), status, code, 'A message of ByteChef');
    });

    it('take two places of a person, which every end gives back', async () => {
        const ends: ((response: Response) => void)[] = [];

        startApp(() => new Promise((resolve) => ends.push(resolve)));

        const uploads = [upload(), upload()];

        await vi.waitFor(() => expect(ends).toHaveLength(2), WAIT);

        await expectRefusal(await upload(), 429, 'APP_CALL_LIMIT_EXCEEDED');

        ends[0]!(jsonResponse({body: FILE, status: 201}));
        ends[1]!(errorResponse(500, 'APP_FILE_NOT_STORED'));

        expect((await Promise.all(uploads)).map(({status}) => status).sort()).toEqual([201, 502]);

        const nextUploads = [upload(), upload()];

        await vi.waitFor(() => expect(ends).toHaveLength(4), WAIT);

        ends.slice(2).forEach((end) => end(jsonResponse({body: FILE, status: 201})));

        expect((await Promise.all(nextUploads)).map(({status}) => status)).toEqual([201, 201]);
    });

    it('give the places back when the browser leaves', async () => {
        let count = 0;

        startApp((_path, _call, init) => {
            count += 1;

            return new Promise((_resolve, reject) =>
                init!.signal!.addEventListener('abort', () => reject(init!.signal!.reason))
            );
        });

        const browser = new AbortController();

        const uploads = [upload({signal: browser.signal}), upload({signal: browser.signal})];

        await vi.waitFor(() => expect(count).toBe(2), WAIT);

        browser.abort();

        await Promise.allSettled(uploads);

        startApp(() => jsonResponse({body: FILE, status: 201}));

        expect((await Promise.all([upload(), upload()])).map(({status}) => status)).toEqual([201, 201]);
    });

    it('are read four at a time by a person, and every end frees a place', async () => {
        const ends: ((response: Response) => void)[] = [];

        startApp(() => new Promise((resolve) => ends.push(resolve)));

        const read = () => send('GET', `${FILES}/${FILE_ID}`);

        const reads = [read(), read(), read(), read()];

        await vi.waitFor(() => expect(ends).toHaveLength(4), WAIT);

        const fifthRead = read();

        ends[0]!(errorResponse(404, 'APP_FILE_NOT_FOUND'));
        await vi.waitFor(() => expect(ends).toHaveLength(5), WAIT);

        ends.slice(1).forEach((end) => end(new Response('Hi', {headers: ATTACHMENT})));

        const statuses = (await Promise.all([...reads, fifthRead])).map(({status}) => status);

        expect(statuses.sort()).toEqual([200, 200, 200, 200, 404]);
    });

    it('leave their name out of the log when they fail', async () => {
        startApp(() => errorResponse(500, 'APP_FILE_NOT_STORED', 'secret.txt'));

        expect((await upload({headers: {'x-bytechef-file-name': 'secret.txt'}})).status).toBe(502);
        expect(consoleError).toHaveBeenCalled();
        expect(JSON.stringify(consoleError.mock.calls)).not.toContain('secret');
    });

    it('are given out as an attachment that no browser runs', async () => {
        startApp(() => new Response('<script>', {headers: ATTACHMENT}));

        const response = await send('GET', `${FILES}/${FILE_ID}`);

        expect(await response.text()).toBe('<script>');
        expect(Object.fromEntries(response.headers)).toEqual({
            'cache-control': 'no-store',
            'content-disposition': 'attachment; filename="a.txt"',
            'content-security-policy': "default-src 'none'; sandbox",
            'content-type': 'application/octet-stream',
            'cross-origin-resource-policy': 'same-origin',
            'x-content-type-options': 'nosniff',
        });
        expect(app.agentCalls[0]!.url).toBe(`https://bc.example/api/app/v1/agents/support/files/${FILE_ID}`);
    });

    it('are deleted', async () => {
        startApp(() => new Response(null, {status: 204}));

        expect((await send('DELETE', `${FILES}/${FILE_ID}`)).status).toBe(204);
        expect(app.agentCalls[0]).toMatchObject({
            method: 'DELETE',
            url: `https://bc.example/api/app/v1/agents/support/files/${FILE_ID}`,
        });
    });

    it('have a route that renews the token before an upload and asks the agent nothing', async () => {
        const headers = {...SAME_ORIGIN, 'x-bytechef-file-upload': '1'};
        const response = await send('GET', FILES, {expiresIn: 120_000, headers});

        expect(response.status).toBe(204);
        expect(setCookies(response)).toHaveLength(1);
        expect(app.agentCalls).toEqual([]);
    });

    it.each([
        ['GET', `${FILES}/1`, 404],
        ['GET', `${FILES}/${FILE_ID}/more`, 404],
        ['DELETE', FILES, 405],
        ['POST', `${FILES}/${FILE_ID}`, 405],
    ])('have no route for %s %s', async (method, path, status) => {
        expect((await send(method, path)).status).toBe(status);
        expect(app.agentCalls).toEqual([]);
    });

    it.each<[string, ChatRouteOptionsI, string | undefined, number, number, number?]>([
        ['of ByteChef', OPTIONS, undefined, 5_000_000, 1000],
        ['of the app', {...OPTIONS, maxFileSizeBytes: 500}, undefined, 500, 500],
        ['of Vercel', OPTIONS, '1', 4 * 1024 * 1024, 1000],
        [
            'the handler reads',
            {...OPTIONS, maxFileSizeBytes: 50_000_000},
            undefined,
            10 * 1024 * 1024,
            1000,
            20_000_000,
        ],
    ])(
        'have the lowest limits, here those %s',
        async (_, options, vercel, picture, text, maxPictureSizeBytes = 5_000_000) => {
            vi.stubEnv('VERCEL', vercel);

            const files = {maxCount: 5, maxPictureSizeBytes, maxTextSizeBytes: 1000};

            startApp(() => jsonResponse({body: {agentLabel: 'Support', files}}));

            const response = await send('GET', '/support', {options});

            expect(await response.json()).toEqual({
                agentLabel: 'Support',
                files: {maxCount: 5, maxPictureSizeBytes: picture, maxTextSizeBytes: text},
            });
        }
    );

    it('need a limit that is a size', () => {
        expect(() => handlers.chatHandler({...OPTIONS, maxFileSizeBytes: -1})).toThrow('maxFileSizeBytes');
    });
});

describe('an error of ByteChef', () => {
    it.each([
        [404, 'APP_AGENT_NOT_FOUND'],
        [409, 'APP_AGENT_UNAVAILABLE'],
        [409, 'APP_CHAT_ANSWER_RUNNING'],
        [429, 'APP_CHAT_DAILY_LIMIT_REACHED'],
        [400, 'APP_CHAT_MESSAGE_INVALID'],
        [404, 'APP_CONVERSATION_NOT_FOUND'],
    ])('%s %s reaches the person', async (status, code) => {
        startApp(() => errorResponse(status, code));

        await expectRefusal(await sendMessage(), status, code, 'A message of ByteChef');
        await expectRefusal(await openEvents(), status, code, 'A message of ByteChef');

        expect(consoleError).not.toHaveBeenCalled();
    });

    it('about too many calls says when to try again', async () => {
        startApp(() => errorResponse(429, 'APP_CALL_LIMIT_EXCEEDED', 'Too many', {'retry-after': '17'}));

        const response = await sendMessage();

        expect(response.headers.get('retry-after')).toBe('17');

        await expectRefusal(response, 429, 'APP_CALL_LIMIT_EXCEEDED');
    });

    it.each(['APP_DISABLED', 'APP_USER_FORBIDDEN'])('%s says that there is no access', async (code) => {
        startApp(() => errorResponse(403, code));

        await expectRefusal(await openEvents(), 403, code, 'You do not have access to this app.');
    });

    it.each(['APP_USER_REQUIRED', 'APP_USER_TOKEN_INVALID'])('%s asks for the sign-in', async (code) => {
        startApp(() => errorResponse(401, code));

        await expectRefusal(await openEvents(), 401, code, 'You are not signed in. Sign in, then try again.');
    });

    it.each([
        ['another code', () => errorResponse(400, 'APP_CALL_INVALID', 'secret-detail'), 'APP_CALL_INVALID'],
        ['a refused key', () => errorResponse(401, 'UNAUTHORIZED', 'secret-detail'), 'UNAUTHORIZED'],
        ['no JSON', () => new Response('secret-detail', {status: 503}), 'HTTP_ERROR'],
        [
            'no answer',
            () => {
                throw new Error('secret-detail');
            },
            'NETWORK_ERROR',
        ],
    ])('stays on the server when it is %s', async (_, answer, name) => {
        startApp(answer);

        await expectRefusal(
            await sendMessage(),
            502,
            'CHAT_SERVICE_FAILED',
            "The chat can't be reached right now. Please try again later."
        );

        expect(consoleError.mock.calls).toEqual([[`A chat request failed: ${name}`]]);
    });
});

describe('the events', () => {
    it('are passed on with headers of the app only, also with a new session cookie', async () => {
        startApp(() => eventStream());

        for (const expiresIn of [300_000, 1000]) {
            const response = await openEvents({expiresIn});

            expect(response.status).toBe(200);
            expect(response.headers.get('cache-control')).toBe('no-store, no-transform');
            expect(response.headers.get('content-type')).toBe('text/event-stream');
            expect(response.headers.get('x-accel-buffering')).toBe('no');
            expect(response.headers.get('x-internal')).toBeNull();
            expect(setCookies(response).some((cookie) => cookie.startsWith('JSESSIONID'))).toBe(false);
            expect(setCookies(response)).toHaveLength(expiresIn === 1000 ? 1 : 0);

            const reader = response.body!.getReader();
            const {value} = await reader.read();

            expect(new TextDecoder().decode(value)).toBe('event:working\ndata:{}\n\n');

            await reader.cancel();
        }
    });

    it('end at ByteChef when the browser stops reading or leaves', async () => {
        const cancel = vi.fn();

        startApp(() => eventStream(cancel));

        const cancelled = await openEvents();

        await cancelled.body!.cancel();

        expect(cancel).toHaveBeenCalledTimes(1);

        const abortController = new AbortController();
        const left = await openEvents({signal: abortController.signal});

        abortController.abort();

        await vi.waitFor(() => expect(cancel).toHaveBeenCalledTimes(2), WAIT);

        expect(await left.text()).toBe('');
    });

    it('close without an error when the connection to ByteChef breaks off', async () => {
        startApp(() => {
            let pulls = 0;

            const body = new ReadableStream<Uint8Array>(
                {
                    pull(controller) {
                        if (pulls++ === 0) {
                            controller.enqueue(new TextEncoder().encode('event:working\n\n'));
                        } else {
                            controller.error(new Error('terminated'));
                        }
                    },
                },
                {highWaterMark: 0}
            );

            return new Response(body, {headers: {'content-type': 'text/event-stream'}});
        });

        const response = await openEvents();

        expect(await response.text()).toBe('event:working\n\n');
    });

    it('are open five times for a person, and every end frees a place', async () => {
        let isRefused = false;

        startApp(() => (isRefused ? errorResponse(404, 'APP_CONVERSATION_NOT_FOUND') : eventStream()));

        const abortController = new AbortController();
        const responses: Response[] = [];

        for (let index = 0; index < 5; index++) {
            responses.push(await openEvents({...(index === 0 && {signal: abortController.signal})}));
        }

        const refused = await openEvents();

        expect(refused.headers.get('retry-after')).toBe('2');

        await expectRefusal(refused, 429, 'APP_CALL_LIMIT_EXCEEDED');

        expect((await openEvents({login: 'bob'})).status).toBe(200);

        abortController.abort();

        expect((await openEvents()).status).toBe(200);
        expect((await openEvents()).status).toBe(429);

        await responses[1]!.body!.cancel();

        isRefused = true;

        expect((await openEvents()).status).toBe(404);

        isRefused = false;

        expect((await openEvents()).status).toBe(200);
        expect((await openEvents()).status).toBe(429);
    });
});
