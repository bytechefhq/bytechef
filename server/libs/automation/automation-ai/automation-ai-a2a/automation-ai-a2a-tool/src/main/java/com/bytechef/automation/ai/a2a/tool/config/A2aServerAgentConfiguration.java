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

package com.bytechef.automation.ai.a2a.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.automation.ai.a2a.tool.A2aServerAgentType;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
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
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCopilot
public class A2aServerAgentConfiguration {

    private final State state = new State();

    @Bean
    SliceSpringAIAgent a2aServerAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ObjectProvider<A2aServerToolCallbacksFactory> a2aServerToolCallbacksFactoryProvider,
        @Value("classpath:prompt_a2a_server_ask.txt") Resource promptA2aServerAskResource,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(A2aServerAgentType.A2A_SERVER_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptA2aServerAskResource))
            .state(state)
            .toolCallbacks(
                a2aServerAskToolCallbacks(
                    securityContextRehydrator, a2aServerToolCallbacksFactoryProvider.getIfAvailable()))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    SliceSpringAIAgent a2aServerBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ObjectProvider<A2aServerToolCallbacksFactory> a2aServerToolCallbacksFactoryProvider,
        @Value("classpath:prompt_a2a_server_build.txt") Resource promptA2aServerBuildResource,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver)
        throws AGUIException {

        return SliceSpringAIAgent.builder()
            .agentId(A2aServerAgentType.A2A_SERVER_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptA2aServerBuildResource))
            .state(state)
            .toolCallbacks(
                a2aServerBuildToolCallbacks(
                    securityContextRehydrator, a2aServerToolCallbacksFactoryProvider.getIfAvailable()))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    List<ToolCallback> a2aServerAskToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        @Nullable A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory) {

        if (a2aServerToolCallbacksFactory == null) {
            return List.of();
        }

        return wrapToolCallbacks(securityContextRehydrator, a2aServerToolCallbacksFactory.readToolCallbacks());
    }

    List<ToolCallback> a2aServerBuildToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator,
        @Nullable A2aServerToolCallbacksFactory a2aServerToolCallbacksFactory) {

        if (a2aServerToolCallbacksFactory == null) {
            return List.of();
        }

        return wrapToolCallbacks(securityContextRehydrator, a2aServerToolCallbacksFactory.writeToolCallbacks());
    }

    private List<ToolCallback> wrapToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator, List<ToolCallback> toolCallbacks) {

        List<ToolCallback> wrappedToolCallbacks = new ArrayList<>(toolCallbacks.size());

        for (ToolCallback toolCallback : toolCallbacks) {
            wrappedToolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return wrappedToolCallbacks;
    }

    private String getSystemPrompt(Resource systemPromptResource) {
        try (InputStream inputStream = systemPromptResource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read system prompt resource: " + systemPromptResource.getDescription(), exception);
        }
    }
}
