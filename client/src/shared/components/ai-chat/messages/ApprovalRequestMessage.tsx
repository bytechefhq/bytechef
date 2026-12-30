import Button from '@/components/Button/Button';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {
    REVIEWER_REQUIRED_MESSAGE,
    ResumeError,
    TEST_RUN_ENDED_MESSAGE,
    useApprovalResolution,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import ApprovalForm from '@/shared/components/approval-form/ApprovalForm';
import {ApprovalFormFromJSON} from '@/shared/middleware/platform/workflow/execution';
import {useResumeJobMutation} from '@/shared/mutations/platform/resumeJobs.mutations';
import {ApprovalChannelI, getCalledWorkflowMessage} from '@/shared/util/assistant-message-utils';
import {DataMessagePartProps} from '@assistant-ui/react';
import {ShieldCheckIcon} from 'lucide-react';
import {useMemo, useState} from 'react';

export type AskedInType = 'APPROVAL_TASKS' | 'ELSEWHERE';

export type ClosedRunType = 'ENDED' | 'FINISHED';

export interface ApprovalRequestDataI {
    answered?: boolean;
    approved?: boolean | null;
    askedIn?: AskedInType;
    channels?: ApprovalChannelI[];
    closed?: boolean;
    closedRun?: ClosedRunType;
    expiresAt?: string;
    formDescription?: string;
    formTitle?: string;
    formUrl?: string;
    hasInputs?: boolean;
    inputs?: unknown[];
    jobId?: string;
    kind: 'approval-request';
    requestKind?: string;
    respondentsAsked?: boolean;
    resumeId: string;
    workflowLabel?: string;
    working?: boolean;
}

const CLOSED_RUN_MESSAGES: Record<ClosedRunType, string> = {
    ENDED: 'The run ended without an answer.',
    FINISHED: 'The run finished.',
};

const HEADERS_BY_REQUEST_KIND: Record<string, string> = {
    FORM: 'Form',
    QUESTION: 'Question',
};

const ASKED_IN_LABELS: Record<AskedInType, string> = {
    APPROVAL_TASKS: 'under Approval Tasks',
    ELSEWHERE: 'outside this chat',
};

const getAskedInMessage = (askedIn: AskedInType, requestKind?: string): string =>
    requestKind && HEADERS_BY_REQUEST_KIND[requestKind]
        ? `This question was asked ${ASKED_IN_LABELS[askedIn]}. The workflow continues here after someone answers it.`
        : `This approval was asked ${ASKED_IN_LABELS[askedIn]}. The workflow continues here after the decision.`;

const getDeployedChannelsMessage = (channels: ApprovalChannelI[] = []): string | null => {
    const channelLabels = channels
        .filter(({clusterElementName, componentName}) => clusterElementName !== 'chat' || componentName !== 'chat')
        .map(({label}) => label);

    const labels = [...new Set(channelLabels)];

    if (labels.length === 0) {
        return null;
    }

    const lastLabel = labels[labels.length - 1];
    const labelList = labels.length === 1 ? lastLabel : `${labels.slice(0, -1).join(', ')} and ${lastLabel}`;

    return `In a deployed run, this request also goes to ${labelList}.`;
};

const getClosedMessage = ({closed, closedRun, working}: ApprovalRequestDataI): string | null => {
    if (closed) {
        return closedRun ? `This request is closed. ${CLOSED_RUN_MESSAGES[closedRun]}` : 'This request is closed.';
    }

    return working ? 'This request is closed. The agent is working.' : null;
};

interface SomeoneElseMessagePropsI {
    formUrl?: string;
    respondentsAsked: boolean;
}

const SomeoneElseMessage = ({formUrl, respondentsAsked}: SomeoneElseMessagePropsI) => {
    if (respondentsAsked) {
        return (
            <div className="text-sm text-muted-foreground">
                Someone else has to approve this. The people who can were asked on their Approval Tasks page.
            </div>
        );
    }

    if (!formUrl) {
        return <div className="text-sm text-muted-foreground">Someone else has to approve this.</div>;
    }

    return (
        <div className="text-sm text-muted-foreground">
            <p>Someone else has to approve this. Send this link to someone who can approve:</p>

            <a className="break-all underline" href={formUrl} rel="noreferrer" target="_blank">
                {formUrl}
            </a>
        </div>
    );
};

const toAnswerError = (error: unknown): unknown => {
    if (!(error instanceof ResumeError) || error.status === 403) {
        return error;
    }

    return new Error(
        error.status === 410
            ? 'This request was already answered or has expired.'
            : 'Failed to send your answer. Please try again.'
    );
};

const formatExpiry = (expiresAt?: string): string | null => {
    if (!expiresAt) {
        return null;
    }

    const timestamp = Date.parse(expiresAt);

    if (Number.isNaN(timestamp)) {
        return null;
    }

    return new Date(timestamp).toLocaleString();
};

const ApprovalRequestMessage = ({data}: DataMessagePartProps<ApprovalRequestDataI>) => {
    const [comment, setComment] = useState('');
    const [submittedAnswer, setSubmittedAnswer] = useState(false);
    const [submittedApproval, setSubmittedApproval] = useState<boolean | null>(null);
    const [submitError, setSubmitError] = useState<string | null>(null);
    const [submitting, setSubmitting] = useState(false);

    const approvalResolution = useApprovalResolution();

    const resumeJobMutation = useResumeJobMutation();

    const resumeId = data.resumeId;

    const resolveApproval = approvalResolution?.resolveApproval;

    const submitHandler = useMemo(() => {
        if (!resolveApproval || !resumeId) {
            return undefined;
        }

        return async (formData: Record<string, unknown>, approved: boolean) => {
            await resolveApproval(resumeId, {...formData, approved});
        };
    }, [resolveApproval, resumeId]);

    const answerHandler = useMemo(() => {
        if (!resolveApproval || !resumeId) {
            return undefined;
        }

        return async (formData: Record<string, unknown>) => {
            try {
                await resolveApproval(resumeId, formData);
            } catch (error) {
                throw toAnswerError(error);
            }
        };
    }, [resolveApproval, resumeId]);

    const {inputs, requestKind} = data;

    const testRunApprovalForm = useMemo(
        () => (inputs?.length ? ApprovalFormFromJSON({inputs, requestKind}) : undefined),
        [inputs, requestKind]
    );

    if (!resumeId) {
        return null;
    }

    const expiryLabel = formatExpiry(data.expiresAt);
    const answered = data.answered || submittedAnswer;
    const resolved = data.approved === undefined ? submittedApproval : data.approved;

    const closedMessage = getClosedMessage(data);

    const testRun = !!data.jobId && !data.formUrl;

    const deployedChannelsMessage = testRun ? getDeployedChannelsMessage(data.channels) : null;
    const testRunEnded = testRun && !submitting && approvalResolution?.isTestRunActive?.(resumeId) === false;

    const disabled = submitting || testRunEnded;

    const submitTestRunAnswer = async (formData: Record<string, unknown>) => {
        setSubmitting(true);

        try {
            await answerHandler?.(formData);

            setSubmittedAnswer(true);
        } finally {
            setSubmitting(false);
        }
    };

    const submitDecision = async (formData: Record<string, unknown>, approved: boolean) => {
        setSubmitting(true);

        try {
            if (submitHandler) {
                await submitHandler(formData, approved);
            } else {
                await resumeJobMutation.mutateAsync({approved, data: formData, id: resumeId});
            }

            setSubmittedApproval(approved);
        } finally {
            setSubmitting(false);
        }
    };

    const resolve = async (approved: boolean) => {
        setSubmitError(null);

        const trimmedComment = comment.trim();

        try {
            await submitDecision(trimmedComment ? {comment: trimmedComment} : {}, approved);
        } catch (error) {
            setSubmitError(
                error instanceof Error ? error.message : 'Failed to submit your decision. Please try again.'
            );
        }
    };

    return (
        <div className="mt-2 flex flex-col gap-3 rounded-md border border-border bg-muted/30 p-3">
            <div className="flex items-center gap-2 text-xs font-medium tracking-wide text-muted-foreground uppercase">
                <ShieldCheckIcon className="size-3.5" />

                {(requestKind && HEADERS_BY_REQUEST_KIND[requestKind]) || 'Approval required'}
            </div>

            {!testRun &&
                (!data.hasInputs || data.askedIn || data.respondentsAsked !== undefined) &&
                !answered &&
                resolved === null &&
                !closedMessage &&
                expiryLabel && <div className="text-xs text-muted-foreground">Expires {expiryLabel}</div>}

            {answered ? (
                <div className="text-sm text-muted-foreground" role="status">
                    Answered. The workflow is continuing.
                </div>
            ) : resolved !== null ? (
                <div className="text-sm text-muted-foreground" role="status">
                    {resolved ? 'Approved — the workflow is continuing.' : 'Discarded.'}
                </div>
            ) : closedMessage ? (
                <>
                    <div className="text-sm font-semibold">{data.formTitle || 'Approval requested'}</div>

                    <div className="text-sm text-muted-foreground" role="status">
                        {closedMessage}
                    </div>
                </>
            ) : data.askedIn ? (
                <>
                    <div className="text-sm font-semibold">{data.formTitle || 'Approval requested'}</div>

                    <div className="text-sm text-muted-foreground" role="status">
                        {getAskedInMessage(data.askedIn, requestKind)}
                    </div>
                </>
            ) : data.respondentsAsked !== undefined ? (
                <>
                    <div className="text-sm font-semibold">{data.formTitle || 'Approval requested'}</div>

                    {data.formDescription && (
                        <div className="text-sm whitespace-pre-line text-muted-foreground">{data.formDescription}</div>
                    )}

                    <SomeoneElseMessage formUrl={data.formUrl} respondentsAsked={data.respondentsAsked} />
                </>
            ) : data.hasInputs && !testRun ? (
                <ApprovalForm
                    answerHandler={answerHandler}
                    formUrl={data.formUrl}
                    id={resumeId}
                    inChat
                    showHeader
                    submitHandler={submitHandler}
                />
            ) : (
                <>
                    <div className="text-sm font-semibold">{data.formTitle || 'Approval requested'}</div>

                    {data.formDescription && (
                        <div className="text-sm whitespace-pre-line text-muted-foreground">{data.formDescription}</div>
                    )}

                    {testRun && data.workflowLabel && (
                        <div className="text-xs text-muted-foreground">
                            {getCalledWorkflowMessage(data.workflowLabel)}
                        </div>
                    )}

                    {deployedChannelsMessage && (
                        <div className="text-xs text-muted-foreground">{deployedChannelsMessage}</div>
                    )}

                    {testRun && testRunApprovalForm ? (
                        <ApprovalForm
                            answerHandler={submitTestRunAnswer}
                            approvalForm={testRunApprovalForm}
                            disabled={testRunEnded}
                            id={resumeId}
                            showHeader={false}
                            submitHandler={submitDecision}
                        />
                    ) : (
                        <>
                            <div className="space-y-2">
                                <Label htmlFor={`approval-comment-${resumeId}`}>Comment (optional)</Label>

                                <Textarea
                                    disabled={disabled}
                                    id={`approval-comment-${resumeId}`}
                                    onChange={(event) => setComment(event.target.value)}
                                    placeholder="Add a note for the requester — included whether you approve or discard."
                                    value={comment}
                                />
                            </div>

                            {submitError && !testRunEnded && (
                                <div className="text-sm text-destructive" role="alert">
                                    {submitError}

                                    {data.formUrl && submitError !== REVIEWER_REQUIRED_MESSAGE && (
                                        <>
                                            {' '}
                                            <a
                                                className="underline"
                                                href={data.formUrl}
                                                rel="noreferrer"
                                                target="_blank"
                                            >
                                                Open the approval form
                                            </a>
                                        </>
                                    )}
                                </div>
                            )}

                            <div className="flex gap-3">
                                <Button disabled={disabled} onClick={() => resolve(true)} size="sm" type="button">
                                    {submitting ? 'Submitting…' : 'Approve'}
                                </Button>

                                <Button
                                    disabled={disabled}
                                    onClick={() => resolve(false)}
                                    size="sm"
                                    type="button"
                                    variant="outline"
                                >
                                    {submitting ? 'Submitting…' : 'Discard'}
                                </Button>
                            </div>
                        </>
                    )}

                    {testRunEnded && <div className="text-xs text-muted-foreground">{TEST_RUN_ENDED_MESSAGE}</div>}
                </>
            )}
        </div>
    );
};

export default ApprovalRequestMessage;
