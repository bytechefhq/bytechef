import {type AiHubChatUserI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {type AiHubChatAccessI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';

interface AuthoredMessageI {
    metadata?: {custom?: Record<string, unknown>};
    role: string;
}

export const FORMER_MEMBER_AUTHOR: AiHubChatUserI = {displayName: 'Former member', id: ''};

export const toAuthorMetadata = (
    author: AiHubChatUserI | null | undefined,
    systemMessage: boolean | undefined
): {author?: AiHubChatUserI; systemMessage?: boolean} => {
    if (systemMessage) {
        return {systemMessage: true};
    }

    return author === undefined ? {} : {author: author ?? FORMER_MEMBER_AUTHOR};
};

const isSystemMessage = (message: AuthoredMessageI): boolean => message.metadata?.custom?.systemMessage === true;

const toCurrentUserKey = (currentUserId: number | undefined) => String(currentUserId);

const getAuthorKey = (message: AuthoredMessageI, currentUserId: number | undefined): string =>
    getMessageAuthor(message)?.id ?? toCurrentUserKey(currentUserId);

export const getMessageAuthor = (message: AuthoredMessageI): AiHubChatUserI | undefined =>
    message.metadata?.custom?.author as AiHubChatUserI | undefined;

export const isOwnMessage = (message: AuthoredMessageI, currentUserId: number | undefined): boolean =>
    !isSystemMessage(message) && getAuthorKey(message, currentUserId) === toCurrentUserKey(currentUserId);

export const hasSeveralAuthors = (
    messages: ReadonlyArray<AuthoredMessageI>,
    currentUserId: number | undefined
): boolean => {
    const authorKeys = messages
        .filter((message) => message.role === 'user' && !isSystemMessage(message))
        .map((message) => getAuthorKey(message, currentUserId));

    return new Set(authorKeys).size > 1;
};

export const canReplaceTurn = ({
    access,
    currentUserId,
    messageIndex,
    messages,
}: {
    access: AiHubChatAccessI;
    currentUserId: number | undefined;
    messageIndex: number;
    messages: ReadonlyArray<AuthoredMessageI>;
}): boolean => {
    if (access.isOwner || !access.canParticipate) {
        return access.canParticipate;
    }

    const turnStartIndex = messages.slice(0, messageIndex + 1).findLastIndex((message) => message.role === 'user');

    return (
        turnStartIndex >= 0 &&
        messages
            .slice(turnStartIndex)
            .filter((message) => message.role === 'user')
            .every((message) => isOwnMessage(message, currentUserId))
    );
};

export const withoutAuthor = <T extends Pick<AuthoredMessageI, 'metadata'>>(message: T): T => {
    if (message.metadata?.custom?.author === undefined) {
        return message;
    }

    const custom = {...message.metadata.custom};

    delete custom.author;

    return {...message, metadata: {...message.metadata, custom}};
};
