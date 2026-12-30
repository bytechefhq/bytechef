import {
    type ApprovalRequestDataI,
    type AskedInType,
    type ClosedRunType,
} from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import {type ThreadMessageLike} from '@assistant-ui/react';

export const WORKFLOW_APPROVAL_DECISION_TOOL_NAME = 'decideWorkflowApproval';

export const WORKFLOW_APPROVAL_REQUEST_TOOL_NAME = 'requestWorkflowApproval';

const APPROVAL_REQUEST_PART_TYPE = 'data-approval-request';

export interface WorkflowApprovalDecisionI {
    answered?: boolean;
    approved?: boolean | null;
    closed?: boolean;
    closedRun?: ClosedRunType;
    resumeId: string;
    working?: boolean;
}

const isAskedIn = (value: unknown): value is AskedInType => value === 'APPROVAL_TASKS' || value === 'ELSEWHERE';

const isClosedRun = (value: unknown): value is ClosedRunType => value === 'ENDED' || value === 'FINISHED';

const toOptionalString = (value: unknown) => (typeof value === 'string' ? value : undefined);

export function toApprovalRequestData(value: unknown): ApprovalRequestDataI | null {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const approvalRequest = value as Record<string, unknown>;

    if (typeof approvalRequest.resumeId !== 'string' || approvalRequest.resumeId.length === 0) {
        return null;
    }

    return {
        askedIn: isAskedIn(approvalRequest.askedIn) ? approvalRequest.askedIn : undefined,
        expiresAt: toOptionalString(approvalRequest.expiresAt),
        formDescription: toOptionalString(approvalRequest.formDescription),
        formTitle: toOptionalString(approvalRequest.formTitle),
        formUrl: toOptionalString(approvalRequest.formUrl),
        hasInputs:
            approvalRequest.hasInputs === true ||
            (Array.isArray(approvalRequest.inputs) && approvalRequest.inputs.length > 0),
        kind: 'approval-request',
        requestKind: toOptionalString(approvalRequest.requestKind),
        respondentsAsked:
            typeof approvalRequest.respondentsAsked === 'boolean' ? approvalRequest.respondentsAsked : undefined,
        resumeId: approvalRequest.resumeId,
    };
}

export function toWorkflowApprovalDecision(value: unknown): WorkflowApprovalDecisionI | null {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const {answered, approved, closed, closedRun, resumeId} = value as Record<string, unknown>;

    if (typeof resumeId !== 'string') {
        return null;
    }

    if (typeof approved === 'boolean') {
        return {approved, resumeId};
    }

    if (closed === true) {
        return isClosedRun(closedRun) ? {closed, closedRun, resumeId} : {closed, resumeId};
    }

    return answered === true ? {answered, resumeId} : null;
}

export function toApprovalRequestPart(data: ApprovalRequestDataI) {
    return {data, type: APPROVAL_REQUEST_PART_TYPE} as const;
}

const getApprovalRequests = (messages: ThreadMessageLike[]): ApprovalRequestDataI[] =>
    messages
        .flatMap((message) =>
            message.role === 'assistant' && Array.isArray(message.content) ? [...message.content] : []
        )
        .flatMap((part) =>
            part.type === APPROVAL_REQUEST_PART_TYPE && 'data' in part ? [part.data as ApprovalRequestDataI] : []
        );

const getUndecidedApprovalRequests = (messages: ThreadMessageLike[]): ApprovalRequestDataI[] =>
    getApprovalRequests(messages).filter(({answered, approved, closed}) => !answered && approved == null && !closed);

export function getUndecidedWorkflowApprovalIds(messages: ThreadMessageLike[]): string[] {
    return getUndecidedApprovalRequests(messages).map(({resumeId}) => resumeId);
}

export function hasWorkflowApproval(messages: ThreadMessageLike[], resumeId: string): boolean {
    return getApprovalRequests(messages).some((approvalRequest) => approvalRequest.resumeId === resumeId);
}

export function hasOpenWorkflowApproval(messages: ThreadMessageLike[], now: number): boolean {
    return getUndecidedApprovalRequests(messages).some(
        ({expiresAt, working}) => !working && !(expiresAt !== undefined && Date.parse(expiresAt) <= now)
    );
}

export function applyWorkflowApprovalDecisions(
    messages: ThreadMessageLike[],
    decisions: WorkflowApprovalDecisionI[]
): ThreadMessageLike[] {
    if (decisions.length === 0) {
        return messages;
    }

    const decisionsByResumeId = new Map(decisions.map(({resumeId, ...decision}) => [resumeId, decision]));

    return messages.map((message) => {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            return message;
        }

        let changed = false;

        const content = message.content.map((part) => {
            if (part.type !== APPROVAL_REQUEST_PART_TYPE || !('data' in part)) {
                return part;
            }

            const data = part.data as ApprovalRequestDataI;
            const decision = decisionsByResumeId.get(data.resumeId);

            if (decision === undefined) {
                return part;
            }

            changed = true;

            return {...part, data: {...data, ...decision}};
        });

        return changed ? ({...message, content} as ThreadMessageLike) : message;
    });
}
