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
import com.bytechef.automation.assetfile.tool.GetAssetFileContentToolCallback;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.automation.assetfile.tool.AssetFileSubAgentType;
import com.bytechef.ee.automation.assetfile.tool.slide.CreateSlideDeckToolCallback;
import com.bytechef.ee.automation.assetfile.tool.slide.SlideBuilderToolCallback;
import com.bytechef.ee.platform.ai.tool.usage.ToolUsageMeter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
public class SlideBuilderAgentToolContributorConfiguration {

    static final String METERED_TOOL_NAME = "pptx_generate";

    @Bean
    AgentToolChatClientFactory slideBuilderSubAgentChatClientFactory(
        ChatModel chatModel, AssetFileFacade assetFileFacade,
        ObjectProvider<ToolArtifactRecorder> toolArtifactRecorderProvider,
        ObjectProvider<ToolUsageMeter> toolUsageMeterProvider,
        @Value("classpath:prompt_slide_builder.txt") Resource promptSlideBuilderResource) {

        String systemPrompt = readPrompt(promptSlideBuilderResource);
        List<ToolCallback> toolCallbacks = List.of(
            meter(
                new CreateSlideDeckToolCallback(assetFileFacade, toolArtifactRecorderProvider.getIfAvailable()),
                toolUsageMeterProvider.getIfAvailable()),
            new GetAssetFileContentToolCallback(assetFileFacade));

        return candidateChatModel -> ToolCallBudget
            .chatClientBuilder(candidateChatModel == null ? chatModel : candidateChatModel)
            .defaultSystem(systemPrompt)
            .defaultToolCallbacks(toolCallbacks)
            .build();
    }

    @Bean
    AgentToolContributor slideBuilderAgentToolContributor(
        @Qualifier("slideBuilderSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> slideBuilderFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                SlideBuilderToolCallback.TOOL_NAME, AssetFileSubAgentType.SLIDE_BUILDER, Set.of(AgentToolScope.AI_HUB),
                variant -> variant == AgentToolVariant.BUILD ? slideBuilderFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new SlideBuilderToolCallback(chatClientFactory, chatModelResolver), false));

        return () -> definitions;
    }

    static ToolCallback meter(ToolCallback createSlideDeckToolCallback, @Nullable ToolUsageMeter toolUsageMeter) {
        if (toolUsageMeter == null) {
            return createSlideDeckToolCallback;
        }

        return toolUsageMeter.meter(createSlideDeckToolCallback, METERED_TOOL_NAME, "title");
    }

    private static String readPrompt(Resource resource) {
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read slide builder prompt resource: " + resource.getDescription(), exception);
        }
    }
}
