import {
    AssistantRuntimeProvider,
    MessagePrimitive,
    type ThreadMessageLike,
    ThreadPrimitive,
    useAuiState,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {
    type ChatDecisionType,
    type ChatFileI,
    type ChatMessageI,
    findOpenRequest,
    getEndText,
    isContinuing,
} from '@bytechef/app/chat';
import {createContext, type ReactNode, useContext, useMemo} from 'react';

import {SentFiles} from './chat-files';
import {ChatRequest} from './chat-request';
import {ChatText} from './chat-text';

interface ChatThreadProps {
    children?: ReactNode;
    isAnswering: boolean;
    isConnecting: boolean;
    isWorking: boolean;
    messages: ChatMessageI[];
    onAnswer: (requestId: string, decision: ChatDecisionType) => void;
    onDownload: (file: ChatFileI) => void;
}

const MESSAGE_PARTS = {Text: ChatText};

const ThreadContext = createContext<Pick<ChatThreadProps, 'isAnswering' | 'isConnecting' | 'onAnswer' | 'onDownload'>>({
    isAnswering: false,
    isConnecting: false,
    onAnswer: () => undefined,
    onDownload: () => undefined,
});

export function ChatThread({
    children,
    isAnswering,
    isConnecting,
    isWorking,
    messages,
    onAnswer,
    onDownload,
}: ChatThreadProps) {
    const threadContext = useMemo(
        () => ({isAnswering, isConnecting, onAnswer, onDownload}),
        [isAnswering, isConnecting, onAnswer, onDownload]
    );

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
}

function ChatMessage() {
    const {custom} = useAuiState(({message}) => message.metadata);
    const {isAnswering, isConnecting, onAnswer, onDownload} = useContext(ThreadContext);

    const chatMessage = custom.chatMessage as ChatMessageI | undefined;

    if (!chatMessage) {
        return null;
    }

    const {files, requests = [], role, state, text} = chatMessage;

    if (role === 'USER') {
        return (
            <MessagePrimitive.Root className="ml-auto max-w-[85%] rounded-lg bg-secondary px-3 py-2 text-sm text-secondary-foreground">
                <span className="sr-only">You: </span>

                <span className="break-words whitespace-pre-wrap">{text}</span>

                {files && files.length > 0 && <SentFiles files={files} onDownload={onDownload} />}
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
                <ChatRequest isAnswering={isAnswering} key={request.id} onAnswer={onAnswer} request={request} />
            ))}

            {state === 'RUNNING' && (isConnecting || (!isWaiting && isContinuing(chatMessage))) && (
                <p className="text-sm text-muted-foreground motion-safe:animate-pulse">
                    {isConnecting ? 'Connecting again' : 'Working'}
                </p>
            )}

            {endText && <p className="text-sm text-muted-foreground">{endText}</p>}
        </MessagePrimitive.Root>
    );
}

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
