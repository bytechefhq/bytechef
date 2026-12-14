import {ResumeError, useApprovalResolution} from '@/shared/components/ai-chat/approvalResolutionContext';
import {useSSE} from '@/shared/hooks/useSSE';
import {getTestWorkflowStreamPostRequest} from '@/shared/util/testWorkflow-utils';
import {AppendMessage, ThreadMessageLike} from '@assistant-ui/react';
import {act, render, renderHook, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AgentTestChatRuntimeProvider, useAgentTestChatRuntime} from '../AgentTestChatRuntimeProvider';

vi.mock('@/shared/hooks/useSSE', () => ({
    useSSE: vi.fn(() => ({close: vi.fn(), connectionState: 'IDLE', data: null, error: null})),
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
    onRequestSuccess: () => void;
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

        mockUseSSE.mockReturnValue({close: vi.fn(), connectionState: 'IDLE', data: null, error: null} as never);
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

    it('shows an approval request card and stops the stream', async () => {
        const {result} = await renderRuntime('Refund me');

        act(() => {
            getLastSSECall().options.eventHandlers.approval_request({
                expiresAt: '2026-12-31T00:00:00Z',
                formDescription: 'Approve the refund',
                formTitle: 'Refund',
                formUrl: 'https://example.test/form',
                inputs: [{name: 'reason'}],
                resumeId: 'resume-1',
            });
        });

        expect(result.current.messages.at(-1)).toEqual({
            content: [
                {
                    data: {
                        expiresAt: '2026-12-31T00:00:00Z',
                        formDescription: 'Approve the refund',
                        formTitle: 'Refund',
                        formUrl: 'https://example.test/form',
                        hasInputs: true,
                        kind: 'approval-request',
                        resumeId: 'resume-1',
                    },
                    type: 'data-approval-request',
                },
            ],
            role: 'assistant',
        });
        expect(result.current.isRunning).toBe(false);
        expect(getLastSSECall().request).toBeNull();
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

    describe('when the agent asks the user a question', () => {
        const askQuestion = async () => {
            const hook = await renderRuntime('Book a flight');

            act(() => {
                getLastSSECall().options.eventHandlers.ask_user_question({
                    questions: [
                        {
                            header: 'Seat',
                            options: [{description: 'By the window', label: 'Window'}],
                            question: 'Where do you want to sit?',
                        },
                    ],
                    resumeUrl: '/resume/question-1',
                });
            });

            return hook;
        };

        it('shows the question and posts the next message to the resume URL', async () => {
            const fetchMock = vi.fn().mockResolvedValue({ok: true, status: 200});

            vi.stubGlobal('fetch', fetchMock);

            const {result} = await askQuestion();

            expect(getLastAssistantMessage(result.current.messages)?.content).toContain('Where do you want to sit?');
            expect(result.current.isRunning).toBe(false);

            const streamRequestCount = mockUseSSE.mock.calls.filter((call) => call[0] != null).length;

            await act(async () => {
                await result.current.onNew(buildAppendMessage('Window'));
            });

            expect(fetchMock).toHaveBeenCalledWith('/resume/question-1', {
                body: JSON.stringify({message: 'Window'}),
                headers: {'Content-Type': 'application/json'},
                method: 'POST',
            });
            expect(getLastAssistantMessage(result.current.messages)?.content).toBe(
                'Answer submitted. The workflow will resume.'
            );
            expect(result.current.isRunning).toBe(false);
            expect(mockUseSSE.mock.calls.filter((call) => call[0] != null)).toHaveLength(streamRequestCount);
        });

        it('tells the user when the resume request is refused', async () => {
            vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ok: false, status: 410}));

            const {result} = await askQuestion();

            await act(async () => {
                await result.current.onNew(buildAppendMessage('Window'));
            });

            expect(getLastAssistantMessage(result.current.messages)?.content).toBe(
                'Failed to submit your answer. Please try again.'
            );
            expect(consoleErrorSpy).toHaveBeenCalledWith('Failed to submit answer to resume URL:', expect.any(Error));
            expect(result.current.isRunning).toBe(false);
        });

        it('sends a later message as a new test run once the question is answered', async () => {
            vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')));

            const {result} = await askQuestion();

            await act(async () => {
                await result.current.onNew(buildAppendMessage('Window'));
            });

            await act(async () => {
                await result.current.onNew(buildAppendMessage('Anything else?'));
            });

            const body = JSON.parse(getLastSSECall().request?.init?.body as string);

            expect(body.inputs.chat_1.message).toBe('Anything else?');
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

        mockUseSSE.mockReturnValue({close: vi.fn(), connectionState: 'ERROR', data: null, error: null} as never);

        rerender();

        await waitFor(() => {
            expect(result.current.isRunning).toBe(false);
        });
    });

    describe('resolveApproval', () => {
        it('posts the decision to the job resume endpoint and resolves on success', async () => {
            const {result} = await renderRuntime();

            let resolved = false;

            act(() => {
                void result.current.resolveApproval('resume-7', {approved: true}).then(() => {
                    resolved = true;
                });
            });

            expect(getLastSSECall().request).toEqual({
                init: {
                    body: JSON.stringify({approved: true}),
                    headers: {'Content-Type': 'application/json'},
                    method: 'POST',
                },
                url: '/job/resume/resume-7',
            });
            expect(result.current.isRunning).toBe(true);

            act(() => {
                getLastSSECall().options.onRequestSuccess();
            });

            await waitFor(() => {
                expect(resolved).toBe(true);
            });
        });

        it('rejects with a ResumeError instead of marking the reply failed when the resume is refused', async () => {
            const {result} = await renderRuntime();

            let rejection: unknown;

            act(() => {
                result.current.resolveApproval('resume-8', {approved: false}).catch((error: unknown) => {
                    rejection = error;
                });
            });

            act(() => {
                getLastSSECall().options.onRequestError(410);
            });

            await waitFor(() => {
                expect(rejection).toBeInstanceOf(ResumeError);
            });

            expect((rejection as ResumeError).status).toBe(410);
            expect(getLastAssistantMessage(result.current.messages)?.status).toBeUndefined();
        });

        it('does nothing on a request success without a pending approval', async () => {
            const {result} = await renderRuntime('Hi');

            act(() => {
                getLastSSECall().options.onRequestSuccess();
            });

            expect(result.current.isRunning).toBe(true);
        });
    });
});

describe('AgentTestChatRuntimeProvider', () => {
    afterEach(() => {
        mockUseSSE.mockClear();
    });

    it('exposes the approval resolver to its children', async () => {
        const ApprovalConsumer = () => {
            const approvalResolution = useApprovalResolution();

            return (
                <button
                    onClick={() => void approvalResolution?.resolveApproval?.('resume-9', {approved: true})}
                    type="button"
                >
                    Approve
                </button>
            );
        };

        render(
            <AgentTestChatRuntimeProvider
                suggestions={[{label: 'Greet', prompt: 'Say hi', title: 'Greet'}]}
                workflowId="draft-1"
            >
                <ApprovalConsumer />
            </AgentTestChatRuntimeProvider>
        );

        act(() => {
            screen.getByRole('button', {name: 'Approve'}).click();
        });

        await waitFor(() => {
            expect(getLastSSECall().request?.url).toBe('/job/resume/resume-9');
        });
    });
});
