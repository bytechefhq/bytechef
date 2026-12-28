import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createBrands, createJpeg, createPng, join, toBytes} from '../../shared/tests/pictureTestFiles';
import {CallError, SessionEndedError} from '../callSender';
import {FileError} from '../fileErrors';
import {type FileReaderI, createFileReader} from '../fileReader';

const MAXIMUM_BYTES = 5_242_880;
const ICON_URL = '/api/automation/internal/bytechef-app-instances/7/icon';
const NOT_LOADED = 'The picture could not be loaded';
const PICTURE = createPng(40, 30);

interface SentReadI {
    answer: (response: Response) => void;
    body: Record<string, unknown>;
    breakOff: () => void;
    init: RequestInit;
    time: number;
    url: string;
}

const toProblem = (status: number, detail?: string, headers: Record<string, string> = {}) =>
    new Response(JSON.stringify({detail}), {headers, status});

const createPlace = (index: number) => ({column: 'photo', rowId: index, tableKey: 'requests'});

describe('createFileReader', () => {
    let abortControllers: AbortController[];
    let reader: FileReaderI;
    let sentReads: SentReadI[];
    let startTime: number;

    const track = <ValueType>(load: Promise<ValueType>) => {
        const outcome: {error?: unknown; value?: ValueType} = {};

        load.then(
            (value) => (outcome.value = value),
            (error: unknown) => (outcome.error = error)
        );

        return outcome;
    };

    const createSignal = () => {
        const abortController = new AbortController();

        abortControllers.push(abortController);

        return abortController.signal;
    };

    const loadPicture = (index: number) => track(reader.loadPicture(createPlace(index), createSignal()));

    const loadIcon = () => track(reader.loadIcon(createSignal()));

    const getIconReads = () => sentReads.filter(({url}) => url === ICON_URL);

    const loadPictures = (count: number) => Array.from({length: count}, (_, index) => loadPicture(index));

    const saveFile = (index = 0) => track(reader.loadSavedFile(createPlace(index), createSignal()));

    const settle = () => vi.advanceTimersByTimeAsync(0);

    const getPictureRows = () => sentReads.filter(({body}) => body.purpose === 'SHOW').map(({body}) => body.rowId);

    beforeEach(() => {
        vi.useFakeTimers();

        abortControllers = [];
        sentReads = [];
        startTime = performance.now();

        vi.stubGlobal(
            'fetch',
            vi.fn(
                (url: string, init: RequestInit) =>
                    new Promise<Response>((resolve, reject) => {
                        init.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));

                        sentReads.push({
                            answer: resolve,
                            body: JSON.parse((init.body as string | undefined) ?? '{}'),
                            breakOff: () => reject(new TypeError('Failed to fetch')),
                            init,
                            time: performance.now() - startTime,
                            url,
                        });
                    })
            )
        );

        document.cookie = 'XSRF-TOKEN=token%2B1';

        reader = createFileReader('7');
    });

    afterEach(() => {
        reader.stop();

        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('asks for a picture to show and for a file to save, whatever else the place holds', async () => {
        const place = {...createPlace(1), extra: 1, rowId: '9007199254740993'};

        const picturePlace = {...place, purpose: 'SAVE'};
        const savedFilePlace = {...place, purpose: 'SHOW'};

        track(reader.loadPicture(picturePlace, createSignal()));
        track(reader.loadSavedFile(savedFilePlace, createSignal()));

        await settle();

        const names = {column: 'photo', key: 'requests', rowId: '9007199254740993'};

        expect(sentReads.map(({body}) => body)).toEqual([
            {...names, purpose: 'SHOW'},
            {...names, purpose: 'SAVE'},
        ]);

        for (const {init, url} of sentReads) {
            expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/files');
            expect(init).toMatchObject({
                credentials: 'same-origin',
                headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'token+1'},
                method: 'POST',
            });
        }
    });

    it('refuses an instance id that is not a number', () => {
        expect(() => createFileReader('7/../../users')).toThrow();
    });

    it('gives the bytes of a picture with its type and upright size', async () => {
        const outcome = loadPicture(1);

        sentReads[0].answer(new Response(PICTURE, {headers: {'Content-Type': 'text/html'}}));

        await settle();

        expect(outcome.value).toMatchObject({height: 30, type: 'image/png', width: 40});
        expect(new Uint8Array(outcome.value!.bytes)).toEqual(PICTURE);
    });

    it('reads a picture that arrives byte by byte', async () => {
        const jpeg = createJpeg(40, 30);

        const outcome = loadPicture(1);

        sentReads[0].answer(
            new Response(
                new ReadableStream({
                    start: (controller) => {
                        jpeg.forEach((byte) => controller.enqueue(new Uint8Array([byte])));

                        controller.close();
                    },
                })
            )
        );

        await settle();

        expect(outcome.value).toMatchObject({height: 30, type: 'image/jpeg', width: 40});
        expect(new Uint8Array(outcome.value!.bytes)).toEqual(jpeg);
    });

    it.each([
        ['a page', toBytes('<!doctype html><p>')],
        ['a GIF', join(toBytes('GIF89a'), new Uint8Array(20))],
        ['a HEIC', createBrands('heic', 'mif1')],
    ])('ends the request at the first bytes of %s', async (_, firstBytes) => {
        const cancel = vi.fn();

        const outcome = loadPicture(1);

        sentReads[0].answer(
            new Response(new ReadableStream({cancel, start: (controller) => controller.enqueue(firstBytes)}))
        );

        await settle();

        expect(outcome.error).toEqual(new FileError(NOT_LOADED, false));
        expect(cancel).toHaveBeenCalledTimes(1);
    });

    it('ends the request at 5,242,881 bytes, not before', async () => {
        const cancel = vi.fn();

        let controller: ReadableStreamDefaultController<Uint8Array>;

        const outcome = loadPicture(1);

        sentReads[0].answer(
            new Response(
                new ReadableStream({
                    cancel,
                    start: (streamController) => {
                        controller = streamController;
                    },
                })
            )
        );

        await settle();

        controller!.enqueue(join(PICTURE, new Uint8Array(MAXIMUM_BYTES - PICTURE.length)));

        await settle();

        expect(outcome).toEqual({});
        expect(cancel).not.toHaveBeenCalled();

        controller!.enqueue(new Uint8Array(1));

        await settle();

        expect(outcome.error).toEqual(new FileError(NOT_LOADED, false));
        expect(cancel).toHaveBeenCalledTimes(1);
    });

    it.each([
        ['a picture with too many pixels', createPng(4001, 4000)],
        ['a picture without a readable header', PICTURE.slice(0, 20)],
        ['nothing', new Uint8Array(0)],
        ['a few bytes', toBytes('abc')],
    ])('does not pass on %s', async (_, bytes) => {
        const outcome = loadPicture(1);

        sentReads[0].answer(new Response(bytes));

        await settle();

        expect(outcome.error).toEqual(new FileError(NOT_LOADED, false));
    });

    it('loads three pictures and one file to save side by side', async () => {
        loadPictures(5);
        saveFile(8);
        saveFile(9);

        await settle();

        expect(getPictureRows()).toEqual([0, 1, 2]);
        expect(sentReads).toHaveLength(4);

        sentReads[3].answer(new Response('file'));

        await settle();

        expect(sentReads[4].body).toMatchObject({purpose: 'SAVE', rowId: 9});

        sentReads[1].answer(new Response(PICTURE));

        await settle();

        expect(getPictureRows()).toEqual([0, 1, 2, 3]);
    });

    it('starts at most 8 pictures in a second', async () => {
        vi.mocked(fetch).mockImplementation(async (_, init) => {
            sentReads.push({
                body: JSON.parse(init!.body as string),
                time: performance.now() - startTime,
            } as SentReadI);

            return new Response(PICTURE);
        });

        loadPictures(20);

        await vi.advanceTimersByTimeAsync(3000);

        const times = sentReads.map(({time}) => Math.floor(time / 1000));

        expect([0, 1, 2].map((second) => times.filter((time) => time === second).length)).toEqual([8, 8, 4]);
    });

    it('pauses all pictures after a 429, one place included for each, but no file to save', async () => {
        const outcomes = loadPictures(5);

        await settle();

        sentReads.slice(0, 3).forEach(({answer}) => answer(toProblem(429, 'Busy', {'Retry-After': '1'})));

        await settle();

        saveFile(9);

        await settle();

        expect(sentReads[3].body).toMatchObject({purpose: 'SAVE'});

        await vi.advanceTimersByTimeAsync(1999);

        expect(getPictureRows()).toHaveLength(3);

        await vi.advanceTimersByTimeAsync(1);

        expect(getPictureRows()).toEqual([0, 1, 2, 0, 1, 2]);
        expect(outcomes).toEqual([{}, {}, {}, {}, {}]);
    });

    it('pauses 2, 4, 8 seconds, or longer when the server says so, and starts again at 2 after a success', async () => {
        vi.mocked(fetch).mockImplementation(async (_, init) => {
            const time = performance.now() - startTime;

            sentReads.push({body: JSON.parse(init!.body as string), time} as SentReadI);

            if (sentReads.length === 5) {
                return new Response(PICTURE);
            }

            return toProblem(429, 'Busy', {'Retry-After': sentReads.length === 4 ? '30' : '2'});
        });

        loadPicture(1);

        await vi.advanceTimersByTimeAsync(45_000);

        expect(sentReads.map(({time}) => time)).toEqual([0, 2000, 6000, 14_000, 44_000]);

        loadPicture(2);

        await vi.advanceTimersByTimeAsync(2000);

        expect(sentReads.slice(5).map(({time}) => time)).toEqual([45_000, 47_000]);
    });

    it('pauses at most 60 seconds by itself', async () => {
        vi.mocked(fetch).mockImplementation(async () => {
            sentReads.push({time: performance.now() - startTime} as SentReadI);

            throw new TypeError('Failed to fetch');
        });

        loadPicture(1);

        await vi.advanceTimersByTimeAsync(100_000);

        loadPicture(2);

        await vi.advanceTimersByTimeAsync(100_000);

        expect(sentReads.map(({time}) => time / 1000)).toEqual([0, 2, 6, 14, 30, 62, 122, 182]);
    });

    it.each([
        ['no answer', (read: SentReadI) => read.breakOff()],
        ['a 408', (read: SentReadI) => read.answer(toProblem(408))],
        [
            'an answer that breaks off',
            (read: SentReadI) =>
                read.answer(
                    new Response(
                        new ReadableStream({
                            pull: (controller) => controller.error(new TypeError('network error')),
                            start: (controller) => controller.enqueue(PICTURE),
                        })
                    )
                ),
        ],
    ])('pauses all pictures after %s', async (_, end) => {
        const outcomes = loadPictures(4);

        end(sentReads[0]);

        await settle();

        sentReads[1].answer(new Response(PICTURE));

        await vi.advanceTimersByTimeAsync(1999);

        expect(getPictureRows()).toEqual([0, 1, 2]);

        await vi.advanceTimersByTimeAsync(1);

        expect(getPictureRows()).toEqual([0, 1, 2, 0, 3]);
        expect(outcomes[0]).toEqual({});
    });

    it('pauses only the one picture after a 5xx, and it holds no place meanwhile', async () => {
        const outcomes = loadPictures(4);

        sentReads[0].answer(toProblem(500, 'The call failed'));

        await settle();

        expect(getPictureRows()).toEqual([0, 1, 2, 3]);

        sentReads[1].answer(new Response(PICTURE));

        await vi.advanceTimersByTimeAsync(2000);

        expect(getPictureRows()).toEqual([0, 1, 2, 3, 0]);
        expect(outcomes[0]).toEqual({});
    });

    it('goes on at once when the browser is online again', async () => {
        loadPictures(2);

        sentReads[0].breakOff();
        sentReads[1].answer(toProblem(503));

        await vi.advanceTimersByTimeAsync(500);

        expect(sentReads).toHaveLength(2);

        window.dispatchEvent(new Event('online'));

        expect(getPictureRows()).toEqual([0, 1, 0, 1]);
    });

    it('gives up a picture 2 minutes after it was asked for, running or not, and can ask again', async () => {
        const outcomes = loadPictures(4);

        await vi.advanceTimersByTimeAsync(119_999);

        expect(outcomes).toEqual([{}, {}, {}, {}]);

        await vi.advanceTimersByTimeAsync(1);

        expect(outcomes.map(({error}) => error)).toEqual(Array(4).fill(new FileError(NOT_LOADED, true)));
        expect(sentReads.every(({init}) => init.signal?.aborted)).toBe(true);
        expect(vi.getTimerCount()).toBe(0);

        loadPicture(7);

        expect(getPictureRows().at(-1)).toBe(7);
    });

    it.each([
        [400, 'The column does not exist'],
        [403, 'The app may not read this'],
        [404, 'The file was not found'],
        [409, 'The app is switched off'],
    ])('ends a picture after a %d with the text of the server', async (status, detail) => {
        const outcome = loadPicture(1);

        sentReads[0].answer(toProblem(status, detail));

        await vi.advanceTimersByTimeAsync(130_000);

        expect(outcome.error).toMatchObject({canRetry: false, message: detail});
        expect(sentReads).toHaveLength(1);
    });

    it('says that the session has ended', async () => {
        const outcome = loadPicture(1);
        const savedOutcome = saveFile();

        sentReads.forEach(({answer}) => answer(new Response('', {status: 401})));

        await settle();

        expect(outcome.error).toBeInstanceOf(SessionEndedError);
        expect(savedOutcome.error).toBeInstanceOf(SessionEndedError);
    });

    it('never sends a picture or a file that was canceled while it waited', async () => {
        loadPictures(4);
        saveFile(8);
        saveFile(9);

        abortControllers[3].abort();
        abortControllers[5].abort();

        sentReads.forEach(({answer}) => answer(new Response(PICTURE)));

        await vi.advanceTimersByTimeAsync(5000);

        expect(sentReads.map(({body}) => body.rowId)).toEqual([0, 1, 2, 8]);
    });

    it('frees the place of a picture that is canceled while it loads', async () => {
        loadPictures(4);

        abortControllers[1].abort();

        await settle();

        expect(sentReads[1].init.signal?.aborted).toBe(true);
        expect(getPictureRows()).toEqual([0, 1, 2, 3]);
    });

    it('frees the place of a file to save that is canceled', async () => {
        saveFile(8);
        saveFile(9);

        abortControllers[0].abort();

        await settle();

        expect(sentReads.map(({body}) => body.rowId)).toEqual([8, 9]);
    });

    it('refuses more than 500 open pictures and takes one again when one has ended', async () => {
        const outcomes = loadPictures(501);

        await settle();

        expect(outcomes[499]).toEqual({});
        expect(outcomes[500].error).toMatchObject({canRetry: true, message: NOT_LOADED});

        abortControllers[10].abort();

        const outcome = loadPicture(501);

        await settle();

        expect(outcome).toEqual({});
        expect(sentReads).toHaveLength(3);
    });

    it('refuses more than 10 waiting files to save and takes one again when one was sent', async () => {
        const outcomes = Array.from({length: 12}, (_, index) => saveFile(index));

        await settle();

        expect(outcomes[10]).toEqual({});
        expect(outcomes[11].error).toMatchObject({
            canRetry: true,
            message: 'Too many files are waiting to be loaded. Try again in a moment.',
        });

        sentReads[0].answer(new Response('file'));

        await settle();

        const outcome = saveFile(12);

        await settle();

        expect(outcome).toEqual({});
        expect(sentReads.map(({body}) => body.rowId)).toEqual([0, 1]);
    });

    it('gives up a file to save after 150 seconds, waits included, and loads the next one', async () => {
        const outcome = saveFile(1);

        const nextOutcome = saveFile(2);

        sentReads[0].answer(toProblem(429, 'Busy', {'Retry-After': '50'}));

        await vi.advanceTimersByTimeAsync(149_999);

        expect(outcome).toEqual({});
        expect(sentReads).toHaveLength(2);

        await vi.advanceTimersByTimeAsync(1);

        expect(outcome.error).toMatchObject({
            canRetry: true,
            message: 'The file was not received completely. Please try again.',
        });
        expect(sentReads[1].init.signal?.aborted).toBe(true);
        expect(sentReads[2].body.rowId).toBe(2);

        sentReads[2].answer(new Response('file'));

        await settle();

        expect(nextOutcome.value?.name).toBe('download');
        expect(vi.getTimerCount()).toBe(0);
    });

    it('starts the pauses at 2 seconds again after bytes that are no picture', async () => {
        loadPicture(1);

        sentReads[0].breakOff();

        await vi.advanceTimersByTimeAsync(2000);

        sentReads[1].answer(new Response('<!doctype html><p>'));

        await settle();

        loadPicture(2);

        sentReads[2].breakOff();

        await vi.advanceTimersByTimeAsync(2000);

        expect(sentReads).toHaveLength(4);
    });

    it('starts nothing after it was stopped', async () => {
        loadPictures(4);

        sentReads[0].breakOff();

        await settle();

        reader.stop();

        abortControllers.forEach((abortController) => abortController.abort());

        window.dispatchEvent(new Event('online'));

        await vi.advanceTimersByTimeAsync(130_000);

        expect(sentReads).toHaveLength(3);
        expect(vi.getTimerCount()).toBe(0);
    });

    it('waits as the server asks before it loads a file to save again, at most three times', async () => {
        const outcome = saveFile();

        for (let count = 1; count <= 4; count++) {
            expect(sentReads).toHaveLength(count);

            sentReads[count - 1].answer(toProblem(429, 'Busy', {'Retry-After': '3'}));

            await vi.advanceTimersByTimeAsync(3000);
        }

        expect(sentReads).toHaveLength(4);
        expect(outcome.error).toMatchObject({canRetry: true, message: 'Busy'});
    });

    it('gives the error of a file to save', async () => {
        const outcome = saveFile();

        sentReads[0].breakOff();

        await settle();

        expect(outcome.error).toEqual(new FileError('The file was not received completely. Please try again.', true));

        const refusedOutcome = saveFile();

        sentReads[1].answer(
            new Response(JSON.stringify({detail: 'Not allowed', errorCode: 'APP_OPERATION_NOT_ALLOWED'}), {status: 403})
        );

        await settle();

        expect(refusedOutcome.error).toBeInstanceOf(CallError);
        expect(refusedOutcome.error).toMatchObject({
            canRetry: false,
            code: 'APP_OPERATION_NOT_ALLOWED',
            message: 'Not allowed',
        });
    });

    it('never keeps the type of a file to save', async () => {
        const outcome = saveFile();

        sentReads[0].answer(
            new Response('<script>', {
                headers: {'Content-Disposition': 'attachment; filename="a.html"', 'Content-Type': 'text/html'},
            })
        );

        await settle();

        expect(outcome.value?.name).toBe('a.html');
        expect(outcome.value?.blob.type).toBe('application/octet-stream');
        expect(await outcome.value?.blob.text()).toBe('<script>');
    });

    it.each([
        ['attachment; filename="=?UTF-8?Q?=C5=BDaba.png?="; filename*=UTF-8\'\'%C5%BDaba%201.png', 'Žaba 1.png'],
        ["attachment; FileName*=utf-8'en'a%2Cb.png; filename=c.png", 'a,b.png'],
        ['attachment; filename="a \\"b\\" \\\\c.png"', 'a "b" \\c.png'],
        ['attachment; filename=plain.png', 'plain.png'],
        ['attachment; filename="a; filename*=UTF-8\'\'evil.exe"', "a; filename*=UTF-8''evil.exe"],
        ["attachment; filename*=UTF-8''%E9.png; filename=c.png", 'c.png'],
        ["attachment; filename*=ISO-8859-1''%E9.png", 'download'],
        ["attachment; filename*=UTF-8''", 'download'],
        ['attachment; filename=""', 'download'],
        ['attachment', 'download'],
        [undefined, 'download'],
    ])('takes the name from %s', async (contentDisposition, name) => {
        const outcome = saveFile();

        sentReads[0].answer(
            new Response('file', {headers: contentDisposition ? {'Content-Disposition': contentDisposition} : {}})
        );

        await settle();

        expect(outcome.value?.name).toBe(name);
    });

    describe('the icon', () => {
        it('comes from the app of the reader, in one request for all who ask', async () => {
            const outcomes = [loadIcon(), loadIcon()];

            expect(sentReads).toHaveLength(1);
            expect(sentReads[0].url).toBe(ICON_URL);
            expect(sentReads[0].init).toMatchObject({credentials: 'same-origin', method: 'GET'});
            expect(sentReads[0].init.body).toBeUndefined();

            sentReads[0].answer(new Response(PICTURE, {headers: {'Content-Type': 'text/html'}}));

            await settle();

            outcomes.push(loadIcon());

            await settle();

            expect(sentReads).toHaveLength(1);

            for (const {value} of outcomes) {
                expect(value).toMatchObject({height: 30, type: 'image/png', width: 40});
                expect(new Uint8Array(value!.bytes)).toEqual(PICTURE);
            }

            expect(new Set(outcomes.map(({value}) => value!.bytes)).size).toBe(3);
        });

        it('is still whole after the bytes of an answer were handed over', async () => {
            const outcome = loadIcon();

            sentReads[0].answer(new Response(PICTURE));

            await settle();

            structuredClone(outcome.value!.bytes, {transfer: [outcome.value!.bytes]});

            expect(outcome.value!.bytes.byteLength).toBe(0);

            const nextOutcome = loadIcon();

            await settle();

            expect(new Uint8Array(nextOutcome.value!.bytes)).toEqual(PICTURE);
        });

        it('waits for a place among the three pictures and takes only one', async () => {
            loadPictures(3);

            Array.from({length: 50}, loadIcon);

            loadPicture(3);

            expect(sentReads).toHaveLength(3);

            sentReads[0].answer(new Response(PICTURE));
            sentReads[1].answer(new Response(PICTURE));

            await settle();

            expect(sentReads).toHaveLength(5);
            expect(getIconReads()).toHaveLength(1);
            expect(getPictureRows()).toEqual([0, 1, 2, 3]);
        });

        it('leaves the 500 places of pictures but one free', async () => {
            const iconOutcomes = Array.from({length: 501}, loadIcon);

            const outcomes = loadPictures(500);

            await settle();

            expect(iconOutcomes[499]).toEqual({});
            expect(iconOutcomes[500].error).toEqual(new FileError(NOT_LOADED, true));
            expect(outcomes[498]).toEqual({});
            expect(outcomes[499].error).toEqual(new FileError(NOT_LOADED, true));

            abortControllers[0].abort();

            await settle();

            const outcome = loadIcon();

            await settle();

            expect(outcome).toEqual({});
        });

        it.each([
            [400, 'The address is wrong'],
            [403, 'You may not use this app'],
            [404, 'The app has no icon'],
            [409, 'The app is switched off'],
        ])('ends after a %d, also for those who ask later', async (status, detail) => {
            const outcome = loadIcon();

            sentReads[0].answer(toProblem(status, detail));

            await settle();

            const nextOutcome = loadIcon();

            await vi.advanceTimersByTimeAsync(130_000);

            expect(outcome.error).toMatchObject({canRetry: false, message: detail});
            expect(nextOutcome.error).toMatchObject({canRetry: false, message: detail});
            expect(sentReads).toHaveLength(1);
        });

        it('says once in the console why it could not be loaded, also when it is asked for again', async () => {
            const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

            for (let count = 0; count < 3; count++) {
                loadIcon();

                sentReads[count].answer(new Response('', {status: 401}));

                await settle();
            }

            expect(warn).toHaveBeenCalledExactlyOnceWith(
                'The icon of the app could not be loaded: Your session has ended. Sign in again.'
            );
        });

        it('says nothing in the console when those who asked are gone or the reader stops', async () => {
            const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

            const outcome = loadIcon();

            abortControllers[0].abort();

            await settle();

            expect(outcome.error).toBeDefined();

            reader.stop();

            await settle();

            expect(warn).not.toHaveBeenCalled();
        });

        it('is asked for again after the session has ended', async () => {
            const outcome = loadIcon();

            sentReads[0].answer(new Response('', {status: 401}));

            await settle();

            expect(outcome.error).toBeInstanceOf(SessionEndedError);

            const nextOutcome = loadIcon();

            sentReads[1].answer(new Response(PICTURE));

            await settle();

            expect(nextOutcome.value).toMatchObject({height: 30, width: 40});
        });

        it('pauses with all pictures after a 429, then loads', async () => {
            const outcomes = [loadIcon(), loadIcon()];

            sentReads[0].answer(toProblem(429, 'Busy', {'Retry-After': '1'}));

            await settle();

            loadPicture(1);

            await vi.advanceTimersByTimeAsync(1999);

            expect(sentReads).toHaveLength(1);

            await vi.advanceTimersByTimeAsync(1);

            expect(getIconReads()).toHaveLength(2);
            expect(getPictureRows()).toEqual([1]);

            sentReads[1].answer(new Response(PICTURE));

            await settle();

            expect(outcomes.map(({value}) => value?.width)).toEqual([40, 40]);
        });

        it('is refused while 500 pictures are open and can be asked for again', async () => {
            loadPictures(500);

            const outcome = loadIcon();

            await settle();

            expect(outcome.error).toEqual(new FileError(NOT_LOADED, true));

            abortControllers[10].abort();

            await settle();

            const nextOutcome = loadIcon();

            await settle();

            expect(nextOutcome).toEqual({});

            abortControllers.slice(0, 500).forEach((abortController) => abortController.abort());

            await vi.advanceTimersByTimeAsync(1000);

            expect(getIconReads()).toHaveLength(1);

            getIconReads()[0].answer(new Response(PICTURE));

            await settle();

            expect(nextOutcome.value).toMatchObject({width: 40});
        });

        it('pauses alone after a broken connection while the pictures go on', async () => {
            const outcome = loadIcon();

            sentReads[0].breakOff();

            await settle();

            loadPictures(4);

            expect(getPictureRows()).toEqual([0, 1, 2]);

            sentReads[1].answer(new Response(PICTURE));

            await settle();

            expect(getPictureRows()).toEqual([0, 1, 2, 3]);

            sentReads[2].answer(new Response(PICTURE));

            await vi.advanceTimersByTimeAsync(1999);

            expect(getIconReads()).toHaveLength(1);

            await vi.advanceTimersByTimeAsync(1);

            expect(getIconReads()).toHaveLength(2);

            getIconReads()[1].breakOff();

            await vi.advanceTimersByTimeAsync(3999);

            expect(getIconReads()).toHaveLength(2);

            await vi.advanceTimersByTimeAsync(1);

            getIconReads()[2].answer(new Response(PICTURE));

            await settle();

            expect(outcome.value).toMatchObject({width: 40});
        });

        it('is asked for at most 8 times in a second after the session has ended', async () => {
            vi.mocked(fetch).mockImplementation(async () => {
                sentReads.push({time: performance.now() - startTime} as SentReadI);

                return new Response('', {status: 401});
            });

            for (let count = 0; count < 100; count++) {
                loadIcon();

                await vi.advanceTimersByTimeAsync(25);
            }

            const times = sentReads.map(({time}) => time);

            expect(times.length).toBeGreaterThan(16);

            for (const time of times) {
                expect(times.filter((otherTime) => otherTime >= time && otherTime < time + 1000).length).toBeLessThan(
                    9
                );
            }
        });

        it('pauses alone after a 5xx, then loads', async () => {
            const outcome = loadIcon();

            sentReads[0].answer(toProblem(500));

            await settle();

            loadPicture(1);

            expect(getPictureRows()).toEqual([1]);

            await vi.advanceTimersByTimeAsync(2000);

            expect(getIconReads()).toHaveLength(2);

            getIconReads()[1].answer(new Response(PICTURE));

            await settle();

            expect(outcome.value).toMatchObject({width: 40});
        });

        it('is given up after 2 minutes and can be asked for again', async () => {
            const outcome = loadIcon();

            await vi.advanceTimersByTimeAsync(120_000);

            expect(outcome.error).toEqual(new FileError(NOT_LOADED, true));
            expect(sentReads[0].init.signal?.aborted).toBe(true);

            const nextOutcome = loadIcon();

            sentReads[1].answer(new Response(PICTURE));

            await settle();

            expect(nextOutcome.value).toMatchObject({width: 40});
        });

        it.each([
            ['more than 16,000,000 pixels', createPng(4001, 4000)],
            ['a page', toBytes('<!doctype html><p>')],
        ])('is refused once and for all when it is %s', async (_, bytes) => {
            const outcome = loadIcon();

            sentReads[0].answer(new Response(bytes));

            await settle();

            const nextOutcome = loadIcon();

            await settle();

            expect(bytes.length).toBeLessThan(262_144);
            expect(outcome).toEqual({error: new FileError(NOT_LOADED, false)});
            expect(nextOutcome).toEqual({error: new FileError(NOT_LOADED, false)});
            expect(sentReads).toHaveLength(1);
        });

        it('goes on loading when those who asked cancel, and does not start again', async () => {
            const outcomes = Array.from({length: 20}, () => {
                const outcome = loadIcon();

                abortControllers.at(-1)!.abort();

                return outcome;
            });

            await settle();

            expect(outcomes.map(({error}) => (error as Error).name)).toEqual(Array(20).fill('AbortError'));
            expect(sentReads).toHaveLength(1);
            expect(sentReads[0].init.signal?.aborted).toBe(false);

            sentReads[0].answer(new Response(PICTURE));

            await settle();

            const outcome = loadIcon();

            await settle();

            expect(outcome.value).toMatchObject({width: 40});
            expect(sentReads).toHaveLength(1);
        });

        it('ends when the reader stops, also in a pause', async () => {
            const outcome = loadIcon();

            reader.stop();

            await settle();

            expect(outcome.error).toMatchObject({name: 'AbortError'});
            expect(sentReads[0].init.signal?.aborted).toBe(true);
            expect(vi.getTimerCount()).toBe(0);

            reader = createFileReader('7');

            loadIcon();

            sentReads[1].answer(toProblem(500));

            await settle();

            reader.stop();

            await vi.advanceTimersByTimeAsync(130_000);

            expect(sentReads).toHaveLength(2);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('is not kept for the reader of another app', async () => {
            loadIcon();

            sentReads[0].answer(new Response(PICTURE));

            await settle();

            reader.stop();

            reader = createFileReader('8');

            const outcome = loadIcon();

            expect(sentReads[1].url).toBe('/api/automation/internal/bytechef-app-instances/8/icon');

            sentReads[1].answer(new Response(createPng(5, 6)));

            await settle();

            expect(outcome.value).toMatchObject({height: 6, width: 5});
        });
    });
});
