import {
    hasPendingToolApproval,
    isToolApprovalRequestPart,
} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {ThreadMessageLike} from '@assistant-ui/react';

export const INTERACTIVE_DATA_PART_TYPES = new Set([
    'data-ask-user-question',
    'data-create-connection',
    'data-select-connection',
    'data-select-property-option',
]);

const isWrittenByUser = (message: ThreadMessageLike): boolean =>
    message.role === 'user' && message.metadata?.custom?.systemMessage !== true;

const getContentParts = (message: ThreadMessageLike) =>
    typeof message.content === 'string' ? [{text: message.content, type: 'text' as const}] : message.content;

const describeUserMessages = (messages: ThreadMessageLike[]): string =>
    JSON.stringify(messages.filter(isWrittenByUser).map((message) => message.id));

const describeToolApprovals = (messages: ThreadMessageLike[]): string =>
    JSON.stringify(
        messages
            .flatMap((message) => getContentParts(message).filter(isToolApprovalRequestPart))
            .map((part) => `${part.data.approvalId}:${part.data.resolvedStatus ?? 'PENDING'}`)
            .sort()
    );

const describeReplies = (messages: ThreadMessageLike[]): string => {
    const replies = [''];

    for (const message of messages) {
        if (isWrittenByUser(message)) {
            replies.push('');
        } else if (message.role === 'assistant') {
            const text = getContentParts(message)
                .map((part) => (part.type === 'text' && 'text' in part ? part.text : ''))
                .join('');

            replies[replies.length - 1] += text.replace(/\s/g, '');
        }
    }

    return JSON.stringify(replies);
};

export const hasSameUserMessagesAndApprovals = (
    shownMessages: ThreadMessageLike[],
    savedMessages: ThreadMessageLike[]
): boolean =>
    describeUserMessages(shownMessages) === describeUserMessages(savedMessages) &&
    describeToolApprovals(shownMessages) === describeToolApprovals(savedMessages);

export const hasSameReplies = (shownMessages: ThreadMessageLike[], savedMessages: ThreadMessageLike[]): boolean =>
    describeReplies(shownMessages) === describeReplies(savedMessages);

export const hasOpenCard = (messages: ThreadMessageLike[]): boolean => {
    const lastReplyMessages = messages
        .slice(messages.findLastIndex(isWrittenByUser) + 1)
        .filter((message) => message.role === 'assistant');

    return (
        hasPendingToolApproval(lastReplyMessages) ||
        lastReplyMessages.some((message) =>
            getContentParts(message).some((part) => {
                const {data, type} = part as {data?: {pickedLabel?: unknown}; type: string};

                return INTERACTIVE_DATA_PART_TYPES.has(type) && data?.pickedLabel === undefined;
            })
        )
    );
};
