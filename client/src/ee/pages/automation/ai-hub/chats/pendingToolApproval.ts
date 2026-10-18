import {type ThreadMessageLike} from '@assistant-ui/react';

export interface ToolApprovalResolutionI {
    executionError?: string | null;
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

export function hasPendingToolApproval(messages: ThreadMessageLike[]): boolean {
    return messages.some(
        (message) =>
            message.role === 'assistant' &&
            Array.isArray(message.content) &&
            message.content.some(
                (part) =>
                    isToolApprovalRequestPart(part) &&
                    part.data?.awaitingApproval === true &&
                    part.data.resolvedStatus == null
            )
    );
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
