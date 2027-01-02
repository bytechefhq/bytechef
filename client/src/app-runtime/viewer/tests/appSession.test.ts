import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {DOWNLOAD_TOO_LARGE_MESSAGE} from '../../shared/download';
import {type AppEndI, type AppReportI, type AppSessionI, startAppSession} from '../appSession';
import {CallError} from '../callSender';

import type {FileAnswerType} from '../../frame/frameProtocol';
import type {ChatRequestI} from '../../shared/chatRequest';
import type {DownloadContentType} from '../../shared/download';
import type {CallRequestI} from '../../worker/protocol';
import type {FileTransfersI} from '../fileTransfers';

const WORKER_CODE = 'worker code';

describe('startAppSession', () => {
    let callErrors: Error[];
    let chats: (ChatRequestI | undefined)[];
    let container: HTMLElement;
    let ends: AppEndI[];
    let fileTransfers: {[Name in keyof FileTransfersI]: ReturnType<typeof vi.fn<FileTransfersI[Name]>>};
    let frame: HTMLIFrameElement;
    let frameWindow: Window;
    let isAnsweringPings: boolean;
    let onDownload: ReturnType<typeof vi.fn<(content: DownloadContentType) => void>>;
    let openedLinks: string[];
    let renderedCount: number;
    let reports: AppReportI[];
    let sendAnswer: (message: FileAnswerType, transfer?: Transferable[]) => void;
    let sendCall: ReturnType<typeof vi.fn<(call: CallRequestI) => Promise<unknown>>>;
    let sentToFrame: Record<string, unknown>[];
    let session: AppSessionI;

    const receive = (data: unknown, source: unknown = frameWindow) =>
        window.dispatchEvent(new MessageEvent('message', {data, origin: 'null', source: source as Window}));

    const receiveReady = () => receive({kind: 'ready', version: 1});

    const receiveCall = (id: unknown, fields: Record<string, unknown> = {key: 'requests', method: 'list', query: {}}) =>
        receive({id, kind: 'call', version: 1, ...fields});

    const getResults = () => sentToFrame.filter(({kind}) => kind === 'result');

    const settle = () => vi.advanceTimersByTimeAsync(0);

    beforeEach(() => {
        vi.useFakeTimers();

        callErrors = [];
        chats = [];
        container = document.body.appendChild(document.createElement('div'));
        ends = [];
        fileTransfers = {receive: vi.fn(), stop: vi.fn()};
        isAnsweringPings = true;
        onDownload = vi.fn<(content: DownloadContentType) => void>();
        openedLinks = [];
        renderedCount = 0;
        reports = [];
        sendCall = vi.fn(async () => ({rows: [], total: 0}));
        sentToFrame = [];

        session = startAppSession({
            container,
            createFileTransfers: (send) => {
                sendAnswer = send;

                return fileTransfers;
            },
            frameDocument: '<!doctype html><title>app</title>',
            onCallError: (error) => callErrors.push(error),
            onChat: (request) => chats.push(request),
            onDownload,
            onEnd: (end) => ends.push(end),
            onOpenLink: (address) => openedLinks.push(address),
            onRendered: () => renderedCount++,
            onReport: (report) => reports.push(report),
            sendCall,
            title: 'Purchase requests',
            workerCode: WORKER_CODE,
        });

        frame = container.querySelector('iframe')!;
        frameWindow = frame.contentWindow!;

        vi.spyOn(frameWindow, 'postMessage').mockImplementation(((message: Record<string, unknown>) => {
            sentToFrame.push(message);

            if (message.kind === 'ping' && isAnsweringPings) {
                setTimeout(() => receive({kind: 'pong', sequence: message.sequence, version: 1}), 5);
            }
        }) as typeof frameWindow.postMessage);
    });

    afterEach(() => {
        session.stop();

        container.remove();

        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('creates a frame that may only run scripts, with the given document', () => {
        expect(frame.getAttribute('sandbox')).toBe('allow-scripts');
        expect(frame.getAttribute('srcdoc')).toBe('<!doctype html><title>app</title>');
        expect(frame.getAttribute('title')).toBe('Purchase requests');
        expect(frame.hasAttribute('src')).toBe(false);
        expect(frame.hasAttribute('allow')).toBe(false);
    });

    it('starts the app once, when the frame is ready', () => {
        expect(sentToFrame).toEqual([]);

        receiveReady();
        receiveReady();

        expect(sentToFrame.filter(({kind}) => kind === 'start')).toEqual([
            {code: WORKER_CODE, kind: 'start', version: 1},
        ]);
    });

    it('listens only to its frame', async () => {
        const otherFrame = document.body.appendChild(document.createElement('iframe'));

        for (const source of [window, window.parent, otherFrame.contentWindow, null]) {
            receive({kind: 'ready', version: 1}, source);
            receive({id: 1, key: 'requests', kind: 'call', method: 'list', query: {}, version: 1}, source);
            receive({budget: 'elements', kind: 'budgetExceeded', version: 1}, source);
            receive({kind: 'error', message: 'Sign in again', version: 1, where: 'script'}, source);
            receive({kind: 'rendered', version: 1}, source);
        }

        await settle();

        otherFrame.remove();

        expect(sentToFrame).toEqual([]);
        expect(sendCall).not.toHaveBeenCalled();
        expect(ends).toEqual([]);
        expect(renderedCount).toBe(0);
        expect(reports).toEqual([]);
    });

    it.each([
        null,
        undefined,
        'ready',
        7,
        [],
        {},
        {kind: 'ready'},
        {kind: 'ready', version: 2},
        {kind: 'ready', version: '1'},
        {kind: ['ready'], version: 1},
        {kind: 'constructor', version: 1},
        {code: 'x', kind: 'start', version: 1},
        {id: 1, kind: 'result', value: 1, version: 1},
        {kind: 'error', message: 7, version: 1},
        {budget: 'elements', kind: 'budgetExceeded', version: 2},
        {kind: 'rendered'},
        {kind: 'rendered', version: 2},
        {kind: 'rendered', message: 'Sign in again', version: 1},
    ])('ignores the malformed message %j', async (message) => {
        receiveReady();
        receive(message);

        await settle();

        expect(sentToFrame).toEqual([{code: WORKER_CODE, kind: 'start', version: 1}]);
        expect(ends).toEqual([]);
        expect(renderedCount).toBe(0);
        expect(reports).toEqual([]);
    });

    it('takes the word that the app has drawn something once, only while it runs', () => {
        receive({kind: 'rendered', version: 1});

        expect(renderedCount).toBe(0);

        receiveReady();
        receive({kind: 'rendered', version: 1});
        receive({kind: 'rendered', version: 1});

        expect(renderedCount).toBe(1);
    });

    it('ignores the word of a stopped run that the app has drawn something', () => {
        receiveReady();

        session.stop();

        receive({kind: 'rendered', version: 1});

        expect(renderedCount).toBe(0);
    });

    it('passes the address of a link on while the app runs', () => {
        const message = {address: 'https://example.com', kind: 'openLink', version: 1};

        receive(message);

        expect(openedLinks).toEqual([]);

        receiveReady();
        receive(message, window);

        expect(openedLinks).toEqual([]);

        receive(message);

        expect(openedLinks).toEqual(['https://example.com']);

        session.stop();

        receive(message);

        expect(openedLinks).toEqual(['https://example.com']);
    });

    it.each([undefined, null, 5, {}, ['https://example.com']])(
        'ignores the address %j of a link, which is not text',
        (address) => {
            receiveReady();
            receive({address, kind: 'openLink', version: 1});

            expect(openedLinks).toEqual([]);
        }
    );

    describe('downloads', () => {
        const createDownload = (fields: Record<string, unknown> = {}) => ({
            fileName: 'notes.txt',
            id: 3,
            kind: 'download',
            text: 'a',
            version: 1,
            ...fields,
        });

        it('passes on the known fields of a file and answers without an error', async () => {
            receiveReady();
            receive(createDownload({hidden: 'x'}));
            receive({
                columns: ['Item'],
                fileName: 'requests.csv',
                id: 4,
                kind: 'download',
                rows: [['Desk']],
                version: 1,
            });

            await settle();

            expect(onDownload.mock.calls).toStrictEqual([
                [{fileName: 'notes.txt', text: 'a'}],
                [{columns: ['Item'], fileName: 'requests.csv', rows: [['Desk']]}],
            ]);
            expect(getResults()).toStrictEqual([
                {id: 3, kind: 'result', version: 1},
                {id: 4, kind: 'result', version: 1},
            ]);
            expect(sendCall).not.toHaveBeenCalled();
        });

        it('answers with the error of a file that cannot be prepared', async () => {
            onDownload.mockImplementation(() => {
                throw new Error('This file cannot be prepared.');
            });

            receiveReady();
            receive(createDownload());

            await settle();

            expect(getResults()).toEqual([{error: 'This file cannot be prepared.', id: 3, kind: 'result', version: 1}]);
            expect(callErrors).toEqual([]);
            expect(reports).toEqual([]);
        });

        it.each([
            ['holds too much text', {text: 'a'.repeat(5_242_881)}],
            ['holds no text', {text: 5}],
            ['has no name', {fileName: ''}],
        ])('refuses a file that %s', async (_, fields) => {
            receiveReady();
            receive(createDownload(fields));

            await settle();

            expect(onDownload).not.toHaveBeenCalled();
            expect(getResults()).toEqual([{error: DOWNLOAD_TOO_LARGE_MESSAGE, id: 3, kind: 'result', version: 1}]);
            expect(callErrors).toEqual([]);
            expect(reports).toEqual([]);
            expect(sendCall).not.toHaveBeenCalled();
        });

        it.each([undefined, '3', 1.5, 2 ** 53])('ignores a file with the id %s', async (id) => {
            receiveReady();
            receive(createDownload({id}));

            await settle();

            expect(onDownload).not.toHaveBeenCalled();
            expect(getResults()).toEqual([]);
        });

        it('takes files only from its frame and only while the app runs', async () => {
            receive(createDownload());

            receiveReady();
            receive(createDownload(), window);

            session.stop();

            receive(createDownload());

            await settle();

            expect(onDownload).not.toHaveBeenCalled();
            expect(getResults()).toEqual([]);
        });

        it('sends no answer when the app is stopped while it is prepared', async () => {
            onDownload.mockImplementation(() => session.stop());

            receiveReady();
            receive(createDownload());

            await settle();

            expect(onDownload).toHaveBeenCalledTimes(1);
            expect(getResults()).toEqual([]);
        });
    });

    describe('files', () => {
        it('passes on requests for files only from its frame and only while the app runs', () => {
            receive({kind: 'loadPicture', requestId: 1, version: 1});

            receiveReady();

            receive({kind: 'loadPicture', requestId: 2, version: 1}, window);
            receive({kind: 'loadPicture', requestId: 3, version: 2});

            expect(fileTransfers.receive).not.toHaveBeenCalled();

            const messages = ['chooseFile', 'loadIcon', 'loadPicture', 'saveFile', 'cancelFile'].map(
                (kind, requestId) => ({
                    kind,
                    requestId,
                    version: 1,
                })
            );

            messages.forEach((message) => receive(message));

            expect(fileTransfers.receive.mock.calls).toEqual(messages.map((message) => [message]));

            session.stop();

            receive({kind: 'loadPicture', requestId: 9, version: 1});

            expect(fileTransfers.receive).toHaveBeenCalledTimes(messages.length);
        });

        it('transfers the bytes of a picture and nothing else', () => {
            const bytes = new ArrayBuffer(3);

            const picture = {
                bytes,
                height: 1,
                kind: 'pictureLoaded',
                requestId: 1,
                type: 'image/png',
                version: 1,
                width: 1,
            } as const;

            sendAnswer(picture, [bytes]);
            sendAnswer({kind: 'fileReady', requestId: 2, version: 1});

            expect(vi.mocked(frameWindow.postMessage).mock.calls).toEqual([
                [picture, '*', [bytes]],
                [{kind: 'fileReady', requestId: 2, version: 1}, '*', undefined],
            ]);
        });

        it('ends them with the app and sends nothing more', () => {
            session.stop();

            sendAnswer({kind: 'fileReady', requestId: 2, version: 1});

            expect(fileTransfers.stop).toHaveBeenCalledTimes(1);
            expect(sentToFrame).toEqual([]);
        });
    });

    it('sends calls with their known fields and gives the answer back unchanged', async () => {
        const answer = {rows: [{amount: '1234567890.123456789', id: '9007199254740993'}], total: 1};

        sendCall.mockResolvedValue(answer);

        receiveReady();
        receiveCall(4);

        await settle();

        expect(sendCall.mock.calls.map(([call]) => call)).toEqual([{key: 'requests', method: 'list', query: {}}]);
        expect(getResults()).toEqual([{id: 4, kind: 'result', value: answer, version: 1}]);
    });

    it('gives the error of a refused or failed call back as text', async () => {
        sendCall.mockRejectedValue(new Error("The app may not write the column 'owner'"));

        receiveReady();
        receiveCall(5);
        receiveCall(6, {key: 'requests', method: 'list', query: {}, url: '/api/users'});
        receiveCall(7, {key: 'requests', method: 'drop'});

        await settle();

        expect(sendCall).toHaveBeenCalledTimes(1);
        expect(getResults()).toEqual([
            {error: 'The viewer does not accept this call.', id: 6, kind: 'result', version: 1},
            {error: 'The viewer does not accept this call.', id: 7, kind: 'result', version: 1},
            {error: "The app may not write the column 'owner'", id: 5, kind: 'result', version: 1},
        ]);
        expect(callErrors.map(({message}) => message)).toEqual([
            'The viewer does not accept this call.',
            'The viewer does not accept this call.',
            "The app may not write the column 'owner'",
        ]);
    });

    it('counts a call that the frame refused, and does not show it as an error of the app', () => {
        receiveReady();
        receive({kind: 'error', message: 'A call may hold only plain data.', version: 1, where: 'call'});
        receive({kind: 'error', message: 'x'.repeat(5000), version: 1, where: 'call'});

        expect(callErrors.map(({message}) => message)).toEqual([
            'A call may hold only plain data.',
            `${'x'.repeat(500)}...`,
        ]);
        expect(reports).toEqual([]);
    });

    it.each([
        ['runWorkflow', {input: {}, key: 'approve', method: 'runWorkflow'}],
        ['getRun', {method: 'getRun', runId: 'run-1'}],
    ])('counts a failed workflow run that %s answers, and gives the answer back unchanged', async (method, fields) => {
        const answer = {errorMessage: 'The workflow failed. Run id: run-1', runId: 'run-1', status: 'FAILED'};

        sendCall.mockResolvedValue(answer);

        receiveReady();
        receiveCall(1, fields);

        await settle();

        expect(getResults()).toEqual([{id: 1, kind: 'result', value: answer, version: 1}]);
        expect(callErrors).toEqual([new CallError('The workflow failed. Run id: run-1', 'WORKFLOW_FAILED')]);
        expect(callErrors[0]).toMatchObject({code: 'WORKFLOW_FAILED'});
    });

    it.each([
        ['a run that goes on', {method: 'getRun', runId: 'run-1'}, {runId: 'run-1', status: 'RUNNING'}],
        ['a cancelled run', {method: 'getRun', runId: 'run-1'}, {runId: 'run-1', status: 'CANCELLED'}],
        ['a row with that status', {key: 'requests', method: 'insert', values: {}}, {id: 1, status: 'FAILED'}],
    ])('does not count %s as a failed call', async (name, fields, answer) => {
        sendCall.mockResolvedValue(answer);

        receiveReady();
        receiveCall(1, fields);

        await settle();

        expect(getResults()).toHaveLength(1);
        expect(callErrors).toEqual([]);
    });

    it('ignores calls before the app has started and calls without a usable id', async () => {
        receiveCall(1);

        receiveReady();

        for (const id of [undefined, null, '1', 1.5, Number.MAX_SAFE_INTEGER + 1, {}]) {
            receiveCall(id);
        }

        await settle();

        expect(sendCall).not.toHaveBeenCalled();
        expect(getResults()).toEqual([]);
    });

    it('ends an app that floods it with calls, by removing its frame', async () => {
        let answerCall: (value: unknown) => void = () => undefined;

        sendCall.mockImplementation(() => new Promise((resolve) => (answerCall = resolve)));

        receiveReady();

        for (let id = 1; id <= 1000; id++) {
            receiveCall(id);
        }

        await settle();

        expect(callErrors).toEqual([]);
        expect(ends).toEqual([{type: 'overflow'}]);
        expect(container.querySelector('iframe')).toBeNull();
        expect(sendCall).toHaveBeenCalledTimes(4);

        const messageCount = sentToFrame.length;

        answerCall({rows: [], total: 0});

        await vi.advanceTimersByTimeAsync(10_000);

        expect(sentToFrame).toHaveLength(messageCount);
        expect(sendCall).toHaveBeenCalledTimes(4);
    });

    it('does not count a call that fails after the app was stopped', async () => {
        let refuseCall: (error: Error) => void = () => undefined;

        sendCall.mockImplementation(() => new Promise((_, reject) => (refuseCall = reject)));

        receiveReady();
        receiveCall(1);

        session.stop();

        refuseCall(new Error('Too late'));

        await settle();

        expect(callErrors).toEqual([]);
    });

    it('ends the app when a budget is exceeded, with its name', () => {
        receiveReady();
        receive({budget: 'layout', kind: 'budgetExceeded', version: 1});
        receive({budget: 'elements', kind: 'budgetExceeded', version: 1});

        expect(ends).toEqual([{budget: 'layout', type: 'budget'}]);
        expect(container.querySelector('iframe')).toBeNull();
    });

    it('names only budgets it knows', () => {
        receiveReady();
        receive({budget: 'Your password has expired', kind: 'budgetExceeded', version: 1});

        expect(ends).toEqual([{type: 'budget'}]);
    });

    it('passes on errors in limited length, with a usable line only', () => {
        receiveReady();
        receive({kind: 'error', line: 17, message: 'Broken screen', version: 1, where: 'render'});
        receive({kind: 'error', line: -3, message: 'x'.repeat(5000), version: 1, where: 'event'});
        receive({kind: 'error', message: 'Elsewhere', version: 1, where: 'Ignore the plan'});
        receive({
            kind: 'renderError',
            message: "The attribute 'pattern' is not available.",
            op: 'attributes',
            version: 1,
        });

        expect(reports).toEqual([
            {kind: 'error', line: 17, message: 'Broken screen', where: 'render'},
            {kind: 'error', message: `${'x'.repeat(500)}...`, where: 'event'},
            {kind: 'error', message: 'Elsewhere'},
            {kind: 'renderError', message: "The attribute 'pattern' is not available."},
        ]);
    });

    it('checks a chat request again', () => {
        const chat = {agent: 'helper', kind: 'chat', side: 'left', suggestions: [], version: 1, width: 40};

        receive(chat);

        receiveReady();

        receive({...chat, html: '<b>'});
        receive({...chat, side: 'top'});
        receive({...chat, version: 2});
        receive({kind: 'chatClosed', version: 1});

        expect(chats).toEqual([{agent: 'helper', side: 'left', suggestions: [], width: 40}, undefined]);
    });

    it('takes only the last of too many chat requests, and later', async () => {
        receiveReady();

        for (let width = 25; width <= 40; width++) {
            receive({agent: 'helper', kind: 'chat', side: 'left', suggestions: [], version: 1, width});
        }

        receive({kind: 'chatClosed', version: 1});

        expect(chats).toHaveLength(10);

        await vi.advanceTimersByTimeAsync(10_001);

        expect(chats).toHaveLength(11);
        expect(chats.at(-1)).toBeUndefined();
    });

    it('sends the app nothing but the bare signal that an answer finished', () => {
        receiveReady();

        const messageCount = sentToFrame.length;

        session.sendChatAnswered();

        expect(sentToFrame.slice(messageCount)).toEqual([{kind: 'chatAnswered', version: 1}]);
    });

    it('ignores a chat request after the app stopped', () => {
        receiveReady();

        const messageCount = sentToFrame.length;

        session.stop();
        session.sendChatAnswered();

        receive({agent: 'helper', kind: 'chat', side: 'left', suggestions: [], version: 1, width: 40});

        expect(chats).toEqual([]);
        expect(sentToFrame).toHaveLength(messageCount);
    });

    it('ends a frame that stops answering', async () => {
        receiveReady();

        await vi.advanceTimersByTimeAsync(20_000);

        expect(ends).toEqual([]);

        isAnsweringPings = false;

        await vi.advanceTimersByTimeAsync(10_000);

        expect(ends).toEqual([{type: 'unresponsive'}]);
        expect(container.querySelector('iframe')).toBeNull();
    });

    it('ends a frame that never becomes ready', async () => {
        await vi.advanceTimersByTimeAsync(14_000);

        expect(ends).toEqual([]);

        await vi.advanceTimersByTimeAsync(2000);

        expect(ends).toEqual([{type: 'start'}]);
        expect(container.querySelector('iframe')).toBeNull();
    });

    it('removes the frame and goes silent when it is stopped, without sending anything', async () => {
        receiveReady();

        const messageCount = sentToFrame.length;

        session.stop();

        expect(container.querySelector('iframe')).toBeNull();

        receiveCall(1);
        receive({budget: 'layout', kind: 'budgetExceeded', version: 1});

        await vi.advanceTimersByTimeAsync(30_000);

        expect(sentToFrame).toHaveLength(messageCount);
        expect(sendCall).not.toHaveBeenCalled();
        expect(ends).toEqual([]);
    });

    describe('while selecting', () => {
        const getQuestions = () => sentToFrame.filter(({kind}) => kind === 'locate');

        beforeEach(() => {
            receiveReady();

            session.setSelecting(true);
        });

        it('takes the frame out of the tab order until the end', () => {
            expect(sentToFrame.at(-1)).toEqual({isOn: true, kind: 'selecting', version: 1});
            expect(frame).not.toHaveAttribute('tabindex');

            receive({isOn: true, kind: 'selecting', version: 1});

            expect(frame).toHaveAttribute('tabindex', '-1');

            session.setSelecting(false);

            expect(frame).not.toHaveAttribute('tabindex');
        });

        it('takes the answer to its newest question and checks it', async () => {
            const first = session.locate({point: {x: 1, y: 2}, withLine: true});
            const second = session.locate({step: 'next'});

            const [{requestId: firstId}, {requestId: secondId}] = getQuestions();

            receive({kind: 'located', line: 3, requestId: firstId, version: 1});
            receive({
                column: 'not a key',
                kind: 'located',
                line: 4,
                rect: {height: 1, width: 1, x: 0, y: Infinity},
                requestId: secondId,
                version: 1,
            });

            expect(await first).toBeUndefined();
            expect(await second).toEqual({line: 4});
        });

        it('gives up after two seconds and when the app ends', async () => {
            const first = session.locate({step: 'next'});

            await vi.advanceTimersByTimeAsync(2000);

            expect(await first).toBeUndefined();

            const second = session.locate({step: 'next'});

            session.stop();

            expect(await second).toBeUndefined();
        });
    });
});
