/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.tool.AiAgentEvalToolCallbacksFactory;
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
class AiAgentEvalAgentConfigurationConditionTest {

    @Test
    void testActivatesWhenCopilotAndAiHubAreEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(
                context, Map.of(
                    "bytechef.ai.copilot.enabled", "true", "bytechef.ai.hub.enabled", "true", "bytechef.edition",
                    "ee"));

            context.register(
                AiAgentEvalDependenciesConfiguration.class, AiAgentEvalToolCallbacksFactoryConfiguration.class,
                AiAgentEvalAgentConfiguration.class, AiAgentEvalMcpContributorConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(AiAgentEvalToolCallbacksFactory.class)).hasSize(1);
            assertThat(context.containsBean("aiAgentEvalAskSpringAIAgent")).isTrue();
            assertThat(context.containsBean("aiAgentEvalBuildSpringAIAgent")).isTrue();
        }
    }

    @Test
    void testBacksOffWhenOnlyAiHubIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.hub.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                AiAgentEvalDependenciesConfiguration.class, AiAgentEvalAgentConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(AiAgentEvalToolCallbacksFactory.class)).isEmpty();
            assertThat(context.containsBean("aiAgentEvalAskSpringAIAgent")).isFalse();
            assertThat(context.containsBean("aiAgentEvalBuildSpringAIAgent")).isFalse();
        }
    }

    @Test
    void testActivatesWhenOnlyCopilotIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(context, Map.of("bytechef.ai.copilot.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                AiAgentEvalDependenciesConfiguration.class, AiAgentEvalToolCallbacksFactoryConfiguration.class,
                AiAgentEvalAgentConfiguration.class, AiAgentEvalMcpContributorConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(AiAgentEvalToolCallbacksFactory.class)).hasSize(1);
            assertThat(context.containsBean("aiAgentEvalAskSpringAIAgent")).isTrue();
            assertThat(context.containsBean("aiAgentEvalBuildSpringAIAgent")).isTrue();
        }
    }

    @Test
    void testKeepsTheMcpToolsWhenNeitherAgentSurfaceIsEnabled() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            addProperties(
                context,
                Map.of(
                    "bytechef.ai.copilot.enabled", "false", "bytechef.ai.hub.enabled", "false",
                    "bytechef.ai.mcp.server.enabled", "true", "bytechef.edition", "ee"));

            context.register(
                AiAgentEvalDependenciesConfiguration.class, AiAgentEvalToolCallbacksFactoryConfiguration.class,
                AiAgentEvalAgentConfiguration.class, AiAgentEvalMcpContributorConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(AiAgentEvalToolCallbacksFactory.class)).hasSize(1);
            assertThat(context.containsBean("aiAgentEvalAskSpringAIAgent")).isFalse();
            assertThat(context.containsBean("aiAgentEvalBuildSpringAIAgent")).isFalse();

            McpServerToolCallbackContributor mcpServerToolCallbackContributor = context.getBean(
                McpServerToolCallbackContributor.class);

            assertThat(mcpServerToolCallbackContributor.getToolCallbacks())
                .extracting(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .contains("compareAiAgentEvalRuns", "startAiAgentEvalRun");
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
                AiAgentEvalDependenciesConfiguration.class, AiAgentEvalToolCallbacksFactoryConfiguration.class,
                AiAgentEvalAgentConfiguration.class, AiAgentEvalMcpContributorConfiguration.class);
            context.refresh();

            assertThat(context.getBeanNamesForType(AiAgentEvalToolCallbacksFactory.class)).isEmpty();
        }
    }

    private static void addProperties(AnnotationConfigApplicationContext context, Map<String, Object> properties) {
        ConfigurableEnvironment environment = context.getEnvironment();

        MutablePropertySources propertySources = environment.getPropertySources();

        propertySources.addFirst(new MapPropertySource("aiAgentEvalAgentConfigurationConditionTest", properties));
    }

    @Configuration
    static class AiAgentEvalDependenciesConfiguration {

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
        AiAgentEvalFacade aiAgentEvalFacade() {
            return Mockito.mock(AiAgentEvalFacade.class);
        }

        @Bean
        SecurityContextRehydrator securityContextRehydrator() {
            return Mockito.mock(SecurityContextRehydrator.class);
        }
    }
}
