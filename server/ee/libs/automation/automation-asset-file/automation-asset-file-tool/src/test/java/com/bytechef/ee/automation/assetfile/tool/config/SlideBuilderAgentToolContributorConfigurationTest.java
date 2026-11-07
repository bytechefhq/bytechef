/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.ee.automation.assetfile.tool.AssetFileSubAgentType;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageMeter;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SlideBuilderAgentToolContributorConfigurationTest {

    private final SlideBuilderAgentToolContributorConfiguration configuration =
        new SlideBuilderAgentToolContributorConfiguration();

    @Test
    void testContributesTheSlideBuilderToTheAiHubBuildAgentOnly() {
        AgentToolChatClientFactory chatClientFactory = newChatClientFactory(
            new ClassPathResource("prompt_slide_builder.txt"));

        AgentToolDefinition definition = newDefinition(chatClientFactory);

        assertThat(definition.name()).isEqualTo("slide_builder");
        assertThat(definition.agentType()).isEqualTo(AssetFileSubAgentType.SLIDE_BUILDER);
        assertThat(definition.scopes()).isEqualTo(Set.of(AgentToolScope.AI_HUB));
        assertThat(definition.askCapable()).isFalse();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isSameAs(chatClientFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.create(chatClientFactory)
            .getToolDefinition()
            .name()).isEqualTo("slide_builder");
    }

    @Test
    void testChatClientFactoryFailsOnAMissingPrompt() {
        assertThatThrownBy(() -> newChatClientFactory(new ClassPathResource("missing_prompt_slide_builder.txt")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("slide builder prompt");
    }

    @Test
    void testMeterLeavesCreateSlideDeckUnmeteredWithoutAToolUsageMeter() {
        ToolCallback createSlideDeckToolCallback = mock(ToolCallback.class);

        assertThat(SlideBuilderAgentToolContributorConfiguration.meter(createSlideDeckToolCallback, null))
            .isSameAs(createSlideDeckToolCallback);
    }

    @Test
    void testMeterMetersCreateSlideDeckAsPptxGenerateByTitle() {
        ToolCallback createSlideDeckToolCallback = mock(ToolCallback.class);
        ToolCallback meteredToolCallback = mock(ToolCallback.class);
        ToolUsageMeter toolUsageMeter = mock(ToolUsageMeter.class);

        when(toolUsageMeter.meter(createSlideDeckToolCallback, "pptx_generate", "title"))
            .thenReturn(meteredToolCallback);

        assertThat(SlideBuilderAgentToolContributorConfiguration.meter(createSlideDeckToolCallback, toolUsageMeter))
            .isSameAs(meteredToolCallback);
    }

    @SuppressWarnings("unchecked")
    private AgentToolChatClientFactory newChatClientFactory(Resource promptResource) {
        return configuration.slideBuilderSubAgentChatClientFactory(
            mock(ChatModel.class), mock(AssetFileFacade.class), mock(ObjectProvider.class), mock(ObjectProvider.class),
            promptResource);
    }

    @SuppressWarnings("unchecked")
    private AgentToolDefinition newDefinition(AgentToolChatClientFactory chatClientFactory) {
        ObjectProvider<AgentToolChatClientFactory> chatClientFactoryProvider = mock(ObjectProvider.class);

        when(chatClientFactoryProvider.getIfAvailable()).thenReturn(chatClientFactory);

        List<AgentToolDefinition> definitions = configuration.slideBuilderAgentToolContributor(
            chatClientFactoryProvider, mock(ObjectProvider.class))
            .getAgentToolDefinitions();

        assertThat(definitions).hasSize(1);

        return definitions.getFirst();
    }
}
