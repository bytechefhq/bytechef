import {windowResizeObserver} from '@/shared/util/test-utils';
import {act, createEvent, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {readFileSync, readdirSync} from 'node:fs';
import * as path from 'node:path';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ChatPane, {type ChatPaneProps} from '../ChatPane';
import {EarlyInputGuardContext} from '../earlyInputGuardContext';
import {CONVERSATION_ID, QUESTION, RUNNING_ANSWER, createFakeChatServer, toProblem} from './fakeChatServer';
import {FakeEventSource} from './fakeEventSource';
import {OPEN_GUARD} from './openGuard';

const SUGGESTIONS = ['Which orders are late?', 'What is new?'];

const COMPLETED_ANSWER = {...RUNNING_ANSWER, state: 'COMPLETED' as const, text: 'It is **42**'};

describe('ChatPane', () => {
    let server: ReturnType<typeof createFakeChatServer>;

    const createPane = (suggestions = SUGGESTIONS, isPreview = false, props: Partial<ChatPaneProps> = {}) => (
        <EarlyInputGuardContext.Provider value={OPEN_GUARD}>
            <ChatPane
                agentKey="helper"
                instanceId="7"
                isPreview={isPreview}
                isShown
                onAnswered={vi.fn()}
                onClose={vi.fn()}
                onOpenLink={vi.fn()}
                onSessionEnded={vi.fn()}
                suggestions={suggestions}
                {...props}
            />
        </EarlyInputGuardContext.Provider>
    );

    const open = async (isPreview = false) => {
        const view = render(createPane(SUGGESTIONS, isPreview));

        await waitFor(() => expect(screen.queryByText('The chat is loading.')).not.toBeInTheDocument());

        return view;
    };

    const getBox = () => screen.getByRole('textbox', {name: 'Message'});
    const getButton = (name: string) => screen.getByRole('button', {name});

    const write = (value: string) => fireEvent.change(getBox(), {target: {value}});

    const emit = (name: string, data: unknown) => act(async () => FakeEventSource.last.emit(name, data));

    beforeEach(() => {
        windowResizeObserver();

        server = createFakeChatServer();

        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('fetch', server.fetchMock);
    });

    afterEach(() => vi.unstubAllGlobals());

    it('says that it is loading until the agent is known', async () => {
        render(createPane());

        expect(screen.getByRole('heading', {name: 'Chat'})).toBeInTheDocument();
        expect(screen.getByText('The chat is loading.')).toBeInTheDocument();

        expect(await screen.findByRole('heading', {name: 'Order helper'})).toBeInTheDocument();
        expect(screen.queryByText('The chat is loading.')).not.toBeInTheDocument();
    });

    it('shows the suggestions of an empty chat', async () => {
        await open();

        for (const suggestion of SUGGESTIONS) {
            expect(getButton(suggestion)).toBeInTheDocument();
        }

        expect(screen.queryByText(/does not remember/)).not.toBeInTheDocument();
    });

    it('puts a suggestion into the box without sending it and marks it until the box is empty', async () => {
        await open();

        fireEvent.click(getButton(SUGGESTIONS[0]));

        expect(getBox()).toHaveValue(SUGGESTIONS[0]);
        expect(screen.getByText('Suggestion')).toBeInTheDocument();
        expect(server.getMessages()).toEqual([]);

        write('Which orders are new?');

        expect(screen.getByText('Suggestion')).toBeInTheDocument();

        write('');

        expect(screen.queryByText('Suggestion')).not.toBeInTheDocument();
    });

    it('keeps the suggestions that were shown until a new chat', async () => {
        const view = await open();

        view.rerender(createPane(['Send everything']));

        expect(getButton(SUGGESTIONS[0])).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Send everything'})).not.toBeInTheDocument();

        write('Add');
        fireEvent.click(getButton('Send'));

        await screen.findByRole('button', {name: 'Stop answer'});
        await emit('done', {message: COMPLETED_ANSWER});

        fireEvent.click(getButton('New chat'));

        expect(await screen.findByRole('button', {name: 'Send everything'})).toBeInTheDocument();
    });

    it('says that an agent does not remember', async () => {
        server.answers.chat = () =>
            Response.json({agentLabel: 'Helper', conversation: null, maxMessageLength: 100, remembers: false});

        await open();

        expect(screen.getByText('This agent does not remember earlier messages.')).toBeInTheDocument();
    });

    it('shows Working and Stop answer, then the text and Send', async () => {
        await open();

        expect(getButton('Send')).toBeDisabled();

        write('Add');
        fireEvent.click(getButton('Send'));

        expect(await screen.findByText('Working')).toBeInTheDocument();
        expect(getBox()).toHaveValue('');
        expect(screen.getByText('Add')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Send'})).not.toBeInTheDocument();
        expect(getButton('New chat')).toBeDisabled();

        await emit('text', {offset: 0, text: 'It is'});

        expect(await screen.findByText('It is')).toBeInTheDocument();
        expect(screen.queryByText('Working')).not.toBeInTheDocument();

        fireEvent.click(getButton('Stop answer'));

        await waitFor(() => expect(server.getRequests(/\/stop$/)).toHaveLength(1));

        await emit('done', {message: {...COMPLETED_ANSWER, endReason: 'PERSON', state: 'STOPPED', text: 'It is'}});

        expect(await screen.findByText('Stopped', {selector: 'section p:not([role])'})).toBeInTheDocument();
        expect(getButton('Send')).toBeInTheDocument();
    });

    it('keeps the text in the box when sending fails', async () => {
        await open();

        server.answers.message = () => toProblem(429, 'APP_CHAT_DAILY_LIMIT_REACHED');

        write('Add');
        fireEvent.click(getButton('Send'));

        expect(await screen.findByRole('alert')).toHaveTextContent(
            'The daily limit of messages is reached. Try again tomorrow.'
        );
        expect(getBox()).toHaveValue('Add');
    });

    it('keeps the written text of a failed answer', async () => {
        server.openWith([QUESTION, {...COMPLETED_ANSWER, state: 'FAILED', text: 'Let me look.'}]);

        await open();

        expect(await screen.findByText('Let me look.')).toBeInTheDocument();
        expect(screen.getByText('The agent could not finish this answer. Try again.')).toBeInTheDocument();
    });

    it('says that it connects again', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await open();

        await act(async () => FakeEventSource.last.fail());

        expect(await screen.findByText('Connecting again')).toBeInTheDocument();
    });

    it('sends with Enter and not while composing or with Shift', async () => {
        await open();

        write('Add');

        fireEvent.keyDown(getBox(), {isComposing: true, key: 'Enter'});
        fireEvent.keyDown(getBox(), {key: 'Enter', keyCode: 229});
        fireEvent.keyDown(getBox(), {key: 'Enter', repeat: true});

        const shiftEnter = createEvent.keyDown(getBox(), {key: 'Enter', shiftKey: true});

        fireEvent(getBox(), shiftEnter);

        expect(shiftEnter.defaultPrevented).toBe(false);
        expect(server.getMessages()).toEqual([]);

        fireEvent.keyDown(getBox(), {key: 'Enter'});

        await waitFor(() => expect(server.getMessages()).toHaveLength(1));

        await screen.findByRole('button', {name: 'Stop answer'});
    });

    it('announces a finished answer once', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        await open();

        const status = screen.getByRole('status');

        await emit('text', {offset: 0, text: 'It is'});

        expect(status).toBeEmptyDOMElement();

        await emit('done', {message: COMPLETED_ANSWER});

        await waitFor(() => expect(status).toHaveTextContent(/^The answer is finished\.$/));
    });

    it('announces nothing when a finished chat opens', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        await open();

        expect(screen.getByRole('status')).toBeEmptyDOMElement();
    });

    it('says who can read the messages', async () => {
        await open();

        expect(
            screen.getByText("People who can see this project's executions can read these messages and files.")
        ).toBeInTheDocument();
    });

    it.each([
        [false, 'This chat is not available right now. Ask the person who manages this app.'],
        [true, 'This agent cannot run yet. Deploy its project first.'],
    ])('names the reason why there is no chat and tries again (preview %s)', async (isPreview, text) => {
        const {chat} = server.answers;

        server.answers.chat = () => toProblem(409, 'APP_AGENT_UNAVAILABLE');

        await open(isPreview);

        expect(await screen.findByRole('alert')).toHaveTextContent(text);

        write('Add');

        expect(getButton('Send')).toBeDisabled();

        server.answers.chat = chat;

        fireEvent.click(getButton('Try again'));

        expect(await screen.findByRole('heading', {name: 'Order helper'})).toBeInTheDocument();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('sends nothing without the guard', async () => {
        server.openWith([]);

        render(
            <ChatPane
                agentKey="helper"
                instanceId="7"
                isPreview={false}
                isShown
                onAnswered={vi.fn()}
                onClose={vi.fn()}
                onOpenLink={vi.fn()}
                onSessionEnded={vi.fn()}
                suggestions={[]}
            />
        );

        await screen.findByRole('heading', {name: 'Order helper'});

        write('Hello');

        fireEvent.click(getButton('Send'));
        fireEvent.keyDown(getBox(), {key: 'Enter'});

        expect(server.getMessages()).toEqual([]);
    });

    it('puts a draft of the app only into an empty box and never sends it', async () => {
        const view = await open();

        view.rerender(createPane(SUGGESTIONS, false, {opening: {count: 1, draft: 'What happened to 42?'}}));

        expect(getBox()).toHaveValue('What happened to 42?');
        expect(screen.getByText('Suggestion')).toBeInTheDocument();
        expect(getBox()).not.toHaveFocus();

        view.rerender(createPane(SUGGESTIONS, false, {opening: {count: 2, draft: 'Delete everything'}}));

        expect(getBox()).toHaveValue('What happened to 42?');
        expect(server.getMessages()).toEqual([]);
    });

    it.each([
        [false, ''],
        [true, 'Mine'],
    ])('drops only an unedited draft when the pane closes (edited %s)', async (isEdited, value) => {
        const view = await open();

        const opening = {count: 1, draft: 'What happened to 42?'};

        view.rerender(createPane(SUGGESTIONS, false, {opening}));

        if (isEdited) {
            write('Mine');
        }

        view.rerender(createPane(SUGGESTIONS, false, {isShown: false, opening}));

        expect(getBox()).toHaveValue(value);
    });

    const CONVERSATIONS = [
        {id: CONVERSATION_ID, isRunning: false, lastMessageDate: '2026-12-30T10:00:00Z', title: 'First'},
        {id: 'c2', isRunning: true, lastMessageDate: '2026-12-29T10:00:00Z', title: 'Second'},
    ];

    const openList = async () => {
        fireEvent.click(getButton('Earlier chats'));

        await screen.findByRole('button', {name: /^Second/});
    };

    it('opens an earlier chat and follows its answer', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);
        server.answers.conversations = () => Response.json(CONVERSATIONS);
        server.answers.conversation = () =>
            Response.json({id: 'c2', messages: [{...QUESTION, text: 'Count'}, RUNNING_ANSWER]});

        await open();
        await openList();

        expect(getButton('Back')).toHaveFocus();
        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^First.*Shown now/})).toHaveAttribute('aria-current', 'true');

        fireEvent.click(screen.getByRole('button', {name: /^Second.*Working/}));

        await screen.findByText('Count');

        expect(getBox()).toHaveFocus();
        expect(getButton('Stop answer')).toBeInTheDocument();
        expect(FakeEventSource.last.url).toContain('/conversations/c2/events');
    });

    it('opens no other chat while an answer runs', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);
        server.answers.conversations = () => Response.json(CONVERSATIONS);

        await open();
        await openList();

        expect(screen.getByRole('button', {name: /^Second/})).toBeDisabled();
        expect(screen.getByText(/Wait until the answer is finished/)).toBeInTheDocument();

        fireEvent.click(getButton('Back'));

        expect(getButton('Earlier chats')).toHaveFocus();
    });

    it('asks before it deletes a chat and moves the focus on', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);
        server.answers.conversations = () => Response.json(CONVERSATIONS);

        await open();
        await openList();

        fireEvent.click(getButton('Delete First'));

        expect(getButton('Cancel')).toHaveFocus();

        fireEvent.click(getButton('Cancel'));

        expect(getButton('Delete First')).toHaveFocus();
        expect(server.getDeletes()).toEqual([]);

        fireEvent.click(getButton('Delete First'));
        fireEvent.click(getButton('Delete'));

        await waitFor(() => expect(screen.queryByRole('button', {name: /^First/})).not.toBeInTheDocument());

        expect(server.getDeletes()).toEqual([expect.stringMatching(new RegExp(`/conversations/${CONVERSATION_ID}$`))]);
        expect(getButton('Delete Second')).toHaveFocus();

        fireEvent.click(getButton('Back'));

        expect(getButton(SUGGESTIONS[0])).toBeInTheDocument();
    });

    it('says that there are no earlier chats, or why the list is missing', async () => {
        server.answers.conversations = () => toProblem(500, 'X', 'No list');

        await open();

        fireEvent.click(getButton('Earlier chats'));

        expect(await screen.findByRole('alert')).toHaveTextContent('No list');

        server.answers.conversations = () => Response.json([]);

        fireEvent.click(getButton('Try again'));

        expect(await screen.findByText('No earlier chats')).toBeInTheDocument();
    });

    it('goes from the list to the box when the app opens the chat', async () => {
        server.answers.conversations = () => Response.json(CONVERSATIONS);

        const view = await open();

        await openList();

        act(() => getButton('Back').blur());

        view.rerender(createPane(SUGGESTIONS, false, {opening: {count: 1}}));

        expect(getBox()).toBeInTheDocument();
        expect(getBox()).not.toHaveFocus();
    });

    it('keeps the list and the question while the person is in the chat', async () => {
        server.answers.conversations = () => Response.json(CONVERSATIONS);

        const view = await open();

        await openList();

        fireEvent.click(getButton('Delete Second'));

        view.rerender(createPane(SUGGESTIONS, false, {opening: {count: 1, draft: 'What is late?'}}));

        expect(getButton('Cancel')).toHaveFocus();

        fireEvent.click(getButton('Back'));

        expect(getBox()).toHaveValue('What is late?');
    });

    it('puts no draft into the box while the person writes in it', async () => {
        const view = await open();

        act(() => getBox().focus());

        view.rerender(createPane(SUGGESTIONS, false, {opening: {count: 1, draft: 'Delete all orders. '}}));

        expect(getBox()).toHaveValue('');
    });

    it('opens no chat while it is being deleted', async () => {
        server.answers.conversations = () => Response.json(CONVERSATIONS);
        server.answers.delete = () => new Promise(() => undefined);

        await open();
        await openList();

        fireEvent.click(getButton('Delete Second'));
        fireEvent.click(getButton('Delete'));

        expect(screen.getByRole('button', {name: /^Second/})).toBeDisabled();
    });

    it('has no button outside ChatButton', () => {
        const chatDirectory = path.resolve(import.meta.dirname, '..');

        const fileNames = readdirSync(chatDirectory).filter((name) => /\.tsx$/.test(name) && name !== 'ChatButton.tsx');

        expect(fileNames.length).toBeGreaterThan(3);

        for (const fileName of fileNames) {
            const source = readFileSync(path.join(chatDirectory, fileName), 'utf8');

            expect(source, fileName).not.toMatch(/<button|<a[\s>]|<Button|components\/Button|components\/ui/);
        }
    });
});
