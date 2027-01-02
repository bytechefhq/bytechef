import {
    AssistantRuntimeProvider,
    MessagePrimitive,
    type ThreadMessageLike,
    ThreadPrimitive,
    useAuiState,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {type ReactNode, createContext, useContext, useMemo} from 'react';

import {CONNECTING_TEXT, WORKING_TEXT, findOpenRequest, getEndText, isContinuing} from '../../shared/chat/chatTexts';
import {SentFiles} from './ChatFileList';
import {ChatRequestCard} from './ChatRequestCard';
import {ChatText} from './ChatText';

import type {ChatMessageI} from '../../shared/chat/chatTypes';

interface ChatThreadProps {
    children?: ReactNode;
    instanceId: string;
    isConnecting: boolean;
    isWorking: boolean;
    messages: ChatMessageI[];
}

const ThreadContext = createContext({instanceId: '', isConnecting: false});

const MESSAGE_PARTS = {Text: ChatText};

const ChatMessage = () => {
    const {custom} = useAuiState(({message}) => message.metadata);

    const {instanceId, isConnecting} = useContext(ThreadContext);

    const chatMessage = custom.chatMessage as ChatMessageI | undefined;

    if (!chatMessage) {
        return null;
    }

    const {files, requests = [], role, state, text} = chatMessage;

    if (role === 'USER') {
        return (
            <MessagePrimitive.Root className="ml-auto max-w-[85%] rounded-lg bg-surface-neutral-secondary px-3 py-2 text-sm">
                <span className="sr-only">You: </span>

                <span className="break-words whitespace-pre-wrap">{text}</span>

                {files && files.length > 0 && <SentFiles files={files} instanceId={instanceId} />}
            </MessagePrimitive.Root>
        );
    }

    const endText = getEndText(chatMessage);
    const isWaiting = findOpenRequest(chatMessage) !== undefined;

    return (
        <MessagePrimitive.Root className="flex flex-col gap-2">
            <span className="sr-only">Answer: </span>

            {text && <MessagePrimitive.Parts components={MESSAGE_PARTS} />}

            {requests.map((request) => (
                <ChatRequestCard key={request.id} request={request} />
            ))}

            {state === 'RUNNING' && (isConnecting || (!isWaiting && isContinuing(chatMessage))) && (
                <p className="animate-pulse text-sm text-content-neutral-secondary">
                    {isConnecting ? CONNECTING_TEXT : WORKING_TEXT}
                </p>
            )}

            {endText && <p className="text-sm text-content-neutral-secondary">{endText}</p>}
        </MessagePrimitive.Root>
    );
};

export const ChatThread = ({children, instanceId, isConnecting, isWorking, messages}: ChatThreadProps) => {
    const threadContext = useMemo(() => ({instanceId, isConnecting}), [instanceId, isConnecting]);

    const runtime = useExternalStoreRuntime({
        convertMessage,
        isRunning: isWorking,
        messages,
        onNew: ignoreNewMessage,
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <ThreadContext.Provider value={threadContext}>
                <ThreadPrimitive.Root className="flex min-h-0 flex-1 flex-col">
                    <ThreadPrimitive.Viewport className="flex min-h-0 flex-1 flex-col overflow-y-auto">
                        <div className="mx-auto flex w-full max-w-3xl flex-1 flex-col gap-5 p-4">
                            <ThreadPrimitive.Messages>{() => <ChatMessage />}</ThreadPrimitive.Messages>

                            {children}
                        </div>
                    </ThreadPrimitive.Viewport>
                </ThreadPrimitive.Root>
            </ThreadContext.Provider>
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
