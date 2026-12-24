import {ResumeError, TEST_RUN_ENDED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import {SSERequestType} from '@/shared/hooks/useSSE';
import {
    ApprovalRequestEventI,
    AskUserQuestionEventI,
    AskUserQuestionI,
    ResumeFailureI,
    formatAskUserQuestionMessage,
    getCalledWorkflowMessage,
    getResumeFailure,
} from '@/shared/util/assistant-message-utils';
import {
    INVALID_APPROVAL_INPUT_ERROR_CODE,
    type ProblemDetailI,
    TEST_RUN_OWNER_REQUIRED_ERROR_CODE,
} from '@/shared/util/problem-detail-utils';
import {reportFailedTestRunStop} from '@/shared/util/reportFailedTestRunStop';
import {stopWorkflowTestRun} from '@/shared/util/stopWorkflowTestRun';
import {getStartedRunId, withStopOnAbandonedStart} from '@/shared/util/testRunRequest';
import {getTestRunResumeRequest} from '@/shared/util/testWorkflow-utils';
import {ThreadMessageLike} from '@assistant-ui/react';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';

const TEST_RUN_EXPIRED_MESSAGE = 'This test run has ended or expired. Send the message again.';
const TEST_RUN_OWNER_REQUIRED_MESSAGE = 'Only the person who started this test run can answer it.';

export interface UseTestRunInteractionsPropsI {
    closeStream: () => void;
    getResumeRequest?: (jobId: string, payload: Record<string, unknown>) => {init: RequestInit; url: string};
    onPaused: () => void;
    onPausedChange?: (paused: boolean) => void;
    onResumed: () => void;
    placeAssistantContent: (content: ThreadMessageLike['content']) => void;
    removeLastAssistantMessage: () => void;
    setMessage: (message: ThreadMessageLike) => void;
    setStreamRequest: (request: SSERequestType) => void;
    stopRun?: (jobId: string) => Promise<void>;
}

export interface UseTestRunInteractionsResultI {
    answerQuestion: (answer: string) => boolean;
    eventHandlers: {
        approval_request: (data: unknown) => void;
        ask_user_question: (data: unknown) => void;
        suspended: (data: unknown) => void;
    };
    isQuestionPending: () => boolean;
    isTestRunActive: (resumeId: string) => boolean;
    onConnectionLost: () => void;
    onRequestAbort: (request: SSERequestType) => void;
    onRequestError: (status: number | null, problemDetail?: ProblemDetailI | null) => boolean;
    onRequestSuccess: () => void;
    onRunEnded: () => void;
    onRunStarted: (data: unknown) => void;
    reset: () => void;
    resetPausedRun: () => void;
    resolveApproval: (resumeId: string, payload: Record<string, unknown>) => Promise<void>;
    startRun: (request: NonNullable<SSERequestType>) => void;
}

interface ActiveRunI {
    runId?: string;
}

interface PendingApprovalI {
    promise: Promise<void>;
    reject: (error: Error) => void;
    resolve: () => void;
    resumeId: string;
}

interface PendingResumeI {
    approval?: PendingApprovalI;
    jobId: string;
    request: SSERequestType;
}

const isApprovalRequestEvent = (data: unknown): data is ApprovalRequestEventI & {jobId: string} => {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const {jobId, resumeId} = data as Partial<ApprovalRequestEventI>;

    return typeof jobId === 'string' && typeof resumeId === 'string';
};

const isAskUserQuestion = (data: unknown): data is AskUserQuestionI => {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const {options, question} = data as Partial<AskUserQuestionI>;

    return (
        typeof question === 'string' &&
        Array.isArray(options) &&
        options.every((option) => typeof option === 'object' && option !== null)
    );
};

const isAskUserQuestionEvent = (data: unknown): data is AskUserQuestionEventI & {jobId: string} => {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const {jobId, questions} = data as Partial<AskUserQuestionEventI>;

    return typeof jobId === 'string' && Array.isArray(questions) && questions.every(isAskUserQuestion);
};

const isSuspendedEvent = (data: unknown): data is {jobId: string} =>
    typeof data === 'object' && data !== null && typeof (data as {jobId?: unknown}).jobId === 'string';

const getStatusMessage = (status: number | null, problemDetail?: ProblemDetailI | null): string | undefined => {
    if (status === 410) {
        return TEST_RUN_EXPIRED_MESSAGE;
    }

    return status === 403 && problemDetail?.errorCode === TEST_RUN_OWNER_REQUIRED_ERROR_CODE
        ? TEST_RUN_OWNER_REQUIRED_MESSAGE
        : undefined;
};

const getApprovalError = (status: number | null, problemDetail?: ProblemDetailI | null): Error => {
    const statusMessage = getStatusMessage(status, problemDetail);

    if (statusMessage) {
        return new Error(statusMessage);
    }

    if (problemDetail?.errorCode === INVALID_APPROVAL_INPUT_ERROR_CODE && problemDetail.detail) {
        return new Error(problemDetail.detail);
    }

    return status === null
        ? new ResumeError(status)
        : new Error(`Failed to submit your decision (HTTP ${status}). Please try again.`);
};

const getAnswerFailure = (status: number | null, problemDetail?: ProblemDetailI | null): ResumeFailureI => {
    const statusMessage = getStatusMessage(status, problemDetail);

    if (statusMessage) {
        return {message: statusMessage, retryable: false};
    }

    if (status === 400) {
        return {message: `Failed to submit your answer (HTTP ${status}).`, retryable: false};
    }

    if (status === 403) {
        return {message: `Failed to submit your answer (HTTP ${status}). Please send it again.`, retryable: true};
    }

    return getResumeFailure(status);
};

export function useTestRunInteractions(props: UseTestRunInteractionsPropsI): UseTestRunInteractionsResultI {
    const [jobIds, setJobIds] = useState<ReadonlyMap<string, string>>(new Map());

    const activeRunRef = useRef<ActiveRunI | null>(null);
    const failedStopRunIdsRef = useRef(new Set<string>());
    const jobIdsRef = useRef<ReadonlyMap<string, string>>(jobIds);
    const pausedJobIdRef = useRef<string | null>(null);
    const pendingQuestionJobIdRef = useRef<string | null>(null);
    const pendingResumeRef = useRef<PendingResumeI | null>(null);
    const propsRef = useRef(props);

    const updateJobIds = useCallback((updatedJobIds: ReadonlyMap<string, string>) => {
        jobIdsRef.current = updatedJobIds;

        setJobIds(updatedJobIds);
    }, []);

    const eventHandlers = useMemo(
        () => ({
            approval_request: (data: unknown) => {
                if (!isApprovalRequestEvent(data)) {
                    console.error('Received malformed approval_request event:', data);

                    return;
                }

                const {
                    channels,
                    expiresAt,
                    formDescription,
                    formTitle,
                    inputs,
                    jobId,
                    requestKind,
                    resumeId,
                    workflowLabel,
                } = data;

                pausedJobIdRef.current = jobId;

                updateJobIds(new Map(jobIdsRef.current).set(resumeId, jobId));

                propsRef.current.placeAssistantContent([
                    {
                        data: {
                            channels,
                            expiresAt,
                            formDescription,
                            formTitle,
                            hasInputs: Array.isArray(inputs) && inputs.length > 0,
                            inputs,
                            jobId,
                            kind: 'approval-request',
                            requestKind,
                            resumeId,
                            workflowLabel,
                        },
                        type: 'data-approval-request',
                    },
                ]);
            },
            ask_user_question: (data: unknown) => {
                if (!isAskUserQuestionEvent(data)) {
                    console.error('Received malformed ask_user_question event:', data);

                    return;
                }

                pausedJobIdRef.current = data.jobId;
                pendingQuestionJobIdRef.current = data.jobId;

                const questionMessage = formatAskUserQuestionMessage(data);

                propsRef.current.placeAssistantContent(
                    data.workflowLabel
                        ? `${getCalledWorkflowMessage(data.workflowLabel)}\n\n${questionMessage}`
                        : questionMessage
                );
            },
            suspended: (data: unknown) => {
                if (isSuspendedEvent(data)) {
                    activeRunRef.current = null;
                    pausedJobIdRef.current = data.jobId;

                    propsRef.current.onPausedChange?.(true);
                }

                propsRef.current.onPaused();
            },
        }),
        [updateJobIds]
    );

    const startResume = useCallback((jobId: string, payload: Record<string, unknown>, approval?: PendingApprovalI) => {
        const {getResumeRequest = getTestRunResumeRequest, onResumed, setMessage, setStreamRequest} = propsRef.current;

        const resumeRequest = getResumeRequest(jobId, payload);

        pendingResumeRef.current = {approval, jobId, request: resumeRequest};

        setMessage({content: '', role: 'assistant'});
        setStreamRequest(resumeRequest);
        onResumed();
    }, []);

    const answerQuestion = useCallback(
        (answer: string) => {
            const jobId = pendingQuestionJobIdRef.current;

            if (!jobId) {
                return false;
            }

            startResume(jobId, {answer});

            pendingQuestionJobIdRef.current = null;

            return true;
        },
        [startResume]
    );

    const isQuestionPending = useCallback(() => pendingQuestionJobIdRef.current !== null, []);

    const isTestRunActive = useCallback((resumeId: string) => jobIds.has(resumeId), [jobIds]);

    const onConnectionLost = useCallback(() => {
        if (!activeRunRef.current?.runId) {
            activeRunRef.current = null;
        }
    }, []);

    const onRequestError = useCallback(
        (status: number | null, problemDetail?: ProblemDetailI | null) => {
            const pendingResume = pendingResumeRef.current;

            if (!pendingResume) {
                onConnectionLost();

                return false;
            }

            pendingResumeRef.current = null;

            if (status === 410) {
                pausedJobIdRef.current = null;

                propsRef.current.onPausedChange?.(false);
            }

            const {approval, jobId} = pendingResume;
            const {onPaused, removeLastAssistantMessage, setMessage} = propsRef.current;

            removeLastAssistantMessage();
            onPaused();

            if (approval) {
                approval.reject(getApprovalError(status, problemDetail));

                return true;
            }

            const {message, retryable} = getAnswerFailure(status, problemDetail);

            if (retryable) {
                pendingQuestionJobIdRef.current = jobId;
            }

            setMessage({content: message, role: 'assistant'});

            return true;
        },
        [onConnectionLost]
    );

    const onRequestAbort = useCallback(
        (request: SSERequestType) => {
            if (pendingResumeRef.current?.request === request) {
                onRequestError(null);
            }
        },
        [onRequestError]
    );

    const onRequestSuccess = useCallback(() => {
        const pendingResume = pendingResumeRef.current;

        if (!pendingResume) {
            return;
        }

        activeRunRef.current = {runId: pendingResume.jobId};
        pausedJobIdRef.current = null;
        pendingResumeRef.current = null;

        propsRef.current.onPausedChange?.(false);

        const {approval} = pendingResume;

        if (approval) {
            const remainingJobIds = new Map(jobIdsRef.current);

            remainingJobIds.delete(approval.resumeId);

            updateJobIds(remainingJobIds);

            approval.resolve();
        }
    }, [updateJobIds]);

    const onRunEnded = useCallback(() => {
        activeRunRef.current = null;
    }, []);

    const onRunStarted = useCallback((data: unknown) => {
        activeRunRef.current = {runId: getStartedRunId(data)};
    }, []);

    const stopTestRun = useCallback((runId: string) => {
        const {stopRun = stopWorkflowTestRun} = propsRef.current;

        failedStopRunIdsRef.current.delete(runId);

        stopRun(runId).catch((error) => {
            failedStopRunIdsRef.current.add(runId);

            reportFailedTestRunStop(error);
        });
    }, []);

    const reset = useCallback(() => {
        const activeRun = activeRunRef.current;
        const pendingResume = pendingResumeRef.current;
        const runId = pausedJobIdRef.current ?? activeRun?.runId;
        const {closeStream, onPaused, removeLastAssistantMessage, setStreamRequest} = propsRef.current;

        activeRunRef.current = null;
        pausedJobIdRef.current = null;
        pendingQuestionJobIdRef.current = null;
        pendingResumeRef.current = null;

        propsRef.current.onPausedChange?.(false);

        if (jobIdsRef.current.size > 0) {
            updateJobIds(new Map());
        }

        if (pendingResume) {
            removeLastAssistantMessage();

            pendingResume.approval?.reject(new Error(TEST_RUN_ENDED_MESSAGE));
        }

        if (pendingResume || activeRun) {
            closeStream();
            setStreamRequest(null);
            onPaused();
        }

        [...failedStopRunIdsRef.current].forEach(stopTestRun);

        if (runId) {
            stopTestRun(runId);
        }
    }, [stopTestRun, updateJobIds]);

    const resetPausedRun = useCallback(() => {
        if (pausedJobIdRef.current) {
            reset();
        }
    }, [reset]);

    const resolveApproval = useCallback(
        (resumeId: string, payload: Record<string, unknown>) => {
            const pendingResume = pendingResumeRef.current;

            if (pendingResume?.approval?.resumeId === resumeId) {
                return pendingResume.approval.promise;
            }

            const jobId = jobIdsRef.current.get(resumeId);

            if (jobId && pendingResume) {
                return Promise.reject(new ResumeError(null));
            }

            if (!jobId) {
                return Promise.reject(new Error(TEST_RUN_ENDED_MESSAGE));
            }

            let reject!: PendingApprovalI['reject'];
            let resolve!: PendingApprovalI['resolve'];

            const promise = new Promise<void>((resolvePromise, rejectPromise) => {
                reject = rejectPromise;
                resolve = resolvePromise;
            });

            startResume(jobId, payload, {promise, reject, resolve, resumeId});

            return promise;
        },
        [startResume]
    );

    const startRun = useCallback(
        (request: NonNullable<SSERequestType>) => {
            activeRunRef.current = {};

            propsRef.current.setStreamRequest(withStopOnAbandonedStart(request, stopTestRun));
        },
        [stopTestRun]
    );

    useEffect(() => {
        propsRef.current = props;
    }, [props]);

    return {
        answerQuestion,
        eventHandlers,
        isQuestionPending,
        isTestRunActive,
        onConnectionLost,
        onRequestAbort,
        onRequestError,
        onRequestSuccess,
        onRunEnded,
        onRunStarted,
        reset,
        resetPausedRun,
        resolveApproval,
        startRun,
    };
}
