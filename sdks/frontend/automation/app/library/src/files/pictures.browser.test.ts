// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {installBrowser, opaqueRedirect, type SentRequestI} from '../test/fakeBrowser';
import {jsonResponse} from '../test/mockFetch';
import {HTML, jpegBytes, PDF, pngBytes, SVG, webpBytes} from '../test/pictureFiles';
import type * as Pictures from './pictures';

const NOT_LOADED = 'The picture could not be loaded';
const SIGN_IN = 'You are not signed in. Sign in, then try again.';

interface OutcomeI {
    error?: unknown;
    value?: Blob;
}

interface ReadI {
    answer: (response: Response) => void;
    breakOff: () => void;
    request: SentRequestI;
}

const refusal = (status: number, code: string, message = 'Text', headers?: Record<string, string>) =>
    jsonResponse({body: {code, message}, headers, status});

const file = (bytes: Uint8Array<ArrayBuffer>, type = 'application/octet-stream') =>
    new Response(bytes, {headers: {'content-type': type}});

describe('loadPicture', () => {
    let pictures: typeof Pictures;
    let reads: ReadI[];
    let startTime: number;

    const load = (rowId: number | string = 1, signal?: AbortSignal) => {
        const outcome: OutcomeI = {};

        pictures.loadPicture({column: 'photo', rowId, signal, tableKey: 'requests'}).then(
            (value) => (outcome.value = value),
            (error: unknown) => (outcome.error = error)
        );

        return outcome;
    };

    const loadMany = (count: number) => Array.from({length: count}, (_, index) => load(index));

    const pass = (time: number) => vi.advanceTimersByTimeAsync(time);

    const settle = () => pass(0);

    const getRows = () => reads.map(({request}) => (JSON.parse(request.body as string) as {rowId: unknown}).rowId);

    const getTimes = () => reads.map(({request}) => request.time - startTime);

    beforeEach(async () => {
        vi.useFakeTimers();
        vi.resetModules();

        reads = [];
        startTime = performance.now();

        installBrowser(
            (request) =>
                new Promise((resolve, reject) => {
                    reads.push({answer: resolve, breakOff: () => reject(new TypeError('Failed')), request});
                })
        );

        pictures = await import('./pictures');
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
    });

    it('asks for a picture to show, without following redirects', async () => {
        const outcome = load('9007199254740993');

        reads[0]!.answer(file(pngBytes()));

        await settle();

        expect(reads[0]!.request).toMatchObject({
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json'},
            method: 'POST',
            url: '/api/files/content',
        });
        expect(JSON.parse(reads[0]!.request.body as string)).toEqual({
            column: 'photo',
            key: 'requests',
            purpose: 'SHOW',
            rowId: '9007199254740993',
        });
        expect(vi.mocked(fetch).mock.calls[0]![1]!.redirect).toBe('manual');
        expect(outcome.value!.size).toBe(45);
    });

    it.each([
        ['image/png', pngBytes()],
        ['image/jpeg', jpegBytes()],
        ['image/webp', webpBytes()],
    ])('takes the type %s from the bytes', async (type, bytes) => {
        for (const answeredType of ['application/octet-stream', 'text/html', 'image/svg+xml']) {
            const outcome = load();

            reads.at(-1)!.answer(file(bytes, answeredType));

            await settle();

            expect(outcome.value!.type).toBe(type);
            expect([...new Uint8Array(await outcome.value!.arrayBuffer())]).toEqual([...bytes]);
        }
    });

    it.each([
        ['a web page', HTML],
        ['an SVG', SVG],
        ['a PDF', PDF],
        ['nothing', new Uint8Array()],
        ['a PNG without a size', pngBytes(0, 0)],
        ['a PNG of more than 5 MB', pngBytes(40, 30, 5 * 1024 * 1024 + 1)],
        ['a PNG with too many pixels', pngBytes(30_000, 30_000)],
        ['the first bytes of a PNG before a web page', new Uint8Array([...pngBytes().slice(0, 8), ...HTML])],
    ])('gives no Blob for %s, whatever its type says', async (_, bytes) => {
        for (const type of ['image/png', 'application/octet-stream']) {
            const outcome = load();

            reads.at(-1)!.answer(file(bytes, type));

            await settle();

            expect(outcome.value).toBeUndefined();
            expect(outcome.error).toMatchObject({canRetry: false, message: NOT_LOADED, name: 'FileError'});
        }

        await pass(130_000);

        expect(reads).toHaveLength(2);
    });

    it('loads three at once and starts at most eight a second', async () => {
        loadMany(20);

        expect(getRows()).toEqual([0, 1, 2]);

        for (let index = 0; index < 8; index++) {
            reads[index]!.answer(file(pngBytes()));

            await settle();
        }

        expect(reads).toHaveLength(8);

        await pass(999);

        expect(reads).toHaveLength(8);

        await pass(1);

        expect(getRows()).toEqual(Array.from({length: 11}, (_, index) => index));
    });

    it.each([
        ['429', ({answer}: ReadI) => answer(refusal(429, 'APP_CALL_LIMIT_EXCEEDED')), 2000],
        [
            '429 that names 10 seconds',
            ({answer}: ReadI) => answer(refusal(429, 'A', 'T', {'retry-after': '10'})),
            10_000,
        ],
        ['408', ({answer}: ReadI) => answer(refusal(408, 'REQUEST_NOT_RECEIVED')), 2000],
        ['no answer', ({breakOff}: ReadI) => breakOff(), 2000],
    ])('pauses all pictures after %s', async (_, end, pauseTime) => {
        const outcomes = loadMany(4);

        end(reads[0]!);

        await settle();

        reads[1]!.answer(file(pngBytes()));

        await pass(pauseTime - 1);

        expect(getRows()).toEqual([0, 1, 2]);

        await pass(1);

        expect(getRows()).toEqual([0, 1, 2, 0, 3]);
        expect(outcomes[0]).toEqual({});
    });

    it('waits twice as long each time, at most 60 seconds, and from the start after a success', async () => {
        const answerRead = async (index: number) => {
            reads[index]!.breakOff();

            await settle();
        };

        load(1);
        await answerRead(0);
        await pass(2000);
        await answerRead(1);
        await pass(4000);
        await answerRead(2);
        await pass(8000);
        await answerRead(3);
        await pass(16_000);
        await answerRead(4);
        await pass(32_000);

        reads[5]!.answer(file(pngBytes()));

        await settle();

        load(2);
        await answerRead(6);
        await pass(2000);

        expect(getTimes()).toEqual([0, 2000, 6000, 14_000, 30_000, 62_000, 62_000, 64_000]);
    });

    it('counts the failures of three pictures at the same moment once', async () => {
        loadMany(3);

        reads.forEach(({breakOff}) => breakOff());

        await pass(2000);

        expect(reads).toHaveLength(6);
    });

    it('pauses only the one picture after a 502', async () => {
        const outcomes = loadMany(4);

        reads[0]!.answer(refusal(502, 'FILE_SERVICE_FAILED'));

        await settle();

        expect(getRows()).toEqual([0, 1, 2, 3]);

        reads[1]!.answer(file(pngBytes()));

        await pass(2000);

        expect(getRows()).toEqual([0, 1, 2, 3, 0]);
        expect(outcomes[0]).toEqual({});
    });

    it('goes on at once when the browser is online again', async () => {
        loadMany(2);

        reads.forEach(({breakOff}) => breakOff());

        await pass(500);

        window.dispatchEvent(new Event('online'));

        expect(getRows()).toEqual([0, 1, 0, 1]);
    });

    it.each([
        ['404', () => refusal(404, 'APP_FILE_NOT_FOUND', 'The file does not exist'), 'The file does not exist', false],
        [
            '403 of the middleware',
            () => new Response('Text', {status: 403}),
            'You do not have access to this app.',
            false,
        ],
        ['403', () => refusal(403, 'ORIGIN_NOT_ALLOWED', 'From the app only.'), 'From the app only.', false],
        ['401', () => refusal(401, 'APP_USER_REQUIRED', 'Sign in'), SIGN_IN, true],
        ['401 without a sign-in', () => refusal(401, 'NO_SIGN_IN', 'No sign-in.'), 'No sign-in.', false],
        ['a redirect', () => opaqueRedirect(), SIGN_IN, true],
    ])('ends after %s', async (_, answer, message, needsSignIn) => {
        const outcome = load();

        reads[0]!.answer(answer());

        await pass(130_000);

        expect(outcome.error).toMatchObject({canRetry: needsSignIn, message, needsSignIn});
        expect(reads).toHaveLength(1);
    });

    it('asks once more after a token that another request has renewed', async () => {
        const outcome = load();

        reads[0]!.answer(refusal(401, 'APP_USER_TOKEN_INVALID'));

        await settle();

        reads[1]!.answer(refusal(401, 'APP_USER_TOKEN_INVALID'));

        await pass(130_000);

        expect(reads).toHaveLength(2);
        expect(outcome.error).toMatchObject({message: SIGN_IN, needsSignIn: true});
    });

    it('gives up after two minutes', async () => {
        const outcomes = loadMany(4);

        await pass(119_999);

        expect(outcomes).toEqual([{}, {}, {}, {}]);

        await pass(1);

        for (const {error} of outcomes) {
            expect(error).toMatchObject({canRetry: true, message: NOT_LOADED});
        }

        expect(reads.some(({request}) => request.signal!.aborted)).toBe(false);

        const nextOutcome = load(9);

        await pass(29_999);

        expect(reads).toHaveLength(3);

        await pass(1);

        expect(reads.map(({request}) => request.signal!.aborted)).toEqual([true, true, true, false]);

        reads[3]!.answer(file(pngBytes()));

        await settle();

        expect(nextOutcome.value!.type).toBe('image/png');
        expect(vi.getTimerCount()).toBe(0);
    });

    describe('a cancel', () => {
        const reason = new Error('Canceled');

        let abortController: AbortController;

        beforeEach(() => {
            abortController = new AbortController();
        });

        it('answers at once and lets the headers of the answer arrive, but not its bytes', async () => {
            const outcome = load(0, abortController.signal);

            abortController.abort(reason);

            await settle();

            expect(outcome.error).toBe(reason);
            expect(reads[0]!.request.signal!.aborted).toBe(false);

            reads[0]!.answer(file(pngBytes()));

            await settle();

            expect(reads[0]!.request.signal!.aborted).toBe(true);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('ends the bytes at once when the headers are there, and starts the next pictures', async () => {
            const outcomes = [0, 1, 2].map((rowId) => load(rowId, abortController.signal));

            [3, 4, 5].forEach((rowId) => load(rowId));

            reads.forEach(({answer}) => answer(new Response(new ReadableStream())));

            await settle();

            expect(getRows()).toEqual([0, 1, 2]);

            abortController.abort(reason);

            await settle();

            expect(outcomes).toEqual([{error: reason}, {error: reason}, {error: reason}]);
            expect(getRows()).toEqual([0, 1, 2, 3, 4, 5]);
            expect(reads.map(({request}) => request.signal!.aborted)).toEqual([true, true, true, false, false, false]);
        });

        it('sends nothing when it came first', async () => {
            const outcome = load(0, AbortSignal.abort(reason));

            await settle();

            expect(outcome.error).toBe(reason);
            expect(reads).toEqual([]);
        });

        it('sends nothing again when it came while a refusal was read', async () => {
            let body: ReadableStreamDefaultController<Uint8Array>;

            const outcome = load(0, abortController.signal);

            reads[0]!.answer(
                new Response(new ReadableStream({start: (controller) => void (body = controller)}), {status: 401})
            );

            await settle();

            body!.enqueue(new TextEncoder().encode(JSON.stringify({code: 'APP_USER_TOKEN_INVALID', message: 'x'})));
            body!.close();

            abortController.abort(reason);

            await settle();

            expect(outcome.error).toBe(reason);
            expect(reads).toHaveLength(1);
        });

        it('does not hold up a new picture while two places are free', async () => {
            load(0, abortController.signal);

            abortController.abort(reason);

            load(1);

            expect(getRows()).toEqual([0, 1]);
        });

        it('gives the places of three reads that never answer to other pictures after 30 seconds', async () => {
            [0, 1, 2].forEach((rowId) => load(rowId, abortController.signal));

            await pass(1000);

            abortController.abort(reason);

            [3, 4, 5].forEach((rowId) => load(rowId));

            await pass(29_999);

            expect(getRows()).toEqual([0, 1, 2]);

            await pass(1);

            expect(getRows()).toEqual([0, 1, 2, 3, 4, 5]);
            expect(reads.map(({request}) => request.signal!.aborted)).toEqual([true, true, true, false, false, false]);
        });

        it('pauses no other picture, however the read ends', async () => {
            [0, 1, 2].forEach((rowId) => load(rowId, abortController.signal));

            abortController.abort(reason);

            [3, 4, 5].forEach((rowId) => load(rowId));

            reads[0]!.answer(refusal(429, 'APP_CALL_LIMIT_EXCEEDED'));
            reads[1]!.breakOff();
            reads[2]!.answer(refusal(502, 'FILE_SERVICE_FAILED'));

            await settle();

            expect(getRows()).toEqual([0, 1, 2, 3, 4, 5]);
        });
    });

    it('stops reading a picture as soon as it has more than 5 MB', async () => {
        const cancel = vi.fn();

        let sentCount = 0;

        const outcome = load();

        reads[0]!.answer(
            new Response(
                new ReadableStream(
                    {
                        cancel,
                        pull: (controller) => {
                            controller.enqueue(
                                sentCount === 0 ? pngBytes(40, 30, 1024 * 1024) : new Uint8Array(1024 * 1024)
                            );

                            sentCount++;

                            if (sentCount === 100) {
                                controller.close();
                            }
                        },
                    },
                    {highWaterMark: 0}
                )
            )
        );

        await settle();

        expect(outcome.error).toMatchObject({canRetry: false, message: NOT_LOADED});
        expect(cancel).toHaveBeenCalledOnce();
        expect(sentCount).toBe(6);
    });

    it('gives the common text for an error that is not meant for people, but the reason of a cancel as it is', async () => {
        const broken = new TypeError('x is not a function');

        const listen = vi.spyOn(window, 'addEventListener').mockImplementationOnce(() => {
            throw broken;
        });

        const outcome = load();

        await settle();

        listen.mockRestore();

        expect(outcome.error).toMatchObject({
            canRetry: true,
            cause: broken,
            message: "Files can't be reached right now. Please try again later.",
            name: 'FileError',
        });

        const canceledOutcome = load(1, AbortSignal.abort(broken));

        await settle();

        expect(canceledOutcome.error).toBe(broken);
    });

    it('takes 500 pictures', async () => {
        const outcomes = loadMany(501);

        await settle();

        expect(outcomes[499]).toEqual({});
        expect(outcomes[500]!.error).toMatchObject({canRetry: true, message: NOT_LOADED});
    });
});
