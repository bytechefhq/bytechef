import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import getChatTriggerName from '@/pages/platform/workflow-editor/utils/getChatTriggerName';
import {ApprovalResolutionContext} from '@/shared/components/ai-chat/approvalResolutionContext';
import {getErrorItem} from '@/shared/components/workflow-executions/WorkflowExecutionsUtils';
import {useTestRunInteractions} from '@/shared/hooks/useTestRunInteractions';
import {useWorkflowTestStream} from '@/shared/hooks/useWorkflowTestStream';
import {JobStatusEnum, WorkflowTestExecution} from '@/shared/middleware/platform/workflow/test';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {hasLastAssistantMessageText} from '@/shared/util/assistant-message-utils';
import {getTestWorkflowStreamPostRequest} from '@/shared/util/testWorkflow-utils';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    AuiConfig,
    CompositeAttachmentAdapter,
    RealtimeVoiceAdapter,
    SimpleImageAttachmentAdapter,
    SimpleTextAttachmentAdapter,
    type SuggestionConfig,
    Suggestions,
    ThreadMessageLike,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {ReactNode, Ref, useEffect, useImperativeHandle, useMemo, useRef, useState} from 'react';
import {useShallow} from 'zustand/react/shallow';

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => {
    return message;
};

const showErrorMessage = (errorMessage: string) => {
    const {appendToLastAssistantMessage, messages, setLastAssistantMessageContent} =
        useWorkflowTestChatStore.getState();

    if (hasLastAssistantMessageText(messages)) {
        appendToLastAssistantMessage(`\n\n${errorMessage}`);
    } else {
        setLastAssistantMessageContent(errorMessage);
    }
};

const getFailedRunMessage = (workflowTestExecution: WorkflowTestExecution) => {
    const errorMessage =
        getErrorItem(workflowTestExecution)?.error?.message || workflowTestExecution.job?.error?.message;

    return errorMessage ? `The run failed: ${errorMessage}` : 'The run failed.';
};

const WORKFLOW_TEST_CHAT_SUGGESTIONS: SuggestionConfig[] = [
    {label: '', prompt: 'Hello! 👋 How does this work?', title: 'Hello! 👋 How does this work?'},
    {label: '', prompt: 'What can you do?', title: 'What can you do?'},
    {label: '', prompt: 'Give me an example', title: 'Give me an example'},
    {label: '', prompt: 'Help me get started', title: 'Help me get started'},
];

export interface WorkflowTestChatRuntimeProviderHandleI {
    reset: () => void;
}

export function WorkflowTestChatRuntimeProvider({
    children,
    ref,
    voiceAdapter,
}: Readonly<{
    children: ReactNode;
    ref?: Ref<WorkflowTestChatRuntimeProviderHandleI>;
    voiceAdapter?: RealtimeVoiceAdapter;
}>) {
    const [isRunning, setIsRunning] = useState(false);

    const awaitingStreamEventRef = useRef(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const {setWorkflowIsRunning, setWorkflowTestExecution, setWorkflowTestIsPaused} = useWorkflowEditorStore(
        useShallow((state) => ({
            setWorkflowIsRunning: state.setWorkflowIsRunning,
            setWorkflowTestExecution: state.setWorkflowTestExecution,
            setWorkflowTestIsPaused: state.setWorkflowTestIsPaused,
        }))
    );
    const workflow = useWorkflowDataStore((state) => state.workflow!);
    const {
        chatTriggerName,
        conversationId,
        messages,
        placeAssistantContent,
        removeLastAssistantMessage,
        setApprovalRequestDecision,
        setLastAssistantMessageContent,
        setMessage,
    } = useWorkflowTestChatStore(
        useShallow((state) => ({
            chatTriggerName: state.chatTriggerName,
            conversationId: state.conversationId,
            messages: state.messages,
            placeAssistantContent: state.placeAssistantContent,
            removeLastAssistantMessage: state.removeLastAssistantMessage,
            setApprovalRequestDecision: state.setApprovalRequestDecision,
            setLastAssistantMessageContent: state.setLastAssistantMessageContent,
            setMessage: state.setMessage,
        }))
    );

    const {
        answerQuestion,
        eventHandlers,
        isTestRunActive,
        onConnectionLost,
        onRequestAbort,
        onRequestError,
        onRequestSuccess,
        onRunEnded,
        onRunStarted,
        reset,
        resetPausedRun,
        resolveApproval,
        startRun,
    } = useTestRunInteractions({
        closeStream: () => closeStream(),
        onPaused: () => {
            awaitingStreamEventRef.current = false;

            persistJobId(null);
            setIsRunning(false);
            setWorkflowIsRunning(false);
        },
        onPausedChange: (paused) => {
            setWorkflowTestIsPaused(paused);

            if (paused) {
                setWorkflowTestExecution(undefined);
            }
        },
        onResumed: () => {
            awaitingStreamEventRef.current = true;

            setIsRunning(true);
            setWorkflowIsRunning(true);
        },
        placeAssistantContent,
        removeLastAssistantMessage,
        setMessage,
        setStreamRequest: (request) => setStreamRequest(request),
    });

    const {
        close: closeStream,
        error: streamError,
        persistJobId,
        setStreamRequest,
    } = useWorkflowTestStream({
        eventHandlers,
        onError: (errorMessage) => {
            awaitingStreamEventRef.current = false;

            onRunEnded();
            showErrorMessage(errorMessage || 'An unexpected error occurred');
            setIsRunning(false);
        },
        onRequestAbort,
        onRequestError,
        onRequestSuccess,
        onResult: (workflowTestExecution) => {
            awaitingStreamEventRef.current = false;

            onRunEnded();

            if (workflowTestExecution.job?.status === JobStatusEnum.Failed) {
                showErrorMessage(getFailedRunMessage(workflowTestExecution));
            }

            setIsRunning(false);
        },
        onRunDropped: reset,
        onStart: (jobId) => onRunStarted({jobId}),
        onStreamEnd: () => {
            onConnectionLost();

            if (
                awaitingStreamEventRef.current &&
                !hasLastAssistantMessageText(useWorkflowTestChatStore.getState().messages)
            ) {
                setLastAssistantMessageContent('The response ended unexpectedly.');
            }

            awaitingStreamEventRef.current = false;

            setIsRunning(false);
            setWorkflowIsRunning(false);
        },
        workflowId: workflow.id!,
    });

    const onNew = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            throw new Error('Only text messages are supported');
        }

        const input = message.content[0].text;

        if (messages.length === 0) {
            reset();
        }

        setMessage({attachments: [...(message.attachments ?? [])], content: input, role: 'user'});

        if (answerQuestion(input)) {
            return;
        }

        reset();
        setIsRunning(true);
        setWorkflowIsRunning(true);

        try {
            // Prepare an empty assistant message so streaming appears immediately
            setMessage({content: '', role: 'assistant'} as ThreadMessageLike);

            const testRunChatTriggerName = getChatTriggerName(workflow, chatTriggerName);

            const request = getTestWorkflowStreamPostRequest({
                environmentId: currentEnvironmentId,
                id: workflow.id!,
                testWorkflowRequest: {
                    inputs: {
                        [testRunChatTriggerName]: {
                            attachments: message.attachments,
                            conversationId,
                            message: input,
                        },
                    },
                    pausable: true,
                    triggerName: testRunChatTriggerName,
                },
            });

            awaitingStreamEventRef.current = true;

            startRun(request);
        } catch (error) {
            console.error('Failed to build test workflow stream request:', error);

            showErrorMessage('Failed to send your message. Please try again.');
            setIsRunning(false);
            setWorkflowIsRunning(false);
        }
    };

    const runtime = useExternalStoreRuntime({
        adapters: {
            attachments: new CompositeAttachmentAdapter([
                new SimpleImageAttachmentAdapter(),
                new SimpleTextAttachmentAdapter(),
            ]),
            ...(voiceAdapter ? {voice: voiceAdapter} : {}),
        },
        convertMessage,
        isRunning,
        messages,
        onNew,
    });

    const approvalResolution = useMemo(
        () => ({
            isTestRunActive,
            resolveApproval: async (resumeId: string, payload: Record<string, unknown>) => {
                await resolveApproval(resumeId, payload);

                setApprovalRequestDecision(
                    resumeId,
                    typeof payload.approved === 'boolean' ? payload.approved : undefined
                );
            },
        }),
        [isTestRunActive, resolveApproval, setApprovalRequestDecision]
    );

    useImperativeHandle(ref, () => ({reset}), [reset]);

    useEffect(() => reset, [reset]);

    useEffect(() => {
        window.addEventListener('pagehide', resetPausedRun);

        return () => window.removeEventListener('pagehide', resetPausedRun);
    }, [resetPausedRun]);

    useEffect(() => {
        if (streamError) {
            showErrorMessage(`The request failed: ${streamError}`);

            setIsRunning(false);
            setWorkflowIsRunning(false);
        }
    }, [setWorkflowIsRunning, streamError]);

    return (
        <ApprovalResolutionContext.Provider value={approvalResolution}>
            <AssistantRuntimeProvider
                config={AuiConfig({suggestions: Suggestions(WORKFLOW_TEST_CHAT_SUGGESTIONS)})}
                runtime={runtime}
            >
                {children}
            </AssistantRuntimeProvider>
        </ApprovalResolutionContext.Provider>
    );
}
