import {fireEvent} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createTestChart} from '../charts/tests/testCharts';
import {installTestResizeObserver} from '../charts/tests/testResizeObserver';
import {type FrameMessageType} from '../frameProtocol';
import {UPLOAD, describeFileField, installTestFileChoice} from './testFileChoice';

vi.mock('../personEvents', () => ({isPersonEvent: () => true}));

class TestWorker {
    isTerminated = false;
    onerror: ((event: ErrorEvent) => void) | null = null;
    onmessage: ((event: MessageEvent) => void) | null = null;
    readonly received: unknown[] = [];

    constructor(readonly url: string) {
        workers.push(this);
    }

    postMessage(message: unknown) {
        this.received.push(message);
    }

    send(data: unknown) {
        this.onmessage?.(new MessageEvent('message', {data}));
    }

    terminate() {
        this.isTerminated = true;
    }
}

const REFUSED_CALL = {
    kind: 'error',
    message: expect.stringMatching(/^A call may hold only plain data/),
    version: 1,
    where: 'call',
};

const workers: TestWorker[] = [];

describe('main', () => {
    let blobs: Blob[];
    let choice: ReturnType<typeof installTestFileChoice>;
    let listeners: AbortController;
    let messages: FrameMessageType[];
    let sizes: ReturnType<typeof installTestResizeObserver>;

    const sendFromParent = (data: unknown, source: unknown = window.parent) =>
        window.dispatchEvent(new MessageEvent('message', {data, source: source as Window}));

    const startApp = () => {
        sendFromParent({code: 'app code', kind: 'start', version: 1});

        return workers[0];
    };

    beforeEach(async () => {
        vi.resetModules();
        vi.useFakeTimers({toFake: ['performance']});

        workers.length = 0;

        blobs = [];
        choice = installTestFileChoice();
        listeners = new AbortController();
        messages = [];
        sizes = installTestResizeObserver(600);

        const {addEventListener} = window;

        vi.spyOn(window, 'addEventListener').mockImplementation((type, listener, options) =>
            addEventListener.call(window, type, listener as EventListener, {
                ...(typeof options === 'object' ? options : {}),
                signal: listeners.signal,
            })
        );

        vi.stubGlobal('Worker', TestWorker);

        URL.createObjectURL = vi.fn((blob: Blob) => {
            blobs.push(blob);

            return 'blob:null/app';
        }) as typeof URL.createObjectURL;

        vi.spyOn(window.parent, 'postMessage').mockImplementation((message: unknown) => {
            messages.push(message as FrameMessageType);
        });

        await import('../main');
    });

    afterEach(() => {
        listeners.abort();

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    it('says that it is ready and starts the worker once', async () => {
        expect(messages).toEqual([{kind: 'ready', version: 1}]);

        startApp();
        startApp();

        expect(workers).toHaveLength(1);
        expect(workers[0].url).toBe('blob:null/app');
        expect(blobs[0].size).toBe('app code'.length);
    });

    it('listens only to its parent', () => {
        sendFromParent({code: 'app code', kind: 'start', version: 1}, null);
        sendFromParent({code: 'app code', kind: 'start', version: 1}, document.createElement('iframe').contentWindow);
        sendFromParent({code: 5, kind: 'start', version: 1});
        sendFromParent({code: 'app code', kind: 'start', version: 2});
        sendFromParent(null);

        expect(workers).toEqual([]);
    });

    it('answers a ping of its parent only, also before the app starts', () => {
        sendFromParent({kind: 'ping', sequence: 3, version: 1});
        sendFromParent({kind: 'ping', sequence: 4, version: 1}, null);
        sendFromParent({kind: 'ping', sequence: 'x', version: 1});
        sendFromParent({kind: 'ping', sequence: 5, version: 2});

        startApp();

        sendFromParent({kind: 'ping', sequence: 6, version: 1});

        expect(messages.slice(1)).toEqual([
            {kind: 'pong', sequence: 3, version: 1},
            {kind: 'pong', sequence: 6, version: 1},
        ]);
        expect(workers[0].received).toEqual([]);
    });

    const drawText = [
        ['createText', 1, 'Requests'],
        ['append', 0, 1],
    ];

    const getRenderedCount = () => messages.filter(({kind}) => kind === 'rendered').length;

    it('says once that the app has drawn something', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: drawText, version: 1});

        expect(messages.slice(1)).toEqual([{kind: 'rendered', version: 1}]);

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: [['setText', 1, 'Tasks']], version: 1});

        expect(getRenderedCount()).toBe(1);
    });

    it.each([
        ['no operations', []],
        ['a node that is not placed', [['createText', 1, 'Requests']]],
        ['an element that is refused', [['create', 1, 'script']]],
        ['a part that is refused', [...drawText, ['create', 2, 'script']]],
        ['too many operations', Array(5001).fill(['createText', 1, 'x'])],
    ])('does not say that an app has drawn something after %s', (name, operations) => {
        startApp().send({acknowledgedSequence: 0, kind: 'ui', operations, version: 1});

        expect(getRenderedCount()).toBe(0);
    });

    it('says that a first screen in several messages is drawn once it is placed', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: [drawText[0]], version: 1});

        expect(getRenderedCount()).toBe(0);

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: [drawText[1]], version: 1});

        expect(getRenderedCount()).toBe(1);
    });

    const drawLink = [
        ['create', 1, 'a'],
        ['attributes', 1, {linkAddress: 'https://example.com/a'}],
        ['append', 0, 1],
    ];

    it('tells the viewer that a person opened a link, until the app has ended', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: drawLink, version: 1});

        const link = document.querySelector('a')!;

        messages = [];

        fireEvent.click(link);

        expect(messages).toEqual([{address: 'https://example.com/a', kind: 'openLink', version: 1}]);

        worker.send({
            acknowledgedSequence: 0,
            kind: 'ui',
            operations: Array(5001).fill(['createText', 2, 'x']),
            version: 1,
        });

        messages = [];

        fireEvent.click(link);

        expect(messages).toEqual([]);
    });

    it('does not let the app open a link', () => {
        startApp().send({address: 'https://example.com/a', kind: 'openLink', version: 1});

        expect(messages.slice(1)).toEqual([]);
    });

    describe('chat', () => {
        const chat = {agent: 'helper', kind: 'chat', side: 'left', suggestions: ['Hello'], version: 1, width: 40};

        it('passes on a checked copy', () => {
            const worker = startApp();

            worker.send({...chat, html: '<b>'});
            worker.send({...chat, side: 'top'});
            worker.send({kind: 'chatClosed', text: 'x', version: 1});

            expect(messages.slice(1)).toEqual([chat, {kind: 'chatClosed', version: 1}]);
        });

        it('sends only the last of too many requests, and later', () => {
            vi.useFakeTimers({toFake: ['clearTimeout', 'performance', 'setTimeout']});

            const worker = startApp();

            for (let width = 25; width <= 40; width++) {
                worker.send({...chat, width});
            }

            expect(messages.slice(1)).toHaveLength(10);
            expect(messages.at(-1)).toMatchObject({width: 34});

            vi.advanceTimersByTime(10_001);

            expect(messages.slice(1)).toHaveLength(11);
            expect(messages.at(-1)).toMatchObject({width: 40});
            expect(worker.isTerminated).toBe(false);
        });

        it('tells the app only that an answer finished', () => {
            const worker = startApp();

            sendFromParent({kind: 'chatAnswered', text: 'secret', version: 1});

            expect(worker.received).toEqual([{kind: 'chatAnswered', version: 1}]);
        });
    });

    describe('files', () => {
        const drawFileField = () => {
            const worker = startApp();

            worker.send({
                acknowledgedSequence: 0,
                kind: 'ui',
                operations: [
                    ['create', 1, 'filefield'],
                    ['attributes', 1, {fileField: describeFileField()}],
                    ['append', 0, 1],
                ],
                version: 1,
            });

            messages = [];

            const file = new File(['a'], 'a.txt');

            return {choose: () => choice.choose(document.querySelector('input')!, file), file, worker};
        };

        it('go to the viewer, and the worker hears of them only by events', () => {
            const {choose, file, worker} = drawFileField();

            choose();

            expect(messages).toEqual([
                {
                    column: 'photo',
                    file,
                    kind: 'chooseFile',
                    pictures: false,
                    requestId: 0,
                    tableKey: 'requests',
                    version: 1,
                },
            ]);

            const answers = [
                {kind: 'fileProgress', percent: 40, requestId: 0, state: 'sending', version: 1},
                {kind: 'fileUploaded', requestId: 0, upload: UPLOAD, version: 1},
                {kind: 'fileReady', requestId: 8, version: 1},
                {canRetry: true, kind: 'fileFailed', message: 'x', requestId: 9, version: 1},
                {
                    bytes: new ArrayBuffer(8),
                    height: 1,
                    kind: 'pictureLoaded',
                    requestId: 9,
                    type: 'image/png',
                    version: 1,
                    width: 1,
                },
            ];

            answers.forEach((answer) => sendFromParent(answer, null));

            expect(worker.received).toHaveLength(1);

            answers.forEach((answer) => sendFromParent(answer));

            expect(worker.received).toEqual([
                expect.objectContaining({
                    detail: {choice: 1, name: 'a.txt', state: 'preparing'},
                    kind: 'event',
                    type: 'file',
                }),
                expect.objectContaining({
                    detail: {choice: 1, name: 'a.txt', state: 'sending'},
                    kind: 'event',
                    type: 'file',
                }),
                expect.objectContaining({detail: {state: 'uploaded', upload: UPLOAD}, kind: 'event', type: 'file'}),
            ]);
            expect(URL.createObjectURL).toHaveBeenCalledTimes(1);
        });

        it('are no longer sent once the app has ended', () => {
            const {choose, worker} = drawFileField();

            worker.send({
                acknowledgedSequence: 0,
                kind: 'ui',
                operations: Array(5001).fill(['createText', 2, 'x']),
                version: 1,
            });

            messages = [];

            choose();

            expect(messages).toEqual([]);
        });

        it.each(['cancelFile', 'chooseFile', 'loadIcon', 'loadPicture', 'saveFile'])(
            'cannot be asked for by the app: %s',
            (kind) => {
                startApp().send({
                    column: 'photo',
                    file: new File(['a'], 'a.txt'),
                    kind,
                    pictures: false,
                    requestId: 0,
                    rowId: 1,
                    tableKey: 'requests',
                    version: 1,
                });

                expect(messages).toHaveLength(1);
            }
        );
    });

    it('passes calls up and results down without changing them', () => {
        const worker = startApp();

        const call = {
            id: 1,
            key: 'requests',
            kind: 'call',
            method: 'insert',
            values: {at: new Date(0), item: 'x', tags: ['a', null, 5, true]},
            version: 1,
        };

        worker.send(call);

        expect(messages.slice(1)).toEqual([call]);

        const result = {id: 1, kind: 'result', value: {id: 5}, version: 1};

        sendFromParent(result);
        sendFromParent(result, null);
        sendFromParent({...result, version: 2});

        expect(worker.received).toEqual([result]);
    });

    it('draws what the worker sends', () => {
        startApp().send({
            acknowledgedSequence: 0,
            kind: 'ui',
            operations: [
                ['create', 1, 'button'],
                ['append', 0, 1],
            ],
            version: 1,
        });

        const button = document.body.querySelector('button')!;

        button.click();

        expect(workers[0].received).toEqual([expect.objectContaining({kind: 'event', nodeId: 1, type: 'click'})]);
    });

    it.each([
        null,
        'x',
        {kind: 'ready', version: 1},
        {budget: 'work', kind: 'budgetExceeded', version: 1},
        {kind: 'renderError', message: 'x', op: 'x', version: 1},
        {kind: 'rendered', version: 1},
        {code: 'x', kind: 'start', version: 1},
        {id: 1, kind: 'result', version: 1},
        {id: 1, kind: 'call', version: 2},
        {id: 'x', kind: 'call', version: 1},
        {kind: 'error', message: {}, version: 1, where: 'script'},
    ])('does not pass up %j', (message) => {
        startApp().send(message);

        expect(messages).toHaveLength(1);
    });

    it.each([
        ['too much text', 'a'.repeat(5_000_001)],
        ['too many values', Array(100_001).fill(0)],
        ['a list with other names', Object.assign(['a'], {hidden: 'x'})],
        ['a list with far more places than values', Object.assign([], {length: 4_000_000_000})],
        ['binary data', new ArrayBuffer(8)],
        ['a map', new Map()],
        ['a big number', 5n],
    ])('answers a call with %s itself', (name, item) => {
        const worker = startApp();

        worker.send({id: 4, key: 'requests', kind: 'call', method: 'insert', values: {item}, version: 1});

        expect(messages.slice(1)).toEqual([REFUSED_CALL]);
        expect(worker.received).toEqual([{error: expect.any(String), id: 4, kind: 'result', version: 1}]);
    });

    it('answers a call that is nested too deeply itself', () => {
        const worker = startApp();

        let values: unknown = 'x';

        for (let depth = 0; depth < 100_000; depth++) {
            values = [values];
        }

        worker.send({id: 4, kind: 'call', method: 'insert', values, version: 1});

        expect(messages.slice(1)).toEqual([REFUSED_CALL]);
        expect(worker.received).toHaveLength(1);
    });

    it('refuses an object that appears twice in a call and passes up dates that do', () => {
        const worker = startApp();

        const date = new Date(0);
        const item = {name: 'x'};

        worker.send({id: 1, kind: 'call', method: 'insert', values: {created: date, updated: date}, version: 1});

        expect(messages).toHaveLength(2);

        worker.send({id: 2, kind: 'call', method: 'insert', values: {first: item, second: [item]}, version: 1});

        expect(messages.slice(2)).toEqual([REFUSED_CALL]);
        expect(worker.received).toEqual([{error: expect.any(String), id: 2, kind: 'result', version: 1}]);
    });

    it('tells the viewer once that it refuses calls, also after many errors of the app', () => {
        const worker = startApp();

        for (let index = 0; index < 30; index++) {
            worker.send({kind: 'error', message: `Broken ${index}`, version: 1, where: 'event'});
        }

        const errorCount = messages.length;
        const item = {name: 'x'};

        for (let id = 1; id <= 3; id++) {
            worker.send({id, kind: 'call', method: 'insert', values: {first: item, second: item}, version: 1});
        }

        expect(messages.slice(errorCount)).toEqual([REFUSED_CALL]);
        expect(worker.received).toHaveLength(3);
    });

    it('does not let the app say that a call was refused', () => {
        startApp().send({kind: 'error', message: 'Refused', version: 1, where: 'call'});

        expect(messages.slice(1)).toEqual([{kind: 'error', message: 'Refused', version: 1, where: 'script'}]);
    });

    it('stops reading a call whose lists are shared', () => {
        const worker = startApp();

        let readCount = 0;

        const countReads = <ItemType extends object>(list: ItemType) =>
            new Proxy(list, {
                get: (target, name) => {
                    readCount++;

                    return Reflect.get(target, name);
                },
            });

        const row = countReads(Array(990).fill(0));

        worker.send({id: 1, kind: 'call', method: 'list', query: Array(990).fill(row), version: 1});

        expect(messages.slice(1)).toEqual([REFUSED_CALL]);
        expect(worker.received).toHaveLength(1);
        expect(readCount).toBeLessThan(10_000);
    });

    it.each([
        ['values', () => Array(60_000).fill(0)],
        ['characters', () => 'a'.repeat(3_000_000)],
        ['refused values', () => [new Map(), ...Array(60_000).fill(0)]],
    ])('ends an app whose calls together have too many %s', (name, createItem) => {
        const worker = startApp();

        let count = 0;

        while (count < 50 && !worker.isTerminated) {
            worker.send({id: ++count, kind: 'call', method: 'insert', values: {item: createItem()}, version: 1});
        }

        expect(messages.at(-1)).toEqual({budget: 'callData', kind: 'budgetExceeded', version: 1});
        expect(count).toBeLessThan(10);
    });

    it.each([
        ['with too many names', () => Object.fromEntries(Array.from({length: 100_001}, (_, index) => [index, 0]))],
        ['with a list that is too long', () => Array(100_001).fill(0)],
        [
            'with an object that is there twice',
            () => {
                const item = Object.fromEntries(Array.from({length: 60_000}, (_, index) => [index, 0]));

                return [item, item];
            },
        ],
    ])('charges a call %s before it refuses it', (name, createItem) => {
        const worker = startApp();

        let count = 0;

        while (count < 50 && !worker.isTerminated) {
            worker.send({id: ++count, kind: 'call', method: 'insert', values: createItem(), version: 1});
        }

        expect(messages.at(-1)).toEqual({budget: 'callData', kind: 'budgetExceeded', version: 1});
        expect(count).toBeLessThan(10);
    });

    it('passes up a call with the largest number of values', () => {
        const worker = startApp();

        worker.send({id: 1, kind: 'call', method: 'insert', values: Array(99_000).fill(0), version: 1});

        expect(messages).toHaveLength(2);
        expect(worker.received).toEqual([]);
    });

    it('allows the data of calls that come in later', () => {
        const worker = startApp();

        for (let count = 0; count < 10; count++) {
            worker.send({id: count, kind: 'call', method: 'insert', values: Array(60_000).fill(0), version: 1});

            vi.advanceTimersByTime(1001);
        }

        expect(messages).toHaveLength(11);
        expect(worker.isTerminated).toBe(false);
    });

    const createDownload = (id: unknown, extra: object = {}) => ({
        fileName: 'a.txt',
        id,
        kind: 'download',
        text: 'Hello',
        version: 1,
        ...extra,
    });

    const createAnswer = (id: number, error: string) => ({error, id, kind: 'result', version: 1});

    it('passes up a download with its known fields only', () => {
        const worker = startApp();

        const table = {columns: ['Item', 'Price'], fileName: 'a.csv', id: 1, kind: 'download', version: 1};
        const row = Object.assign(['Desk', 12.5], {hidden: 'x'});

        worker.send({...table, hidden: 'x', rows: [row]});
        worker.send(createDownload(2, {hidden: 'x'}));

        expect(messages.slice(1)).toStrictEqual([{...table, rows: [['Desk', 12.5]]}, createDownload(2)]);
        expect((messages[1] as unknown as {rows: unknown[]}).rows[0]).not.toBe(row);
        expect(worker.received).toEqual([]);
    });

    it.each([
        ['is too large', {text: 'a'.repeat(5_242_881)}],
        ['has too many rows', {columns: ['Item'], rows: Array(5001).fill(['Desk']), text: undefined}],
        ['has no content', {text: undefined}],
    ])('answers a download that %s itself and goes on', (name, extra) => {
        const worker = startApp();

        worker.send(createDownload(4, extra));

        expect(messages).toHaveLength(1);
        expect(worker.received).toEqual([createAnswer(4, 'This file is too large to save')]);

        worker.send(createDownload(5));

        expect(messages.slice(1)).toEqual([createDownload(5)]);
        expect(worker.isTerminated).toBe(false);
    });

    it('answers the sixth download within ten seconds without reading it', () => {
        const worker = startApp();

        for (let id = 1; id <= 5; id++) {
            worker.send(createDownload(id));
        }

        vi.advanceTimersByTime(9999);

        const readText = vi.fn(() => 'Hello');

        worker.send(Object.defineProperty(createDownload(6), 'text', {get: readText}));

        expect(readText).not.toHaveBeenCalled();
        expect(messages).toHaveLength(6);
        expect(worker.received).toEqual([createAnswer(6, 'The app prepares too many files at once. Wait a moment.')]);

        vi.advanceTimersByTime(2);

        worker.send(createDownload(7));

        expect(messages.slice(6)).toEqual([createDownload(7)]);
    });

    it('counts refused downloads towards the five', () => {
        const worker = startApp();

        for (let id = 1; id <= 5; id++) {
            worker.send(createDownload(id, {text: 5}));
        }

        worker.send(createDownload(6));

        expect(messages).toHaveLength(1);
        expect(worker.received.at(-1)).toEqual(
            createAnswer(6, 'The app prepares too many files at once. Wait a moment.')
        );
    });

    it('does not count downloads as calls or as data of calls', () => {
        const worker = startApp();

        for (let id = 1; id <= 5; id++) {
            worker.send(createDownload(id, {text: 'a'.repeat(5_000_000)}));
        }

        for (let id = 6; id <= 205; id++) {
            worker.send({id, kind: 'call', method: 'list', version: 1});
        }

        expect(messages).toHaveLength(206);
        expect(worker.isTerminated).toBe(false);
    });

    it('ends an app that sends far too many downloads', () => {
        const worker = startApp();

        for (let id = 1; id <= 400; id++) {
            worker.send(createDownload(id));
        }

        expect(worker.isTerminated).toBe(false);

        worker.send(createDownload(401));

        expect(messages.at(-1)).toEqual({budget: 'messages', kind: 'budgetExceeded', version: 1});
        expect(worker.isTerminated).toBe(true);
    });

    it.each(['1', 1.5, NaN, 2 ** 53, undefined])('ignores a download with the id %s', (id) => {
        const worker = startApp();

        worker.send(createDownload(id));

        expect(messages).toHaveLength(1);
        expect(worker.received).toEqual([]);
    });

    it('passes up the known fields of errors, in limited length and number', () => {
        const worker = startApp();

        worker.send({extra: 'x', kind: 'error', line: 17, message: 'Broken', version: 1, where: 'render'});
        worker.send({kind: 'error', line: NaN, message: 'b'.repeat(50_000), version: 1, where: 'anywhere'});

        expect(messages.slice(1)).toEqual([
            {kind: 'error', line: 17, message: 'Broken', version: 1, where: 'render'},
            {kind: 'error', message: `${'b'.repeat(1997)}...`, version: 1, where: 'script'},
        ]);

        for (let count = 0; count < 50; count++) {
            worker.send({kind: 'error', message: `Broken ${count}`, version: 1, where: 'event'});
        }

        expect(messages).toHaveLength(21);
    });

    it('reports a worker that cannot run', () => {
        const worker = startApp();

        const event = new ErrorEvent('error', {cancelable: true, message: 'SyntaxError: x'});

        worker.onerror!(event);

        expect(event.defaultPrevented).toBe(true);
        expect(messages[1]).toEqual({kind: 'error', message: 'SyntaxError: x', version: 1, where: 'script'});
    });

    it('reports a worker that cannot be created', () => {
        vi.stubGlobal(
            'Worker',
            class {
                constructor() {
                    throw new Error('Refused to create a worker');
                }
            }
        );

        startApp();

        expect(messages.slice(1)).toEqual([
            {kind: 'error', message: 'Refused to create a worker', version: 1, where: 'script'},
        ]);
    });

    it('says nothing about an error of the worker after the app has ended', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: Array(5001).fill([]), version: 1});

        const event = new ErrorEvent('error', {cancelable: true, message: 'Late'});

        worker.onerror!(event);

        expect(event.defaultPrevented).toBe(true);
        expect(messages.slice(1)).toEqual([{budget: 'operations', kind: 'budgetExceeded', version: 1}]);
    });

    it('takes the messages of an app that was held up for a while', () => {
        const worker = startApp();

        for (let count = 0; count < 300; count++) {
            worker.send({acknowledgedSequence: 0, kind: 'ui', operations: [], version: 1});
        }

        expect(messages).toHaveLength(1);

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: [], version: 1});

        expect(messages.slice(1)).toEqual([{budget: 'messages', kind: 'budgetExceeded', version: 1}]);
    });

    it('ends the worker when a budget is exceeded and then stays silent', () => {
        const worker = startApp();

        for (let count = 0; count < 200; count++) {
            worker.send({id: count, kind: 'call', method: 'list', version: 1});
        }

        expect(messages).toHaveLength(201);

        worker.send({id: 200, kind: 'call', method: 'list', version: 1});
        worker.send({id: 201, kind: 'call', method: 'list', version: 1});
        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: Array(6000).fill([]), version: 1});

        sendFromParent({id: 1, kind: 'result', version: 1});

        expect(messages.slice(201)).toEqual([{budget: 'calls', kind: 'budgetExceeded', version: 1}]);
        expect(worker.isTerminated).toBe(true);
        expect(worker.received).toEqual([]);
    });

    it('counts messages of any kind before it reads them', () => {
        const worker = startApp();

        const read = vi.fn(() => null);

        for (let count = 0; count < 1000; count++) {
            worker.onmessage?.(Object.defineProperty({}, 'data', {get: read}) as MessageEvent);
        }

        expect(read.mock.calls.length).toBeLessThanOrEqual(400);
        expect(messages.slice(1)).toEqual([{budget: 'messages', kind: 'budgetExceeded', version: 1}]);
        expect(worker.isTerminated).toBe(true);
    });

    it('stops the charts when the app ends for another reason than its drawing', () => {
        const worker = startApp();

        const chart = JSON.stringify(createTestChart());

        const operations = [
            ['create', 1, 'chart'],
            ['attributes', 1, {chart}],
            ['append', 0, 1],
        ];

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations, version: 1});

        expect(sizes.countObserved()).toBe(1);

        for (let count = 0; count < 201; count++) {
            worker.send({id: count, kind: 'call', method: 'list', version: 1});
        }

        expect(worker.isTerminated).toBe(true);
        expect(sizes.countObserved()).toBe(0);
    });

    it('stops the worker when the app draws too much', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: Array(5001).fill([]), version: 1});

        expect(messages.slice(1)).toEqual([{budget: 'operations', kind: 'budgetExceeded', version: 1}]);
        expect(worker.isTerminated).toBe(true);
    });

    it('confirms that the person selects and counts answers nobody asked for', () => {
        const worker = startApp();

        sendFromParent({isOn: true, kind: 'selecting', version: 1});

        expect(messages.at(-1)).toEqual({isOn: true, kind: 'selecting', version: 1});

        for (let count = 0; count <= 400; count++) {
            worker.send({kind: 'located', line: 5, requestId: 1, version: 1});
        }

        expect(messages.at(-1)).toMatchObject({budget: 'messages', kind: 'budgetExceeded'});
        expect(messages.some(({kind}) => kind === 'located')).toBe(false);
    });
});
