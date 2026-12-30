/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.agent.tool;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * A {@link ToolCallingManager} that lets a tool suspend the agent. A tool suspends by calling
 * {@link ActionContext#suspend} on the agent's action context and returning {@link ToolSuspension}'s suspended tool
 * result; this manager then stores the conversation and the pending tool call through
 * {@link AgentToolSuspensionStorage}, whose continue parameter keys a suspending tool must not use, and ends the turn.
 *
 * <p>
 * When the model calls several tools in one round, they run one at a time, because a tool that suspends cannot be
 * identified before it runs. A call after a suspend that is not an open sub-workflow batch gets
 * {@link #NOT_EXECUTED_TOOL_RESULT}.
 *
 * @author Ivica Cardic
 */
public final class SuspendableToolCallingManager implements ToolCallingManager {

    public static final String NOT_EXECUTED_TOOL_RESULT =
        "Not executed: another tool call in this turn paused the conversation for a human response. Call this " +
            "tool again if it is still needed.";

    public static final String DEFERRED_CONVERSATION_CONTINUE_PARAMETER_KEY =
        "__BYTECHEF_AGENT_DEFERRED_CONVERSATION__";

    private static final Logger log = LoggerFactory.getLogger(SuspendableToolCallingManager.class);

    private static final String GENERATED_TOOL_CALL_ID_PREFIX = "call_";
    private static final String REQUEST_ID = "requestId";

    private final ToolCallingManager delegate;
    private final ActionContextAware actionContext;

    public SuspendableToolCallingManager(ToolCallingManager delegate, ActionContextAware actionContext) {
        this.delegate = delegate;
        this.actionContext = actionContext;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        ToolExecutionResult result;

        try {
            result = executeToolCallsUntilSuspended(prompt, withUniqueToolCallIds(chatResponse));
        } catch (RuntimeException exception) {
            if (actionContext.getSuspend() != null) {
                log.warn(
                    "Tool execution failed after a tool suspended the agent. The suspend is not persisted because " +
                        "the exception fails the agent.",
                    exception);
            }

            throw exception;
        }

        List<Message> conversation = result.conversationHistory();

        ActionContext.Suspend suspend = actionContext.getSuspend();

        if (suspend == null) {
            return actionContext.isSuspendDeferred() && hasDeferredToolResponse(conversation)
                ? deferConversation(conversation) : result;
        }

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        if (AgentToolSuspensionStorage.isStored(continueParameters)) {
            throw new IllegalStateException(
                "The suspending tool's continue parameters already contain the reserved key '" +
                    AgentToolSuspension.CONTINUE_PARAMETER_KEY + "' or '" +
                    AgentToolSuspensionStorage.DATA_STORAGE_KEY_CONTINUE_PARAMETER_KEY + "'.");
        }

        AgentToolSuspensionStorage.put(
            continueParameters,
            new AgentToolSuspension(
                ConversationState.from(conversation), getPendingToolCalls(conversation, suspend),
                getToolWorkflowNodeNames(prompt, conversation)),
            actionContext);

        actionContext.suspend(new ActionContext.Suspend(continueParameters, suspend.expiresAt()));

        return ToolExecutionResult.builder()
            .conversationHistory(withEmptiedLastToolResponse(conversation))
            .returnDirect(true)
            .build();
    }

    private static Map<String, String> getToolWorkflowNodeNames(Prompt prompt, List<Message> conversation) {
        if (!(prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions)) {
            return Map.of();
        }

        List<ToolCallback> toolCallbacks = toolCallingChatOptions.getToolCallbacks();

        if (toolCallbacks == null) {
            return Map.of();
        }

        Set<String> calledToolNames = new HashSet<>();

        for (Message message : conversation) {
            if (message instanceof AssistantMessage assistantMessage) {
                for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                    calledToolNames.add(toolCall.name());
                }
            }
        }

        Map<String, String> toolWorkflowNodeNames = new HashMap<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            if (toolCallback instanceof WorkflowNodeToolCallback workflowNodeToolCallback &&
                calledToolNames.contains(toolDefinition.name())) {

                toolWorkflowNodeNames.put(toolDefinition.name(), workflowNodeToolCallback.getWorkflowNodeName());
            }
        }

        return toolWorkflowNodeNames;
    }

    private ToolExecutionResult deferConversation(List<Message> conversation) {
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) conversation.getLast();

        List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses()
            .stream()
            .map(toolResponse -> ToolSuspension.isDeferredToolResult(toolResponse.responseData())
                ? new ToolResponseMessage.ToolResponse(
                    toolResponse.id(), toolResponse.name(), NOT_EXECUTED_TOOL_RESULT)
                : toolResponse)
            .toList();

        List<Message> deferredConversation = new ArrayList<>(conversation.subList(0, conversation.size() - 1));

        deferredConversation.add(
            ToolResponseMessage.builder()
                .responses(toolResponses)
                .metadata(toolResponseMessage.getMetadata())
                .build());

        actionContext.suspend(
            new ActionContext.Suspend(
                Map.of(
                    DEFERRED_CONVERSATION_CONTINUE_PARAMETER_KEY, ConversationState.from(deferredConversation)),
                null));

        return ToolExecutionResult.builder()
            .conversationHistory(withEmptiedLastToolResponse(deferredConversation))
            .returnDirect(true)
            .build();
    }

    private static boolean hasDeferredToolResponse(List<Message> conversation) {
        return !conversation.isEmpty() && conversation.getLast() instanceof ToolResponseMessage toolResponseMessage &&
            toolResponseMessage.getResponses()
                .stream()
                .anyMatch(toolResponse -> ToolSuspension.isDeferredToolResult(toolResponse.responseData()));
    }

    private List<PendingToolCall> getPendingToolCalls(List<Message> conversation, ActionContext.Suspend suspend) {
        List<String> suspendedToolResults = ToolSuspension.getSuspendedToolResults(suspend);

        if (suspendedToolResults.isEmpty()) {
            throw new IllegalStateException(
                "A tool suspended the agent but no tool response carried the suspended tool result; the tool most " +
                    "likely failed after it suspended. Other tool responses: " +
                    describeToolResponses(conversation));
        }

        List<String> requestIds = NestedAgentSuspension.isNested(suspend.continueParameters())
            ? List.of() : getPendingSubflowRequestIds(suspend);

        for (String requestId : requestIds) {
            if (!suspendedToolResults.contains(requestId)) {
                throw new IllegalStateException(
                    "The pending sub-workflow request '" + requestId + "' has no suspended tool result.");
            }
        }

        List<PendingToolCall> pendingToolCalls = new ArrayList<>();

        for (String suspendedToolResult : suspendedToolResults) {
            String suspendedToolCallId = findSuspendedToolCallId(conversation, suspendedToolResult);

            ClusterElementCallRef suspendedCallRef = findSuspendedCall(suspendedToolResult);

            pendingToolCalls.add(
                new PendingToolCall(
                    suspendedToolCallId, suspendedToolResult,
                    requestIds.contains(suspendedToolResult) ? suspendedToolResult : null,
                    suspendedCallRef == null ? null : suspendedCallRef.id(),
                    suspendedCallRef == null ? null : suspendedCallRef.workflowNodeName()));
        }

        return pendingToolCalls;
    }

    private static List<String> getPendingSubflowRequestIds(ActionContext.Suspend suspend) {
        Map<String, ?> continueParameters = suspend.continueParameters();

        if (!(continueParameters.get(SubflowRequestConstants.PENDING_SUBFLOWS) instanceof List<?> pendingSubflows)) {
            return List.of();
        }

        List<String> requestIds = new ArrayList<>();

        for (Object pendingSubflow : pendingSubflows) {
            Object requestId = switch (pendingSubflow) {
                case PendingSubflowRequest pendingSubflowRequest -> pendingSubflowRequest.requestId();
                case Map<?, ?> map -> map.get(REQUEST_ID);
                case null, default -> null;
            };

            if (!(requestId instanceof String requestIdString)) {
                throw new IllegalStateException("A pending sub-workflow request has no suspended tool result.");
            }

            requestIds.add(requestIdString);
        }

        return requestIds;
    }

    private @Nullable ClusterElementCallRef findSuspendedCall(String suspendedToolResult) {
        Long taskExecutionId = actionContext.getTaskExecutionId();

        if (taskExecutionId == null || actionContext.getJobId() == null) {
            return null;
        }

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        Optional<ClusterElementCallRef> suspendedCall = clusterElementCallRecorder.findSuspendedCall(
            taskExecutionId, suspendedToolResult);

        return suspendedCall.orElse(null);
    }

    private ToolExecutionResult executeToolCallsUntilSuspended(Prompt prompt, ChatResponse chatResponse) {
        Generation toolCallGeneration = chatResponse.getResults()
            .stream()
            .filter(generation -> generation.getOutput()
                .hasToolCalls())
            .findFirst()
            .orElse(null);

        if (toolCallGeneration == null) {
            return executeDelegateToolCalls(prompt, List.of(), chatResponse);
        }

        AssistantMessage assistantMessage = toolCallGeneration.getOutput();

        List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

        if (toolCalls.size() < 2) {
            return executeDelegateToolCalls(prompt, List.of(), chatResponse);
        }

        List<Message> previousMessages = null;
        boolean returnDirect = true;
        List<ToolResponseMessage.ToolResponse> toolResponses = new ArrayList<>();
        Map<String, Object> toolResponseMetadata = Map.of();

        boolean deferred = false;
        boolean subflowBatchOpened = false;

        for (AssistantMessage.ToolCall toolCall : toolCalls) {
            ActionContext.Suspend suspend = actionContext.getSuspend();

            boolean subflowBatchOpen = ToolSuspension.isSubflowBatch(suspend);

            if (deferred || (suspend != null && !subflowBatchOpen)) {
                toolResponses.add(
                    new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), NOT_EXECUTED_TOOL_RESULT));

                continue;
            }

            subflowBatchOpened = subflowBatchOpened || subflowBatchOpen;

            AssistantMessage singleToolCallAssistantMessage = assistantMessage.mutate()
                .toolCalls(List.of(toolCall))
                .build();

            ToolExecutionResult toolExecutionResult;

            try {
                toolExecutionResult = executeDelegateToolCalls(
                    prompt, toolResponses,
                    new ChatResponse(
                        List.of(new Generation(singleToolCallAssistantMessage, toolCallGeneration.getMetadata())),
                        chatResponse.getMetadata()));
            } catch (ToolCallLimitExceededException exception) {
                if (suspend == null) {
                    throw exception;
                }

                toolResponses.add(
                    new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), NOT_EXECUTED_TOOL_RESULT));

                continue;
            }

            List<Message> conversation = toolExecutionResult.conversationHistory();

            if (previousMessages == null) {
                previousMessages = conversation.subList(0, conversation.size() - 2);
            }

            if (conversation.getLast() instanceof ToolResponseMessage toolResponseMessage) {
                for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                    toolResponses.add(
                        subflowBatchOpen && ToolSuspension.isDeferredToolResult(toolResponse.responseData())
                            ? new ToolResponseMessage.ToolResponse(
                                toolResponse.id(), toolResponse.name(), NOT_EXECUTED_TOOL_RESULT)
                            : toolResponse);
                }

                toolResponseMetadata = toolResponseMessage.getMetadata();
            }

            deferred = !subflowBatchOpen && actionContext.isSuspendDeferred() && hasDeferredToolResponse(conversation);
            returnDirect = returnDirect && toolExecutionResult.returnDirect();
        }

        if (subflowBatchOpened && !ToolSuspension.isSubflowBatch(actionContext.getSuspend())) {
            throw new IllegalStateException(
                "A tool replaced the open batch of sub-workflow calls with another suspension in the same turn, " +
                    "which is not supported.");
        }

        List<Message> conversation = new ArrayList<>(previousMessages == null ? List.of() : previousMessages);

        conversation.add(assistantMessage);
        conversation.add(
            ToolResponseMessage.builder()
                .responses(toolResponses)
                .metadata(toolResponseMetadata)
                .build());

        return ToolExecutionResult.builder()
            .conversationHistory(conversation)
            .returnDirect(returnDirect)
            .build();
    }

    private ToolExecutionResult executeDelegateToolCalls(
        Prompt prompt, List<ToolResponseMessage.ToolResponse> roundToolResponses, ChatResponse chatResponse) {

        throwIfInterrupted();

        List<Message> instructions = prompt.getInstructions();

        List<Message> countedInstructions = getCountedInstructions(instructions, roundToolResponses);

        if (countedInstructions.equals(instructions)) {
            ToolExecutionResult toolExecutionResult = delegate.executeToolCalls(prompt, chatResponse);

            throwIfInterrupted();

            return toolExecutionResult;
        }

        ToolExecutionResult toolExecutionResult = delegate.executeToolCalls(
            new Prompt(countedInstructions, prompt.getOptions()), chatResponse);

        throwIfInterrupted();

        List<Message> countedConversation = toolExecutionResult.conversationHistory();

        List<Message> conversation = new ArrayList<>(instructions);

        conversation.addAll(
            countedConversation.subList(countedInstructions.size(), countedConversation.size()));

        return ToolExecutionResult.builder()
            .conversationHistory(conversation)
            .returnDirect(toolExecutionResult.returnDirect())
            .build();
    }

    private static List<Message> getCountedInstructions(
        List<Message> instructions, List<ToolResponseMessage.ToolResponse> roundToolResponses) {

        List<Message> countedInstructions = new ArrayList<>();

        for (Message instruction : instructions) {
            if (instruction instanceof ToolResponseMessage toolResponseMessage) {
                List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

                List<ToolResponseMessage.ToolResponse> executedToolResponses = getExecutedToolResponses(toolResponses);

                if (executedToolResponses.size() < toolResponses.size()) {
                    countedInstructions.add(
                        ToolResponseMessage.builder()
                            .responses(executedToolResponses)
                            .metadata(toolResponseMessage.getMetadata())
                            .build());

                    continue;
                }
            }

            countedInstructions.add(instruction);
        }

        List<ToolResponseMessage.ToolResponse> executedRoundToolResponses = getExecutedToolResponses(
            roundToolResponses);

        if (!executedRoundToolResponses.isEmpty()) {
            countedInstructions.add(
                ToolResponseMessage.builder()
                    .responses(executedRoundToolResponses)
                    .build());
        }

        return countedInstructions;
    }

    private static List<ToolResponseMessage.ToolResponse> getExecutedToolResponses(
        List<ToolResponseMessage.ToolResponse> toolResponses) {

        return toolResponses.stream()
            .filter(toolResponse -> !NOT_EXECUTED_TOOL_RESULT.equals(toolResponse.responseData()) &&
                !DeferredToolCallReplay.DEFERRED_TOOL_RESULT.equals(toolResponse.responseData()))
            .toList();
    }

    private static void throwIfInterrupted() {
        Thread thread = Thread.currentThread();

        if (thread.isInterrupted()) {
            throw new CancellationException("The agent was stopped while it was calling tools.");
        }
    }

    private static ChatResponse withUniqueToolCallIds(ChatResponse chatResponse) {
        Set<String> toolCallIds = new HashSet<>();
        List<Generation> generations = new ArrayList<>();
        boolean changed = false;

        for (Generation generation : chatResponse.getResults()) {
            AssistantMessage assistantMessage = generation.getOutput();

            List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

            List<AssistantMessage.ToolCall> uniqueToolCalls = new ArrayList<>();

            for (AssistantMessage.ToolCall toolCall : toolCalls) {
                uniqueToolCalls.add(withUniqueId(toolCall, toolCallIds));
            }

            if (uniqueToolCalls.equals(toolCalls)) {
                generations.add(generation);

                continue;
            }

            changed = true;

            AssistantMessage uniqueAssistantMessage = assistantMessage.mutate()
                .toolCalls(uniqueToolCalls)
                .build();

            generations.add(new Generation(uniqueAssistantMessage, generation.getMetadata()));
        }

        return changed ? new ChatResponse(generations, chatResponse.getMetadata()) : chatResponse;
    }

    private static AssistantMessage.ToolCall withUniqueId(
        AssistantMessage.ToolCall toolCall, Set<String> toolCallIds) {

        String toolCallId = toolCall.id();

        if (!StringUtils.isBlank(toolCallId) && toolCallIds.add(toolCallId)) {
            return toolCall;
        }

        String uniqueToolCallId = GENERATED_TOOL_CALL_ID_PREFIX + UUID.randomUUID();

        toolCallIds.add(uniqueToolCallId);

        return new AssistantMessage.ToolCall(
            uniqueToolCallId, toolCall.type(), toolCall.name(), toolCall.arguments());
    }

    private static List<Message> withEmptiedLastToolResponse(List<Message> conversation) {
        if (conversation.isEmpty() || !(conversation.getLast() instanceof ToolResponseMessage toolResponseMessage)) {
            return conversation;
        }

        List<Message> messages = new ArrayList<>(conversation.subList(0, conversation.size() - 1));

        messages.add(
            ToolResponseMessage.builder()
                .responses(List.of())
                .metadata(toolResponseMessage.getMetadata())
                .build());

        return messages;
    }

    private static String findSuspendedToolCallId(List<Message> conversation, String suspendedToolResult) {
        String suspendedToolCallId = null;
        List<String> otherToolResponses = new ArrayList<>();

        for (Message message : conversation) {
            if (!(message instanceof ToolResponseMessage toolResponseMessage)) {
                continue;
            }

            for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                if (!ToolSuspension.isSuspendedToolResult(toolResponse.responseData(), suspendedToolResult)) {
                    otherToolResponses.add(
                        toolResponse.name() + " (id '" + toolResponse.id() + "'): " +
                            abbreviate(toolResponse.responseData()));

                    continue;
                }

                if (suspendedToolCallId != null) {
                    throw new IllegalStateException(
                        "More than one suspended tool response found in the conversation for one suspended tool " +
                            "result, which is not supported.");
                }

                suspendedToolCallId = toolResponse.id();
            }
        }

        if (suspendedToolCallId == null) {
            throw new IllegalStateException(
                "A tool suspended the agent but no tool response carried the suspended tool result; the tool most " +
                    "likely failed after it suspended. Other tool responses: " + otherToolResponses);
        }

        return suspendedToolCallId;
    }

    private static List<String> describeToolResponses(List<Message> conversation) {
        List<String> toolResponseDescriptions = new ArrayList<>();

        for (Message message : conversation) {
            if (!(message instanceof ToolResponseMessage toolResponseMessage)) {
                continue;
            }

            for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                toolResponseDescriptions.add(
                    toolResponse.name() + " (id '" + toolResponse.id() + "'): " +
                        abbreviate(toolResponse.responseData()));
            }
        }

        return toolResponseDescriptions;
    }

    private static String abbreviate(@Nullable String text) {
        if (text == null) {
            return "null";
        }

        return text.length() > 200 ? text.substring(0, 200) + "..." : text;
    }
}
