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

package com.bytechef.automation.ai.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.io.ClassPathResource;

/**
 * @author Ivica Cardic
 */
final class McpServerSubAgentConfigurationTest {

    private final McpServerSubAgentConfiguration configuration = newConfiguration();

    @Test
    void testMcpServerBuildSubAgentChatClientIsBuilt() {
        assertThatNoException().isThrownBy(
            () -> configuration.mcpServerBuildSubAgentChatClient(
                mock(ChatModel.class), mock(McpProjectWorkflowFacade.class), mock(WorkspaceMcpServerFacade.class)));
    }

    @Test
    void testFactoryReturnsFixedClientWhenNoCandidateChatModel() {
        ChatClient fixedChatClient = mock(ChatClient.class);

        AgentToolChatClientFactory factory = configuration.mcpServerBuildSubAgentChatClientFactory(
            fixedChatClient, mock(McpProjectWorkflowFacade.class), mock(WorkspaceMcpServerFacade.class));

        assertThat(factory.get(null)).isSameAs(fixedChatClient);
    }

    @Test
    void testFactoryBuildsClientOnCandidateChatModel() {
        ChatClient fixedChatClient = mock(ChatClient.class);
        ChatModel candidateChatModel = mock(ChatModel.class);

        when(candidateChatModel.getOptions()).thenReturn(ChatOptions.builder()
            .build());
        when(candidateChatModel.call(any(Prompt.class)))
            .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("configured")))));

        AgentToolChatClientFactory factory = configuration.mcpServerBuildSubAgentChatClientFactory(
            fixedChatClient, mock(McpProjectWorkflowFacade.class), mock(WorkspaceMcpServerFacade.class));

        ChatClient chatClient = factory.get(candidateChatModel);

        assertThat(chatClient).isNotSameAs(fixedChatClient);

        String content = chatClient.prompt("configure the server")
            .call()
            .content();

        assertThat(content).isEqualTo("configured");

        verify(candidateChatModel).call(any(Prompt.class));
    }

    @Test
    void testConfigureMcpServerToolCallbackDescriptionMentionsFromAi() {
        ToolCallback toolCallback = new ConfigureMcpServerToolCallback(chatModel -> mock(ChatClient.class), null);

        String description = toolCallback.getToolDefinition()
            .description();

        assertThat(description).contains("fromAi");
        assertThat(description.toLowerCase()).contains("mcp server");
    }

    private static McpServerSubAgentConfiguration newConfiguration() {
        McpServerSubAgentConfiguration configuration = new McpServerSubAgentConfiguration();

        setResourceField(configuration, "promptResource", "prompt_mcp_agent.txt");

        return configuration;
    }

    private static void setResourceField(
        McpServerSubAgentConfiguration configuration, String fieldName, String classpathResource) {

        try {
            Field field = McpServerSubAgentConfiguration.class.getDeclaredField(fieldName);

            field.setAccessible(true);
            field.set(configuration, new ClassPathResource(classpathResource));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
