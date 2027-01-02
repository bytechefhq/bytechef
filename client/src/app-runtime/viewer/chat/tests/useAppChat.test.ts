import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useAppChat} from '../useAppChat';
import {CONVERSATION_ID, QUESTION, RUNNING_ANSWER, createFakeChatServer, toProblem} from './fakeChatServer';
import {FakeEventSource} from './fakeEventSource';

import type {ChatFileI} from '../../../shared/chat/chatTypes';

const COMPLETED_ANSWER = {...RUNNING_ANSWER, state: 'COMPLETED' as const, text: '42'};

describe('useAppChat', () => {
    let onAnswered: ReturnType<typeof vi.fn<() => void>>;
    let onFilesMissing: ReturnType<typeof vi.fn<() => void>>;
    let onSessionEnded: ReturnType<typeof vi.fn<() => void>>;
    let server: ReturnType<typeof createFakeChatServer>;

    const open = async (isPreview = false) => {
        const hook = renderHook(
            ({agentKey}) =>
                useAppChat({agentKey, instanceId: '7', isPreview, onAnswered, onFilesMissing, onSessionEnded}),
            {initialProps: {agentKey: 'helper'}}
        );

        await waitFor(() => expect(hook.result.current.isLoading).toBe(false));

        return hook;
    };

    const emit = (name: string, data: unknown) => act(() => FakeEventSource.last.emit(name, data));

    const send = async (hook: Awaited<ReturnType<typeof open>>, text: string) => {
        let isSent: boolean | undefined;

        await act(async () => {
            isSent = await hook.result.current.send(text);
        });

        return isSent;
    };

    beforeEach(() => {
        onAnswered = vi.fn();
        onFilesMissing = vi.fn();
        onSessionEnded = vi.fn();
        server = createFakeChatServer();

        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('fetch', server.fetchMock);
    });

    afterEach(() => vi.unstubAllGlobals());

    it('sends the files of a message again under the same id only when they are the same', async () => {
        const file: ChatFileI = {id: 'f1', name: 'list.csv', size: 3, type: 'CSV'};

        const hook = await open();

        const sendWithFiles = (files: ChatFileI[]) =>
            act(async () => {
                await hook.result.current.send('Add', files);
            });

        server.answers.message = () => Promise.reject(new TypeError('No network'));

        await sendWithFiles([file]);
        await sendWithFiles([file]);
        await sendWithFiles([]);

        const bodies = server.getMessages().map(({body}) => body);

        expect(bodies.map(({fileIds}) => fileIds)).toEqual([['f1'], ['f1'], []]);
        expect(bodies[1].clientMessageId).toBe(bodies[0].clientMessageId);
        expect(bodies[2].clientMessageId).not.toBe(bodies[0].clientMessageId);

        server.answers.message = () => Response.json(RUNNING_ANSWER, {status: 202});

        await sendWithFiles([file]);

        expect(hook.result.current.messages[0].files).toEqual([file]);
    });

    it('says when a file of the message is gone', async () => {
        server.answers.message = () => toProblem(404, 'APP_FILE_NOT_FOUND');

        const hook = await open();

        expect(await send(hook, 'Add')).toBe(false);
        expect(onFilesMissing).toHaveBeenCalledOnce();
    });

    it('sends a message and shows the answer as it grows', async () => {
        const hook = await open();

        expect(hook.result.current).toMatchObject({
            agent: {label: 'Order helper', maxMessageLength: 100, remembers: true},
            isWorking: false,
            messages: [],
        });

        expect(await send(hook, 'Add')).toBe(true);
        expect(hook.result.current.isWorking).toBe(true);

        emit('snapshot', {message: RUNNING_ANSWER});
        emit('text', {offset: 0, text: '4'});

        expect(hook.result.current.messages).toMatchObject([
            {role: 'USER', text: 'Add'},
            {role: 'ASSISTANT', text: '4'},
        ]);

        emit('done', {message: COMPLETED_ANSWER});

        expect(hook.result.current).toMatchObject({isWorking: false});
        expect(hook.result.current.messages.at(-1)).toEqual(COMPLETED_ANSWER);
        expect(onAnswered).toHaveBeenCalledTimes(1);
    });

    it('sends the same id after a network error', async () => {
        const {message} = server.answers;

        const hook = await open();

        server.answers.message = () => Promise.reject(new TypeError('Failed to fetch'));

        expect(await send(hook, 'Add')).toBe(false);
        expect(hook.result.current.error).toBe('The server could not be reached.');

        server.answers.message = message;

        expect(await send(hook, 'Add')).toBe(true);

        const [firstMessage, secondMessage] = server.getMessages();

        expect(secondMessage).toEqual(firstMessage);
        expect(hook.result.current.error).toBeUndefined();

        emit('done', {message: COMPLETED_ANSWER});

        await send(hook, 'Add');

        expect(server.getMessages()[2].body.clientMessageId).not.toBe(firstMessage.body.clientMessageId);
        expect(server.getMessages()[2].url).toBe(firstMessage.url);
    });

    it('says that sending failed and adds no message', async () => {
        const hook = await open();

        server.answers.message = () => toProblem(429, 'APP_CALL_LIMIT_EXCEEDED');

        expect(await send(hook, 'Add')).toBe(false);
        expect(hook.result.current).toMatchObject({
            error: 'Too many messages. Try again in a moment.',
            isSending: false,
            messages: [],
        });
    });

    it('does not send a text that is too long or empty', async () => {
        const hook = await open();

        expect(await send(hook, 'x'.repeat(101))).toBe(false);
        expect(hook.result.current.error).toBe('The message is too long. It can have up to 100 characters.');
        expect(await send(hook, '  \n')).toBe(false);
        expect(server.getMessages()).toEqual([]);
    });

    it('shows the running answer after a conflict', async () => {
        const hook = await open();

        server.answers.message = () => toProblem(409, 'APP_CHAT_ANSWER_RUNNING');

        expect(await send(hook, 'Again')).toBe(false);
        expect(hook.result.current).toMatchObject({
            error: 'Wait until the running answer is finished.',
            isWorking: true,
            messages: [QUESTION, RUNNING_ANSWER],
        });
        expect(FakeEventSource.instances).toHaveLength(1);
    });

    it('continues a running answer after a reload', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        expect(hook.result.current.isWorking).toBe(true);
        expect(FakeEventSource.last.url).toBe(
            `/api/automation/internal/bytechef-app-instances/7/conversations/${CONVERSATION_ID}/events`
        );

        emit('done', {message: COMPLETED_ANSWER});

        expect(hook.result.current.isWorking).toBe(false);
        expect(onAnswered).toHaveBeenCalledTimes(1);
    });

    it('does not listen to or tell about an answer that had ended before', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        await open();

        expect(FakeEventSource.instances).toEqual([]);
        expect(onAnswered).not.toHaveBeenCalled();
    });

    it('tells once that an answer finished while the stream was cut', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        server.answers.conversation = () =>
            Response.json({id: CONVERSATION_ID, messages: [QUESTION, COMPLETED_ANSWER]});

        await act(async () => FakeEventSource.last.fail());

        await waitFor(() => expect(hook.result.current.isWorking).toBe(false));

        expect(hook.result.current.isConnecting).toBe(false);
        expect(onAnswered).toHaveBeenCalledTimes(1);
    });

    it('keeps the messages when access ends during an answer', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        server.answers.conversation = () => toProblem(403, 'ACCESS_DENIED');

        await act(async () => FakeEventSource.last.fail());

        await waitFor(() => expect(hook.result.current.error).toBe('You no longer have access to this app.'));

        expect(hook.result.current).toMatchObject({isConnecting: false, messages: [QUESTION, RUNNING_ANSWER]});
    });

    it('shows what another tab wrote when the window gets the focus', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const hook = await open();

        const newMessages = [
            QUESTION,
            COMPLETED_ANSWER,
            {...QUESTION, id: 'm3', text: 'More'},
            {...RUNNING_ANSWER, id: 'm4'},
        ];

        server.answers.conversation = () => Response.json({id: CONVERSATION_ID, messages: newMessages});

        await act(async () => void window.dispatchEvent(new Event('focus')));

        await waitFor(() => expect(hook.result.current.messages).toEqual(newMessages));

        expect(hook.result.current.isWorking).toBe(true);
        expect(FakeEventSource.instances).toHaveLength(1);
    });

    it('does not let a late read replace a message that was just sent', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const hook = await open();

        let answerRead: (response: Response) => void = () => undefined;

        server.answers.conversation = () => new Promise((resolve) => (answerRead = resolve));
        server.answers.message = () => Response.json({...RUNNING_ANSWER, id: 'm4'}, {status: 202});

        act(() => void window.dispatchEvent(new Event('focus')));

        await send(hook, 'More');

        await act(async () => answerRead(Response.json({id: CONVERSATION_ID, messages: [QUESTION, COMPLETED_ANSWER]})));

        expect(hook.result.current.messages).toHaveLength(4);
    });

    it('reads nothing on focus in an empty chat or after it was closed', async () => {
        const hook = await open();

        await act(async () => void window.dispatchEvent(new Event('focus')));

        hook.unmount();

        window.dispatchEvent(new Event('focus'));

        expect(server.getReads()).toEqual([]);
    });

    it('sends the same id after a server error without a code', async () => {
        const {message} = server.answers;

        const hook = await open();

        server.answers.message = () => new Response('Bad gateway', {status: 502});

        expect(await send(hook, 'Add')).toBe(false);

        server.answers.message = message;

        expect(await send(hook, 'Add')).toBe(true);

        const [firstMessage, secondMessage] = server.getMessages();

        expect(secondMessage).toEqual(firstMessage);
    });

    it('drops an earlier chat that arrives after a new chat was started', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const hook = await open();

        let answerRead: (response: Response) => void = () => undefined;

        server.answers.conversation = () => new Promise((resolve) => (answerRead = resolve));

        let isOpened: Promise<boolean> | undefined;

        act(() => {
            isOpened = hook.result.current.openConversation('c2');
        });

        act(() => hook.result.current.newChat());

        await act(async () => answerRead(Response.json({id: 'c2', messages: [QUESTION]})));

        expect(await isOpened).toBe(false);
        expect(hook.result.current.messages).toEqual([]);
    });

    it('does not show a chat that is deleted while it is read', async () => {
        const hook = await open();

        let answerRead: (response: Response) => void = () => undefined;

        server.answers.conversation = () => new Promise((resolve) => (answerRead = resolve));

        act(() => void hook.result.current.openConversation('c2'));

        await act(async () => void (await hook.result.current.deleteConversation('c2')));
        await act(async () => answerRead(Response.json({id: 'c2', messages: [QUESTION]})));

        expect(hook.result.current.messages).toEqual([]);
    });

    it('drops a list that was read before a chat was deleted', async () => {
        const conversation = {id: 'c2', isRunning: false, lastMessageDate: '2026-12-29T10:00:00Z', title: 'Second'};

        server.answers.conversations = () => Response.json([conversation]);

        const hook = await open();

        await act(async () => hook.result.current.loadConversations());

        expect(hook.result.current.conversations).toHaveLength(1);

        let answerList: (response: Response) => void = () => undefined;

        server.answers.conversations = () => new Promise((resolve) => (answerList = resolve));

        act(() => hook.result.current.loadConversations());

        await act(async () => void (await hook.result.current.deleteConversation('c2')));
        await act(async () => answerList(Response.json([conversation])));

        expect(hook.result.current).toMatchObject({conversations: [], isLoadingConversations: false});
    });

    it('tells the app when the chat with the running answer is deleted', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        await act(async () => void (await hook.result.current.deleteConversation(CONVERSATION_ID)));

        expect(hook.result.current).toMatchObject({isWorking: false, messages: []});
        expect(FakeEventSource.last.isClosed).toBe(true);
        expect(onAnswered).toHaveBeenCalledTimes(1);
    });

    it('starts an empty chat when another tab deleted it', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const hook = await open();

        server.answers.conversation = () => toProblem(404, 'APP_CONVERSATION_NOT_FOUND');

        await act(async () => void window.dispatchEvent(new Event('focus')));

        await waitFor(() => expect(hook.result.current.messages).toEqual([]));
        expect(hook.result.current.error).toBeUndefined();
    });

    it('stops listening when the app closes the chat', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        hook.unmount();

        expect(FakeEventSource.last.isClosed).toBe(true);
    });

    it('loads again when another agent is asked for', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        const firstStream = FakeEventSource.last;

        server.openWith([]);

        hook.rerender({agentKey: 'seller'});

        expect(hook.result.current).toMatchObject({isLoading: true, messages: []});

        await waitFor(() => expect(hook.result.current.isLoading).toBe(false));

        expect(firstStream.isClosed).toBe(true);
        expect(hook.result.current.messages).toEqual([]);
        expect(server.getRequests(/seller\/chat$/)).toHaveLength(1);
    });

    it('starts a new conversation that the first message creates', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const hook = await open();

        const requestCount = server.fetchMock.mock.calls.length;

        act(() => hook.result.current.newChat());

        expect(hook.result.current.messages).toEqual([]);
        expect(server.fetchMock).toHaveBeenCalledTimes(requestCount);

        await send(hook, 'Add');

        expect(server.getMessages()[0].url).not.toContain(CONVERSATION_ID);
    });

    it('sends again in a new conversation when the old one is gone', async () => {
        server.openWith([QUESTION, COMPLETED_ANSWER]);

        const {message} = server.answers;

        const hook = await open();

        server.answers.message = () => {
            server.answers.message = message;

            return toProblem(404, 'APP_CONVERSATION_NOT_FOUND');
        };

        expect(await send(hook, 'Hello')).toBe(true);
        expect(hook.result.current.messages).toMatchObject([{text: 'Hello'}, {id: 'm2'}]);
        expect(server.getMessages()[1].url).not.toContain(CONVERSATION_ID);
    });

    it('stops an answer', async () => {
        server.openWith([QUESTION, RUNNING_ANSWER]);

        const hook = await open();

        await act(async () => hook.result.current.stop());

        expect(server.getRequests(/\/stop$/)).toHaveLength(1);
    });

    it.each([
        ['opening', 'chat' as const],
        ['sending', 'message' as const],
        ['stopping', 'stop' as const],
        ['a cut stream', 'conversation' as const],
    ])('shows the alert when the session ended at %s', async (_, route) => {
        if (route === 'stop' || route === 'conversation') {
            server.openWith([QUESTION, RUNNING_ANSWER]);
        }

        server.answers[route] = () => new Response(null, {status: 401});

        const hook = await open();

        if (route === 'message') {
            await send(hook, 'Add');
        } else if (route === 'stop') {
            await act(async () => hook.result.current.stop());
        } else if (route === 'conversation') {
            await act(async () => FakeEventSource.last.fail());
        }

        await waitFor(() => expect(onSessionEnded).toHaveBeenCalledTimes(1));

        expect(hook.result.current.error).toBeUndefined();
    });

    it.each([
        [false, 404, 'APP_AGENT_NOT_FOUND', 'This chat is not ready yet. Ask the person who manages this app.'],
        [
            true,
            404,
            'APP_AGENT_NOT_FOUND',
            'The app asks for the agent "helper", which is not among its confirmed agents.',
        ],
        [
            false,
            409,
            'APP_AGENT_UNAVAILABLE',
            'This chat is not available right now. Ask the person who manages this app.',
        ],
        [true, 409, 'APP_AGENT_UNAVAILABLE', 'This agent cannot run yet. Deploy its project first.'],
        [false, 403, 'ACCESS_DENIED', 'You no longer have access to this app.'],
    ])('names the reason why there is no chat (preview %s, %s %s)', async (isPreview, status, code, text) => {
        server.answers.chat = () => toProblem(status, code);

        const hook = await open(isPreview);

        expect(hook.result.current.error).toBe(text);
        expect(hook.result.current.agent).toBeUndefined();
    });

    it('opens again after an error', async () => {
        const {chat} = server.answers;

        server.answers.chat = () => Promise.reject(new TypeError('Failed to fetch'));

        const hook = await open();

        expect(hook.result.current.error).toBe('The server could not be reached.');

        server.answers.chat = chat;

        await act(async () => hook.result.current.reload());

        expect(hook.result.current).toMatchObject({agent: {label: 'Order helper'}, isLoading: false});
        expect(hook.result.current.error).toBeUndefined();
    });
});
