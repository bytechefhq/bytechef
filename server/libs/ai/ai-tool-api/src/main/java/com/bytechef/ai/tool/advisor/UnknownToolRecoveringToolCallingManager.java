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

import com.bytechef.platform.ai.guardrails.RunGuardrails;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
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
 * @author Ivica Cardic
 */
public final class UnknownToolRecoveringToolCallingManager implements ToolCallingManager {

    public static final int MAX_UNKNOWN_TOOL_ROUNDS = 5;

    private static final String UNKNOWN_TOOL_ERROR = "Error: No ToolCallback found for tool name: ";

    private static final Logger log = LoggerFactory.getLogger(UnknownToolRecoveringToolCallingManager.class);

    private final ToolCallingManager delegate;
    private final boolean serverToolsOnly;

    public UnknownToolRecoveringToolCallingManager(ToolCallingManager delegate) {
        this(delegate, false);
    }

    UnknownToolRecoveringToolCallingManager(ToolCallingManager delegate, boolean serverToolsOnly) {
        this.delegate = delegate;
        this.serverToolsOnly = serverToolsOnly;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        AssistantMessage assistantMessage = findToolCallMessage(chatResponse);

        if (assistantMessage == null) {
            return delegate.executeToolCalls(guardToolCallbacks(prompt), chatResponse);
        }

        Set<String> promptToolNames = getPromptToolNames(prompt);
        List<String> unknownToolNames = new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
            String toolName = toolCall.name();

            if (!promptToolNames.contains(toolName)) {
                unknownToolNames.add(toolName);
            }
        }

        if (unknownToolNames.isEmpty()) {
            return delegate.executeToolCalls(guardToolCallbacks(prompt), chatResponse);
        }

        List<Message> instructions = prompt.getInstructions();

        if (countUnknownToolRounds(instructions) >= MAX_UNKNOWN_TOOL_ROUNDS) {
            throw unknownToolLimitException(instructions, assistantMessage, unknownToolNames);
        }

        log.warn(
            "Answering a tool call round with errors instead of running it, because it names unknown tools {}",
            unknownToolNames);

        return buildUnknownToolResult(prompt, assistantMessage, unknownToolNames);
    }

    private ToolExecutionResult buildUnknownToolResult(
        Prompt prompt, AssistantMessage assistantMessage, List<String> unknownToolNames) {

        List<ToolResponseMessage.ToolResponse> toolResponses = new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
            String toolName = toolCall.name();

            String responseData = unknownToolNames.contains(toolName)
                ? UNKNOWN_TOOL_ERROR + toolName + ". The tool is not available in this chat. Do not call it again; " +
                    "answer with the tools that are available. If the user asked for a change and this chat is in " +
                    "Ask mode, tell them to switch to Build mode."
                : "Error: " + toolName + " was not run because another call in the same batch named a tool that " +
                    "is not available (" + String.join(", ", unknownToolNames) + "). Call " + toolName +
                    " again if you still need it.";

            toolResponses.add(new ToolResponseMessage.ToolResponse(toolCall.id(), toolName, responseData));
        }

        List<Message> conversationHistory = new ArrayList<>(prompt.getInstructions());

        conversationHistory.add(assistantMessage);
        conversationHistory.add(
            ToolResponseMessage.builder()
                .responses(toolResponses)
                .build());

        return ToolExecutionResult.builder()
            .conversationHistory(conversationHistory)
            .build();
    }

    private Prompt guardToolCallbacks(Prompt prompt) {
        return serverToolsOnly
            ? RunGuardrails.guardServerToolCallbacks(prompt) : RunGuardrails.guardToolCallbacks(prompt);
    }

    private static int countUnknownToolRounds(List<Message> instructions) {
        int roundCount = 0;

        for (int index = instructions.size() - 1; index >= 0; index--) {
            Message message = instructions.get(index);

            if (message instanceof UserMessage) {
                break;
            }

            if (message instanceof ToolResponseMessage toolResponseMessage && isUnknownToolRound(toolResponseMessage)) {
                roundCount++;
            }
        }

        return roundCount;
    }

    private static boolean isUnknownToolRound(ToolResponseMessage toolResponseMessage) {
        for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
            String responseData = toolResponse.responseData();

            if (responseData != null && responseData.startsWith(UNKNOWN_TOOL_ERROR)) {
                return true;
            }
        }

        return false;
    }

    private static Set<String> getPromptToolNames(Prompt prompt) {
        Set<String> toolNames = new HashSet<>();

        if (!(prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions)) {
            return toolNames;
        }

        List<ToolCallback> toolCallbacks = toolCallingChatOptions.getToolCallbacks();

        if (toolCallbacks == null) {
            return toolNames;
        }

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolNames.add(toolDefinition.name());
        }

        return toolNames;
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

    private static ToolCallLimitExceededException unknownToolLimitException(
        List<Message> instructions, AssistantMessage assistantMessage, List<String> unknownToolNames) {

        String message = ("The model kept calling tools that are not available in this chat (%s), so this turn was " +
            "stopped. A model with stronger tool support may complete the request.")
                .formatted(String.join(", ", unknownToolNames));

        List<ToolResponseMessage.ToolResponse> toolResponses = new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
            toolResponses.add(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), message));
        }

        List<Message> conversationHistory = new ArrayList<>(instructions);

        conversationHistory.add(assistantMessage);
        conversationHistory.add(
            ToolResponseMessage.builder()
                .responses(toolResponses)
                .build());

        ToolExecutionResult partialToolExecutionResult = ToolExecutionResult.builder()
            .conversationHistory(conversationHistory)
            .build();

        return new ToolCallLimitExceededException(
            unknownToolNames.getFirst(), MAX_UNKNOWN_TOOL_ROUNDS, partialToolExecutionResult);
    }
}
