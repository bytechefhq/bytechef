export type ChatSideType = 'full' | 'left';

export interface ChatRequestI {
    agent: string;
    side: ChatSideType;
    suggestions: string[];
    width: number;
}

export const MAXIMUM_CHAT_SUGGESTION_LENGTH = 200;
export const MAXIMUM_CHAT_SUGGESTIONS = 4;
export const MAXIMUM_CHAT_WIDTH = 75;
export const MINIMUM_CHAT_WIDTH = 25;

const AGENT_KEY_PATTERN = /^[a-z][a-z0-9_-]{0,63}$/;
const SIDES: ChatSideType[] = ['full', 'left'];

export function isAgentKey(value: unknown): value is string {
    return typeof value === 'string' && AGENT_KEY_PATTERN.test(value);
}

export function isChatSide(value: unknown): value is ChatSideType {
    return SIDES.some((side) => side === value);
}

export function isChatWidth(value: unknown): value is number {
    return typeof value === 'number' && value >= MINIMUM_CHAT_WIDTH && value <= MAXIMUM_CHAT_WIDTH;
}

export function isSuggestions(value: unknown): value is string[] {
    return Array.isArray(value) && value.length <= MAXIMUM_CHAT_SUGGESTIONS && Array.from(value).every(isSuggestion);
}

export function readChatRequest(value: unknown): ChatRequestI | undefined {
    if (typeof value !== 'object' || value === null) {
        return undefined;
    }

    const {agent, side, suggestions, width} = value as Record<string, unknown>;

    if (!isAgentKey(agent) || !isChatSide(side) || !isSuggestions(suggestions) || !isChatWidth(width)) {
        return undefined;
    }

    return {agent, side, suggestions: [...suggestions], width};
}

function isSuggestion(value: unknown) {
    return typeof value === 'string' && value.trim() !== '' && value.length <= MAXIMUM_CHAT_SUGGESTION_LENGTH;
}
