/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerAgentType;
import com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnCopilot
public class EmbeddedMcpServerAgentConfiguration {

    private final State state = new State();

    @Bean
    SliceSpringAIAgent embeddedMcpServerAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> embeddedMcpServerToolCallbacksFactoryProvider,
        @Value("classpath:prompt_mcp_server_embedded_ask.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(EmbeddedMcpServerAgentType.MCP_SERVER_EMBEDDED_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptResource))
            .state(state)
            .toolCallbacks(
                askToolCallbacks(
                    securityContextRehydrator, embeddedMcpServerToolCallbacksFactoryProvider.getIfAvailable()))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    SliceSpringAIAgent embeddedMcpServerBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ObjectProvider<EmbeddedMcpServerToolCallbacksFactory> embeddedMcpServerToolCallbacksFactoryProvider,
        @Value("classpath:prompt_mcp_server_embedded_build.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(EmbeddedMcpServerAgentType.MCP_SERVER_EMBEDDED_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptResource))
            .state(state)
            .toolCallbacks(
                buildToolCallbacks(
                    securityContextRehydrator, embeddedMcpServerToolCallbacksFactoryProvider.getIfAvailable()))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    List<ToolCallback> askToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        @Nullable EmbeddedMcpServerToolCallbacksFactory embeddedMcpServerToolCallbacksFactory) {

        if (embeddedMcpServerToolCallbacksFactory == null) {
            return List.of();
        }

        return wrapToolCallbacks(securityContextRehydrator, embeddedMcpServerToolCallbacksFactory.readToolCallbacks());
    }

    List<ToolCallback> buildToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        @Nullable EmbeddedMcpServerToolCallbacksFactory embeddedMcpServerToolCallbacksFactory) {

        if (embeddedMcpServerToolCallbacksFactory == null) {
            return List.of();
        }

        return wrapToolCallbacks(
            securityContextRehydrator, embeddedMcpServerToolCallbacksFactory.writeToolCallbacks());
    }

    private static List<ToolCallback> wrapToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator, List<ToolCallback> toolCallbacks) {

        List<ToolCallback> wrappedToolCallbacks = new ArrayList<>(toolCallbacks.size());

        for (ToolCallback toolCallback : toolCallbacks) {
            wrappedToolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return wrappedToolCallbacks;
    }

    private static String readPrompt(Resource resource) {
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read Embedded MCP server prompt resource: " + resource.getDescription(), exception);
        }
    }
}
