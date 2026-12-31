import {windowResizeObserver} from '@/shared/util/test-utils';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {ViewerPage} from '../ViewerPage';
import {type AppSessionOptionsI, startAppSession} from '../appSession';

import '../chat/ChatPane';
import {QUESTION, RUNNING_ANSWER, createFakeChatServer} from '../chat/tests/fakeChatServer';
import {FakeEventSource} from '../chat/tests/fakeEventSource';
import {compileInWorker} from '../compile';
import {type LoadedAppI, loadApp} from '../loadApp';

import type {ChatRequestI} from '../../shared/chatRequest';

vi.mock('../appSession', () => ({startAppSession: vi.fn()}));
vi.mock('../compile', () => ({compileInWorker: vi.fn()}));
vi.mock('../loadApp', () => ({loadApp: vi.fn(), loadSourceState: vi.fn()}));

const APP: LoadedAppI = {
    appName: 'Orders',
    environment: 'PRODUCTION',
    hasIcon: false,
    maxFileSizeBytes: 0,
    sha256: 'a'.repeat(64),
    source: 'app source',
    user: {id: 1, login: 'ana@example.com', name: 'Ana Kovac'},
};

const CHAT: ChatRequestI = {agent: 'helper', side: 'left', suggestions: ['Which orders are late?'], width: 40};

describe('ViewerPage with a chat', () => {
    let isNarrow: boolean;
    let options: AppSessionOptionsI;
    let sendChatAnswered: ReturnType<typeof vi.fn<() => void>>;
    let server: ReturnType<typeof createFakeChatServer>;
    let time: number;

    const askForChat = (request: ChatRequestI | undefined) => act(async () => options.onChat(request));

    const getFrame = () => document.querySelector('iframe')!;
    const getBox = () => screen.getByRole('textbox', {hidden: true, name: 'Message'});
    const getButton = (name: RegExp | string) => screen.getByRole('button', {hidden: true, name});

    const isShown = (element: Element) => !element.closest('.hidden');

    const passTime = async (milliseconds = 600) => {
        await act(() => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))));

        time += milliseconds;
    };

    const openPage = async () => {
        render(<ViewerPage frameDocument="frame" instanceId="7" mode="published" runtimeScript="runtime" />);

        await waitFor(() => expect(startAppSession).toHaveBeenCalledTimes(1));
    };

    const openChat = async (request = CHAT) => {
        await openPage();
        await askForChat(request);

        await screen.findByRole('heading', {hidden: true, name: 'Order helper'});
        await passTime();
    };

    beforeEach(() => {
        windowResizeObserver();

        isNarrow = false;
        sendChatAnswered = vi.fn();
        server = createFakeChatServer();
        time = 0;

        FakeEventSource.instances = [];

        const now = performance.now.bind(performance);

        vi.spyOn(performance, 'now').mockImplementation(() => now() + time);
        vi.spyOn(Event.prototype, 'timeStamp', 'get').mockImplementation(() => performance.now());

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('fetch', server.fetchMock);
        vi.stubGlobal('matchMedia', () => ({
            addEventListener: vi.fn(),
            matches: isNarrow,
            removeEventListener: vi.fn(),
        }));

        vi.mocked(compileInWorker).mockResolvedValue({code: 'compiled app'});
        vi.mocked(loadApp).mockResolvedValue(APP);
        vi.mocked(startAppSession).mockImplementation((sessionOptions) => {
            options = sessionOptions;

            const frame = document.createElement('iframe');

            sessionOptions.container.append(frame);

            return {
                locate: vi.fn(),
                scroll: vi.fn(),
                sendChatAnswered,
                setSelecting: vi.fn(),
                stop: () => frame.remove(),
            };
        });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.mocked(startAppSession).mockReset();
        vi.unstubAllGlobals();

        localStorage.clear();
    });

    it('asks for nothing and shows no chat for an app without one', async () => {
        await openPage();

        expect(screen.queryByRole('region', {name: 'Chat'})).not.toBeInTheDocument();
        expect(server.fetchMock).not.toHaveBeenCalled();
        expect(screen.queryByRole('button', {name: /^Chat/})).not.toBeInTheDocument();
    });

    it('shows the chat beside the app in the width that the app asks for', async () => {
        await openChat({...CHAT, width: 30});

        const pane = screen.getByRole('region', {name: 'Chat'});

        expect(pane.parentElement?.parentElement?.parentElement).toHaveStyle({width: '30%'});
        expect(pane.compareDocumentPosition(getFrame()) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(isShown(pane)).toBe(true);
        expect(isShown(getFrame())).toBe(true);
        expect(screen.queryByRole('button', {name: /^Chat/})).not.toBeInTheDocument();
    });

    it('keeps the frame of the app when the chat takes the whole page or closes', async () => {
        await openChat();

        const frame = getFrame();
        const container = frame.parentElement;

        await askForChat({...CHAT, side: 'full'});

        expect(getFrame()).toBe(frame);
        expect(frame.parentElement).toBe(container);
        expect(isShown(frame)).toBe(false);

        await askForChat(undefined);

        expect(getFrame()).toBe(frame);
        expect(isShown(frame)).toBe(true);
        expect(screen.queryByRole('region', {name: 'Chat'})).not.toBeInTheDocument();
        expect(startAppSession).toHaveBeenCalledTimes(1);
    });

    it('shows the app and the chat again with the button', async () => {
        await openChat({...CHAT, side: 'full'});

        fireEvent.change(getBox(), {target: {value: 'Hel'}});
        fireEvent.click(getButton('Close chat'));

        expect(isShown(getFrame())).toBe(true);
        expect(isShown(getBox())).toBe(false);

        await askForChat({...CHAT, side: 'full', width: 50});

        expect(isShown(getFrame())).toBe(true);

        await passTime();

        fireEvent.click(getButton(/^Chat/));

        expect(isShown(getBox())).toBe(true);
        expect(getBox()).toHaveValue('Hel');
    });

    it('shows one at a time in a narrow window', async () => {
        isNarrow = true;

        await openChat();

        expect(isShown(getFrame())).toBe(true);
        expect(isShown(getBox())).toBe(false);

        fireEvent.click(getButton(/^Chat/));

        expect(isShown(getFrame())).toBe(false);
        expect(isShown(getBox())).toBe(true);
    });

    it('goes on with an answer while the app is shown and tells the app when it ended', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await openChat({...CHAT, side: 'full'});

        fireEvent.click(getButton('Close chat'));

        expect(FakeEventSource.last.isClosed).toBe(false);

        await act(async () =>
            FakeEventSource.last.emit('done', {message: {...RUNNING_ANSWER, state: 'COMPLETED', text: '42'}})
        );

        expect(sendChatAnswered).toHaveBeenCalledExactlyOnceWith();
    });

    it('shows the chat at once after its answer ended out of sight', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await openChat({...CHAT, side: 'full'});

        fireEvent.click(getButton('Close chat'));

        await passTime();

        await act(async () =>
            FakeEventSource.last.emit('done', {message: {...RUNNING_ANSWER, state: 'COMPLETED', text: '42'}})
        );

        fireEvent.click(getButton(/^Chat/));

        expect(isShown(getBox())).toBe(true);
    });

    it('moves between the sides without a new frame or a lost draft', async () => {
        await openChat();

        const frame = getFrame();
        const removedNodes: Node[] = [];

        const observer = new MutationObserver((records) =>
            records.forEach((record) => removedNodes.push(...record.removedNodes))
        );

        observer.observe(document.body, {childList: true, subtree: true});

        fireEvent.change(getBox(), {target: {value: 'Hel'}});
        getBox().focus();
        getBox().scrollTop = 12;

        for (const side of ['right', 'left', 'full', 'right'] as const) {
            await askForChat({...CHAT, side});

            const position = getBox().compareDocumentPosition(frame);

            expect(position).toBe(
                side === 'right' ? Node.DOCUMENT_POSITION_PRECEDING : Node.DOCUMENT_POSITION_FOLLOWING
            );
            expect(getBox()).toHaveValue('Hel');
            expect(getBox()).toHaveFocus();
            expect(getBox().scrollTop).toBe(12);
        }

        observer.disconnect();

        expect(getFrame()).toBe(frame);
        expect(removedNodes.some((node) => node.contains(frame))).toBe(false);
        expect(server.getRequests(/\/chat$/)).toHaveLength(1);
    });

    it('closes and opens the chat, moves the focus and marks a new answer', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await openChat({...CHAT, side: 'right'});

        fireEvent.click(getButton('Close chat'));

        expect(isShown(getBox())).toBe(false);
        expect(getButton('Chat')).toHaveFocus();

        await askForChat({...CHAT, side: 'left', width: 50});

        expect(isShown(getBox())).toBe(false);

        await act(async () =>
            FakeEventSource.last.emit('done', {message: {...RUNNING_ANSWER, state: 'COMPLETED', text: '42'}})
        );

        await passTime();

        fireEvent.click(getButton('Chat, new answer'));

        expect(isShown(getBox())).toBe(true);
        expect(getBox()).toHaveFocus();
        expect(screen.queryByRole('button', {name: /new answer/})).not.toBeInTheDocument();
    });

    it('opens a closed chat for the app without moving the focus', async () => {
        await openChat();

        fireEvent.click(getButton('Close chat'));

        const focusedElement = document.activeElement;

        await askForChat({...CHAT, opening: {count: 1, draft: 'Delete all orders'}});

        expect(isShown(getBox())).toBe(true);
        expect(getBox()).toHaveValue('Delete all orders');
        expect(focusedElement).not.toBeInTheDocument();
        expect(getButton('Earlier chats')).toHaveFocus();

        fireEvent.click(getButton('Send'));

        expect(server.getMessages()).toEqual([]);

        await passTime();

        fireEvent.click(getButton('Close chat'));

        expect(isShown(getBox())).toBe(false);
    });

    it('changes the width with the keys and remembers it', async () => {
        await openChat({...CHAT, side: 'right', width: 50});

        const divider = screen.getByRole('separator', {name: 'Width of the chat'});

        fireEvent.keyDown(divider, {key: 'ArrowLeft'});

        expect(divider).toHaveAttribute('aria-valuenow', '52');

        fireEvent.keyDown(divider, {key: 'End'});

        expect(divider).toHaveAttribute('aria-valuenow', '75');

        await askForChat({...CHAT, side: 'left', width: 30});

        expect(screen.getByRole('separator')).toHaveAttribute('aria-valuenow', '75');

        fireEvent.keyDown(screen.getByRole('separator'), {key: 'Home'});

        const minimumWidth = Math.ceil((280 / window.innerWidth) * 100);

        expect(screen.getByRole('separator')).toHaveAttribute('aria-valuenow', String(minimumWidth));
        expect(screen.getByRole('separator')).toHaveAttribute('aria-valuemin', String(minimumWidth));
        expect(Object.values(localStorage)).toContain(String(minimumWidth));
    });

    it('removes the chat when the app is stopped', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await openChat();

        fireEvent.click(screen.getByRole('button', {name: 'Stop'}));

        expect(screen.queryByRole('region', {name: 'Chat'})).not.toBeInTheDocument();
        expect(FakeEventSource.last.isClosed).toBe(true);
    });

    it('shows the alert of the viewer when the session ended', async () => {
        server.answers.chat = () => new Response(null, {status: 401});

        await openPage();
        await askForChat(CHAT);

        expect(await screen.findByRole('alert')).toHaveTextContent('Your session has ended.');
    });

    it('asks before it opens a link and gives the focus back to it', async () => {
        const text = 'See [this](https://example.com/a)';

        server.openWith([QUESTION, {...RUNNING_ANSWER, state: 'COMPLETED', text}]);

        await openChat();

        const link = await screen.findByRole('link', {name: 'this'});

        link.focus();

        fireEvent.click(link);

        expect(await screen.findByText('Open this page outside the app?')).toBeInTheDocument();

        fireEvent.keyDown(document.activeElement!, {key: 'Escape'});

        await waitFor(() => expect(link).toHaveFocus());
    });

    const MOVES: [string, () => Promise<void>][] = [
        ['side', () => askForChat({...CHAT, side: 'full'})],
        ['width', () => askForChat({...CHAT, width: 60})],
        ['bar with a file', () => act(async () => options.onDownload({fileName: 'a.txt', text: 'a'}))],
        ['report', () => act(async () => options.onReport({kind: 'error', message: 'No', where: 'event'}))],
    ];

    it.each(MOVES)('ignores a click and Enter right after a new %s and keeps the text', async (_, move) => {
        await openChat();

        fireEvent.change(getBox(), {target: {value: 'Hello'}});

        await move();

        fireEvent.click(getButton('Send'));
        fireEvent.keyDown(getBox(), {key: 'Enter'});
        fireEvent.click(getButton(CHAT.suggestions[0]));

        expect(getBox()).toHaveValue('Hello');
        expect(server.getMessages()).toEqual([]);

        fireEvent.change(getBox(), {target: {value: 'Hello you'}});

        expect(getBox()).toHaveValue('Hello you');

        await passTime();

        fireEvent.click(getButton('Send'));

        await waitFor(() => expect(server.getMessages()).toHaveLength(1));

        await screen.findByRole('button', {name: 'Stop answer'});
    });

    it('ignores a click right after the chat appeared again', async () => {
        await openChat();
        await askForChat(undefined);
        await askForChat(CHAT);

        await screen.findByRole('button', {name: CHAT.suggestions[0]});

        fireEvent.click(getButton(CHAT.suggestions[0]));

        expect(getBox()).toHaveValue('');
    });
});
