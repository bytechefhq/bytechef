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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
final class McpServerAgentToolContributorConfigurationTest {

    private final McpServerAgentToolContributorConfiguration configuration =
        new McpServerAgentToolContributorConfiguration();

    @Test
    void testContributesOneDefinitionWithExpectedName() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        assertThat(definitions).hasSize(1);

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.name()).isEqualTo("configureMcpServer");
    }

    @Test
    void testChatClientFactoryIsPresentForBuild() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testChatClientFactoryIsNullForBuildWhenProviderHasNoBean() {
        AgentToolContributor contributor = configuration.mcpServerAgentToolContributor(
            emptyProvider(), mock(SubAgentChatModelResolver.class));

        List<AgentToolDefinition> definitions = contributor.getAgentToolDefinitions();

        AgentToolDefinition definition = definitions.get(0);

        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isNull();
    }

    @Test
    void testCreateBuildsConfigureMcpServerToolCallbackWithTheExpectedName() {
        List<AgentToolDefinition> definitions = definitionsWithProviderPresent();

        AgentToolDefinition definition = definitions.get(0);

        ToolCallback toolCallback = definition.create(chatModel -> mock(ChatClient.class));

        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("configureMcpServer");
    }

    private List<AgentToolDefinition> definitionsWithProviderPresent() {
        AgentToolContributor contributor = configuration.mcpServerAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)), mock(SubAgentChatModelResolver.class));

        return contributor.getAgentToolDefinitions();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
