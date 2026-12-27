import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {PictureError, preparePicture} from '../../shared/preparePicture';
import {createBrands, createExif, createJpeg, createPng, toBytes} from '../../shared/tests/pictureTestFiles';
import {type FileTransfersI, createFileTransfers} from '../fileTransfers';
import {FakeUploadRequest} from './fakeUploadRequest';

import type {CallError} from '../callSender';
import type {DownloadFileI} from '../downloadFile';

vi.mock('../../shared/preparePicture', async (importOriginal) => ({
    ...(await importOriginal<typeof import('../../shared/preparePicture')>()),
    preparePicture: vi.fn(),
}));

const FORMAT_MESSAGE = 'Please choose a JPEG or PNG picture';
const PICTURE = createPng(40, 30);
const PLACE = {column: 'photo', rowId: 7, tableKey: 'requests'};
const UPLOAD = {isPicture: false, name: 'a.pdf', size: 3, type: 'application/pdf', uploadId: 'upload-1'};

describe('createFileTransfers', () => {
    let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;
    let fileTransfers: FileTransfersI;
    let loads: ((() => void) | 'end')[];
    let onSessionEnded: ReturnType<typeof vi.fn<() => void>>;
    let problems: CallError[];
    let savedFiles: DownloadFileI[];
    let sent: Record<string, unknown>[];
    let transfers: (Transferable[] | undefined)[];

    const createFile = (content: Uint8Array<ArrayBuffer> = toBytes('pdf'), name = 'a.pdf') => new File([content], name);

    const createHangingFile = () => {
        const file = createFile();

        vi.spyOn(file, 'slice').mockReturnValue({arrayBuffer: () => new Promise(() => undefined)} as unknown as Blob);

        return file;
    };

    const receive = (kind: string, requestId: unknown, fields: Record<string, unknown> = {}) =>
        fileTransfers.receive({kind, requestId, version: 1, ...fields});

    const choose = (requestId: number, fields: Record<string, unknown> = {}) =>
        receive('chooseFile', requestId, {
            column: 'photo',
            file: createFile(),
            pictures: false,
            tableKey: 'requests',
            ...fields,
        });

    const getSent = (kind: string) => sent.filter((message) => message.kind === kind);

    const settle = () => vi.advanceTimersByTimeAsync(0);

    const waitUntil = (check: () => void) => vi.waitFor(check, {interval: 1, timeout: 1000});

    const waitForRequests = (count: number) => waitUntil(() => expect(FakeUploadRequest.requests).toHaveLength(count));

    const waitForFailure = () => waitUntil(() => expect(getSent('fileFailed')).toHaveLength(1));

    beforeEach(() => {
        vi.useFakeTimers();

        FakeUploadRequest.requests = [];
        fetchMock = vi.fn<typeof fetch>(() => new Promise(() => undefined));
        loads = [];
        onSessionEnded = vi.fn();
        problems = [];
        savedFiles = [];
        sent = [];
        transfers = [];

        vi.stubGlobal('XMLHttpRequest', FakeUploadRequest);
        vi.stubGlobal('fetch', fetchMock);

        vi.mocked(preparePicture).mockReset();

        fileTransfers = createFileTransfers({
            instanceId: '7',
            maxFileSizeBytes: 1_048_576,
            onProblem: (error) => problems.push(error),
            onSavedFile: (file) => savedFiles.push(file),
            onSavedFileEnd: () => loads.push('end'),
            onSavedFileStart: (cancel) => loads.push(cancel),
            onSessionEnded,
            send: (message, transfer) => {
                sent.push({...message});
                transfers.push(transfer);
            },
        });
    });

    afterEach(() => {
        fileTransfers.stop();

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('uploads a chosen file and tells the steps', async () => {
        choose(1);

        expect(sent).toEqual([{kind: 'fileProgress', percent: 0, requestId: 1, state: 'preparing', version: 1}]);

        await waitForRequests(1);

        const [request] = FakeUploadRequest.requests;

        expect(request.url).toContain('?key=requests&column=photo');
        expect(await (request.body as Blob).text()).toBe('pdf');

        request.progress(2, 4);
        request.answer(201, UPLOAD);

        await settle();

        expect(sent.slice(1)).toEqual([
            {kind: 'fileProgress', percent: 0, requestId: 1, state: 'sending', version: 1},
            {kind: 'fileProgress', percent: 50, requestId: 1, state: 'sending', version: 1},
            {kind: 'fileUploaded', requestId: 1, upload: UPLOAD, version: 1},
        ]);
        expect(transfers.every((transfer) => transfer === undefined)).toBe(true);
        expect(preparePicture).not.toHaveBeenCalled();
    });

    it('sends the redrawn picture in place of the chosen one', async () => {
        const file = createFile(PICTURE, 'IMG.webp');

        vi.mocked(preparePicture).mockResolvedValue(createFile(toBytes('small'), 'IMG.png'));

        choose(1, {file, pictures: true});

        await waitForRequests(1);

        expect(preparePicture).toHaveBeenCalledWith(
            file,
            expect.objectContaining({height: 30, type: 'image/png', width: 40}),
            1_048_576,
            expect.any(AbortSignal)
        );

        const [{body, headers}] = FakeUploadRequest.requests;

        expect(await (body as Blob).text()).toBe('small');
        expect(headers['X-ByteChef-File-Name']).toBe('IMG.png');
    });

    it('reads a photo whose size comes after more than 1 KB', async () => {
        const photo = createJpeg(40, 30, createExif(6, {preview: new Uint8Array(5000)}));

        vi.mocked(preparePicture).mockResolvedValue(createFile(toBytes('small'), 'IMG.jpg'));

        choose(1, {file: createFile(photo, 'IMG.jpg'), pictures: true});

        await waitForRequests(1);

        expect(preparePicture).toHaveBeenCalledExactlyOnceWith(
            expect.any(File),
            {height: 40, orientation: 6, type: 'image/jpeg', width: 30},
            1_048_576,
            expect.any(AbortSignal)
        );
        expect(getSent('fileFailed')).toEqual([]);
    });

    it('refuses a redrawn picture above the limit', async () => {
        vi.mocked(preparePicture).mockResolvedValue(createFile(new Uint8Array(1_048_577), 'large.png'));

        choose(1, {file: createFile(PICTURE)});

        await waitForFailure();

        expect(getSent('fileFailed')).toEqual([
            {canRetry: false, kind: 'fileFailed', message: 'The file is larger than 1 MB', requestId: 1, version: 1},
        ]);
        expect(FakeUploadRequest.requests).toEqual([]);
    });

    it.each([
        [
            'a HEIC',
            createBrands('heic', 'mif1'),
            false,
            "This photo format (HEIC) can't be used here. Choose the photo from your photo library, or a JPEG or PNG " +
                'picture.',
        ],
        ['a GIF', toBytes('GIF89a....'), false, FORMAT_MESSAGE],
        ['a PDF in a field for pictures', toBytes('%PDF-1.7'), true, FORMAT_MESSAGE],
        ['an empty file in a field for pictures', new Uint8Array(0), true, 'The file is empty'],
    ])('refuses %s', async (_, content, pictures, message) => {
        choose(1, {file: createFile(content), pictures});

        await waitForFailure();

        expect(getSent('fileFailed')).toMatchObject([{canRetry: false, message}]);
        expect(preparePicture).not.toHaveBeenCalled();
        expect(FakeUploadRequest.requests).toEqual([]);
    });

    it('reads the header of a picture from the whole file, not from its beginning', async () => {
        const file = createFile(PICTURE);

        const slice = vi.spyOn(file, 'slice');

        vi.mocked(preparePicture).mockResolvedValue(createFile());

        choose(1, {file});

        await waitForRequests(1);

        expect(slice).toHaveBeenLastCalledWith(0, 50 * 1024 * 1024);
    });

    it('says that a file cannot be read', async () => {
        const file = createFile();

        vi.spyOn(file, 'slice').mockReturnValue({
            arrayBuffer: () => Promise.reject(new DOMException('Gone', 'NotFoundError')),
        } as unknown as Blob);

        choose(1, {file});

        await waitForFailure();

        expect(getSent('fileFailed')).toMatchObject([
            {canRetry: false, message: 'The file could not be read. Please choose it again.'},
        ]);
    });

    it('passes on what the redrawing says', async () => {
        vi.mocked(preparePicture).mockRejectedValue(new PictureError('Not opened', true));

        choose(1, {file: createFile(PICTURE)});

        await waitForFailure();

        expect(getSent('fileFailed')).toMatchObject([{canRetry: true, message: 'Not opened'}]);
    });

    it('sends one file at a time', async () => {
        choose(1);
        choose(2);

        await waitForRequests(1);

        expect(sent.some(({requestId}) => requestId === 2)).toBe(false);

        FakeUploadRequest.requests[0].answer(201, UPLOAD);

        await waitForRequests(2);

        expect(getSent('fileUploaded')).toMatchObject([{requestId: 1}]);
    });

    it('gives a waiting file its 60 seconds from its turn, then the next one starts', async () => {
        choose(1, {file: createHangingFile()});
        choose(2, {file: createHangingFile()});
        choose(3);

        await vi.advanceTimersByTimeAsync(59_999);

        expect(getSent('fileFailed')).toEqual([]);

        await vi.advanceTimersByTimeAsync(1);

        expect(getSent('fileFailed')).toMatchObject([{canRetry: true, requestId: 1}]);

        await vi.advanceTimersByTimeAsync(59_999);

        expect(getSent('fileFailed')).toHaveLength(1);

        await vi.advanceTimersByTimeAsync(1);

        expect(getSent('fileFailed')).toMatchObject([{requestId: 1}, {canRetry: true, requestId: 2}]);

        await waitForRequests(1);
    });

    it('waits at most 60 seconds for a canceled picture that the browser never opens', async () => {
        vi.mocked(preparePicture).mockReturnValue(new Promise(() => undefined));

        choose(1, {file: createFile(PICTURE)});
        choose(2);

        await waitUntil(() => expect(preparePicture).toHaveBeenCalledOnce());

        receive('cancelFile', 1);

        await vi.advanceTimersByTimeAsync(59_000);

        expect(FakeUploadRequest.requests).toEqual([]);

        await vi.advanceTimersByTimeAsync(1000);

        await waitForRequests(1);

        expect(getSent('fileFailed')).toEqual([]);
    });

    it('counts reading and redrawing together and does not redraw a file that was read too late', async () => {
        const file = createFile(PICTURE);

        let finishReading: (content: ArrayBuffer) => void = () => undefined;

        vi.spyOn(file, 'slice').mockReturnValue({
            arrayBuffer: () =>
                new Promise((resolve) => {
                    finishReading = resolve;
                }),
        } as unknown as Blob);
        vi.mocked(preparePicture).mockReturnValue(new Promise(() => undefined));

        choose(1, {file});

        await vi.advanceTimersByTimeAsync(40_000);

        finishReading(PICTURE.buffer);

        await settle();

        finishReading(PICTURE.buffer);

        await vi.advanceTimersByTimeAsync(19_999);

        expect(preparePicture).toHaveBeenCalledTimes(1);
        expect(getSent('fileFailed')).toEqual([]);

        await vi.advanceTimersByTimeAsync(1);

        expect(getSent('fileFailed')).toMatchObject([
            {canRetry: true, message: 'This picture could not be opened. Please choose another one.'},
        ]);

        choose(2, {file});

        await vi.advanceTimersByTimeAsync(60_000);

        finishReading(PICTURE.buffer);

        await settle();

        finishReading(PICTURE.buffer);

        await settle();

        expect(preparePicture).toHaveBeenCalledTimes(1);
    });

    it('lets 10 files wait and refuses the next one at once', async () => {
        for (let requestId = 1; requestId <= 11; requestId++) {
            choose(requestId, {file: createHangingFile()});
        }

        await settle();

        expect(getSent('fileFailed')).toEqual([]);

        choose(12);

        await settle();

        expect(getSent('fileFailed')).toMatchObject([{canRetry: true, requestId: 12}]);
    });

    it('drops the answer of a canceled upload, ends its request and starts the next one', async () => {
        choose(1);
        choose(2);
        choose(3);

        await waitForRequests(1);

        receive('cancelFile', 1);
        receive('cancelFile', 2);

        const sentCount = sent.length;

        expect(FakeUploadRequest.requests[0].isAborted).toBe(true);

        FakeUploadRequest.requests[0].answer(201, UPLOAD);

        await waitForRequests(2);

        expect(sent.slice(sentCount).every(({requestId}) => requestId === 3)).toBe(true);
        expect(sent.some(({requestId}) => requestId === 2)).toBe(false);
    });

    it('redraws one picture at a time, also when the person cancels and chooses again quickly', async () => {
        const finishDecoders: (() => void)[] = [];

        let decoderCount = 0;
        let maximumDecoderCount = 0;

        vi.mocked(preparePicture).mockImplementation(async (file, _header, _maxFileSizeBytes, signal) => {
            decoderCount++;

            maximumDecoderCount = Math.max(maximumDecoderCount, decoderCount);

            await new Promise<void>((resolve) => finishDecoders.push(resolve));

            decoderCount--;

            signal?.throwIfAborted();

            return file;
        });

        for (let requestId = 1; requestId <= 5; requestId++) {
            choose(requestId, {file: createFile(PICTURE)});

            await vi.advanceTimersByTimeAsync(20);

            receive('cancelFile', requestId);
        }

        choose(6, {file: createFile(PICTURE)});

        await vi.advanceTimersByTimeAsync(20);

        expect(preparePicture).toHaveBeenCalledTimes(1);
        expect(vi.mocked(preparePicture).mock.calls[0][3]?.aborted).toBe(true);
        expect(sent.some(({requestId}) => requestId === 6)).toBe(false);

        finishDecoders[0]();

        await waitUntil(() => expect(preparePicture).toHaveBeenCalledTimes(2));

        finishDecoders[1]();

        await waitForRequests(1);

        FakeUploadRequest.requests[0].answer(201, UPLOAD);

        await settle();

        expect(maximumDecoderCount).toBe(1);
        expect(getSent('fileFailed')).toEqual([]);
        expect(getSent('fileUploaded')).toMatchObject([{requestId: 6}]);
    });

    it('does not read on after a cancel between the two reads', async () => {
        const file = createFile(PICTURE);

        let finishReading: (content: ArrayBuffer) => void = () => undefined;

        const slice = vi.spyOn(file, 'slice').mockReturnValue({
            arrayBuffer: () =>
                new Promise((resolve) => {
                    finishReading = resolve;
                }),
        } as unknown as Blob);

        choose(1, {file});
        choose(2);

        receive('cancelFile', 1);

        finishReading(PICTURE.buffer);

        await waitForRequests(1);

        expect(slice).toHaveBeenCalledTimes(1);
        expect(preparePicture).not.toHaveBeenCalled();
    });

    it('goes on to the next file when an upload gets an impossible status', async () => {
        choose(1);
        choose(2);

        await waitForRequests(1);

        FakeUploadRequest.requests[0].answer(700);

        await waitForRequests(2);

        expect(getSent('fileFailed')).toMatchObject([{canRetry: true, requestId: 1}]);
    });

    it('transfers the bytes of a picture and asks for it only to show', async () => {
        fetchMock.mockResolvedValue(new Response(PICTURE));

        receive('loadPicture', 1, {...PLACE, purpose: 'SAVE'});

        await waitUntil(() => expect(sent).toHaveLength(1));

        expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toEqual({
            column: 'photo',
            key: 'requests',
            purpose: 'SHOW',
            rowId: 7,
        });
        expect(sent).toEqual([
            {
                bytes: expect.any(ArrayBuffer),
                height: 30,
                kind: 'pictureLoaded',
                requestId: 1,
                type: 'image/png',
                version: 1,
                width: 40,
            },
        ]);
        expect(transfers).toEqual([[sent[0].bytes]]);
    });

    describe('the icon', () => {
        it('is answered to each request with bytes of its own, whatever else the message holds', async () => {
            fetchMock.mockImplementation(async () => new Response(PICTURE));

            receive('loadIcon', 1);
            receive('loadIcon', 2, {
                ...PLACE,
                instanceId: '8',
                mode: 'published',
                url: '/api/automation/internal/bytechef-app-instances/8/icon',
            });

            await waitUntil(() => expect(sent).toHaveLength(2));

            receive('loadIcon', 3, {column: ['photo'], rowId: -1});

            await waitUntil(() => expect(sent).toHaveLength(3));

            expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
                '/api/automation/internal/bytechef-app-instances/7/icon',
            ]);
            expect(sent).toEqual(
                [1, 2, 3].map((requestId) => ({
                    bytes: expect.any(ArrayBuffer),
                    height: 30,
                    kind: 'pictureLoaded',
                    requestId,
                    type: 'image/png',
                    version: 1,
                    width: 40,
                }))
            );
            expect(transfers).toEqual(sent.map(({bytes}) => [bytes]));
            expect(new Set(sent.map(({bytes}) => bytes)).size).toBe(3);
        });

        it.each([
            [
                'is missing on the server',
                () => new Response(JSON.stringify({detail: 'No icon'}), {status: 404}),
                'No icon',
            ],
            ['has too many pixels', () => new Response(createPng(4001, 4000)), 'The picture could not be loaded'],
        ])('fails without bytes when it %s', async (_, createAnswer, message) => {
            fetchMock.mockImplementation(async () => createAnswer());

            receive('loadIcon', 1);

            await waitForFailure();

            expect(sent).toEqual([{canRetry: false, kind: 'fileFailed', message, requestId: 1, version: 1}]);
            expect(problems).toEqual([]);
        });

        it('is not sent to a request that was canceled, and is sent to the others', async () => {
            let answer: (response: Response) => void = () => undefined;

            fetchMock.mockImplementation(() => new Promise((resolve) => (answer = resolve)));

            receive('loadIcon', 1);
            receive('loadIcon', 2);
            receive('cancelFile', 1);

            answer(new Response(PICTURE));

            await waitUntil(() => expect(sent).toHaveLength(1));
            await settle();

            expect(sent).toMatchObject([{kind: 'pictureLoaded', requestId: 2}]);
        });

        it('is never sent after everything stopped, loaded before or not', async () => {
            let answer: (response: Response) => void = () => undefined;

            fetchMock.mockImplementation(() => new Promise((resolve) => (answer = resolve)));

            receive('loadIcon', 1);

            answer(new Response(PICTURE));

            await waitUntil(() => expect(sent).toHaveLength(1));

            receive('loadIcon', 2);

            fileTransfers.stop();

            receive('loadIcon', 3);

            await vi.advanceTimersByTimeAsync(200_000);

            expect(sent).toHaveLength(1);
            expect(fetchMock).toHaveBeenCalledTimes(1);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('that is still loading ends when everything stops', async () => {
            receive('loadIcon', 1);

            fileTransfers.stop();

            await vi.advanceTimersByTimeAsync(200_000);

            expect(fetchMock.mock.calls[0][1]!.signal!.aborted).toBe(true);
            expect(sent).toEqual([]);
            expect(vi.getTimerCount()).toBe(0);
        });
    });

    it('hands a stored file to the page and tells the frame only that it is ready', async () => {
        fetchMock.mockResolvedValue(
            new Response('file', {headers: {'Content-Disposition': 'attachment; filename="a.pdf"'}})
        );

        receive('saveFile', 1, {...PLACE, name: 'evil.exe', purpose: 'SHOW'});

        await waitUntil(() => expect(sent).toHaveLength(1));

        expect(JSON.parse(fetchMock.mock.calls[0][1]!.body as string)).toMatchObject({purpose: 'SAVE'});
        expect(savedFiles.map(({name}) => name)).toEqual(['a.pdf']);
        expect(sent).toEqual([{kind: 'fileReady', requestId: 1, version: 1}]);
    });

    describe('a file to save', () => {
        let answers: ((response: Response) => void)[];
        let signals: AbortSignal[];

        const cancelLoad = (index: number) => {
            const cancel = loads[index];

            if (typeof cancel === 'function') {
                cancel();
            }
        };

        beforeEach(() => {
            answers = [];
            signals = [];

            fetchMock.mockImplementation(
                (_, init) =>
                    new Promise((resolve, reject) => {
                        const signal = init!.signal!;

                        answers.push(resolve);
                        signals.push(signal);

                        signal.addEventListener('abort', () => reject(signal.reason));
                    })
            );
        });

        it('tells the page when it starts, and not that it ended when it arrives', async () => {
            receive('saveFile', 1, PLACE);

            expect(loads).toEqual([expect.any(Function)]);

            answers[0](new Response('file'));

            await waitUntil(() => expect(savedFiles).toHaveLength(1));

            cancelLoad(0);

            await settle();

            expect(loads).toHaveLength(1);
            expect(sent).toEqual([{kind: 'fileReady', requestId: 1, version: 1}]);
        });

        it('ends the request and frees the button at once when the page cancels', async () => {
            receive('saveFile', 1, PLACE);
            cancelLoad(0);

            expect(signals[0].aborted).toBe(true);
            expect(loads.slice(1)).toEqual(['end']);
            expect(sent).toEqual([{kind: 'fileReady', requestId: 1, version: 1}]);

            cancelLoad(0);

            await settle();

            expect(loads).toHaveLength(2);
            expect(sent).toHaveLength(1);
            expect(savedFiles).toEqual([]);
        });

        it('tells the page that it ended when the frame cancels, and answers nothing', async () => {
            receive('saveFile', 1, PLACE);
            receive('cancelFile', 1);

            expect(loads.slice(1)).toEqual(['end']);

            await settle();

            expect(loads).toHaveLength(2);
            expect(sent).toEqual([]);
        });

        it('tells the page that it ended when it fails', async () => {
            receive('saveFile', 1, PLACE);

            answers[0](new Response(JSON.stringify({detail: 'No file'}), {status: 404}));

            await waitForFailure();

            expect(loads.slice(1)).toEqual(['end']);
            expect(sent).toMatchObject([{kind: 'fileFailed', message: 'No file', requestId: 1}]);
        });

        it('ends the running one for a new one, which then arrives', async () => {
            receive('saveFile', 1, PLACE);
            receive('saveFile', 2, {...PLACE, rowId: 8});

            expect(signals[0].aborted).toBe(true);
            expect(loads).toEqual([expect.any(Function), expect.any(Function)]);
            expect(sent).toEqual([{kind: 'fileReady', requestId: 1, version: 1}]);

            await waitUntil(() => expect(answers).toHaveLength(2));

            cancelLoad(0);

            expect(loads).toHaveLength(2);
            expect(signals[1].aborted).toBe(false);

            answers[1](new Response('file'));

            await waitUntil(() => expect(savedFiles).toHaveLength(1));

            expect(loads).toHaveLength(2);
            expect(sent.slice(1)).toEqual([{kind: 'fileReady', requestId: 2, version: 1}]);
        });

        it('leaves pictures and the running one alone when the next request is malformed', () => {
            receive('loadPicture', 1, PLACE);
            receive('saveFile', 2, PLACE);
            receive('saveFile', 3, {...PLACE, rowId: -1});

            expect(signals.map(({aborted}) => aborted)).toEqual([false, false]);
            expect(loads).toHaveLength(1);
        });

        it('tells the page that it ended when everything stops, and nothing to the frame', () => {
            receive('saveFile', 1, PLACE);

            fileTransfers.stop();

            cancelLoad(0);

            expect(loads.slice(1)).toEqual(['end']);
            expect(sent).toEqual([]);
        });
    });

    it('drops the answers of canceled reads', async () => {
        const answers: ((response: Response) => void)[] = [];

        fetchMock.mockImplementation(() => new Promise((resolve) => answers.push(resolve)));

        receive('loadPicture', 1, PLACE);
        receive('saveFile', 2, PLACE);
        receive('cancelFile', 1);
        receive('cancelFile', 2);

        answers.forEach((answer) => answer(new Response(PICTURE)));

        await vi.advanceTimersByTimeAsync(1000);

        expect(answers).toHaveLength(2);
        expect(sent).toEqual([]);
        expect(savedFiles).toEqual([]);
    });

    it.each([
        ['chooseFile', {column: '', file: new File(['a'], 'a'), pictures: false, tableKey: 'requests'}],
        ['chooseFile', {column: 'photo', file: new File(['a'], 'a'), pictures: false, tableKey: 'a'.repeat(1001)}],
        ['chooseFile', {column: 'photo', file: new File(['a'], 'a'), pictures: 'yes', tableKey: 'requests'}],
        ['chooseFile', {column: 'photo', file: new Blob(['a']), pictures: false, tableKey: 'requests'}],
        ['chooseFile', {column: 'photo', file: {name: 'a', size: 1}, pictures: false, tableKey: 'requests'}],
        ['chooseFile', {column: 'photo', pictures: false, tableKey: 'requests'}],
        ['loadPicture', {...PLACE, rowId: -1}],
        ['loadPicture', {...PLACE, rowId: '1; drop'}],
        ['loadPicture', {...PLACE, column: ['photo']}],
        ['saveFile', {...PLACE, rowId: undefined}],
        ['saveFile', {...PLACE, tableKey: 7}],
    ])('refuses the malformed %s %j without a request', async (kind, fields) => {
        receive(kind, 1, fields);

        await vi.advanceTimersByTimeAsync(100);

        expect(sent).toEqual([
            {
                canRetry: false,
                kind: 'fileFailed',
                message: 'The viewer does not accept this file request.',
                requestId: 1,
                version: 1,
            },
        ]);
        expect(fetchMock).not.toHaveBeenCalled();
        expect(FakeUploadRequest.requests).toEqual([]);
    });

    it.each([undefined, '1', -1, 1.5, 2 ** 53])('ignores the request id %s and unknown kinds', async (requestId) => {
        receive('loadIcon', requestId);
        receive('loadPicture', requestId, PLACE);
        receive('cancelFile', requestId);
        receive('constructor', 1, PLACE);

        await settle();

        expect(sent).toEqual([]);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('refuses a request id that was used, also a finished or canceled one', async () => {
        fetchMock.mockImplementation(async () => new Response(PICTURE));

        receive('loadPicture', 1, PLACE);

        await waitUntil(() => expect(getSent('pictureLoaded')).toHaveLength(1));

        receive('saveFile', 1, PLACE);
        receive('saveFile', 2, PLACE);
        receive('cancelFile', 2);
        choose(2);

        await vi.advanceTimersByTimeAsync(100);

        expect(getSent('fileFailed')).toMatchObject([
            {canRetry: false, requestId: 1},
            {canRetry: false, requestId: 2},
        ]);
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(FakeUploadRequest.requests).toEqual([]);
    });

    it.each([
        ['APP_OPERATION_NOT_ALLOWED', 403, 3],
        ['APP_DATA_TABLE_REQUEST_INVALID', 400, 3],
        ['APP_DATA_TABLE_NOT_FOUND', 404, 3],
        ['APP_FILE_NOT_FOUND', 404, 0],
        ['APP_DISABLED', 409, 0],
    ])('reports %s with status %d %d times', async (errorCode, status, count) => {
        fetchMock.mockImplementation(async () => new Response(JSON.stringify({detail: 'No', errorCode}), {status}));

        receive('loadPicture', 1, PLACE);
        receive('saveFile', 2, PLACE);
        choose(3);

        await waitForRequests(1);

        FakeUploadRequest.requests[0].answer(status, {detail: 'No', errorCode});

        await waitUntil(() => expect(getSent('fileFailed')).toHaveLength(3));

        expect(problems.map(({code, message}) => ({code, message}))).toEqual(
            Array(count).fill({code: errorCode, message: 'No'})
        );
    });

    it('tells the page and the frame that the session has ended', async () => {
        fetchMock.mockResolvedValue(new Response('', {status: 401}));

        receive('loadPicture', 1, PLACE);

        await settle();

        expect(onSessionEnded).toHaveBeenCalledTimes(1);
        expect(getSent('fileFailed')).toMatchObject([
            {canRetry: false, message: 'Your session has ended. Sign in again.'},
        ]);
        expect(problems).toEqual([]);
    });

    it('ends every request and says nothing more after it was stopped', async () => {
        const signals: AbortSignal[] = [];

        fetchMock.mockImplementation((_, init) => {
            signals.push(init!.signal!);

            return new Promise(() => undefined);
        });

        choose(1);
        choose(2);

        for (let requestId = 3; requestId <= 7; requestId++) {
            receive('loadPicture', requestId, PLACE);
        }

        receive('saveFile', 8, PLACE);
        receive('saveFile', 9, PLACE);

        await waitForRequests(1);

        const sentCount = sent.length;

        fileTransfers.stop();

        choose(10);

        FakeUploadRequest.requests[0].answer(201, UPLOAD);

        await vi.advanceTimersByTimeAsync(200_000);

        expect(FakeUploadRequest.requests).toHaveLength(1);
        expect(FakeUploadRequest.requests[0].isAborted).toBe(true);
        expect(signals.map(({aborted}) => aborted)).toEqual([true, true, true, true]);
        expect(sent).toHaveLength(sentCount);
        expect(vi.getTimerCount()).toBe(0);
    });
});
