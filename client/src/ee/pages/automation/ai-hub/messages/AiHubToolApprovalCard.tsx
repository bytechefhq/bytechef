import {ToolFallbackApproval} from '@/components/assistant-ui/tool-fallback';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {type ToolApprovalArtifactI} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import ErrorBoundary from '@/shared/error/ErrorBoundary';
import {type ToolApprovalResponse, type ToolCallMessagePartProps} from '@assistant-ui/react';
import {WrenchIcon} from 'lucide-react';
import {useId, useLayoutEffect, useState} from 'react';

import ToolApprovalBlockedReason, {BODY_NOT_SHOWN} from './ToolApprovalBlockedReason';
import ToolApprovalDecision from './ToolApprovalDecision';
import {TOOL_APPROVAL_BODIES, type ToolApprovalBodyProps} from './toolApprovalBodies';

const ARGUMENT_COLLAPSE_LENGTH = 200;

const formatArgumentValue = (value: unknown): string => (typeof value === 'string' ? value : JSON.stringify(value));

const resolvedStatusMessage = (
    status: string | undefined,
    executionError: string | undefined | null
): string | null => {
    switch (status) {
        case 'APPROVED':
            return 'Approved - the tool ran.';
        case 'EXPIRED':
            return 'Expired.';
        case 'FAILED':
            return `Failed: ${executionError ?? 'unknown error'}`;
        case 'REJECTED':
            return 'Rejected.';
        case 'SUPERSEDED':
            return 'Superseded by a newer message.';
        default:
            return null;
    }
};

const ToolApprovalArgumentRow = ({label, value}: {label: string; value: string}) => {
    const [expanded, setExpanded] = useState(false);

    const isLong = value.length > ARGUMENT_COLLAPSE_LENGTH;
    const displayValue = isLong && !expanded ? `${value.slice(0, ARGUMENT_COLLAPSE_LENGTH)}…` : value;

    return (
        <div className="grid grid-cols-[minmax(0,120px)_1fr] gap-2 text-sm">
            <dt className="truncate font-medium text-muted-foreground">{label}</dt>

            <dd className="min-w-0 break-words whitespace-pre-wrap">
                {displayValue}

                {isLong && (
                    <button
                        className="ml-1 text-xs text-muted-foreground underline"
                        onClick={() => setExpanded((current) => !current)}
                        type="button"
                    >
                        {expanded ? 'Show less' : 'Show more'}
                    </button>
                )}
            </dd>
        </div>
    );
};

const FailedApprovalBody = ({blockedReasonId, onBlockedChange, resolved}: Omit<ToolApprovalBodyProps, 'args'>) => {
    useLayoutEffect(() => onBlockedChange(true), [onBlockedChange]);

    return resolved ? (
        <p className="text-sm text-muted-foreground">This request could not be shown.</p>
    ) : (
        <ToolApprovalBlockedReason block={BODY_NOT_SHOWN} id={blockedReasonId} />
    );
};

interface AiHubToolApprovalCardProps {
    approval: NonNullable<ToolCallMessagePartProps['approval']>;
    args: Record<string, unknown> | undefined;
    artifact: ToolApprovalArtifactI;
    respondToApproval: ToolCallMessagePartProps['respondToApproval'];
    toolName: string;
}

const AiHubToolApprovalCard = ({approval, args, artifact, respondToApproval, toolName}: AiHubToolApprovalCardProps) => {
    const [blocked, setBlocked] = useState(true);
    const [comment, setComment] = useState('');
    const [submitAttempt, setSubmitAttempt] = useState(0);
    const [submitError, setSubmitError] = useState<string | null>(null);

    const blockedReasonId = useId();

    const toolArguments = args ?? {};
    const ApprovalBody =
        !artifact.componentName && Object.hasOwn(TOOL_APPROVAL_BODIES, toolName)
            ? TOOL_APPROVAL_BODIES[toolName]
            : undefined;
    const statusMessage =
        artifact.resolutionNote ?? resolvedStatusMessage(artifact.resolvedStatus, artifact.executionError);

    const respondWithComment = async (response: ToolApprovalResponse) => {
        setSubmitError(null);

        const trimmedComment = comment.trim();

        try {
            await respondToApproval({...response, reason: trimmedComment || undefined});
        } catch (error) {
            setSubmitError(
                error instanceof Error ? error.message : 'Failed to submit your decision. Please try again.'
            );
            setSubmitAttempt((attempt) => attempt + 1);
        }
    };

    return (
        <div className="mt-2 flex flex-col gap-3 rounded-md border border-border bg-muted/30 p-3">
            <div className="flex items-center gap-2 text-xs font-medium tracking-wide text-muted-foreground uppercase">
                <WrenchIcon className="size-3.5" />
                Tool approval required
            </div>

            <div className="text-sm font-semibold">
                {artifact.componentName ? `${artifact.componentName}/${toolName}` : toolName}
            </div>

            {ApprovalBody && (
                <ErrorBoundary
                    fallback={
                        <FailedApprovalBody
                            blockedReasonId={blockedReasonId}
                            onBlockedChange={setBlocked}
                            resolved={statusMessage !== null}
                        />
                    }
                >
                    <ApprovalBody
                        args={toolArguments}
                        blockedReasonId={blockedReasonId}
                        onBlockedChange={setBlocked}
                        resolved={statusMessage !== null}
                    />
                </ErrorBoundary>
            )}

            {!ApprovalBody && Object.keys(toolArguments).length > 0 && (
                <dl className="flex flex-col gap-1">
                    {Object.entries(toolArguments).map(([key, value]) => (
                        <ToolApprovalArgumentRow key={key} label={key} value={formatArgumentValue(value)} />
                    ))}
                </dl>
            )}

            {statusMessage !== null ? (
                <div className="text-sm text-muted-foreground" role="status">
                    {statusMessage}

                    {artifact.resolvedBy && ` by ${artifact.resolvedBy}`}
                </div>
            ) : (
                <>
                    <div className="space-y-2">
                        <Label htmlFor={`tool-approval-comment-${approval.id}`}>Comment (optional)</Label>

                        <Textarea
                            id={`tool-approval-comment-${approval.id}`}
                            onChange={(event) => setComment(event.target.value)}
                            placeholder="Add a note for the requester; included whether you allow or deny."
                            value={comment}
                        />
                    </div>

                    {submitError && (
                        <div className="text-sm text-destructive" role="alert">
                            {submitError}
                        </div>
                    )}

                    {ApprovalBody ? (
                        <ToolApprovalDecision
                            allowBlocked={blocked}
                            blockedReasonId={blockedReasonId}
                            key={submitAttempt}
                            onDecide={(approved) => void respondWithComment({approved})}
                        />
                    ) : (
                        <ToolFallbackApproval
                            approval={approval}
                            key={submitAttempt}
                            respondToApproval={respondWithComment}
                        />
                    )}
                </>
            )}
        </div>
    );
};

export default AiHubToolApprovalCard;
