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

package com.bytechef.ai.tool.advisor;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ai.advisor.TextGenerationFirstAdvisor;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public final class ToolCallBudget implements ToolCallingManager {

    public static final List<String> AI_AGENT_ELEMENT_TOOL_NAMES = List.of(
        "addAiAgentElement", "updateAiAgentElement", "deleteAiAgentElement");
    public static final List<String> DEFINITION_LOOKUP_TOOL_NAMES = List.of(
        "getClusterElement", "getTaskDefinition", "searchClusterElements");
    public static final int MAX_CALLS_PER_TOOL = 6;
    public static final int MAX_CALLS_PER_AI_AGENT_ELEMENT_TOOL = 16;
    public static final int MAX_CALLS_PER_DEFINITION_LOOKUP_TOOL = 16;
    public static final int MAX_IDENTICAL_CALLS = 2;
    public static final int MAX_TOTAL_TOOL_CALLS = 40;

    private final ToolCallingManager delegate;

    private ToolCallBudget(ToolCallingManager delegate) {
        this.delegate = delegate;
    }

    public static ChatClient.Builder chatClientBuilder(ChatModel chatModel) {
        return ChatClient.builder(
            chatModel, ObservationRegistry.NOOP, null, null,
            ToolCallingAdvisor.builder()
                .toolCallingManager(toolCallingManager(true)))
            .defaultAdvisors(new TextGenerationFirstAdvisor(), new SubAgentToolCallLimitAdvisor());
    }

    public static ToolCallingManager guard(ToolCallingManager delegate) {
        return new ToolCallBudget(delegate);
    }

    public static DefaultToolCallingManager.Builder limit(DefaultToolCallingManager.Builder builder) {
        builder.maxCallsPerTool(MAX_CALLS_PER_TOOL)
            .maxTotalToolCalls(MAX_TOTAL_TOOL_CALLS);

        for (String toolName : AI_AGENT_ELEMENT_TOOL_NAMES) {
            builder.maxCallsPerTool(toolName, MAX_CALLS_PER_AI_AGENT_ELEMENT_TOOL);
        }

        for (String toolName : DEFINITION_LOOKUP_TOOL_NAMES) {
            builder.maxCallsPerTool(toolName, MAX_CALLS_PER_DEFINITION_LOOKUP_TOOL);
        }

        return builder;
    }

    public static ToolCallingManager toolCallingManager() {
        return toolCallingManager(false);
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        AssistantMessage assistantMessage = findToolCallMessage(chatResponse);

        if (assistantMessage == null) {
            return delegate.executeToolCalls(prompt, chatResponse);
        }

        List<Message> instructions = prompt.getInstructions();

        Map<CallKey, Integer> priorCallCounts = countPriorToolCalls(instructions);

        for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
            int priorCallCount = priorCallCounts.getOrDefault(callKey(toolCall), 0);

            if (priorCallCount >= MAX_IDENTICAL_CALLS) {
                throw repeatedCallException(instructions, assistantMessage, toolCall);
            }
        }

        return delegate.executeToolCalls(prompt, chatResponse);
    }

    private static ToolCallingManager toolCallingManager(boolean serverToolsOnly) {
        DefaultToolCallingManager.Builder builder = limit(ToolCallingManager.builder());

        return guard(new UnknownToolRecoveringToolCallingManager(builder.build(), serverToolsOnly));
    }

    private static CallKey callKey(AssistantMessage.ToolCall toolCall) {
        return new CallKey(toolCall.name(), parseArguments(toolCall.arguments()));
    }

    private static Object parseArguments(@Nullable String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return JsonUtils.createObjectNode();
        }

        try {
            return JsonUtils.readTree(arguments);
        } catch (JacksonException exception) {
            return arguments.strip();
        }
    }

    private static Map<CallKey, Integer> countPriorToolCalls(List<Message> instructions) {
        Map<CallKey, Integer> callCounts = new HashMap<>();

        for (Message message : currentTurnMessages(instructions)) {
            if (message instanceof AssistantMessage assistantMessage) {
                Set<CallKey> callKeys = new HashSet<>();

                for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                    callKeys.add(callKey(toolCall));
                }

                for (CallKey callKey : callKeys) {
                    callCounts.merge(callKey, 1, Integer::sum);
                }
            }
        }

        return callCounts;
    }

    private static List<Message> currentTurnMessages(List<Message> instructions) {
        for (int index = instructions.size() - 1; index >= 0; index--) {
            if (instructions.get(index) instanceof UserMessage) {
                return instructions.subList(index, instructions.size());
            }
        }

        return instructions;
    }

    private static @Nullable AssistantMessage findToolCallMessage(ChatResponse chatResponse) {
        for (Generation generation : chatResponse.getResults()) {
            AssistantMessage output = generation.getOutput();

            List<AssistantMessage.ToolCall> toolCalls = output.getToolCalls();

            if (!toolCalls.isEmpty()) {
                return output;
            }
        }

        return null;
    }

    private static ToolCallLimitExceededException repeatedCallException(
        List<Message> instructions, AssistantMessage assistantMessage, AssistantMessage.ToolCall toolCall) {

        String message = ("The model called the tool '%s' with the same arguments in %d replies without making " +
            "progress, so this turn was stopped. A model with stronger tool support may complete the request.")
                .formatted(toolCall.name(), MAX_IDENTICAL_CALLS + 1);

        List<Message> conversationHistory = new ArrayList<>(instructions);

        conversationHistory.add(assistantMessage);
        conversationHistory.add(
            ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), message)))
                .build());

        ToolExecutionResult partialToolExecutionResult = ToolExecutionResult.builder()
            .conversationHistory(conversationHistory)
            .build();

        return new ToolCallLimitExceededException(toolCall.name(), MAX_IDENTICAL_CALLS, partialToolExecutionResult);
    }

    private record CallKey(String name, Object arguments) {
    }
}
