/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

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
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class UnknownToolRecoveringToolCallingManager implements ToolCallingManager {

    private static final Logger log = LoggerFactory.getLogger(UnknownToolRecoveringToolCallingManager.class);

    private final ToolCallingManager delegate;

    public UnknownToolRecoveringToolCallingManager(ToolCallingManager delegate) {
        this.delegate = delegate;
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

        Set<String> promptToolNames = getPromptToolNames(prompt);
        List<String> unknownToolNames = new ArrayList<>();

        for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
            String toolName = toolCall.name();

            if (!promptToolNames.contains(toolName)) {
                unknownToolNames.add(toolName);
            }
        }

        if (unknownToolNames.isEmpty()) {
            return delegate.executeToolCalls(prompt, chatResponse);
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
                ? "Error: No ToolCallback found for tool name: " + toolName + ". The tool is not available in " +
                    "this deployment. Do not call it again; answer with the tools that are available."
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
}
