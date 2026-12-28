import type {AppContext, AppCurrentUser, AppUserAuthMode} from '../core/types';
import {createSessionStore, type SessionStoreI} from '../tanstack/session';
import {jsonResponse} from './mockFetch';

export const SESSION_SECRET = 'a-session-secret-of-forty-characters-xx';

export const TOKEN_ENDPOINT = 'https://bc.example/oauth2/token';

export function appContext(userAuthMode: AppUserAuthMode = 'REQUIRED'): AppContext {
    return {
        appId: 1,
        appInstanceId: 2,
        appInstanceName: 'Production',
        appName: 'CRM',
        authorizationEndpoint: 'https://bc.example/oauth2/authorize',
        clientId: 'app-1',
        configuration: {},
        environment: 'PRODUCTION',
        issuer: 'https://bc.example',
        tokenEndpoint: TOKEN_ENDPOINT,
        userAuthMode,
    };
}

export function user(login: string, id = 1): AppCurrentUser {
    return {email: `${login}@example.com`, firstName: login, id, lastName: null, login, scopes: ['APP_USE']};
}

export interface RecordedCallI {
    body: string;
    method: string;
    url: string;
    userToken: string | null;
}

export interface FakeBytechefI {
    calls: RecordedCallI[];
    fetch: typeof fetch;
    tokenCalls(): RecordedCallI[];
}

export interface FakeBytechefOptionsI {
    answer?: (request: RecordedCallI, init?: RequestInit) => Promise<Response | undefined> | Response | undefined;
    maxFileSizeBytes?: number;
    mode?: AppUserAuthMode;
    noClient?: boolean;
    token?: (form: URLSearchParams) => Response | Promise<Response>;
    users?: Record<string, AppCurrentUser | Response>;
}

export function fakeBytechef(options: FakeBytechefOptionsI = {}): FakeBytechefI {
    const calls: RecordedCallI[] = [];
    const endedTokens = new Set<string>();

    const endOtherTokens = async (response: Response) => {
        const {access_token: accessToken} = (await response.json()) as {access_token: string};
        const owner = options.users?.[accessToken];

        endedTokens.delete(accessToken);

        for (const [otherToken, otherOwner] of Object.entries(options.users ?? {})) {
            if (
                otherToken !== accessToken &&
                owner !== undefined &&
                !(owner instanceof Response) &&
                !(otherOwner instanceof Response) &&
                otherOwner.id === owner.id
            ) {
                endedTokens.add(otherToken);
            }
        }
    };

    const fetchFake = async (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
        const url = String(input);
        const headers = new Headers(init?.headers);
        const body = typeof init?.body === 'string' ? init.body : '';
        const userToken = headers.get('x-bytechef-user-token');

        const call = {body, method: init?.method ?? 'GET', url, userToken};

        calls.push(call);

        if (userToken !== null && endedTokens.has(userToken)) {
            return jsonResponse({body: {code: 'APP_USER_TOKEN_INVALID', message: 'invalid'}, status: 401});
        }

        const answered = await options.answer?.(call, init);

        if (answered !== undefined) {
            return answered;
        }

        if (url.endsWith('/api/app/v1/context')) {
            const context = {...appContext(options.mode), maxFileSizeBytes: options.maxFileSizeBytes};

            return jsonResponse({body: options.noClient ? {...context, clientId: null} : context});
        }

        if (url.endsWith('/api/app/v1/me')) {
            const found = userToken === null ? undefined : options.users?.[userToken];

            if (found instanceof Response) {
                return found.clone();
            }

            return found
                ? jsonResponse({body: found})
                : jsonResponse({body: {code: 'APP_USER_TOKEN_INVALID', message: 'invalid'}, status: 401});
        }

        if (url === TOKEN_ENDPOINT) {
            const response = options.token
                ? await options.token(new URLSearchParams(body))
                : jsonResponse({body: {error: 'invalid_grant'}, status: 400});

            if (response.ok) {
                await endOtherTokens(response.clone());
            }

            return response;
        }

        return jsonResponse({body: []});
    };

    return {
        calls,
        fetch: fetchFake as typeof fetch,
        tokenCalls: () => calls.filter((call) => call.url === TOKEN_ENDPOINT),
    };
}

export function tokenResponse(accessToken: string, refreshToken: string, expiresIn = 300): Response {
    return jsonResponse({
        body: {access_token: accessToken, expires_in: expiresIn, refresh_token: refreshToken, token_type: 'Bearer'},
    });
}

const REUSE_GRACE_MS = 10_000;

export function rotatingTokens(): (form: URLSearchParams) => Response {
    let current = 1;
    let rotatedAt = 0;

    return (form) => {
        const refreshToken = form.get('refresh_token');

        if (refreshToken === `refresh-${current}`) {
            current += 1;
            rotatedAt = Date.now();
        } else if (refreshToken !== `refresh-${current - 1}` || Date.now() - rotatedAt > REUSE_GRACE_MS) {
            return jsonResponse({body: {error: 'invalid_grant'}, status: 400});
        }

        return tokenResponse(`access-${current}`, `refresh-${current}`);
    };
}

export function testSessionStore(): SessionStoreI {
    return createSessionStore({sessionSecret: SESSION_SECRET});
}

export function cookiePair(setCookie: string): string {
    return setCookie.split(';')[0]!;
}

export async function sessionCookieHeader(
    accessToken: string,
    refreshToken: string | null,
    accessTokenExpiresAt: number | null
): Promise<string> {
    const setCookie = await testSessionStore().sessionCookie(new Request('https://crm.example.com/'), {
        accessToken,
        expiresAt: accessTokenExpiresAt,
        refreshToken,
        scope: null,
        tokenType: 'Bearer',
    });

    return cookiePair(setCookie);
}

export function setCookies(response: Response): string[] {
    return response.headers.getSetCookie();
}

export function findSetCookie(response: Response, name: string): string | undefined {
    return setCookies(response).find((cookie) => cookie.startsWith(`${name}=`));
}
