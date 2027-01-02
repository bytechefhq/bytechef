import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {CallError, SessionEndedError} from '../callSender';
import {FileError} from '../fileErrors';
import {createUploadSender} from '../uploadSender';
import {FakeUploadRequest} from './fakeUploadRequest';

const NOT_RECEIVED = 'The file was not received completely. Please try again.';
const TOO_SLOW = 'The connection is too slow to send this file in two minutes. Try again on a faster connection.';
const UPLOAD = {isPicture: true, name: 'cat.png', size: 3, type: 'image/png', uploadId: 'upload-1'};

describe('createUploadSender', () => {
    let abortController: AbortController;
    let percents: number[];

    const createFile = (name = 'cat.png', size = 3) => new File([new Uint8Array(size)], name, {type: 'text/html'});

    const send = (file = createFile(), maxFileSizeBytes = 10_485_760) => {
        const outcome: {error?: unknown; value?: unknown} = {};

        const sendUpload = createUploadSender('7', maxFileSizeBytes);

        sendUpload(
            {column: 'photo', file, tableKey: 'requests'},
            (percent) => percents.push(percent),
            abortController.signal
        ).then(
            (value) => (outcome.value = value),
            (error: unknown) => (outcome.error = error)
        );

        return outcome;
    };

    const settle = () => vi.advanceTimersByTimeAsync(0);

    beforeEach(() => {
        vi.useFakeTimers();
        vi.stubGlobal('XMLHttpRequest', FakeUploadRequest);

        document.cookie = 'XSRF-TOKEN=token%2B1';

        abortController = new AbortController();
        FakeUploadRequest.requests = [];
        percents = [];
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('sends the bytes to the instance with the name, the table, the column and the CSRF token', async () => {
        const file = createFile('Žaba 1 100%.png');

        const outcome = send(file);

        const [request] = FakeUploadRequest.requests;

        expect(request.method).toBe('POST');
        expect(request.url).toBe('/api/automation/internal/bytechef-app-instances/7/uploads?key=requests&column=photo');
        expect(request.headers).toEqual({
            'Content-Type': 'application/octet-stream',
            'X-ByteChef-File-Name': '%C5%BDaba%201%20100%25.png',
            'X-XSRF-TOKEN': 'token+1',
        });
        expect(request.body).toBeInstanceOf(Blob);
        expect(request.body).not.toBeInstanceOf(File);
        expect(await (request.body as Blob).text()).toBe(await file.text());

        request.answer(201, {...UPLOAD, secret: 'x'});

        await settle();

        expect(outcome.value).toEqual(UPLOAD);
    });

    it('sends names of tables and columns as one parameter each', () => {
        const sendUpload = createUploadSender('7', 10);

        void sendUpload(
            {column: 'a&key=b', file: createFile(), tableKey: 'c d#e'},
            () => undefined,
            abortController.signal
        );

        const {searchParams} = new URL(FakeUploadRequest.requests[0].url, 'http://localhost');

        expect([...searchParams]).toEqual([
            ['key', 'c d#e'],
            ['column', 'a&key=b'],
        ]);
    });

    it('sends a name that holds half a character', () => {
        send(createFile('a\ud83d.png'));
        send(createFile('😀.png'));

        expect(FakeUploadRequest.requests.map(({headers}) => headers['X-ByteChef-File-Name'])).toEqual([
            'a%EF%BF%BD.png',
            '%F0%9F%98%80.png',
        ]);
    });

    it('refuses an instance id that is not a number', () => {
        expect(() => createUploadSender('7/../../users', 10)).toThrow();
    });

    it.each([
        ['a file above 1 MB', 1_048_577, 1_048_576, 'The file is larger than 1 MB'],
        [
            'a file above a limit that is no whole number of MB',
            1_500_001,
            1_500_000,
            'The file is larger than 1500000 bytes',
        ],
        ['an empty file', 0, 1_048_576, 'The file is empty'],
        ['every file when the limit is 0', 3, 0, 'Files cannot be uploaded on this server'],
    ])('refuses %s before a request', async (_, size, maxFileSizeBytes, message) => {
        const outcome = send(createFile('a.pdf', size), maxFileSizeBytes);

        await settle();

        expect(outcome.error).toMatchObject({canRetry: false, message});
        expect(FakeUploadRequest.requests).toEqual([]);
    });

    it('sends a file that is as large as the limit', () => {
        send(createFile('a.pdf', 1_500_000), 1_500_000);

        expect(FakeUploadRequest.requests).toHaveLength(1);
    });

    it('tells how much was sent, each percentage once', () => {
        send();

        const [request] = FakeUploadRequest.requests;

        [1, 2, 400, 401, 1000].forEach((loaded) => request.progress(loaded, 1000));

        expect(percents).toEqual([0, 40, 100]);
    });

    it('waits as the server asks after a 429 and sends the file again at most three times', async () => {
        const outcome = send();

        const busy = {detail: 'Too many files are being uploaded. Try again in a moment.'};

        for (const [index, seconds] of [2, 7, 900].entries()) {
            FakeUploadRequest.requests[index].answer(429, busy, {'Retry-After': String(seconds)});

            await vi.advanceTimersByTimeAsync(Math.min(seconds, 60) * 1000 - 1);

            expect(FakeUploadRequest.requests).toHaveLength(index + 1);

            await vi.advanceTimersByTimeAsync(1);

            expect(FakeUploadRequest.requests).toHaveLength(index + 2);
        }

        expect(percents).toEqual([0, 0, 0, 0]);
        expect(outcome.error).toBeUndefined();

        FakeUploadRequest.requests[3].answer(429, busy, {'Retry-After': '2'});

        await vi.advanceTimersByTimeAsync(100_000);

        expect(FakeUploadRequest.requests).toHaveLength(4);
        expect(outcome.error).toMatchObject({canRetry: true, message: busy.detail});
    });

    it.each([
        [400, 'APP_FILE_NOT_RECEIVED', true],
        [400, 'APP_FILE_EMPTY', false],
        [400, 'APP_DATA_TABLE_REQUEST_INVALID', false],
        [403, 'APP_OPERATION_NOT_ALLOWED', false],
        [404, 'APP_DATA_TABLE_NOT_FOUND', false],
        [409, 'APP_DISABLED', false],
        [413, 'APP_FILE_TOO_LARGE', false],
        [415, 'APP_CALL_INVALID', false],
        [500, 'APP_FILE_NOT_STORED', true],
        [502, undefined, true],
        [503, undefined, true],
        [507, 'APP_FILE_SPACE_EXCEEDED', false],
    ])(
        'after a %d with the code %s the text is that of the server, Try again: %s',
        async (status, errorCode, canRetry) => {
            const outcome = send();

            FakeUploadRequest.requests[0].answer(status, {detail: 'Text of the server', errorCode});

            await settle();

            expect(outcome.error).toBeInstanceOf(CallError);
            expect(outcome.error).toMatchObject({
                canRetry,
                code: errorCode,
                message: errorCode === 'APP_FILE_NOT_RECEIVED' ? NOT_RECEIVED : 'Text of the server',
            });
            expect(FakeUploadRequest.requests).toHaveLength(1);
        }
    );

    it.each([['<html>'], [{detail: 'Payload Too Large'}]])(
        'names the server after a 413 of a proxy with the answer %j',
        async (answer) => {
            const outcome = send();

            FakeUploadRequest.requests[0].answer(413, answer);

            await settle();

            expect(outcome.error).toEqual(
                new FileError(
                    'The server does not accept a file of this size. Ask the person who runs your ByteChef.',
                    false
                )
            );
            expect(outcome.error).toMatchObject({canRetry: false});
        }
    );

    it('can try again after a 408 with a page of the web server, and after no answer', async () => {
        const timedOut = send();
        const brokenOff = send();

        FakeUploadRequest.requests[0].answer(408, '<html>');
        FakeUploadRequest.requests[1].breakOff();

        await settle();

        expect(timedOut.error).toEqual(new FileError(NOT_RECEIVED, true));
        expect(brokenOff.error).toEqual(new FileError(NOT_RECEIVED, true));
    });

    it.each(['<html>', '{}', '[]', 'null', '{"uploadId":7}'])('takes the answer %s for no answer', async (body) => {
        const outcome = send();

        FakeUploadRequest.requests[0].answer(201, body);

        await settle();

        expect(outcome.error).toEqual(new FileError(NOT_RECEIVED, true));
    });

    it.each([199, 600, 999])('takes the status %d for no answer', async (status) => {
        const outcome = send();

        FakeUploadRequest.requests[0].answer(status, 'text');

        await settle();

        expect(outcome.error).toMatchObject({canRetry: true, message: NOT_RECEIVED});
    });

    it('does not take a text of the server for a lost answer', async () => {
        const outcome = send();

        await vi.advanceTimersByTimeAsync(115_000);

        FakeUploadRequest.requests[0].progress(1, 2);
        FakeUploadRequest.requests[0].answer(409, {detail: NOT_RECEIVED});

        await settle();

        expect(outcome.error).toMatchObject({canRetry: false, message: NOT_RECEIVED});
    });

    it('says that the session has ended', async () => {
        const outcome = send();

        FakeUploadRequest.requests[0].answer(401);

        await settle();

        expect(outcome.error).toBeInstanceOf(SessionEndedError);
    });

    it('gives up 130 seconds after sending began, also after a wait', async () => {
        const outcome = send();

        FakeUploadRequest.requests[0].answer(429, '', {'Retry-After': '50'});

        await vi.advanceTimersByTimeAsync(50_000 + 129_999);

        expect(outcome.error).toBeUndefined();

        await vi.advanceTimersByTimeAsync(1);

        expect(outcome.error).toEqual(new FileError(NOT_RECEIVED, true));
    });

    it.each([
        ['breaks off after 120 seconds', (request: FakeUploadRequest) => request.breakOff()],
        [
            'is ended by the server',
            (request: FakeUploadRequest) => request.answer(400, {errorCode: 'APP_FILE_NOT_RECEIVED'}),
        ],
        ['gets a 408', (request: FakeUploadRequest) => request.answer(408)],
    ])('calls the connection too slow when an upload that still goes on %s', async (_, end) => {
        const outcome = send();

        const [request] = FakeUploadRequest.requests;

        for (let second = 10; second <= 120; second += 10) {
            await vi.advanceTimersByTimeAsync(10_000);

            request.progress(second, 200);
        }

        end(request);

        await settle();

        expect(outcome.error).toMatchObject({canRetry: true, message: TOO_SLOW});
    });

    it('does not blame the speed for a break after 5 seconds or for a connection that fell silent', async () => {
        const early = send();
        const silent = send();

        await vi.advanceTimersByTimeAsync(5000);

        FakeUploadRequest.requests.forEach((request) => request.progress(1, 2));

        FakeUploadRequest.requests[0].breakOff();

        await vi.advanceTimersByTimeAsync(115_000);

        FakeUploadRequest.requests[1].breakOff();

        await settle();

        expect(early.error).toEqual(new FileError(NOT_RECEIVED, true));
        expect(silent.error).toEqual(new FileError(NOT_RECEIVED, true));
    });

    it('ends the request when it is canceled', async () => {
        const outcome = send();

        abortController.abort();

        await settle();

        expect(FakeUploadRequest.requests[0].isAborted).toBe(true);
        expect(outcome.error).toBeDefined();
        expect(vi.getTimerCount()).toBe(0);
    });

    it('sends nothing more when it is canceled while it waits after a 429', async () => {
        const outcome = send();

        FakeUploadRequest.requests[0].answer(429, '', {'Retry-After': '7'});

        await vi.advanceTimersByTimeAsync(1000);

        abortController.abort();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(FakeUploadRequest.requests).toHaveLength(1);
        expect(outcome.error).toBeDefined();
    });
});
