import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type FrameMessageType} from '../frameProtocol';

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

const workers: TestWorker[] = [];

describe('main', () => {
    let blobs: Blob[];
    let listeners: AbortController;
    let messages: FrameMessageType[];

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
        listeners = new AbortController();
        messages = [];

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
        ['too many values', Array(1_000_001).fill(0)],
        ['binary data', new ArrayBuffer(8)],
        ['a map', new Map()],
        ['a big number', 5n],
    ])('answers a call with %s itself', (name, item) => {
        const worker = startApp();

        worker.send({id: 4, key: 'requests', kind: 'call', method: 'insert', values: {item}, version: 1});

        expect(messages).toHaveLength(1);
        expect(worker.received).toEqual([{error: expect.any(String), id: 4, kind: 'result', version: 1}]);
    });

    it('answers a call that is nested too deeply itself', () => {
        const worker = startApp();

        let values: unknown = 'x';

        for (let depth = 0; depth < 100_000; depth++) {
            values = [values];
        }

        worker.send({id: 4, kind: 'call', method: 'insert', values, version: 1});

        expect(messages).toHaveLength(1);
        expect(worker.received).toHaveLength(1);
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

    it('stops the worker when the app draws too much', () => {
        const worker = startApp();

        worker.send({acknowledgedSequence: 0, kind: 'ui', operations: Array(5001).fill([]), version: 1});

        expect(messages.slice(1)).toEqual([{budget: 'operations', kind: 'budgetExceeded', version: 1}]);
        expect(worker.isTerminated).toBe(true);
    });
});
