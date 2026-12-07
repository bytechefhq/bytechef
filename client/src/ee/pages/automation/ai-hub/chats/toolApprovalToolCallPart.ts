import {isToolApprovalRequestPart} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {type ThreadMessageLike, type ToolCallMessagePart} from '@assistant-ui/react';

export const TOOL_APPROVAL_TOOL_CALL_ID_PREFIX = 'tool-approval-';

export interface ToolApprovalArtifactI {
    componentName?: string | null;
    executionError?: string;
    kind: 'tool-approval';
    resolutionNote?: string;
    resolvedBy?: string;
    resolvedStatus?: string;
}

type ToolApprovalType = NonNullable<ToolCallMessagePart['approval']>;

export const isToolApprovalArtifact = (artifact: unknown): artifact is ToolApprovalArtifactI =>
    typeof artifact === 'object' && artifact !== null && (artifact as {kind?: unknown}).kind === 'tool-approval';

export function toToolApproval(approvalId: number, resolvedStatus: string | undefined): ToolApprovalType {
    const id = String(approvalId);

    switch (resolvedStatus) {
        case 'APPROVED':
        case 'FAILED':
            return {approved: true, id};
        case 'REJECTED':
            return {approved: false, id};
        case 'EXPIRED':
            return {id, resolution: 'expired'};
        case 'SUPERSEDED':
            return {id, resolution: 'cancelled'};
        default:
            return {id};
    }
}

const readOptionalString = (value: unknown): string | undefined => (typeof value === 'string' ? value : undefined);

const toToolApprovalToolCallPart = (data: Record<string, unknown>) => {
    const approvalId = data.approvalId as number;
    const toolArguments = (
        typeof data.arguments === 'object' && data.arguments !== null ? data.arguments : {}
    ) as Record<string, string>;
    const resolvedStatus = readOptionalString(data.resolvedStatus);

    const artifact: ToolApprovalArtifactI = {
        componentName: readOptionalString(data.componentName) ?? null,
        executionError: readOptionalString(data.executionError),
        kind: 'tool-approval',
        resolutionNote: readOptionalString(data.resolutionNote),
        resolvedBy: readOptionalString(data.resolvedBy),
        resolvedStatus,
    };

    return {
        approval: toToolApproval(approvalId, resolvedStatus),
        args: toolArguments,
        argsText: JSON.stringify(toolArguments),
        artifact,
        toolCallId: `${TOOL_APPROVAL_TOOL_CALL_ID_PREFIX}${approvalId}`,
        toolName: readOptionalString(data.toolName) ?? 'tool',
        type: 'tool-call' as const,
    };
};

export function projectToolApprovalParts(messages: ThreadMessageLike[]): ThreadMessageLike[] {
    let messagesChanged = false;

    const projectedMessages = messages.map((message) => {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            return message;
        }

        if (
            !message.content.some(
                (part) => isToolApprovalRequestPart(part) && typeof part.data?.approvalId === 'number'
            )
        ) {
            return message;
        }

        messagesChanged = true;

        const content = message.content.map((part) =>
            isToolApprovalRequestPart(part) && typeof part.data?.approvalId === 'number'
                ? toToolApprovalToolCallPart(part.data)
                : part
        );

        return {...message, content} as ThreadMessageLike;
    });

    return messagesChanged ? projectedMessages : messages;
}
