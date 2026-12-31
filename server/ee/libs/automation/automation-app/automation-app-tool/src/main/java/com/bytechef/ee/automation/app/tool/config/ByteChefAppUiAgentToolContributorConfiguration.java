/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.config;

import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.consent.ToolChangeConsents;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.tool.ByteChefAppAgentType;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiAgentToolCallback;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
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
@ConditionalOnEEVersion
@ConditionalOnCopilot
public class ByteChefAppUiAgentToolContributorConfiguration {

    private final String systemPrompt;

    @SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
    public ByteChefAppUiAgentToolContributorConfiguration(
        @Value("classpath:bytechef_app_guide.md") Resource guideResource,
        @Value("classpath:prompt_bytechef_app_ui.txt") Resource rulesResource) {

        this.systemPrompt = read(rulesResource) + "\n" + read(guideResource);
    }

    @Bean
    public AgentToolContributor byteChefAppUiAgentToolContributor(
        AppDraftFacade appDraftFacade, ByteChefAppBuilderFacade byteChefAppBuilderFacade,
        ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade,
        ByteChefAppSourceFacade byteChefAppSourceFacade, ByteChefAppUiSourceTools byteChefAppUiSourceTools,
        ChatModel chatModel, SubAgentChatModelResolver chatModelResolver, ToolChangeConsents toolChangeConsents) {

        ChatClient defaultChatClient = buildChatClient(chatModel, byteChefAppUiSourceTools);

        AgentToolChatClientFactory chatClientFactory = selectedChatModel -> selectedChatModel == null
            ? defaultChatClient : buildChatClient(selectedChatModel, byteChefAppUiSourceTools);

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                ByteChefAppUiAgentToolCallback.TOOL_NAME, ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI,
                Set.of(AgentToolScope.AI_HUB),
                variant -> variant == AgentToolVariant.BUILD ? chatClientFactory : null,
                currentChatClientFactory -> new ByteChefAppUiAgentToolCallback(
                    appDraftFacade, byteChefAppBuilderFacade, byteChefAppPreviewSelectionFacade,
                    byteChefAppSourceFacade, currentChatClientFactory, chatModelResolver, toolChangeConsents),
                false));

        return () -> definitions;
    }

    private ChatClient buildChatClient(ChatModel chatModel, ByteChefAppUiSourceTools byteChefAppUiSourceTools) {
        return ToolCallBudget.chatClientBuilder(chatModel)
            .defaultSystem(systemPrompt)
            .defaultTools(byteChefAppUiSourceTools)
            .build();
    }

    private static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read " + resource.getDescription(), exception);
        }
    }
}
