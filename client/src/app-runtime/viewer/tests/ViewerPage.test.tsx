import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {StrictMode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {DOWNLOAD_TOO_LARGE_MESSAGE, type DownloadContentType, MAXIMUM_DOWNLOAD_BYTES} from '../../shared/download';
import {ViewerPage} from '../ViewerPage';
import {type AppSessionOptionsI, startAppSession} from '../appSession';
import {compileInWorker} from '../compile';
import {type LoadedAppI, type ViewerModeType, loadApp, loadSourceState} from '../loadApp';
import {FakeUploadRequest} from './fakeUploadRequest';

import type {FileAnswerType} from '../../frame/frameProtocol';
import type {FileTransfersI} from '../fileTransfers';

vi.mock('../appSession', () => ({startAppSession: vi.fn()}));
vi.mock('../compile', () => ({compileInWorker: vi.fn()}));
vi.mock('../loadApp', () => ({loadApp: vi.fn(), loadSourceState: vi.fn()}));

const APP: LoadedAppI = {
    appName: 'Purchase requests',
    environment: 'PRODUCTION',
    hasIcon: false,
    maxFileSizeBytes: 10485760,
    ownerName: 'Marko Horvat',
    sha256: 'a'.repeat(64),
    source: 'app source',
    user: {id: 1050, login: 'ana@example.com', name: 'Ana Kovac'},
};

const getPosts = (fetchMock: ReturnType<typeof vi.fn<typeof fetch>>) =>
    fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST');

describe('ViewerPage', () => {
    let sessions: {isStopped: boolean; options: AppSessionOptionsI}[];

    const renderPage = (mode: ViewerModeType = 'published') =>
        render(<ViewerPage frameDocument="frame document" instanceId="7" mode={mode} runtimeScript="runtime" />);

    const waitForSession = async (count = 1) => {
        await waitFor(() => expect(sessions).toHaveLength(count));

        return sessions[count - 1];
    };

    beforeEach(() => {
        sessions = [];

        vi.mocked(compileInWorker).mockResolvedValue({code: 'compiled app'});
        vi.mocked(loadApp).mockResolvedValue(APP);
        vi.mocked(startAppSession).mockImplementation((options) => {
            const session = {isStopped: false, options};

            sessions.push(session);

            return {
                locate: vi.fn(),
                scroll: vi.fn(),
                sendChatAnswered: vi.fn(),
                setSelecting: vi.fn(),
                stop: () => {
                    session.isStopped = true;
                },
            };
        });
    });

    afterEach(() => {
        vi.clearAllMocks();

        localStorage.clear();
    });

    it('shows the app, its owner and environment from the server and starts the compiled app', async () => {
        renderPage();

        const {options} = await waitForSession();

        expect(loadApp).toHaveBeenCalledWith('7', 'published');
        expect(compileInWorker).toHaveBeenCalledWith({source: 'app source', withLines: false});
        expect(screen.getByText('Purchase requests')).toBeInTheDocument();
        expect(screen.getByText('by Marko Horvat')).toBeInTheDocument();
        expect(screen.getByText('Production')).toBeInTheDocument();
        expect(document.title).toBe('Purchase requests - ByteChef');
        expect(options).toMatchObject({frameDocument: 'frame document', title: 'Purchase requests'});
        expect(options.workerCode).toContain('compiled app');
        expect(options.workerCode).toContain(
            '__start({"id":1050,"login":"ana@example.com","name":"Ana Kovac"},function(require,exports,React){'
        );
        expect(localStorage).toHaveLength(1);
    });

    it.each([true, false])('tells the app whether it has an icon: %s', async (hasIcon) => {
        vi.mocked(loadApp).mockResolvedValue({...APP, hasIcon});

        renderPage();

        const {options} = await waitForSession();

        expect(options.workerCode).toMatch(new RegExp(`\\n},\\d+,${hasIcon}\\);\\n$`));
    });

    it('does not call the published app a preview', async () => {
        renderPage();

        await waitForSession();

        expect(screen.queryByText('Preview')).not.toBeInTheDocument();
    });

    it('labels the preview of the accepted draft in the bar and in the tab title', async () => {
        vi.mocked(loadApp).mockResolvedValue({...APP, environment: 'DEVELOPMENT'});

        renderPage('preview');

        await waitForSession();

        expect(loadApp).toHaveBeenCalledWith('7', 'preview');
        expect(screen.getByText('Preview')).toBeInTheDocument();
        expect(screen.getByText('Development')).toBeInTheDocument();
        expect(screen.getByRole('banner')).toHaveTextContent(/Preview.*Development/);
        expect(document.title).toBe('Purchase requests (Preview) - ByteChef');
    });

    it('shows the line and column of a compile error', async () => {
        vi.mocked(compileInWorker).mockResolvedValue({
            column: 23,
            error: 'Expected corresponding JSX closing tag for <b>',
            line: 4,
        });

        renderPage();

        expect(await screen.findByText(/closing tag for <b>/)).toHaveTextContent('Line 4, column 23');
        expect(startAppSession).not.toHaveBeenCalled();
        expect(localStorage).toHaveLength(0);
    });

    it('shows why the app could not be loaded and tries again', async () => {
        vi.mocked(loadApp).mockRejectedValueOnce(new Error('You may not open this app.'));

        renderPage();

        expect(await screen.findByText('You may not open this app.')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Start again'}));

        await waitForSession();
    });

    it('tells in plain words that a limit ended the app and starts it again', async () => {
        renderPage();

        const {options} = await waitForSession();

        act(() => options.onEnd({budget: 'layout', type: 'budget'}));

        expect(
            screen.getByText(/^The app was stopped because it asked the browser to do too much/)
        ).toBeInTheDocument();
        expect(screen.getByText('Limit: layout')).toBeInTheDocument();
        expect(localStorage).toHaveLength(0);

        fireEvent.click(screen.getByRole('button', {name: 'Start again'}));

        await waitForSession(2);

        expect(loadApp).toHaveBeenCalledTimes(2);
        expect(screen.queryByText(/^The app was stopped/)).not.toBeInTheDocument();
    });

    it.each([
        ['overflow', 'The app was stopped because it sent more requests than can be handled.'],
        ['start', 'The app did not start.'],
    ] as const)('tells that the app ended with %s', async (type, message) => {
        renderPage();

        const {options} = await waitForSession();

        act(() => options.onEnd({type}));

        expect(screen.getByText(message)).toBeInTheDocument();
    });

    it('stops the app when the person asks', async () => {
        renderPage();

        const session = await waitForSession();

        fireEvent.click(screen.getByRole('button', {name: 'Stop'}));

        expect(session.isStopped).toBe(true);
        expect(screen.getByText('You stopped the app.')).toBeInTheDocument();
        expect(localStorage).toHaveLength(0);
    });

    it('asks before it starts an app that froze the last time, and shows that it starts', async () => {
        const {unmount} = renderPage();

        const {options} = await waitForSession();

        act(() => options.onEnd({type: 'unresponsive'}));

        expect(screen.getByText('The app was stopped because it stopped responding.')).toBeInTheDocument();

        unmount();

        renderPage();

        expect(await screen.findByText(/did not end normally the last time/)).toBeInTheDocument();
        expect(compileInWorker).toHaveBeenCalledTimes(1);
        expect(startAppSession).toHaveBeenCalledTimes(1);

        let finishCompile: (result: {code: string}) => void = () => undefined;

        vi.mocked(compileInWorker).mockImplementationOnce(
            () =>
                new Promise((resolve) => {
                    finishCompile = resolve;
                })
        );

        fireEvent.click(screen.getByRole('button', {name: 'Start anyway'}));

        expect(await screen.findByText('The app is starting.')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Start anyway'})).not.toBeInTheDocument();

        await act(async () => finishCompile({code: 'compiled app'}));

        await waitForSession(2);

        expect(localStorage).toHaveLength(1);
    });

    it('shows an error of the start that the person asked for', async () => {
        renderPage();

        const {options} = await waitForSession();

        act(() => options.onEnd({type: 'unresponsive'}));

        fireEvent.click(screen.getByRole('button', {name: 'Start again'}));

        await screen.findByText(/did not end normally the last time/);

        vi.mocked(compileInWorker).mockRejectedValueOnce(new Error('The browser could not start a worker.'));

        fireEvent.click(screen.getByRole('button', {name: 'Start anyway'}));

        expect(await screen.findByText('The browser could not start a worker.')).toBeInTheDocument();
    });

    it('asks after a tab that was closed while frozen', async () => {
        localStorage.setItem(
            'bytechef.appViewer.["7","1050"].closed-tab',
            JSON.stringify({state: 'running', time: Date.now()})
        );

        renderPage();

        expect(
            await screen.findByText(/did not end normally the last time/, undefined, {timeout: 10_000})
        ).toBeInTheDocument();
        expect(compileInWorker).not.toHaveBeenCalled();
    });

    it('does not ask after a tab that was closed or reloaded normally', async () => {
        renderPage();

        await waitForSession();

        window.dispatchEvent(new PageTransitionEvent('pagehide'));

        renderPage();

        await waitForSession(2);

        expect(screen.queryByText(/did not end normally/)).not.toBeInTheDocument();
    });

    it('does not ask while the app runs in another tab', async () => {
        renderPage();

        await waitForSession();

        renderPage();

        await waitFor(() => expect(sessions).toHaveLength(2), {timeout: 5000});

        expect(screen.queryByText(/did not end normally/)).not.toBeInTheDocument();
    });

    it('says that the session has ended, also when the app hides the error', async () => {
        const fetchMock = vi.fn(async () => new Response('', {status: 401}));

        vi.stubGlobal('fetch', fetchMock);

        renderPage();

        const {options} = await waitForSession();

        await act(async () => {
            await options
                .sendCall({key: 'requests', method: 'list', query: {}}, new AbortController().signal)
                .catch(() => undefined);
        });

        vi.unstubAllGlobals();

        expect(screen.getByRole('alert')).toHaveTextContent(
            'Your session has ended. Sign in to ByteChef again, then reload this page.'
        );
    });

    describe('new sources in the preview', () => {
        const NEW_APP: LoadedAppI = {...APP, sha256: 'b'.repeat(64), source: 'new source'};

        beforeEach(() => {
            vi.useFakeTimers({shouldAdvanceTime: true, toFake: ['clearTimeout', 'setTimeout']});

            vi.mocked(loadSourceState).mockResolvedValue({isRefused: false, sha256: NEW_APP.sha256});
        });

        afterEach(() => {
            vi.useRealTimers();
            vi.unstubAllGlobals();
        });

        const wait = async (seconds: number) => {
            await act(() => vi.advanceTimersByTimeAsync(seconds * 1000));
        };

        it('starts a new source by itself', async () => {
            renderPage('preview');

            const session = await waitForSession();

            vi.mocked(loadApp).mockResolvedValue(NEW_APP);

            await wait(3.1);

            await waitForSession(2);

            expect(session.isStopped).toBe(true);
            expect(compileInWorker).toHaveBeenLastCalledWith({source: 'new source', withLines: true});

            await wait(6);

            expect(sessions).toHaveLength(2);
        });

        it('starts a new source after a compile error', async () => {
            vi.mocked(compileInWorker).mockResolvedValueOnce({column: 1, error: 'Unexpected token', line: 1});

            renderPage('preview');

            expect(await screen.findByText(/Unexpected token/)).toBeInTheDocument();

            vi.mocked(loadApp).mockResolvedValue(NEW_APP);

            await wait(3.1);

            await waitForSession();

            expect(screen.queryByText(/Unexpected token/)).not.toBeInTheDocument();
        });

        it('leaves an app alone that the person stopped', async () => {
            renderPage('preview');

            await waitForSession();

            fireEvent.click(screen.getByRole('button', {name: 'Stop'}));

            await wait(9);

            expect(loadSourceState).not.toHaveBeenCalled();
            expect(sessions).toHaveLength(1);
        });

        it('does not ask for the published app', async () => {
            renderPage();

            await waitForSession();
            await wait(9);

            expect(loadSourceState).not.toHaveBeenCalled();
        });

        it('does not ask inside another page, which starts new sources itself', async () => {
            vi.stubGlobal('parent', {postMessage: vi.fn()});

            renderPage('preview');

            await waitForSession();
            await wait(9);

            expect(loadSourceState).not.toHaveBeenCalled();
        });
    });

    describe('files', () => {
        const PLACE = {column: 'photo', rowId: 7, tableKey: 'requests'};

        const chooseFile = (options: AppSessionOptionsI, file: File) => {
            const send = vi.fn();

            options.createFileTransfers(send).receive({
                column: 'photo',
                file,
                kind: 'chooseFile',
                pictures: false,
                requestId: 1,
                tableKey: 'requests',
            });

            return send;
        };

        beforeEach(() => {
            FakeUploadRequest.requests = [];

            vi.stubGlobal('XMLHttpRequest', FakeUploadRequest);
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        it('says that the session has ended when an upload is refused', async () => {
            renderPage();

            const {options} = await waitForSession();

            chooseFile(options, new File(['a'], 'a.pdf'));

            await waitFor(() => expect(FakeUploadRequest.requests).toHaveLength(1));

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            FakeUploadRequest.requests[0].answer(401);

            expect(await screen.findByRole('alert')).toHaveTextContent('Your session has ended.');
        });

        it.each(['loadPicture', 'saveFile'])('says that the session has ended when %s is refused', async (kind) => {
            vi.stubGlobal(
                'fetch',
                vi.fn(async () => new Response('', {status: 401}))
            );

            renderPage();

            const {options} = await waitForSession();

            options.createFileTransfers(vi.fn()).receive({...PLACE, kind, requestId: 1});

            expect(await screen.findByRole('alert')).toHaveTextContent('Your session has ended.');
        });

        it('takes the size limit from the server', async () => {
            vi.mocked(loadApp).mockResolvedValue({...APP, maxFileSizeBytes: 1_048_576});

            renderPage();

            const {options} = await waitForSession();

            const send = chooseFile(options, new File([new Uint8Array(1_048_577)], 'a.pdf'));

            await waitFor(() =>
                expect(send.mock.lastCall?.[0]).toMatchObject({
                    kind: 'fileFailed',
                    message: 'The file is larger than 1 MB',
                })
            );
        });

        it('offers a stored file in the bar', async () => {
            vi.stubGlobal(
                'fetch',
                vi.fn(
                    async () => new Response('file', {headers: {'Content-Disposition': 'attachment; filename="a.pdf"'}})
                )
            );

            renderPage();

            const {options} = await waitForSession();

            options.createFileTransfers(vi.fn()).receive({...PLACE, kind: 'saveFile', requestId: 1});

            expect(await screen.findByRole('button', {name: 'Save a.pdf'})).toBeInTheDocument();
        });
    });

    describe('links', () => {
        const openLink = (options: AppSessionOptionsI, address: string) => {
            act(() => options.onOpenLink(address));
            act(() => {
                vi.advanceTimersToNextFrame();
                vi.advanceTimersToNextFrame();
                vi.advanceTimersByTime(700);
            });
        };

        const clickButton = (name: string) => fireEvent.click(screen.getByRole('button', {name}));

        beforeEach(() => {
            vi.useFakeTimers({toFake: ['cancelAnimationFrame', 'performance', 'requestAnimationFrame']});
            vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());

            vi.stubGlobal('location', {...window.location, origin: 'http://localhost:3000'});
        });

        afterEach(() => {
            vi.unstubAllGlobals();
            vi.useRealTimers();
        });

        it.each(['https://example.com/a', 'mailto:ana@example.com'])(
            'opens %s after the person agrees',
            async (address) => {
                renderPage();

                const {options} = await waitForSession();

                openLink(options, address);

                expect(screen.getByRole('region', {name: 'Address'})).toHaveTextContent(address);
                expect(window.open).not.toHaveBeenCalled();

                clickButton('Open');

                expect(vi.mocked(window.open).mock.calls).toEqual([[address, '_blank', 'noopener,noreferrer']]);
                expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            }
        );

        it('opens nothing when the person cancels, and never restarts the app', async () => {
            renderPage();

            const session = await waitForSession();

            openLink(session.options, 'https://example.com/a');
            clickButton('Cancel');

            expect(window.open).not.toHaveBeenCalled();
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            openLink(session.options, 'https://example.com/b');
            clickButton('Open');

            expect(vi.mocked(window.open).mock.calls).toEqual([
                ['https://example.com/b', '_blank', 'noopener,noreferrer'],
            ]);
            expect(startAppSession).toHaveBeenCalledTimes(1);
            expect(session.isStopped).toBe(false);
        });

        it.each(['Cancel', 'Open'])('gives the focus back to the app after %s', async (name) => {
            renderPage();

            const {options} = await waitForSession();

            const frame = options.container.appendChild(document.createElement('iframe'));

            openLink(options, 'https://example.com/a');

            expect(screen.getByRole('button', {name: 'Cancel'})).toHaveFocus();

            clickButton(name);

            await waitFor(() => expect(frame).toHaveFocus());
        });

        it('leaves the focus on a second question that opens right after the first one', async () => {
            renderPage();

            const {options} = await waitForSession();

            const frame = options.container.appendChild(document.createElement('iframe'));

            const focusFrame = vi.spyOn(frame, 'focus');

            openLink(options, 'https://example.com/first');
            clickButton('Cancel');
            openLink(options, 'https://example.com/second');

            await act(() => new Promise<void>((resolve) => setTimeout(resolve)));

            expect(focusFrame).not.toHaveBeenCalled();
            expect(screen.getByRole('button', {name: 'Cancel'})).toHaveFocus();

            clickButton('Cancel');

            await waitFor(() => expect(frame).toHaveFocus());
        });

        it('keeps the first address while the person decides', async () => {
            renderPage();

            const {options} = await waitForSession();

            openLink(options, 'https://example.com/first');
            openLink(options, 'https://example.com/second');

            expect(screen.getByRole('region', {name: 'Address'})).toHaveTextContent('https://example.com/first');

            clickButton('Open');

            expect(vi.mocked(window.open).mock.calls).toEqual([
                ['https://example.com/first', '_blank', 'noopener,noreferrer'],
            ]);
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        });

        it.each(['http://localhost:9555/x', 'https://bytechef.example.com/automation'])(
            'refuses %s, an address of ByteChef, and reports it',
            async (address) => {
                vi.mocked(loadApp).mockResolvedValue({...APP, publicUrl: 'https://bytechef.example.com'});

                renderPage();

                const {options} = await waitForSession();

                openLink(options, address);

                expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
                expect(
                    screen.getByText(/A link to the address of ByteChef cannot be opened from an app\./)
                ).toBeInTheDocument();
            }
        );

        it('ignores an address that no link can have', async () => {
            renderPage();

            const {options} = await waitForSession();

            openLink(options, 'javascript:alert(1)');

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            expect(screen.queryByText(/The app reported/)).not.toBeInTheDocument();
        });

        it.each([
            [
                'the person stops the app',
                () => fireEvent.click(screen.getByRole('button', {hidden: true, name: 'Stop'})),
            ],
            ['the app ends', ({onEnd}: AppSessionOptionsI) => act(() => onEnd({type: 'overflow'}))],
        ])('closes the question when %s', async (_, end) => {
            renderPage();

            const {options} = await waitForSession();

            const frame = options.container.appendChild(document.createElement('iframe'));

            const focusFrame = vi.spyOn(frame, 'focus');

            openLink(options, 'https://example.com/a');
            end(options);

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            clickButton('Start again');

            await waitForSession(2);

            expect(focusFrame).not.toHaveBeenCalled();
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            expect(window.open).not.toHaveBeenCalled();
        });
    });

    describe('downloads', () => {
        const REQUESTS: DownloadContentType = {columns: ['Item'], fileName: 'requests', rows: [['Desk']]};
        const NOTES: DownloadContentType = {fileName: 'notes', text: 'Remember the desk'};

        let savedFiles: {blob: Blob; name: string}[];

        const wait = (time: number) =>
            act(() => {
                vi.advanceTimersToNextFrame();
                vi.advanceTimersToNextFrame();
                vi.advanceTimersByTime(time);
            });

        const prepareFile = ({onDownload}: AppSessionOptionsI, content: DownloadContentType = REQUESTS, time = 600) => {
            act(() => onDownload(content));

            wait(time);
        };

        const clickButton = (name: string) => fireEvent.click(screen.getByRole('button', {name}));

        const expectNoBar = () => {
            expect(screen.queryByRole('button', {name: 'Cancel'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Dismiss'})).not.toBeInTheDocument();
            expect(screen.getByRole('status')).toBeEmptyDOMElement();
        };

        beforeEach(() => {
            vi.useFakeTimers({toFake: ['cancelAnimationFrame', 'performance', 'requestAnimationFrame']});
            vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());

            let blob: Blob;

            savedFiles = [];

            const createObjectURL = (file: Blob) => {
                blob = file;

                return 'blob:file';
            };

            vi.stubGlobal('URL', Object.assign(class extends URL {}, {createObjectURL, revokeObjectURL: vi.fn()}));
            vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
                savedFiles.push({blob, name: this.download});
            });
        });

        afterEach(() => {
            vi.restoreAllMocks();
            vi.unstubAllGlobals();
            vi.useRealTimers();
        });

        it('shows the bar above the app, announces the file and saves nothing by itself', async () => {
            renderPage();

            const {options} = await waitForSession();

            const status = screen.getByRole('status');

            expectNoBar();

            prepareFile(options);

            const saveButton = screen.getByRole('button', {name: 'Save requests.csv'});

            expect(saveButton.compareDocumentPosition(options.container)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
            expect(options.container).toBeInTheDocument();
            expect(screen.getByRole('status')).toBe(status);
            expect(status).toHaveTextContent('The app prepared a file: requests.csv');
            expect(savedFiles).toEqual([]);
        });

        it('shows and announces that rows are missing in the file', async () => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options, {...REQUESTS, isPartial: true});

            expect(screen.getByRole('status')).toHaveTextContent(
                /^The app prepared a file: requests\.csv\. There are more rows than this file holds\.$/
            );
            expect(screen.getByText('There are more rows than this file holds.')).toBeInTheDocument();

            clickButton('Save requests.csv');

            expect(savedFiles).toHaveLength(1);
        });

        it('saves the file and removes the bar', async () => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);
            clickButton('Save requests.csv');

            expect(savedFiles).toEqual([{blob: expect.any(Blob), name: 'requests.csv'}]);
            expect(savedFiles[0].blob.type).toBe('text/csv;charset=utf-8');
            expectNoBar();
        });

        it('only removes the bar when the person dismisses the file', async () => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);
            clickButton('Dismiss');

            expect(savedFiles).toEqual([]);
            expectNoBar();
        });

        it.each(['Save requests.csv', 'Dismiss'])('gives the focus to the app after %s', async (name) => {
            renderPage();

            const {options} = await waitForSession();

            const frame = options.container.appendChild(document.createElement('iframe'));

            prepareFile(options);

            act(() => screen.getByRole('button', {name}).focus());

            clickButton(name);

            expect(frame).toHaveFocus();
        });

        it('keeps the bar at its place when a report or the message of an ended session arrives', async () => {
            vi.stubGlobal(
                'fetch',
                vi.fn(async () => new Response('', {status: 401}))
            );

            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);

            const saveButton = screen.getByRole('button', {name: 'Save requests.csv'});

            act(() => options.onReport({kind: 'error', message: 'Broken'}));

            await act(async () => {
                await options
                    .sendCall({key: 'requests', method: 'list', query: {}}, new AbortController().signal)
                    .catch(() => undefined);
            });

            const sessionMessage = screen.getByRole('alert');
            const reports = screen.getByText('The app reported a problem');

            expect(screen.getByRole('button', {name: 'Save requests.csv'})).toBe(saveButton);
            expect(saveButton.compareDocumentPosition(sessionMessage)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
            expect(saveButton.compareDocumentPosition(reports)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
        });

        it('announces a file also while the question of a link is open', async () => {
            renderPage();

            const {options} = await waitForSession();

            act(() => options.onOpenLink('https://example.com/a'));

            prepareFile(options);

            expect(screen.getByRole('alertdialog')).toBeInTheDocument();
            expect(
                screen.getByText('The app prepared a file: requests.csv', {selector: '[role="status"] span'})
            ).toBeInTheDocument();
        });

        it.each(['Save requests.csv', 'Dismiss'])(
            'gives the focus to the app when a new file replaces the bar with the focus on %s',
            async (name) => {
                renderPage();

                const {options} = await waitForSession();

                const frame = options.container.appendChild(document.createElement('iframe'));

                prepareFile(options);

                act(() => screen.getByRole('button', {name}).focus());

                prepareFile(options, NOTES);

                expect(frame).toHaveFocus();
            }
        );

        it('leaves the focus outside the bar where it is when a file arrives', async () => {
            renderPage();

            const {options} = await waitForSession();

            options.container.appendChild(document.createElement('iframe'));

            const stopButton = screen.getByRole('button', {name: 'Stop'});

            act(() => stopButton.focus());

            prepareFile(options);
            prepareFile(options, NOTES);

            expect(stopButton).toHaveFocus();
        });

        it('replaces a file by the next one and starts its time anew', async () => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);
            prepareFile(options, NOTES, 400);

            expect(screen.queryByRole('button', {name: 'Save requests.csv'})).not.toBeInTheDocument();
            expect(screen.getByRole('status')).toHaveTextContent(/^The app prepared a file: notes\.txt$/);

            clickButton('Save notes.txt');
            clickButton('Dismiss');

            expect(savedFiles).toEqual([]);

            wait(500);
            clickButton('Save notes.txt');

            expect(savedFiles.map(({name}) => name)).toEqual(['notes.txt']);
            expectNoBar();
        });

        it('starts the time anew also for a file of the same name', async () => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);
            prepareFile(options, REQUESTS, 400);
            clickButton('Save requests.csv');

            expect(savedFiles).toEqual([]);
        });

        it('refuses the release of an unseen touch once for every file', async () => {
            renderPage();

            const {options} = await waitForSession();

            const releaseTouch = (name: string) =>
                fireEvent(
                    screen.getByRole('button', {name}),
                    new PointerEvent('click', {bubbles: true, cancelable: true, detail: 1, pointerType: 'touch'})
                );

            prepareFile(options);
            wait(1000);
            releaseTouch('Save requests.csv');
            prepareFile(options, NOTES, 1000);
            wait(1000);
            releaseTouch('Save notes.txt');

            expect(savedFiles).toEqual([]);

            wait(500);
            releaseTouch('Save notes.txt');

            expect(savedFiles.map(({name}) => name)).toEqual(['notes.txt']);
        });

        describe('stored', () => {
            const PLACE = {column: 'photo', rowId: 7, tableKey: 'requests'};

            let loads: {answer: (response: Response) => void; signal: AbortSignal}[];
            let send: ReturnType<typeof vi.fn<(message: FileAnswerType) => void>>;
            let transfers: FileTransfersI;

            const openPage = async () => {
                renderPage();

                const {options} = await waitForSession();

                transfers = options.createFileTransfers(send);

                vi.useFakeTimers({
                    toFake: [
                        'cancelAnimationFrame',
                        'clearTimeout',
                        'performance',
                        'requestAnimationFrame',
                        'setTimeout',
                    ],
                });

                return options;
            };

            const startLoading = (requestId: number) =>
                act(async () => transfers.receive({...PLACE, kind: 'saveFile', requestId}));

            const requestFile = async (requestId: number) => {
                await startLoading(requestId);

                act(() => vi.advanceTimersByTime(300));
            };

            const waitUntil = (check: () => void) =>
                act(async () => {
                    await vi.waitFor(check, {interval: 1, timeout: 1000});
                });

            const answer = async (index: number, name = 'a.pdf', content: BodyInit = 'file') => {
                const headers = {'Content-Disposition': `attachment; filename*=UTF-8''${encodeURIComponent(name)}`};

                loads[index].answer(new Response(content, {headers}));

                await waitUntil(() => expect(send.mock.lastCall?.[0]).toMatchObject({kind: 'fileReady'}));

                expect(screen.getByRole('button', {name: /^Save /})).toBeInTheDocument();
            };

            beforeEach(() => {
                loads = [];
                send = vi.fn<(message: FileAnswerType) => void>();

                vi.stubGlobal(
                    'fetch',
                    vi.fn<typeof fetch>(
                        (_, init) =>
                            new Promise((resolve, reject) => {
                                const signal = init!.signal!;

                                loads.push({answer: resolve, signal});

                                signal.addEventListener('abort', () => reject(signal.reason));
                            })
                    )
                );
            });

            it('says that it gets the file, then offers and saves it, also above 5 MB', async () => {
                const content = new Uint8Array(MAXIMUM_DOWNLOAD_BYTES + 1);

                await openPage();
                await requestFile(1);

                expect(screen.getByRole('status')).toHaveTextContent(/^Getting the file\u2026$/);
                expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
                expect(screen.queryByRole('button', {name: 'Dismiss'})).not.toBeInTheDocument();

                await answer(0, 'a.pdf', content);

                expect(screen.getByRole('status')).toHaveTextContent(/^The file is ready: a\.pdf$/);
                expect(screen.queryByRole('button', {name: 'Cancel'})).not.toBeInTheDocument();
                expect(savedFiles).toEqual([]);

                wait(600);
                clickButton('Save a.pdf');

                expect(savedFiles.map(({name}) => name)).toEqual(['a.pdf']);
                expect(savedFiles[0].blob.size).toBe(content.length);
                expect(savedFiles[0].blob.type).toBe('application/octet-stream');
                expectNoBar();
            });

            it('shows and saves the cleaned name', async () => {
                await openPage();
                await requestFile(1);
                await answer(0, '../photo.jpg\u202egnp.exe');

                expect(screen.getByRole('status')).toHaveTextContent(/^The file is ready: _photo\.jpggnp\.exe$/);

                wait(600);
                clickButton('Save _photo.jpggnp.exe');

                expect(savedFiles.map(({name}) => name)).toEqual(['_photo.jpggnp.exe']);
            });

            it('cancels the request, frees the button and gives the focus to the app', async () => {
                const options = await openPage();

                const frame = options.container.appendChild(document.createElement('iframe'));

                await requestFile(1);

                wait(600);
                clickButton('Cancel');

                expect(loads[0].signal.aborted).toBe(true);
                expect(send.mock.calls.map(([message]) => message)).toMatchObject([{kind: 'fileReady', requestId: 1}]);
                expect(frame).toHaveFocus();
                expectNoBar();
            });

            it('starts the time anew when the file arrives under the pointer', async () => {
                await openPage();
                await requestFile(1);

                wait(5000);

                await answer(0);

                wait(400);
                clickButton('Save a.pdf');
                clickButton('Dismiss');

                expect(savedFiles).toEqual([]);
                expect(screen.getByRole('button', {name: 'Save a.pdf'})).toBeInTheDocument();
            });

            it('keeps Cancel within reach when the app asks for one file after the other', async () => {
                await openPage();
                await requestFile(1);

                wait(400);

                await requestFile(2);

                wait(200);
                clickButton('Cancel');

                expect(loads.map(({signal}) => signal.aborted)).toEqual([true, true]);
                expectNoBar();
            });

            it.each(['Save requests.csv', 'Dismiss'])(
                'keeps the bar of a load that starts right before a click on %s',
                async (name) => {
                    const options = await openPage();

                    prepareFile(options);

                    await act(async () => {
                        transfers.receive({...PLACE, kind: 'saveFile', requestId: 1});

                        clickButton(name);
                    });

                    wait(300);

                    expect(loads[0].signal.aborted).toBe(false);
                    expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
                }
            );

            it('keeps the bar of a load that starts right before a click on Cancel of the one before', async () => {
                await openPage();
                await requestFile(1);

                wait(600);

                await act(async () => {
                    transfers.receive({...PLACE, kind: 'saveFile', requestId: 2});

                    clickButton('Cancel');
                });

                expect(loads.map(({signal}) => signal.aborted)).toEqual([true, false]);
                expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
            });

            it('replaces a prepared file by a stored one', async () => {
                const options = await openPage();

                prepareFile(options);

                await requestFile(1);

                expect(screen.queryByRole('button', {name: 'Save requests.csv'})).not.toBeInTheDocument();

                await answer(0);

                expect(screen.getByRole('button', {name: 'Save a.pdf'})).toBeInTheDocument();
            });

            it('ends the running load for a prepared file and keeps that file', async () => {
                const options = await openPage();

                await requestFile(1);

                prepareFile(options, NOTES);

                await act(async () => undefined);

                expect(loads[0].signal.aborted).toBe(true);
                expect(send).toHaveBeenCalledTimes(1);
                expect(screen.getByRole('status')).toHaveTextContent(/^The app prepared a file: notes\.txt$/);
                expect(screen.queryByRole('button', {name: 'Cancel'})).not.toBeInTheDocument();
            });

            it('goes on loading when a prepared file is too large', async () => {
                const options = await openPage();

                await requestFile(1);

                expect(() => options.onDownload({fileName: 'a', text: 'a'.repeat(MAXIMUM_DOWNLOAD_BYTES + 1)})).toThrow(
                    DOWNLOAD_TOO_LARGE_MESSAGE
                );

                expect(loads[0].signal.aborted).toBe(false);
                expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
            });

            it('removes the bar and gives its focus to the app when the load fails', async () => {
                const options = await openPage();

                const frame = options.container.appendChild(document.createElement('iframe'));

                await requestFile(1);

                act(() => screen.getByRole('button', {name: 'Cancel'}).focus());

                await act(async () => loads[0].answer(new Response('{"detail": "No file"}', {status: 404})));

                await waitUntil(() => expect(send).toHaveBeenCalled());

                expectNoBar();

                expect(frame).toHaveFocus();
                expect(send.mock.lastCall?.[0]).toMatchObject({kind: 'fileFailed', message: 'No file'});
            });

            it.each([
                ['the person stops the app', () => clickButton('Stop')],
                ['the app ends', ({onEnd}: AppSessionOptionsI) => act(() => onEnd({type: 'unresponsive'}))],
            ])('removes the bar of a running load when %s', async (_, end) => {
                const options = await openPage();

                await requestFile(1);

                end(options);

                expectNoBar();
                expect(screen.queryByRole('button', {name: 'Cancel'})).not.toBeInTheDocument();
            });

            it('shows and says nothing before 300 ms, but takes an older file away at once', async () => {
                const options = await openPage();

                prepareFile(options);

                await startLoading(1);

                expectNoBar();

                act(() => vi.advanceTimersByTime(299));

                expectNoBar();

                act(() => vi.advanceTimersByTime(1));

                expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
                expect(screen.getByRole('status')).toHaveTextContent(/^Getting the file\u2026$/);
            });

            it('goes straight to the file when it arrives before 300 ms', async () => {
                await openPage();
                await startLoading(1);
                await answer(0);

                wait(1000);

                expect(screen.getByRole('status')).toHaveTextContent(/^The file is ready: a\.pdf$/);
                expect(screen.queryByRole('button', {name: 'Cancel'})).not.toBeInTheDocument();
            });

            it.each([
                [
                    'the load fails',
                    0,
                    async () => {
                        loads[0].answer(new Response('', {status: 404}));

                        await waitUntil(() => expect(send).toHaveBeenCalled());
                    },
                ],
                ['the frame cancels', 0, async () => transfers.receive({kind: 'cancelFile', requestId: 1})],
                ['the person stops the app', 1, async () => clickButton('Stop')],
                ['the app ends', 1, async ({onEnd}: AppSessionOptionsI) => onEnd({type: 'overflow'})],
            ])(
                'never shows the bar when %s before 300 ms, and leaves only the time limits of the request',
                async (_, timerCount, end) => {
                    const options = await openPage();

                    await startLoading(1);
                    await act(async () => end(options));

                    expect(vi.getTimerCount()).toBe(timerCount);

                    wait(1000);

                    expectNoBar();
                }
            );

            it('leaves only the time limit of the request when the page is closed', async () => {
                await openPage();
                await startLoading(1);

                cleanup();

                expect(vi.getTimerCount()).toBe(1);
            });

            it('keeps a prepared file that arrives before 300 ms', async () => {
                const options = await openPage();

                await startLoading(1);

                prepareFile(options, NOTES, 1000);

                expect(loads[0].signal.aborted).toBe(true);
                expect(screen.getByRole('status')).toHaveTextContent(/^The app prepared a file: notes\.txt$/);
            });

            it('counts the 300 ms anew for a newer load', async () => {
                await openPage();
                await startLoading(1);

                act(() => vi.advanceTimersByTime(200));

                await startLoading(2);

                act(() => vi.advanceTimersByTime(299));

                expectNoBar();

                act(() => vi.advanceTimersByTime(1));

                wait(600);
                clickButton('Cancel');

                expect(loads.map(({signal}) => signal.aborted)).toEqual([true, true]);
                expectNoBar();
            });

            it('leaves a visible bar and its focus alone for the next load', async () => {
                const options = await openPage();

                options.container.appendChild(document.createElement('iframe'));

                await requestFile(1);

                const cancelButton = screen.getByRole('button', {name: 'Cancel'});

                act(() => cancelButton.focus());

                await startLoading(2);

                expect(screen.getByRole('button', {name: 'Cancel'})).toBe(cancelButton);
                expect(cancelButton).toHaveFocus();

                wait(600);
                clickButton('Cancel');

                expect(loads.map(({signal}) => signal.aborted)).toEqual([true, true]);
            });
        });

        it('never restarts the app', async () => {
            renderPage();

            const session = await waitForSession();

            prepareFile(session.options);
            clickButton('Save requests.csv');
            prepareFile(session.options, NOTES);
            clickButton('Dismiss');

            expect(startAppSession).toHaveBeenCalledTimes(1);
            expect(session.isStopped).toBe(false);
        });

        it.each([
            ['the person stops the app', () => clickButton('Stop')],
            ['the app ends', ({onEnd}: AppSessionOptionsI) => act(() => onEnd({type: 'overflow'}))],
        ])('removes the bar when %s, also after a new start', async (_, end) => {
            renderPage();

            const {options} = await waitForSession();

            prepareFile(options);
            end(options);

            expectNoBar();

            clickButton('Start again');

            await waitForSession(2);

            expectNoBar();
            expect(savedFiles).toEqual([]);
        });

        it('leaves a file that is too large to the app and does not report it', async () => {
            const fetchMock = vi.fn<typeof fetch>(async () => new Response(null, {status: 204}));

            vi.stubGlobal('fetch', fetchMock);

            renderPage('preview');

            const {options} = await waitForSession();

            expect(() => options.onDownload({fileName: 'a', text: '\u20ac'.repeat(2_000_000)})).toThrow(
                DOWNLOAD_TOO_LARGE_MESSAGE
            );

            await act(async () => undefined);

            expectNoBar();
            expect(screen.queryByText(/reported/)).not.toBeInTheDocument();
            expect(getPosts(fetchMock)).toEqual([]);
        });
    });

    describe('reports to the server', () => {
        let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

        const getReports = () =>
            getPosts(fetchMock).map(([url, init]) => {
                expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/preview-reports');

                return JSON.parse(init!.body as string);
            });

        beforeEach(() => {
            fetchMock = vi.fn<typeof fetch>(async () => new Response(null, {status: 204}));

            vi.stubGlobal('fetch', fetchMock);
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        it('reports a compile error of the preview with its line and column', async () => {
            vi.mocked(compileInWorker).mockResolvedValue({column: 23, error: 'Expected a closing tag', line: 4});

            renderPage('preview');

            await screen.findByText(/Expected a closing tag/);

            expect(getReports()).toEqual([
                {
                    errors: [{column: 23, detail: 'Expected a closing tag', line: 4, place: 'COMPILE'}],
                    sha256: APP.sha256,
                    state: 'FAILED',
                },
            ]);
        });

        it('reports that the preview runs after its first screen and not before', async () => {
            renderPage('preview');

            const {options} = await waitForSession();

            expect(getPosts(fetchMock)).toEqual([]);

            act(() => options.onRendered());

            expect(getReports()).toEqual([{errors: [], sha256: APP.sha256, state: 'RUNNING'}]);
        });

        it('reports that the preview waits for the person, and then that it runs', async () => {
            const {unmount} = renderPage('preview');

            const {options} = await waitForSession();

            act(() => options.onEnd({type: 'unresponsive'}));

            unmount();

            await act(async () => undefined);

            fetchMock.mockClear();

            renderPage('preview');

            const startButton = await screen.findByRole('button', {name: 'Start anyway'});

            expect(getReports()).toEqual([{errors: [], sha256: APP.sha256, state: 'ASKING'}]);

            fireEvent.click(startButton);

            const {options: secondOptions} = await waitForSession(2);

            await act(async () => secondOptions.onRendered());

            expect(getReports().map(({state}) => state)).toEqual(['ASKING', 'RUNNING']);
        });

        it('reports errors, failed calls and the end of the preview', async () => {
            const {unmount} = renderPage('preview');

            const {options} = await waitForSession();

            act(() => options.onReport({kind: 'error', line: 17, message: 'Broken', where: 'event'}));

            await waitFor(() => expect(getReports()).toHaveLength(1));

            act(() => {
                options.onCallError(new Error('Refused'));
                options.onEnd({budget: 'layout', type: 'budget'});
            });

            await waitFor(() => expect(getReports()).toHaveLength(2));

            expect(getReports()[1]).toEqual({
                errors: [
                    {code: 'event', detail: 'Broken', line: 17, place: 'RUNTIME'},
                    {detail: 'Refused', place: 'CALL'},
                    {code: 'layout', place: 'BUDGET'},
                ],
                sha256: APP.sha256,
                state: 'ENDED',
            });

            unmount();
        });

        it('reports a refused link of the preview', async () => {
            vi.mocked(loadApp).mockResolvedValue({...APP, publicUrl: 'https://bytechef.example.com'});

            renderPage('preview');

            const {options} = await waitForSession();

            await act(async () => options.onOpenLink('https://bytechef.example.com/automation'));

            expect(getReports()).toEqual([
                {
                    errors: [
                        {
                            code: 'event',
                            detail: 'A link to the address of ByteChef cannot be opened from an app.',
                            place: 'RUNTIME',
                        },
                    ],
                    sha256: APP.sha256,
                    state: 'FAILED',
                },
            ]);
        });

        it('reports nothing when the person stops the preview', async () => {
            renderPage('preview');

            await waitForSession();

            fireEvent.click(screen.getByRole('button', {name: 'Stop'}));

            expect(getPosts(fetchMock)).toEqual([]);
        });

        it('reports a new run of the same source afresh, without late messages of the run before', async () => {
            renderPage('preview');

            const {options} = await waitForSession();

            act(() => options.onEnd({type: 'overflow'}));

            fireEvent.click(screen.getByRole('button', {name: 'Start again'}));

            const {options: secondOptions} = await waitForSession(2);

            await act(async () => {
                options.onCallError(new Error('Too late'));
                options.onRendered();
            });

            expect(getReports().map(({state}) => state)).toEqual(['ENDED']);

            await act(async () => secondOptions.onRendered());

            expect(getReports().slice(1)).toEqual([{errors: [], sha256: APP.sha256, state: 'RUNNING'}]);
        });

        it('reports nothing more once the page is closed', async () => {
            const {unmount} = renderPage('preview');

            const {options} = await waitForSession();

            unmount();

            options.onRendered();
            options.onCallError(new Error('Too late'));

            expect(getPosts(fetchMock)).toEqual([]);
        });

        it('reports nothing more of a preview once another one is shown', async () => {
            const {rerender} = renderPage('preview');

            const {options} = await waitForSession();

            rerender(
                <ViewerPage frameDocument="frame document" instanceId="8" mode="preview" runtimeScript="runtime" />
            );

            act(() => options.onCallError(new Error('Too late')));

            expect(getPosts(fetchMock)).toEqual([]);
        });

        it('reports when the page is mounted twice, as in strict mode', async () => {
            render(
                <StrictMode>
                    <ViewerPage frameDocument="frame document" instanceId="7" mode="preview" runtimeScript="runtime" />
                </StrictMode>
            );

            await waitFor(() => expect(sessions.length).toBeGreaterThan(0));

            act(() => sessions.at(-1)!.options.onRendered());

            expect(getReports().map(({state}) => state)).toEqual(['RUNNING']);
        });

        it('does not show a failed call that the app handles', async () => {
            renderPage('preview');

            const {options} = await waitForSession();

            await act(async () => options.onCallError(new Error('Refused')));

            expect(getReports().map(({state}) => state)).toEqual(['FAILED']);
            expect(screen.queryByText(/reported a problem/)).not.toBeInTheDocument();
        });

        it('sends nothing for the published app', async () => {
            vi.mocked(compileInWorker).mockResolvedValueOnce({error: 'Expected a closing tag'});

            renderPage('published');

            fireEvent.click(await screen.findByRole('button', {name: 'Start again'}));

            const {options} = await waitForSession();

            act(() => {
                options.onRendered();
                options.onReport({kind: 'error', message: 'Broken'});
                options.onCallError(new Error('Refused'));
                options.onEnd({type: 'overflow'});
            });

            expect(fetchMock).not.toHaveBeenCalled();
        });

        it('keeps the app running when a report cannot be sent', async () => {
            fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

            renderPage('preview');

            const session = await waitForSession();

            await act(async () => session.options.onRendered());

            expect(getPosts(fetchMock)).toHaveLength(1);
            expect(session.isStopped).toBe(false);
            expect(screen.getByRole('button', {name: 'Stop'})).toBeInTheDocument();
            expect(screen.queryByText(/reported/)).not.toBeInTheDocument();
        });
    });

    it('shows reports of the app as text, the latest first and not too many', async () => {
        renderPage();

        const {options} = await waitForSession();

        act(() => {
            options.onReport({kind: 'error', line: 17, message: '<img src=x onerror=alert(1)> Sign in again'});

            for (let index = 0; index < 30; index++) {
                options.onReport({kind: 'renderError', message: `refused ${index}`});
            }
        });

        expect(screen.getByText('The app reported 31 problems')).toBeInTheDocument();
        expect(document.querySelector('img')).toBeNull();
        expect(screen.getAllByRole('listitem')).toHaveLength(20);
        expect(screen.getAllByRole('listitem')[0]).toHaveTextContent(
            'A part of the app could not be shown: refused 29'
        );
    });
});
