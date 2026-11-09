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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.assetfile.tool.AssetFileSubAgentType;
import com.bytechef.ee.automation.assetfile.tool.image.GenerateImageToolCallback.ImageGenerationMeter;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageMeter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ImageGeneratorAgentToolContributorConfigurationTest {

    private final ImageGeneratorAgentToolContributorConfiguration configuration =
        new ImageGeneratorAgentToolContributorConfiguration();

    @Test
    void testContributesTheImageGeneratorToTheAiHubBuildAgentOnly() {
        AgentToolChatClientFactory chatClientFactory = newChatClientFactory(
            new ClassPathResource("prompt_image_generator.txt"));

        AgentToolDefinition definition = newDefinition(chatClientFactory);

        assertThat(definition.name()).isEqualTo("image_generator");
        assertThat(definition.agentType()).isEqualTo(AssetFileSubAgentType.IMAGE_GENERATOR);
        assertThat(definition.scopes()).isEqualTo(Set.of(AgentToolScope.AI_HUB));
        assertThat(definition.askCapable()).isFalse();
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isSameAs(chatClientFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(definition.create(chatClientFactory)
            .getToolDefinition()
            .name()).isEqualTo("image_generator");
    }

    @Test
    void testChatClientFactoryFailsOnAMissingPrompt() {
        assertThatThrownBy(() -> newChatClientFactory(new ClassPathResource("missing_prompt_image_generator.txt")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("image generator prompt");
    }

    @Test
    void testImageGenerationMeterIsAbsentWithoutAToolUsageMeter() {
        assertThat(ImageGeneratorAgentToolContributorConfiguration.imageGenerationMeter(null)).isNull();
    }

    @Test
    void testImageGenerationMeterRecordsAnOpenAiImageUsage() {
        ToolUsageMeter toolUsageMeter = mock(ToolUsageMeter.class);
        ToolContext toolContext = new ToolContext(Map.of("key", "value"));

        ImageGenerationMeter imageGenerationMeter = ImageGeneratorAgentToolContributorConfiguration
            .imageGenerationMeter(toolUsageMeter);

        assertThat(imageGenerationMeter).isNotNull();

        imageGenerationMeter.record(toolContext, "1024x1792", 5L);

        verify(toolUsageMeter).record(toolContext, "openai_image", 5L, Map.of("size", "1024x1792"));
    }

    @SuppressWarnings("unchecked")
    private AgentToolChatClientFactory newChatClientFactory(Resource promptResource) {
        return configuration.imageGeneratorSubAgentChatClientFactory(
            mock(ChatModel.class), new ApplicationProperties(), mock(AssetFileFacade.class),
            mock(ObjectProvider.class), mock(ObjectProvider.class), promptResource);
    }

    @SuppressWarnings("unchecked")
    private AgentToolDefinition newDefinition(AgentToolChatClientFactory chatClientFactory) {
        ObjectProvider<AgentToolChatClientFactory> chatClientFactoryProvider = mock(ObjectProvider.class);

        when(chatClientFactoryProvider.getIfAvailable()).thenReturn(chatClientFactory);

        List<AgentToolDefinition> definitions = configuration.imageGeneratorAgentToolContributor(
            chatClientFactoryProvider, mock(ObjectProvider.class))
            .getAgentToolDefinitions();

        assertThat(definitions).hasSize(1);

        return definitions.getFirst();
    }
}
