import {useCallback, useEffect, useMemo, useRef, useState} from 'react';

import {type AppChatType, createAppChat, INITIAL_CHAT_STATE} from '../generated/chat/appChat';
import {getErrorText} from '../generated/chat/chatTexts';
import type {ChatMessageI, ChatSummaryI} from '../generated/chat/chatTypes';
import {createChatClient} from './chatClient';
import {CHAT_SIGN_IN_MESSAGE} from './chatRefusals';
import {generateUuid} from './uuid';

export interface UseAgentChatOptionsI {
    /** The path of the route with `chatHandler`. Defaults to `/api/chat`. */
    basePath?: string;
}

export interface ChatAgentInfoI {
    label: string;
    maxMessageLength: number;
    /** Whether the agent remembers earlier messages of the conversation. */
    remembers: boolean;
}

export interface AgentChatI {
    /** Undefined until the chat is loaded. */
    agent?: ChatAgentInfoI;
    conversationId?: string;
    /** The earlier conversations, once `loadConversations` was called. */
    conversations?: ChatSummaryI[];
    /** Resolves with whether the conversation is gone. When it was open, a new one starts. */
    deleteConversation: (conversationId: string) => Promise<boolean>;
    /** A text for the person about the open conversation. */
    error?: string;
    /** Whether the connection to a running answer is lost and is being made again. */
    isConnecting: boolean;
    isLoading: boolean;
    isLoadingConversations: boolean;
    /** Whether a message is on its way and has no answer yet. */
    isSending: boolean;
    /** Whether an answer is running. Offer `stop` then; `send` does nothing. */
    isWorking: boolean;
    /** A text for the person about the list of conversations. */
    listError?: string;
    loadConversations: () => void;
    /** The oldest first. The `text` comes from an AI model, so never show it as HTML. */
    messages: ChatMessageI[];
    /** Whether the person has to sign in again. */
    needsSignIn: boolean;
    newChat: () => void;
    /** Resolves with whether the conversation is open now. */
    openConversation: (conversationId: string) => Promise<boolean>;
    /** Loads the chat again, for example after an error. */
    reload: () => void;
    /** Resolves with whether the message was sent, so keep the text of the person when it was not. */
    send: (text: string) => Promise<boolean>;
    stop: () => void;
}

const DEFAULT_BASE_PATH = '/api/chat';

/**
 * The chat with one agent of the app, without any look. It opens the last conversation of the signed-in person, shows the answer
 * while it is written, and connects again when the connection breaks off. The route with `chatHandler` answers it.
 */
export function useAgentChat(agentKey: string, {basePath = DEFAULT_BASE_PATH}: UseAgentChatOptionsI = {}): AgentChatI {
    const [needsSignIn, setNeedsSignIn] = useState(false);
    const [state, setState] = useState(INITIAL_CHAT_STATE);

    const chatRef = useRef<AppChatType | undefined>(undefined);

    const deleteConversation = useCallback(
        async (conversationId: string) => (await chatRef.current?.deleteConversation(conversationId)) ?? false,
        []
    );
    const loadConversations = useCallback(() => void chatRef.current?.loadConversations(), []);
    const newChat = useCallback(() => chatRef.current?.newChat(), []);
    const openConversation = useCallback(
        async (conversationId: string) => (await chatRef.current?.openConversation(conversationId)) ?? false,
        []
    );
    const reload = useCallback(() => {
        setNeedsSignIn(false);

        void chatRef.current?.open();
    }, []);
    const send = useCallback(async (text: string) => (await chatRef.current?.send(text)) ?? false, []);
    const stop = useCallback(() => void chatRef.current?.stop(), []);

    useEffect(() => {
        const chat = createAppChat({
            agentKey,
            client: createChatClient(agentKey, basePath),
            generateId: generateUuid,
            getErrorText,
            onAnswered: () => undefined,
            onChange: setState,
            onFilesMissing: () => undefined,
            onSessionEnded: () => setNeedsSignIn(true),
        });

        chatRef.current = chat;

        setNeedsSignIn(false);
        setState(INITIAL_CHAT_STATE);

        void chat.open();

        const refresh = () => void chat.refresh();

        window.addEventListener('focus', refresh);

        return () => {
            window.removeEventListener('focus', refresh);

            chat.close();
        };
    }, [agentKey, basePath]);

    const agent = useMemo(() => {
        if (state.agent === undefined) {
            return undefined;
        }

        const {label, maxMessageLength, remembers} = state.agent;

        return {label, maxMessageLength, remembers};
    }, [state.agent]);

    return {
        agent,
        conversationId: state.conversationId,
        conversations: state.conversations,
        deleteConversation,
        error: needsSignIn ? CHAT_SIGN_IN_MESSAGE : state.error,
        isConnecting: state.isConnecting,
        isLoading: state.isLoading,
        isLoadingConversations: state.isLoadingConversations,
        isSending: state.isSending,
        isWorking: state.messages.at(-1)?.state === 'RUNNING',
        listError: state.listError,
        loadConversations,
        messages: state.messages,
        needsSignIn,
        newChat,
        openConversation,
        reload,
        send,
        stop,
    };
}
