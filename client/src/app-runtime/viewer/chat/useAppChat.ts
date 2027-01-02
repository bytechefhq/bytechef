import {generateUuid} from '@/shared/util/random-utils';
import {useCallback, useEffect, useInsertionEffect, useRef, useState} from 'react';

import {type AppChatOptionsI, type AppChatType, INITIAL_CHAT_STATE, createAppChat} from '../../shared/chat/appChat';
import {findOpenRequest} from '../../shared/chat/chatTexts';
import {createChatClient} from './chatClient';
import {getErrorText} from './chatMessages';

import type {ChatDecisionType, ChatFileI} from '../../shared/chat/chatTypes';

interface UseAppChatOptionsI extends Pick<
    AppChatOptionsI,
    'agentKey' | 'onAnswered' | 'onFilesMissing' | 'onSessionEnded'
> {
    instanceId: string;
    isPreview: boolean;
}

export function useAppChat({
    agentKey,
    instanceId,
    isPreview,
    onAnswered,
    onFilesMissing,
    onSessionEnded,
}: UseAppChatOptionsI) {
    const [state, setState] = useState(INITIAL_CHAT_STATE);

    const callbacksRef = useRef({onAnswered, onFilesMissing, onSessionEnded});
    const chatRef = useRef<AppChatType>(undefined);

    const answerRequest = useCallback(
        (requestId: string, decision: ChatDecisionType) => void chatRef.current?.answerRequest(requestId, decision),
        []
    );
    const deleteConversation = useCallback(
        async (id: string) => (await chatRef.current?.deleteConversation(id)) ?? false,
        []
    );
    const loadConversations = useCallback(() => void chatRef.current?.loadConversations(), []);
    const newChat = useCallback(() => chatRef.current?.newChat(), []);
    const openConversation = useCallback(
        async (id: string) => (await chatRef.current?.openConversation(id)) ?? false,
        []
    );
    const reload = useCallback(() => void chatRef.current?.open(), []);
    const send = useCallback(
        async (text: string, files?: ChatFileI[]) => (await chatRef.current?.send(text, files)) ?? false,
        []
    );
    const stop = useCallback(() => void chatRef.current?.stop(), []);

    useInsertionEffect(() => {
        callbacksRef.current = {onAnswered, onFilesMissing, onSessionEnded};
    });

    useEffect(() => {
        const chat = createAppChat({
            agentKey,
            client: createChatClient(instanceId),
            generateId: generateUuid,
            getErrorText: (error, maxMessageLength) => getErrorText(error, {agentKey, isPreview, maxMessageLength}),
            onAnswered: () => callbacksRef.current.onAnswered(),
            onChange: setState,
            onFilesMissing: () => callbacksRef.current.onFilesMissing(),
            onSessionEnded: () => callbacksRef.current.onSessionEnded(),
        });

        chatRef.current = chat;

        setState(INITIAL_CHAT_STATE);

        void chat.open();

        const refresh = () => void chat.refresh();

        window.addEventListener('focus', refresh);

        return () => {
            window.removeEventListener('focus', refresh);

            chat.close();
        };
    }, [agentKey, instanceId, isPreview]);

    return {
        ...state,
        answerRequest,
        deleteConversation,
        isWorking: state.messages.at(-1)?.state === 'RUNNING',
        loadConversations,
        newChat,
        openConversation,
        openRequest: findOpenRequest(state.messages.at(-1)),
        reload,
        send,
        stop,
    };
}
