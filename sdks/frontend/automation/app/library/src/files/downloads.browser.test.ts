// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type AnswerRequestType, installBrowser, opaqueRedirect, type SentRequestI} from '../test/fakeBrowser';
import {jsonResponse} from '../test/mockFetch';
import {HTML, PDF, SVG} from '../test/pictureFiles';
import type * as Downloads from './downloads';

const NOT_RECEIVED = 'The file was not received completely. Please try again.';
const SIGN_IN = 'You are not signed in. Sign in, then try again.';

interface ClickI {
    link: HTMLAnchorElement;
}

const refusal = (status: number, code: string, message = 'Text', headers?: Record<string, string>) =>
    jsonResponse({body: {code, message}, headers, status});

const file = (
    bytes: Uint8Array<ArrayBuffer>,
    type = 'application/octet-stream',
    contentDisposition = 'attachment; filename="plan.pdf"'
) => new Response(bytes, {headers: {'content-disposition': contentDisposition, 'content-type': type}});

describe('downloadFile', () => {
    let answer: AnswerRequestType;
    let blobs: Blob[];
    let clicks: ClickI[];
    let open: ReturnType<typeof vi.fn>;
    let requests: SentRequestI[];
    let revoke: ReturnType<typeof vi.fn>;
    let downloads: typeof Downloads;

    const download = (signal?: AbortSignal) => {
        const outcome: {error?: unknown; isDownloaded?: boolean} = {};

        downloads.downloadFile({column: 'plan', rowId: 7, signal, tableKey: 'requests'}).then(
            () => (outcome.isDownloaded = true),
            (error: unknown) => (outcome.error = error)
        );

        return outcome;
    };

    const pass = (time: number) => vi.advanceTimersByTimeAsync(time);

    const settle = () => pass(0);

    beforeEach(async () => {
        vi.useFakeTimers();
        vi.resetModules();

        blobs = [];
        clicks = [];
        open = vi.fn();
        revoke = vi.fn();

        vi.stubGlobal('open', open);

        URL.createObjectURL = (blob: Blob) => `blob:app/${blobs.push(blob)}`;
        URL.revokeObjectURL = revoke as typeof URL.revokeObjectURL;

        vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
            clicks.push({link: this});
        });

        requests = installBrowser((request) => answer(request));

        downloads = await import('./downloads');
    });

    afterEach(() => {
        Reflect.deleteProperty(URL, 'createObjectURL');
        Reflect.deleteProperty(URL, 'revokeObjectURL');

        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    it('asks for a file to save', async () => {
        answer = () => file(PDF);

        const outcome = download();

        await settle();

        expect(outcome).toEqual({isDownloaded: true});
        expect(requests).toHaveLength(1);
        expect(requests[0]).toMatchObject({credentials: 'same-origin', method: 'POST', url: '/api/files/content'});
        expect(JSON.parse(requests[0]!.body as string)).toEqual({
            column: 'plan',
            key: 'requests',
            purpose: 'SAVE',
            rowId: 7,
        });
        expect(vi.mocked(fetch).mock.calls[0]![1]!.redirect).toBe('manual');
    });

    it.each([
        ['a web page', HTML, 'text/html', 'page.html'],
        ['an SVG', SVG, 'image/svg+xml', 'drawing.svg'],
    ])('offers %s as bytes to save and never opens it', async (_, bytes, type, name) => {
        answer = () => file(bytes, type, `attachment; filename="${name}"`);

        download();

        await settle();

        expect(blobs[0]!.type).toBe('application/octet-stream');
        expect([...new Uint8Array(await blobs[0]!.arrayBuffer())]).toEqual([...bytes]);

        const [{link}] = clicks as [ClickI];

        expect(clicks).toHaveLength(1);
        expect(link.getAttribute('href')).toBe('blob:app/1');
        expect(link.getAttribute('download')).toBe(name);
        expect(link.hasAttribute('target')).toBe(false);
        expect(link.isConnected).toBe(false);
        expect(open).not.toHaveBeenCalled();
    });

    it('releases the address a minute after the click', async () => {
        answer = () => file(PDF);

        download();

        await pass(59_999);

        expect(revoke).not.toHaveBeenCalled();

        await pass(1);

        expect(revoke).toHaveBeenCalledExactlyOnceWith('blob:app/1');
    });

    it.each([
        [`attachment; filename="x.pdf"; filename*=UTF-8''%C5%BDaba%201.pdf`, 'Žaba 1.pdf'],
        [`attachment; filename*=UTF-8''%C5%BDaba.pdf; filename="x.pdf"`, 'Žaba.pdf'],
        [`attachment; filename="x.pdf"; filename*=UTF-8''%ZZ`, 'x.pdf'],
        ['attachment; filename="a \\"b\\"; c.pdf"', 'a _b_; c.pdf'],
        ['attachment; filename=plain.pdf', 'plain.pdf'],
        ['attachment', 'download'],
        ['attachment; filename=""', 'download'],
        [`attachment; filename*=UTF-8''ann%E2%80%AEfdp.exe`, 'annfdp.exe'],
        [`attachment; filename*=UTF-8''..%2F..%5Ca%0A.pdf`, '_.._a.pdf'],
        ['attachment; filename="CON.pdf"', '_CON.pdf'],
        ['attachment; filename=".htaccess"', 'htaccess'],
        ['attachment; filename="report.pdf. . "', 'report.pdf'],
        [`attachment; filename*=UTF-8''%E3%85%A4%C2%AD`, 'download'],
        [`attachment; filename*=UTF-8''photo.jpg%C2%A0%E2%80%83%20.exe`, 'photo.jpg .exe'],
        [`attachment; filename="${'a'.repeat(200)}.pdf"`, `${'a'.repeat(96)}.pdf`],
    ])('reads the name from %s', async (contentDisposition, name) => {
        answer = () => file(PDF, undefined, contentDisposition);

        download();

        await settle();

        expect(clicks[0]!.link.download).toBe(name);
    });

    it.each(['inline; filename="a.html"', ''])('saves nothing that comes with "%s"', async (contentDisposition) => {
        answer = () => file(HTML, 'text/html', contentDisposition);

        const outcome = download();

        await settle();

        expect(outcome.error).toMatchObject({
            canRetry: true,
            message: "Files can't be reached right now. Please try again later.",
        });
        expect(clicks).toEqual([]);
    });

    it('tries again three times after 429 and once after an ended token', async () => {
        answer = () => refusal(429, 'APP_CALL_LIMIT_EXCEEDED', 'Busy', {'retry-after': '2'});

        const busyOutcome = download();

        await pass(6000);

        expect(requests).toHaveLength(4);
        expect(busyOutcome.error).toMatchObject({canRetry: true, message: 'Busy'});

        answer = () => (requests.length === 6 ? file(PDF) : refusal(401, 'APP_USER_TOKEN_INVALID'));

        const outcome = download();

        await settle();

        expect(requests).toHaveLength(6);
        expect(outcome).toEqual({isDownloaded: true});
    });

    it.each<[string, () => Promise<Response> | Response, string, boolean, boolean]>([
        [
            '404',
            () => refusal(404, 'APP_FILE_NOT_FOUND', 'The file does not exist'),
            'The file does not exist',
            false,
            false,
        ],
        ['401', () => refusal(401, 'APP_USER_REQUIRED'), SIGN_IN, true, true],
        ['a redirect', () => opaqueRedirect(), SIGN_IN, true, true],
        ['no connection', () => Promise.reject(new TypeError('Failed')), NOT_RECEIVED, true, false],
        [
            'an answer that breaks off',
            () =>
                new Response(new ReadableStream({pull: (controller) => controller.error(new TypeError('network'))}), {
                    headers: {'content-disposition': 'attachment'},
                }),
            NOT_RECEIVED,
            true,
            false,
        ],
    ])('gives the text for %s and saves nothing', async (_, answerOnce, message, canRetry, needsSignIn) => {
        answer = answerOnce;

        const outcome = download();

        await settle();

        expect(outcome.error).toMatchObject({canRetry, message, name: 'FileError', needsSignIn});
        expect(requests).toHaveLength(1);
        expect(clicks).toEqual([]);
    });

    it('downloads one file after the other, lets ten wait and gives up after 150 seconds', async () => {
        answer = () => new Promise(() => undefined);

        const outcomes = Array.from({length: 12}, () => download());

        await settle();

        expect(requests).toHaveLength(1);
        expect(outcomes[10]).toEqual({});
        expect(outcomes[11]!.error).toMatchObject({canRetry: true});

        await pass(150_000);

        expect(outcomes[0]!.error).toMatchObject({canRetry: true, message: NOT_RECEIVED});
        expect(requests[0]!.signal!.aborted).toBe(false);

        await pass(29_999);

        expect(requests).toHaveLength(1);

        await pass(1);

        expect(requests[0]!.signal!.aborted).toBe(true);
        expect(requests).toHaveLength(2);
        expect(outcomes[1]).toEqual({});
    });

    it.each([
        ['when the headers arrive', true],
        ['after 30 seconds without them', false],
    ])('answers a cancel at once and starts the next file %s', async (_, answersHeaders) => {
        let answerHeld: (response: Response) => void = () => undefined;

        answer = () => new Promise((resolve) => (answerHeld = resolve));

        const abortController = new AbortController();
        const reason = new Error('Canceled');
        const outcome = download(abortController.signal);

        const nextOutcome = download();

        await settle();

        abortController.abort(reason);

        await settle();

        expect(outcome.error).toBe(reason);
        expect(requests).toHaveLength(1);
        expect(requests[0]!.signal!.aborted).toBe(false);

        answer = () => file(PDF);

        if (answersHeaders) {
            answerHeld(file(PDF));
        } else {
            await pass(29_999);

            expect(requests).toHaveLength(1);
        }

        await pass(1);

        expect(requests).toHaveLength(2);
        expect(requests[0]!.signal!.aborted).toBe(true);
        expect(nextOutcome).toEqual({isDownloaded: true});
        expect(clicks).toHaveLength(1);
    });

    it('starts the next file at once after a cancel while the bytes arrive', async () => {
        answer = () =>
            requests.length === 1
                ? new Response(new ReadableStream(), {headers: {'content-disposition': 'attachment'}})
                : file(PDF);

        const abortController = new AbortController();
        const reason = new Error('Canceled');
        const outcome = download(abortController.signal);

        const nextOutcome = download();

        await settle();

        expect(requests).toHaveLength(1);

        abortController.abort(reason);

        await settle();

        expect(outcome.error).toBe(reason);
        expect(requests).toHaveLength(2);
        expect(nextOutcome).toEqual({isDownloaded: true});
    });

    it.each([
        ['a file', () => file(PDF), {isDownloaded: true}],
        [
            'a refusal',
            () => refusal(404, 'APP_FILE_NOT_FOUND', 'The file does not exist'),
            {error: expect.objectContaining({name: 'FileError'}) as unknown},
        ],
    ])('leaves no listener on the signal of the caller after %s', async (_, answerOnce, expected) => {
        answer = answerOnce;

        const {signal} = new AbortController();

        const addListener = vi.spyOn(signal, 'addEventListener');
        const removeListener = vi.spyOn(signal, 'removeEventListener');

        const outcome = download(signal);

        await settle();

        expect(outcome).toEqual(expected);
        expect(addListener).toHaveBeenCalledOnce();
        expect(removeListener).toHaveBeenCalledExactlyOnceWith('abort', addListener.mock.calls[0]![1]);
    });

    it('gives the common text for an error that is not meant for people, but the reason of a cancel as it is', async () => {
        const broken = new TypeError('x is not a function');

        answer = () => file(PDF);

        URL.createObjectURL = () => {
            throw broken;
        };

        const outcome = download();

        await settle();

        expect(outcome.error).toMatchObject({
            canRetry: true,
            cause: broken,
            message: "Files can't be reached right now. Please try again later.",
            name: 'FileError',
        });

        const canceledOutcome = download(AbortSignal.abort(broken));

        await settle();

        expect(canceledOutcome.error).toBe(broken);
    });

    it('saves nothing after a cancel', async () => {
        let answerHeld: (response: Response) => void = () => undefined;

        answer = () => new Promise((resolve) => (answerHeld = resolve));

        const abortController = new AbortController();
        const reason = new Error('Canceled');
        const outcome = download(abortController.signal);

        await settle();

        abortController.abort(reason);

        answerHeld(file(PDF));

        await settle();

        expect(outcome).toEqual({error: reason});
        expect(clicks).toEqual([]);
        expect(blobs).toEqual([]);
    });
});
