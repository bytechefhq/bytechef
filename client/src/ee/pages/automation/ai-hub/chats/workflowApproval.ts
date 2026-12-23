import {type ApprovalRequestDataI} from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import {type ThreadMessageLike} from '@assistant-ui/react';

export const WORKFLOW_APPROVAL_DECISION_TOOL_NAME = 'decideWorkflowApproval';

export const WORKFLOW_APPROVAL_REQUEST_TOOL_NAME = 'requestWorkflowApproval';

const APPROVAL_REQUEST_PART_TYPE = 'data-approval-request';

export interface WorkflowApprovalDecisionI {
    answered?: boolean;
    approved?: boolean | null;
    resumeId: string;
}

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
        expiresAt: toOptionalString(approvalRequest.expiresAt),
        formDescription: toOptionalString(approvalRequest.formDescription),
        formTitle: toOptionalString(approvalRequest.formTitle),
        formUrl: toOptionalString(approvalRequest.formUrl),
        hasInputs:
            approvalRequest.hasInputs === true ||
            (Array.isArray(approvalRequest.inputs) && approvalRequest.inputs.length > 0),
        kind: 'approval-request',
        requestKind: toOptionalString(approvalRequest.requestKind),
        resumeId: approvalRequest.resumeId,
    };
}

export function toWorkflowApprovalDecision(value: unknown): WorkflowApprovalDecisionI | null {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const {answered, approved, resumeId} = value as {answered?: unknown; approved?: unknown; resumeId?: unknown};

    if (typeof resumeId !== 'string') {
        return null;
    }

    if (typeof approved === 'boolean') {
        return {approved, resumeId};
    }

    return answered === true ? {answered, resumeId} : null;
}

export function toApprovalRequestPart(data: ApprovalRequestDataI) {
    return {data, type: APPROVAL_REQUEST_PART_TYPE} as const;
}

const isOpenApprovalRequest = ({answered, approved, expiresAt}: ApprovalRequestDataI, now: number) =>
    !answered && approved == null && !(expiresAt !== undefined && Date.parse(expiresAt) <= now);

export function hasOpenWorkflowApproval(messages: ThreadMessageLike[], now: number): boolean {
    return messages.some(
        (message) =>
            message.role === 'assistant' &&
            Array.isArray(message.content) &&
            message.content.some(
                (part) =>
                    part.type === APPROVAL_REQUEST_PART_TYPE &&
                    'data' in part &&
                    isOpenApprovalRequest(part.data as ApprovalRequestDataI, now)
            )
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
