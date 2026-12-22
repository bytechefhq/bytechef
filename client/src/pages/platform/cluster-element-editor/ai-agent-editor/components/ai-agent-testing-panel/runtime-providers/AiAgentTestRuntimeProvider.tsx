import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {ApprovalResolutionContext} from '@/shared/components/ai-chat/approvalResolutionContext';
import {humanizeAgentErrorMessage} from '@/shared/components/ai-chat/messages/humanizeAgentErrorMessage';
import {SSERequestType, useSSE} from '@/shared/hooks/useSSE';
import {useTestRunInteractions} from '@/shared/hooks/useTestRunInteractions';
import {BASE_PATH, ResponseError} from '@/shared/middleware/platform/workflow/test';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ToolExecutionEventI, hasLastAssistantMessageText} from '@/shared/util/assistant-message-utils';
import {reportFailedTestRunStop} from '@/shared/util/reportFailedTestRunStop';
import {extractStreamChunk} from '@/shared/util/stream-utils';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    CompositeAttachmentAdapter,
    SimpleImageAttachmentAdapter,
    SimpleTextAttachmentAdapter,
    ThreadMessageLike,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {toast} from 'sonner';
import {useShallow} from 'zustand/react/shallow';

import {useAiAgentTestingChatStore, useTestingModeStore} from '../../../stores';

const AI_AGENT_TESTS_URL = `${BASE_PATH}/ai-agent-tests`;

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => message;

const getMessageIndex = (messageId: string | null) => {
    const indexMatch = messageId?.match(/(\d+)$/);

    return indexMatch ? Number(indexMatch[1]) : -1;
};

const isAnswer = (message: ThreadMessageLike) => message.metadata?.custom?.answer === true;

const getJsonPostInit = (body: Record<string, unknown>): RequestInit => ({
    body: JSON.stringify(body),
    headers: {'Content-Type': 'application/json'},
    method: 'POST',
});

const getResumeRequest = (testId: string, payload: Record<string, unknown>) => ({
    init: getJsonPostInit(payload),
    url: `${AI_AGENT_TESTS_URL}/${encodeURIComponent(testId)}/resume`,
});

const stopTestRun = async (testId: string) => {
    const response = await fetch(`${AI_AGENT_TESTS_URL}/${encodeURIComponent(testId)}/stop`, {method: 'POST'});

    if (!response.ok) {
        throw new ResponseError(response, `HTTP ${response.status}`);
    }
};

const stopTestRunInBackground = (testId: string) => {
    stopTestRun(testId).catch(reportFailedTestRunStop);
};

const attachmentAdapter = new CompositeAttachmentAdapter([
    new SimpleImageAttachmentAdapter(),
    new SimpleTextAttachmentAdapter(),
]);

export default function AiAgentTestRuntimeProvider({children}: Readonly<{children: ReactNode}>) {
    const [isRunning, setIsRunning] = useState(false);
    const [streamRequest, setStreamRequest] = useState<SSERequestType>(null);

    const awaitingStreamEventRef = useRef(false);
    const interactionShownRef = useRef(false);
    const testIdRef = useRef<string | null>(null);
    const turnActiveRef = useRef(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const rootClusterElementNodeData = useWorkflowEditorStore((state) => state.rootClusterElementNodeData);
    const workflow = useWorkflowDataStore((state) => state.workflow);
    const {
        addToolExecution,
        appendToLastAssistantMessage,
        conversationId,
        messages,
        placeAssistantContent,
        removeLastAssistantMessage,
        setApprovalRequestDecision,
        setLastAssistantMessageContent,
        setLastAssistantMessageError,
        setMessage,
        truncateMessagesFrom,
    } = useAiAgentTestingChatStore(
        useShallow((state) => ({
            addToolExecution: state.addToolExecution,
            appendToLastAssistantMessage: state.appendToLastAssistantMessage,
            conversationId: state.conversationId,
            messages: state.messages,
            placeAssistantContent: state.placeAssistantContent,
            removeLastAssistantMessage: state.removeLastAssistantMessage,
            setApprovalRequestDecision: state.setApprovalRequestDecision,
            setLastAssistantMessageContent: state.setLastAssistantMessageContent,
            setLastAssistantMessageError: state.setLastAssistantMessageError,
            setMessage: state.setMessage,
            truncateMessagesFrom: state.truncateMessagesFrom,
        }))
    );
    const {setJobKey} = useTestingModeStore();

    const beginTurn = () => {
        awaitingStreamEventRef.current = true;
        turnActiveRef.current = true;

        setIsRunning(true);
    };

    const endTurn = () => {
        awaitingStreamEventRef.current = false;
        turnActiveRef.current = false;

        setIsRunning(false);
        setStreamRequest(null);
    };

    const failTurn = (errorMessage: string) => {
        setLastAssistantMessageError(errorMessage);
        endTurn();
    };

    const {
        answerQuestion,
        eventHandlers: interactionEventHandlers,
        isQuestionPending,
        isTestRunActive,
        onRequestAbort,
        onRequestError,
        onRequestSuccess,
        reset,
        resolveApproval,
    } = useTestRunInteractions({
        getResumeRequest,
        onPaused: endTurn,
        onResumed: beginTurn,
        placeAssistantContent: (content) => {
            interactionShownRef.current = true;

            placeAssistantContent(content);
        },
        removeLastAssistantMessage,
        setMessage,
        setStreamRequest,
        stopPausedRun: stopTestRun,
    });

    const stopTurn = useCallback(() => {
        reset();

        if (!turnActiveRef.current) {
            return;
        }

        awaitingStreamEventRef.current = false;
        turnActiveRef.current = false;

        setIsRunning(false);

        if (testIdRef.current) {
            stopTestRunInBackground(testIdRef.current);
            setStreamRequest(null);
        }
    }, [reset]);

    const showInteraction = (handler: (data: unknown) => void, data: unknown, malformedMessage: string) => {
        interactionShownRef.current = false;

        handler(data);

        if (interactionShownRef.current) {
            return;
        }

        if (testIdRef.current) {
            stopTestRunInBackground(testIdRef.current);
        }

        failTurn(malformedMessage);
    };

    const whileTurnActive = (handler: (data: unknown) => void) => (data: unknown) => {
        if (turnActiveRef.current) {
            handler(data);
        }
    };

    useSSE(streamRequest, {
        eventHandlers: {
            approval_request: whileTurnActive((data) =>
                showInteraction(
                    interactionEventHandlers.approval_request,
                    data,
                    'The agent requested an approval in an unexpected format.'
                )
            ),
            ask_user_question: whileTurnActive((data) =>
                showInteraction(
                    interactionEventHandlers.ask_user_question,
                    data,
                    'The agent asked a question in an unexpected format.'
                )
            ),
            error: whileTurnActive((data) =>
                failTurn(typeof data === 'string' ? humanizeAgentErrorMessage(data) : 'An unexpected error occurred')
            ),
            result: whileTurnActive((data) => {
                if (typeof data === 'string' && data.trim().length > 0) {
                    setLastAssistantMessageContent(data);
                } else if (data !== null && typeof data === 'object') {
                    setLastAssistantMessageContent('```json\n' + JSON.stringify(data, null, 2) + '\n```');
                }

                endTurn();
            }),
            start: (data) => {
                try {
                    const {testId} = typeof data === 'string' ? JSON.parse(data) : (data as {testId: string});

                    if (turnActiveRef.current) {
                        testIdRef.current = testId;

                        setJobKey(testId);
                    } else {
                        stopTestRunInBackground(testId);
                        setStreamRequest(null);
                    }
                } catch (error) {
                    console.error('Failed to parse start event data:', error);

                    failTurn('Failed to start the AI agent test. Please try again.');
                }
            },
            stream: whileTurnActive((data) => {
                const chunk = extractStreamChunk(data);

                if (chunk) {
                    awaitingStreamEventRef.current = false;

                    appendToLastAssistantMessage(chunk);
                }
            }),
            suspended: whileTurnActive(interactionEventHandlers.suspended),
            tool_execution: whileTurnActive((data) => {
                if (typeof data !== 'object' || data === null || !('toolName' in data)) {
                    console.error('Received malformed tool_execution event:', data);

                    return;
                }

                addToolExecution(data as ToolExecutionEventI);
            }),
        },
        onClose: () => {
            if (
                awaitingStreamEventRef.current &&
                !hasLastAssistantMessageText(useAiAgentTestingChatStore.getState().messages)
            ) {
                setLastAssistantMessageError('The response ended unexpectedly.');
            }

            endTurn();
        },
        onRequestAbort,
        onRequestError: (status) => {
            if (onRequestError(status) || !turnActiveRef.current) {
                return;
            }

            const reason = status === null ? 'Connection error occurred' : `HTTP ${status}`;

            failTurn(`Connection to the AI agent test failed: ${reason}`);
        },
        onRequestSuccess,
    });

    const startTestRun = (input: string, attachments: NonNullable<ThreadMessageLike['attachments']>) => {
        testIdRef.current = null;

        setJobKey(null);
        beginTurn();

        try {
            setMessage({content: [], role: 'assistant'} as ThreadMessageLike);

            const request: SSERequestType = {
                init: getJsonPostInit({
                    attachments,
                    conversationId,
                    environmentId: currentEnvironmentId,
                    message: input,
                    workflowId: workflow.id,
                    workflowNodeName: rootClusterElementNodeData?.workflowNodeName,
                }),
                url: AI_AGENT_TESTS_URL,
            };

            setStreamRequest(request);
        } catch (error) {
            console.error('Failed to build AI agent test request:', error);

            failTurn('Failed to send your message. Please try again.');
        }
    };

    const onNew = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            throw new Error('Only text messages are supported');
        }

        const input = message.content[0].text;
        const attachments = message.attachments ?? [];

        setMessage({
            attachments: [...attachments],
            content: input,
            role: 'user',
            ...(isQuestionPending() ? {metadata: {custom: {answer: true}}} : {}),
        });

        if (answerQuestion(input)) {
            if (attachments.length > 0) {
                toast.warning('Attachments are not sent with an answer');
            }

            return;
        }

        reset();
        startTestRun(input, attachments);
    };

    const onEdit = async (message: AppendMessage) => {
        reset();
        truncateMessagesFrom(getMessageIndex(message.parentId) + 1);

        await onNew(message);
    };

    const onReload = async (parentId: string | null) => {
        const precedingMessages = messages.slice(0, getMessageIndex(parentId) + 1);
        const userMessageIndex = precedingMessages.findLastIndex(
            (message) => message.role === 'user' && !isAnswer(message)
        );
        const userMessage = messages[userMessageIndex];

        if (typeof userMessage?.content !== 'string') {
            toast.error('Could not resolve the message to refresh');

            return;
        }

        reset();
        truncateMessagesFrom(userMessageIndex + 1);

        startTestRun(userMessage.content, userMessage.attachments ?? []);
    };

    const onCancel = async () => stopTurn();

    const runtime = useExternalStoreRuntime({
        adapters: {
            attachments: attachmentAdapter,
        },
        convertMessage,
        isRunning,
        messages,
        onCancel,
        onEdit,
        onNew,
        onReload,
    });

    const approvalResolution = useMemo(
        () => ({
            isTestRunActive,
            resolveApproval: async (resumeId: string, payload: Record<string, unknown>) => {
                await resolveApproval(resumeId, payload);

                setApprovalRequestDecision(resumeId, payload.approved === true);
            },
        }),
        [isTestRunActive, resolveApproval, setApprovalRequestDecision]
    );

    useEffect(() => stopTurn, [stopTurn]);

    return (
        <ApprovalResolutionContext.Provider value={approvalResolution}>
            <AssistantRuntimeProvider runtime={runtime}>{children}</AssistantRuntimeProvider>
        </ApprovalResolutionContext.Provider>
    );
}
