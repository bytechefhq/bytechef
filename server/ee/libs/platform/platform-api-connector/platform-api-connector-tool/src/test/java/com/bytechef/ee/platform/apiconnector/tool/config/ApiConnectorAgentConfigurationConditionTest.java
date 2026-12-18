/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorGenerationJobFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorAgentConfigurationConditionTest {

    private static final String GENERATE_TOOL_NAME = "generateApiConnectorSpecification";

    @Test
    void testActivatesWhenCopilotAndAiHubAreEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(
                context, Map.of(
                    "bytechef.ai.copilot.enabled", "true", "bytechef.ai.hub.enabled", "true", "bytechef.edition",
                    "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isTrue();
            assertThat(context.containsBean("apiConnectorBuildSpringAIAgent")).isTrue();
        }
    }

    @Test
    void testLeavesOutTheGenerationToolWhenOnlyAiHubIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.hub.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorGenerationDependenciesConfiguration.class,
                ApiConnectorToolConfiguration.class, ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(writeToolNames(context)).doesNotContain(GENERATE_TOOL_NAME)
                .contains("createApiConnector");
            assertThat(mcpToolNames(context)).doesNotContain(GENERATE_TOOL_NAME)
                .contains("createApiConnector");
        }
    }

    @Test
    void testOffersTheGenerationToolWhenCopilotIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(
                context, Map.of(
                    "bytechef.ai.copilot.enabled", "true", "bytechef.ai.hub.enabled", "true", "bytechef.edition",
                    "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorGenerationDependenciesConfiguration.class,
                ApiConnectorToolConfiguration.class, ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(writeToolNames(context)).contains(GENERATE_TOOL_NAME);
            assertThat(mcpToolNames(context)).contains(GENERATE_TOOL_NAME);
        }
    }

    @Test
    void testBacksOffWhenOnlyAiHubIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.hub.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isFalse();
            assertThat(context.containsBean("apiConnectorBuildSpringAIAgent")).isFalse();
        }
    }

    @Test
    void testActivatesWhenOnlyCopilotIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.copilot.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isTrue();
            assertThat(context.containsBean("apiConnectorBuildSpringAIAgent")).isTrue();
        }
    }

    @Test
    void testBacksOffWhenNeitherAgentSurfaceIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isFalse();
            assertThat(context.getBeanNamesForType(ApiConnectorToolCallbacksFactory.class)).hasSize(1);
            assertThat(context.getBeanNamesForType(McpServerToolCallbackContributor.class)).hasSize(1);
        }
    }

    @Test
    void testLeavesOutTheManagementMcpToolsWhenTheMcpServerIsDisabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.mcp.server.enabled", "false", "bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(McpServerToolCallbackContributor.class)).isEmpty();
        }
    }

    @Test
    void testBacksOffOnACommunityEdition() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(
                context,
                Map.of("bytechef.ai.copilot.enabled", "true", "bytechef.ai.hub.enabled", "true", "bytechef.edition",
                    "ce"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isFalse();
            assertThat(context.getBeanNamesForType(ApiConnectorToolCallbacksFactory.class)).isEmpty();
        }
    }

    private static List<String> mcpToolNames(AnnotationConfigApplicationContext context) {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = context.getBean(
            McpServerToolCallbackContributor.class);

        return toolNames(mcpServerToolCallbackContributor.getToolCallbacks());
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(ToolCallback::getToolDefinition)
            .map(ToolDefinition::name)
            .toList();
    }

    private static List<String> writeToolNames(AnnotationConfigApplicationContext context) {
        ApiConnectorToolCallbacksFactory apiConnectorToolCallbacksFactory = context.getBean(
            ApiConnectorToolCallbacksFactory.class);

        return toolNames(apiConnectorToolCallbacksFactory.writeToolCallbacks());
    }

    private static void addProperties(AnnotationConfigApplicationContext context, Map<String, Object> properties) {
        ConfigurableEnvironment environment = context.getEnvironment();

        MutablePropertySources propertySources = environment.getPropertySources();

        propertySources.addFirst(new MapPropertySource("apiConnectorAgentConfigurationConditionTest", properties));
    }

    @Configuration
    static class ApiConnectorDependenciesConfiguration {

        @Bean
        ApiConnectorFacade apiConnectorFacade() {
            return Mockito.mock(ApiConnectorFacade.class);
        }

        @Bean
        ChatMemory chatMemory() {
            return Mockito.mock(ChatMemory.class);
        }

        @Bean
        ChatModel chatModel() {
            return Mockito.mock(ChatModel.class);
        }

        @Bean
        OverrideChatClientResolver overrideChatClientResolver() {
            return Mockito.mock(OverrideChatClientResolver.class);
        }

        @Bean
        SecurityContextRehydrator securityContextRehydrator() {
            return Mockito.mock(SecurityContextRehydrator.class);
        }
    }

    @Configuration
    @ConditionalOnCopilot
    static class ApiConnectorGenerationDependenciesConfiguration {

        @Bean
        ApiConnectorGenerationJobFacade apiConnectorGenerationJobFacade() {
            return Mockito.mock(ApiConnectorGenerationJobFacade.class);
        }
    }
}
