/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.tool.config;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.automation.assetfile.tool.AssetFileSubAgentType;
import com.bytechef.ee.automation.assetfile.tool.image.GenerateImageToolCallback;
import com.bytechef.ee.automation.assetfile.tool.image.GenerateImageToolCallback.ImageGenerationMeter;
import com.bytechef.ee.automation.assetfile.tool.image.ImageGeneratorToolCallback;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageMeter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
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
@ConditionalOnAiHub
public class ImageGeneratorAgentToolContributorConfiguration {

    static final String METERED_TOOL_NAME = "openai_image";

    @Bean
    AgentToolChatClientFactory imageGeneratorSubAgentChatClientFactory(
        ChatModel chatModel, ApplicationProperties applicationProperties, AssetFileFacade assetFileFacade,
        ObjectProvider<ToolArtifactRecorder> toolArtifactRecorderProvider,
        ObjectProvider<ToolUsageMeter> toolUsageMeterProvider,
        @Value("classpath:prompt_image_generator.txt") Resource promptImageGeneratorResource) {

        String systemPrompt = readPrompt(promptImageGeneratorResource);
        List<ToolCallback> toolCallbacks = List.of(
            GenerateImageToolCallback.of(
                applicationProperties, assetFileFacade, toolArtifactRecorderProvider.getIfAvailable(),
                imageGenerationMeter(toolUsageMeterProvider.getIfAvailable())));

        return candidateChatModel -> ToolCallBudget
            .chatClientBuilder(candidateChatModel == null ? chatModel : candidateChatModel)
            .defaultSystem(systemPrompt)
            .defaultToolCallbacks(toolCallbacks)
            .build();
    }

    @Bean
    AgentToolContributor imageGeneratorAgentToolContributor(
        @Qualifier("imageGeneratorSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> imageGeneratorFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                ImageGeneratorToolCallback.TOOL_NAME, AssetFileSubAgentType.IMAGE_GENERATOR,
                Set.of(AgentToolScope.AI_HUB),
                variant -> variant == AgentToolVariant.BUILD ? imageGeneratorFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new ImageGeneratorToolCallback(chatClientFactory, chatModelResolver), false));

        return () -> definitions;
    }

    static @Nullable ImageGenerationMeter imageGenerationMeter(@Nullable ToolUsageMeter toolUsageMeter) {
        if (toolUsageMeter == null) {
            return null;
        }

        return (toolContext, size, durationMs) -> toolUsageMeter.record(
            toolContext, METERED_TOOL_NAME, durationMs, Map.of("size", size));
    }

    private static String readPrompt(Resource resource) {
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read image generator prompt resource: " + resource.getDescription(), exception);
        }
    }
}
