/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ee.embedded.configuration.facade.IntegrationFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.platform.constant.PlatformType;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedMcpContributorConfigurationTest {

    private McpServerToolCallbackContributor contributor;

    @BeforeEach
    void beforeEach() {
        contributor = contributor();
    }

    @Test
    void testServesTheIntegrationToolsUnderNamesThatDoNotCollideWithAutomation() {
        assertThat(toolCallbacksByName().keySet())
            .contains(
                "listIntegrations", "createIntegration", "publishIntegration", "createIntegrationWorkflow",
                "getIntegrationWorkflow", "listIntegrationWorkflows", "searchIntegrationWorkflows",
                "updateIntegrationWorkflow", "deleteIntegrationWorkflow")
            .doesNotContain("getWorkflow", "listWorkflows", "searchWorkflows", "updateWorkflow", "deleteWorkflow");
    }

    @Test
    void testDescriptionsNameTheRenamedTools() {
        ToolDefinition toolDefinition = toolCallbacksByName().get("updateIntegrationWorkflow")
            .getToolDefinition();

        assertThat(toolDefinition.description()).contains("getIntegrationWorkflow")
            .doesNotContainPattern("\\bgetWorkflow\\b");
        assertThat(toolDefinition.inputSchema()).doesNotContainPattern("\\bgetWorkflow\\b");
    }

    @Test
    void testOnlyTheValidatingToolsTakeAnEnvironment() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.get("createIntegrationWorkflow"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("updateIntegrationWorkflow"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("listIntegrations"))
            .isNotInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("updateIntegrationWorkflow")
            .getToolDefinition()
            .inputSchema()).contains("environment");
    }

    @Test
    void testEveryToolIsAnEmbeddedTool() {
        assertThat(contributor.getPlatformTypes("listIntegrations")).containsExactly(PlatformType.EMBEDDED);
    }

    @Test
    void testInstructionsDescribeAuthoringTheIntegrationWorkflowDirectly() {
        assertThat(contributor.getInstructions(Set.of("createIntegrationWorkflow")))
            .singleElement()
            .asString()
            .contains("updateIntegrationWorkflow", "getWorkflowBuildInstructions");
        assertThat(contributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void testServesNothingWithoutTheIntegrationTools() {
        McpServerToolCallbackContributor emptyContributor = new EmbeddedMcpContributorConfiguration()
            .embeddedMcpContributor(emptyProvider(), emptyProvider());

        assertThat(emptyContributor.getToolCallbacks()).isEmpty();
    }

    private Map<String, ToolCallback> toolCallbacksByName() {
        return contributor.getToolCallbacks()
            .stream()
            .collect(Collectors.toMap(toolCallback -> toolCallback.getToolDefinition()
                .name(), toolCallback -> toolCallback));
    }

    private static McpServerToolCallbackContributor contributor() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of(
                "integrationTools", new IntegrationTools(mock(IntegrationFacade.class)),
                "integrationWorkflowTools",
                new IntegrationWorkflowTools(mock(IntegrationWorkflowFacade.class), emptyProvider())));

        return new EmbeddedMcpContributorConfiguration().embeddedMcpContributor(
            beanFactory.getBeanProvider(IntegrationTools.class),
            beanFactory.getBeanProvider(IntegrationWorkflowTools.class));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
