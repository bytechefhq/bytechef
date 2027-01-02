// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type * as PreparePicture from '../generated/pictures/preparePicture';
import {type AnswerRequestType, installBrowser, opaqueRedirect, type SentRequestI} from '../test/fakeBrowser';
import {jsonResponse} from '../test/mockFetch';
import {PDF, pngBytes} from '../test/pictureFiles';
import type * as Uploads from './uploads';
import type {UploadFileOptionsI} from './uploads';

vi.mock('../generated/pictures/preparePicture', async (importOriginal) => {
    const original = await importOriginal<typeof PreparePicture>();

    return {...original, preparePicture: vi.fn(original.preparePicture)};
});

const BUSY = 'Too many files at once. Try again in a moment.';
const HOST_SIZE = 'The host of this app does not accept a file of this size.';
const MEGABYTE = 1024 * 1024;
const NOT_RECEIVED = 'The file was not received completely. Please try again.';
const SERVICE_FAILED = "Files can't be reached right now. Please try again later.";
const SIGN_IN = 'You are not signed in. Sign in, then try again.';
const TOO_SLOW = 'The connection is too slow to send this file in two minutes. Try again on a faster connection.';
const UPLOAD = {isPicture: false, name: 'plan.pdf', size: 16, type: 'application/pdf', uploadId: 'u-1'};

interface OutcomeI {
    error?: unknown;
    value?: unknown;
}

const refusal = (status: number, code: string, message: string, headers?: Record<string, string>) =>
    jsonResponse({body: {code, message}, headers, status});

const uploaded = () => jsonResponse({body: {...UPLOAD, extra: 1}, status: 201});

const limit = (maxFileSizeBytes: unknown = 10 * MEGABYTE, uploadStatus = 'ALLOWED') =>
    jsonResponse({body: {maxFileSizeBytes, uploadStatus}});

const isPost = ({method}: SentRequestI) => method === 'POST';

const isMarked = ({headers}: SentRequestI) => headers['X-ByteChef-File-Upload'] === '1';

const toStep = (request: SentRequestI) => (isPost(request) ? 'bytes' : isMarked(request) ? 'renew' : 'limit');

describe('uploadFile', () => {
    let answerLimit: AnswerRequestType;
    let answerUpload: AnswerRequestType;
    let preparePicture: typeof PreparePicture.preparePicture;
    let requests: SentRequestI[];
    let steps: string[];
    let uploads: typeof Uploads;

    const pdf = (name = 'plan.pdf', size?: number) =>
        new File([size === undefined ? PDF : new Uint8Array(size)], name, {type: 'text/html'});

    const photo = () => new File([pngBytes()], 'photo.png', {type: 'image/png'});

    const redrawn = (size: number) => new File([new Uint8Array(size)], 'photo.jpg', {type: 'image/jpeg'});

    const upload = (options: Partial<UploadFileOptionsI> = {}) => {
        const outcome: OutcomeI = {};

        uploads
            .uploadFile({
                column: 'photo',
                file: pdf(),
                onProgress: (state, percent) => steps.push(`${state} ${percent}`),
                tableKey: 'requests',
                ...options,
            })
            .then(
                (value) => (outcome.value = value),
                (error: unknown) => (outcome.error = error)
            );

        return outcome;
    };

    const pass = (time: number) => vi.advanceTimersByTimeAsync(time);

    const settle = () => pass(1);

    beforeEach(async () => {
        vi.useFakeTimers();
        vi.resetModules();

        answerLimit = () => limit();
        answerUpload = uploaded;
        steps = [];

        requests = installBrowser((request) => {
            steps.push(toStep(request));

            return isPost(request) ? answerUpload(request) : answerLimit(request);
        });

        ({preparePicture} = await import('../generated/pictures/preparePicture'));

        vi.mocked(preparePicture).mockReset();

        uploads = await import('./uploads');
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    describe('one file', () => {
        it('prepares, renews the sign-in, sends the bytes and tells the percent', async () => {
            answerUpload = ({progress}) => {
                progress(1, 3);
                progress(1, 3);
                progress(3, 3);

                return uploaded();
            };

            const outcome = upload();

            await settle();

            expect(steps).toEqual(['preparing 0', 'limit', 'renew', 'sending 0', 'bytes', 'sending 33', 'sending 100']);
            expect(outcome).toEqual({value: UPLOAD});
        });

        it('asks for the limit without following redirects, and before the preparing only once per page', async () => {
            upload();

            await settle();

            upload();

            await settle();

            expect(requests.map(toStep)).toEqual(['limit', 'renew', 'bytes', 'renew', 'bytes']);
            expect(vi.mocked(fetch).mock.calls.map(([url, init]) => [url, init?.redirect, init?.credentials])).toEqual(
                Array(3).fill(['/api/files/uploads', 'manual', 'same-origin'])
            );
        });

        it('sends a Blob of its own with the names of the table, the column and the file', async () => {
            const file = pdf('Žaba 1\ud800 100%.pdf');

            upload({column: 'a&b=c', file, tableKey: 'é/x'});

            await settle();

            const request = requests.find(isPost)!;

            expect(request).toMatchObject({
                headers: {
                    'Content-Type': 'application/octet-stream',
                    'X-ByteChef-File-Name': '%C5%BDaba%201%EF%BF%BD%20100%25.pdf',
                },
                timeout: 130_000,
                url: '/api/files/uploads?key=%C3%A9%2Fx&column=a%26b%3Dc',
                via: 'xhr',
            });
            expect(request.body).toBeInstanceOf(Blob);
            expect(request.body).not.toBeInstanceOf(File);
            expect((request.body as Blob).type).toBe('application/octet-stream');
            expect([...new Uint8Array(await (request.body as Blob).arrayBuffer())]).toEqual([...PDF]);
        });

        it('prepares a photo for the limit of the server and sends what was redrawn', async () => {
            answerLimit = () => limit(2 * MEGABYTE);

            vi.mocked(preparePicture).mockResolvedValue(redrawn(5));

            const file = photo();

            upload({file, pictures: true});

            await settle();

            expect(preparePicture).toHaveBeenCalledExactlyOnceWith(
                file,
                expect.objectContaining({type: 'image/png'}),
                2 * MEGABYTE,
                expect.any(AbortSignal)
            );
            expect((requests.find(isPost)!.body as Blob).size).toBe(5);
            expect(requests.find(isPost)!.headers['X-ByteChef-File-Name']).toBe('photo.jpg');
        });
    });

    describe('what is never sent', () => {
        it('sends nothing when the place can not be removed from a photo', async () => {
            vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);

            const outcome = upload({file: photo()});

            await settle();

            expect(outcome.error).toMatchObject({
                canRetry: false,
                message: expect.stringContaining("Your browser's privacy settings keep the place from being removed"),
                name: 'FileError',
                needsSignIn: false,
            });
            expect(requests.map(toStep)).toEqual(['limit']);
        });

        it('refuses a file that is no picture in a field for pictures', async () => {
            const outcome = upload({pictures: true});

            await settle();

            expect(outcome.error).toMatchObject({
                canRetry: false,
                message: 'Please choose a JPEG or PNG picture',
                name: 'FileError',
            });
            expect(requests.some(isPost)).toBe(false);
        });

        it('refuses an empty file without any request', async () => {
            const outcome = upload({file: pdf('a.pdf', 0)});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: 'The file is empty'});
            expect(requests).toEqual([]);
        });

        it('refuses a file that is larger than the limit', async () => {
            answerLimit = () => limit(MEGABYTE);

            const outcome = upload({file: pdf('a.pdf', MEGABYTE + 1)});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: 'The file is larger than 1 MB'});
            expect(requests.some(isPost)).toBe(false);
        });

        it.each([
            [0, 'ALLOWED', 'Files cannot be uploaded on this server', false, false],
            [0, 'SIGN_IN_NEEDED', 'Files cannot be uploaded on this server', false, false],
            [5, 'SIGN_IN_NEEDED', SIGN_IN, true, true],
            [5, 'NO_SIGN_IN', "Files can't be added here, because this app has no sign-in.", false, false],
        ])('sends no bytes after the limit %s with %s', async (size, status, message, canRetry, needsSignIn) => {
            answerLimit = () => limit(size, status);

            const outcome = upload();

            await settle();

            expect(outcome.error).toMatchObject({canRetry, message, needsSignIn});
            expect(steps).toEqual(['preparing 0', 'limit']);
        });

        it('asks again before it prepares after uploads were off', async () => {
            vi.mocked(preparePicture).mockResolvedValue(redrawn(5));

            answerLimit = () => limit(0);

            upload();

            await settle();

            answerLimit = () => limit();

            const outcome = upload({file: photo()});

            await settle();

            expect(outcome.value).toEqual(UPLOAD);
            expect(vi.mocked(preparePicture).mock.calls[0]![2]).toBe(10 * MEGABYTE);
        });

        it('takes a redirect of the limit for a missing sign-in, also right before the bytes', async () => {
            answerLimit = () => opaqueRedirect();

            const firstOutcome = upload();

            await settle();

            answerLimit = (request) => (isMarked(request) ? opaqueRedirect() : limit());

            const secondOutcome = upload();

            await settle();

            for (const {error} of [firstOutcome, secondOutcome]) {
                expect(error).toMatchObject({canRetry: true, message: SIGN_IN, needsSignIn: true});
            }

            expect(requests.map(toStep)).toEqual(['limit', 'limit', 'renew']);
        });
    });

    describe('several files', () => {
        it('sends one after the other and renews the sign-in again right before the second', async () => {
            const answers: ((response: Response) => void)[] = [];

            answerUpload = () => new Promise((resolve) => answers.push(resolve));

            const firstOutcome = upload();
            const secondOutcome = upload();

            await pass(100_000);

            expect(requests.map(toStep)).toEqual(['limit', 'renew', 'bytes']);

            answers[0]!(uploaded());

            await settle();

            expect(firstOutcome.value).toEqual(UPLOAD);
            expect(requests.map(toStep)).toEqual(['limit', 'renew', 'bytes', 'renew', 'bytes']);
            expect(requests[4]!.time - requests[3]!.time).toBeLessThan(1000);

            answers[1]!(uploaded());

            await settle();

            expect(secondOutcome.value).toEqual(UPLOAD);
        });

        it('lets ten wait and refuses the eleventh, which can be tried again', async () => {
            const answers: ((response: Response) => void)[] = [];

            answerUpload = () => new Promise((resolve) => answers.push(resolve));

            const outcomes = Array.from({length: 12}, () => upload());

            await settle();

            expect(outcomes.slice(0, 11)).toEqual(Array(11).fill({}));
            expect(outcomes[11]!.error).toMatchObject({
                canRetry: true,
                message: 'Too many files are waiting to be uploaded. Try again in a moment.',
            });

            answers[0]!(uploaded());

            await settle();

            const outcome = upload();

            await settle();

            expect(outcome).toEqual({});
        });

        it('goes on with the next file after a failure', async () => {
            answerUpload = () => refusal(502, 'FILE_SERVICE_FAILED', SERVICE_FAILED);

            const firstOutcome = upload();
            const secondOutcome = upload();

            await settle();

            expect([firstOutcome.error, secondOutcome.error]).toEqual([
                expect.objectContaining({message: SERVICE_FAILED}),
                expect.objectContaining({message: SERVICE_FAILED}),
            ]);
        });
    });

    describe('a cancel', () => {
        const reason = new Error('Canceled');

        let abortController: AbortController;

        beforeEach(() => {
            abortController = new AbortController();
        });

        it('does nothing when it came first', async () => {
            abortController.abort(reason);

            const outcome = upload({signal: abortController.signal});

            await settle();

            expect(outcome.error).toBe(reason);
            expect(steps).toEqual([]);
        });

        it('ends the preparing', async () => {
            vi.mocked(preparePicture).mockImplementation(
                (_file, _header, _size, signal) =>
                    new Promise((_, reject) => signal.addEventListener('abort', () => reject(new Error('Stopped'))))
            );

            const outcome = upload({file: photo(), signal: abortController.signal});

            await settle();

            abortController.abort(reason);

            const nextOutcome = upload();

            await settle();

            expect(outcome.error).toBe(reason);
            expect(nextOutcome.value).toEqual(UPLOAD);
            expect(requests.filter(isPost)).toHaveLength(1);
        });

        it('ends the waiting without a request and leaves the turn to the next file', async () => {
            let answerFirst: (response: Response) => void = () => undefined;

            answerUpload = () => new Promise((resolve) => (answerFirst = resolve));

            upload();

            const outcome = upload({signal: abortController.signal});
            const nextOutcome = upload();

            await settle();

            const {length} = requests;

            abortController.abort(reason);

            await settle();

            expect(outcome.error).toBe(reason);
            expect(requests).toHaveLength(length);

            answerUpload = uploaded;

            answerFirst(uploaded());

            await settle();

            expect(nextOutcome.value).toEqual(UPLOAD);
        });

        it('ends the sending', async () => {
            answerUpload = () => new Promise(() => undefined);

            const outcome = upload({signal: abortController.signal});

            await settle();

            abortController.abort(reason);

            requests.find(isPost)!.progress(1, 2);

            await settle();

            expect(outcome.error).toBe(reason);
            expect(requests.find(isPost)!.signal!.aborted).toBe(true);
            expect(steps.at(-1)).toBe('bytes');
        });

        it('ends the time before a repeat', async () => {
            answerUpload = () => refusal(429, 'APP_CALL_LIMIT_EXCEEDED', BUSY, {'Retry-After': '30'});

            const outcome = upload({signal: abortController.signal});

            await settle();

            abortController.abort(reason);

            await pass(60_000);

            expect(outcome.error).toBe(reason);
            expect(requests.filter(isPost)).toHaveLength(1);
        });

        it.each([
            ['first', false],
            ['short', true],
        ])('lets the %s request for the limit finish and sends nothing after it', async (_, isHeldMarked) => {
            let answerHeld: (response: Response) => void = () => undefined;

            answerLimit = (request) =>
                isMarked(request) === isHeldMarked ? new Promise((resolve) => (answerHeld = resolve)) : limit();

            const outcome = upload({signal: abortController.signal});

            await settle();

            abortController.abort(reason);

            await settle();

            expect(outcome.error).toBe(reason);
            expect(requests.at(-1)!.signal).toBeUndefined();

            const {length} = requests;

            answerHeld(limit());

            await settle();

            expect(requests).toHaveLength(length);
        });
    });

    describe('repeats', () => {
        it('leaves the turn to the next file when a cancel came before the 429', async () => {
            const abortController = new AbortController();

            let answerHeld: (response: Response) => void = () => undefined;

            answerLimit = () => new Promise((resolve) => (answerHeld = resolve));

            upload({signal: abortController.signal});

            await settle();

            abortController.abort();

            answerLimit = () => limit();

            const nextOutcome = upload();

            answerHeld(refusal(429, 'APP_CALL_LIMIT_EXCEEDED', BUSY, {'Retry-After': '60'}));

            await settle();

            expect(nextOutcome.value).toEqual(UPLOAD);
        });

        it('sends again three times after 429, after the named time, each with a short request', async () => {
            answerUpload = () => refusal(429, 'APP_CALL_LIMIT_EXCEEDED', BUSY, {'Retry-After': '7'});

            const outcome = upload();

            await settle();

            for (let count = 1; count <= 3; count++) {
                expect(requests.filter(isPost)).toHaveLength(count);

                await pass(6998);

                expect(requests.filter(isPost)).toHaveLength(count);

                await pass(2);
            }

            await pass(100_000);

            expect(requests.map(toStep)).toEqual(['limit', ...Array(4).fill(['renew', 'bytes']).flat()]);
            expect(outcome.error).toMatchObject({canRetry: true, code: 'APP_CALL_LIMIT_EXCEEDED', message: BUSY});
        });

        it.each([
            [undefined, 1000],
            ['0', 1000],
            ['Wed, 21 Oct 2026 07:28:00 GMT', 1000],
            ['3600', 60_000],
        ])('waits a sensible time after a Retry-After of %s', async (retryAfter, time) => {
            answerUpload = () =>
                requests.filter(isPost).length > 1
                    ? uploaded()
                    : new Response('', {headers: retryAfter ? {'Retry-After': retryAfter} : {}, status: 429});

            const outcome = upload();

            await pass(time - 1);

            expect(outcome).toEqual({});

            await pass(2);

            expect(outcome.value).toEqual(UPLOAD);
        });

        it('sends once more after a token that another tab has renewed', async () => {
            answerUpload = () =>
                requests.filter(isPost).length > 1 ? uploaded() : refusal(401, 'APP_USER_TOKEN_INVALID', SIGN_IN);

            const outcome = upload();

            await settle();

            expect(outcome.value).toEqual(UPLOAD);
            expect(requests.map(toStep)).toEqual(['limit', 'renew', 'bytes', 'renew', 'bytes']);
        });

        it.each([
            ['APP_USER_TOKEN_INVALID', 2],
            ['APP_USER_REQUIRED', 1],
        ])('gives up after %s on the try number %i', async (code, count) => {
            answerUpload = () => refusal(401, code, 'Sign in to use this app');

            const outcome = upload();

            await settle();

            expect(outcome.error).toMatchObject({canRetry: true, code, message: SIGN_IN, needsSignIn: true});
            expect(requests.filter(isPost)).toHaveLength(count);
        });

        it.each([
            ['a broken connection', () => Promise.reject(new TypeError('Failed'))],
            ['a 408 of the app', () => refusal(408, 'APP_FILE_NOT_RECEIVED', 'Other')],
            ['a 400 of ByteChef', () => refusal(400, 'APP_FILE_NOT_RECEIVED', 'Other')],
            ['a 408 of the host', () => new Response('<html>', {status: 408})],
        ])('never sends again by itself after %s', async (_, answer) => {
            answerUpload = answer;

            const outcome = upload();

            await pass(100_000);

            expect(outcome.error).toMatchObject({canRetry: true, message: NOT_RECEIVED, needsSignIn: false});
            expect(requests.filter(isPost)).toHaveLength(1);
        });
    });

    describe('the limit of the host', () => {
        const tooLarge = () => new Response('Request Entity Too Large', {status: 413});

        it('prepares a photo for 4 MB, sends it once more and prepares the next one for 4 MB at once', async () => {
            answerUpload = ({body}) => ((body as Blob).size > 4 * MEGABYTE ? tooLarge() : uploaded());

            vi.mocked(preparePicture).mockImplementation(async (_file, _header, size) => redrawn(size - 1));

            const outcome = upload({file: photo()});

            await settle();

            expect(outcome.value).toEqual(UPLOAD);
            expect(steps).toEqual([
                'preparing 0',
                'limit',
                'renew',
                'sending 0',
                'bytes',
                'preparing 0',
                'renew',
                'sending 0',
                'bytes',
            ]);

            upload({file: photo()});

            await settle();

            expect(vi.mocked(preparePicture).mock.calls.map((call) => call[2])).toEqual([
                10 * MEGABYTE,
                4 * MEGABYTE,
                4 * MEGABYTE,
            ]);
            expect(requests.filter(isPost)).toHaveLength(3);
        });

        it('says that the host does not take the file when 4 MB are too much as well', async () => {
            answerUpload = tooLarge;

            vi.mocked(preparePicture).mockImplementation(async (_file, _header, size) => redrawn(size - 1));

            const outcome = upload({file: photo()});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: HOST_SIZE});
            expect(requests.filter(isPost)).toHaveLength(2);
        });

        it('says so at once for a PDF, still sends one of 5 MB that the host takes, and prepares photos for 4 MB', async () => {
            answerUpload = ({body}) =>
                (body as Blob).size > 6 * MEGABYTE
                    ? jsonResponse({body: {error: {code: '413', message: 'FUNCTION_PAYLOAD_TOO_LARGE'}}, status: 413})
                    : uploaded();

            vi.mocked(preparePicture).mockImplementation(async (_file, _header, size) => redrawn(size - 1));

            const outcome = upload({file: pdf('a.pdf', 7 * MEGABYTE)});

            await settle();

            const nextOutcome = upload({file: pdf('a.pdf', 5 * MEGABYTE)});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: HOST_SIZE});
            expect(nextOutcome.value).toEqual(UPLOAD);
            expect(requests.filter(isPost)).toHaveLength(2);

            const photoOutcome = upload({file: photo()});

            await settle();

            expect(photoOutcome.value).toEqual(UPLOAD);
            expect(vi.mocked(preparePicture).mock.calls.map((call) => call[2])).toEqual([4 * MEGABYTE]);
        });

        it('leaves a picture that stays above 4 MB to the host', async () => {
            answerUpload = tooLarge;

            vi.mocked(preparePicture).mockResolvedValue(redrawn(5 * MEGABYTE));

            for (const count of [2, 3]) {
                const outcome = upload({file: photo()});

                await settle();

                expect(outcome.error).toMatchObject({canRetry: false, message: HOST_SIZE});
                expect(requests.filter(isPost).length).toBe(count);
            }
        });

        it('still refuses a file above the limit of ByteChef before it is sent', async () => {
            answerUpload = tooLarge;

            upload({file: pdf('a.pdf', 5 * MEGABYTE)});

            await settle();

            const outcome = upload({file: pdf('a.pdf', 11 * MEGABYTE)});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: 'The file is larger than 10 MB'});
            expect(requests.filter(isPost)).toHaveLength(1);
        });

        it('keeps the text of the app for a 413 with a code, and does not take it for the host', async () => {
            answerUpload = () => refusal(413, 'APP_FILE_TOO_LARGE', 'The file is larger than 1 MB');

            vi.mocked(preparePicture).mockResolvedValue(redrawn(5 * MEGABYTE));

            const outcome = upload({file: photo()});

            await settle();

            upload({file: photo()});

            await settle();

            expect(outcome.error).toMatchObject({canRetry: false, message: 'The file is larger than 1 MB'});
            expect(vi.mocked(preparePicture).mock.calls.map((call) => call[2])).toEqual(Array(2).fill(10 * MEGABYTE));
        });
    });

    describe('errors', () => {
        const broken = new TypeError('x is not a function');

        it('gives the common text for an error that is not meant for people', async () => {
            const outcome = upload({
                onProgress: () => {
                    throw broken;
                },
            });

            await settle();

            vi.mocked(preparePicture).mockRejectedValue(broken);

            const photoOutcome = upload({file: photo()});

            await settle();

            for (const {error} of [outcome, photoOutcome]) {
                expect(error).toMatchObject({
                    canRetry: true,
                    cause: broken,
                    message: SERVICE_FAILED,
                    name: 'FileError',
                    needsSignIn: false,
                });
            }
        });

        it('gives the reason of a cancel as it is, whatever it is', async () => {
            const abortController = new AbortController();
            const outcome = upload({signal: abortController.signal});

            abortController.abort(broken);

            await settle();

            expect(outcome.error).toBe(broken);

            const lateOutcome = upload({signal: AbortSignal.abort(broken)});

            await settle();

            expect(lateOutcome.error).toBe(broken);
        });

        it.each<[string, () => Response, string, boolean, boolean]>([
            ['401 of the middleware', () => refusal(401, 'APP_USER_REQUIRED', 'Sign in'), SIGN_IN, true, true],
            ['401 of the host', () => new Response('<html>', {status: 401}), SIGN_IN, true, true],
            ['401 without a sign-in', () => refusal(401, 'NO_SIGN_IN', 'No sign-in.'), 'No sign-in.', false, false],
            ['403', () => refusal(403, 'ORIGIN_NOT_ALLOWED', 'From the app only.'), 'From the app only.', false, false],
            ['404', () => refusal(404, 'APP_FILE_NOT_FOUND', 'Does not exist'), 'Does not exist', false, false],
            [
                '403 of the middleware',
                () => new Response('Text', {status: 403}),
                'You do not have access to this app.',
                false,
                false,
            ],
            ['415', () => refusal(415, 'UNSUPPORTED_MEDIA_TYPE', 'The type'), 'The type', false, false],
            ['502', () => refusal(502, 'FILE_SERVICE_FAILED', 'Other'), SERVICE_FAILED, true, false],
            ['507', () => refusal(507, 'APP_FILE_SPACE_EXCEEDED', 'No space'), 'No space', false, false],
            ['an unknown 500', () => refusal(500, 'SECRET_THING', 'key at 10.0.0.1'), SERVICE_FAILED, true, false],
            ['a 404 of the host', () => new Response('<html>', {status: 404}), SERVICE_FAILED, true, false],
            ['a web page', () => new Response('<!doctype html>', {status: 200}), SERVICE_FAILED, true, false],
            ['another JSON', () => jsonResponse({body: {uploadId: 5}, status: 201}), SERVICE_FAILED, true, false],
            ['null', () => jsonResponse({body: null, status: 201}), SERVICE_FAILED, true, false],
        ])('gives the text for %s', async (_, answer, message, canRetry, needsSignIn) => {
            answerUpload = answer;

            const outcome = upload();

            await settle();

            expect(outcome.error).toMatchObject({canRetry, message, name: 'FileError', needsSignIn});
            expect(requests.filter(isPost)).toHaveLength(1);
        });

        it.each<[string, AnswerRequestType, string]>([
            ['a web page', () => new Response('<!doctype html>'), SERVICE_FAILED],
            ['a limit that is no number', () => limit('10'), SERVICE_FAILED],
            ['503 of the middleware', () => new Response('ByteChef could not', {status: 503}), SERVICE_FAILED],
            ['no connection', () => Promise.reject(new TypeError('Failed')), NOT_RECEIVED],
        ])('sends no bytes when the limit is %s', async (_, answer, message) => {
            answerLimit = answer;

            const outcome = upload();

            await settle();

            expect(outcome.error).toMatchObject({canRetry: true, message});
            expect(requests.map(toStep)).toEqual(['limit']);
        });

        it('gives up when the short request has no answer for 30 seconds, and frees the turn', async () => {
            answerLimit = (request) => (isMarked(request) ? new Promise(() => undefined) : limit());

            const outcome = upload();

            await pass(29_990);

            expect(outcome).toEqual({});

            await pass(20);

            expect(outcome.error).toMatchObject({canRetry: true, message: NOT_RECEIVED});

            answerLimit = () => limit();

            const nextOutcome = upload();

            await settle();

            expect(nextOutcome.value).toEqual(UPLOAD);
        });

        it.each([
            ['still moved', 120_000, TOO_SLOW],
            ['had stopped', 60_000, NOT_RECEIVED],
        ])('tells a slow connection from a broken one when the bytes %s', async (_, progressTime, message) => {
            answerUpload = () => new Promise(() => undefined);

            const outcome = upload();

            await pass(progressTime);

            requests.find(isPost)!.progress(1, 2);

            await pass(130_100 - progressTime);

            expect(outcome.error).toMatchObject({canRetry: true, message});
        });
    });
});
