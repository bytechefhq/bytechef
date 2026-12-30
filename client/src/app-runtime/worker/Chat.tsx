import {useEffect, useId} from 'react';

import {
    type ChatRequestI,
    MAXIMUM_CHAT_SUGGESTIONS,
    MAXIMUM_CHAT_SUGGESTION_LENGTH,
    MAXIMUM_CHAT_WIDTH,
    MINIMUM_CHAT_WIDTH,
    isAgentKey,
    isChatSide,
    isChatWidth,
    isSuggestions,
} from '../shared/chatRequest';
import {toShortText} from './chartOptions';
import {setChat} from './chats';
import {reportError} from './errors';

export interface ChatProps {
    agent: string;
    side?: 'full' | 'left';
    suggestions?: string[];
    width?: number;
}

const DEFAULT_WIDTH = 40;

export const Chat = ({agent, side = 'left', suggestions = [], width = DEFAULT_WIDTH}: ChatProps) => {
    const id = useId();

    const mistake = findMistake({agent, side, suggestions, width});

    const content = mistake ? undefined : JSON.stringify({agent, side, suggestions, width});

    useEffect(() => {
        setChat(id, content ? (JSON.parse(content) as ChatRequestI) : undefined);
    }, [content, id]);

    useEffect(() => () => setChat(id, undefined), [id]);

    useEffect(() => {
        if (mistake) {
            reportError(new Error(mistake), 'render');
        }
    }, [mistake]);

    return null;
};

function findMistake({agent, side, suggestions, width}: {[Name in keyof ChatRequestI]: unknown}) {
    if (agent === undefined) {
        return "Add 'agent', the key of one of the app's agents.";
    }

    if (!isAgentKey(agent)) {
        return `${toShortText(agent)} is not the key of an agent, such as 'order-helper'.`;
    }

    if (side === 'right') {
        return "A chat on the right is not available yet. Use side: 'left' or 'full'.";
    }

    if (!isChatSide(side)) {
        return `The side of a chat is 'left' or 'full', not ${toShortText(side)}.`;
    }

    if (!isChatWidth(width)) {
        return `'width' is a percentage from ${MINIMUM_CHAT_WIDTH} to ${MAXIMUM_CHAT_WIDTH}, not ${toShortText(width)}.`;
    }

    if (!isSuggestions(suggestions)) {
        return (
            `'suggestions' takes at most ${MAXIMUM_CHAT_SUGGESTIONS} texts of up to ` +
            `${MAXIMUM_CHAT_SUGGESTION_LENGTH} characters.`
        );
    }

    return undefined;
}
