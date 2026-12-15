import {type ThreadMessageLike} from '@assistant-ui/react';

export interface ToolApprovalResolutionI {
    executionError?: string | null;
    resolutionNote?: string | null;
    resolvedBy?: string;
    status: string;
}

export function isToolApprovalRequestPart(
    part: unknown
): part is {data: Record<string, unknown>; type: 'data-tool-approval-request'} {
    return (
        typeof part === 'object' && part !== null && (part as {type?: unknown}).type === 'data-tool-approval-request'
    );
}

const isPendingToolApprovalPart = (
    part: unknown
): part is {data: Record<string, unknown>; type: 'data-tool-approval-request'} =>
    isToolApprovalRequestPart(part) && part.data?.awaitingApproval === true && part.data.resolvedStatus == null;

const findPendingToolApprovalParts = (messages: ThreadMessageLike[]) =>
    messages.flatMap((message) =>
        message.role === 'assistant' && Array.isArray(message.content)
            ? message.content.filter(isPendingToolApprovalPart)
            : []
    );

export function hasPendingToolApproval(messages: ThreadMessageLike[]): boolean {
    return findPendingToolApprovalParts(messages).length > 0;
}

export function findToolApprovalToolName(messages: ThreadMessageLike[], approvalId: number): string | undefined {
    for (const message of messages) {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            continue;
        }

        const approvalPart = message.content
            .filter(isToolApprovalRequestPart)
            .find((part) => part.data?.approvalId === approvalId);

        if (approvalPart) {
            const toolName = approvalPart.data.toolName;

            return typeof toolName === 'string' ? toolName : undefined;
        }
    }

    return undefined;
}

export function applyToolApprovalResolutions(
    messages: ThreadMessageLike[],
    resolutionsById: Map<number, ToolApprovalResolutionI>
): ThreadMessageLike[] {
    let messagesChanged = false;

    const resolvedMessages = messages.map((message) => {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            return message;
        }

        let changed = false;

        const content = message.content.map((part) => {
            if (!isToolApprovalRequestPart(part)) {
                return part;
            }

            const data = part.data;
            const resolution = typeof data?.approvalId === 'number' ? resolutionsById.get(data.approvalId) : undefined;

            if (!resolution || resolution.status === 'PENDING') {
                return part;
            }

            changed = true;

            return {
                ...part,
                data: {
                    ...data,
                    executionError: resolution.executionError ?? undefined,
                    resolutionNote: resolution.resolutionNote ?? undefined,
                    resolvedBy: resolution.resolvedBy ?? data.resolvedBy,
                    resolvedStatus: resolution.status,
                },
            };
        });

        if (!changed) {
            return message;
        }

        messagesChanged = true;

        return {...message, content} as ThreadMessageLike;
    });

    return messagesChanged ? resolvedMessages : messages;
}

export function supersedePendingToolApprovals(messages: ThreadMessageLike[]): ThreadMessageLike[] {
    const resolutionsById = new Map<number, ToolApprovalResolutionI>();

    for (const part of findPendingToolApprovalParts(messages)) {
        const approvalId = part.data?.approvalId;

        if (typeof approvalId === 'number') {
            resolutionsById.set(approvalId, {status: 'SUPERSEDED'});
        }
    }

    return applyToolApprovalResolutions(messages, resolutionsById);
}

const ALREADY_DECIDED_PATTERN = /\bis already (APPROVED|EXPIRED|FAILED|REJECTED|SUPERSEDED)\b/;

const ALREADY_DECIDED_NOTES: Record<string, string> = {
    APPROVED: 'This approval was already approved elsewhere.',
    EXPIRED: 'This approval expired before it was decided.',
    FAILED: 'This approval was already approved elsewhere, and the tool failed.',
    REJECTED: 'This approval was already rejected elsewhere.',
    SUPERSEDED: 'This approval was superseded.',
};

export function toToolApprovalConflictResolution(conflictMessage: string): {resolutionNote: string; status: string} {
    const alreadyDecidedStatus = ALREADY_DECIDED_PATTERN.exec(conflictMessage)?.[1];

    if (alreadyDecidedStatus) {
        return {resolutionNote: ALREADY_DECIDED_NOTES[alreadyDecidedStatus], status: alreadyDecidedStatus};
    }

    if (/\bhas expired\b/.test(conflictMessage)) {
        return {resolutionNote: ALREADY_DECIDED_NOTES.EXPIRED, status: 'EXPIRED'};
    }

    if (conflictMessage.includes('no longer matches a tool call')) {
        return {
            resolutionNote: 'This approval no longer applies: its message was edited or reloaded.',
            status: 'SUPERSEDED',
        };
    }

    return {resolutionNote: `This approval can no longer be decided: ${conflictMessage}`, status: 'SUPERSEDED'};
}
