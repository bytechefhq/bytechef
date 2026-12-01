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

package com.bytechef.automation.ai.agent.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.agent.AiAgentSpringAIAgent;
import com.bytechef.ai.copilot.tool.InteractivePickerToolCallbacks;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.ai.agent.tool.AiAgentAgentType;
import com.bytechef.automation.ai.agent.tool.BuildAiAgentToolCallback;
import com.bytechef.automation.ai.agent.tool.aiagent.AiAgentToolCallbacksFactory;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration(after = AiAgentToolCallbacksFactoryConfiguration.class)
@ConditionalOnBean(AiAgentToolCallbacksFactory.class)
@ConditionalOnProperty(prefix = "bytechef.ai.copilot", name = "enabled", havingValue = "true")
public class AiAgentAgentConfiguration {

    private static final String BUILD_AI_AGENT_SUB_AGENT_ADDENDUM = """

        You are running as the buildAiAgent sub-agent, called by another assistant or an MCP client rather
        than from the agent page: there is no test-chat panel, resource panel or card. The request says
        which project to create a new agent in (pass that projectId to createAiAgent) or which existing
        agent to change. Pick a connection yourself when exactly one fits; when the user must choose, ask
        one short question and stop, and ask it before you create or change anything, because the answer
        comes back as a new call that starts over. Finish with a short summary: the agent's id and projectId, what you
        added, and anything the user still has to set up, such as a connection.
        """;

    private final State state = new State();

    @Bean
    AiAgentSpringAIAgent aiAgentAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        @Value("classpath:prompt_ai_agent_ask.txt") Resource promptAiAgentAskResource,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return AiAgentSpringAIAgent.builder()
            .agentId(AiAgentAgentType.AI_AGENT_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptAiAgentAskResource))
            .state(state)
            .toolCallbacks(
                wrapToolCallbacks(
                    securityContextRehydrator, aiAgentToolCallbacksFactory.readToolCallbacks(),
                    interactivePickerToolCallbacks.read()))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    AiAgentSpringAIAgent aiAgentBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        @Value("classpath:prompt_ai_agent_build.txt") Resource promptAiAgentBuildResource,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider)
        throws AGUIException {

        return AiAgentSpringAIAgent.builder()
            .agentId(AiAgentAgentType.AI_AGENT_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(readPrompt(promptAiAgentBuildResource))
            .state(state)
            .toolCallbacks(
                wrapToolCallbacks(
                    securityContextRehydrator, aiAgentToolCallbacksFactory.writeToolCallbacks(),
                    interactivePickerToolCallbacks.write()))
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    @Bean
    AgentToolChatClientFactory aiAgentBuildSubAgentChatClientFactory(
        ChatModel chatModel, AiAgentToolCallbacksFactory aiAgentToolCallbacksFactory,
        InteractivePickerToolCallbacks interactivePickerToolCallbacks,
        @Value("classpath:prompt_ai_agent_build.txt") Resource promptAiAgentBuildResource) {

        String systemPrompt = readPrompt(promptAiAgentBuildResource) + BUILD_AI_AGENT_SUB_AGENT_ADDENDUM;

        List<ToolCallback> toolCallbacks = new ArrayList<>(aiAgentToolCallbacksFactory.writeToolCallbacks());

        toolCallbacks.add(interactivePickerToolCallbacks.listConnectionsForComponent());

        return candidateChatModel -> ToolCallBudget
            .chatClientBuilder(candidateChatModel == null ? chatModel : candidateChatModel)
            .defaultSystem(systemPrompt)
            .defaultToolCallbacks(toolCallbacks)
            .build();
    }

    @Bean
    AgentToolContributor aiAgentAgentToolContributor(
        @Qualifier("aiAgentBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> aiAgentBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                "buildAiAgent", AiAgentAgentType.BUILD_AI_AGENT, Set.of(AgentToolScope.MANAGEMENT_MCP),
                variant -> variant == AgentToolVariant.BUILD ? aiAgentBuildFactoryProvider.getIfAvailable()
                    : null,
                chatClientFactory -> new BuildAiAgentToolCallback(chatClientFactory, chatModelResolver))
                    .withInstructions(AiAgentMcpContributorConfiguration::buildAiAgentInstructions));

        return () -> definitions;
    }

    private static List<ToolCallback> wrapToolCallbacks(
        SecurityContextRehydrator securityContextRehydrator, List<ToolCallback> aiAgentToolCallbacks,
        List<ToolCallback> pickerToolCallbacks) {

        List<ToolCallback> wrappedToolCallbacks = new ArrayList<>(
            aiAgentToolCallbacks.size() + pickerToolCallbacks.size());

        for (ToolCallback toolCallback : aiAgentToolCallbacks) {
            wrappedToolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        for (ToolCallback toolCallback : pickerToolCallbacks) {
            wrappedToolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
        }

        return wrappedToolCallbacks;
    }

    private static String readPrompt(Resource resource) {
        try {
            InputStream inputStream = resource.getInputStream();

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read AI Agent prompt resource: " + resource.getDescription(), exception);
        }
    }
}
