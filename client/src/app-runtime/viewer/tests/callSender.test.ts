import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {CallError, UnreachableError, createCallSender} from '../callSender';

const toProblem = (status: number, detail?: unknown, headers: Record<string, string> = {}) =>
    new Response(JSON.stringify(detail === undefined ? {status} : {detail, status}), {
        headers: {'Content-Type': 'application/problem+json', ...headers},
        status,
    });

describe('createCallSender', () => {
    let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;
    let wait: ReturnType<typeof vi.fn<(milliseconds: number) => Promise<void>>>;

    beforeEach(() => {
        document.cookie = 'XSRF-TOKEN=token%2B1';

        fetchMock = vi.fn<typeof fetch>();
        wait = vi.fn(async () => undefined);

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.unstubAllGlobals();
    });

    it('posts the call to the endpoint of the instance and keeps numbers sent as text', async () => {
        fetchMock.mockResolvedValue(
            new Response('{"rows":[{"id":"9007199254740993","amount":"1234567890.123456789"}],"total":1}')
        );

        const sendCall = createCallSender('7', wait);

        const value = await sendCall({key: 'requests', method: 'list', query: {limit: 20}});

        expect(value).toEqual({rows: [{amount: '1234567890.123456789', id: '9007199254740993'}], total: 1});

        const [url, init] = fetchMock.mock.calls[0];

        expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/calls');
        expect(init).toMatchObject({
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'token+1'},
            method: 'POST',
        });
        expect(JSON.parse(init!.body as string)).toEqual({key: 'requests', method: 'list', query: {limit: 20}});
    });

    it('refuses an instance id that is not a number', () => {
        expect(() => createCallSender('7/../../users', wait)).toThrow();
        expect(() => createCallSender('', wait)).toThrow();
    });

    it('waits as the server asks after a 429 and tries again at most three times', async () => {
        fetchMock
            .mockResolvedValueOnce(toProblem(429, 'Too many calls', {'Retry-After': '7'}))
            .mockResolvedValueOnce(toProblem(429, 'Too many calls', {'Retry-After': '900'}))
            .mockResolvedValueOnce(new Response('{"runId":"run-1"}'));

        expect(await createCallSender('7', wait)({method: 'getRun', runId: 'run-1'})).toEqual({runId: 'run-1'});
        expect(wait.mock.calls).toEqual([[7000], [60_000]]);

        fetchMock.mockReset();
        fetchMock.mockImplementation(async () => toProblem(429, 'Too many calls', {'Retry-After': 'soon'}));

        await expect(createCallSender('7', wait)({method: 'getRun', runId: 'run-1'})).rejects.toThrow('Too many calls');
        expect(fetchMock).toHaveBeenCalledTimes(4);
        expect(wait.mock.calls.slice(2)).toEqual([[1000], [1000], [1000]]);
    });

    it('does not send a waiting call again after the app was stopped', async () => {
        const abortController = new AbortController();

        fetchMock.mockImplementation(async () => toProblem(429, 'Too many calls', {'Retry-After': '7'}));
        wait.mockImplementation(async () => abortController.abort());

        await expect(
            createCallSender('7', wait)(
                {key: 'requests', method: 'insert', values: {item: 'Chair'}},
                abortController.signal
            )
        ).rejects.toThrow('The app is stopped.');
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('gives the detail of the problem as the error', async () => {
        fetchMock.mockResolvedValue(toProblem(409, "The app may not write the column 'owner'"));

        await expect(
            createCallSender('7', wait)({key: 'requests', method: 'insert', values: {owner: 'x'}})
        ).rejects.toThrow("The app may not write the column 'owner'");
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('keeps the error code of the server when it is text', async () => {
        const getError = async (errorCode: unknown) => {
            fetchMock.mockResolvedValue(new Response(JSON.stringify({detail: 'Refused', errorCode}), {status: 409}));

            return await createCallSender(
                '7',
                wait
            )({method: 'getRun', runId: 'run-1'}).catch((error: unknown) => error);
        };

        expect(await getError('APP_DISABLED')).toMatchObject({code: 'APP_DISABLED', message: 'Refused'});
        expect(await getError({a: 1})).toEqual(new CallError('Refused'));
    });

    it.each([
        ['an ended session', new Response('', {status: 401}), 'Your session has ended. Sign in again.'],
        ['a refusal without detail', toProblem(403), 'You are not allowed to use this app or this function.'],
        ['a problem without detail', toProblem(500), 'The server could not answer the call.'],
        ['an answer that is no JSON', new Response('<html>', {status: 200}), 'The server could not answer the call.'],
        ['an error page', new Response('<html>', {status: 502}), 'The server could not answer the call.'],
    ])('says in plain words when it gets %s', async (_, response, message) => {
        fetchMock.mockResolvedValue(response);

        await expect(createCallSender('7', wait)({method: 'getRun', runId: 'run-1'})).rejects.toThrow(message);
    });

    it('says that the server could not be reached', async () => {
        fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

        const sentCall = createCallSender('7', wait)({method: 'getRun', runId: 'run-1'});

        await expect(sentCall).rejects.toThrow('The server could not be reached.');
        await expect(sentCall).rejects.toBeInstanceOf(UnreachableError);
    });

    it('refuses a call larger than the server takes before sending it', async () => {
        await expect(
            createCallSender('7', wait)({key: 'requests', method: 'insert', values: {item: 'ž'.repeat(600_000)}})
        ).rejects.toThrow('A call can send at most 1 MB.');
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
