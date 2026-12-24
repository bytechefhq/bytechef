import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Thread} from '@/components/assistant-ui/thread';
import {TEST_RUN_ENDED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {useSSE} from '@/shared/hooks/useSSE';
import {BASE_PATH, WorkflowTestApi} from '@/shared/middleware/platform/workflow/test';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {windowResizeObserver} from '@/shared/util/test-utils';
import {getTestWorkflowStreamPostRequest} from '@/shared/util/testWorkflow-utils';
import {AppendMessage, ThreadMessageLike} from '@assistant-ui/react';
import {act, cleanup, fireEvent, render, renderHook, screen, waitFor} from '@testing-library/react';
import {StrictMode} from 'react';
import {type MockInstance, afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AgentTestChatRuntimeProvider, useAgentTestChatRuntime} from '../AgentTestChatRuntimeProvider';

vi.mock('@/shared/hooks/useSSE', () => ({
    useSSE: vi.fn(() => ({
        close: vi.fn(),
        connectionState: 'IDLE',
        data: null,
        error: null,
    })),
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', () => ({
    useResumeJobMutation: () => ({mutateAsync: vi.fn()}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 42})),
}));

vi.mock('@/shared/util/testWorkflow-utils', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/util/testWorkflow-utils')>();

    return {...actual, getTestWorkflowStreamPostRequest: vi.fn(actual.getTestWorkflowStreamPostRequest)};
});

const mockUseSSE = vi.mocked(useSSE);

interface SSEOptionsI {
    eventHandlers: Record<string, (data: unknown) => void>;
    onRequestError: (status: number | null) => void;
}

const getLastSSECall = () => {
    const lastCall = mockUseSSE.mock.calls.at(-1);

    return {
        options: lastCall?.[1] as unknown as SSEOptionsI,
        request: lastCall?.[0] as {init?: RequestInit; url: string} | null,
    };
};

const buildAppendMessage = (text: string): AppendMessage =>
    ({
        attachments: [],
        content: [{text, type: 'text'}],
        role: 'user',
    }) as unknown as AppendMessage;

const getLastAssistantMessage = (messages: ThreadMessageLike[]) =>
    messages.findLast((message) => message.role === 'assistant');

const renderRuntime = async (initialMessage?: string) => {
    const hook = renderHook(() => useAgentTestChatRuntime('draft-workflow-1'));

    if (initialMessage) {
        await act(async () => {
            await hook.result.current.onNew(buildAppendMessage(initialMessage));
        });
    }

    return hook;
};

describe('useAgentTestChatRuntime', () => {
    let consoleErrorSpy: ReturnType<typeof vi.spyOn>;

    beforeEach(() => {
        consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

        mockUseSSE.mockReturnValue({
            close: vi.fn(),
            connectionState: 'IDLE',
            data: null,
            error: null,
        } as never);
    });

    afterEach(() => {
        consoleErrorSpy.mockRestore();
        mockUseSSE.mockClear();
        vi.unstubAllGlobals();
    });

    it('rejects a message that is not text', async () => {
        const {result} = await renderRuntime();

        await expect(
            result.current.onNew({content: [{image: 'x', type: 'image'}], role: 'user'} as unknown as AppendMessage)
        ).rejects.toThrow('Only text messages are supported');
    });

    it('appends streamed chunks to the assistant reply and ignores empty ones', async () => {
        const {result} = await renderRuntime('Hi');

        act(() => {
            getLastSSECall().options.eventHandlers.stream('Hello');
            getLastSSECall().options.eventHandlers.stream({text: ' world'});
            getLastSSECall().options.eventHandlers.stream('');
        });

        expect(getLastAssistantMessage(result.current.messages)?.content).toBe('Hello world');
    });

    it('replaces the reply with the job output message from a JSON result', async () => {
        const {result} = await renderRuntime('Hi');

        act(() => {
            getLastSSECall().options.eventHandlers.result(
                JSON.stringify({job: {outputs: {message: 'Final answer'}, status: 'COMPLETED'}})
            );
        });

        expect(getLastAssistantMessage(result.current.messages)?.content).toBe('Final answer');
        expect(result.current.isRunning).toBe(false);
        expect(getLastSSECall().request).toBeNull();
    });

    it('keeps the streamed reply when the result carries a blank message', async () => {
        const {result} = await renderRuntime('Hi');

        act(() => {
            getLastSSECall().options.eventHandlers.stream('Streamed');
            getLastSSECall().options.eventHandlers.result({job: {outputs: {message: '   '}, status: 'COMPLETED'}});
        });

        expect(getLastAssistantMessage(result.current.messages)?.content).toBe('Streamed');
        expect(result.current.isRunning).toBe(false);
    });

    it('stops running when the result payload cannot be parsed', async () => {
        const {result} = await renderRuntime('Hi');

        act(() => {
            getLastSSECall().options.eventHandlers.result('{not json');
        });

        expect(consoleErrorSpy).toHaveBeenCalledWith('Failed to parse agent test chat result:', expect.any(Error));
        expect(result.current.isRunning).toBe(false);
    });

    it('falls back to a generic message for an empty error event', async () => {
        const {result} = await renderRuntime('Hi');

        act(() => {
            getLastSSECall().options.eventHandlers.error('');
        });

        expect(getLastAssistantMessage(result.current.messages)?.status).toMatchObject({
            error: 'An unexpected error occurred',
        });
    });

    it('ignores malformed approval and question events', async () => {
        const {result} = await renderRuntime('Hi');

        const messageCount = result.current.messages.length;

        act(() => {
            getLastSSECall().options.eventHandlers.approval_request({formTitle: 'No resume id'});
            getLastSSECall().options.eventHandlers.ask_user_question({questions: 'not a list'});
        });

        expect(result.current.messages).toHaveLength(messageCount);
        expect(result.current.isRunning).toBe(true);
        expect(consoleErrorSpy).toHaveBeenCalledWith('Received malformed approval_request event:', {
            formTitle: 'No resume id',
        });
        expect(consoleErrorSpy).toHaveBeenCalledWith('Received malformed ask_user_question event:', {
            questions: 'not a list',
        });
    });

    it('stops running when the stream request cannot be built', async () => {
        vi.mocked(getTestWorkflowStreamPostRequest).mockImplementationOnce(() => {
            throw new Error('boom');
        });

        const {result} = await renderRuntime('Hi');

        expect(consoleErrorSpy).toHaveBeenCalledWith(
            'Failed to build agent test chat stream request:',
            expect.any(Error)
        );
        expect(result.current.isRunning).toBe(false);
    });

    it('stops running once the connection closes', async () => {
        const {rerender, result} = await renderRuntime('Hi');

        expect(result.current.isRunning).toBe(true);

        mockUseSSE.mockReturnValue({
            close: vi.fn(),
            connectionState: 'ERROR',
            data: null,
            error: null,
        } as never);

        rerender();

        await waitFor(() => {
            expect(result.current.isRunning).toBe(false);
        });
    });
});

describe('AgentTestChatRuntimeProvider', () => {
    const JOB_ID = '9007199254740993';
    const RESUME_URL = `${BASE_PATH}/workflow-tests/${JOB_ID}/resume`;
    const STOP_URL = `${BASE_PATH}/workflow-tests/${JOB_ID}/stop`;

    const APPROVAL_EVENT = {channels: [], jobId: JOB_ID, resumeId: 'resume-1', type: 'approval_request'};

    const QUESTION_EVENT = {
        jobId: JOB_ID,
        questions: [{header: 'Color', multiSelect: false, options: [], question: 'Which color?'}],
        resumeId: 'resume-1',
        type: 'ask_user_question',
    };

    let server: ReturnType<typeof createTestRunServer>;
    let stopWorkflowTestSpy: MockInstance<WorkflowTestApi['stopWorkflowTest']>;

    const toChat = (conversationKey = 0) => (
        <StrictMode>
            <TooltipProvider>
                <AgentTestChatRuntimeProvider key={conversationKey} workflowId="draft-1">
                    <Thread dataComponents={aiChatDataComponents} />
                </AgentTestChatRuntimeProvider>
            </TooltipProvider>
        </StrictMode>
    );

    const getAssistantMessages = () =>
        Array.from(document.querySelectorAll<HTMLElement>('[data-slot="aui_assistant-message-root"]'));

    const sendMessage = async (text: string) => {
        fireEvent.change(screen.getByLabelText('Message input'), {target: {value: text}});

        fireEvent.click(await screen.findByRole('button', {name: 'Send message'}));

        await waitFor(() => expect(screen.getByRole('button', {name: 'Stop generating'})).toBeInTheDocument());
    };

    const waitUntilNotRunning = () =>
        waitFor(() => expect(screen.getByRole('button', {name: 'Send message'})).toBeInTheDocument());

    const startPausedRun = async (event: {type: string} = APPROVAL_EVENT) => {
        const view = render(toChat());

        await sendMessage('Send it');

        await waitFor(() => expect(server.streamRequests).toHaveLength(1));

        await act(async () => {
            server.send('start', {jobId: JOB_ID});
            server.send('stream', 'Let me check.');
            server.send('job_status', {jobId: JOB_ID, status: 'WAITING'});
            server.send(event.type, event);
            server.send('suspended', {jobId: JOB_ID});
            server.end();
        });

        await waitUntilNotRunning();

        return view;
    };

    const clickApprove = async () => {
        await act(async () => {
            fireEvent.click(screen.getByRole('button', {name: 'Approve'}));
        });
    };

    beforeEach(async () => {
        const actual = await vi.importActual<typeof import('@/shared/hooks/useSSE')>('@/shared/hooks/useSSE');

        mockUseSSE.mockImplementation(actual.useSSE);

        clearWorkflowTestRunStops();

        windowResizeObserver();

        Element.prototype.scrollTo = vi.fn() as unknown as typeof Element.prototype.scrollTo;

        server = createTestRunServer();
        stopWorkflowTestSpy = vi.spyOn(WorkflowTestApi.prototype, 'stopWorkflowTest');

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(async () => {
        await act(async () => cleanup());

        stopWorkflowTestSpy.mockRestore();
        vi.unstubAllGlobals();
        mockUseSSE.mockReset();
    });

    it('shows the card of a paused run as a new message', async () => {
        await startPausedRun();

        expect(server.streamRequests[0].body.pausable).toBe(true);

        const assistantMessages = getAssistantMessages();

        expect(assistantMessages).toHaveLength(2);
        expect(assistantMessages[0]).toHaveTextContent('Let me check.');
        expect(assistantMessages[1]).toHaveTextContent('Approval requested');
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
        expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
        expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
    });

    it('resumes the test run and shows its reply in a new message', async () => {
        await startPausedRun();
        await clickApprove();

        expect(server.streamRequests).toHaveLength(2);
        expect(server.streamRequests[1]).toMatchObject({body: {approved: true}, url: RESUME_URL});
        expect(server.streamRequests.some(({url}) => url.includes('/job/resume/'))).toBe(false);
        expect(screen.getByRole('button', {name: 'Stop generating'})).toBeInTheDocument();

        await act(async () => {
            server.send('start', {jobId: JOB_ID, resumed: true});
            server.send('result', {job: {outputs: {message: 'Sent it.'}, status: 'COMPLETED'}});
        });

        await waitUntilNotRunning();

        const assistantMessages = getAssistantMessages();

        expect(assistantMessages).toHaveLength(3);
        expect(assistantMessages[1]).toHaveTextContent('Approved — the workflow is continuing.');
        expect(assistantMessages[2]).toHaveTextContent('Sent it.');
    });

    it('shows an expired run on the card only', async () => {
        await startPausedRun();

        server.refuseNextStream(410);

        await clickApprove();

        expect(
            await screen.findByText('This test run has ended or expired. Send the message again.')
        ).toBeInTheDocument();
        expect(getAssistantMessages()).toHaveLength(2);
        expect(screen.queryByText(/The test request failed/)).not.toBeInTheDocument();
        expect(screen.queryByText('Submitting…')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Send message'})).toBeInTheDocument();
    });

    it('stops the paused run and ends its card when a new message is sent', async () => {
        await startPausedRun();
        await sendMessage('Never mind');

        await waitFor(() => expect(server.streamRequests).toHaveLength(2));

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        expect(server.streamRequests[1].url).toContain('/workflows/draft-1/tests');
        expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();
    });

    it('sends the next message as the answer to a question', async () => {
        await startPausedRun(QUESTION_EVENT);

        expect(getAssistantMessages()[1]).toHaveTextContent('Which color?');

        await sendMessage('Blue');

        await waitFor(() => expect(server.streamRequests).toHaveLength(2));

        expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
        expect(server.streamRequests[1]).toMatchObject({body: {answer: 'Blue'}, url: RESUME_URL});

        await act(async () => {
            server.send('start', {jobId: JOB_ID, resumed: true});
            server.send('result', {job: {outputs: {message: 'Blue it is.'}, status: 'COMPLETED'}});
        });

        expect(await screen.findByText('Blue it is.')).toBeInTheDocument();
    });

    it('stops the paused run when the chat is cleared or closed', async () => {
        const {rerender, unmount} = await startPausedRun();

        rerender(toChat(1));

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
        expect(getAssistantMessages()).toHaveLength(0);

        unmount();

        expect(stopWorkflowTestSpy).toHaveBeenCalledTimes(1);
    });

    it('stops a run whose chat was cleared before it started and leaves a new run alone', async () => {
        const {rerender} = render(toChat());

        await sendMessage('First');
        await waitFor(() => expect(server.streamRequests).toHaveLength(1));

        rerender(toChat(1));

        await sendMessage('Second');
        await waitFor(() => expect(server.streamRequests).toHaveLength(2));

        await act(async () => {
            server.send('start', {jobId: '42'}, 1);
            server.send('start', {jobId: JOB_ID}, 0);
            server.send('stream', 'Late text', 0);
        });

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

        await act(async () => server.send('stream', 'Second reply', 1));

        expect(await screen.findByText('Second reply')).toBeInTheDocument();
        expect(screen.queryByText(/Late text/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Stop generating'})).toBeInTheDocument();
        expect(server.stoppedUrls).toHaveLength(1);
    });

    it('stops a run whose chat was closed before it started', async () => {
        const {unmount} = render(toChat());

        await sendMessage('Send it');
        await waitFor(() => expect(server.streamRequests).toHaveLength(1));

        unmount();

        expect(server.stoppedUrls).toEqual([]);

        await act(async () => server.send('start', {jobId: JOB_ID}));

        await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
    });

    describe('while a run works', () => {
        const startWorkingRun = async () => {
            const view = render(toChat());

            await sendMessage('Send it');
            await waitFor(() => expect(server.streamRequests).toHaveLength(1));

            await act(async () => {
                server.send('start', {jobId: JOB_ID});
                server.send('stream', 'Let me check.');
            });

            await screen.findByText('Let me check.');

            return view;
        };

        const startRunResumedByApproval = async () => {
            const view = await startPausedRun();

            await clickApprove();
            await screen.findByText('Approved — the workflow is continuing.');

            return view;
        };

        const startRunResumedByAnswer = async () => {
            const view = await startPausedRun(QUESTION_EVENT);

            await sendMessage('Blue');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            await act(async () => {
                server.send('start', {jobId: JOB_ID, resumed: true});
                server.send('stream', 'Thinking.');
            });

            await screen.findByText('Thinking.');

            return view;
        };

        const clearChat = (view: ReturnType<typeof render>) => view.rerender(toChat(1));
        const closeChat = (view: ReturnType<typeof render>) => view.unmount();

        it.each([
            ['a started run when the chat is cleared', startWorkingRun, clearChat],
            ['a started run when the chat is closed', startWorkingRun, closeChat],
            ['an approved run when the chat is cleared', startRunResumedByApproval, clearChat],
            ['an approved run when the chat is closed', startRunResumedByApproval, closeChat],
            ['an answered run when the chat is cleared', startRunResumedByAnswer, clearChat],
            ['an answered run when the chat is closed', startRunResumedByAnswer, closeChat],
        ])('stops %s', async (_, startRun, endChat) => {
            const view = await startRun();

            await act(async () => endChat(view));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));
            expect(server.streamRequests.at(-1)!.disconnected).toBe(true);

            await act(async () => {
                server.send('stream', 'Late text');
                server.send(APPROVAL_EVENT.type, APPROVAL_EVENT);
            });

            expect(getAssistantMessages()).toHaveLength(0);
            expect(screen.queryByRole('button', {name: 'Stop generating'})).not.toBeInTheDocument();
            expect(server.stoppedUrls).toHaveLength(1);
        });

        describe.each([
            ['a started run', startWorkingRun],
            ['an approved run', startRunResumedByApproval],
            ['an answered run', startRunResumedByAnswer],
        ])('and the connection of %s is lost', (_, startRun) => {
            describe.each([
                ['by a network error', () => server.breakStream()],
                ['by the end of its stream', () => server.end()],
            ])('%s', (_, loseConnection) => {
                it.each([
                    ['the chat is cleared', clearChat],
                    ['the chat is closed', closeChat],
                    ['the next message is sent', () => sendMessage('Next')],
                    ['the page is left', () => void window.dispatchEvent(new Event('pagehide'))],
                ])('stops it once when %s', async (_, endChat) => {
                    const view = await startRun();

                    await act(async () => loseConnection());
                    await waitUntilNotRunning();

                    expect(server.stoppedUrls).toEqual([]);

                    await act(async () => endChat(view));

                    await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

                    view.unmount();

                    expect(server.stoppedUrls).toHaveLength(1);
                });
            });
        });

        it('leaves the next run alone when the stop of a lost run is answered late', async () => {
            await startWorkingRun();
            await act(async () => server.breakStream());
            await screen.findByText('The connection to the agent was lost.');

            server.holdStops();

            await sendMessage('Next');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));
            await act(async () => server.send('start', {jobId: '42'}));
            await act(async () => server.releaseStops());
            await act(async () => server.send('stream', 'Next answer.'));

            await screen.findByText('Next answer.');

            expect(server.stoppedUrls).toEqual([STOP_URL]);
            expect(server.streamRequests[1].disconnected).toBeUndefined();
        });

        it('stops the paused run once when the page is left', async () => {
            const {unmount} = await startPausedRun();

            await act(async () => void window.dispatchEvent(new Event('pagehide')));

            await waitFor(() => expect(server.stoppedUrls).toEqual([STOP_URL]));

            unmount();

            expect(server.stoppedUrls).toHaveLength(1);
        });

        it('stops nothing when the connection is lost before the run started', async () => {
            const {unmount} = render(toChat());

            await sendMessage('Send it');
            await waitFor(() => expect(server.streamRequests).toHaveLength(1));
            await act(async () => server.breakStream());
            await waitUntilNotRunning();

            unmount();

            expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
        });

        it.each([
            ['a result', () => server.send('result', {job: {outputs: {message: 'Done'}, status: 'COMPLETED'}})],
            ['an error', () => server.send('error', 'No connection')],
        ])('does not stop a run after %s', async (_, endRun) => {
            const {unmount} = await startWorkingRun();

            await act(async () => endRun());
            await waitUntilNotRunning();

            await sendMessage('Next');
            await waitFor(() => expect(server.streamRequests).toHaveLength(2));

            await act(async () => server.send('start', {jobId: '42'}));
            await act(async () => endRun());
            await waitUntilNotRunning();

            unmount();

            expect(stopWorkflowTestSpy).not.toHaveBeenCalled();
        });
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
    });
});
