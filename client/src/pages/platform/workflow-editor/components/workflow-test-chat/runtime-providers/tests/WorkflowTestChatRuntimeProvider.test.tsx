import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import {TEST_RUN_ENDED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import ApprovalRequestMessage, {
    ApprovalRequestDataI,
} from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {UseWorkflowTestStreamProps, useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {BASE_PATH, WorkflowTestApi, WorkflowTestExecution} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {getTestWorkflowStreamPostRequest} from '@/shared/util/testWorkflow-utils';
import {AppendMessage, DataMessagePartProps, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, cleanup, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode, StrictMode, createRef} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {type MockInstance, afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {
    WorkflowTestChatRuntimeProvider,
    WorkflowTestChatRuntimeProviderHandleI,
} from '../WorkflowTestChatRuntimeProvider';

const hoisted = vi.hoisted(() => ({
    setStreamRequest: vi.fn(),
    setWorkflowIsRunning: vi.fn(),
    streamError: {current: null as string | null},
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/mutations/platform/resumeJobs.mutations')>()),
    useResumeJobMutation: () => ({mutateAsync: vi.fn()}),
}));

vi.mock('@/shared/hooks/useWorkflowTestStream', () => ({
    useWorkflowTestStream: vi.fn(() => ({
        close: vi.fn(),
        error: hoisted.streamError.current,
        getPersistedJobId: vi.fn(),
        persistJobId: vi.fn(),
        setStreamRequest: hoisted.setStreamRequest,
    })),
}));

vi.mock('@/shared/util/testWorkflow-utils', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/util/testWorkflow-utils')>();

    return {
        ...actual,
        getTestWorkflowStreamPostRequest: vi.fn(actual.getTestWorkflowStreamPostRequest),
    };
});

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    AuiConfig: vi.fn(() => ({})),
    CompositeAttachmentAdapter: vi.fn(),
    SimpleImageAttachmentAdapter: vi.fn(),
    SimpleTextAttachmentAdapter: vi.fn(),
    Suggestions: vi.fn(),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

function getRuntimeOptions() {
    return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
        isRunning: boolean;
        onNew: (message: AppendMessage) => Promise<void>;
    };
}

function getStreamProps(): UseWorkflowTestStreamProps {
    return vi.mocked(useWorkflowTestStream).mock.lastCall![0];
}

function createTextMessage(text: string) {
    return {content: [{text, type: 'text'}]} as unknown as AppendMessage;
}

const getPersistedRunKeys = () =>
    Object.keys(localStorage).filter((key) => key.startsWith('bytechef.workflow-test-run.'));

describe('WorkflowTestChatRuntimeProvider', () => {
    beforeEach(() => {
        hoisted.streamError.current = null;

        environmentStore.setState({currentEnvironmentId: 1});
        useWorkflowDataStore.setState({workflow: {id: 'workflow-1', nodeNames: []}});
        useWorkflowEditorStore.setState({
            setWorkflowIsRunning: hoisted.setWorkflowIsRunning,
            workflowTestExecution: undefined,
            workflowTestIsPaused: false,
        });
        useWorkflowTestChatStore.setState({messages: []});
    });

    afterEach(() => {
        vi.clearAllMocks();
    });

    it('starts a test run for each message', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Blue'));
        });

        expect(hoisted.setStreamRequest).toHaveBeenCalledTimes(1);
        expect(hoisted.setWorkflowIsRunning).toHaveBeenCalledWith(true);
        expect(getRuntimeOptions().isRunning).toBe(true);

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({content: '', role: 'assistant'});
    });

    it('shows an error and stops running when the test request cannot be built', async () => {
        const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

        vi.mocked(getTestWorkflowStreamPostRequest).mockImplementationOnce(() => {
            throw new Error('Invalid request');
        });

        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Blue'));
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(hoisted.setStreamRequest).not.toHaveBeenCalled();
        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
        expect(messages[messages.length - 1]).toEqual({
            content: 'Failed to send your message. Please try again.',
            role: 'assistant',
        });

        consoleErrorSpy.mockRestore();
    });

    it('stops running when the stream ends', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Blue'));
        });

        act(() => {
            getStreamProps().onStreamEnd!();
        });

        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
    });

    it('tells the user the response ended unexpectedly when the stream ends without any event', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Blue'));
        });

        act(() => {
            getStreamProps().onStreamEnd!();
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({
            content: 'The response ended unexpectedly.',
            role: 'assistant',
        });
    });

    it('shows the message of an error event in the assistant bubble', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Blue'));
        });

        act(() => {
            getStreamProps().onError!('The model call failed');
            getStreamProps().onStreamEnd!();
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({content: 'The model call failed', role: 'assistant'});
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it('shows the failed task error when the run fails', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Plan an offsite'));
        });

        act(() => {
            getStreamProps().onResult!({
                job: {
                    status: 'FAILED',
                    taskExecutions: [{error: {message: 'Your credit balance is too low'}, workflowTask: {}}],
                },
            } as unknown as WorkflowTestExecution);
            getStreamProps().onStreamEnd!();
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({
            content: 'The run failed: Your credit balance is too low',
            role: 'assistant',
        });
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it('shows a generic message when the run fails without an error message', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Plan an offsite'));
        });

        act(() => {
            getStreamProps().onResult!({
                job: {status: 'FAILED', taskExecutions: []},
            } as unknown as WorkflowTestExecution);
            getStreamProps().onStreamEnd!();
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({content: 'The run failed.', role: 'assistant'});
    });

    it('does not show an error when the run completes', async () => {
        render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            useWorkflowTestChatStore.getState().appendToLastAssistantMessage('Hello');

            getStreamProps().onResult!({
                job: {status: 'COMPLETED', taskExecutions: []},
            } as unknown as WorkflowTestExecution);
            getStreamProps().onStreamEnd!();
        });

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({content: 'Hello', role: 'assistant'});
    });

    it('keeps the streamed text when the stream fails part way', async () => {
        const {rerender} = render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        await act(async () => {
            await getRuntimeOptions().onNew(createTextMessage('Hi'));
        });

        act(() => {
            useWorkflowTestChatStore.getState().appendToLastAssistantMessage('Partial answer');
        });

        hoisted.streamError.current = 'Connection error occurred';

        rerender(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        const {messages} = useWorkflowTestChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({
            content: 'Partial answer\n\nThe request failed: Connection error occurred',
            role: 'assistant',
        });
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it('stops running after each of two consecutive identical stream failures', async () => {
        const {rerender} = render(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

        for (const text of ['Hi', 'Hi again']) {
            await act(async () => {
                await getRuntimeOptions().onNew(createTextMessage(text));
            });

            hoisted.streamError.current = null;

            rerender(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

            expect(getRuntimeOptions().isRunning).toBe(true);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(true);

            hoisted.streamError.current = 'HTTP 500';

            rerender(<WorkflowTestChatRuntimeProvider>child</WorkflowTestChatRuntimeProvider>);

            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);

            const {messages} = useWorkflowTestChatStore.getState();

            expect(messages[messages.length - 1]).toMatchObject({
                content: 'The request failed: HTTP 500',
                role: 'assistant',
            });
        }
    });

    describe('when the run pauses', () => {
        const JOB_ID = '9007199254740993';
        const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';
        const RESUME_URL = `${BASE_PATH}/workflow-tests/${JOB_ID}/resume`;
        const STOP_URL = `${BASE_PATH}/workflow-tests/${JOB_ID}/stop`;

        const APPROVAL_EVENT = {
            channels: [],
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
        let stopWorkflowTestSpy: MockInstance<WorkflowTestApi['stopWorkflowTest']>;

        const queryClient = new QueryClient();

        const Messages = () => {
            const messages = useWorkflowTestChatStore((state) => state.messages);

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

        const renderChat = () => {
            const providerRef = createRef<WorkflowTestChatRuntimeProviderHandleI>();

            const view = render(
                <StrictMode>
                    <WorkflowTestChatRuntimeProvider ref={providerRef}>
                        <Messages />
                    </WorkflowTestChatRuntimeProvider>
                </StrictMode>
            );

            return {...view, providerRef};
        };

        const sendMessage = async (text: string) => {
            await act(async () => {
                await getRuntimeOptions().onNew(createTextMessage(text));
            });
        };

        const pauseRun = async (event: {type: string}) => {
            await act(async () => {
                server.send('job_status', {jobId: JOB_ID, status: 'STOPPED'});
                server.send(event.type, event);
                server.send('suspended', {jobId: JOB_ID});
                server.end();
            });

            await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));
        };

        const startPausedRun = async (event: {type: string} = APPROVAL_EVENT) => {
            const view = renderChat();

            await sendMessage('Send it');

            await act(async () => {
                server.send('start', {jobId: JOB_ID});
                server.send('stream', 'Let me check.');
            });

            await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID));

            await pauseRun(event);

            return view;
        };

        const clickApprove = async () => {
            await act(async () => {
                fireEvent.click(screen.getByRole('button', {name: 'Approve'}));
            });
        };

        beforeEach(async () => {
            const actual = await vi.importActual<typeof import('@/shared/hooks/useWorkflowTestStream')>(
                '@/shared/hooks/useWorkflowTestStream'
            );

            vi.mocked(useWorkflowTestStream).mockImplementation(actual.useWorkflowTestStream);

            server = createTestRunServer();
            stopWorkflowTestSpy = vi.spyOn(WorkflowTestApi.prototype, 'stopWorkflowTest');

            vi.stubGlobal('fetch', vi.fn(server.fetch));

            clearWorkflowTestRunStops();
            localStorage.clear();
        });

        afterEach(async () => {
            vi.useRealTimers();

            await act(async () => cleanup());

            stopWorkflowTestSpy.mockRestore();
            vi.unstubAllGlobals();
        });

        it('asks for a pausable run', async () => {
            renderChat();

            await sendMessage('Send it');

            expect(server.streamRequests[0].body.pausable).toBe(true);
        });

        it('shows the card as a new message after the streamed text and reports no failure', async () => {
            useWorkflowEditorStore.setState({workflowTestNodeStates: {logger_1: {status: 'COMPLETED'}}});

            await startPausedRun();

            const assistantMessages = screen.getAllByTestId('assistant');

            expect(assistantMessages).toHaveLength(2);
            expect(assistantMessages[0]).toHaveTextContent('Let me check.');
            expect(assistantMessages[1]).toHaveTextContent('Approval requested');
            expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
            expect(screen.queryByText(/ended/)).not.toBeInTheDocument();
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
            expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
        });

        it('marks the run as paused and clears the result of an earlier run', async () => {
            useWorkflowEditorStore.setState({
                workflowTestExecution: {job: {id: '1', status: 'COMPLETED'}} as unknown as WorkflowTestExecution,
            });

            await startPausedRun();

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(true);
            expect(useWorkflowEditorStore.getState().workflowTestExecution).toBeUndefined();
        });

        it('is no longer paused once the decision is accepted', async () => {
            await startPausedRun();
            await clickApprove();

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(false);
        });

        it('stays paused when the decision is refused and can be sent again', async () => {
            await startPausedRun();

            server.refuseNextStream(403);

            await clickApprove();
            await screen.findByRole('alert');

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(true);
        });

        it('is no longer paused when the run has expired', async () => {
            await startPausedRun();

            server.refuseNextStream(410);

            await clickApprove();
            await screen.findByRole('alert');

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(false);
        });

        it('is no longer paused when the chat is reset', async () => {
            const {providerRef} = await startPausedRun();

            act(() => providerRef.current!.reset());

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(false);
        });

        it('is no longer paused when the chat is closed', async () => {
            const {unmount} = await startPausedRun();

            unmount();

            expect(useWorkflowEditorStore.getState().workflowTestIsPaused).toBe(false);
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
                expect(JSON.stringify(useWorkflowTestChatStore.getState().messages)).toContain('"answered":true')
            );

            expect(JSON.stringify(useWorkflowTestChatStore.getState().messages)).not.toContain('"approved"');
        });

        it('resumes the run and shows its reply in a new message', async () => {
            await startPausedRun();
            await clickApprove();

            expect(server.streamRequests).toHaveLength(2);
            expect(server.streamRequests[1]).toMatchObject({body: {approved: true}, url: RESUME_URL});
            expect(getRuntimeOptions().isRunning).toBe(true);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(true);

            await act(async () => {
                server.send('start', {jobId: JOB_ID, resumed: true});
                server.send('stream', 'Sent');
            });

            await waitFor(() => expect(screen.getAllByTestId('assistant')).toHaveLength(3));

            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);

            await act(async () => {
                server.send('result', {job: {id: JOB_ID, outputs: {message: 'Sent it.'}, status: 'COMPLETED'}});
            });

            await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

            const assistantMessages = screen.getAllByTestId('assistant');

            expect(assistantMessages[1]).toHaveTextContent('Approved — the workflow is continuing.');
            expect(assistantMessages[1]).not.toHaveTextContent('Sent it.');
            expect(assistantMessages[2]).toHaveTextContent('Sent it.');
        });

        it('says that the response ended when the resumed stream closes without an answer', async () => {
            await startPausedRun();
            await clickApprove();

            await act(async () => server.end());

            await waitFor(() =>
                expect(screen.getAllByTestId('assistant').at(-1)).toHaveTextContent('The response ended unexpectedly.')
            );
        });

        it('shows an expired run on the card only', async () => {
            await startPausedRun();

            server.refuseNextStream(410);

            await clickApprove();

            expect(await screen.findByRole('alert')).toHaveTextContent(
                'This test run has ended or expired. Send the message again.'
            );
            expect(screen.getAllByTestId('assistant')).toHaveLength(2);
            expect(screen.queryByText(/The request failed/)).not.toBeInTheDocument();
            expect(screen.queryByText('Submitting…')).not.toBeInTheDocument();
            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
        });

        it.each([
            [
                {errorCode: 'TEST_RUN_OWNER_REQUIRED', status: 403},
                'Only the person who started this test run can answer it.',
            ],
            [undefined, 'Failed to submit your decision (HTTP 403). Please try again.'],
        ])('names the owner on the card only when the refusal is %j', async (problemDetail, errorMessage) => {
            await startPausedRun();

            server.refuseNextStream(403, problemDetail);

            await clickApprove();

            expect(await screen.findByRole('alert')).toHaveTextContent(errorMessage);
            expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
            expect(screen.getAllByTestId('assistant')).toHaveLength(2);
        });

        it('stops the paused run and ends its card when a new message is sent', async () => {
            await startPausedRun();
            await sendMessage('Never mind');

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests).toHaveLength(2);
            expect(server.streamRequests[1].url).toContain('/workflows/workflow-1/tests');
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();
            expect(getRuntimeOptions().isRunning).toBe(true);
        });

        it('sends the next message as the answer to a question and shows the reply', async () => {
            await startPausedRun(QUESTION_EVENT);

            expect(screen.getAllByTestId('assistant')[1]).toHaveTextContent('Which color?');

            await sendMessage('Blue');

            expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
            expect(server.streamRequests[1]).toMatchObject({body: {answer: 'Blue'}, url: RESUME_URL});
            expect(getRuntimeOptions().isRunning).toBe(true);

            await act(async () => {
                server.send('start', {jobId: JOB_ID, resumed: true});
                server.send('result', {job: {id: JOB_ID, outputs: {message: 'Blue it is.'}, status: 'COMPLETED'}});
            });

            await waitFor(() => expect(screen.getByText('Blue it is.')).toBeInTheDocument());

            expect(useWorkflowTestChatStore.getState().messages.map(({role}) => role)).toEqual([
                'user',
                'assistant',
                'assistant',
                'user',
                'assistant',
            ]);
        });

        it('does not take a message as the answer once the conversation was cleared', async () => {
            await startPausedRun(QUESTION_EVENT);

            act(() => useWorkflowTestChatStore.getState().startChatTestSession('trigger_1'));

            await sendMessage('Hello');

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests[1].url).toContain('/workflows/workflow-1/tests');
        });

        it('stops the paused run when it is reset', async () => {
            const {providerRef} = await startPausedRun();

            act(() => providerRef.current!.reset());

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
        });

        it('stops running when it is reset while a decision is being sent', async () => {
            const {providerRef} = await startPausedRun();

            server.holdNextStream();

            await clickApprove();

            expect(screen.getAllByText('Submitting…')).toHaveLength(2);

            await act(async () => providerRef.current!.reset());

            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
            expect(screen.queryByText('Submitting…')).not.toBeInTheDocument();
            expect(screen.getAllByText(TEST_RUN_ENDED_MESSAGE)).toHaveLength(1);
            expect(screen.getAllByTestId('assistant')).toHaveLength(2);
        });

        it('stops the paused run when the chat is closed and shows its card as ended afterwards', async () => {
            const {unmount} = await startPausedRun();

            unmount();

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

            renderChat();

            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();
            expect(stopWorkflowTestSpy).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['an approval', APPROVAL_EVENT],
            ['a question', QUESTION_EVENT],
        ])('stops a run that waits on %s once when the page is left', async (_, event) => {
            const {unmount} = await startPausedRun(event);

            await act(async () => void window.dispatchEvent(new Event('pagehide')));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

            unmount();

            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('stops the run when the page is left while a decision is being sent', async () => {
            await startPausedRun();

            server.holdNextStream();

            await clickApprove();
            await act(async () => void window.dispatchEvent(new Event('pagehide')));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        });

        it('still shows an accepted decision after the chat was closed and opened again', async () => {
            const {unmount} = await startPausedRun();

            await clickApprove();

            await screen.findByRole('status');

            unmount();

            renderChat();

            expect(screen.getByRole('status')).toHaveTextContent('Approved — the workflow is continuing.');
            expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
        });

        it('stops a run that was reset before it started, once its id is known', async () => {
            const {providerRef} = renderChat();

            await sendMessage('Send it');

            await act(async () => providerRef.current!.reset());

            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
            expect(server.stoppedUrls).toEqual([]);

            const {messages} = useWorkflowTestChatStore.getState();

            await act(async () => {
                server.send('start', {jobId: JOB_ID});
                server.send('stream', 'Late text');
                server.send(APPROVAL_EVENT.type, APPROVAL_EVENT);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(useWorkflowTestChatStore.getState().messages).toEqual(messages);
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        it('does not send a message that was reset before its request was sent', async () => {
            const {providerRef} = renderChat();

            await act(async () => {
                void getRuntimeOptions().onNew(createTextMessage('Send it'));

                providerRef.current!.reset();
            });

            expect(server.streamRequests).toEqual([]);
            expect(getRuntimeOptions().isRunning).toBe(false);
            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
        });

        it.each([
            ['closed', (chat: ReturnType<typeof renderChat>) => chat.unmount()],
            ['reset again', (chat: ReturnType<typeof renderChat>) => chat.providerRef.current!.reset()],
        ])('stops a run once whose chat was reset and then %s before it started', async (_, endChat) => {
            const chat = renderChat();

            await sendMessage('Send it');

            await act(async () => chat.providerRef.current!.reset());
            await act(async () => endChat(chat));
            await act(async () => server.send('start', {jobId: JOB_ID}));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            await waitFor(() => expect(server.streamRequests[0].disconnected).toBe(true));
            expect(stopWorkflowTestSpy).toHaveBeenCalledTimes(1);
        });

        it('leaves a new run alone when the run that was reset before it starts late', async () => {
            const {providerRef} = renderChat();

            await sendMessage('First');

            await act(async () => providerRef.current!.reset());

            await sendMessage('Second');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            await act(async () => {
                server.send('start', {jobId: '42'}, 1);
                server.send('start', {jobId: JOB_ID}, 0);
                server.send('stream', 'Late text', 0);
            });

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe('42');
            expect(getRuntimeOptions().isRunning).toBe(true);

            await act(async () => server.send('stream', 'Second reply', 1));

            expect(await screen.findByText('Second reply')).toBeInTheDocument();
            expect(screen.queryByText(/Late text/)).not.toBeInTheDocument();
            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('stops a run whose chat was closed before it started', async () => {
            const {unmount} = renderChat();

            await sendMessage('Send it');

            unmount();

            expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);

            await act(async () => server.send('start', {jobId: JOB_ID}));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();
        });

        describe('and works on', () => {
            const startWorkingRun = async () => {
                const chat = renderChat();

                await sendMessage('Send it');

                await act(async () => server.send('start', {jobId: JOB_ID}));

                await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID));

                return chat;
            };

            const startRunResumedByApproval = async () => {
                const chat = await startPausedRun();

                await clickApprove();
                await screen.findByRole('status');

                return chat;
            };

            const startRunResumedByAnswer = async () => {
                const chat = await startPausedRun(QUESTION_EVENT);

                await sendMessage('Blue');
                await waitFor(() => expect(server.streamRequests).toHaveLength(2));

                await act(async () => server.send('start', {jobId: JOB_ID, resumed: true}));

                await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID));

                return chat;
            };

            const resetChat = (chat: ReturnType<typeof renderChat>) => chat.providerRef.current!.reset();
            const closeChat = (chat: ReturnType<typeof renderChat>) => chat.unmount();

            it.each([
                ['a started run when the chat is reset', startWorkingRun, resetChat],
                ['a started run when the chat is closed', startWorkingRun, closeChat],
                ['an approved run when the chat is reset', startRunResumedByApproval, resetChat],
                ['an approved run when the chat is closed', startRunResumedByApproval, closeChat],
                ['an answered run when the chat is reset', startRunResumedByAnswer, resetChat],
                ['an answered run when the chat is closed', startRunResumedByAnswer, closeChat],
            ])('stops %s', async (_, startRun, endChat) => {
                const chat = await startRun();
                const {messages} = useWorkflowTestChatStore.getState();

                await act(async () => endChat(chat));

                await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
                expect(server.streamRequests.at(-1)!.disconnected).toBe(true);
                expect(hoisted.setWorkflowIsRunning).toHaveBeenLastCalledWith(false);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();

                await act(async () => {
                    server.send('stream', 'Late text');
                    server.send(APPROVAL_EVENT.type, APPROVAL_EVENT);
                    server.send('result', {job: {outputs: {message: 'Late result'}, status: 'COMPLETED'}});
                });

                expect(useWorkflowTestChatStore.getState().messages).toEqual(messages);
                expect(server.stoppedUrls).toHaveLength(1);
            });

            describe.each([
                ['a started run', startWorkingRun],
                ['an approved run', startRunResumedByApproval],
                ['an answered run', startRunResumedByAnswer],
            ])('and the connection of %s is lost', (_, startRun) => {
                describe.each([
                    ['by a network error', () => server.breakStream(), 'The request failed: Connection error occurred'],
                    ['by the end of its stream', () => server.end(), 'The response ended unexpectedly.'],
                ])('%s', (_, loseConnection, errorMessage) => {
                    it.each([
                        ['the chat is reset', resetChat],
                        ['the chat is closed', closeChat],
                        ['the next message is sent', () => sendMessage('Next')],
                    ])('is stopped once when %s', async (_, endChat) => {
                        const chat = await startRun();

                        await act(async () => loseConnection());
                        await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

                        expect(useWorkflowTestChatStore.getState().messages.at(-1)!.content).toBe(errorMessage);
                        expect(server.stoppedUrls).toEqual([]);

                        await act(async () => endChat(chat));

                        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
                        expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull();

                        chat.unmount();

                        expect(server.stoppedUrls).toHaveLength(1);
                    });
                });
            });

            it('keeps a run whose connection was lost when the page is left', async () => {
                await startWorkingRun();
                await act(async () => server.breakStream());
                await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));
                await act(async () => void window.dispatchEvent(new Event('pagehide')));

                expect(server.stoppedUrls).toEqual([]);
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID);
            });

            it('leaves the next run alone when the stop of a lost run is answered late', async () => {
                await startWorkingRun();
                await act(async () => server.breakStream());
                await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

                server.holdStops();

                await sendMessage('Next');
                await act(async () => server.send('start', {jobId: '42'}));
                await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe('42'));
                await act(async () => server.releaseStops());

                expect(server.stoppedUrls).toEqual([STOP_URL]);
                expect(server.streamRequests[1].disconnected).toBeUndefined();
                expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe('42');
                expect(getRuntimeOptions().isRunning).toBe(true);
            });

            it('is not stopped when its connection is lost before it started', async () => {
                const {unmount} = renderChat();

                await sendMessage('Send it');
                await act(async () => server.breakStream());
                await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

                unmount();

                expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
            });

            describe.each([
                ['workflow', () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}})],
                ['environment', () => environmentStore.setState({currentEnvironmentId: 2})],
            ])('and the %s changes', (_, change) => {
                it.each([
                    ['a started run', () => undefined],
                    ['a run whose connection was lost', () => server.breakStream()],
                ])('stops %s once', async (_, prepareRun) => {
                    const {unmount} = await startWorkingRun();

                    await act(async () => prepareRun());
                    await act(async () => change());

                    await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
                    expect(getRuntimeOptions().isRunning).toBe(false);
                    expect(getPersistedRunKeys()).toEqual([]);

                    unmount();

                    expect(server.stoppedUrls).toHaveLength(1);
                });
            });

            it('is not running after a reset', async () => {
                const {providerRef} = await startWorkingRun();

                await act(async () => providerRef.current!.reset());

                expect(getRuntimeOptions().isRunning).toBe(false);
            });

            it.each([
                ['a result', () => server.send('result', {job: {outputs: {message: 'Done'}, status: 'COMPLETED'}})],
                ['an error', () => server.send('error', 'No connection')],
            ])('is not stopped after %s', async (_, endRun) => {
                const {providerRef, unmount} = await startWorkingRun();

                await act(async () => endRun());

                await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

                await act(async () => providerRef.current!.reset());

                await sendMessage('Next');
                await waitFor(() => expect(server.streamRequests).toHaveLength(2));

                await act(async () => endRun());

                await waitFor(() => expect(getRuntimeOptions().isRunning).toBe(false));

                unmount();

                expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
            });
        });
    });
});
