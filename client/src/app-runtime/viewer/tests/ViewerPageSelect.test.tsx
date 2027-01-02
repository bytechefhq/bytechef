import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {userEvent} from '@testing-library/user-event';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {ViewerPage} from '../ViewerPage';
import {type AppSessionOptionsI, startAppSession} from '../appSession';
import {compileInWorker} from '../compile';
import {type LoadedAppI, loadApp, loadSourceState} from '../loadApp';

import type {LocatedElementI} from '../elementQuestions';

vi.mock('../appSession', () => ({startAppSession: vi.fn()}));
vi.mock('../compile', () => ({compileInWorker: vi.fn()}));
vi.mock('../loadApp', () => ({loadApp: vi.fn(), loadSourceState: vi.fn()}));
vi.mock('../chat/ChatPane', () => ({default: () => <p>Chat pane</p>}));

const APP: LoadedAppI = {
    appName: 'Purchase requests',
    environment: 'DEVELOPMENT',
    hasIcon: false,
    maxFileSizeBytes: 10485760,
    sha256: 'a'.repeat(64),
    source: 'app source',
    user: {id: 1050, login: 'ana@example.com', name: 'Ana Kovac'},
};

const ELEMENTS = [
    {line: 5, name: 'Card'},
    {line: 6, name: 'Button', parent: 0},
    {line: 7, name: 'Chat', parent: 0},
];

const LAYER_NAME = 'Select a part of the app';
const RECT = {height: 20, width: 30, x: 10, y: 10};

describe('ViewerPage while selecting', () => {
    const fetchMock = vi.fn<typeof fetch>();
    const locate = vi.fn<(target: object) => Promise<LocatedElementI | undefined>>();
    const scroll = vi.fn();
    const setSelecting = vi.fn();

    let options: AppSessionOptionsI;

    const answerPost = (answer: (body: string) => Response) =>
        fetchMock.mockImplementation(async (_, init) =>
            init?.method === 'POST' ? answer(init.body as string) : new Response(null, {status: 204})
        );

    const getChanges = () => fetchMock.mock.calls.filter(([, init]) => init?.method !== undefined);

    const start = async (mode: 'preview' | 'published' = 'preview') => {
        render(<ViewerPage frameDocument="frame" instanceId="7" mode={mode} runtimeScript="runtime" />);

        await waitFor(() => expect(startAppSession).toHaveBeenCalled());
    };

    const startSelecting = async () => {
        await start();

        await userEvent.click(screen.getByRole('button', {name: 'Select'}));

        return await screen.findByRole('application', {name: LAYER_NAME});
    };

    const panel = {document: document.implementation.createHTMLDocument(), postMessage: vi.fn()};

    const getPanelMessages = (kind: string) =>
        panel.postMessage.mock.calls.filter(([message]) => message.kind === kind);

    const sendFromPanel = (data: object, {origin = window.location.origin, source = panel as unknown} = {}) => {
        const event = new MessageEvent('message', {data, origin});

        Object.defineProperty(event, 'source', {value: source});

        fireEvent(window, event);
    };

    const startInPanel = async (mode: 'preview' | 'published' = 'preview') => {
        vi.spyOn(window, 'parent', 'get').mockReturnValue(panel as unknown as Window);
        vi.stubGlobal('location', {...window.location, origin: 'https://bytechef.example.com'});

        await start(mode);
    };

    const startSelectingInPanel = async () => {
        await startInPanel();

        sendFromPanel({button: 'select', instanceId: '7', kind: 'pressAppViewerButton'});

        return await screen.findByRole('application', {name: LAYER_NAME});
    };

    beforeEach(() => {
        vi.mocked(compileInWorker).mockResolvedValue({code: 'compiled app', elements: ELEMENTS});
        vi.mocked(loadApp).mockResolvedValue(APP);
        vi.mocked(loadSourceState).mockResolvedValue({isRefused: false});
        vi.mocked(startAppSession).mockImplementation((sessionOptions) => {
            options = sessionOptions;

            return {locate, scroll, sendChatAnswered: vi.fn(), setSelecting, stop: vi.fn()};
        });

        answerPost((body) => new Response(body));
        locate.mockResolvedValue({line: 6, rect: RECT});
        setSelecting.mockImplementation((isOn: boolean) => options.onSelecting?.(isOn));

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.clearAllMocks();
        vi.restoreAllMocks();
        vi.unstubAllGlobals();

        localStorage.clear();
    });

    it('offers Select only in the preview', async () => {
        await start('published');

        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();
        expect(compileInWorker).toHaveBeenCalledWith({source: 'app source', withLines: false});
        expect(options.workerCode).toMatch(/,false\);\n$/);
    });

    it('compiles the preview with lines', async () => {
        await start();

        expect(compileInWorker).toHaveBeenCalledWith({source: 'app source', withLines: true});
        expect(options.workerCode).toMatch(/,false,true\);\n$/);
    });

    it('stores the part that the person clicks', async () => {
        const layer = await startSelecting();

        expect(layer).toHaveFocus();

        fireEvent.click(layer, {clientX: 12, clientY: 14});

        expect(await screen.findByText('Button in Card')).toBeInTheDocument();
        expect(screen.getByText(/Now say in the AI Hub what should change/)).toBeInTheDocument();
        expect(locate).toHaveBeenCalledWith({point: {x: 12, y: 14}, withLine: true});

        const [[url, init]] = getChanges();

        expect(url).toBe('/api/automation/internal/bytechef-app-instances/7/preview-selection');
        expect(JSON.parse(init!.body as string)).toEqual({
            line: 6,
            names: ['Button'],
            parents: ['Card'],
            sha256: APP.sha256,
        });
        expect(screen.queryByRole('application')).not.toBeInTheDocument();
        expect(setSelecting).toHaveBeenLastCalledWith(false);
        expect(screen.getByRole('button', {name: 'Select'})).toHaveFocus();
    });

    it('shows only the column that the server kept', async () => {
        locate.mockResolvedValue({column: 'made_up', line: 5, rect: RECT});
        answerPost(() => new Response(JSON.stringify({line: 5, names: ['Card'], parents: []})));

        fireEvent.click(await startSelecting());

        expect(await screen.findByText('Card')).toBeInTheDocument();
        expect(screen.queryByText(/made_up/)).not.toBeInTheDocument();
    });

    it('selects with the keyboard alone', async () => {
        await startSelecting();

        await userEvent.keyboard('{ArrowDown}');

        expect(locate).toHaveBeenLastCalledWith({step: 'next'});
        expect(await screen.findAllByText('Button in Card, line 6')).toHaveLength(2);
        expect(screen.getByTestId('select-outline')).toHaveStyle({height: '20px', left: '10px'});

        await userEvent.keyboard('{Enter}');

        expect(await screen.findByText('Button in Card')).toBeInTheDocument();
        expect(locate).toHaveBeenCalledTimes(1);
    });

    it('ends with Escape, with a second press and when the focus leaves', async () => {
        await startSelecting();
        await userEvent.keyboard('{Escape}');

        const button = screen.getByRole('button', {name: 'Select'});

        expect(screen.queryByRole('application')).not.toBeInTheDocument();
        expect(button).toHaveFocus();

        await userEvent.click(button);

        expect(button).toHaveAttribute('aria-pressed', 'true');

        await userEvent.click(button);

        expect(screen.queryByRole('application')).not.toBeInTheDocument();

        await userEvent.click(button);

        act(() => screen.getByRole('button', {name: 'Stop'}).focus());

        expect(screen.queryByRole('application')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Stop'})).toHaveFocus();
        expect(getChanges()).toEqual([]);
    });

    it.each([[undefined], [{rect: RECT}], [{line: 99, rect: RECT}]])(
        'says that a part could not be found: %j',
        async (element) => {
            locate.mockResolvedValue(element);

            fireEvent.click(await startSelecting());

            expect(await screen.findByRole('alert')).toHaveTextContent('This part could not be found.');
            expect(screen.getByRole('application')).toBeInTheDocument();
            expect(getChanges()).toEqual([]);
        }
    );

    it('says why a selection was not saved', async () => {
        answerPost(() => new Response(JSON.stringify({detail: 'The app has a newer source.'}), {status: 409}));

        fireEvent.click(await startSelecting());

        expect(await screen.findByRole('alert')).toHaveTextContent(
            'The selection could not be saved. The app has a newer source.'
        );
        expect(screen.queryByText('Button in Card')).not.toBeInTheDocument();
    });

    it('removes a selection', async () => {
        fireEvent.click(await startSelecting());

        await userEvent.click(await screen.findByRole('button', {name: 'Clear'}));

        expect(screen.queryByText('Button in Card')).not.toBeInTheDocument();
        expect(fetchMock.mock.lastCall![1]!.method).toBe('DELETE');
    });

    it('asks a person who taps to confirm', async () => {
        const layer = await startSelecting();

        fireEvent.pointerDown(layer, {clientX: 5, clientY: 5, pointerType: 'touch'});
        fireEvent.click(layer, {clientX: 5, clientY: 5});

        const confirmButton = await screen.findByRole('button', {name: 'Select this'});

        expect(getChanges()).toEqual([]);

        await userEvent.click(confirmButton);

        expect(await screen.findByText('Button in Card')).toBeInTheDocument();
    });

    it('passes on the wheel', async () => {
        const layer = await startSelecting();

        const wheelEvent = new WheelEvent('wheel', {bubbles: true, cancelable: true, deltaMode: 1, deltaY: 3});

        act(() => void layer.dispatchEvent(wheelEvent));

        expect(wheelEvent.defaultPrevented).toBe(true);
        expect(scroll).toHaveBeenCalledWith({x: 0, y: 0}, 0, 48);

        await waitFor(() => expect(screen.getByTestId('select-outline')).toBeInTheDocument());
    });

    it('keeps a part chosen with the keyboard while the pointer moves', async () => {
        const layer = await startSelecting();

        fireEvent.keyDown(layer, {key: 'ArrowDown'});

        expect(await screen.findAllByText('Button in Card, line 6')).toHaveLength(2);

        locate.mockClear();

        fireEvent.pointerMove(layer, {clientX: 5, clientY: 5});
        fireEvent.keyDown(layer, {key: 'Enter'});

        expect(await screen.findByText('Button in Card')).toBeInTheDocument();
        expect(locate).not.toHaveBeenCalled();
    });

    it('shows a selection that was made before the page was loaded', async () => {
        fetchMock.mockResolvedValue(
            new Response(JSON.stringify({line: 6, names: ['Button'], parents: ['Card'], sha256: APP.sha256}))
        );

        await start();

        expect(await screen.findByText('Button in Card')).toBeInTheDocument();
        expect(screen.getByText('Selected: Button in Card')).toBeInTheDocument();
        expect(fetchMock.mock.calls[0][1]?.method).toBeUndefined();
    });

    it('does not show a selection of another source', async () => {
        fetchMock.mockResolvedValue(
            new Response(JSON.stringify({line: 6, names: ['Button'], parents: ['Card'], sha256: 'b'.repeat(64)}))
        );

        await start();

        await waitFor(() => expect(fetchMock).toHaveBeenCalled());
        await act(async () => {});

        expect(screen.queryByText('Button in Card')).not.toBeInTheDocument();
    });

    it('does not ask for a selection in a published app', async () => {
        await start('published');

        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('removes a selection that is stored after it was cleared', async () => {
        fireEvent.click(await startSelecting());

        await screen.findByText('Button in Card');

        let answer: (response: Response) => void = () => {};
        let body = '';

        const methods: (string | undefined)[] = [];

        fetchMock.mockImplementation((_, init) => {
            methods.push(init?.method);

            if (init?.method === 'DELETE') {
                return Promise.resolve(new Response(null, {status: 204}));
            }

            body = init!.body as string;

            return new Promise((resolve) => {
                answer = resolve;
            });
        });

        await userEvent.click(screen.getByRole('button', {name: 'Select'}));

        fireEvent.click(await screen.findByRole('application', {name: LAYER_NAME}));

        await waitFor(() => expect(methods).toEqual(['POST']));

        await userEvent.click(screen.getByRole('button', {name: 'Clear'}));

        await act(async () => answer(new Response(body)));

        await waitFor(() => expect(methods).toEqual(['POST', 'DELETE', 'DELETE']));

        expect(screen.queryByText('Button in Card')).not.toBeInTheDocument();
    });

    it('selects the chat by its pane', async () => {
        await start();

        act(() => options.onChat({agent: 'helper', side: 'left', suggestions: [], width: 40}));

        await userEvent.click(screen.getByRole('button', {name: 'Select'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Select the chat'}));

        expect(await screen.findByText('Chat in Card')).toBeInTheDocument();
        expect(locate).not.toHaveBeenCalled();
    });

    it('forgets the selection when another source starts', async () => {
        fireEvent.click(await startSelecting());

        await screen.findByText('Button in Card');

        vi.mocked(loadApp).mockResolvedValue({...APP, sha256: 'b'.repeat(64)});

        await userEvent.click(screen.getByRole('button', {name: 'Stop'}));
        await userEvent.click(screen.getByRole('button', {name: 'Start again'}));

        await waitFor(() => expect(startAppSession).toHaveBeenCalledTimes(2));

        expect(screen.queryByText('Button in Card')).not.toBeInTheDocument();
    });

    it('tells the page around it', async () => {
        fireEvent.click(await startSelectingInPanel());

        await screen.findByText('Selected: Button in Card');

        expect(screen.queryByRole('button', {name: 'Clear'})).not.toBeInTheDocument();
        expect(getPanelMessages('appSelection')).toEqual([
            [{instanceId: '7', kind: 'appSelection', selection: null}, window.location.origin],
            [
                {
                    instanceId: '7',
                    kind: 'appSelection',
                    selection: {line: 6, names: ['Button'], parents: ['Card']},
                },
                window.location.origin,
            ],
        ]);

        const forget = (origin: string, source: unknown) =>
            sendFromPanel({kind: 'forgetAppSelection'}, {origin, source});

        forget('https://example.com', panel);
        forget(window.location.origin, null);

        expect(screen.getByText('Selected: Button in Card')).toBeInTheDocument();

        forget(window.location.origin, panel);

        expect(screen.queryByText('Selected: Button in Card')).not.toBeInTheDocument();
    });

    it('leaves its bar out in the panel and tells the panel which buttons to show', async () => {
        await startInPanel();

        expect(screen.queryByRole('banner')).not.toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(getPanelMessages('appViewerButtons').at(-1)).toEqual([
            {
                instanceId: '7',
                kind: 'appViewerButtons',
                state: {isRunning: true, isSelectable: true, isSelecting: false, isStartable: false},
            },
            window.location.origin,
        ]);
    });

    it('follows the dark mode of the panel, but leaves the app alone', async () => {
        panel.document.documentElement.classList.add('dark');

        const layer = await startSelectingInPanel();

        const hint = screen.getByText(/Press Escape to leave/);

        expect(hint.closest('.dark')).not.toBeNull();
        expect(layer.closest('.dark')).toBeNull();

        panel.document.documentElement.classList.remove('dark');

        await waitFor(() => expect(hint.closest('.dark')).toBeNull());
    });

    it('keeps its bar in a published app inside another page', async () => {
        await startInPanel('published');

        expect(screen.getByRole('button', {name: 'Stop'})).toBeInTheDocument();
        expect(getPanelMessages('appViewerButtons')).toEqual([]);
    });

    it('takes presses only from the panel around it', async () => {
        await startInPanel();

        const press = {button: 'stop', instanceId: '7', kind: 'pressAppViewerButton'};

        sendFromPanel(press, {origin: 'null'});
        sendFromPanel(press, {source: window});
        sendFromPanel({...press, instanceId: '8'});
        sendFromPanel({...press, button: 'start'});

        expect(screen.queryByText('You stopped the app.')).not.toBeInTheDocument();
        expect(loadApp).toHaveBeenCalledOnce();

        sendFromPanel(press);

        expect(screen.getByText('You stopped the app.')).toBeInTheDocument();

        sendFromPanel({...press, button: 'start'});

        await waitFor(() => expect(loadApp).toHaveBeenCalledTimes(2));
    });

    it('gives the focus back to the button in the panel', async () => {
        const layer = await startSelectingInPanel();

        expect(getPanelMessages('focusAppViewerButton')).toEqual([]);

        fireEvent.keyDown(layer, {key: 'Escape'});

        expect(getPanelMessages('focusAppViewerButton')).toEqual([
            [{button: 'select', instanceId: '7', kind: 'focusAppViewerButton'}, window.location.origin],
        ]);
    });
});
