export type ChatSideType = 'full' | 'left' | 'right';

export interface ChatOpeningI {
    count: number;
    draft?: string;
}

export interface ChatRequestI {
    agent: string;
    opening?: ChatOpeningI;
    side: ChatSideType;
    suggestions: string[];
    width: number;
}

export const MAXIMUM_CHAT_SUGGESTION_LENGTH = 200;
export const MAXIMUM_CHAT_SUGGESTIONS = 4;
export const MAXIMUM_CHAT_WIDTH = 75;
export const MINIMUM_CHAT_WIDTH = 25;

const AGENT_KEY_PATTERN = /^[a-z][a-z0-9_-]{0,63}$/;
const HIDING_CHARACTER_PATTERN = /[\p{Cc}\p{Zl}\p{Zp}\u202A-\u202E\u2066-\u2069]/u;
const SIDES: ChatSideType[] = ['full', 'left', 'right'];

export function isAgentKey(value: unknown): value is string {
    return typeof value === 'string' && AGENT_KEY_PATTERN.test(value);
}

export function isChatSide(value: unknown): value is ChatSideType {
    return SIDES.some((side) => side === value);
}

export function isChatWidth(value: unknown): value is number {
    return typeof value === 'number' && value >= MINIMUM_CHAT_WIDTH && value <= MAXIMUM_CHAT_WIDTH;
}

export function isSuggestion(value: unknown): value is string {
    return (
        typeof value === 'string' &&
        value.trim() !== '' &&
        value.length <= MAXIMUM_CHAT_SUGGESTION_LENGTH &&
        !HIDING_CHARACTER_PATTERN.test(value)
    );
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

    const request = {agent, side, suggestions: [...suggestions], width};

    const opening = readOpening((value as Record<string, unknown>).opening);

    return opening ? {...request, opening} : request;
}

function readOpening(value: unknown): ChatOpeningI | undefined {
    if (typeof value !== 'object' || value === null) {
        return undefined;
    }

    const {count, draft} = value as Record<string, unknown>;

    if (!Number.isSafeInteger(count) || (draft !== undefined && !isSuggestion(draft))) {
        return undefined;
    }

    return draft === undefined ? {count: count as number} : {count: count as number, draft};
}
