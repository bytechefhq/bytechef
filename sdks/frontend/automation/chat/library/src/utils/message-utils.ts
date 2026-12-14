import type {ThreadMessageLike} from '@assistant-ui/react';

export function hasLastAssistantMessageText(messages: ThreadMessageLike[]): boolean {
    const lastAssistantMessage = messages.filter((message) => message.role === 'assistant').pop();

    if (!lastAssistantMessage) {
        return false;
    }

    const {content} = lastAssistantMessage;

    if (typeof content === 'string') {
        return content.trim().length > 0;
    }

    return content.some((part) => part.type === 'text' && part.text.trim().length > 0);
}
