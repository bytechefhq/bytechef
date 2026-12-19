import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiChatIdContext} from '@/shared/components/ai-chat/aiChatIdContext';
import {
    findExternalStoreMessageIndex,
    findTurnUserMessageIndex,
} from '@/shared/components/ai-chat/messages/findExternalStoreMessageIndex';
import {toRunErrorData} from '@/shared/components/ai-chat/messages/toRunErrorData';
import {parseJson, toToolResultDataPart} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {resolveRememberedModel} from '@/shared/components/ai/model-picker/resolveRememberedModel';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {
    Source,
    WorkflowBuilderCopilotParametersI,
    isConnectedUserSource,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {toAgentMessages} from '@/shared/components/copilot/utils/toAgentMessages';
import {AiChatMessageFeedbackRatingType, useAnalytics, useIsAnalyticsEnabled} from '@/shared/hooks/useAnalytics';
import {useAiProviderCatalogQuery} from '@/shared/middleware/graphql';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {getCookie} from '@/shared/util/cookie-utils';
import {getRandomId} from '@/shared/util/random-utils';
import {AgentSubscriber, HttpAgent, contentToText} from '@ag-ui/client';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    AuiConfig,
    type SuggestionConfig,
    Suggestions,
    ThreadMessage,
    ThreadMessageLike,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {ReactNode, useEffect, useMemo, useRef, useState} from 'react';
import {toast} from 'sonner';
import {useShallow} from 'zustand/react/shallow';

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => {
    return message;
};

export function CopilotRuntimeProvider({
    children,
    source: sourceProp,
    suggestions,
}: Readonly<{
    children: ReactNode;
    source?: Source;
    suggestions?: SuggestionConfig[];
}>) {
    const [isRunning, setIsRunning] = useState(false);

    const abortedAgentsRef = useRef(new WeakSet<HttpAgent>());

    const {
        addMessage,
        appendToLastAssistantMessage,
        context,
        conversationId,
        editUserMessage,
        messages,
        pendingPrompt,
        selectedLlmModel,
        selectedLlmProvider,
        selectedReasoningEffort,
    } = useCopilotStore(
        useShallow((state) => ({
            addMessage: state.addMessage,
            appendToLastAssistantMessage: state.appendToLastAssistantMessage,
            context: state.context,
            conversationId: state.conversationId,
            editUserMessage: state.editUserMessage,
            messages: state.messages,
            pendingPrompt: state.pendingPrompt,
            selectedLlmModel: state.selectedLlmModel,
            selectedLlmProvider: state.selectedLlmProvider,
            selectedReasoningEffort: state.selectedReasoningEffort,
        }))
    );

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const analytics = useAnalytics();
    const analyticsEnabled = useIsAnalyticsEnabled();

    const sourceKey = sourceProp ?? context?.source ?? Source.WORKFLOW_EDITOR;

    const connectedUser = isConnectedUserSource(sourceKey);

    const connectedUserWorkflowUuid = connectedUser
        ? (context?.parameters as WorkflowBuilderCopilotParametersI | undefined)?.workflowUuid
        : undefined;

    const catalogEnvironment = context?.environmentId ?? currentEnvironmentId;

    const {data: providerCatalogData} = useAiProviderCatalogQuery(
        {environment: String(catalogEnvironment)},
        {enabled: !connectedUser && catalogEnvironment >= 0}
    );

    const agent = useMemo(() => {
        if (!conversationId) {
            return null;
        }

        if (connectedUser) {
            if (!connectedUserWorkflowUuid) {
                return null;
            }

            return new HttpAgent({
                agentId: sourceKey,
                threadId: conversationId,
                url: `/api/embedded/v1/automation/workflows/${encodeURIComponent(connectedUserWorkflowUuid)}/copilot/chat`,
            });
        }

        return new HttpAgent({
            agentId: sourceKey,
            headers: {
                'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || '',
            },
            threadId: conversationId,
            url: `/api/platform/internal/ai/chat/${sourceKey.toLowerCase()}`,
        });
    }, [connectedUser, connectedUserWorkflowUuid, conversationId, sourceKey]);

    const runAgentNow = async () => {
        if (!agent) {
            throw new Error('Copilot is not ready: taskId has not been initialized yet');
        }

        const runConversationId = conversationId;

        const isStaleRun = () =>
            useCopilotStore.getState().conversationId !== runConversationId || abortedAgentsRef.current.has(agent);

        const toolCallNamesById = new Map<string, string>();

        let textMessageHasBubble = false;

        const subscriber: AgentSubscriber = {
            onRunErrorEvent: ({event}) => {
                if (isStaleRun()) {
                    return;
                }

                addMessage({
                    content: [
                        {data: toRunErrorData({code: event?.code, message: event?.message}), type: 'data-run-error'},
                    ],
                    role: 'assistant',
                });
            },
            onTextMessageContentEvent: ({event, textMessageBuffer}) => {
                if (isStaleRun()) {
                    return;
                }

                const text = textMessageBuffer + event.delta;

                if (textMessageHasBubble) {
                    appendToLastAssistantMessage(text);
                } else {
                    textMessageHasBubble = true;

                    addMessage({content: text, role: 'assistant'});
                }
            },
            onTextMessageEndEvent: ({textMessageBuffer}) => {
                if (isStaleRun()) {
                    return;
                }

                if (textMessageHasBubble) {
                    appendToLastAssistantMessage(textMessageBuffer);
                }
            },
            onTextMessageStartEvent: () => {
                textMessageHasBubble = false;
            },
            onToolCallResultEvent: ({event}) => {
                if (isStaleRun()) {
                    return;
                }

                const toolCallName = toolCallNamesById.get(event.toolCallId);

                toolCallNamesById.delete(event.toolCallId);

                const toolResultContent = contentToText(event.content);

                useCopilotToolResultHandlerRegistry.getState().runFor(toolCallName ?? '', toolResultContent);

                const dataPart = toToolResultDataPart(toolCallName ?? '', toolResultContent);

                if (!dataPart) {
                    return;
                }

                if (!dataPart.ok) {
                    const errorEnvelope = parseJson<{error?: unknown}>(
                        toolResultContent,
                        'copilot tool-result error envelope'
                    );
                    const envelopeError =
                        errorEnvelope != null && typeof errorEnvelope.error === 'string' ? errorEnvelope.error : null;

                    aiChatToolCallStore
                        .getState()
                        .completeToolCall(event.toolCallId, {error: envelopeError ?? dataPart.errorMessage}, true);

                    if (envelopeError == null) {
                        toast.error(dataPart.errorMessage);
                    }

                    return;
                }

                addMessage({
                    content: [{data: dataPart.data, type: dataPart.type as `data-${string}`}],
                    role: 'assistant',
                });
            },
            onToolCallStartEvent: ({event}) => {
                toolCallNamesById.set(event.toolCallId, event.toolCallName);
            },
        };

        setIsRunning(true);

        try {
            const contextWithoutError: Record<string, unknown> = {...(context ?? {})};

            delete contextWithoutError.workflowExecutionError;

            const currentWorkspaceId = useWorkspaceStore.getState().currentWorkspaceId;

            const persistedModel =
                connectedUser || (selectedLlmProvider != null && selectedLlmModel != null)
                    ? null
                    : resolveRememberedModel(currentWorkspaceId, providerCatalogData?.aiProviderCatalog);

            const userSelectedLlmProvider = selectedLlmProvider ?? persistedModel?.provider ?? null;
            const userSelectedLlmModel = selectedLlmModel ?? persistedModel?.model ?? null;
            const userSelectedReasoningEffort =
                selectedReasoningEffort !== undefined
                    ? selectedReasoningEffort
                    : (persistedModel?.reasoningEffort ?? null);

            agent.setMessages(toAgentMessages(useCopilotStore.getState().messages));

            agent.setState({
                ...contextWithoutError,
                ...useCopilotStateContributorRegistry.getState().contribute(),
                environmentId: String(context?.environmentId ?? environmentStore.getState().currentEnvironmentId ?? 0),
                ...(currentWorkspaceId != null ? {workspaceId: String(currentWorkspaceId)} : {}),
                ...(userSelectedLlmProvider != null && userSelectedLlmModel != null
                    ? {userSelectedLlmModel, userSelectedLlmProvider}
                    : {}),
                ...(userSelectedReasoningEffort != null ? {userSelectedReasoningEffort} : {}),
            });

            await agent.runAgent({runId: getRandomId()}, subscriber);
        } catch (error) {
            if (!isStaleRun()) {
                throw error;
            }
        } finally {
            if (!isStaleRun()) {
                useCopilotPostTurnRegistry.getState().runFor(sourceKey);
            }

            setIsRunning(false);
        }
    };

    const onNew = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            toast.error('Only text messages are supported');

            return;
        }

        if (!agent) {
            toast.error('Copilot is not ready yet');

            return;
        }

        await sendUserMessage(message.content[0].text);
    };

    const sendUserMessage = async (input: string) => {
        try {
            addMessage({content: input, id: getRandomId(), role: 'user'});

            await runAgentNow();
        } catch (error) {
            const errorMessage = error instanceof Error ? error.message : String(error);

            console.error('Copilot send failed:', error);
            toast.error(`Failed to send message: ${errorMessage}`);
        }
    };

    const onEdit = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            toast.error('Only text messages are supported');

            return;
        }

        if (!agent) {
            toast.error('Copilot is not ready yet');

            return;
        }

        const storeMessages = useCopilotStore.getState().messages;

        const editedIndex = findExternalStoreMessageIndex(storeMessages, message.sourceId);

        if (editedIndex === -1 || storeMessages[editedIndex].role !== 'user') {
            toast.error('Could not resolve edited message');

            return;
        }

        const input = message.content[0].text;

        try {
            editUserMessage(editedIndex, input);

            await runAgentNow();
        } catch (error) {
            const errorMessage = error instanceof Error ? error.message : String(error);

            console.error('Copilot edit failed:', error);
            toast.error(`Failed to update message: ${errorMessage}`);
        }
    };

    const onReload = async (parentId: string | null) => {
        if (!agent) {
            toast.error('Copilot is not ready yet');

            return;
        }

        const storeMessages = useCopilotStore.getState().messages;

        const parentIndex = findExternalStoreMessageIndex(storeMessages, parentId);

        const userMessageIndex = parentIndex === -1 ? -1 : findTurnUserMessageIndex(storeMessages, parentIndex);

        if (userMessageIndex === -1) {
            toast.error('Could not resolve message to refresh');

            return;
        }

        try {
            useCopilotStore.setState({messages: storeMessages.slice(0, userMessageIndex + 1)});

            await runAgentNow();
        } catch (error) {
            const errorMessage = error instanceof Error ? error.message : String(error);

            toast.error(`Failed to refresh response: ${errorMessage}`);
        }
    };

    const onFeedbackSubmit = ({message, type}: {message: ThreadMessage; type: AiChatMessageFeedbackRatingType}) => {
        if (analyticsEnabled) {
            analytics.captureCopilotMessageFeedback(sourceKey, message.id, type);
        }
    };

    const runtime = useExternalStoreRuntime({
        adapters: connectedUser ? undefined : {feedback: {submit: onFeedbackSubmit}},
        convertMessage,
        isRunning,
        messages,
        onEdit,
        onNew,
        onReload,
    });

    useEffect(() => {
        const abortedAgents = abortedAgentsRef.current;

        if (agent) {
            abortedAgents.delete(agent);
        }

        return () => {
            if (agent) {
                abortedAgents.add(agent);

                agent.abortRun();
            }
        };
    }, [agent]);

    useEffect(() => {
        if (!agent || isRunning || pendingPrompt === undefined || sourceKey !== context?.source) {
            return;
        }

        const timeoutId = setTimeout(() => {
            const prompt = useCopilotStore.getState().takePendingPrompt();

            if (prompt) {
                void sendUserMessage(prompt);
            }
        }, 0);

        return () => clearTimeout(timeoutId);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [agent, context?.source, isRunning, pendingPrompt, sourceKey]);

    return (
        <AssistantRuntimeProvider config={AuiConfig({suggestions: Suggestions(suggestions ?? [])})} runtime={runtime}>
            <AiChatIdContext.Provider value={conversationId}>{children}</AiChatIdContext.Provider>
        </AssistantRuntimeProvider>
    );
}
