import {generateUuid} from '@/shared/util/random-utils';

import {CallError, SessionEndedError} from '../callSender';
import {type ChatMessageI, type ChatSummaryI, createChatClient} from './chatClient';
import {getErrorText, getTooLongText} from './chatMessages';

export interface ChatAgentI {
    label: string;
    maxMessageLength: number;
    remembers: boolean;
}

export interface AppChatStateI {
    agent?: ChatAgentI;
    conversationId?: string;
    conversations?: ChatSummaryI[];
    error?: string;
    isConnecting: boolean;
    listError?: string;
    isLoading: boolean;
    isLoadingConversations: boolean;
    isSending: boolean;
    messages: ChatMessageI[];
}

export interface AppChatOptionsI {
    agentKey: string;
    instanceId: string;
    isPreview: boolean;
    onAnswered: () => void;
    onChange: (state: AppChatStateI) => void;
    onSessionEnded: () => void;
}

export type AppChatType = ReturnType<typeof createAppChat>;

export const INITIAL_CHAT_STATE: AppChatStateI = {
    isConnecting: false,
    isLoading: true,
    isLoadingConversations: false,
    isSending: false,
    messages: [],
};

export function createAppChat({
    agentKey,
    instanceId,
    isPreview,
    onAnswered,
    onChange,
    onSessionEnded,
}: AppChatOptionsI) {
    const client = createChatClient(instanceId);

    let conversationId = generateUuid();
    let isClosed = false;
    let isRefreshing = false;
    let lastListRead = 0;
    let lastOpening = 0;
    let state = INITIAL_CHAT_STATE;
    let stopFollowing: (() => void) | undefined;
    let unsentMessage: {id: string; text: string} | undefined;

    const change = (newState: Partial<AppChatStateI>) => {
        if (!isClosed) {
            state = {...state, ...newState};

            onChange(state);
        }
    };

    const showError = (error: unknown, place: 'error' | 'listError' = 'error') => {
        if (isClosed) {
            return;
        }

        if (error instanceof SessionEndedError) {
            onSessionEnded();
        } else {
            change({[place]: getErrorText(error, {agentKey, isPreview, ...state.agent})});
        }
    };

    const isWorking = () => state.messages.at(-1)?.state === 'RUNNING';

    const receiveAnswer = (answer: ChatMessageI) => {
        const messages = state.messages.map((message) => (message.id === answer.id ? answer : message));

        if (answer.state === 'RUNNING') {
            change({messages});
        } else {
            change({isConnecting: false, messages});

            onAnswered();
        }
    };

    const follow = () => {
        const answer = state.messages.at(-1);

        if (answer?.state !== 'RUNNING' || isClosed) {
            return;
        }

        stopFollowing?.();

        stopFollowing = client.followAnswer(conversationId, answer, {
            onConnection: (isConnected) => change({isConnecting: !isConnected}),
            onError: (error) => {
                if (isConversationGone(error)) {
                    startConversation();

                    onAnswered();
                } else {
                    change({isConnecting: false});

                    showError(error);
                }
            },
            onMessage: receiveAnswer,
        });
    };

    const startConversation = () => {
        stopFollowing?.();

        conversationId = generateUuid();
        lastOpening++;
        unsentMessage = undefined;

        change({conversationId, error: undefined, isConnecting: false, messages: []});
    };

    const open = async () => {
        change({error: undefined, isLoading: true});

        try {
            const {agentLabel, conversation, maxMessageLength, remembers} = await client.getChat(agentKey);

            if (conversation) {
                conversationId = conversation.id;
            }

            change({
                agent: {label: agentLabel, maxMessageLength, remembers},
                conversationId,
                messages: conversation?.messages ?? [],
            });

            follow();
        } catch (error) {
            showError(error);
        } finally {
            change({isLoading: false});
        }
    };

    const showConversation = async () => {
        try {
            const {messages} = await client.getConversation(conversationId);

            change({messages});

            follow();
        } catch (error) {
            if (!isConversationGone(error)) {
                showError(error);
            }
        }
    };

    const refresh = async () => {
        const {agent, isLoading, isSending, messages} = state;

        if (!agent || isLoading || isRefreshing || isSending || isWorking() || messages.length === 0) {
            return;
        }

        isRefreshing = true;

        try {
            const conversation = await client.getConversation(conversationId);

            if (state.messages === messages && !state.isSending) {
                change({messages: conversation.messages});

                follow();
            }
        } catch (error) {
            if (error instanceof SessionEndedError) {
                showError(error);
            } else if (isConversationGone(error) && state.messages === messages && !state.isSending) {
                startConversation();
            }
        } finally {
            isRefreshing = false;
        }
    };

    const dropConversation = (id: string) => {
        lastListRead++;

        change({
            conversations: state.conversations?.filter((conversation) => conversation.id !== id),
            isLoadingConversations: false,
        });
    };

    const loadConversations = async () => {
        const listRead = ++lastListRead;

        change({isLoadingConversations: true, listError: undefined});

        try {
            const conversations = await client.getConversations(agentKey);

            if (listRead === lastListRead) {
                change({conversations, isLoadingConversations: false});
            }
        } catch (error) {
            if (listRead === lastListRead) {
                change({isLoadingConversations: false});

                showError(error, 'listError');
            }
        }
    };

    const openConversation = async (id: string) => {
        if (id === conversationId) {
            return true;
        }

        if (state.isSending || isWorking()) {
            return false;
        }

        const opening = ++lastOpening;

        change({listError: undefined});

        try {
            const {messages} = await client.getConversation(id);

            if (isClosed || opening !== lastOpening || state.isSending || isWorking()) {
                return false;
            }

            stopFollowing?.();

            conversationId = id;
            unsentMessage = undefined;

            change({conversationId, error: undefined, isConnecting: false, messages});

            follow();

            return true;
        } catch (error) {
            if (isConversationGone(error)) {
                dropConversation(id);
            }

            showError(error, 'listError');

            return false;
        }
    };

    const deleteConversation = async (id: string) => {
        if (id === conversationId && state.isSending) {
            return false;
        }

        lastOpening++;

        change({listError: undefined});

        try {
            await client.deleteConversation(id);
        } catch (error) {
            if (!isConversationGone(error)) {
                showError(error, 'listError');

                return false;
            }
        }

        dropConversation(id);

        if (id === conversationId) {
            const wasWorking = isWorking();

            startConversation();

            if (wasWorking && !isClosed) {
                onAnswered();
            }
        }

        return true;
    };

    const post = async (text: string): Promise<void> => {
        if (unsentMessage?.text !== text) {
            unsentMessage = {id: generateUuid(), text};
        }

        const {id} = unsentMessage;

        const answer = await client.sendMessage(agentKey, conversationId, id, text);

        unsentMessage = undefined;

        if (isClosed) {
            return;
        }

        const question: ChatMessageI = {endReason: null, id, role: 'USER', state: 'COMPLETED', text};

        change({
            messages: [...state.messages.filter((message) => message.id !== answer.id), question, answer],
        });

        if (answer.state === 'RUNNING') {
            follow();
        } else {
            onAnswered();
        }
    };

    const postAgainWhenGone = async (text: string) => {
        try {
            await post(text);
        } catch (error) {
            if (!isConversationGone(error)) {
                throw error;
            }

            startConversation();

            await post(text);
        }
    };

    const send = async (text: string) => {
        const {agent, isSending} = state;

        if (!agent || isSending || isWorking() || text.trim() === '') {
            return false;
        }

        if (text.length > agent.maxMessageLength) {
            change({error: getTooLongText(agent.maxMessageLength)});

            return false;
        }

        change({error: undefined, isSending: true});

        try {
            await postAgainWhenGone(text);

            return true;
        } catch (error) {
            if (error instanceof CallError) {
                unsentMessage = undefined;
            }

            if (error instanceof CallError && error.code === 'APP_CHAT_ANSWER_RUNNING') {
                await showConversation();
            }

            showError(error);

            return false;
        } finally {
            change({isSending: false});
        }
    };

    return {
        close: () => {
            isClosed = true;

            stopFollowing?.();
        },
        deleteConversation,
        loadConversations,
        newChat: () => {
            if (!state.isSending && !isWorking()) {
                startConversation();
            }
        },
        open,
        openConversation,
        refresh,
        send,
        stop: async () => {
            try {
                await client.stopAnswer(conversationId);
            } catch (error) {
                showError(error);
            }
        },
    };
}

function isConversationGone(error: unknown) {
    return error instanceof CallError && error.code === 'APP_CONVERSATION_NOT_FOUND';
}
