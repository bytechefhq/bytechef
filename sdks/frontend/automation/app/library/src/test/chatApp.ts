import type {AppUserAuthMode} from '../core/types';
import type {BytechefAuthContextI} from '../tanstack/authMiddleware';
import type * as AuthMiddleware from '../tanstack/authMiddleware';
import type {ChatRouteHandler} from '../tanstack/chatHandler';
import {fakeBytechef, type FakeBytechefI, type RecordedCallI, SESSION_SECRET, user} from './authServer';
import {jsonResponse} from './mockFetch';

export const APP = 'https://crm.example.com';

export const CONVERSATION_ID = '6f1c0a52-3f0e-4c1f-9a51-0b8f6a4f2f10';

export type AnswerAgentCallType = (
    path: string,
    call: RecordedCallI,
    init?: RequestInit
) => Promise<Response> | Response;

export interface ChatAppOptionsI {
    answer: AnswerAgentCallType;
    middlewares: typeof AuthMiddleware;
    mode?: AppUserAuthMode;
    token?: (form: URLSearchParams) => Promise<Response> | Response;
}

export interface ChatAppI {
    agentCalls: RecordedCallI[];
    bytechef: FakeBytechefI;
    forbid: () => void;
    send: (handler: ChatRouteHandler, request: Request) => Promise<Response>;
}

export function errorResponse(
    status: number,
    code: string,
    message = 'A message of ByteChef',
    headers?: Record<string, string>
): Response {
    return jsonResponse({body: {code, message}, headers, status});
}

export function createChatApp({answer, middlewares, mode = 'OPTIONAL', token}: ChatAppOptionsI): ChatAppI {
    const agentCalls: RecordedCallI[] = [];

    const users: Record<string, ReturnType<typeof user> | Response> = {
        'access-1': user('ada'),
        'access-2': user('ada'),
        'access-3': user('ada'),
        bob: user('bob', 2),
    };

    const bytechef = fakeBytechef({
        answer: (call, init) => {
            const [, path] = call.url.split('/api/app/v1/agents/');

            if (path === undefined) {
                return undefined;
            }

            agentCalls.push(call);

            return answer(path, call, init);
        },
        mode,
        token,
        users,
    });

    const middleware = middlewares.bytechefAuthMiddleware({
        appKey: 'secret-app-key',
        fetch: bytechef.fetch,
        sessionSecret: SESSION_SECRET,
        url: 'https://bc.example',
    });

    return {
        agentCalls,
        bytechef,
        forbid: () => {
            for (const login of ['access-1', 'access-2', 'access-3']) {
                users[login] = errorResponse(403, 'APP_USER_FORBIDDEN');
            }
        },
        send: async (handler, request) => {
            const next = async ({context}: {context: BytechefAuthContextI}) => ({
                response: await handler({context, request}),
            });

            const {pathname} = new URL(request.url);

            const result = (await middleware.options.server!({
                context: {},
                handlerType: 'router',
                next,
                pathname,
                request,
            } as never)) as unknown as Response | {response: Response};

            return result instanceof Response ? result : result.response;
        },
    };
}
