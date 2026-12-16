import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {ViewerPage} from '../ViewerPage';
import {type AppSessionOptionsI, startAppSession} from '../appSession';
import {compileInWorker} from '../compile';
import {type LoadedAppI, type ViewerModeType, loadApp} from '../loadApp';

vi.mock('../appSession', () => ({startAppSession: vi.fn()}));
vi.mock('../compile', () => ({compileInWorker: vi.fn()}));
vi.mock('../loadApp', () => ({loadApp: vi.fn()}));

const APP: LoadedAppI = {
    appName: 'Purchase requests',
    environment: 'PRODUCTION',
    ownerName: 'Marko Horvat',
    source: 'app source',
    user: {id: 1050, login: 'ana@example.com', name: 'Ana Kovac'},
};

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
        expect(compileInWorker).toHaveBeenCalledWith('app source');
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
