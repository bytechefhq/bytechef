import {useSyncExternalStore} from 'react';
import {vi} from 'vitest';

import type * as chat from '../../library/src/chat';

export type * from '../../library/src/chat';
export * from '../../library/src/generated/chat/chatTexts';
export * from '../../library/src/generated/chat/questionAnswers';
export {ACCEPTED_FILES} from '../../library/src/generated/pictures/chatFiles';
export {formatFileSize} from '../../library/src/generated/pictures/fileChecks';

const listeners = new Set<() => void>();

const createChat = (): chat.AgentChatI => ({
    addFiles: vi.fn(),
    agent: {
        fileLimits: {maxCount: 5, maxPictureSizeBytes: 1000, maxTextSizeBytes: 1000},
        label: 'Support',
        maxMessageLength: 100,
        remembers: true,
    },
    answerRequest: vi.fn(async () => true),
    deleteConversation: vi.fn(async () => true),
    downloadFile: vi.fn(async () => undefined),
    files: [],
    isAnswering: false,
    isConnecting: false,
    isLoading: false,
    isLoadingConversations: false,
    isSending: false,
    isWaiting: false,
    isWorking: false,
    loadConversations: vi.fn(),
    messages: [],
    needsSignIn: false,
    newChat: vi.fn(),
    openConversation: vi.fn(async () => true),
    reload: vi.fn(),
    removeFile: vi.fn(),
    send: vi.fn(async () => true),
    stop: vi.fn(),
});

export let shownChat = createChat();
export let endAnswer: () => void = () => undefined;
export let openedAgents: string[] = [];

export function showChat(state: Partial<chat.AgentChatI>) {
    shownChat = {...shownChat, ...state};

    listeners.forEach((listener) => listener());
}

export function resetChat() {
    openedAgents = [];
    shownChat = createChat();
}

export function useAgentChat(agentKey: string, {onAnswered}: chat.UseAgentChatOptionsI = {}) {
    endAnswer = () => onAnswered?.();
    openedAgents = [...new Set([...openedAgents, agentKey])];

    return useSyncExternalStore(subscribe, () => shownChat);
}

function subscribe(listener: () => void) {
    listeners.add(listener);

    return () => {
        listeners.delete(listener);
    };
}
