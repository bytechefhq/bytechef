/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.ApiConnectorToolCallbacksFactory;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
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

    @Test
    void testActivatesWhenOnlyAiHubIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.hub.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                ApiConnectorDependenciesConfiguration.class, ApiConnectorToolConfiguration.class,
                ApiConnectorAgentConfiguration.class);
            context.refresh();

            assertThat(context.containsBean("apiConnectorAskSpringAIAgent")).isTrue();
            assertThat(context.containsBean("apiConnectorBuildSpringAIAgent")).isTrue();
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
        SecurityContextRehydrator securityContextRehydrator() {
            return Mockito.mock(SecurityContextRehydrator.class);
        }
    }
}
