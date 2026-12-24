import {SSERequestType} from '@/shared/hooks/useSSE';
import {ThreadMessageLike} from '@assistant-ui/react';

export interface AskUserQuestionOptionI {
    description: string;
    label: string;
}

export interface AskUserQuestionI {
    header: string;
    multiSelect: boolean;
    options: AskUserQuestionOptionI[];
    question: string;
}

export interface AskUserQuestionEventI {
    jobId?: string;
    questions: AskUserQuestionI[];
    resumeUrl?: string;
    workflowLabel?: string;
}

export interface ApprovalChannelI {
    clusterElementName: string;
    componentName: string;
    label: string;
}

export interface ApprovalRequestEventI {
    channels?: ApprovalChannelI[];
    expiresAt?: string;
    formDescription?: string;
    formTitle?: string;
    formUrl?: string;
    inputs?: unknown[];
    jobId?: string;
    requestKind?: string;
    resumeId: string;
    workflowLabel?: string;
}

export interface ResumeFailureI {
    message: string;
    retryable: boolean;
}

export interface ToolExecutionEventI {
    confidence: string | null;
    inputs: Record<string, unknown>;
    output: unknown;
    reasoning: string | null;
    toolName: string;
}

export function getResumeStreamRequest(resumeUrl: string, message: string): SSERequestType {
    return {
        init: {
            body: JSON.stringify({message}),
            headers: {'Content-Type': 'application/json'},
            method: 'POST',
        },
        url: resumeUrl,
    };
}

export function getResumeFailure(status: number | null): ResumeFailureI {
    if (status === null) {
        return {message: 'Could not reach the workflow. Please send your answer again.', retryable: true};
    }

    if (status === 409) {
        return {message: "The workflow wasn't ready for your answer yet. Please send it again.", retryable: true};
    }

    if (status === 400) {
        return {message: 'This answer link is not valid.', retryable: false};
    }

    if (status === 410) {
        return {message: 'This question has expired or was already answered.', retryable: false};
    }

    if (status === 422) {
        return {message: 'The workflow failed, so your answer could not be delivered.', retryable: false};
    }

    if (status === 429 || status >= 500) {
        return {message: `Failed to submit your answer (HTTP ${status}). Please send it again.`, retryable: true};
    }

    return {message: `Failed to submit your answer (HTTP ${status}).`, retryable: false};
}

/**
 * Returns whether the last assistant message has any non-blank text.
 */
export function hasLastAssistantMessageText(messages: ThreadMessageLike[]): boolean {
    const lastAssistantMessage = messages.findLast((message) => message?.role === 'assistant');

    if (!lastAssistantMessage) {
        return false;
    }

    if (typeof lastAssistantMessage.content === 'string') {
        return lastAssistantMessage.content.trim().length > 0;
    }

    return (lastAssistantMessage.content as ContentPartType[]).some(
        (part) => part.type === 'text' && String(part.text || '').trim().length > 0
    );
}

type ContentPartType = {type: string; text?: string; [key: string]: unknown};

/**
 * Appends content to the last assistant message in the messages array.
 * If no assistant message exists, creates a new one with the delta content.
 * Supports both string content and content array formats.
 */
export function appendToLastAssistantMessage(messages: ThreadMessageLike[], delta: string): ThreadMessageLike[] {
    const updatedMessages = [...messages];

    for (let i = updatedMessages.length - 1; i >= 0; i--) {
        const message = updatedMessages[i];

        if (!message || message.role !== 'assistant') {
            continue;
        }

        if (Array.isArray(message.content)) {
            const contentArray = [...message.content] as ContentPartType[];
            const lastPart = contentArray[contentArray.length - 1];

            if (lastPart && lastPart.type === 'text') {
                contentArray[contentArray.length - 1] = {...lastPart, text: String(lastPart.text || '') + delta};
            } else {
                contentArray.push({text: delta, type: 'text'});
            }

            updatedMessages[i] = {...message, content: contentArray} as unknown as ThreadMessageLike;
        } else {
            const current = typeof message.content === 'string' ? message.content : '';

            updatedMessages[i] = {...message, content: current + delta};
        }

        return updatedMessages;
    }

    return [...updatedMessages, {content: delta, role: 'assistant'} as ThreadMessageLike];
}

/**
 * Sets the content of the last assistant message in the messages array.
 * If no assistant message exists, creates a new one with the content.
 * Supports both string content and content array formats.
 */
export function setLastAssistantMessageContent(
    messages: ThreadMessageLike[],
    content: ThreadMessageLike['content']
): ThreadMessageLike[] {
    const updatedMessages = [...messages];

    for (let i = updatedMessages.length - 1; i >= 0; i--) {
        const message = updatedMessages[i];

        if (!message || message.role !== 'assistant') {
            continue;
        }

        if (typeof content === 'string' && Array.isArray(message.content)) {
            const contentArray = [...message.content] as ContentPartType[];
            const textIndex = contentArray.findLastIndex((part) => part.type === 'text');

            if (textIndex >= 0) {
                contentArray[textIndex] = {...contentArray[textIndex], text: content};
            } else {
                contentArray.push({text: content, type: 'text'});
            }

            updatedMessages[i] = {...message, content: contentArray} as unknown as ThreadMessageLike;
        } else {
            updatedMessages[i] = {...message, content};
        }

        return updatedMessages;
    }

    return [...updatedMessages, {content, role: 'assistant'} as ThreadMessageLike];
}

const isBlankContent = (content: ThreadMessageLike['content']): boolean =>
    typeof content === 'string' ? !content.trim() : content.every((part) => part.type === 'text' && !part.text.trim());

export function placeAssistantContent(
    messages: ThreadMessageLike[],
    content: ThreadMessageLike['content']
): ThreadMessageLike[] {
    const lastAssistantMessage = messages.findLast((message) => message.role === 'assistant');

    if (lastAssistantMessage && isBlankContent(lastAssistantMessage.content)) {
        return setLastAssistantMessageContent(messages, content);
    }

    return [...messages, {content, role: 'assistant'}];
}

export function removeLastAssistantMessage(messages: ThreadMessageLike[]): ThreadMessageLike[] {
    const lastAssistantMessageIndex = messages.findLastIndex((message) => message.role === 'assistant');

    return messages.filter((_, index) => index !== lastAssistantMessageIndex);
}

export function setApprovalRequestDecision(
    messages: ThreadMessageLike[],
    resumeId: string,
    approved: boolean | undefined
): ThreadMessageLike[] {
    const result = approved === undefined ? {answered: true} : {approved};

    return messages.map((message) => {
        if (typeof message.content === 'string') {
            return message;
        }

        const contentParts = message.content as ContentPartType[];

        const isDecidedPart = ({data, type}: ContentPartType) =>
            type === 'data-approval-request' && (data as ApprovalRequestEventI).resumeId === resumeId;

        if (!contentParts.some(isDecidedPart)) {
            return message;
        }

        return {
            ...message,
            content: contentParts.map((part) =>
                isDecidedPart(part) ? {...part, data: {...(part.data as ApprovalRequestEventI), ...result}} : part
            ),
        } as unknown as ThreadMessageLike;
    });
}

export function setLastAssistantMessageError(messages: ThreadMessageLike[], errorMessage: string): ThreadMessageLike[] {
    const updatedMessages = [...messages];
    const errorStatus = {error: errorMessage, reason: 'error' as const, type: 'incomplete' as const};

    for (let i = updatedMessages.length - 1; i >= 0; i--) {
        if (updatedMessages[i]?.role === 'assistant') {
            updatedMessages[i] = {...updatedMessages[i], status: errorStatus};

            return updatedMessages;
        }
    }

    return [...updatedMessages, {content: '', role: 'assistant', status: errorStatus} as ThreadMessageLike];
}

export function getCalledWorkflowMessage(workflowLabel: string): string {
    return `Asked by the called workflow \u201c${workflowLabel}\u201d.`;
}

/**
 * Formats an ask_user_question event as a readable assistant message with the questions and options.
 */
export function formatAskUserQuestionMessage(event: AskUserQuestionEventI): string {
    return event.questions
        .map((question) => {
            const optionLines = question.options
                .map((option, index) => `  ${index + 1}. **${option.label}** — ${option.description}`)
                .join('\n');

            return `**${question.header}**: ${question.question}\n${optionLines}`;
        })
        .join('\n\n');
}

export function formatApprovalRequestMessage(event: ApprovalRequestEventI): string {
    const title = event.formTitle || 'Approval requested';
    const description = event.formDescription ? `\n\n${event.formDescription}` : '';
    const expiry = event.expiresAt ? `\n\nExpires ${new Date(event.expiresAt).toLocaleString()}` : '';
    const link = event.formUrl ? `\n\n[Open the approval form](${event.formUrl})` : '';

    return `**${title}**${description}${expiry}${link}`;
}

/**
 * Adds a tool execution event as a tool-call content part to the last assistant message.
 * Converts the assistant message content to array format if needed.
 */
export function addToolExecutionToLastAssistantMessage(
    messages: ThreadMessageLike[],
    toolExecution: ToolExecutionEventI
): ThreadMessageLike[] {
    const updatedMessages = [...messages];

    for (let i = updatedMessages.length - 1; i >= 0; i--) {
        const message = updatedMessages[i];

        if (!message || message.role !== 'assistant') {
            continue;
        }

        const contentArray = Array.isArray(message.content)
            ? ([...message.content] as ContentPartType[])
            : message.content
              ? [{text: String(message.content), type: 'text'}]
              : [];

        contentArray.push({
            args: toolExecution.inputs,
            result: {
                confidence: toolExecution.confidence,
                output: toolExecution.output,
                reasoning: toolExecution.reasoning,
            },
            toolCallId: `tc_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
            toolName: toolExecution.toolName,
            type: 'tool-call',
        });

        updatedMessages[i] = {...message, content: contentArray} as unknown as ThreadMessageLike;

        return updatedMessages;
    }

    return updatedMessages;
}
