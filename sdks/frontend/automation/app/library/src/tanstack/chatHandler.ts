import {
    CHAT_BUSY_MESSAGE,
    CHAT_FILES_NOT_SUPPORTED_MESSAGE,
    CHAT_SERVICE_FAILED_MESSAGE,
    CHAT_SIGN_IN_MESSAGE,
    NO_CHAT_SIGN_IN_MESSAGE,
} from '../chat/chatRefusals';
import type {AgentsApi} from '../core/agents';
import {BytechefAppError, isSignInRequired} from '../core/errors';
import type {AgentChat, AgentMessageInput, AgentRequestDecision} from '../core/types';
import {NO_ACCESS_MESSAGE} from '../files/fileTexts';
import type {BytechefAuthContextI} from './authMiddleware';
import {getErrorName} from './errorName';
import {createFilePlaces} from './filePlaces';
import {
    BUSY_RETRY_SECONDS,
    DEFAULT_MAX_FILE_SIZE_BYTES,
    getHostMaxFileSizeBytes,
    giveOutFile,
    passOnUpload,
    requireValidMaxFileSize,
} from './fileTransfers';
import {readRequestBody, RequestBodyError} from './requestBody';
import {
    createOriginCheck,
    giveHint,
    jsonResponse,
    NO_STORE_HEADERS,
    requireContentType,
    requireValidAppUrl,
    RouteRefusal,
    toHintName,
} from './routeRefusal';

export interface ChatRouteOptionsI {
    /** The keys of the agents the signed-in people of the app may talk to. Every other agent answers 404. */
    agents: readonly string[];
    /**
     * The app's public origin, the same as in `bytechefRequestMiddleware`. Set both behind a proxy that changes the host, or
     * every message is refused.
     */
    appUrl?: string;
    /** The path of the route, the same as in `useAgentChat`. Defaults to `/api/chat`. */
    basePath?: string;
    /** The largest file the host of the app takes. ByteChef's limits apply too. Defaults to 4 MB on Vercel. */
    maxFileSizeBytes?: number;
}

export interface ChatRouteContextI {
    context: BytechefAuthContextI;
    request: Request;
}

export type ChatRouteHandler = (routeContext: ChatRouteContextI) => Promise<Response>;

interface ChatCallI {
    agentKey: string;
    agents: AgentsApi;
    conversationId: string;
    fileId: string;
    maxFileSizeBytes: number;
    personId: number;
    request: Request;
    requestId: string;
}

type AnswerChatCallType = (call: ChatCallI) => Promise<Response>;

type ChatRouteType = Partial<Record<string, AnswerChatCallType>>;

interface ChatPlaceI {
    agentKey: string;
    conversationId?: string;
    fileId?: string;
    requestId?: string;
    route: ChatRouteType;
}

export const DEFAULT_CHAT_BASE_PATH = '/api/chat';

const BASE_PATH = /^(\/[\w.~-]+)+$/;

const EVENT_HEADERS = {
    'cache-control': 'no-store, no-transform',
    'content-type': 'text/event-stream',
    'x-accel-buffering': 'no',
    'x-content-type-options': 'nosniff',
};

const FORBIDDEN_CODES: readonly string[] = ['APP_DISABLED', 'APP_USER_FORBIDDEN'];

const MAX_FILE_IDS = 20;

const MAX_ANSWERS = 50;

const MAX_MESSAGE_BYTES = 65_536;

const PASSED_CODES: readonly string[] = [
    'APP_AGENT_NOT_FOUND',
    'APP_AGENT_UNAVAILABLE',
    'APP_CALL_LIMIT_EXCEEDED',
    'APP_CHAT_ANSWER_RUNNING',
    'APP_CHAT_DAILY_LIMIT_REACHED',
    'APP_CHAT_FILE_TYPE_NOT_SUPPORTED',
    'APP_CHAT_MESSAGE_INVALID',
    'APP_CHAT_REQUEST_CLOSED',
    'APP_CHAT_REQUEST_FAILED',
    'APP_CHAT_REQUEST_INVALID',
    'APP_CHAT_REQUEST_NOT_ALLOWED',
    'APP_CONVERSATION_NOT_FOUND',
    'APP_FILE_EMPTY',
    'APP_FILE_NAME_INVALID',
    'APP_FILE_NOT_FOUND',
    'APP_FILE_NOT_RECEIVED',
    'APP_FILE_SPACE_EXCEEDED',
    'APP_FILE_TOO_LARGE',
];

const UUID = /^[\da-f]{8}(-[\da-f]{4}){3}-[\da-f]{12}$/i;

const eventPlaces = createFilePlaces({all: 200, person: 5, visitors: 0});

const requireOwnOrigin = createOriginCheck({
    handlerName: 'chat handler',
    refusalMessage: 'The chat can be used from the app itself only.',
    requestName: 'chat request',
});

const CHAT_ROUTE: ChatRouteType = {
    GET: async ({agentKey, agents, maxFileSizeBytes, request: {signal}}) => {
        const chat = await agents.getChat(agentKey, {signal});

        return jsonResponse(lowerFileLimits(chat, maxFileSizeBytes), 200);
    },
};

const CONVERSATIONS_ROUTE: ChatRouteType = {
    GET: async ({agentKey, agents, request: {signal}}) =>
        jsonResponse(await agents.listConversations(agentKey, {signal}), 200),
};

const CONVERSATION_ROUTE: ChatRouteType = {
    DELETE: async ({agentKey, agents, conversationId, request: {signal}}) => {
        await agents.deleteConversation(agentKey, conversationId, {signal});

        return emptyResponse();
    },
    GET: async ({agentKey, agents, conversationId, request: {signal}}) =>
        jsonResponse(await agents.getConversation(agentKey, conversationId, {signal}), 200),
};

const FILES_ROUTE: ChatRouteType = {
    GET: () => Promise.resolve(emptyResponse()),
    POST: async ({agentKey, agents, maxFileSizeBytes, personId, request}) =>
        await passOnUpload(
            {
                maxFileSizeBytes: getReadableSize(maxFileSizeBytes),
                personId,
                request,
                requestText: 'chat upload',
            },
            async (file, name) => await callFiles(agents.uploadFile(agentKey, file, {name, signal: request.signal}))
        ),
};

const FILE_ROUTE: ChatRouteType = {
    DELETE: async ({agentKey, agents, fileId, request: {signal}}) => {
        await callFiles(agents.deleteFile(agentKey, fileId, {signal}));

        return emptyResponse();
    },
    GET: async ({agentKey, agents, fileId, personId, request}) =>
        await giveOutFile({personId, request}, async (signal) => {
            const file = await callFiles(agents.getFile(agentKey, fileId, {signal}));

            return {
                bytes: new Uint8Array(await file.arrayBuffer()),
                contentDisposition: file.headers.get('content-disposition'),
            };
        }),
};

const REQUEST_ROUTE: ChatRouteType = {
    POST: async ({agentKey, agents, conversationId, request, requestId}) => {
        const decision = await readDecision(request);

        return jsonResponse(
            await agents.answerRequest(agentKey, conversationId, requestId, decision, {signal: request.signal}),
            202
        );
    },
};

const CONVERSATION_ACTION_ROUTES: ReadonlyMap<string, ChatRouteType> = new Map([
    ['events', {GET: answerWithEvents}],
    [
        'messages',
        {
            POST: async ({agentKey, agents, conversationId, request}: ChatCallI) => {
                const message = await readMessage(request);

                return jsonResponse(
                    await agents.sendMessage(agentKey, conversationId, message, {signal: request.signal}),
                    202
                );
            },
        },
    ],
    [
        'stop',
        {
            POST: async ({agentKey, agents, conversationId, request: {signal}}: ChatCallI) => {
                await agents.stopAnswer(agentKey, conversationId, {signal});

                return emptyResponse();
            },
        },
    ],
]);

async function answerWithEvents({
    agentKey,
    agents,
    conversationId,
    personId,
    request: {signal},
}: ChatCallI): Promise<Response> {
    const free = eventPlaces.take(personId);

    if (free === undefined) {
        throw new RouteRefusal(429, 'APP_CALL_LIMIT_EXCEEDED', CHAT_BUSY_MESSAGE, BUSY_RETRY_SECONDS);
    }

    try {
        const events = await agents.openEvents(agentKey, conversationId, {signal});

        return new Response(passOnEvents(events, free, signal), {headers: EVENT_HEADERS});
    } catch (error) {
        free();

        throw error;
    }
}

function passOnEvents(
    events: ReadableStream<Uint8Array>,
    free: () => void,
    signal: AbortSignal
): ReadableStream<Uint8Array> {
    const reader = events.getReader();

    const finish = () => {
        signal.removeEventListener('abort', leave);
        free();
    };

    const leave = () => {
        finish();
        reader.cancel().catch(() => undefined);
    };

    signal.addEventListener('abort', leave, {once: true});

    if (signal.aborted) {
        leave();
    }

    return new ReadableStream<Uint8Array>(
        {
            cancel: leave,
            async pull(controller) {
                const piece = await reader.read().catch(() => undefined);

                if (piece === undefined || piece.done) {
                    finish();
                    controller.close();
                } else {
                    controller.enqueue(piece.value);
                }
            },
        },
        {highWaterMark: 0}
    );
}

function lowerFileLimits(chat: AgentChat, maxFileSizeBytes: number): AgentChat {
    const {files} = chat as Partial<AgentChat>;

    const readableSize = getReadableSize(maxFileSizeBytes);

    return files === undefined
        ? chat
        : {
              ...chat,
              files: {
                  ...files,
                  maxPictureSizeBytes: Math.min(files.maxPictureSizeBytes, readableSize),
                  maxTextSizeBytes: Math.min(files.maxTextSizeBytes, readableSize),
              },
          };
}

function getReadableSize(maxFileSizeBytes: number): number {
    return Math.min(maxFileSizeBytes, DEFAULT_MAX_FILE_SIZE_BYTES);
}

async function callFiles<ValueType>(call: Promise<ValueType>): Promise<ValueType> {
    try {
        return await call;
    } catch (error) {
        throw isUnknownPath(error)
            ? new RouteRefusal(404, 'APP_CHAT_FILES_NOT_SUPPORTED', CHAT_FILES_NOT_SUPPORTED_MESSAGE)
            : error;
    }
}

function isUnknownPath(error: unknown): boolean {
    return error instanceof BytechefAppError && error.status === 404 && error.code === 'INVALID_REQUEST';
}

function emptyResponse(): Response {
    return new Response(null, {headers: NO_STORE_HEADERS, status: 204});
}

function notFound(): RouteRefusal {
    return new RouteRefusal(404, 'NOT_FOUND', 'This address does not exist');
}

function requireValidOptions({
    agents,
    appUrl,
    basePath = DEFAULT_CHAT_BASE_PATH,
    maxFileSizeBytes,
}: ChatRouteOptionsI): void {
    requireValidAppUrl(appUrl);
    requireValidMaxFileSize(maxFileSizeBytes);

    if (!BASE_PATH.test(basePath)) {
        throw new Error('basePath must be a path such as /api/chat, without a slash at its end');
    }

    if (!Array.isArray(agents) || agents.some((agentKey) => typeof agentKey !== 'string' || agentKey === '')) {
        throw new Error("agents must be a list of agent keys such as ['support']");
    }
}

function toSegments(request: Request, basePath: string): string[] {
    const {pathname} = new URL(request.url);

    if (!pathname.startsWith(`${basePath}/`)) {
        throw notFound();
    }

    const path = pathname.slice(basePath.length + 1);

    try {
        return path.split('/').map(decodeURIComponent);
    } catch {
        throw notFound();
    }
}

function findPlace(request: Request, basePath: string): ChatPlaceI {
    const [agentKey = '', collection, conversationId, action, ...otherSegments] = toSegments(request, basePath);

    if (collection === undefined) {
        return {agentKey, route: CHAT_ROUTE};
    }

    if (collection === 'files') {
        return findFilePlace(agentKey, conversationId, action);
    }

    if (collection === 'conversations' && action === 'requests') {
        return findRequestPlace(agentKey, conversationId, otherSegments);
    }

    if (collection !== 'conversations' || otherSegments.length > 0) {
        throw notFound();
    }

    if (conversationId === undefined) {
        return {agentKey, route: CONVERSATIONS_ROUTE};
    }

    const route = action === undefined ? CONVERSATION_ROUTE : CONVERSATION_ACTION_ROUTES.get(action);

    if (route === undefined || !UUID.test(conversationId)) {
        throw notFound();
    }

    return {agentKey, conversationId, route};
}

function findFilePlace(agentKey: string, fileId: string | undefined, action: string | undefined): ChatPlaceI {
    if (fileId === undefined) {
        return {agentKey, route: FILES_ROUTE};
    }

    if (action !== undefined || !UUID.test(fileId)) {
        throw notFound();
    }

    return {agentKey, fileId, route: FILE_ROUTE};
}

function findRequestPlace(agentKey: string, conversationId: string | undefined, segments: string[]): ChatPlaceI {
    const [requestId = '', action, ...otherSegments] = segments;

    if (
        conversationId === undefined ||
        !UUID.test(conversationId) ||
        !UUID.test(requestId) ||
        action !== 'answer' ||
        otherSegments.length > 0
    ) {
        throw notFound();
    }

    return {agentKey, conversationId, requestId, route: REQUEST_ROUTE};
}

function requireListedAgent(agentKey: string, agents: readonly string[]): void {
    if (agents.includes(agentKey)) {
        return;
    }

    giveHint(`The agent ${toHintName(agentKey)} is not in the agents of the chat handler, so a chat was refused.`);

    throw new RouteRefusal(404, 'APP_AGENT_NOT_FOUND', 'This chat does not exist');
}

async function requirePersonId({bytechef, user}: BytechefAuthContextI): Promise<number> {
    if (user !== undefined) {
        return user.id;
    }

    const {userAuthMode} = await bytechef.context.get();

    throw userAuthMode === 'NONE'
        ? new RouteRefusal(401, 'NO_SIGN_IN', NO_CHAT_SIGN_IN_MESSAGE)
        : new RouteRefusal(401, 'APP_USER_REQUIRED', CHAT_SIGN_IN_MESSAGE);
}

async function readJson(request: Request): Promise<unknown> {
    requireContentType(request, 'application/json');

    let body: string;

    try {
        const bytes = await readRequestBody(request, MAX_MESSAGE_BYTES);

        body = await bytes.text();
    } catch (error) {
        throw error instanceof RequestBodyError && error.failure === 'TOO_LARGE'
            ? new RouteRefusal(413, 'REQUEST_TOO_LARGE', 'The message is too large')
            : new RouteRefusal(408, 'REQUEST_NOT_RECEIVED', 'The message was not received completely');
    }

    try {
        return JSON.parse(body);
    } catch {
        return undefined;
    }
}

async function readDecision(request: Request): Promise<AgentRequestDecision> {
    const {answers, approved} = ((await readJson(request)) ?? {}) as Record<string, unknown>;

    if (typeof approved === 'boolean' && answers === undefined) {
        return {approved};
    }

    if (approved === undefined && Array.isArray(answers) && answers.length <= MAX_ANSWERS && answers.every(isAnswer)) {
        return {answers: answers.map(({optionIndexes, other}) => ({optionIndexes, ...(other && {other})}))};
    }

    throw new RouteRefusal(400, 'REQUEST_INVALID', 'The body needs either approved or answers');
}

function isAnswer(value: unknown): value is {optionIndexes: number[]; other?: string} {
    const {optionIndexes, other} = (value ?? {}) as Record<string, unknown>;

    return (
        Array.isArray(optionIndexes) &&
        optionIndexes.every((optionIndex) => Number.isInteger(optionIndex)) &&
        (other === undefined || typeof other === 'string')
    );
}

async function readMessage(request: Request): Promise<AgentMessageInput> {
    const message = await readJson(request);

    const {clientMessageId, fileIds = [], text} = (message ?? {}) as Record<string, unknown>;

    if (typeof clientMessageId !== 'string' || !UUID.test(clientMessageId) || typeof text !== 'string') {
        throw new RouteRefusal(
            400,
            'REQUEST_INVALID',
            'The message needs a clientMessageId, which is a UUID, and a text'
        );
    }

    if (!isFileIds(fileIds)) {
        throw new RouteRefusal(400, 'REQUEST_INVALID', 'The fileIds of a message must be a list of UUIDs');
    }

    return {clientMessageId, fileIds, text};
}

function isFileIds(value: unknown): value is string[] {
    return (
        Array.isArray(value) &&
        value.length <= MAX_FILE_IDS &&
        value.every((fileId) => typeof fileId === 'string' && UUID.test(fileId))
    );
}

function toRefusal(error: unknown, request: Request): RouteRefusal {
    if (error instanceof RouteRefusal) {
        return error;
    }

    if (error instanceof BytechefAppError) {
        const {code, message, retryAfterSeconds, status} = error;

        if (isSignInRequired(error)) {
            return new RouteRefusal(401, code, CHAT_SIGN_IN_MESSAGE);
        }

        if (FORBIDDEN_CODES.includes(code)) {
            return new RouteRefusal(403, code, NO_ACCESS_MESSAGE);
        }

        if (PASSED_CODES.includes(code) && status !== undefined && status >= 400) {
            return new RouteRefusal(
                status,
                code,
                message,
                retryAfterSeconds ?? (status === 429 ? BUSY_RETRY_SECONDS : undefined)
            );
        }
    }

    if (!request.signal.aborted) {
        console.error(`A chat request failed: ${getErrorName(error)}`);
    }

    return new RouteRefusal(502, 'CHAT_SERVICE_FAILED', CHAT_SERVICE_FAILED_MESSAGE);
}

/**
 * The routes of the chat with the agents of the app, for `useAgentChat`. Register it once for `GET`, `POST` and `DELETE` on the
 * splat route `/api/chat/$`, whose requests `bytechefAuthMiddleware` signs in. The app key and the token of the person stay on
 * the server; a conversation is only for the person who started it.
 */
export function chatHandler(options: ChatRouteOptionsI): ChatRouteHandler {
    requireValidOptions(options);

    const {agents: listedAgents, appUrl, basePath = DEFAULT_CHAT_BASE_PATH} = options;

    return async ({context, request}) => {
        try {
            requireOwnOrigin(request, appUrl);

            const {agentKey, conversationId = '', fileId = '', requestId = '', route} = findPlace(request, basePath);
            const answer = Object.hasOwn(route, request.method) ? route[request.method] : undefined;

            if (answer === undefined) {
                const response = jsonResponse(
                    {code: 'METHOD_NOT_ALLOWED', message: 'This address does not take this method'},
                    405
                );

                response.headers.set('allow', Object.keys(route).join(', '));

                return response;
            }

            requireListedAgent(agentKey, listedAgents);

            const personId = await requirePersonId(context);
            const {agents} = context.bytechef;

            return await answer({
                agentKey,
                agents,
                conversationId,
                fileId,
                maxFileSizeBytes: getHostMaxFileSizeBytes(options.maxFileSizeBytes),
                personId,
                request,
                requestId,
            });
        } catch (error) {
            const {code, message, retryAfterSeconds, status} = toRefusal(error, request);

            return jsonResponse({code, message}, status, retryAfterSeconds);
        }
    };
}
