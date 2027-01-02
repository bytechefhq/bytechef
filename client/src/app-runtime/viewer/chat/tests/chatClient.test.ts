import {readFileSync, readdirSync} from 'node:fs';
import * as path from 'node:path';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {SessionEndedError} from '../../callSender';
import {createChatClient} from '../chatClient';
import {APPROVAL, CONVERSATION_ID, RUNNING_ANSWER, createFakeChatServer, toProblem} from './fakeChatServer';
import {FakeEventSource} from './fakeEventSource';

import type {ChatMessageI} from '../../../shared/chat/chatTypes';

interface RecordedChatI {
    endReason: string | null;
    state: string;
    stream: {data: {message?: ChatMessageI; offset?: number; text?: string}; event: string}[];
    text: string;
}

const RECORDED_CHATS_PATH = path.resolve(
    import.meta.dirname,
    '../../../../../../server/ee/libs/automation/automation-app/automation-app-service/src/testFixtures/resources/app-chat'
);

const RECORDED_CHATS = readdirSync(RECORDED_CHATS_PATH).map((name) => ({
    name,
    recordedChat: JSON.parse(readFileSync(path.join(RECORDED_CHATS_PATH, name), 'utf8')) as RecordedChatI,
}));

describe('followAnswer', () => {
    let connections: boolean[];
    let errors: Error[];
    let messages: ChatMessageI[];
    let server: ReturnType<typeof createFakeChatServer>;
    let stop: () => void;

    const follow = () => {
        stop = createChatClient('7').followAnswer(CONVERSATION_ID, RUNNING_ANSWER, {
            onConnection: (isConnected) => connections.push(isConnected),
            onError: (error) => errors.push(error),
            onMessage: (message) => messages.push(message),
        });
    };

    const snapshot = (text = '') => FakeEventSource.last.emit('snapshot', {message: {...RUNNING_ANSWER, text}});

    const store = (message: Partial<ChatMessageI>) => {
        server.answers.conversation = () =>
            Response.json({id: CONVERSATION_ID, messages: [{...RUNNING_ANSWER, ...message}]});
    };

    beforeEach(() => {
        vi.useFakeTimers();

        connections = [];
        errors = [];
        messages = [];
        server = createFakeChatServer();
        stop = () => undefined;

        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('fetch', server.fetchMock);
    });

    afterEach(() => {
        stop();

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('takes a new request of a snapshot and never opens a closed one again', async () => {
        follow();

        const emitRequests = (state: 'ANSWERED' | 'APPROVED' | 'OPEN') =>
            FakeEventSource.last.emit('snapshot', {
                message: {...RUNNING_ANSWER, requests: [{...APPROVAL, state}], text: 'It is'},
            });

        emitRequests('OPEN');
        emitRequests('APPROVED');
        emitRequests('OPEN');
        snapshot('It is');

        expect(messages.map(({requests}) => requests?.[0].state)).toEqual(['OPEN', 'APPROVED']);
    });

    it('takes a request that was opened again from the conversation', async () => {
        follow();

        const emitRequests = (state: 'APPROVED' | 'OPEN') =>
            FakeEventSource.last.emit('snapshot', {
                message: {...RUNNING_ANSWER, requests: [{...APPROVAL, state}], text: 'It is'},
            });

        store({requests: [{...APPROVAL, state: 'OPEN'}], text: 'It is'});

        emitRequests('APPROVED');
        emitRequests('OPEN');

        await vi.advanceTimersByTimeAsync(0);

        expect(messages.map(({requests}) => requests?.[0].state)).toEqual(['APPROVED', 'OPEN']);
    });

    it('goes on with the text after a snapshot it did not take', async () => {
        follow();

        snapshot('It is');
        snapshot('It');

        FakeEventSource.last.emit('text', {offset: 2, text: ' is 42'});

        expect(messages.at(-1)?.text).toBe('It is 42');
    });

    it('knows all recorded chats', () => {
        expect(RECORDED_CHATS.length).toBeGreaterThanOrEqual(7);
    });

    it.each(RECORDED_CHATS)('gives the stored final text of $name', ({recordedChat}) => {
        follow();

        for (const {data, event} of recordedChat.stream) {
            FakeEventSource.last.emit(event, data);
        }

        const {endReason, state, text} = recordedChat;

        expect(messages.at(-1)).toMatchObject({endReason, state, text});
        expect(FakeEventSource.instances).toHaveLength(1);
        expect(FakeEventSource.last.isClosed).toBe(true);
        expect(errors).toEqual([]);
    });

    it.each(RECORDED_CHATS)('gives the stored final text of $name with a cut at each event', async ({recordedChat}) => {
        const {endReason, state, stream, text} = recordedChat;

        for (let cut = 1; cut < stream.length; cut++) {
            let writtenText = '';

            follow();

            for (const {data, event} of stream.slice(0, cut)) {
                FakeEventSource.last.emit(event, data);

                writtenText += event === 'text' ? data.text : '';
            }

            store({text: writtenText});

            FakeEventSource.last.fail();

            await vi.advanceTimersByTimeAsync(1000);

            snapshot(writtenText);

            expect(messages.at(-1)?.text).toBe(writtenText);

            for (const {data, event} of stream.slice(Math.max(cut, 1))) {
                FakeEventSource.last.emit(event, data);
            }

            expect(messages.at(-1)).toMatchObject({endReason, state, text});
        }
    });

    it('asks for a snapshot after a gap', () => {
        follow();
        snapshot('One');

        const firstStream = FakeEventSource.last;

        firstStream.emit('text', {offset: 7, text: 'three'});

        expect(firstStream.isClosed).toBe(true);
        expect(messages.at(-1)?.text).toBe('One');

        snapshot('One two three');

        expect(messages.at(-1)?.text).toBe('One two three');
    });

    it('stops opening the stream when every one has a gap', async () => {
        follow();

        for (let count = 0; count < 4; count++) {
            snapshot('One');

            FakeEventSource.last.emit('text', {offset: 7, text: 'three'});
        }

        await vi.advanceTimersByTimeAsync(20_000);

        expect(FakeEventSource.instances).toHaveLength(4);
        expect(server.getReads()).toHaveLength(5);
    });

    it('ignores a repeated piece and takes the new part of an overlapping one', () => {
        follow();
        snapshot('One');

        FakeEventSource.last.emit('text', {offset: 0, text: 'One'});

        expect(messages).toHaveLength(1);

        FakeEventSource.last.emit('text', {offset: 1, text: 'ne two'});

        expect(messages.at(-1)?.text).toBe('One two');
    });

    it('closes the stream on its first error', async () => {
        follow();

        const stream = FakeEventSource.last;

        stream.fail();

        expect(stream.isClosed).toBe(true);

        await vi.advanceTimersByTimeAsync(999);

        expect(FakeEventSource.instances).toHaveLength(1);

        await vi.advanceTimersByTimeAsync(1);

        expect(FakeEventSource.instances).toHaveLength(2);

        expect(connections).toEqual([false]);
    });

    it('waits longer after each cut until something new comes', async () => {
        follow();

        for (const seconds of [1, 2, 4, 8, 15, 15]) {
            const count = FakeEventSource.instances.length;

            snapshot();

            FakeEventSource.last.fail();

            await vi.advanceTimersByTimeAsync(seconds * 1000 - 1);

            expect(FakeEventSource.instances).toHaveLength(count);

            await vi.advanceTimersByTimeAsync(1);

            expect(FakeEventSource.instances).toHaveLength(count + 1);
        }

        snapshot();

        FakeEventSource.last.emit('text', {offset: 0, text: 'One'});
        FakeEventSource.last.fail();

        const count = FakeEventSource.instances.length;

        await vi.advanceTimersByTimeAsync(1000);

        expect(FakeEventSource.instances).toHaveLength(count + 1);
    });

    it('reads instead of listening when there are too many streams', async () => {
        follow();

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(1000);

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(0);

        store({text: 'One'});

        await vi.advanceTimersByTimeAsync(5000);

        expect(messages.at(-1)?.text).toBe('One');
        expect(connections.at(-1)).toBe(true);

        store({state: 'COMPLETED', text: 'One two'});

        await vi.advanceTimersByTimeAsync(5000);

        expect(messages.at(-1)).toMatchObject({state: 'COMPLETED', text: 'One two'});

        const readCount = server.getReads().length;

        await vi.advanceTimersByTimeAsync(30_000);

        expect(server.getReads()).toHaveLength(readCount);
        expect(FakeEventSource.instances).toHaveLength(2);
    });

    it('opens the stream again after some reads', async () => {
        follow();

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(1000);

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(24_000);

        expect(FakeEventSource.instances).toHaveLength(2);

        await vi.advanceTimersByTimeAsync(6000);

        expect(FakeEventSource.instances).toHaveLength(3);

        const readCount = server.getReads().length;

        snapshot('One');

        await vi.advanceTimersByTimeAsync(20_000);

        expect(server.getReads()).toHaveLength(readCount);
        expect(connections.at(-1)).toBe(true);
    });

    it('does not take an older text from the conversation', async () => {
        follow();
        snapshot('One two three');
        store({text: 'One'});

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(500);

        expect(server.getReads()).toHaveLength(1);
        expect(messages.at(-1)?.text).toBe('One two three');
    });

    it.each(['done', 'snapshot'])('ends its own answer when the stream has a later one (%s)', async (name) => {
        follow();

        const ownAnswer = {...RUNNING_ANSWER, state: 'COMPLETED' as const, text: 'Mine'};
        const laterAnswer = {...RUNNING_ANSWER, id: 'm4', text: 'Other'};

        server.answers.conversation = () => Response.json({id: CONVERSATION_ID, messages: [ownAnswer, laterAnswer]});

        FakeEventSource.last.emit(name, {message: laterAnswer});

        await vi.advanceTimersByTimeAsync(0);

        expect(messages).toEqual([ownAnswer]);
        expect(FakeEventSource.last.isClosed).toBe(true);
    });

    it('takes an answer that ended while the stream was cut from the conversation', async () => {
        follow();
        snapshot('One');
        store({state: 'COMPLETED', text: 'One two'});

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(20_000);

        expect(messages.at(-1)).toMatchObject({state: 'COMPLETED', text: 'One two'});
        expect(FakeEventSource.instances).toHaveLength(1);
    });

    it('opens the stream again when nothing came for a long time', async () => {
        follow();
        snapshot('One');

        await vi.advanceTimersByTimeAsync(30_000);

        FakeEventSource.last.emit('working', {});

        await vi.advanceTimersByTimeAsync(44_000);

        expect(FakeEventSource.instances).toHaveLength(1);

        await vi.advanceTimersByTimeAsync(2000);

        expect(FakeEventSource.instances).toHaveLength(2);
    });

    it('reads the conversation soon when a host holds the stream back', async () => {
        follow();
        store({text: 'One'});

        await vi.advanceTimersByTimeAsync(10_000);

        expect(messages.at(-1)?.text).toBe('One');

        await vi.advanceTimersByTimeAsync(11_000);

        store({text: 'One two'});

        await vi.advanceTimersByTimeAsync(5000);

        expect(messages.at(-1)?.text).toBe('One two');
        expect(FakeEventSource.instances).toHaveLength(2);
    });

    it.each([
        ['an ended session', () => new Response(null, {status: 401})],
        ['lost access', () => toProblem(403, 'ACCESS_DENIED')],
        ['an app that was switched off', () => toProblem(403, 'APP_DISABLED')],
        ['a deleted conversation', () => toProblem(404, 'APP_CONVERSATION_NOT_FOUND')],
    ])('ends with %s', async (_, answer) => {
        follow();
        snapshot();

        server.answers.conversation = answer;

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(errors).toHaveLength(1);
        expect(FakeEventSource.instances).toHaveLength(1);
        expect(server.getReads()).toHaveLength(1);
    });

    it('goes on when the server cannot be reached', async () => {
        follow();
        snapshot('One');

        server.answers.conversation = () => Promise.reject(new TypeError('Failed to fetch'));

        FakeEventSource.last.fail();

        await vi.advanceTimersByTimeAsync(1000);

        expect(errors).toEqual([]);
        expect(FakeEventSource.instances).toHaveLength(2);
    });

    it('asks and tells nothing more when it is stopped', async () => {
        follow();
        snapshot('One');

        FakeEventSource.last.fail();

        const count = messages.length;

        stop();

        await vi.advanceTimersByTimeAsync(60_000);

        expect(messages).toHaveLength(count);
        expect(FakeEventSource.instances).toHaveLength(1);
        expect(errors).toEqual([]);
    });
});

describe('createChatClient', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('uses the routes of the app and the token', async () => {
        const server = createFakeChatServer();

        document.cookie = 'XSRF-TOKEN=token1';

        vi.stubGlobal('fetch', server.fetchMock);

        const client = createChatClient('7');

        await client.getChat('helper');
        await client.sendMessage('helper', CONVERSATION_ID, {fileIds: ['f1'], id: 'c1', text: 'Hello'});
        await client.stopAnswer(CONVERSATION_ID);

        const base = '/api/automation/internal/bytechef-app-instances/7';

        expect(server.fetchMock.mock.calls.map(([url]) => url)).toEqual([
            `${base}/agents/helper/chat`,
            `${base}/agents/helper/conversations/${CONVERSATION_ID}/messages`,
            `${base}/conversations/${CONVERSATION_ID}/stop`,
        ]);
        expect(server.fetchMock.mock.calls[1][1]).toMatchObject({
            body: '{"clientMessageId":"c1","fileIds":["f1"],"text":"Hello"}',
            headers: {'X-XSRF-TOKEN': 'token1'},
            method: 'POST',
        });

        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
    });

    it('tells an ended session apart', async () => {
        const server = createFakeChatServer();

        server.answers.chat = () => new Response(null, {status: 401});

        vi.stubGlobal('fetch', server.fetchMock);

        await expect(createChatClient('7').getChat('helper')).rejects.toBeInstanceOf(SessionEndedError);
    });
});
