/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.advisor;

import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubGatedToolFilterAdvisor implements CallAdvisor, StreamAdvisor {

    private final AiHubToolApprovalPolicy aiHubToolApprovalPolicy;

    private AiHubGatedToolFilterAdvisor(AiHubToolApprovalPolicy aiHubToolApprovalPolicy) {
        this.aiHubToolApprovalPolicy = aiHubToolApprovalPolicy;
    }

    public static ChatClient filter(ChatClient chatClient, AiHubToolApprovalPolicy aiHubToolApprovalPolicy) {
        return chatClient.mutate()
            .defaultAdvisors(new AiHubGatedToolFilterAdvisor(aiHubToolApprovalPolicy))
            .build();
    }

    @Override
    public String getName() {
        return "ai-hub-gated-tool-filter";
    }

    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return callAdvisorChain.nextCall(withoutGatedTools(chatClientRequest));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        return streamAdvisorChain.nextStream(withoutGatedTools(chatClientRequest));
    }

    ChatClientRequest withoutGatedTools(ChatClientRequest chatClientRequest) {
        Prompt prompt = chatClientRequest.prompt();

        ChatOptions chatOptions = prompt.getOptions();

        if (!(chatOptions instanceof ToolCallingChatOptions toolCallingChatOptions)) {
            return chatClientRequest;
        }

        List<ToolCallback> toolCallbacks = toolCallingChatOptions.getToolCallbacks();

        if (toolCallbacks == null || toolCallbacks.isEmpty()) {
            return chatClientRequest;
        }

        List<ToolCallback> ungatedToolCallbacks = toolCallbacks.stream()
            .filter(toolCallback -> !aiHubToolApprovalPolicy.isGatedByDefault(
                toolCallback.getToolDefinition()
                    .name()))
            .toList();

        if (ungatedToolCallbacks.size() == toolCallbacks.size()) {
            return chatClientRequest;
        }

        ToolCallingChatOptions filteredChatOptions = toolCallingChatOptions.mutate()
            .toolCallbacks(ungatedToolCallbacks)
            .build();

        Prompt filteredPrompt = prompt.mutate()
            .chatOptions(filteredChatOptions)
            .build();

        return chatClientRequest.mutate()
            .prompt(filteredPrompt)
            .build();
    }
}
