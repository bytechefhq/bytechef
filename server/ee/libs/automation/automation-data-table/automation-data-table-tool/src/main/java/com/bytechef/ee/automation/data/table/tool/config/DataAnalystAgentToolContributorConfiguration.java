/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.data.table.tool.config;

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
import com.bytechef.automation.data.table.tool.datatable.DataTableToolCallbacksFactory;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.automation.data.table.tool.DataTableSubAgentType;
import com.bytechef.ee.automation.data.table.tool.analyst.DataAnalystToolCallback;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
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
public class DataAnalystAgentToolContributorConfiguration {

    @Bean
    AgentToolChatClientFactory dataAnalystSubAgentChatClientFactory(
        ChatModel chatModel, DataTableToolCallbacksFactory dataTableToolCallbacksFactory,
        @Value("classpath:prompt_data_analyst.txt") Resource promptDataAnalystResource) {

        String systemPrompt = readPrompt(promptDataAnalystResource);
        List<ToolCallback> toolCallbacks = dataTableToolCallbacksFactory.readToolCallbacks();

        return candidateChatModel -> ToolCallBudget
            .chatClientBuilder(candidateChatModel == null ? chatModel : candidateChatModel)
            .defaultSystem(systemPrompt)
            .defaultToolCallbacks(toolCallbacks)
            .build();
    }

    @Bean
    AgentToolContributor dataAnalystAgentToolContributor(
        @Qualifier("dataAnalystSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> dataAnalystFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider, AssetFileFacade assetFileFacade,
        ObjectProvider<ToolArtifactRecorder> toolArtifactRecorderProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();
        ToolArtifactRecorder toolArtifactRecorder = toolArtifactRecorderProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                DataAnalystToolCallback.TOOL_NAME, DataTableSubAgentType.DATA_ANALYST, Set.of(AgentToolScope.AI_HUB),
                variant -> variant == AgentToolVariant.BUILD ? dataAnalystFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new DataAnalystToolCallback(
                    chatClientFactory, chatModelResolver, assetFileFacade, toolArtifactRecorder),
                false));

        return () -> definitions;
    }

    private static String readPrompt(Resource resource) {
        try (InputStream inputStream = resource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read data analyst prompt resource: " + resource.getDescription(), exception);
        }
    }
}
