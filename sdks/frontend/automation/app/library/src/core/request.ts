import {joinUrl, type ResolvedConfig} from './config';
import {BytechefAppError} from './errors';

export const API_PREFIX = '/api/app/v1';

export const USER_TOKEN_HEADER = 'x-bytechef-user-token';

interface RequestBaseOptions {
    headers?: Record<string, string>;
    method: 'DELETE' | 'GET' | 'PATCH' | 'POST' | 'PUT';
    minTimeoutMs?: number;
    path: string;
    query?: Record<string, string | string[]>;
    /**
     * Resolves with the answer's `data`, `headers` and `status` whatever the status, instead of throwing on a non-2xx.
     * A body that is not JSON is returned as text. Timeouts and transport failures still throw.
     */
    rawResponse?: boolean;
    /**
     * `stream` resolves as soon as the headers are here, with the open body as `data`. The time limit ends there; after that
     * only `signal` ends the body.
     */
    response?: 'bytes' | 'stream';
    signal?: AbortSignal;
}

export type RequestOptions = RequestBaseOptions & ({body?: unknown; bytes?: never} | {body?: never; bytes: Blob});

export interface RequestResult<T> {
    data: T;
    headers?: Record<string, string>;
    status: number;
}

export interface Requester {
    <T>(options: RequestOptions): Promise<RequestResult<T>>;
}

const REDIRECT_STATUSES: readonly number[] = [301, 302, 303, 307, 308];

const MAX_CAUSES = 10;

const ERROR_CODE = /^[A-Z][A-Z_]{1,63}$/;

const REDIRECT_HELP =
    'correct the ByteChef address in BYTECHEF_URL or the url option, for example https instead of http';

const API_CALL_REDIRECT_HELP =
    "either the ByteChef address in BYTECHEF_URL or the url option is wrong, for example http instead of https, or the endpoint's workflow answers with a redirect itself";

interface ErrorBody {
    code?: unknown;
    message?: unknown;
}

export function abortError(signal: AbortSignal): BytechefAppError {
    return signal.reason instanceof BytechefAppError
        ? signal.reason
        : new BytechefAppError('ABORTED', 'The ByteChef call was aborted', {cause: signal.reason});
}

export function untilAborted<T>(promise: Promise<T>, signal: AbortSignal): Promise<T> {
    if (signal.aborted) {
        promise.catch(() => undefined);

        return Promise.reject(abortError(signal));
    }

    return new Promise<T>((resolve, reject) => {
        const onAbort = () => reject(abortError(signal));

        signal.addEventListener('abort', onAbort, {once: true});

        promise.then(
            (value) => {
                signal.removeEventListener('abort', onAbort);
                resolve(value);
            },
            (error: unknown) => {
                signal.removeEventListener('abort', onAbort);
                reject(error);
            }
        );
    });
}

export function parseRetryAfterSeconds(value: string | null | undefined): number | undefined {
    if (!value || !/^\d+$/.test(value)) {
        return undefined;
    }

    const seconds = Number(value);

    return Number.isSafeInteger(seconds) ? seconds : undefined;
}

function messageOf(error: unknown): string {
    return error instanceof Error ? error.message : String(error);
}

function chainOf(error: unknown): unknown[] {
    const chain = [error];
    let current = error instanceof Error ? error.cause : undefined;

    while (current !== undefined && chain.length < MAX_CAUSES) {
        chain.push(current);
        current = current instanceof Error ? current.cause : undefined;
    }

    return chain;
}

export function withoutLoginAndQuery(text: string): string {
    return text.replace(/\/\/[^\s/?#]*@/g, '//').replace(/(\/[^\s?#]*)[?#]\S*/g, '$1');
}

function hasSecret(text: string, {appKey, userToken}: ResolvedConfig): boolean {
    return [appKey, userToken]
        .map((secret) => secret?.trim())
        .some((secret) => secret !== undefined && secret !== '' && text.includes(secret));
}

function codesOf(chain: unknown[], message: string, config: ResolvedConfig): string[] {
    const codes = chain
        .map((error) => (error instanceof Error ? (error as {code?: unknown}).code : undefined))
        .filter((code): code is string => typeof code === 'string' && ERROR_CODE.test(code))
        .filter((code) => !message.includes(code) && !hasSecret(code, config));

    return [...new Set(codes)];
}

export function unreachableError(
    message: string,
    error: unknown,
    config: ResolvedConfig,
    status?: number
): BytechefAppError {
    const chain = chainOf(error);
    const isCauseSafe = chain
        .map(messageOf)
        .every((text) => !hasSecret(text, config) && withoutLoginAndQuery(text) === text);

    if (isCauseSafe) {
        return new BytechefAppError('NETWORK_ERROR', message, {cause: error, status});
    }

    const codes = codesOf(chain, message, config);

    return new BytechefAppError('NETWORK_ERROR', codes.length === 0 ? message : `${message} (${codes.join(', ')})`, {
        status,
    });
}

function networkError(failure: string, error: unknown, config: ResolvedConfig, status?: number): BytechefAppError {
    const message = messageOf(error);

    return unreachableError(
        hasSecret(message, config)
            ? `${failure}: the app key or the user token has a character that no header can carry`
            : `${failure}: ${withoutLoginAndQuery(message)}`,
        error,
        config,
        status
    );
}

function isRedirect(response: Response): boolean {
    return response.type === 'opaqueredirect' || REDIRECT_STATUSES.includes(response.status);
}

export function discardBody(response: Response): void {
    response.body?.cancel?.()?.catch(() => undefined);
}

function redirectHost(location: string | null, baseUrl: string): string | undefined {
    if (!location || !/^([a-z][a-z\d+.-]*:)?\/\//i.test(location)) {
        return undefined;
    }

    try {
        return new URL(location, baseUrl).host || undefined;
    } catch {
        return undefined;
    }
}

function redirectError(response: Response, baseUrl: string, help: string): BytechefAppError {
    const status = response.status || undefined;
    const host = redirectHost(response.headers.get('location'), baseUrl);

    return new BytechefAppError(
        'REDIRECTED',
        `ByteChef answered ${status ? `${status} ` : ''}with a redirect${host ? ` to ${host}` : ''}, which is not followed; ${help}`,
        {status}
    );
}

function parseErrorBody(text: string): ErrorBody | undefined {
    if (!text) {
        return undefined;
    }

    try {
        const parsed: unknown = JSON.parse(text);

        return typeof parsed === 'object' && parsed !== null ? (parsed as ErrorBody) : undefined;
    } catch {
        return undefined;
    }
}

function withQuery(url: string, query: Record<string, string | string[]> | undefined): string {
    if (!query) {
        return url;
    }

    const params = new URLSearchParams();

    for (const [name, value] of Object.entries(query)) {
        for (const item of Array.isArray(value) ? value : [value]) {
            params.append(name, item);
        }
    }

    const queryString = params.toString();

    return queryString === '' ? url : `${url}?${queryString}`;
}

function parseRawBody(text: string): unknown {
    if (text === '') {
        return undefined;
    }

    try {
        return JSON.parse(text);
    } catch {
        return text;
    }
}

function toHeaderRecord(headers: Headers): Record<string, string> {
    const record: Record<string, string> = {};

    headers.forEach((value, name) => {
        record[name] = value;
    });

    return record;
}

export function createRequester(getConfig: () => ResolvedConfig): Requester {
    return async <T>({
        body,
        bytes,
        headers: extraHeaders,
        method,
        minTimeoutMs = 0,
        path,
        query,
        rawResponse,
        response: responseType,
        signal,
    }: RequestOptions): Promise<RequestResult<T>> => {
        if (signal?.aborted) {
            throw abortError(signal);
        }

        const config = getConfig();
        const timeoutMs = Math.max(config.timeoutMs, minTimeoutMs);
        const payload = bytes ?? (body === undefined ? undefined : JSON.stringify(body));
        const headers: Record<string, string> = {accept: 'application/json'};

        if (payload !== undefined) {
            headers['content-type'] = bytes ? 'application/octet-stream' : 'application/json';
        }

        for (const [name, value] of Object.entries(extraHeaders ?? {})) {
            headers[name.toLowerCase()] = value;
        }

        headers['authorization'] = `Bearer ${config.appKey}`;

        delete headers[USER_TOKEN_HEADER];

        if (config.userToken) {
            headers[USER_TOKEN_HEADER] = config.userToken;
        }

        const controller = new AbortController();
        const onAbort = () => controller.abort(signal && abortError(signal));
        const fetchSignal =
            responseType === 'stream' && signal ? AbortSignal.any([controller.signal, signal]) : controller.signal;
        const timeout = setTimeout(
            () => controller.abort(new BytechefAppError('TIMEOUT', `ByteChef did not answer within ${timeoutMs} ms`)),
            timeoutMs
        );

        signal?.addEventListener('abort', onAbort, {once: true});

        try {
            let response: Response;

            try {
                response = await config.fetch(withQuery(joinUrl(config.baseUrl, `${API_PREFIX}${path}`), query), {
                    body: payload,
                    headers,
                    method,
                    redirect: 'manual',
                    signal: fetchSignal,
                });
            } catch (error) {
                if (controller.signal.aborted) {
                    throw abortError(controller.signal);
                }

                throw networkError('ByteChef could not be reached', error, config);
            }

            if (isRedirect(response)) {
                discardBody(response);

                throw redirectError(response, config.baseUrl, rawResponse ? API_CALL_REDIRECT_HELP : REDIRECT_HELP);
            }

            if (responseType === 'stream' && response.ok) {
                return {data: response.body as T, headers: toHeaderRecord(response.headers), status: response.status};
            }

            let content: ArrayBuffer | string;

            try {
                content = await untilAborted<ArrayBuffer | string>(
                    responseType === 'bytes' && response.ok ? response.arrayBuffer() : response.text(),
                    controller.signal
                );
            } catch (error) {
                if (error instanceof BytechefAppError) {
                    throw error;
                }

                if (response.ok) {
                    throw networkError('Reading the ByteChef answer failed', error, config, response.status);
                }

                content = '';
            }

            if (typeof content !== 'string') {
                return {data: content as T, headers: toHeaderRecord(response.headers), status: response.status};
            }

            if (rawResponse) {
                return {
                    data: parseRawBody(content) as T,
                    headers: toHeaderRecord(response.headers),
                    status: response.status,
                };
            }

            if (!response.ok) {
                const errorBody = parseErrorBody(content);
                const code = typeof errorBody?.code === 'string' ? errorBody.code : 'HTTP_ERROR';
                const message =
                    typeof errorBody?.message === 'string' ? errorBody.message : `ByteChef answered ${response.status}`;

                throw new BytechefAppError(code, message, {
                    retryAfterSeconds: parseRetryAfterSeconds(response.headers.get('retry-after')),
                    status: response.status,
                });
            }

            if (content === '') {
                return {data: undefined as T, status: response.status};
            }

            try {
                return {data: JSON.parse(content) as T, status: response.status};
            } catch (error) {
                throw new BytechefAppError(
                    'INVALID_RESPONSE',
                    `ByteChef answered ${response.status} with a body that is not JSON; check that BYTECHEF_URL points at the ByteChef server`,
                    {cause: error, status: response.status}
                );
            }
        } finally {
            clearTimeout(timeout);
            signal?.removeEventListener('abort', onAbort);
        }
    };
}
