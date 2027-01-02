// @vitest-environment jsdom
import {act} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {Chat, type ChatProps} from '../template/src/components/chat/chat';
import {openChat} from '../template/src/components/chat/open-chat';
import {
    type ChatMessageI,
    type ChatRequestI,
    endAnswer,
    openedAgents,
    resetChat,
    showChat,
    shownChat,
} from './fake-chat';
import {chooseFile, click, getButton, removeAll, render, renderOnServer} from './render';

const ANSWER: ChatMessageI = {
    endReason: null,
    files: [],
    id: 'm2',
    role: 'ASSISTANT',
    state: 'COMPLETED',
    text: 'It is late.',
};
const QUESTION: ChatMessageI = {
    endReason: null,
    files: [],
    id: 'm1',
    role: 'USER',
    state: 'COMPLETED',
    text: 'Where is it?',
};
const APPROVAL: ChatRequestI = {
    decider: 'PERSON',
    description: null,
    expiresDate: null,
    id: 'r1',
    kind: 'APPROVAL',
    needsForm: false,
    state: 'OPEN',
    title: 'Refund <b>20 EUR</b>?',
};
const CHOICE: ChatRequestI = {
    ...APPROVAL,
    kind: 'QUESTION',
    questions: [
        {
            header: null,
            multiple: false,
            options: [
                {description: null, label: 'EU'},
                {description: null, label: 'US'},
            ],
            text: 'Which region?',
        },
    ],
    title: null,
};
const SUMMARY = {id: 'c1', isRunning: false, lastMessageDate: '2026-12-31T08:00:00Z', title: 'Where is it?'};

const waitingFor = (request: ChatRequestI): ChatMessageI => ({...ANSWER, requests: [request], state: 'RUNNING'});

const storedValues = new Map<string, string>();

const storage = {
    getItem: (name: string) => storedValues.get(name) ?? null,
    removeItem: (name: string) => void storedValues.delete(name),
    setItem: (name: string, value: string) => void storedValues.set(name, value),
};

let isWide = true;

const getBox = () => document.querySelector('textarea')!;
const getNamed = (name: string) => document.querySelector<HTMLElement>(`[aria-label="${name}"]`)!;
const getPane = () => document.querySelector<HTMLElement>('section[aria-label="Chat"]');
const getSeparator = () => document.querySelector<HTMLElement>('[role="separator"]')!;
const isPaneShown = () => getPane()?.closest('[hidden]') === null;

const press = (element: HTMLElement, key: string, init: KeyboardEventInit = {}) =>
    act(async () => {
        element.dispatchEvent(new KeyboardEvent('keydown', {bubbles: true, cancelable: true, key, ...init}));
    });

const write = (text: string) =>
    act(async () => {
        Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(getBox(), text);

        getBox().dispatchEvent(new Event('input', {bubbles: true}));
    });

const change = (state: Parameters<typeof showChat>[0]) => act(async () => showChat(state));

async function show(props: Partial<ChatProps> = {}) {
    const view = await render(
        <Chat agent="support" {...props}>
            <p id="page">Orders</p>
        </Chat>
    );

    await act(async () => {
        await vi.dynamicImportSettled();
    });

    return view;
}

beforeEach(() => {
    isWide = true;

    resetChat();
    storedValues.clear();

    vi.stubGlobal('localStorage', storage);
    vi.stubGlobal('sessionStorage', storage);
    vi.stubGlobal('matchMedia', () => ({addEventListener: vi.fn(), matches: isWide, removeEventListener: vi.fn()}));
    vi.stubGlobal(
        'ResizeObserver',
        class {
            disconnect() {}
            observe() {}
            unobserve() {}
        }
    );

    Element.prototype.scrollTo = vi.fn();
});

afterEach(async () => {
    await removeAll();

    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('Chat beside a page', () => {
    it('is drawn after the page is loaded, without a difference to the page of the server', async () => {
        const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);

        const {container, hydrate} = renderOnServer(
            <Chat agent="support">
                <p>Orders</p>
            </Chat>
        );

        expect(container.textContent).toBe('Orders');

        await hydrate();
        await act(async () => {
            await vi.dynamicImportSettled();
        });

        expect(getPane()).not.toBeNull();
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('closes and opens, and says that an answer finished meanwhile', async () => {
        const onAnswered = vi.fn();

        await show({onAnswered});
        await click(getNamed('Close chat'));

        expect(isPaneShown()).toBe(false);
        expect(document.activeElement).toBe(getButton('Chat'));

        await act(async () => endAnswer());

        expect(onAnswered).toHaveBeenCalledTimes(1);

        await click(getNamed('Chat, an answer is finished'));

        expect(isPaneShown()).toBe(true);
        expect(document.activeElement).toBe(getBox());
    });

    it('starts closed on a small screen, loads nothing until it is opened, and covers the page then', async () => {
        isWide = false;

        await show();

        expect(openedAgents).toEqual([]);

        await click(getButton('Chat')!);
        await act(async () => {
            await vi.dynamicImportSettled();
        });

        expect(openedAgents).toEqual(['support']);
        expect(document.querySelector('#page')!.closest('[inert]')).not.toBeNull();

        await click(getNamed('Close chat'));

        expect(document.querySelector('#page')!.closest('[inert]')).toBeNull();
    });

    it('covers the page when it is full', async () => {
        await show({side: 'full'});

        expect(document.querySelector('#page')!.closest('[inert]')).not.toBeNull();
        expect(getSeparator()).toBeNull();
    });

    it.each([
        ['left', 'ArrowRight', '42'],
        ['right', 'ArrowRight', '38'],
    ] as const)('on the %s changes its width with the keys and remembers it', async (side, key, width) => {
        const {show: showAgain} = await show({side});

        await press(getSeparator(), key);

        expect(getSeparator().getAttribute('aria-valuenow')).toBe(width);

        await showAgain(null);
        await show({side});

        expect(getSeparator().getAttribute('aria-valuenow')).toBe(width);
    });

    it('works without a storage and with a broken width', async () => {
        storedValues.set('bytechef-chat-width:support', 'wide');

        await show({width: 500});

        expect(getSeparator().getAttribute('aria-valuenow')).toBe('75');

        vi.spyOn(storage, 'setItem').mockImplementation(() => {
            throw new Error('No storage');
        });

        await press(getSeparator(), 'ArrowLeft');

        expect(getSeparator().getAttribute('aria-valuenow')).toBe('73');
    });
});

describe('the message box', () => {
    it('sends with Enter and becomes empty', async () => {
        await show();
        await write('Hi');
        await press(getBox(), 'Enter');

        expect(shownChat.send).toHaveBeenCalledExactlyOnceWith('Hi');
        expect(getBox().value).toBe('');
    });

    it('keeps the text when it was not sent', async () => {
        showChat({send: vi.fn(async () => false)});

        await show();
        await write('Hi');
        await click(getButton('Send')!);

        expect(getBox().value).toBe('Hi');
    });

    it.each<[string, KeyboardEventInit]>([
        ['Shift and Enter', {shiftKey: true}],
        ['Enter of an input method', {isComposing: true}],
        ['Enter that is held down', {repeat: true}],
    ])('does not send with %s', async (_, init) => {
        await show();
        await write('Hi');
        await press(getBox(), 'Enter', init);

        expect(shownChat.send).not.toHaveBeenCalled();
    });

    it('asks for an approval, sends the decision once it is pressed and shows it in one line', async () => {
        await show();
        await change({isWaiting: true, isWorking: true, messages: [QUESTION, waitingFor(APPROVAL)]});

        const card = getNamed('Approval');

        expect(card.textContent).toContain('Refund <b>20 EUR</b>?');
        expect(card.querySelector('b')).toBeNull();
        expect(getBox().readOnly).toBe(true);
        expect(getPane()!.textContent).toContain('The agent needs your answer.');
        expect(getPane()!.textContent).not.toContain('Working');
        expect(getButton('New chat')!.disabled).toBe(false);

        await click(getButton('Reject')!);

        expect(shownChat.answerRequest).toHaveBeenCalledExactlyOnceWith('r1', {approved: false});

        await change({isWaiting: false, messages: [QUESTION, waitingFor({...APPROVAL, state: 'REJECTED'})]});

        expect(getPane()!.textContent).toContain('Rejected: Refund <b>20 EUR</b>?');
        expect(document.activeElement?.textContent).toBe('Rejected: Refund <b>20 EUR</b>?');
        expect(getBox().readOnly).toBe(false);
    });

    it('sends the answers of a question', async () => {
        await show();
        await change({isWaiting: true, isWorking: true, messages: [QUESTION, waitingFor(CHOICE)]});

        expect(getButton('Send answer')!.disabled).toBe(true);

        await act(async () => document.querySelectorAll<HTMLElement>('input[type="radio"]')[1]!.click());
        await click(getButton('Send answer')!);

        expect(shownChat.answerRequest).toHaveBeenCalledExactlyOnceWith('r1', {answers: [{optionIndexes: [1]}]});
    });

    it('leads to the form when the request needs one, and shows no buttons', async () => {
        const formUrl = 'https://bytechef.test/form';

        await show();
        await change({
            isWaiting: true,
            isWorking: true,
            messages: [QUESTION, waitingFor({...APPROVAL, formUrl, needsForm: true})],
        });

        const link = getNamed('Approval').querySelector('a')!;

        expect(link.href).toBe(formUrl);
        expect(link.rel).toBe('noopener noreferrer');
        expect(getNamed('Approval').querySelector('button')).toBeNull();
    });

    it('offers to stop while an answer runs', async () => {
        await show();
        await write('Hi');
        await change({isWorking: true, messages: [QUESTION, {...ANSWER, state: 'RUNNING', text: ''}]});
        await press(getBox(), 'Enter');

        expect(shownChat.send).not.toHaveBeenCalled();
        expect(getButton('Send')).toBeUndefined();

        await click(getButton('Stop answer')!);

        expect(shownChat.stop).toHaveBeenCalledTimes(1);
    });

    it('takes a suggestion or a draft of the page without sending it', async () => {
        await show({suggestions: ['Which orders are late?', '2', '3', '4', '5']});

        expect(getButton('5')).toBeUndefined();

        await click(getButton('Which orders are late?')!);

        expect(getBox().value).toBe('Which orders are late?');

        await act(async () => openChat({draft: 'Another text'}));

        expect(getBox().value).toBe('Which orders are late?');

        await write('');
        await click(getNamed('Close chat'));
        await act(async () => openChat({draft: `Order\n${'1'.repeat(300)}`}));

        expect(isPaneShown()).toBe(true);
        expect(getBox().value).toBe(`Order ${'1'.repeat(194)}`);
        expect(shownChat.send).not.toHaveBeenCalled();
    });

    it('takes files and waits until they are ready', async () => {
        const file = {key: 1, name: 'list.csv', percent: 40, size: 3};

        await show();
        await chooseFile(
            document.querySelector<HTMLInputElement>('input[type="file"]')!,
            new File(['a;b'], 'list.csv')
        );

        expect(shownChat.addFiles).toHaveBeenCalledTimes(1);

        await write('Read it');
        await change({files: [file]});

        expect(document.body.textContent).toContain('Adding 40%');
        expect(getButton('Send')!.disabled).toBe(true);

        await change({files: [{...file, error: 'The file is empty'}]});

        expect(document.querySelector('[role="alert"]')!.textContent).toBe('The file is empty');
        expect(getButton('Send')!.disabled).toBe(true);

        await click(getNamed('Remove list.csv'));

        expect(shownChat.removeFile).toHaveBeenCalledExactlyOnceWith(1);

        await change({files: [{...file, storedFile: {id: 'f1', name: 'list.csv', size: 3, type: 'TEXT'}}]});

        expect(getButton('Send')!.disabled).toBe(false);
    });

    it('offers no files when ByteChef takes none', async () => {
        showChat({agent: {...shownChat.agent!, fileLimits: undefined}});

        await show();

        expect(getNamed('Attach files')).toBeNull();
    });
});

describe('the conversation', () => {
    it('shows the messages with their files, and says once that an answer is finished', async () => {
        const file = {id: 'f1', name: 'list.csv', size: 3, type: 'TEXT'} as const;

        await show();
        await change({
            isWorking: true,
            messages: [
                {...QUESTION, files: [file]},
                {...ANSWER, state: 'RUNNING', text: ''},
            ],
        });

        const status = document.querySelector('section > [role="status"]')!;

        expect(getPane()!.textContent).toContain('Working');

        await change({isWorking: false, messages: [{...QUESTION, files: [file]}, ANSWER]});

        expect(status.textContent).toBe('');

        await act(async () => endAnswer());

        expect(status.textContent).toBe('The answer is finished.');

        const failed = {...ANSWER, state: 'FAILED'} as const;
        expect(getPane()!.textContent).toContain('You: Where is it?');
        expect(getPane()!.textContent).toContain('Answer: It is late.');

        await click(getNamed('Files').querySelector('button')!);

        expect(shownChat.downloadFile).toHaveBeenCalledExactlyOnceWith(file);

        await click(getButton('New chat')!);
        await change({messages: [QUESTION, failed]});

        expect(status.textContent).toBe('');
    });

    it('asks before it deletes an earlier chat', async () => {
        showChat({conversations: [SUMMARY]});

        await show();
        await click(getNamed('Earlier chats'));

        expect(shownChat.loadConversations).toHaveBeenCalledTimes(1);

        await click(getNamed('Delete Where is it?'));

        expect(shownChat.deleteConversation).not.toHaveBeenCalled();
        expect(document.activeElement).toBe(getButton('Cancel'));

        await click(getButton('Delete')!);

        expect(shownChat.deleteConversation).toHaveBeenCalledExactlyOnceWith('c1');
    });

    it('opens an earlier chat and goes back to the box', async () => {
        showChat({conversations: [SUMMARY]});

        await show();
        await click(getNamed('Earlier chats'));
        await click(document.querySelector<HTMLElement>('li button')!);

        expect(shownChat.openConversation).toHaveBeenCalledExactlyOnceWith('c1');
        expect(document.activeElement).toBe(getBox());
    });

    it('stays alone with a mistake of its own', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => undefined);

        showChat({files: undefined});

        await show();

        expect(document.querySelector('#page')!.textContent).toBe('Orders');
        expect(document.querySelector('[role="alert"]')!.textContent).toBe(
            'The chat could not be shown. Reload the page.'
        );
    });

    it('leads to the sign-in and back to this page with the text', async () => {
        history.replaceState(null, '', '/orders?late=1#top');

        showChat({agent: undefined, error: 'You are not signed in.', needsSignIn: true});

        const {show: showAgain} = await show();

        await write('My question');

        const link = document.querySelector('a')!;

        link.addEventListener('click', (event) => event.preventDefault());

        await click(link);

        expect(link.getAttribute('href')).toBe('/auth/login?returnTo=%2Forders%3Flate%3D1%23top');
        expect(getNamed('Attach files')).toBeNull();

        await showAgain(null);
        await show();

        expect(getBox().value).toBe('My question');
        expect(storedValues.has('bytechef-chat-text:support')).toBe(false);
    });

    it('says without a link that an app without a sign-in has no chat', async () => {
        showChat({agent: undefined, error: 'This app has no sign-in.'});

        await show();
        await write('Hi');

        expect(document.querySelector('a')).toBeNull();
        expect(getButton('Send')!.disabled).toBe(true);

        await click(getButton('Try again')!);

        expect(shownChat.reload).toHaveBeenCalledTimes(1);
    });
});

describe('an answer', () => {
    const showAnswer = async (text: string) => {
        showChat({messages: [QUESTION, {...ANSWER, text}]});

        await show();
        await vi.waitFor(() => expect(getPane()!.textContent).toContain('End'));

        return getPane()!;
    };

    it('shows Markdown, and HTML as text', async () => {
        const pane = await showAnswer(
            '**Late**\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n<img src=x onerror=alert(1)>\n\nEnd'
        );

        expect(pane.querySelector('strong')!.textContent).toBe('Late');
        expect(pane.querySelectorAll('td')).toHaveLength(2);
        expect(pane.querySelector('img')).toBeNull();
    });

    it('makes a link of a picture and loads nothing by itself', async () => {
        const pane = await showAnswer('![Plan](https://evil.example/a.png?b=secret)\n\nEnd');

        expect(pane.querySelector('img')).toBeNull();

        const link = pane.querySelector('a')!;

        expect(link.textContent).toBe('Plan');
        expect(link.rel).toBe('noopener noreferrer');
        expect(link.target).toBe('_blank');
        expect(link.title).toBe('https://evil.example/a.png?b=secret');
    });

    it.each(['javascript:alert(1)', 'data:text/html,a', '//evil.example', '/auth/logout', 'https://a:b@evil.example'])(
        'makes no link of %s',
        async (address) => {
            const pane = await showAnswer(`[Here](${address})\n\nEnd`);

            expect(pane.querySelector('a')).toBeNull();
            expect(pane.textContent).toContain('Here');
        }
    );
});
