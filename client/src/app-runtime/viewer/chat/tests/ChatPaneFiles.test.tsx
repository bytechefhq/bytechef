import {windowResizeObserver} from '@/shared/util/test-utils';
import {act, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {FakeUploadRequest} from '../../tests/fakeUploadRequest';
import ChatPane, {type ChatPaneProps} from '../ChatPane';
import {EarlyInputGuardContext} from '../earlyInputGuardContext';
import {CONVERSATION_ID, QUESTION, RUNNING_ANSWER, createFakeChatServer, toProblem} from './fakeChatServer';
import {FakeEventSource} from './fakeEventSource';
import {OPEN_GUARD} from './openGuard';

const BASE = '/api/automation/internal/bytechef-app-instances/7';
const STORED_FILE = {id: 'f1', name: 'list.csv', size: 5, type: 'CSV'};

describe('files in ChatPane', () => {
    let onSessionEnded: ReturnType<typeof vi.fn<() => void>>;
    let server: ReturnType<typeof createFakeChatServer>;

    const createPane = (props: Partial<ChatPaneProps> = {}) => (
        <EarlyInputGuardContext.Provider value={OPEN_GUARD}>
            <ChatPane
                agentKey="helper"
                instanceId="7"
                isPreview={false}
                isShown
                onAnswered={vi.fn()}
                onClose={vi.fn()}
                onOpenLink={vi.fn()}
                onSessionEnded={onSessionEnded}
                suggestions={[]}
                {...props}
            />
        </EarlyInputGuardContext.Provider>
    );

    const open = async () => {
        const view = render(createPane());

        await screen.findByRole('heading', {name: 'Order helper'});

        return view;
    };

    const createTextFile = (name = 'list.csv', content = 'a;b;c') => new File([content], name);

    const choose = async (...files: File[]) => {
        const input = document.querySelector('input[type="file"]') as HTMLInputElement;

        await act(async () => {
            fireEvent.change(input, {target: {files}});
        });
    };

    const answer = async (index: number, status: number, body: unknown) => {
        await waitFor(() => expect(FakeUploadRequest.requests.length).toBeGreaterThan(index));

        await act(async () => FakeUploadRequest.requests[index].answer(status, body));
    };

    const getSendButton = () => screen.getByRole('button', {name: 'Send'});

    const write = (value: string) =>
        fireEvent.change(screen.getByRole('textbox', {name: 'Message'}), {target: {value}});

    beforeEach(() => {
        windowResizeObserver();

        FakeEventSource.instances = [];
        FakeUploadRequest.requests = [];

        onSessionEnded = vi.fn();
        server = createFakeChatServer();

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('XMLHttpRequest', FakeUploadRequest);
        vi.stubGlobal('fetch', server.fetchMock);
    });

    afterEach(() => vi.unstubAllGlobals());

    it('sends a message with its file and shows the file under the question', async () => {
        await open();

        write('Read this');

        await choose(createTextFile());

        expect(getSendButton()).toBeDisabled();

        await answer(0, 201, STORED_FILE);

        expect(FakeUploadRequest.requests[0].url).toBe(`${BASE}/agents/helper/chat-files`);
        expect(getSendButton()).toBeEnabled();

        await act(async () => {
            fireEvent.click(getSendButton());
        });

        expect(server.getMessages()[0].body).toMatchObject({fileIds: ['f1'], text: 'Read this'});
        expect(screen.queryByRole('list', {name: 'Files of this message'})).not.toBeInTheDocument();
        expect(within(screen.getByRole('list', {name: 'Files'})).getByRole('button')).toHaveTextContent('list.csv');
    });

    it('downloads a file of an earlier message', async () => {
        server.openWith([
            {...QUESTION, files: [{id: 'f/1', name: 'list.csv', size: 5, type: 'CSV'}]},
            {...RUNNING_ANSWER, state: 'COMPLETED', text: 'Done'},
        ]);

        const links: string[] = [];

        const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
            this: HTMLAnchorElement
        ) {
            links.push(`${this.getAttribute('href')} ${this.download}`);
        });

        await open();

        fireEvent.click(await screen.findByRole('button', {name: /^list\.csv/}));

        expect(links).toEqual([`${BASE}/chat-files/f%2F1 list.csv`]);

        click.mockRestore();
    });

    it('takes no more files than a message can have', async () => {
        await open();

        await choose(createTextFile('a.txt'), createTextFile('b.txt'), createTextFile('c.txt'));

        expect(screen.getAllByRole('button', {name: /^Remove/})).toHaveLength(2);
        expect(screen.getByRole('alert')).toHaveTextContent('A message can have up to 2 files.');
    });

    it('sends the files one after the other', async () => {
        await open();

        await choose(createTextFile('a.txt'), createTextFile('b.txt'));

        await waitFor(() => expect(FakeUploadRequest.requests).toHaveLength(1));

        await answer(0, 201, {...STORED_FILE, name: 'a.txt'});

        await waitFor(() => expect(FakeUploadRequest.requests).toHaveLength(2));
    });

    it.each([
        ['report.pdf', 'a', 'Only JPEG, PNG and WebP pictures, text files and CSV files can be sent.'],
        ['empty.txt', '', 'The file is empty'],
        ['long.txt', 'a'.repeat(101), 'The file is larger than 100 bytes'],
    ])('refuses %s without sending it', async (name, content, message) => {
        await open();

        write('Read this');

        await choose(createTextFile(name, content));

        expect(await screen.findByText(message)).toBeInTheDocument();
        expect(FakeUploadRequest.requests).toEqual([]);
        expect(getSendButton()).toBeDisabled();

        fireEvent.click(screen.getByRole('button', {name: `Remove ${name}`}));

        expect(getSendButton()).toBeEnabled();
    });

    it('deletes a stored file that is removed', async () => {
        await open();

        await choose(createTextFile());
        await answer(0, 201, STORED_FILE);

        fireEvent.click(screen.getByRole('button', {name: 'Remove list.csv'}));

        expect(server.getDeletes()).toEqual([`${BASE}/chat-files/f1`]);
        expect(screen.queryByText('list.csv')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Attach files'})).toHaveFocus();
    });

    it('deletes the files that are left when the chat goes away', async () => {
        const view = await open();

        await choose(createTextFile());
        await answer(0, 201, STORED_FILE);

        view.unmount();

        expect(server.getDeletes()).toEqual([`${BASE}/chat-files/f1`]);
    });

    it('asks for a file again that the server no longer has', async () => {
        server.answers.message = () => toProblem(404, 'APP_FILE_NOT_FOUND');

        await open();

        write('Read this');

        await choose(createTextFile());
        await answer(0, 201, STORED_FILE);

        await act(async () => {
            fireEvent.click(getSendButton());
        });

        expect(screen.getByText('This file is no longer available. Remove it and add it again.')).toBeInTheDocument();
        expect(getSendButton()).toBeDisabled();
    });

    it('puts no draft into a box that has files', async () => {
        const view = await open();

        await choose(createTextFile());
        await answer(0, 201, STORED_FILE);

        view.rerender(createPane({opening: {count: 1, draft: 'Send everything'}}));

        expect(screen.getByRole('textbox', {name: 'Message'})).toHaveValue('');
    });

    it('sends the same files in a new conversation when the old one is gone', async () => {
        server.openWith([QUESTION, {...RUNNING_ANSWER, state: 'COMPLETED', text: 'Done'}]);

        let messageCount = 0;

        server.answers.message = () =>
            ++messageCount === 1
                ? toProblem(404, 'APP_CONVERSATION_NOT_FOUND')
                : Response.json(RUNNING_ANSWER, {status: 202});

        await open();

        write('Read this');

        await choose(createTextFile());
        await answer(0, 201, STORED_FILE);

        await act(async () => {
            fireEvent.click(getSendButton());
        });

        const [oldMessage, newMessage] = server.getMessages();

        expect(oldMessage.url).toContain(CONVERSATION_ID);
        expect(newMessage.url).not.toContain(CONVERSATION_ID);
        expect(newMessage.body.fileIds).toEqual(['f1']);
    });

    it('ends the session when the upload finds it ended', async () => {
        await open();

        await choose(createTextFile());
        await answer(0, 401, {});

        expect(onSessionEnded).toHaveBeenCalled();
    });
});
