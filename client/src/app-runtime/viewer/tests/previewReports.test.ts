import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {CallError, SessionEndedError, UnreachableError} from '../callSender';
import {type PreviewReportI, type PreviewReportsI, createPreviewReports} from '../previewReports';

const SHA_256 = 'a'.repeat(64);

describe('createPreviewReports', () => {
    let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;
    let previewReports: PreviewReportsI;

    const getReports = () => fetchMock.mock.calls.map(([, init]) => JSON.parse(init!.body as string) as PreviewReportI);

    const getStates = () => getReports().map(({state}) => state);

    const reportError = (message: string) => previewReports.reportError({kind: 'error', message, where: 'event'});

    const settle = () => vi.advanceTimersByTimeAsync(0);

    beforeEach(() => {
        vi.useFakeTimers();

        document.cookie = 'XSRF-TOKEN=token%2B1';

        fetchMock = vi.fn<typeof fetch>(async () => new Response(null, {status: 204}));

        vi.stubGlobal('fetch', fetchMock);

        previewReports = createPreviewReports('7');

        previewReports.open(SHA_256);
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('sends RUNNING at once and only once, with the token against forged requests', async () => {
        previewReports.reportRendered();

        expect(getReports()).toEqual([{errors: [], sha256: SHA_256, state: 'RUNNING'}]);

        const [url, init] = fetchMock.mock.calls[0];

        expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/preview-reports');
        expect(init).toMatchObject({
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'token+1'},
            method: 'POST',
        });

        await settle();

        previewReports.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('sends a compile error with its line and column', () => {
        previewReports.reportCompileError({column: 23, error: 'Expected a closing tag', line: 4});

        expect(getReports()).toEqual([
            {
                errors: [{column: 23, detail: 'Expected a closing tag', line: 4, place: 'COMPILE'}],
                sha256: SHA_256,
                state: 'FAILED',
            },
        ]);
    });

    it('sends FAILED for a later error', async () => {
        previewReports.reportRendered();

        await settle();

        reportError('Broken');

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });

    it('never sends RUNNING for a source that already failed', async () => {
        reportError('Broken');
        previewReports.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getStates()).toEqual(['FAILED']);

        previewReports.open(SHA_256);
        previewReports.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getStates()).toEqual(['FAILED']);
    });

    it('starts afresh for another source', async () => {
        reportError('Broken');

        await settle();

        reportError('Broken again');

        previewReports.open('b'.repeat(64));
        previewReports.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getReports().slice(1)).toEqual([{errors: [], sha256: 'b'.repeat(64), state: 'RUNNING'}]);
    });

    it('sends the newest report only after the one before was answered', async () => {
        let answer: (response: Response) => void = () => undefined;

        fetchMock.mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)));

        previewReports.reportRendered();

        reportError('Broken');

        previewReports.reportEnd({budget: 'layout', type: 'budget'});

        await vi.advanceTimersByTimeAsync(5000);

        expect(getStates()).toEqual(['RUNNING']);

        answer(new Response(null, {status: 204}));

        await settle();

        expect(getStates()).toEqual(['RUNNING', 'ENDED']);
    });

    it('collects further errors and sends them together', async () => {
        reportError('Broken 0');

        for (let index = 1; index <= 4; index++) {
            await vi.advanceTimersByTimeAsync(100);

            reportError(`Broken ${index}`);
        }

        expect(fetchMock).toHaveBeenCalledTimes(1);

        await vi.advanceTimersByTimeAsync(5000);

        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(getReports()[1].errors.map(({detail}) => detail)).toEqual([
            'Broken 0',
            'Broken 1',
            'Broken 2',
            'Broken 3',
            'Broken 4',
        ]);
    });

    it('does not flood the server when an app fails in a loop', async () => {
        for (let index = 0; index < 3000; index++) {
            reportError(`Broken ${index}`);
            reportError('Broken again');

            previewReports.reportCallError(new CallError(`Refused ${index}`));

            await vi.advanceTimersByTimeAsync(20);
        }

        expect(fetchMock.mock.calls.length).toBeLessThanOrEqual(3);
        expect(getReports().at(-1)!.errors).toHaveLength(10);
    });

    it.each([
        [{kind: 'error', line: 17, message: 'x', where: 'render'} as const, {detail: 'x', line: 17, place: 'RENDER'}],
        [{kind: 'renderError', message: 'x'} as const, {detail: 'x', place: 'RENDER'}],
        [{kind: 'error', message: 'x', where: 'promise'} as const, {code: 'promise', detail: 'x', place: 'RUNTIME'}],
        [{kind: 'error', message: 'x'} as const, {detail: 'x', place: 'RUNTIME'}],
    ])('names the place of %j', (report, error) => {
        previewReports.reportError(report);

        expect(getReports()[0].errors).toEqual([error]);
    });

    it('sends a failed call with the code of the server', () => {
        previewReports.reportCallError(new CallError('Access denied', 'ACCESS_DENIED'));

        expect(getReports()).toEqual([
            {
                errors: [{code: 'ACCESS_DENIED', detail: 'Access denied', place: 'CALL'}],
                sha256: SHA_256,
                state: 'FAILED',
            },
        ]);
    });

    it.each([new SessionEndedError('Your session has ended.'), new UnreachableError('Not reached.')])(
        'does not blame the app for %s',
        (error) => {
            previewReports.reportCallError(error);

            expect(fetchMock).not.toHaveBeenCalled();
        }
    );

    it('names the limit that ended the app, also after many errors', async () => {
        for (let index = 0; index < 20; index++) {
            reportError(`Broken ${index}`);
        }

        await settle();

        previewReports.reportEnd({type: 'unresponsive'});

        const {errors, state} = getReports().at(-1)!;

        expect(state).toBe('ENDED');
        expect(errors).toHaveLength(10);
        expect(errors.at(-1)).toEqual({code: 'unresponsive', place: 'BUDGET'});

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('sends the next report after one that failed', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        previewReports.reportRendered();

        await settle();

        reportError('Broken');

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });

    it('gives up a report that is not answered', async () => {
        fetchMock.mockImplementationOnce(
            (_, init) =>
                new Promise((_resolve, reject) =>
                    init!.signal!.addEventListener('abort', () => reject(new Error('Aborted')))
                )
        );

        previewReports.reportRendered();

        reportError('Broken');

        await vi.advanceTimersByTimeAsync(10_000);

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });
});
