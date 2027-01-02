import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {CallError, SessionEndedError, UnreachableError} from '../callSender';
import {postPreviewReport} from '../postPreviewReport';
import {type PreviewReportI, type PreviewReportsI, type PreviewRunI, createPreviewReports} from '../previewReports';

const SHA_256 = 'a'.repeat(64);

describe('createPreviewReports', () => {
    let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;
    let previewReports: PreviewReportsI;
    let previewRun: PreviewRunI;

    const getReports = () => fetchMock.mock.calls.map(([, init]) => JSON.parse(init!.body as string) as PreviewReportI);

    const getStates = () => getReports().map(({state}) => state);

    const reportError = (message: string) => previewRun.reportError({kind: 'error', message, where: 'event'});

    const settle = () => vi.advanceTimersByTimeAsync(0);

    beforeEach(() => {
        vi.useFakeTimers();

        document.cookie = 'XSRF-TOKEN=token%2B1';

        fetchMock = vi.fn<typeof fetch>(async () => new Response(null, {status: 204}));

        vi.stubGlobal('fetch', fetchMock);

        previewReports = createPreviewReports((report) => postPreviewReport('7', report));

        previewRun = previewReports.open(SHA_256);
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('sends RUNNING at once and only once, with the token against forged requests', async () => {
        previewRun.reportRendered();

        expect(getReports()).toEqual([{errors: [], sha256: SHA_256, state: 'RUNNING'}]);

        const [url, init] = fetchMock.mock.calls[0];

        expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/preview-reports');
        expect(init).toMatchObject({
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'token+1'},
            method: 'POST',
        });

        await settle();

        previewRun.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('sends that the preview asks the person, and afresh what the started app does', async () => {
        previewRun.reportAsking();

        expect(getReports()).toEqual([{errors: [], sha256: SHA_256, state: 'ASKING'}]);

        await settle();

        previewReports.open(SHA_256).reportRendered();

        expect(getStates()).toEqual(['ASKING', 'RUNNING']);
    });

    it('sends a compile error with its line and column', () => {
        previewRun.reportCompileError({column: 23, error: 'Expected a closing tag', line: 4});

        expect(getReports()).toEqual([
            {
                errors: [{column: 23, detail: 'Expected a closing tag', line: 4, place: 'COMPILE'}],
                sha256: SHA_256,
                state: 'FAILED',
            },
        ]);
    });

    it('sends FAILED for a later error', async () => {
        previewRun.reportRendered();

        await settle();

        reportError('Broken');

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });

    it('never sends RUNNING for a run that already failed', async () => {
        reportError('Broken');

        previewRun.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getStates()).toEqual(['FAILED']);
    });

    it.each([
        ['the same source', SHA_256],
        ['another source', 'b'.repeat(64)],
    ])('starts afresh for a new run of %s', async (name, sha256) => {
        reportError('Broken');

        await settle();

        reportError('Broken again');

        const newRun = previewReports.open(sha256);

        reportError('Too late');

        previewRun.reportEnd({type: 'overflow'});

        newRun.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getReports().slice(1)).toEqual([{errors: [], sha256, state: 'RUNNING'}]);

        newRun.reportCallError(new CallError('Refused'));

        expect(getReports().at(-1)).toEqual({
            errors: [{detail: 'Refused', place: 'CALL'}],
            sha256,
            state: 'FAILED',
        });
    });

    it('sends nothing more after it is closed, neither collected errors nor late ones', async () => {
        reportError('Broken');

        await settle();

        reportError('Broken again');

        previewReports.close();

        reportError('Too late');

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('drops a report that waits for the one before when it is closed', async () => {
        let answer: (response: Response) => void = () => undefined;

        fetchMock.mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)));

        previewRun.reportRendered();

        reportError('Broken');

        previewReports.close();

        answer(new Response(null, {status: 503}));

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getStates()).toEqual(['RUNNING']);
    });

    it('does not send a failed report again after it is closed', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        previewRun.reportRendered();

        await settle();

        previewReports.close();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('can be opened again after it was closed', () => {
        previewReports.close();
        previewReports.open(SHA_256).reportRendered();

        expect(getStates()).toEqual(['RUNNING']);
    });

    it.each([
        ['a network error', () => Promise.reject(new TypeError('Failed to fetch'))],
        ['an error of the server', () => Promise.resolve(new Response(null, {status: 503}))],
    ])('sends a report once more after %s, and only once', async (name, answerReport) => {
        fetchMock.mockImplementation(answerReport);

        reportError('Broken');

        await settle();

        expect(fetchMock).toHaveBeenCalledTimes(1);

        await vi.advanceTimersByTimeAsync(2000);

        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(getReports()[1]).toEqual(getReports()[0]);

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it.each([400, 401, 403, 404, 413])('does not send a report again after status %i', async (status) => {
        const warnSpy = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        fetchMock.mockImplementation(async () => new Response('secret detail', {status}));

        previewRun.reportRendered();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(warnSpy.mock.calls).toEqual([[`The server refused a report of the preview with status ${status}.`]]);

        warnSpy.mockRestore();
    });

    it('does not send a failed report again once a newer one has taken its place', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        previewRun.reportRendered();

        await settle();

        reportError('Broken');

        await vi.advanceTimersByTimeAsync(60_000);

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });

    it('adds a failed workflow run once, however often the app asks for it', async () => {
        for (let index = 0; index < 5; index++) {
            previewRun.reportCallError(new CallError('The workflow failed. Run id: run-1', 'WORKFLOW_FAILED'));

            await vi.advanceTimersByTimeAsync(6000);
        }

        expect(getReports()).toEqual([
            {
                errors: [{code: 'WORKFLOW_FAILED', detail: 'The workflow failed. Run id: run-1', place: 'CALL'}],
                sha256: SHA_256,
                state: 'FAILED',
            },
        ]);
    });

    it('sends the newest report only after the one before was answered', async () => {
        let answer: (response: Response) => void = () => undefined;

        fetchMock.mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)));

        previewRun.reportRendered();

        reportError('Broken');

        previewRun.reportEnd({budget: 'layout', type: 'budget'});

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

            previewRun.reportCallError(new CallError(`Refused ${index}`));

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
        previewRun.reportError(report);

        expect(getReports()[0].errors).toEqual([error]);
    });

    it('sends a failed call with the code of the server', () => {
        previewRun.reportCallError(new CallError('Access denied', 'ACCESS_DENIED'));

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
            previewRun.reportCallError(error);

            expect(fetchMock).not.toHaveBeenCalled();
        }
    );

    it('names the limit that ended the app, also after many errors', async () => {
        for (let index = 0; index < 20; index++) {
            reportError(`Broken ${index}`);
        }

        await settle();

        previewRun.reportEnd({type: 'unresponsive'});

        const {errors, state} = getReports().at(-1)!;

        expect(state).toBe('ENDED');
        expect(errors).toHaveLength(10);
        expect(errors.at(-1)).toEqual({code: 'unresponsive', place: 'BUDGET'});

        await vi.advanceTimersByTimeAsync(60_000);

        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('sends the next report after one that failed', async () => {
        fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        previewRun.reportRendered();

        await settle();

        reportError('Broken');

        expect(getStates()).toEqual(['RUNNING', 'FAILED']);
    });

    it('gives up a report that is not answered and sends it once more', async () => {
        fetchMock.mockImplementation(
            (_, init) =>
                new Promise((_resolve, reject) =>
                    init!.signal!.addEventListener('abort', () => reject(new Error('Aborted')))
                )
        );

        previewRun.reportRendered();

        await vi.advanceTimersByTimeAsync(10_000);

        expect(fetchMock).toHaveBeenCalledTimes(1);

        await vi.advanceTimersByTimeAsync(2000);

        expect(getStates()).toEqual(['RUNNING', 'RUNNING']);

        reportError('Broken');

        await vi.advanceTimersByTimeAsync(10_000);

        expect(getStates()).toEqual(['RUNNING', 'RUNNING', 'FAILED']);
    });
});
