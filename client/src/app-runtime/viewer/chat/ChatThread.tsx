import {
    AssistantRuntimeProvider,
    MessagePrimitive,
    type ThreadMessageLike,
    ThreadPrimitive,
    useAuiState,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {type ReactNode, createContext, useContext} from 'react';

import {ChatText} from './ChatText';
import {CONNECTING_TEXT, WORKING_TEXT, getEndText} from './chatMessages';

import type {ChatMessageI} from './chatClient';

interface ChatThreadProps {
    children?: ReactNode;
    isConnecting: boolean;
    isWorking: boolean;
    messages: ChatMessageI[];
}

const ConnectingContext = createContext(false);

const MESSAGE_PARTS = {Text: ChatText};

const ChatMessage = () => {
    const {custom} = useAuiState(({message}) => message.metadata);

    const isConnecting = useContext(ConnectingContext);

    const chatMessage = custom.chatMessage as ChatMessageI | undefined;

    if (!chatMessage) {
        return null;
    }

    const {role, state, text} = chatMessage;

    if (role === 'USER') {
        return (
            <MessagePrimitive.Root className="ml-auto max-w-[85%] rounded-lg bg-surface-neutral-secondary px-3 py-2 text-sm">
                <span className="sr-only">You: </span>

                <span className="break-words whitespace-pre-wrap">{text}</span>
            </MessagePrimitive.Root>
        );
    }

    const endText = getEndText(chatMessage);

    return (
        <MessagePrimitive.Root className="flex flex-col gap-2">
            <span className="sr-only">Answer: </span>

            {text && <MessagePrimitive.Parts components={MESSAGE_PARTS} />}

            {state === 'RUNNING' && (isConnecting || !text) && (
                <p className="animate-pulse text-sm text-content-neutral-secondary">
                    {isConnecting ? CONNECTING_TEXT : WORKING_TEXT}
                </p>
            )}

            {endText && <p className="text-sm text-content-neutral-secondary">{endText}</p>}
        </MessagePrimitive.Root>
    );
};

export const ChatThread = ({children, isConnecting, isWorking, messages}: ChatThreadProps) => {
    const runtime = useExternalStoreRuntime({
        convertMessage,
        isRunning: isWorking,
        messages,
        onNew: ignoreNewMessage,
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <ConnectingContext.Provider value={isConnecting}>
                <ThreadPrimitive.Root className="flex min-h-0 flex-1 flex-col">
                    <ThreadPrimitive.Viewport className="flex min-h-0 flex-1 flex-col overflow-y-auto">
                        <div className="mx-auto flex w-full max-w-3xl flex-1 flex-col gap-5 p-4">
                            <ThreadPrimitive.Messages>{() => <ChatMessage />}</ThreadPrimitive.Messages>

                            {children}
                        </div>
                    </ThreadPrimitive.Viewport>
                </ThreadPrimitive.Root>
            </ConnectingContext.Provider>
        </AssistantRuntimeProvider>
    );
};

function convertMessage(message: ChatMessageI): ThreadMessageLike {
    const {id, role, text} = message;

    return {
        content: [{text, type: 'text'}],
        id,
        metadata: {custom: {chatMessage: message}},
        role: role === 'USER' ? 'user' : 'assistant',
    };
}

async function ignoreNewMessage() {
    return undefined;
}
