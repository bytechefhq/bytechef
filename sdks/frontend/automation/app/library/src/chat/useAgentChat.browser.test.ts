// @vitest-environment jsdom
import {readdirSync, readFileSync} from 'node:fs';
import {join, resolve} from 'node:path';

import {act, createElement, StrictMode} from 'react';
import {createRoot, type Root} from 'react-dom/client';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type * as Config from '../core/config';
import type {AppUserAuthMode} from '../core/types';
import * as middlewares from '../tanstack/authMiddleware';
import {chatHandler} from '../tanstack/chatHandler';
import {cookiePair, rotatingTokens, sessionCookieHeader, setCookies} from '../test/authServer';
import {type AnswerAgentCallType, APP, type ChatAppI, createChatApp, errorResponse} from '../test/chatApp';
import {installBrowser, type SentRequestI} from '../test/fakeBrowser';
import {FakeEventSource} from '../test/fakeEventSource';
import {jsonResponse} from '../test/mockFetch';
import {type AgentChatI, useAgentChat} from './useAgentChat';

vi.mock('../core/config', async (importOriginal) => {
    const original = await importOriginal<typeof Config>();

    return {
        ...original,
        assertServerRuntime: () => undefined,
        resolveConfig: (...parameters: Parameters<typeof Config.resolveConfig>) => {
            const {window: browserWindow} = globalThis;

            Object.assign(globalThis, {window: undefined});

            try {
                return original.resolveConfig(...parameters);
            } finally {
                Object.assign(globalThis, {window: browserWindow});
            }
        },
    };
});

interface MessageI {
    endReason: string | null;
    id: string;
    role: string;
    state: string;
    text: string;
}

interface RecordedChatI {
    endReason: string | null;
    state: string;
    stream: {data: {message?: MessageI}; event: string}[];
    text: string;
}

const RECORDED_CHATS_PATH = resolve(
    import.meta.dirname,
    '../../../../../../../server/ee/libs/automation/automation-app/automation-app-service/src/testFixtures/resources/app-chat'
);

const RECORDED_CHATS = readdirSync(RECORDED_CHATS_PATH).map((name) => ({
    name,
    recordedChat: JSON.parse(readFileSync(join(RECORDED_CHATS_PATH, name), 'utf8')) as RecordedChatI,
}));

const WAIT_TIME = 4000;

class FakeAgent {
    answerEvents: () => Promise<Response> | Response = () => this.openStream();
    conversations = new Map<string, MessageI[]>();
    end: () => void = () => undefined;
    lastConversationId: string | undefined;
    refuse: ((path: string, method: string) => Response | undefined) | undefined;
    sendEvent: (event: string, data: unknown) => void = () => undefined;

    readonly answer: AnswerAgentCallType = (path, {body, method}) => {
        const refusal = this.refuse?.(path, method);

        if (refusal !== undefined) {
            return refusal;
        }

        const [, collection, conversationId = '', action] = path.split('/');

        if (collection === 'chat') {
            const id = this.lastConversationId;

            return jsonResponse({
                body: {
                    agentLabel: 'Support',
                    conversation: id === undefined ? null : {id, messages: this.conversations.get(id)},
                    files: {maxCount: 5, maxPictureSizeBytes: 1, maxTextSizeBytes: 1},
                    maxMessageLength: 100,
                    remembers: true,
                },
            });
        }

        if (conversationId === '') {
            const summaries = [...this.conversations].map(([id, messages]) => ({
                id,
                isRunning: false,
                lastMessageDate: '2026-12-31T08:00:00Z',
                title: messages[0]!.text,
            }));

            return jsonResponse({body: summaries});
        }

        if (action === 'messages') {
            const {clientMessageId, text} = JSON.parse(body) as {clientMessageId: string; text: string};
            const question = {endReason: null, id: clientMessageId, role: 'USER', state: 'COMPLETED', text};
            const running = {endReason: null, id: 'm2', role: 'ASSISTANT', state: 'RUNNING', text: ''};

            this.conversations.set(conversationId, [question, running]);
            this.lastConversationId = conversationId;

            return jsonResponse({body: running, status: 202});
        }

        const messages = this.conversations.get(conversationId);

        if (messages === undefined) {
            return errorResponse(404, 'APP_CONVERSATION_NOT_FOUND');
        }

        if (action === 'events') {
            return this.answerEvents();
        }

        if (method === 'DELETE') {
            this.conversations.delete(conversationId);
        } else if (method === 'GET') {
            return jsonResponse({body: {id: conversationId, messages}});
        }

        return new Response(null, {status: 204});
    };

    change(message: Partial<MessageI>): MessageI {
        const messages = this.conversations.get(this.lastConversationId!)!;
        const answer = {...messages.at(-1)!, ...message};

        messages.splice(-1, 1, answer);

        return answer;
    }

    openStream(): Response {
        const encoder = new TextEncoder();

        const body = new ReadableStream<Uint8Array>({
            start: (controller) => {
                this.end = () => controller.close();
                this.sendEvent = (event, data) =>
                    controller.enqueue(encoder.encode(`event:${event}\ndata:${JSON.stringify(data)}\n\n`));
            },
        });

        this.sendEvent('snapshot', {message: this.change({})});

        return new Response(body, {headers: {'content-type': 'text/event-stream;charset=UTF-8'}});
    }
}

describe('useAgentChat with the handler of the app', () => {
    let agent: FakeAgent;
    let app: ChatAppI;
    let chat: AgentChatI;
    let cookie: string | undefined;
    let requests: SentRequestI[];
    let root: Root;

    const Chat = () => {
        chat = useAgentChat('support');

        return null;
    };

    const waitFor = async (check: () => void) => {
        const endTime = performance.now() + WAIT_TIME;

        for (;;) {
            await act(async () => {
                await new Promise((resolveWait) => setTimeout(resolveWait, 10));
            });

            try {
                check();

                return;
            } catch (error) {
                if (performance.now() > endTime) {
                    throw error;
                }
            }
        }
    };

    const startApp = async ({isSignedIn = true, mode}: {isSignedIn?: boolean; mode?: AppUserAuthMode} = {}) => {
        app = createChatApp({answer: agent.answer, middlewares, mode, token: rotatingTokens()});
        cookie = isSignedIn ? await sessionCookieHeader('access-1', 'refresh-1', Date.now() + 300_000) : undefined;

        const handler = chatHandler({agents: ['support']});

        requests = installBrowser(async ({body, headers, method, signal, url}) => {
            const request = new Request(`${APP}${url}`, {
                body: body as string,
                headers: {...headers, ...(cookie && {cookie}), 'sec-fetch-site': 'same-origin'},
                method,
                signal,
            });

            const response = await app.send(handler, request);

            setCookies(response).forEach((setCookie) => (cookie = cookiePair(setCookie)));

            return response;
        });
    };

    const show = async () => {
        root = createRoot(document.createElement('div'));

        await act(async () => root.render(createElement(Chat)));
        await waitFor(() => expect(chat.isLoading).toBe(false));
    };

    const sendText = async (text = 'Hi') => {
        await act(async () => {
            expect(await chat.send(text)).toBe(true);
        });
    };

    beforeEach(() => {
        agent = new FakeAgent();
        root = createRoot(document.createElement('div'));

        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
        vi.spyOn(console, 'error').mockImplementation(() => undefined);
    });

    afterEach(async () => {
        await act(async () => root.unmount());

        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    it('knows all recorded chats', () => {
        expect(RECORDED_CHATS.length).toBeGreaterThanOrEqual(7);
    });

    it.each(RECORDED_CHATS)('shows the end of $name', async ({recordedChat}) => {
        agent.answerEvents = () => {
            const events = recordedChat.stream.map(
                ({data, event}) => `event:${event}\ndata:${JSON.stringify(data)}\n\n`
            );

            return new Response(events.join(''), {headers: {'content-type': 'text/event-stream'}});
        };

        await startApp();
        await show();
        await sendText();
        await waitFor(() => expect(chat.isWorking).toBe(false));

        const {endReason, state, text} = recordedChat;

        expect(chat.messages.at(-1)).toMatchObject({endReason, state, text});
        expect(chat.error).toBeUndefined();
        expect(FakeEventSource.open).toEqual([]);
    });

    it('starts empty, sends a message and shows the text while it is written', async () => {
        await startApp();
        await show();

        expect(chat.agent).toEqual({label: 'Support', maxMessageLength: 100, remembers: true});
        expect(chat.messages).toEqual([]);

        await sendText('How are you?');

        expect(chat.messages.map(({role, text}) => [role, text])).toEqual([
            ['USER', 'How are you?'],
            ['ASSISTANT', ''],
        ]);
        expect(chat.isWorking).toBe(true);

        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        agent.sendEvent('text', {offset: 0, text: 'Fine'});

        await waitFor(() => expect(chat.messages.at(-1)!.text).toBe('Fine'));

        expect(chat.isWorking).toBe(true);

        agent.sendEvent('done', {message: agent.change({state: 'COMPLETED', text: 'Fine, thanks.'})});

        await waitFor(() => expect(chat.isWorking).toBe(false));

        expect(chat.messages.at(-1)!.text).toBe('Fine, thanks.');
    });

    it('opens the last conversation again and follows the answer that still runs', async () => {
        await startApp();

        agent.lastConversationId = '6f1c0a52-3f0e-4c1f-9a51-0b8f6a4f2f10';

        agent.conversations.set(agent.lastConversationId, [
            {endReason: null, id: 'm1', role: 'USER', state: 'COMPLETED', text: 'Hi'},
            {endReason: null, id: 'm2', role: 'ASSISTANT', state: 'RUNNING', text: 'One two'},
        ]);

        await show();

        expect(chat.conversationId).toBe(agent.lastConversationId);
        expect(chat.messages.at(-1)!.text).toBe('One two');

        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        agent.sendEvent('text', {offset: 7, text: ' three'});

        await waitFor(() => expect(chat.messages.at(-1)!.text).toBe('One two three'));
    });

    it('stops an answer, starts a new chat, lists, opens and deletes conversations', async () => {
        await startApp();
        await show();
        await sendText();

        await act(async () => chat.stop());
        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toMatch(/\/stop$/));

        agent.sendEvent('done', {message: agent.change({endReason: 'PERSON', state: 'STOPPED'})});

        await waitFor(() => expect(chat.isWorking).toBe(false));

        const firstConversationId = chat.conversationId!;

        await act(async () => chat.newChat());

        expect(chat.messages).toEqual([]);
        expect(chat.conversationId).not.toBe(firstConversationId);

        await act(async () => chat.loadConversations());
        await waitFor(() => expect(chat.conversations).toHaveLength(1));

        await act(async () => {
            expect(await chat.openConversation(firstConversationId)).toBe(true);
        });

        expect(chat.messages).toHaveLength(2);

        await act(async () => {
            expect(await chat.deleteConversation(firstConversationId)).toBe(true);
        });

        expect(chat.conversations).toEqual([]);
        expect(chat.messages).toEqual([]);
        expect(agent.conversations.size).toBe(0);
    });

    it('connects again after a break and goes on with the text', async () => {
        await startApp();
        await show();
        await sendText();
        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        agent.change({text: 'One two'});
        agent.end();

        await waitFor(() => expect(chat.isConnecting).toBe(true));
        await waitFor(() => expect(chat.isConnecting).toBe(false));

        expect(chat.messages.at(-1)!.text).toBe('One two');

        agent.sendEvent('done', {message: agent.change({state: 'COMPLETED', text: 'One two three'})});

        await waitFor(() => expect(chat.isWorking).toBe(false));

        expect(chat.messages.at(-1)!.text).toBe('One two three');
    });

    it.each<[AppUserAuthMode, string]>([
        ['OPTIONAL', 'You are not signed in. Sign in, then try again.'],
        ['REQUIRED', 'You no longer have access to this app.'],
    ])('ends an answer when the person is removed from an app with the sign-in %s', async (mode, error) => {
        await startApp({mode});
        await show();
        await sendText();
        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        app.forbid();
        agent.refuse = () => errorResponse(403, 'APP_USER_FORBIDDEN');
        agent.end();

        await waitFor(() => expect(chat.error).toBe(error));

        expect(chat.isConnecting).toBe(false);
        expect(FakeEventSource.open).toEqual([]);
    });

    it('ends an answer without a new try when the person signs out', async () => {
        await startApp();
        await show();
        await sendText();
        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        cookie = undefined;

        agent.end();

        await waitFor(() => expect(chat.needsSignIn).toBe(true));

        expect(chat.error).toBe('You are not signed in. Sign in, then try again.');
        expect(FakeEventSource.open).toEqual([]);
    });

    it.each<[AppUserAuthMode, boolean]>([
        ['REQUIRED', true],
        ['OPTIONAL', true],
        ['NONE', false],
    ])('says to a visitor of an app with the sign-in %s what is missing', async (mode, needsSignIn) => {
        await startApp({isSignedIn: false, mode});
        await show();

        expect(chat.needsSignIn).toBe(needsSignIn);
        expect(chat.error).toBe(
            needsSignIn
                ? 'You are not signed in. Sign in, then try again.'
                : "This chat can't be used, because this app has no sign-in."
        );
        expect(app.agentCalls).toEqual([]);
        expect(await chat.send('Hi')).toBe(false);
    });

    it('tries once more when the token ended during a request', async () => {
        let count = 0;

        agent.refuse = () => (count++ === 0 ? errorResponse(401, 'APP_USER_TOKEN_INVALID') : undefined);

        await startApp();
        await show();

        expect(chat.agent!.label).toBe('Support');
        expect(requests).toHaveLength(2);

        agent.refuse = () => errorResponse(401, 'APP_USER_TOKEN_INVALID');

        await act(async () => chat.reload());
        await waitFor(() => expect(chat.needsSignIn).toBe(true));

        expect(requests).toHaveLength(4);
    });

    it('keeps the id of a message that may have arrived and says that the chat cannot be reached', async () => {
        await startApp();
        await show();

        agent.refuse = () => new Response('', {status: 503});

        await act(async () => {
            expect(await chat.send('Hi')).toBe(false);
        });

        expect(chat.error).toBe("The chat can't be reached right now. Please try again later.");
        expect(chat.needsSignIn).toBe(false);

        agent.refuse = undefined;

        await sendText('Hi');

        const ids = app.agentCalls
            .filter(({url}) => url.endsWith('/messages'))
            .map(({body}) => (JSON.parse(body) as {clientMessageId: string}).clientMessageId);

        expect(ids).toHaveLength(2);
        expect(ids[0]).toBe(ids[1]);
        expect(chat.error).toBeUndefined();
    });

    it('says why a message was refused', async () => {
        await startApp();
        await show();

        agent.refuse = (path) =>
            path.endsWith('/messages') ? errorResponse(429, 'APP_CHAT_DAILY_LIMIT_REACHED') : undefined;

        await act(async () => {
            expect(await chat.send('Hi')).toBe(false);
        });

        expect(chat.error).toBe('The daily limit of messages is reached. Try again tomorrow.');
    });

    it('ends an answer when the app was switched off, and says so', async () => {
        await startApp();
        await show();
        await sendText();
        await waitFor(() => expect(app.agentCalls.at(-1)!.url).toContain('/events'));

        agent.refuse = () => errorResponse(403, 'APP_DISABLED');
        agent.end();

        await waitFor(() =>
            expect(chat.error).toBe('This chat is not available right now. Ask the person who manages this app.')
        );

        expect(FakeEventSource.open).toEqual([]);
    });

    it('follows an answer once in the strict mode of React', async () => {
        await startApp();
        await act(async () => root.render(createElement(StrictMode, null, createElement(Chat))));
        await waitFor(() => expect(chat.isLoading).toBe(false));
        await sendText();
        await waitFor(() => expect(FakeEventSource.instances).toHaveLength(1));

        expect(chat.messages).toHaveLength(2);
        expect(app.agentCalls.filter(({url}) => url.endsWith('/messages'))).toHaveLength(1);
    });

    it('closes the stream when the page is left', async () => {
        await startApp();
        await show();
        await sendText();
        await waitFor(() => expect(FakeEventSource.open).toHaveLength(1));

        await act(async () => root.unmount());

        expect(FakeEventSource.open).toEqual([]);
    });
});
