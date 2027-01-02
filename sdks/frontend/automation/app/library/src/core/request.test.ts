import {createServer} from 'node:http';
import type {AddressInfo} from 'node:net';

import {afterEach, describe, expect, it, vi} from 'vitest';

import {jsonResponse, lastRequest, mockFetch} from '../test/mockFetch';
import type {ResolvedConfig} from './config';
import {BytechefAppError} from './errors';
import {createRequester} from './request';

function configWith(fetchImpl: typeof fetch, timeoutMs = 70_000): () => ResolvedConfig {
    return () => ({appKey: 'key-1', baseUrl: 'https://bc.example', fetch: fetchImpl, timeoutMs});
}

describe('request', () => {
    it('sends the bearer key, JSON headers and body, and returns status and parsed data', async () => {
        const {calls, fetch} = mockFetch(jsonResponse({body: {result: 1}, status: 202}));
        const request = createRequester(configWith(fetch));

        const response = await request<{result: number}>({body: {input: {}}, method: 'POST', path: '/workflows/k'});

        expect(response).toEqual({data: {result: 1}, status: 202});

        const sent = lastRequest(calls);

        expect(sent.url).toBe('https://bc.example/api/app/v1/workflows/k');
        expect(sent.method).toBe('POST');
        expect(sent.headers.get('authorization')).toBe('Bearer key-1');
        expect(sent.headers.get('accept')).toBe('application/json');
        expect(sent.headers.get('content-type')).toBe('application/json');
        expect(sent.body).toBe('{"input":{}}');
    });

    it('throws BytechefAppError with the server code and message on a JSON error body', async () => {
        const {fetch} = mockFetch(
            jsonResponse({body: {code: 'APP_OPERATION_NOT_ALLOWED', message: 'no'}, status: 403})
        );
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'APP_OPERATION_NOT_ALLOWED',
            message: 'no',
            status: 403,
        });
    });

    it('throws HTTP_ERROR with the status on a non-JSON error body', async () => {
        const {fetch} = mockFetch(
            jsonResponse({headers: {'content-type': 'text/html'}, status: 502, text: '<html>bad gateway</html>'})
        );
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({code: 'HTTP_ERROR', status: 502});
    });

    it('throws HTTP_ERROR on an empty 401 body', async () => {
        const {fetch} = mockFetch(jsonResponse({status: 401, text: ''}));
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({code: 'HTTP_ERROR', status: 401});
    });

    it('maps a thrown fetch to NETWORK_ERROR without a status', async () => {
        const {fetch} = mockFetch(new TypeError('fetch failed'));
        const request = createRequester(configWith(fetch));

        const error = await request({method: 'GET', path: '/tools'}).catch((e: unknown) => e);

        expect(error).toBeInstanceOf(BytechefAppError);
        expect(error).toMatchObject({code: 'NETWORK_ERROR', status: undefined});
    });

    it.each([
        ['a text', 'boom', 'boom'],
        ['nothing', undefined, 'undefined'],
        ['an object', {code: 1}, '[object Object]'],
    ])('maps a fetch that rejects with %s to NETWORK_ERROR', async (_name, reason, expected) => {
        const {fetch} = mockFetch(() => Promise.reject(reason));
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'NETWORK_ERROR',
            message: `ByteChef could not be reached: ${expected}`,
        });
    });

    it('keeps the reason of a failed connection when the user token is blank', async () => {
        const {fetch} = mockFetch(new TypeError('fetch failed'));
        const request = createRequester(() => ({...configWith(fetch)(), userToken: '  '}));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'NETWORK_ERROR',
            message: 'ByteChef could not be reached: fetch failed',
        });
    });

    it('aborts with TIMEOUT when the timeout elapses', async () => {
        const {fetch} = mockFetch(
            (_input, init) =>
                new Promise((_resolve, reject) => {
                    init?.signal?.addEventListener('abort', () => reject(init.signal!.reason));
                })
        );
        const request = createRequester(configWith(fetch, 20));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({code: 'TIMEOUT'});
    });

    it('propagates a caller abort as ABORTED', async () => {
        const controller = new AbortController();
        const {fetch} = mockFetch(
            (_input, init) =>
                new Promise((_resolve, reject) => {
                    init?.signal?.addEventListener('abort', () => reject(init.signal!.reason));
                })
        );
        const request = createRequester(configWith(fetch));
        const pending = request({method: 'GET', path: '/tools', signal: controller.signal});

        controller.abort('user left');

        const error = await pending.catch((caught: unknown) => caught);

        expect(error).toBeInstanceOf(BytechefAppError);
        expect(error).toMatchObject({cause: 'user left', code: 'ABORTED'});
    });

    it.each([
        ['before the call', true],
        ['during the call', false],
    ])('keeps the SDK error that ended the signal %s', async (_label, isEarly) => {
        const controller = new AbortController();
        const timeout = new BytechefAppError('TIMEOUT', 'The file was not read within two minutes');
        const {fetch} = mockFetch(
            (_input, init) =>
                new Promise((_resolve, reject) => {
                    init?.signal?.addEventListener('abort', () => reject(init.signal!.reason));
                })
        );
        const request = createRequester(configWith(fetch));

        if (isEarly) {
            controller.abort(timeout);
        }

        const pending = request({method: 'GET', path: '/tools', signal: controller.signal});

        controller.abort(timeout);

        await expect(pending).rejects.toBe(timeout);
    });

    it('returns data undefined for a 204', async () => {
        const {fetch} = mockFetch(new Response(null, {status: 204}));
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).resolves.toEqual({data: undefined, status: 204});
    });

    it('throws INVALID_RESPONSE with the status when a 2xx body is not JSON', async () => {
        const {fetch} = mockFetch(
            jsonResponse({headers: {'content-type': 'text/html'}, status: 200, text: '<!doctype html><html></html>'})
        );
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'INVALID_RESPONSE',
            status: 200,
        });
    });

    it('does not call fetch when the caller signal is already aborted', async () => {
        const controller = new AbortController();
        const {calls, fetch} = mockFetch(jsonResponse({body: []}));
        const request = createRequester(configWith(fetch));

        controller.abort();

        await expect(request({method: 'GET', path: '/tools', signal: controller.signal})).rejects.toMatchObject({
            code: 'ABORTED',
        });
        expect(calls).toHaveLength(0);
    });

    it('applies the timeout to reading the response body', async () => {
        const {fetch} = mockFetch(
            () =>
                new Response(new ReadableStream({start() {}}), {
                    headers: {'content-type': 'application/json'},
                    status: 200,
                })
        );
        const request = createRequester(configWith(fetch, 20));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({code: 'TIMEOUT'});
    });

    it('aborts with ABORTED when the caller aborts while the body is being read', {timeout: 2000}, async () => {
        const controller = new AbortController();
        const {fetch} = mockFetch(() => {
            setTimeout(() => controller.abort(), 5);

            return new Response(new ReadableStream({start() {}}), {
                headers: {'content-type': 'application/json'},
                status: 200,
            });
        });
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools', signal: controller.signal})).rejects.toMatchObject({
            code: 'ABORTED',
        });
    });

    it('maps a failing body read on a 2xx answer to NETWORK_ERROR with the status', async () => {
        const response = Object.assign(new Response('x', {status: 200}), {
            text: () => Promise.reject(new TypeError('terminated')),
        });
        const {fetch} = mockFetch(() => response);
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'NETWORK_ERROR',
            status: 200,
        });
    });

    it('maps a failing body read on an error answer to HTTP_ERROR with the status', async () => {
        const response = Object.assign(new Response('x', {status: 500}), {
            text: () => Promise.reject(new TypeError('terminated')),
        });
        const {fetch} = mockFetch(() => response);
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'HTTP_ERROR',
            status: 500,
        });
    });

    it('throws the serialisation TypeError without calling fetch for a circular body', async () => {
        const circular: Record<string, unknown> = {};

        circular.self = circular;

        const {calls, fetch} = mockFetch(jsonResponse({body: {}}));
        const request = createRequester(configWith(fetch));

        await expect(request({body: circular, method: 'POST', path: '/workflows/k'})).rejects.toBeInstanceOf(TypeError);
        expect(calls).toHaveLength(0);
    });

    it('reads the seconds of a Retry-After and sends nothing a second time', async () => {
        const {calls, fetch} = mockFetch(
            jsonResponse({
                body: {code: 'APP_CALL_LIMIT_EXCEEDED', message: 'Too many calls'},
                headers: {'retry-after': '12'},
                status: 429,
            })
        );
        const request = createRequester(configWith(fetch));

        await expect(request({method: 'GET', path: '/tools'})).rejects.toMatchObject({
            code: 'APP_CALL_LIMIT_EXCEEDED',
            retryAfterSeconds: 12,
            status: 429,
        });
        expect(calls).toHaveLength(1);
    });

    it.each([undefined, 'Wed, 21 Oct 2026 07:28:00 GMT', 'abc', '-1', '1.5', '99999999999999999999'])(
        'leaves retryAfterSeconds undefined when the Retry-After is %s',
        async (retryAfter) => {
            const headers = retryAfter === undefined ? undefined : {'retry-after': retryAfter};
            const {calls, fetch} = mockFetch(jsonResponse({body: {code: 'X', message: 'no'}, headers, status: 429}));
            const request = createRequester(configWith(fetch));
            const error = await request({method: 'GET', path: '/tools'}).catch((caught: unknown) => caught);

            expect(error).toMatchObject({code: 'X', status: 429});
            expect((error as BytechefAppError).retryAfterSeconds).toBeUndefined();
            expect(calls).toHaveLength(1);
        }
    );

    it.each([
        ['key', {appKey: 'sec\nret-key'}, 'ret-key'],
        ['key with a line break at its end', {appKey: 'sec\nret-key\n'}, 'ret-key'],
        ['user token', {userToken: 'sec\nret-token'}, 'ret-token'],
        ['user token with a line break at its end', {userToken: 'sec\nret-token\n'}, 'ret-token'],
    ])('keeps a %s that no header can carry out of the error', async (_name, secrets, secret) => {
        const request = createRequester(() => ({
            appKey: 'key-1',
            baseUrl: 'http://127.0.0.1:1',
            fetch: globalThis.fetch,
            timeoutMs: 5_000,
            ...secrets,
        }));
        const error = (await request({method: 'GET', path: '/tools'}).catch((caught: unknown) => caught)) as Error;

        expect(error).toMatchObject({code: 'NETWORK_ERROR'});
        expect([error.message, error.stack, String(error.cause)].join('\n')).not.toContain(secret);
    });

    describe('addresses in the errors of fetch', () => {
        const query = {email: 'ada@secret.example'};
        const address = 'https://bc.example/api/app/v1/tools?email=ada%40secret.example';

        const textOf = (error: Error) =>
            [error.message, error.stack, JSON.stringify(error), String(error.cause)].join('\n');

        it.each([
            [
                'the query of the request',
                `request to ${address} failed, reason: ECONNREFUSED`,
                'request to https://bc.example/api/app/v1/tools failed, reason: ECONNREFUSED',
            ],
            [
                'the query of a path',
                'GET /api/app/v1/tools?email=ada%40secret.example failed',
                'GET /api/app/v1/tools failed',
            ],
            ['a login', 'bad proxy http://user:secret@proxy.example:3128', 'bad proxy http://proxy.example:3128'],
        ])('leaves out %s and the cause that shows it', async (_name, message, expected) => {
            const {fetch} = mockFetch(new TypeError(message));
            const request = createRequester(configWith(fetch));
            const error = (await request({method: 'GET', path: '/tools', query}).catch(
                (caught: unknown) => caught
            )) as Error;

            expect(error).toMatchObject({code: 'NETWORK_ERROR', message: `ByteChef could not be reached: ${expected}`});
            expect(error.cause).toBeUndefined();
            expect(textOf(error)).not.toContain('secret');
        });

        it.each([
            ['an address with a query', `connect failed for ${address}`],
            ['the app key', 'bad header Bearer key-1'],
        ])('leaves out a cause whose own cause shows %s', async (_name, message) => {
            const {fetch} = mockFetch(new TypeError('fetch failed', {cause: new Error(message)}));
            const request = createRequester(configWith(fetch));
            const error = (await request({method: 'GET', path: '/tools', query}).catch(
                (caught: unknown) => caught
            )) as Error;

            expect(error).toMatchObject({code: 'NETWORK_ERROR'});
            expect(error.cause).toBeUndefined();
        });

        it.each([
            ['the code of an inner cause', ['ECONNREFUSED'], ' (ECONNREFUSED)'],
            ['every code once', ['UND_ERR_SOCKET', 'ECONNRESET', 'ECONNRESET'], ' (UND_ERR_SOCKET, ECONNRESET)'],
            ['no code with a space or small letters', ['see https://x/?a=secret', 'secret', 'Bearer SECRET'], ''],
            ['no code with digits', ['AKIA1234567890'], ''],
            ['no code that is not a text', [20, null, {code: 'SECRET'}], ''],
            ['no code that is very long', ['A'.repeat(65)], ''],
            ['no code that shows the app key', ['PLAIN_KEY'], ''],
        ])('keeps %s of a dropped cause', async (_name, codes, expected) => {
            const cause = codes.reduceRight<Error | undefined>(
                (inner, code) => Object.assign(new Error('inner', {cause: inner}), {code}),
                undefined
            );
            const {fetch} = mockFetch(new Error(`Request failed: GET ${address}`, {cause}));
            const request = createRequester(() => ({...configWith(fetch)(), appKey: 'PLAIN_KEY'}));
            const error = (await request({method: 'GET', path: '/tools', query}).catch(
                (caught: unknown) => caught
            )) as Error;

            expect(error.message).toBe(
                `ByteChef could not be reached: Request failed: GET https://bc.example/api/app/v1/tools${expected}`
            );
            expect(error.cause).toBeUndefined();
        });

        it('does not repeat a code the message already has', async () => {
            const {fetch} = mockFetch(
                Object.assign(new Error(`request to ${address} failed, reason: ECONNREFUSED`), {code: 'ECONNREFUSED'})
            );
            const request = createRequester(configWith(fetch));

            await expect(request({method: 'GET', path: '/tools', query})).rejects.toMatchObject({
                message:
                    'ByteChef could not be reached: request to https://bc.example/api/app/v1/tools failed, reason: ECONNREFUSED',
            });
        });

        it('keeps a cause that shows none', async () => {
            const cause = new TypeError('fetch failed', {
                cause: Object.assign(new Error('connect ECONNREFUSED 127.0.0.1:1'), {code: 'ECONNREFUSED'}),
            });
            const {fetch} = mockFetch(cause);
            const request = createRequester(configWith(fetch));

            await expect(request({method: 'GET', path: '/tools', query})).rejects.toMatchObject({
                cause,
                message: 'ByteChef could not be reached: fetch failed',
            });
        });

        it('leaves out the query when reading the answer fails', async () => {
            const response = Object.assign(new Response('x', {status: 200}), {
                text: () => Promise.reject(new TypeError(`Invalid response body while fetching ${address}`)),
            });
            const {fetch} = mockFetch(() => response);
            const request = createRequester(configWith(fetch));
            const error = (await request({method: 'GET', path: '/tools', query}).catch(
                (caught: unknown) => caught
            )) as Error;

            expect(error).toMatchObject({
                code: 'NETWORK_ERROR',
                message:
                    'Reading the ByteChef answer failed: Invalid response body while fetching https://bc.example/api/app/v1/tools',
                status: 200,
            });
            expect(textOf(error)).not.toContain('secret');
        });
    });

    describe('cleanup', () => {
        afterEach(() => {
            vi.useRealTimers();
        });

        it('releases the timeout timer after a successful request', async () => {
            vi.useFakeTimers();

            const {fetch} = mockFetch(jsonResponse({body: {}}));
            const request = createRequester(configWith(fetch));

            await request({method: 'GET', path: '/tools'});

            expect(vi.getTimerCount()).toBe(0);
        });

        it('releases the timeout timer after an HTTP error', async () => {
            vi.useFakeTimers();

            const {fetch} = mockFetch(jsonResponse({body: {code: 'X', message: 'no'}, status: 400}));
            const request = createRequester(configWith(fetch));

            await request({method: 'GET', path: '/tools'}).catch(() => undefined);

            expect(vi.getTimerCount()).toBe(0);
        });

        it('removes the caller abort listener it added', async () => {
            const controller = new AbortController();
            const addSpy = vi.spyOn(controller.signal, 'addEventListener');
            const removeSpy = vi.spyOn(controller.signal, 'removeEventListener');
            const {fetch} = mockFetch(jsonResponse({body: {}}));
            const request = createRequester(configWith(fetch));

            await request({method: 'GET', path: '/tools', signal: controller.signal});

            const added = addSpy.mock.calls.find(([type]) => type === 'abort');

            expect(added).toBeDefined();
            expect(removeSpy).toHaveBeenCalledWith('abort', added![1]);
        });
    });

    describe('methods, headers, query and rawResponse', () => {
        it.each(['DELETE', 'PATCH', 'PUT'] as const)('sends %s', async (method) => {
            const {calls, fetch} = mockFetch(jsonResponse({body: {}}));
            const request = createRequester(configWith(fetch));

            await request({method, path: '/api/v1/a/b'});

            expect(lastRequest(calls).method).toBe(method);
        });

        it('returns data, headers and status without throwing on a non-2xx when rawResponse is set', async () => {
            const {fetch} = mockFetch(jsonResponse({body: {code: 'X'}, headers: {'x-a': '1'}, status: 422}));
            const request = createRequester(configWith(fetch));

            const result = await request({method: 'GET', path: '/api/v1/a/b', rawResponse: true});

            expect(result.status).toBe(422);
            expect(result.data).toEqual({code: 'X'});
            expect(result.headers?.['x-a']).toBe('1');
        });

        it('keeps the bearer key when a caller header names authorization', async () => {
            const {calls, fetch} = mockFetch(jsonResponse({body: {}}));
            const request = createRequester(configWith(fetch));

            await request({headers: {authorization: 'evil'}, method: 'GET', path: '/x', query: {a: '1'}});

            expect(lastRequest(calls).headers.get('authorization')).toBe('Bearer key-1');
            expect(lastRequest(calls).url).toBe('https://bc.example/api/app/v1/x?a=1');
        });
    });

    describe('bytes', () => {
        afterEach(() => {
            vi.useRealTimers();
        });

        it('sends bytes over a real connection as application/octet-stream, whatever the type of the Blob', async () => {
            const received: Array<{body: Buffer; contentLength?: string; contentType?: string}> = [];
            const server = createServer((incoming, answer) => {
                const chunks: Buffer[] = [];

                incoming.on('data', (chunk: Buffer) => chunks.push(chunk));
                incoming.on('end', () => {
                    received.push({
                        body: Buffer.concat(chunks),
                        contentLength: incoming.headers['content-length'],
                        contentType: incoming.headers['content-type'],
                    });
                    answer.end('{}');
                });
            });

            await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

            try {
                const baseUrl = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
                const request = createRequester(() => ({...configWith(globalThis.fetch)(), baseUrl}));

                await request({
                    bytes: new Blob([Uint8Array.of(0, 255, 10, 128)], {type: 'text/html'}),
                    method: 'POST',
                    path: '/x',
                });
            } finally {
                server.closeAllConnections();
                await new Promise((resolve) => server.close(resolve));
            }

            expect(received).toEqual([
                {body: Buffer.of(0, 255, 10, 128), contentLength: '4', contentType: 'application/octet-stream'},
            ]);
        });

        it('returns the bytes and headers of a 2xx answer unread', async () => {
            const {fetch} = mockFetch(new Response(Uint8Array.of(0, 255, 123), {headers: {'x-a': '1'}}));
            const request = createRequester(configWith(fetch));

            const {data, headers, status} = await request<ArrayBuffer>({
                method: 'POST',
                path: '/x',
                response: 'bytes',
            });

            expect([...new Uint8Array(data)]).toEqual([0, 255, 123]);
            expect(headers).toEqual({'x-a': '1'});
            expect(status).toBe(200);
        });

        it('reads the error of an answer that should have been bytes', async () => {
            const {fetch} = mockFetch(jsonResponse({body: {code: 'APP_FILE_NOT_FOUND', message: 'no'}, status: 404}));
            const request = createRequester(configWith(fetch));

            await expect(request({method: 'POST', path: '/x', response: 'bytes'})).rejects.toMatchObject({
                code: 'APP_FILE_NOT_FOUND',
                message: 'no',
                status: 404,
            });
        });

        it('maps a failing read of bytes to NETWORK_ERROR with the status', async () => {
            const response = Object.assign(new Response('x', {status: 200}), {
                arrayBuffer: () => Promise.reject(new TypeError('terminated')),
            });
            const {fetch} = mockFetch(() => response);
            const request = createRequester(configWith(fetch));

            await expect(request({method: 'POST', path: '/x', response: 'bytes'})).rejects.toMatchObject({
                code: 'NETWORK_ERROR',
                status: 200,
            });
        });

        it.each([
            ['the longer time of a call', 70_000, 130_000, 130_000],
            ['a longer time of the client', 200_000, 130_000, 200_000],
            ['the time of the client without another', 70_000, undefined, 70_000],
        ])('waits %s', async (_name, timeoutMs, minTimeoutMs, expected) => {
            vi.useFakeTimers();

            const {fetch} = mockFetch(() => new Response(new ReadableStream({start() {}})));
            const request = createRequester(configWith(fetch, timeoutMs));
            const settled = vi.fn();
            const pending = request({method: 'GET', minTimeoutMs, path: '/x'}).catch(settled);

            await vi.advanceTimersByTimeAsync(expected - 1);

            expect(settled).not.toHaveBeenCalled();

            await vi.advanceTimersByTimeAsync(1);
            await pending;

            expect(settled).toHaveBeenCalledWith(
                expect.objectContaining({
                    code: 'TIMEOUT',
                    message: `ByteChef did not answer within ${expected} ms`,
                })
            );
        });
    });
});
