import {ApprovalResolutionContext} from '@/shared/components/ai-chat/approvalResolutionContext';
import {SSERequestType, useSSE} from '@/shared/hooks/useSSE';
import {UseTestRunInteractionsResultI, useTestRunInteractions} from '@/shared/hooks/useTestRunInteractions';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {
    appendToLastAssistantMessage,
    placeAssistantContent,
    removeLastAssistantMessage,
    setLastAssistantMessageContent,
    setLastAssistantMessageError,
} from '@/shared/util/assistant-message-utils';
import {generateRandomId} from '@/shared/util/random-utils';
import {extractStreamChunk} from '@/shared/util/stream-utils';
import {getTestWorkflowStreamPostRequest} from '@/shared/util/testWorkflow-utils';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    CompositeAttachmentAdapter,
    SimpleImageAttachmentAdapter,
    SimpleTextAttachmentAdapter,
    type SuggestionConfig,
    Suggestions,
    ThreadMessageLike,
    useAui,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {ReactNode, useCallback, useEffect, useMemo, useState} from 'react';

export const AGENT_TEST_CHAT_TRIGGER_NODE_NAME = 'chat_1';

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => message;

interface AgentTestChatJobI {
    error?: {message?: string} | null;
    outputs?: {message?: string} | null;
    status?: string;
    taskExecutions?: {error?: {message?: string} | null}[] | null;
}

function getFailedJobErrorMessage(job: AgentTestChatJobI | undefined): string | undefined {
    if (job?.status !== 'FAILED') {
        return undefined;
    }

    const failedTaskExecution = job.taskExecutions?.find((taskExecution) => taskExecution.error?.message);

    return job.error?.message || failedTaskExecution?.error?.message || 'The agent run failed.';
}

const attachmentAdapter = new CompositeAttachmentAdapter([
    new SimpleImageAttachmentAdapter(),
    new SimpleTextAttachmentAdapter(),
]);

export interface BuildAgentTestChatStreamRequestPropsI {
    attachments?: AppendMessage['attachments'];
    conversationId: string | undefined;
    environmentId: number;
    message: string;
    workflowId: string;
}

export function buildAgentTestChatStreamRequest({
    attachments,
    conversationId,
    environmentId,
    message,
    workflowId,
}: BuildAgentTestChatStreamRequestPropsI) {
    return getTestWorkflowStreamPostRequest({
        environmentId,
        id: workflowId,
        testWorkflowRequest: {
            inputs: {
                [AGENT_TEST_CHAT_TRIGGER_NODE_NAME]: {
                    attachments,
                    conversationId,
                    message,
                },
            },
            pausable: true,
        },
    });
}

export interface UseAgentTestChatRuntimeResultI {
    conversationId: string;
    isRunning: boolean;
    isTestRunActive: UseTestRunInteractionsResultI['isTestRunActive'];
    messages: ThreadMessageLike[];
    onNew: (message: AppendMessage) => Promise<void>;
    resolveApproval: UseTestRunInteractionsResultI['resolveApproval'];
    runtime: ReturnType<typeof useExternalStoreRuntime>;
}

export function useAgentTestChatRuntime(workflowId: string): UseAgentTestChatRuntimeResultI {
    const [messages, setMessages] = useState<ThreadMessageLike[]>([]);
    const [isRunning, setIsRunning] = useState(false);
    const [streamRequest, setStreamRequest] = useState<SSERequestType>(null);

    const [conversationId] = useState(() => generateRandomId());

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const setMessage = useCallback((message: ThreadMessageLike) => {
        setMessages((previousMessages) => [...previousMessages, message]);
    }, []);

    const {
        answerQuestion,
        eventHandlers: interactionEventHandlers,
        isTestRunActive,
        onConnectionLost,
        onRequestAbort,
        onRequestError,
        onRequestSuccess,
        onRunEnded,
        onRunStarted,
        reset,
        resolveApproval,
        startRun,
    } = useTestRunInteractions({
        closeStream: () => closeStream(),
        onPaused: () => setIsRunning(false),
        onResumed: () => setIsRunning(true),
        placeAssistantContent: (content) =>
            setMessages((previousMessages) => placeAssistantContent(previousMessages, content)),
        removeLastAssistantMessage: () =>
            setMessages((previousMessages) => removeLastAssistantMessage(previousMessages)),
        setMessage,
        setStreamRequest,
    });

    const eventHandlers = useMemo(
        () => ({
            ...interactionEventHandlers,
            error: (data: unknown) => {
                const errorMessage = typeof data === 'string' && data ? data : 'An unexpected error occurred';

                onRunEnded();
                setMessages((previousMessages) => setLastAssistantMessageError(previousMessages, errorMessage));
                setIsRunning(false);
                setStreamRequest(null);
            },
            result: (data: unknown) => {
                try {
                    const resultData = typeof data === 'string' ? JSON.parse(data) : data;
                    const job = (resultData as {job?: AgentTestChatJobI})?.job;
                    const failedJobErrorMessage = getFailedJobErrorMessage(job);
                    const message = job?.outputs?.message ?? '';

                    if (failedJobErrorMessage) {
                        setMessages((previousMessages) =>
                            setLastAssistantMessageError(previousMessages, failedJobErrorMessage)
                        );
                    } else if (message && message.trim().length > 0) {
                        setMessages((previousMessages) => setLastAssistantMessageContent(previousMessages, message));
                    }
                } catch (error) {
                    console.error('Failed to parse agent test chat result:', error);
                } finally {
                    onRunEnded();
                    setIsRunning(false);
                    setStreamRequest(null);
                }
            },
            start: onRunStarted,
            stream: (data: unknown) => {
                const chunk = extractStreamChunk(data);

                if (chunk) {
                    setMessages((previousMessages) => appendToLastAssistantMessage(previousMessages, chunk));
                }
            },
        }),
        [interactionEventHandlers, onRunEnded, onRunStarted]
    );

    const {close: closeStream, connectionState} = useSSE(streamRequest, {
        eventHandlers,
        onClose: onConnectionLost,
        onRequestAbort,
        onRequestError: (status, _request, problemDetail) => {
            if (onRequestError(status, problemDetail)) {
                return;
            }

            const errorMessage =
                status === null
                    ? 'The connection to the agent was lost.'
                    : `The test request failed with status ${status}.`;

            setMessages((previousMessages) => setLastAssistantMessageError(previousMessages, errorMessage));
            setIsRunning(false);
            setStreamRequest(null);
        },
        onRequestSuccess,
    });

    const onNew = useCallback(
        async (message: AppendMessage) => {
            if (message.content[0]?.type !== 'text') {
                throw new Error('Only text messages are supported');
            }

            const input = message.content[0].text;

            setMessage({attachments: [...(message.attachments ?? [])], content: input, role: 'user'});

            if (answerQuestion(input)) {
                return;
            }

            reset();

            setIsRunning(true);

            try {
                setMessage({content: '', role: 'assistant'});

                const request = buildAgentTestChatStreamRequest({
                    attachments: message.attachments,
                    conversationId,
                    environmentId: currentEnvironmentId,
                    message: input,
                    workflowId,
                });

                startRun(request);
            } catch (error) {
                console.error('Failed to build agent test chat stream request:', error);

                setIsRunning(false);
            }
        },
        [answerQuestion, conversationId, currentEnvironmentId, reset, setMessage, startRun, workflowId]
    );

    const runtime = useExternalStoreRuntime(
        useMemo(
            () => ({
                adapters: {attachments: attachmentAdapter},
                convertMessage,
                isRunning,
                messages,
                onNew,
            }),
            [isRunning, messages, onNew]
        )
    );

    useEffect(() => {
        if (connectionState === 'CLOSED' || connectionState === 'ERROR') {
            setIsRunning(false);
        }
    }, [connectionState]);

    useEffect(() => {
        return () => {
            reset();

            setIsRunning(false);
        };
    }, [reset]);

    useEffect(() => {
        window.addEventListener('pagehide', reset);

        return () => window.removeEventListener('pagehide', reset);
    }, [reset]);

    return {conversationId, isRunning, isTestRunActive, messages, onNew, resolveApproval, runtime};
}

export function AgentTestChatRuntimeProvider({
    children,
    suggestions,
    workflowId,
}: Readonly<{
    children: ReactNode;
    suggestions?: SuggestionConfig[];
    workflowId: string;
}>) {
    const {isTestRunActive, resolveApproval, runtime} = useAgentTestChatRuntime(workflowId);

    const approvalResolution = useMemo(() => ({isTestRunActive, resolveApproval}), [isTestRunActive, resolveApproval]);

    const aui = useAui({suggestions: Suggestions(suggestions ?? [])});

    return (
        <ApprovalResolutionContext.Provider value={approvalResolution}>
            <AssistantRuntimeProvider aui={aui} runtime={runtime}>
                {children}
            </AssistantRuntimeProvider>
        </ApprovalResolutionContext.Provider>
    );
}
