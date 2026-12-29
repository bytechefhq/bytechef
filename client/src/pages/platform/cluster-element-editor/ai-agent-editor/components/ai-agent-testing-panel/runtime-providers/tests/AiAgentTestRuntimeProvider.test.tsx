import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {TEST_RUN_ENDED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import ApprovalRequestMessage, {
    ApprovalRequestDataI,
} from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {useSSE} from '@/shared/hooks/useSSE';
import {clearTestRunStops} from '@/shared/util/createTestRunStop';
import {AppendMessage, DataMessagePartProps, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode, StrictMode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useAiAgentTestingChatStore, useTestingModeStore} from '../../../../stores';
import AiAgentTestingPanel from '../../AiAgentTestingPanel';
import AiAgentTestRuntimeProvider from '../AiAgentTestRuntimeProvider';

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowDataStore', () => ({
    default: vi.fn((selector) => selector({workflow: {id: 'workflow-1'}})),
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowEditorStore', () => ({
    default: vi.fn((selector) => selector({rootClusterElementNodeData: {workflowNodeName: 'aiAgent_1'}})),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 1})),
}));

vi.mock('@/shared/hooks/useSSE', () => ({
    useSSE: vi.fn(() => ({
        close: vi.fn(),
        connectionState: 'CLOSED',
        data: null,
        error: null,
        errorStatus: null,
    })),
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/mutations/platform/resumeJobs.mutations')>()),
    useResumeJobMutation: () => ({mutateAsync: vi.fn()}),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), warning: vi.fn()},
}));

vi.mock('../../AiAgentTestingPanelThread', () => ({
    Thread: () => null,
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    CompositeAttachmentAdapter: vi.fn(),
    SimpleImageAttachmentAdapter: vi.fn(),
    SimpleTextAttachmentAdapter: vi.fn(),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

const ATTACHMENTS = [
    {
        content: [{image: 'data:image/png;base64,AAAA', type: 'image'}],
        id: 'cat.png',
        name: 'cat.png',
        status: {type: 'complete'},
        type: 'image',
    },
];

const AI_AGENT_TESTS_URL = '/api/platform/internal/ai-agent-tests';

function getRuntimeOptions() {
    return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
        isRunning: boolean;
        onCancel: () => Promise<void>;
        onEdit: (message: AppendMessage) => Promise<void>;
        onNew: (message: AppendMessage) => Promise<void>;
        onReload: (parentId: string | null) => Promise<void>;
    };
}

function getSSEOptions() {
    return vi.mocked(useSSE).mock.lastCall![1]!;
}

function createTextMessage(text: string) {
    return {content: [{text, type: 'text'}]} as unknown as AppendMessage;
}

function createAttachmentMessage(text: string) {
    return {...createTextMessage(text), attachments: ATTACHMENTS} as unknown as AppendMessage;
}

describe('AiAgentTestRuntimeProvider', () => {
    beforeEach(() => {
        clearTestRunStops();

        vi.stubGlobal(
            'fetch',
            vi.fn(async () => new Response(null, {status: 200}))
        );

        vi.mocked(useSSE).mockReturnValue({
            close: vi.fn(),
            connectionState: 'CLOSED',
            data: null,
            error: null,
            errorStatus: null,
        });

        useAiAgentTestingChatStore.setState({conversationId: 'conversation-1', messages: []});
        useTestingModeStore.setState({jobKey: null});
    });

    afterEach(async () => {
        await act(async () => cleanup());

        vi.restoreAllMocks();
        vi.clearAllMocks();
        vi.unstubAllGlobals();
    });

    it('replaces the streamed text with the final result when no question was asked', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.stream('Hel');
            getSSEOptions().eventHandlers!.result('Hello there.');
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(JSON.stringify(messages[messages.length - 1].content)).toContain('Hello there.');
    });

    it('stops running when the stream ends', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().onClose!();
        });

        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(vi.mocked(useSSE).mock.lastCall![0]).toBeNull();
    });

    it('tells the user the response ended unexpectedly when the stream ends without any event', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().onClose!();
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(messages[messages.length - 1]).toMatchObject({
            role: 'assistant',
            status: {error: 'The response ended unexpectedly.'},
        });
    });

    it('keeps the streamed answer when the stream ends after it', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.stream('Hello there.');
        });

        act(() => {
            getSSEOptions().onClose!();
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(messages[messages.length - 1]).not.toHaveProperty('status');
    });

    it.each([
        ['approval_request', {formTitle: 'No resume id'}, 'The agent requested an approval in an unexpected format.'],
        ['ask_user_question', {questions: 'not a list'}, 'The agent asked a question in an unexpected format.'],
    ])('shows an error and stops the run when the %s event is malformed', async (eventName, data, errorMessage) => {
        const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);
        const fetchMock = vi.fn(async () => new Response(null, {status: 200}));

        vi.stubGlobal('fetch', fetchMock);

        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Pick a color'));
        });

        act(() => {
            const {eventHandlers} = getSSEOptions();

            eventHandlers!.start({testId: '42'});
            eventHandlers![eventName](data);
            eventHandlers!.suspended({jobId: '42'});
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(messages[messages.length - 1]).toMatchObject({
            role: 'assistant',
            status: {error: errorMessage},
        });
        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(fetchMock).toHaveBeenCalledExactlyOnceWith(`${AI_AGENT_TESTS_URL}/42/stop`, {
            keepalive: true,
            method: 'POST',
        });
        expect(consoleErrorSpy).toHaveBeenCalledWith(`Received malformed ${eventName} event:`, data);
    });

    it('stops the run after a reload during the attempts of Stop', async () => {
        vi.useFakeTimers();

        const fetchMock = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));

        vi.stubGlobal('fetch', fetchMock);

        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => getSSEOptions().eventHandlers!.start({testId: '42'}));

        await act(async () => {
            await getRuntimeOptions().onCancel();
        });

        expect(fetchMock).toHaveBeenCalledOnce();

        cleanup();
        vi.clearAllTimers();
        vi.useRealTimers();
        vi.resetModules();

        fetchMock.mockReset().mockResolvedValue(new Response(null, {status: 200}));

        const {resendTestRunStops} = await import('@/shared/util/resendTestRunStops');

        resendTestRunStops();

        await waitFor(() =>
            expect(fetchMock).toHaveBeenCalledExactlyOnceWith(`${AI_AGENT_TESTS_URL}/42/stop`, {
                keepalive: true,
                method: 'POST',
            })
        );
    });

    it.each(['stream', 'result', 'error'])('ignores a %s event after the run paused', async (eventName) => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Pick a color'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.stream('Let me check.');
            getSSEOptions().eventHandlers!.suspended({jobId: '42'});
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        act(() => {
            getSSEOptions().eventHandlers![eventName]('late');
        });

        expect(useAiAgentTestingChatStore.getState().messages).toEqual(messages);
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it('shows the provider message instead of its raw JSON error body', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('hi'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.error(
                '400: {"type":"error","error":{"type":"invalid_request_error","message":"`temperature` is deprecated for this model."},"request_id":"req_1"}'
            );
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(messages[messages.length - 1]).toMatchObject({
            role: 'assistant',
            status: {error: '`temperature` is deprecated for this model.'},
        });
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it.each([
        [500, 'Connection to the AI agent test failed: HTTP 500'],
        [null, 'Connection to the AI agent test failed: Connection error occurred'],
    ])('shows the connection failure and stops running for status %s', async (status, errorMessage) => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().onRequestError!(status, vi.mocked(useSSE).mock.lastCall![0]);
        });

        const {messages} = useAiAgentTestingChatStore.getState();

        expect(messages[messages.length - 1]).toMatchObject({
            role: 'assistant',
            status: {error: errorMessage},
        });
        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(vi.mocked(useSSE).mock.lastCall![0]).toBeNull();
    });

    it('resends the parent user message and drops the old answer when the user refreshes a response', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.result('Old answer');
        });

        await act(async () => {
            await getRuntimeOptions().onReload('__external_store_fallback_0');
        });

        const {messages} = useAiAgentTestingChatStore.getState();
        const streamRequest = vi.mocked(useSSE).mock.lastCall![0]!;

        expect(messages).toHaveLength(2);
        expect(messages[0]).toMatchObject({content: 'Hi', role: 'user'});
        expect(JSON.stringify(messages[1].content)).not.toContain('Old answer');
        expect(streamRequest.url).toBe(AI_AGENT_TESTS_URL);
        expect(JSON.parse(streamRequest.init!.body as string)).toMatchObject({message: 'Hi'});
        expect(getRuntimeOptions().isRunning).toBe(true);
    });

    it('shows a toast and keeps the messages when the message to refresh is not found', async () => {
        render(<AiAgentTestRuntimeProvider>child</AiAgentTestRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            getSSEOptions().eventHandlers!.result('Answer');
        });

        await act(async () => {
            await expect(getRuntimeOptions().onReload(null)).resolves.toBeUndefined();
        });

        expect(toast.error).toHaveBeenCalledWith('Could not resolve the message to refresh');
        expect(useAiAgentTestingChatStore.getState().messages).toHaveLength(2);
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    describe('with a test run server', () => {
        const JOB_ID = '9007199254740993';
        const RESUME_URL = `${AI_AGENT_TESTS_URL}/${JOB_ID}/resume`;
        const STOP_URL = `${AI_AGENT_TESTS_URL}/${JOB_ID}/stop`;

        const APPROVAL_EVENT = {
            channels: [{clusterElementName: 'slack', componentName: 'slack', label: 'Slack'}],
            jobId: JOB_ID,
            resumeId: 'resume-1',
            type: 'approval_request',
        };

        const QUESTION_EVENT = {
            jobId: JOB_ID,
            questions: [{header: 'Color', multiSelect: false, options: [], question: 'Which color?'}],
            resumeId: 'resume-1',
            type: 'ask_user_question',
        };

        let server: ReturnType<typeof createTestRunServer>;

        const queryClient = new QueryClient();

        const Messages = () => {
            const messages = useAiAgentTestingChatStore((state) => state.messages);

            return messages.map((message, index) => (
                <div data-testid={message.role} key={index}>
                    {typeof message.content === 'string'
                        ? message.content
                        : message.content.map((part, partIndex) =>
                              part.type === 'data-approval-request' && 'data' in part ? (
                                  <QueryClientProvider client={queryClient} key={partIndex}>
                                      <MemoryRouter>
                                          <ApprovalRequestMessage
                                              {...(part as unknown as DataMessagePartProps<ApprovalRequestDataI>)}
                                          />
                                      </MemoryRouter>
                                  </QueryClientProvider>
                              ) : (
                                  'text' in part && part.text
                              )
                          )}
                </div>
            ));
        };

        const renderChat = () =>
            render(
                <StrictMode>
                    <AiAgentTestRuntimeProvider>
                        <Messages />
                    </AiAgentTestRuntimeProvider>
                </StrictMode>
            );

        const getMessages = () => useAiAgentTestingChatStore.getState().messages;

        const getErrors = () => getMessages().filter(({status}) => status?.type === 'incomplete');

        const sendMessage = (text: string) =>
            act(async () => {
                await getRuntimeOptions().onNew(createTextMessage(text));
            });

        const cancel = () =>
            act(async () => {
                await getRuntimeOptions().onCancel();
            });

        const waitUntilNotRunning = () => waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

        const startRun = async (testId = JOB_ID) => {
            await act(async () => server.send('start', {testId}));

            await waitFor(() => expect(useTestingModeStore.getState().jobKey).toBe(testId));
        };

        const startPausedRun = async (event: {type: string} = APPROVAL_EVENT) => {
            const view = renderChat();

            await sendMessage('Send it');
            await startRun();

            await act(async () => {
                server.send('stream', 'Let me check.');
                server.send(event.type, event);
                server.send('suspended', {jobId: JOB_ID});
                server.end();
            });

            await waitUntilNotRunning();

            return view;
        };

        const resumeWith = async (result: string) => {
            await act(async () => {
                server.send('start', {resumed: true, testId: JOB_ID});
                server.send('result', result);
                server.end();
            });

            await waitUntilNotRunning();
        };

        const clickButton = (name: string) =>
            act(async () => {
                fireEvent.click(screen.getByRole('button', {name}));
            });

        beforeEach(async () => {
            const actual = await vi.importActual<typeof import('@/shared/hooks/useSSE')>('@/shared/hooks/useSSE');

            vi.mocked(useSSE).mockImplementation(actual.useSSE);

            server = createTestRunServer();

            vi.stubGlobal('fetch', vi.fn(server.fetch));
        });

        afterEach(async () => {
            vi.useRealTimers();

            await act(async () => cleanup());

            vi.mocked(useSSE).mockReset();
        });

        it.each([
            ['an empty entry', [null]],
            ['an entry without options', [{header: 'Color', question: 'Which color?'}]],
            ['an entry with an empty option', [{header: 'Color', options: [null], question: 'Which color?'}]],
            ['an entry without a question', [{header: 'Color', options: []}]],
        ])('shows an error and stops the run when a question has %s', async (_, questions) => {
            vi.spyOn(console, 'error').mockImplementation(() => undefined);

            await startPausedRun({...QUESTION_EVENT, questions} as {type: string});

            expect(getMessages().at(-1)).toMatchObject({
                status: {error: 'The agent asked a question in an unexpected format.'},
            });
            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('sends the text of an answer and says that its attachments are not sent', async () => {
            await startPausedRun(QUESTION_EVENT);

            await act(async () => {
                await getRuntimeOptions().onNew(createAttachmentMessage('Blue'));
            });

            expect(server.streamRequests[1]).toEqual(
                expect.objectContaining({body: {answer: 'Blue'}, url: RESUME_URL})
            );
            expect(toast.warning).toHaveBeenCalledExactlyOnceWith('Attachments are not sent with an answer');
        });

        it('sends the attachments of a new message and resends them when its answer is refreshed', async () => {
            renderChat();

            await act(async () => {
                await getRuntimeOptions().onNew(createAttachmentMessage('Describe it'));
            });

            await startRun();

            await act(async () => {
                server.send('result', 'A cat.');
                server.end();
            });

            await waitUntilNotRunning();

            await act(async () => {
                await getRuntimeOptions().onReload('__external_store_fallback_0');
            });

            expect(server.streamRequests.map(({body}) => [body.message, body.attachments])).toEqual([
                ['Describe it', ATTACHMENTS],
                ['Describe it', ATTACHMENTS],
            ]);
            expect(toast.warning).not.toHaveBeenCalled();
        });

        it('restarts from the message that started the run when it is refreshed after an answered question', async () => {
            await startPausedRun(QUESTION_EVENT);
            await sendMessage('Blue');
            await resumeWith('Blue it is.');

            await act(async () => {
                await getRuntimeOptions().onReload('__external_store_fallback_3');
            });

            expect(server.streamRequests[2]).toMatchObject({body: {message: 'Send it'}, url: AI_AGENT_TESTS_URL});
            expect(getMessages().map(({content, role}) => [role, content])).toEqual([
                ['user', 'Send it'],
                ['assistant', []],
            ]);
        });

        it('restarts from a later message that is not an answer', async () => {
            await startPausedRun(QUESTION_EVENT);
            await sendMessage('Blue');
            await resumeWith('Blue it is.');
            await sendMessage('Thanks');
            await startRun('43');

            await act(async () => {
                server.send('result', 'Welcome.');
                server.end();
            });

            await waitUntilNotRunning();

            await act(async () => {
                await getRuntimeOptions().onReload('__external_store_fallback_5');
            });

            expect(server.streamRequests[3]).toMatchObject({body: {message: 'Thanks'}, url: AI_AGENT_TESTS_URL});
            expect(getMessages()).toHaveLength(7);
        });

        it('shows the card with its channel note as a new message and stops running', async () => {
            await startPausedRun();

            const assistantMessages = screen.getAllByTestId('assistant');

            expect(assistantMessages).toHaveLength(2);
            expect(assistantMessages[0]).toHaveTextContent('Let me check.');
            expect(assistantMessages[1]).toHaveTextContent('Approval requested');
            expect(assistantMessages[1]).toHaveTextContent('In a deployed run, this request also goes to Slack.');
            expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
            expect(getErrors()).toEqual([]);
            expect(server.stoppedUrls).toEqual([]);
        });

        it('keeps an answered form as answered in the chat', async () => {
            const formEvent = {
                ...APPROVAL_EVENT,
                inputs: [{fieldLabel: 'Reason', fieldName: 'reason', fieldType: 6, required: true}],
                requestKind: 'FORM',
            };

            await startPausedRun(formEvent);

            fireEvent.change(screen.getByLabelText(/^Reason/), {target: {value: 'Snow'}});

            await act(async () => {
                fireEvent.click(screen.getByRole('button', {name: 'Send'}));
            });

            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            expect(server.streamRequests[1]).toMatchObject({body: {reason: 'Snow'}, url: RESUME_URL});

            await waitFor(() =>
                expect(JSON.stringify(useAiAgentTestingChatStore.getState().messages)).toContain('"answered":true')
            );

            expect(JSON.stringify(useAiAgentTestingChatStore.getState().messages)).not.toContain('"approved"');
        });

        it('resumes the run and shows its result in a new message', async () => {
            await startPausedRun();
            await clickButton('Approve');

            expect(server.streamRequests).toHaveLength(2);
            expect(server.streamRequests[1]).toMatchObject({body: {approved: true}, url: RESUME_URL});
            expect(getRuntimeOptions().isRunning).toBe(true);

            await resumeWith('Sent it.');

            const assistantMessages = screen.getAllByTestId('assistant');

            expect(assistantMessages).toHaveLength(3);
            expect(assistantMessages[1]).toHaveTextContent('Approved — the workflow is continuing.');
            expect(assistantMessages[1]).not.toHaveTextContent('Sent it.');
            expect(assistantMessages[2]).toHaveTextContent('Sent it.');
        });

        it('sends the next message as the answer to a question', async () => {
            await startPausedRun(QUESTION_EVENT);

            expect(screen.getAllByTestId('assistant')[1]).toHaveTextContent('Which color?');

            await sendMessage('Blue');

            expect(server.streamRequests[1]).toMatchObject({body: {answer: 'Blue'}, url: RESUME_URL});
            expect(getRuntimeOptions().isRunning).toBe(true);

            await resumeWith('Blue it is.');

            expect(server.stoppedUrls).toEqual([]);
            expect(getMessages().map(({role}) => role)).toEqual([
                'user',
                'assistant',
                'assistant',
                'user',
                'assistant',
            ]);
            expect(screen.getAllByTestId('assistant')[2]).toHaveTextContent('Blue it is.');
        });

        it('says that the response ended when the resumed stream closes without an answer', async () => {
            await startPausedRun();
            await clickButton('Approve');

            await act(async () => server.end());

            await waitUntilNotRunning();

            expect(getMessages().at(-1)).toMatchObject({status: {error: 'The response ended unexpectedly.'}});
        });

        it.each([
            [
                403,
                {errorCode: 'TEST_RUN_OWNER_REQUIRED', status: 403},
                'Only the person who started this test run can answer it.',
            ],
            [
                403,
                {errorCode: 'ACCESS_DENIED', status: 403},
                'Failed to submit your decision (HTTP 403). Please try again.',
            ],
            [403, undefined, 'Failed to submit your decision (HTTP 403). Please try again.'],
            [410, undefined, 'This test run has ended or expired. Send the message again.'],
            [500, undefined, 'Failed to submit your decision (HTTP 500). Please try again.'],
        ])('shows a refused decision with status %s and body %j on the card only', async (...refusal) => {
            const [status, problemDetail, errorMessage] = refusal;

            await startPausedRun();

            server.refuseNextStream(status, problemDetail);

            await clickButton('Approve');

            expect(await screen.findByRole('alert')).toHaveTextContent(errorMessage);
            expect(screen.getAllByTestId('assistant')).toHaveLength(2);
            expect(getErrors()).toEqual([]);
            expect(getRuntimeOptions().isRunning).toBe(false);
        });

        it('shows a refused answer once', async () => {
            await startPausedRun(QUESTION_EVENT);

            server.refuseNextStream(410);

            await sendMessage('Blue');
            await waitUntilNotRunning();

            expect(screen.getAllByTestId('assistant')).toHaveLength(3);
            expect(screen.getAllByTestId('assistant')[2]).toHaveTextContent(
                'This test run has ended or expired. Send the message again.'
            );
            expect(getErrors()).toEqual([]);
        });

        it('shows a refused start', async () => {
            renderChat();

            server.refuseNextStream(500);

            await sendMessage('Send it');
            await waitUntilNotRunning();

            expect(getMessages().at(-1)).toMatchObject({
                status: {error: 'Connection to the AI agent test failed: HTTP 500'},
            });
        });

        it('stops a running run on cancel and does not show it as failed', async () => {
            renderChat();

            await sendMessage('Send it');
            await startRun();
            await cancel();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(getErrors()).toEqual([]);
        });

        it('stops a resumed run on cancel', async () => {
            await startPausedRun();
            await clickButton('Approve');
            await screen.findByRole('status');
            await cancel();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(getErrors()).toEqual([]);
        });

        it('stops the paused run once and ends its card on cancel', async () => {
            await startPausedRun();
            await cancel();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
        });

        it('ends the card when it is cancelled while the decision is being sent', async () => {
            await startPausedRun();

            server.holdNextStream();

            await clickButton('Approve');
            await cancel();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(screen.getAllByTestId('assistant')).toHaveLength(2);
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
        });

        it('stops a run cancelled before it started as soon as its id is known', async () => {
            renderChat();

            await sendMessage('First');
            await startRun('41');

            await act(async () => {
                server.send('result', 'Done.');
                server.end();
            });

            await waitUntilNotRunning();
            await sendMessage('Second');
            await cancel();

            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(server.stoppedUrls).toEqual([]);

            await act(async () => server.send('start', {testId: JOB_ID}));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getErrors()).toEqual([]);
        });

        it('leaves a new run alone when the run cancelled before it starts late', async () => {
            renderChat();

            await sendMessage('First');
            await cancel();
            await sendMessage('Second');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            await act(async () => {
                server.send('start', {testId: '42'}, 1);
                server.send('start', {testId: JOB_ID}, 0);
                server.send('stream', 'Late text', 0);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(useTestingModeStore.getState().jobKey).toBe('42');
            expect(getRuntimeOptions().isRunning).toBe(true);

            await act(async () => server.send('stream', 'Second reply', 1));

            expect(await screen.findByText('Second reply')).toBeInTheDocument();
            expect(screen.queryByText(/Late text/)).not.toBeInTheDocument();
            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('stops nothing when a run cancelled before it started never starts', async () => {
            renderChat();

            await sendMessage('Send it');
            await cancel();

            const messages = getMessages();

            await act(async () => {
                server.send('error', 'No connection');
                server.end();
            });

            expect(server.stoppedUrls).toEqual([]);
            expect(getMessages()).toEqual(messages);
            expect(getRuntimeOptions().isRunning).toBe(false);
        });

        it('stops a run whose chat was closed before it started', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');

            unmount();

            expect(server.stoppedUrls).toEqual([]);

            await act(async () => server.send('start', {testId: JOB_ID}));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(useTestingModeStore.getState().jobKey).toBeNull();
        });

        it('does not stop an earlier run when the start of the cancelled one fails', async () => {
            renderChat();

            await sendMessage('First');
            await startRun('41');

            await act(async () => {
                server.send('result', 'Done.');
                server.end();
            });

            await waitUntilNotRunning();
            await sendMessage('Second');

            await act(async () => {
                server.send('error', 'No connection');
                server.end();
            });

            await waitUntilNotRunning();
            await cancel();

            expect(getMessages().at(-1)).toMatchObject({status: {error: 'No connection'}});
            expect(server.stoppedUrls).toEqual([]);
        });

        it('stops the paused run and ends its card when a new message is sent', async () => {
            await startPausedRun();
            await sendMessage('Never mind');

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests[1]).toMatchObject({body: {message: 'Never mind'}, url: AI_AGENT_TESTS_URL});
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();
            expect(getRuntimeOptions().isRunning).toBe(true);
        });

        it('stops the paused run when a message is edited', async () => {
            await startPausedRun(QUESTION_EVENT);

            await act(async () => {
                await getRuntimeOptions().onEdit({
                    ...createTextMessage('Send it now'),
                    parentId: null,
                } as unknown as AppendMessage);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests[1]).toMatchObject({body: {message: 'Send it now'}, url: AI_AGENT_TESTS_URL});
            expect(getMessages().map(({content, role}) => [role, content])).toEqual([
                ['user', 'Send it now'],
                ['assistant', []],
            ]);
        });

        it('stops the working run when its message is edited', async () => {
            renderChat();

            await sendMessage('Send it');
            await startRun();

            await act(async () => {
                await getRuntimeOptions().onEdit({
                    ...createTextMessage('Send it later'),
                    parentId: null,
                } as unknown as AppendMessage);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(getRuntimeOptions().isRunning).toBe(true);
            expect(server.streamRequests).toHaveLength(2);

            await startRun('42');

            await act(async () => {
                server.send('stream', 'Late text', 0);
                server.send('stream', 'Sending it later.', 1);
            });

            await screen.findByText('Sending it later.');

            expect(screen.getByTestId('user')).toHaveTextContent(/^Send it later$/);
            expect(screen.getByTestId('assistant')).toHaveTextContent(/^Sending it later\.$/);
            expect(useTestingModeStore.getState().jobKey).toBe('42');
            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('drops the chat from an edited later message on', async () => {
            renderChat();

            for (const [text, testId] of [
                ['First', '41'],
                ['Second', '42'],
            ]) {
                await sendMessage(text);
                await startRun(testId);

                await act(async () => {
                    server.send('result', `${text} answer`);
                    server.end();
                });

                await waitUntilNotRunning();
            }

            await act(async () => {
                await getRuntimeOptions().onEdit({
                    ...createTextMessage('Second edited'),
                    parentId: '__external_store_fallback_1',
                } as unknown as AppendMessage);
            });

            expect(getMessages().map(({content, role}) => [role, content])).toEqual([
                ['user', 'First'],
                ['assistant', [{text: 'First answer', type: 'text'}]],
                ['user', 'Second edited'],
                ['assistant', []],
            ]);
        });

        it('stops the paused run and resends the user message when the card is refreshed', async () => {
            await startPausedRun();

            await act(async () => {
                await getRuntimeOptions().onReload('__external_store_fallback_1');
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests[1]).toMatchObject({body: {message: 'Send it'}, url: AI_AGENT_TESTS_URL});
            expect(getMessages()).toHaveLength(2);
        });

        it('keeps the conversation id across messages', async () => {
            renderChat();

            await sendMessage('First');
            await startRun();

            await act(async () => {
                server.send('result', 'Done.');
                server.end();
            });

            await waitUntilNotRunning();
            await sendMessage('Second');

            expect(server.streamRequests.map(({body}) => body.conversationId)).toEqual([
                'conversation-1',
                'conversation-1',
            ]);
        });

        it('stops the paused run once when the chat is closed and shows its card as ended afterwards', async () => {
            const {unmount} = await startPausedRun();

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

            renderChat();

            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('stops the paused run once when the page is left', async () => {
            const {unmount} = await startPausedRun();

            await act(async () => void window.dispatchEvent(new Event('pagehide')));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

            unmount();

            expect(server.stoppedUrls).toHaveLength(1);
        });

        describe.each([
            ['a started run', undefined],
            ['an approved run', APPROVAL_EVENT],
            ['an answered run', QUESTION_EVENT],
        ])('when the connection of %s is lost', (_, pauseEvent) => {
            const startWorkingRun = async () => {
                if (!pauseEvent) {
                    const view = renderChat();

                    await sendMessage('Send it');
                    await startRun();

                    return view;
                }

                const view = await startPausedRun(pauseEvent);

                if (pauseEvent === APPROVAL_EVENT) {
                    await clickButton('Approve');
                } else {
                    await sendMessage('Blue');
                }

                await waitFor(() => expect(server.streamRequests).toHaveLength(2));
                await act(async () => server.send('start', {resumed: true, testId: JOB_ID}));

                return view;
            };

            describe.each([
                [
                    'by a network error',
                    () => server.breakStream(),
                    'Connection to the AI agent test failed: Connection error occurred',
                ],
                ['by the end of its stream', () => server.end(), 'The response ended unexpectedly.'],
            ])('%s', (_, loseConnection, error) => {
                it.each([
                    ['the chat is cancelled', () => cancel()],
                    ['the chat is closed', async (view: ReturnType<typeof render>) => view.unmount()],
                    ['the next message is sent', () => sendMessage('Next')],
                    ['the page is left', async () => act(async () => void window.dispatchEvent(new Event('pagehide')))],
                ])('stops it once when %s', async (_, endChat) => {
                    const view = await startWorkingRun();

                    await act(async () => loseConnection());
                    await waitUntilNotRunning();

                    expect(getMessages().at(-1)).toMatchObject({status: {error}});
                    expect(server.stoppedUrls).toEqual([]);

                    await endChat(view);

                    await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

                    view.unmount();

                    expect(server.stoppedUrls).toHaveLength(1);
                });
            });
        });

        it('leaves the next run alone when the stop of a lost run is answered late', async () => {
            renderChat();

            await sendMessage('Send it');
            await startRun();
            await act(async () => server.breakStream());
            await waitUntilNotRunning();

            server.holdStops();

            await sendMessage('Next');
            await startRun('42');
            await act(async () => server.releaseStops());
            await act(async () => server.send('stream', 'Next answer.'));

            await screen.findByText('Next answer.');

            expect(server.stoppedUrls).toEqual([STOP_URL]);
            expect(server.streamRequests[1].disconnected).toBeUndefined();
            expect(getRuntimeOptions().isRunning).toBe(true);
            expect(useTestingModeStore.getState().jobKey).toBe('42');
        });

        it('stops nothing when the connection is lost before the run started', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');
            await act(async () => server.breakStream());
            await waitUntilNotRunning();

            unmount();

            expect(server.stoppedUrls).toEqual([]);
        });

        it('stops a running run once when the chat is closed', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');
            await startRun();

            expect(server.stoppedUrls).toEqual([]);

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('stops a running run once when the testing mode is reset before the chat is closed', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');
            await startRun();

            act(() => useTestingModeStore.getState().resetTestingMode());

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('stops a resumed run once when the testing mode is reset before its stream starts', async () => {
            const {unmount} = await startPausedRun();

            await clickButton('Approve');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));
            await screen.findByRole('status');

            act(() => useTestingModeStore.getState().resetTestingMode());

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('stops nothing when the testing mode is reset after the run finished', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');
            await startRun();

            await act(async () => {
                server.send('result', 'Sent it.');
                server.end();
            });

            await waitUntilNotRunning();

            act(() => useTestingModeStore.getState().resetTestingMode());

            unmount();

            expect(server.stoppedUrls).toEqual([]);
        });

        it('stops a resumed run once when the chat is closed', async () => {
            const {unmount} = await startPausedRun();

            await clickButton('Approve');
            await screen.findByRole('status');

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('stops nothing when the chat of a finished run is closed or opened again', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');
            await startRun();

            await act(async () => {
                server.send('result', 'Sent it.');
                server.end();
            });

            await waitUntilNotRunning();

            unmount();
            renderChat();

            expect(server.stoppedUrls).toEqual([]);
        });

        it.each(['paused', 'running'])(
            'stops the %s run once and starts a new conversation on reset',
            async (runState) => {
                useTestingModeStore.setState({isTestingAgent: true});

                render(
                    <StrictMode>
                        <TooltipProvider>
                            <AiAgentTestingPanel />
                        </TooltipProvider>
                    </StrictMode>
                );

                await sendMessage('Send it');
                await startRun();

                if (runState === 'paused') {
                    await act(async () => {
                        server.send(APPROVAL_EVENT.type, APPROVAL_EVENT);
                        server.send('suspended', {jobId: JOB_ID});
                        server.end();
                    });

                    await waitUntilNotRunning();
                }

                await act(async () => {
                    fireEvent.click(screen.getAllByRole('button')[0]);
                });

                await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
                expect(getMessages()).toEqual([]);

                await sendMessage('Hello again');

                const [firstConversationId, secondConversationId] = server.streamRequests.map(
                    ({body}) => body.conversationId
                );

                expect(firstConversationId).toBe('conversation-1');
                expect(secondConversationId).toEqual(expect.any(String));
                expect(secondConversationId).not.toBe('conversation-1');
                expect(server.stoppedUrls).toHaveLength(1);
            }
        );

        it.each([
            ['gets no answer', new TypeError('Failed to fetch'), 4],
            ['is answered with a server error', 500, 4],
            ['is refused', 404, 1],
        ])('says once that a run could not be stopped when the request %s', async (_, failure, attempts) => {
            vi.spyOn(console, 'error').mockImplementation(() => undefined);
            server.failStops(failure);

            const {unmount} = renderChat();

            await sendMessage('Send it');
            await startRun();

            vi.useFakeTimers();

            unmount();

            await vi.advanceTimersByTimeAsync(60000);

            expect(server.stoppedUrls).toEqual(Array(attempts).fill(STOP_URL));
            expect(toast.error).toHaveBeenCalledExactlyOnceWith(
                'Failed to stop the test run. It may still be running.'
            );
        });

        it.each([
            ['Approve', 'Approved — the workflow is continuing.'],
            ['Discard', 'Discarded.'],
        ])('still shows the decision of %s after the chat was closed and opened again', async (name, decision) => {
            const {unmount} = await startPausedRun();

            await clickButton(name);
            await screen.findByRole('status');

            unmount();
            renderChat();

            expect(screen.getByRole('status')).toHaveTextContent(decision);
            expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
        });

        it('keeps the tool cards that arrived before the result', async () => {
            renderChat();

            await sendMessage('Send it');
            await startRun();

            await act(async () => {
                server.send('tool_execution', {
                    confidence: null,
                    inputs: {to: 'a@example.com'},
                    output: 'sent',
                    reasoning: null,
                    toolName: 'GMAIL_SEND',
                });
                server.send('result', 'Sent it.');
                server.end();
            });

            await waitUntilNotRunning();

            expect(getMessages().at(-1)!.content).toMatchObject([
                {
                    args: {to: 'a@example.com'},
                    result: {confidence: null, output: 'sent', reasoning: null},
                    toolName: 'GMAIL_SEND',
                },
                {text: 'Sent it.', type: 'text'},
            ]);
        });
    });
});
