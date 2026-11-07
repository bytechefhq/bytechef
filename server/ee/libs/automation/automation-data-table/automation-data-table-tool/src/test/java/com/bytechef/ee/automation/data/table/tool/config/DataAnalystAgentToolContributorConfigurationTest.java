/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.data.table.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.ee.automation.data.table.tool.DataTableSubAgentType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class DataAnalystAgentToolContributorConfigurationTest {

    private final DataAnalystAgentToolContributorConfiguration configuration =
        new DataAnalystAgentToolContributorConfiguration();

    @Test
    void testContributesTheDataAnalystToTheAiHubBuildAgentOnly() {
        AgentToolChatClientFactory chatClientFactory = newChatClientFactory();

        AgentToolDefinition definition = newDefinition(chatClientFactory);

        assertThat(definition.name()).isEqualTo("data_analyst");
        assertThat(definition.agentType()).isEqualTo(DataTableSubAgentType.DATA_ANALYST);
        assertThat(definition.scopes()).isEqualTo(Set.of(AgentToolScope.AI_HUB));
        assertThat(definition.askCapable()).isFalse();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isSameAs(chatClientFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.create(chatClientFactory)
            .getToolDefinition()
            .name()).isEqualTo("data_analyst");
    }

    @Test
    void testChatClientFactoryFailsOnAMissingPrompt() {
        assertThatThrownBy(
            () -> configuration.dataAnalystSubAgentChatClientFactory(
                mock(ChatModel.class), new DataTableToolCallbacksFactory(mock(WorkspaceDataTableFacade.class)),
                new ClassPathResource("missing_prompt_data_analyst.txt")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("data analyst prompt");
    }

    private AgentToolChatClientFactory newChatClientFactory() {
        return configuration.dataAnalystSubAgentChatClientFactory(
            mock(ChatModel.class), new DataTableToolCallbacksFactory(mock(WorkspaceDataTableFacade.class)),
            new ClassPathResource("prompt_data_analyst.txt"));
    }

    @SuppressWarnings("unchecked")
    private AgentToolDefinition newDefinition(AgentToolChatClientFactory chatClientFactory) {
        ObjectProvider<AgentToolChatClientFactory> chatClientFactoryProvider = mock(ObjectProvider.class);

        when(chatClientFactoryProvider.getIfAvailable()).thenReturn(chatClientFactory);

        List<AgentToolDefinition> definitions = configuration.dataAnalystAgentToolContributor(
            chatClientFactoryProvider, mock(ObjectProvider.class), mock(AssetFileFacade.class),
            (ObjectProvider<ToolArtifactRecorder>) mock(ObjectProvider.class))
            .getAgentToolDefinitions();

        assertThat(definitions).hasSize(1);

        return definitions.getFirst();
    }
}
