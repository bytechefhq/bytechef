import {TEST_RUN_ENDED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import {BASE_PATH, ResponseError} from '@/shared/middleware/platform/workflow/test';
import {placeAssistantContent, removeLastAssistantMessage} from '@/shared/util/assistant-message-utils';
import {ThreadMessageLike} from '@assistant-ui/react';
import {act, renderHook} from '@testing-library/react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {
    UseTestRunInteractionsPropsI,
    UseTestRunInteractionsResultI,
    useTestRunInteractions,
} from '../useTestRunInteractions';

const hoisted = vi.hoisted(() => ({
    stopWorkflowTest: vi.fn(),
}));

vi.mock('@/shared/middleware/platform/workflow/test', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/platform/workflow/test')>()),
    WorkflowTestApi: class {
        stopWorkflowTest = hoisted.stopWorkflowTest;
    },
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn()},
}));

const JOB_ID = '9007199254740993';

const CHANNELS = [{clusterElementName: 'slack', componentName: 'slack', label: 'Slack'}];

const APPROVAL_EVENT = {
    channels: CHANNELS,
    expiresAt: '2026-12-22T10:00:00Z',
    formDescription: '{"to": "a@example.com"}',
    formTitle: 'Send email: approve tool call GMAIL_SEND',
    jobId: JOB_ID,
    resumeId: 'resume-1',
    type: 'approval_request',
};

const QUESTION_EVENT = {
    jobId: JOB_ID,
    questions: [
        {
            header: 'Color',
            multiSelect: false,
            options: [{description: 'Like the sky', label: 'Blue'}],
            question: 'Which color?',
        },
    ],
    resumeId: 'resume-1',
    type: 'ask_user_question',
};

const EMPTY_ASSISTANT_MESSAGE: ThreadMessageLike = {content: '', role: 'assistant'};

let messages: ThreadMessageLike[];

const closeStream = vi.fn();
const onPaused = vi.fn();
const onResumed = vi.fn();
const setStreamRequest = vi.fn();
const stopRun = vi.fn();

const renderInteractions = (props: Partial<UseTestRunInteractionsPropsI> = {}) =>
    renderHook((overrides: Partial<UseTestRunInteractionsPropsI>) =>
        useTestRunInteractions({
            closeStream,
            onPaused,
            onResumed,
            placeAssistantContent: (content) => {
                messages = placeAssistantContent(messages, content);
            },
            removeLastAssistantMessage: () => {
                messages = removeLastAssistantMessage(messages);
            },
            setMessage: (message) => {
                messages = [...messages, message];
            },
            setStreamRequest,
            stopRun,
            ...props,
            ...overrides,
        })
    );

const getCardData = (message: ThreadMessageLike) => {
    const [part] = message.content as unknown as {data: Record<string, unknown>; type: string}[];

    expect(part.type).toBe('data-approval-request');

    return part.data;
};

describe('useTestRunInteractions', () => {
    beforeEach(() => {
        messages = [{content: 'Hi', role: 'user'}, EMPTY_ASSISTANT_MESSAGE];

        stopRun.mockResolvedValue(undefined);
        hoisted.stopWorkflowTest.mockResolvedValue(undefined);

        document.cookie = 'XSRF-TOKEN=secret-token';
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';

        vi.resetAllMocks();
    });

    describe('approval_request', () => {
        it('replaces an empty placeholder with the card', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            expect(messages).toHaveLength(2);

            const cardData = getCardData(messages[1]);

            expect(cardData).toMatchObject({
                channels: CHANNELS,
                formDescription: APPROVAL_EVENT.formDescription,
                formTitle: APPROVAL_EVENT.formTitle,
                hasInputs: false,
                jobId: JOB_ID,
                kind: 'approval-request',
                resumeId: 'resume-1',
            });
            expect(cardData).not.toHaveProperty('formUrl');
            expect(result.current.isTestRunActive('resume-1')).toBe(true);
            expect(result.current.isTestRunActive('resume-2')).toBe(false);
        });

        it('passes the name of the called workflow to the card', () => {
            const {result} = renderInteractions();

            act(() =>
                result.current.eventHandlers.approval_request({...APPROVAL_EVENT, workflowLabel: 'Refund customer'})
            );

            expect(getCardData(messages[messages.length - 1]).workflowLabel).toBe('Refund customer');
        });

        it('tells the card that the request is a form', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request({...APPROVAL_EVENT, requestKind: 'FORM'}));

            expect(getCardData(messages[messages.length - 1]).requestKind).toBe('FORM');
        });

        it('appends the card after text the agent already streamed', () => {
            messages = [
                {content: 'Hi', role: 'user'},
                {content: 'Let me send it.', role: 'assistant'},
            ];

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            expect(messages).toHaveLength(3);
            expect(messages[1].content).toBe('Let me send it.');
            expect(getCardData(messages[2]).jobId).toBe(JOB_ID);
        });

        it('shows a card without a title and description, and says when there are inputs', () => {
            const {result} = renderInteractions();

            act(() =>
                result.current.eventHandlers.approval_request({
                    channels: [],
                    inputs: [{name: 'amount'}],
                    jobId: JOB_ID,
                    resumeId: 'resume-1',
                })
            );

            const cardData = getCardData(messages[1]);

            expect(cardData.formTitle).toBeUndefined();
            expect(cardData.formDescription).toBeUndefined();
            expect(cardData.hasInputs).toBe(true);
        });

        it.each([null, 'text', {resumeId: 'resume-1'}, {jobId: JOB_ID}])('ignores the malformed event %j', (data) => {
            const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(data));

            expect(messages[1]).toEqual(EMPTY_ASSISTANT_MESSAGE);
            expect(consoleErrorSpy).toHaveBeenCalledTimes(1);
        });
    });

    describe('resolveApproval', () => {
        it('sends the decision to the resume URL and resolves once the request succeeds', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            const cardMessage = messages[1];
            const onSettled = vi.fn();

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true, comment: 'Fine'});
            });

            void approval.then(onSettled);

            expect(messages).toHaveLength(3);
            expect(messages[1]).toBe(cardMessage);
            expect(messages[2]).toEqual(EMPTY_ASSISTANT_MESSAGE);
            expect(onResumed).toHaveBeenCalledTimes(1);
            expect(setStreamRequest).toHaveBeenCalledTimes(1);

            const {init, url} = setStreamRequest.mock.lastCall![0];

            expect(url).toBe(`${BASE_PATH}/workflow-tests/${JOB_ID}/resume`);
            expect(JSON.parse(init.body)).toEqual({approved: true, comment: 'Fine'});
            expect(init.credentials).toBe('include');
            expect(init.headers).toEqual({
                Accept: 'text/event-stream',
                'Content-Type': 'application/json',
                'X-XSRF-TOKEN': 'secret-token',
            });
            expect(init.method).toBe('POST');

            await act(async () => {});

            expect(onSettled).not.toHaveBeenCalled();
            expect(result.current.isTestRunActive('resume-1')).toBe(true);

            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(result.current.isTestRunActive('resume-1')).toBe(false);
        });

        it('uses the given resume request', () => {
            const request = {init: {method: 'POST'}, url: '/playground/resume'};
            const getResumeRequest = vi.fn().mockReturnValue(request);

            const {result} = renderInteractions({getResumeRequest});

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => void result.current.resolveApproval('resume-1', {approved: false}));

            expect(getResumeRequest).toHaveBeenCalledWith(JOB_ID, {approved: false});
            expect(setStreamRequest).toHaveBeenCalledWith(request);
        });

        it('sends one request for a double click', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approvals!: Promise<void>[];

            act(() => {
                approvals = [
                    result.current.resolveApproval('resume-1', {approved: true}),
                    result.current.resolveApproval('resume-1', {approved: false}),
                ];
            });

            expect(setStreamRequest).toHaveBeenCalledTimes(1);
            expect(messages).toHaveLength(3);

            act(() => result.current.onRequestSuccess());

            await expect(Promise.all(approvals)).resolves.toEqual([undefined, undefined]);
        });

        it('rejects without a request when the approval is unknown or already answered', async () => {
            const {result} = renderInteractions();

            await expect(result.current.resolveApproval('resume-1', {approved: true})).rejects.toThrow(
                TEST_RUN_ENDED_MESSAGE
            );

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => void result.current.resolveApproval('resume-1', {approved: true}));
            act(() => result.current.onRequestSuccess());

            await expect(result.current.resolveApproval('resume-1', {approved: true})).rejects.toThrow(
                TEST_RUN_ENDED_MESSAGE
            );

            expect(setStreamRequest).toHaveBeenCalledTimes(1);
        });

        it('rejects another approval while a decision is still being sent', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => result.current.eventHandlers.approval_request({...APPROVAL_EVENT, resumeId: 'resume-2'}));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            await expect(result.current.resolveApproval('resume-2', {approved: true})).rejects.toThrow(
                'Failed to submit your decision. Please try again.'
            );

            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(setStreamRequest).toHaveBeenCalledTimes(1);
        });

        it.each([
            [410, undefined, 'This test run has ended or expired. Send the message again.'],
            [403, 'TEST_RUN_OWNER_REQUIRED', 'Only the person who started this test run can answer it.'],
            [403, 'ACCESS_DENIED', 'Failed to submit your decision (HTTP 403). Please try again.'],
            [403, undefined, 'Failed to submit your decision (HTTP 403). Please try again.'],
            [400, undefined, 'Failed to submit your decision (HTTP 400). Please try again.'],
            [500, undefined, 'Failed to submit your decision (HTTP 500). Please try again.'],
            [null, undefined, 'Failed to submit your decision. Please try again.'],
        ])('consumes a failed resume request with status %s and code %s', async (status, errorCode, errorMessage) => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            const rejection = expect(approval).rejects.toThrow(errorMessage);

            let consumed: boolean | undefined;

            act(() => {
                consumed = result.current.onRequestError(status, {errorCode});
            });

            await rejection;

            expect(consumed).toBe(true);
            expect(onPaused).toHaveBeenCalledTimes(1);
            expect(messages).toHaveLength(2);
            expect(getCardData(messages[1]).resumeId).toBe('resume-1');
            expect(result.current.isTestRunActive('resume-1')).toBe(true);
            expect(result.current.onRequestError(status)).toBe(false);
        });

        it('can be sent again after a failed request', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            const rejection = expect(approval).rejects.toThrow();

            act(() => void result.current.onRequestError(500));

            await rejection;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });
            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(setStreamRequest).toHaveBeenCalledTimes(2);
        });

        it('handles a second approval of the resumed run like the first', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => void result.current.resolveApproval('resume-1', {approved: true}));
            act(() => result.current.onRequestSuccess());
            act(() => result.current.eventHandlers.approval_request({...APPROVAL_EVENT, resumeId: 'resume-2'}));

            expect(messages).toHaveLength(3);
            expect(getCardData(messages[2]).resumeId).toBe('resume-2');
            expect(result.current.isTestRunActive('resume-1')).toBe(false);
            expect(result.current.isTestRunActive('resume-2')).toBe(true);

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-2', {approved: false});
            });
            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(setStreamRequest).toHaveBeenCalledTimes(2);
            expect(messages).toHaveLength(4);
        });
    });

    describe('onRequestError', () => {
        it('leaves the error of a start request to the caller', () => {
            const {result} = renderInteractions();

            expect(result.current.onRequestError(500)).toBe(false);
            expect(messages).toHaveLength(2);
        });
    });

    describe('onRequestAbort', () => {
        it('rejects the decision whose request was aborted, so that it can be sent again', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            const rejection = expect(approval).rejects.toThrow('Failed to submit your decision. Please try again.');

            act(() => result.current.onRequestAbort(setStreamRequest.mock.lastCall![0]));

            await rejection;

            expect(messages).toHaveLength(2);
            expect(onPaused).toHaveBeenCalledTimes(1);
            expect(result.current.isTestRunActive('resume-1')).toBe(true);
        });

        it('ignores the abort of the stream that the decision replaced', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });
            act(() => result.current.onRequestAbort({url: '/tests'}));
            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(messages).toHaveLength(3);
        });
    });

    describe('ask_user_question', () => {
        it('names the called workflow that asks', () => {
            const {result} = renderInteractions();

            act(() =>
                result.current.eventHandlers.ask_user_question({...QUESTION_EVENT, workflowLabel: 'Refund customer'})
            );

            expect(JSON.stringify(messages[messages.length - 1].content)).toContain(
                'Asked by the called workflow \u201cRefund customer\u201d.'
            );
        });

        it('shows the question and sends the typed answer', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));

            expect(messages).toHaveLength(2);
            expect(messages[1].content).toContain('**Color**: Which color?');

            let answered: boolean | undefined;

            act(() => {
                answered = result.current.answerQuestion('Blue');
            });

            expect(answered).toBe(true);
            expect(messages[2]).toEqual(EMPTY_ASSISTANT_MESSAGE);
            expect(onResumed).toHaveBeenCalledTimes(1);

            const {init, url} = setStreamRequest.mock.lastCall![0];

            expect(url).toBe(`${BASE_PATH}/workflow-tests/${JOB_ID}/resume`);
            expect(JSON.parse(init.body)).toEqual({answer: 'Blue'});

            act(() => result.current.onRequestSuccess());

            expect(result.current.answerQuestion('Red')).toBe(false);
            expect(setStreamRequest).toHaveBeenCalledTimes(1);
        });

        it('shows which inputs of an approval are invalid and lets it be sent again', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            const rejection = expect(approval).rejects.toThrow(
                "The approval form is incomplete: 'Reason' is required."
            );

            act(
                () =>
                    void result.current.onRequestError(400, {
                        detail: "The approval form is incomplete: 'Reason' is required.",
                        errorCode: 'INVALID_APPROVAL_INPUT',
                    })
            );

            await rejection;

            expect(result.current.isTestRunActive('resume-1')).toBe(true);

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true, reason: 'Budget'});
            });

            act(() => result.current.onRequestSuccess());

            await expect(approval).resolves.toBeUndefined();

            expect(setStreamRequest).toHaveBeenCalledTimes(2);
        });

        it('returns false when no question is pending', () => {
            const {result} = renderInteractions();

            expect(result.current.answerQuestion('Blue')).toBe(false);
            expect(setStreamRequest).not.toHaveBeenCalled();
            expect(messages).toHaveLength(2);
        });

        it.each([
            {jobId: JOB_ID},
            {questions: QUESTION_EVENT.questions},
            {jobId: JOB_ID, questions: [null]},
            {jobId: JOB_ID, questions: [{header: 'Color', question: 'Which color?'}]},
            {jobId: JOB_ID, questions: [{header: 'Color', options: [null], question: 'Which color?'}]},
        ])('ignores the malformed event %j', (data) => {
            const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(data));

            expect(messages[1]).toEqual(EMPTY_ASSISTANT_MESSAGE);
            expect(result.current.answerQuestion('Blue')).toBe(false);
            expect(consoleErrorSpy).toHaveBeenCalledTimes(1);
        });

        it('shows that the run expired and stops waiting for an answer', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));
            act(() => void result.current.answerQuestion('Blue'));

            let consumed: boolean | undefined;

            act(() => {
                consumed = result.current.onRequestError(410);
            });

            expect(consumed).toBe(true);
            expect(messages).toHaveLength(3);
            expect(messages[2]).toEqual({
                content: 'This test run has ended or expired. Send the message again.',
                role: 'assistant',
            });
            expect(result.current.answerQuestion('Blue')).toBe(false);

            act(() => result.current.reset());

            expect(stopRun).not.toHaveBeenCalled();
        });

        it('does not mention an answer link when the answer is refused', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));
            act(() => void result.current.answerQuestion('Blue'));
            act(() => void result.current.onRequestError(400));

            expect(messages[2].content).toBe('Failed to submit your answer (HTTP 400).');
            expect(result.current.answerQuestion('Blue')).toBe(false);
        });

        it.each([
            ['TEST_RUN_OWNER_REQUIRED', 'Only the person who started this test run can answer it.', false],
            [undefined, 'Failed to submit your answer (HTTP 403). Please send it again.', true],
        ])('shows why an answer was refused with status 403 and code %s', (errorCode, errorMessage, retryable) => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));
            act(() => void result.current.answerQuestion('Blue'));
            act(() => void result.current.onRequestError(403, {errorCode}));

            expect(messages[2].content).toBe(errorMessage);
            expect(result.current.isQuestionPending()).toBe(retryable);
        });

        it('says whether a question waits for an answer', () => {
            const {result} = renderInteractions();

            expect(result.current.isQuestionPending()).toBe(false);

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));

            expect(result.current.isQuestionPending()).toBe(true);

            act(() => void result.current.answerQuestion('Blue'));

            expect(result.current.isQuestionPending()).toBe(false);
        });

        it('takes the answer again after a failure that can be retried', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));
            act(() => void result.current.answerQuestion('Blue'));
            act(() => void result.current.onRequestError(500));

            expect(messages[2].content).toBe('Failed to submit your answer (HTTP 500). Please send it again.');

            let answered: boolean | undefined;

            act(() => {
                answered = result.current.answerQuestion('Blue');
            });

            expect(answered).toBe(true);
            expect(setStreamRequest).toHaveBeenCalledTimes(2);
        });
    });

    describe('suspended', () => {
        it('reports the pause', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.suspended({jobId: JOB_ID}));

            expect(onPaused).toHaveBeenCalledTimes(1);
            expect(messages).toHaveLength(2);
        });

        it('lets reset stop the run when its approval event was malformed', () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request({jobId: JOB_ID}));
            act(() => result.current.eventHandlers.suspended({jobId: JOB_ID}));
            act(() => result.current.reset());

            expect(stopRun).toHaveBeenCalledExactlyOnceWith(JOB_ID);
        });

        it('calls the callback of the latest render from a handler of an earlier one', () => {
            const latestOnPaused = vi.fn();

            const {rerender, result} = renderInteractions();

            const {suspended} = result.current.eventHandlers;

            rerender({onPaused: latestOnPaused});

            act(() => suspended({jobId: JOB_ID}));

            expect(latestOnPaused).toHaveBeenCalledTimes(1);
            expect(onPaused).not.toHaveBeenCalled();
        });
    });

    describe('reset', () => {
        it('stops the paused run and ends its card', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => result.current.reset());

            expect(stopRun).toHaveBeenCalledExactlyOnceWith(JOB_ID);
            expect(result.current.isTestRunActive('resume-1')).toBe(false);

            act(() => result.current.reset());

            expect(stopRun).toHaveBeenCalledTimes(1);
        });

        it('clears the pending question', () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.ask_user_question(QUESTION_EVENT));
            act(() => result.current.reset());

            expect(stopRun).toHaveBeenCalledExactlyOnceWith(JOB_ID);
            expect(result.current.answerQuestion('Blue')).toBe(false);
            expect(setStreamRequest).not.toHaveBeenCalled();
        });

        it('rejects a decision that is still being sent and cancels its request', async () => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            let approval!: Promise<void>;

            act(() => {
                approval = result.current.resolveApproval('resume-1', {approved: true});
            });

            const rejection = expect(approval).rejects.toThrow(TEST_RUN_ENDED_MESSAGE);

            act(() => result.current.reset());

            await rejection;

            expect(messages).toHaveLength(2);
            expect(onPaused).toHaveBeenCalledTimes(1);
            expect(setStreamRequest).toHaveBeenLastCalledWith(null);
            expect(stopRun).toHaveBeenCalledExactlyOnceWith(JOB_ID);
            expect(result.current.onRequestError(500)).toBe(false);
        });

        it('stops nothing before a run started', () => {
            const {result} = renderInteractions();

            act(() => result.current.reset());

            expect(closeStream).not.toHaveBeenCalled();
            expect(onPaused).not.toHaveBeenCalled();
            expect(stopRun).not.toHaveBeenCalled();
        });

        it.each([
            ['stops the run that continues after a decision', false],
            ['stops nothing when the run that continued after a decision ended', true],
        ])('%s', (_, runEnded) => {
            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => void result.current.resolveApproval('resume-1', {approved: true}));
            act(() => result.current.onRequestSuccess());

            if (runEnded) {
                act(() => result.current.onRunEnded());
            }

            act(() => result.current.reset());
            act(() => result.current.reset());

            expect(stopRun.mock.calls).toEqual(runEnded ? [] : [[JOB_ID]]);
        });

        it('stops the run through the workflow test API by default', () => {
            const {result} = renderInteractions({stopRun: undefined});

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));
            act(() => result.current.reset());

            expect(hoisted.stopWorkflowTest).toHaveBeenCalledExactlyOnceWith({jobId: JOB_ID}, {keepalive: true});
        });

        it('keeps a failed stop request away from the caller', async () => {
            const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

            stopRun.mockRejectedValue(new TypeError('Failed to fetch'));

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            await act(async () => result.current.reset());

            expect(consoleErrorSpy).toHaveBeenCalledTimes(1);
            expect(toast.error).toHaveBeenCalledExactlyOnceWith(
                'Failed to stop the test run. It may still be running.'
            );
            expect(result.current.isTestRunActive('resume-1')).toBe(false);
        });

        it('says that a refused stop request failed', async () => {
            const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

            stopRun.mockRejectedValue(new ResponseError(new Response(null, {status: 500})));

            const {result} = renderInteractions();

            act(() => result.current.eventHandlers.approval_request(APPROVAL_EVENT));

            await act(async () => result.current.reset());

            expect(consoleErrorSpy).toHaveBeenCalledTimes(1);
            expect(toast.error).toHaveBeenCalledOnce();
        });

        describe('after a stop request failed', () => {
            beforeEach(() => {
                vi.spyOn(console, 'error').mockImplementation(() => {});

                stopRun.mockRejectedValueOnce(new TypeError('Failed to fetch'));
            });

            it.each([
                [
                    'a paused run',
                    (interactions: UseTestRunInteractionsResultI) => {
                        interactions.eventHandlers.approval_request(APPROVAL_EVENT);
                    },
                ],
                [
                    'a working run',
                    (interactions: UseTestRunInteractionsResultI) => {
                        interactions.onRunStarted({jobId: JOB_ID});
                    },
                ],
            ])('stops %s again with the next reset, until the stop succeeds', async (_, startRun) => {
                const {result} = renderInteractions();

                act(() => startRun(result.current));

                await act(async () => result.current.reset());

                expect(stopRun.mock.calls).toEqual([[JOB_ID]]);

                await act(async () => result.current.reset());
                await act(async () => result.current.reset());

                expect(stopRun.mock.calls).toEqual([[JOB_ID], [JOB_ID]]);
            });

            it('stops a run that started after its chat was reset again with the next reset', async () => {
                const {result} = renderInteractions();

                act(() => result.current.startRun({url: '/run'}));

                const {onAbandonedStart} = setStreamRequest.mock.lastCall![0];

                act(() => result.current.reset());

                await act(async () => onAbandonedStart({jobId: JOB_ID}));
                await act(async () => result.current.reset());

                expect(stopRun.mock.calls).toEqual([[JOB_ID], [JOB_ID]]);
            });

            it('stops the failed run and the next one', async () => {
                const {result} = renderInteractions();

                act(() => result.current.onRunStarted({jobId: JOB_ID}));

                await act(async () => result.current.reset());

                act(() => result.current.onRunStarted({jobId: 'job-2'}));

                await act(async () => result.current.reset());

                expect(stopRun.mock.calls).toEqual([[JOB_ID], [JOB_ID], ['job-2']]);
            });
        });
    });
});
