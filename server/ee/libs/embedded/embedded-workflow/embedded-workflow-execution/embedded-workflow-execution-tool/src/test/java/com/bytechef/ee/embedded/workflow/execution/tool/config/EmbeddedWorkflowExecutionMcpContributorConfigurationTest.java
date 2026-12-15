/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.tool.IntegrationWorkflowExecutionTools;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedWorkflowExecutionMcpContributorConfigurationTest {

    @Test
    void testManagementMcpGetsEnvironmentScopedToolsForEmbeddedAdminsOnly() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(
            new IntegrationWorkflowExecutionTools(
                mock(IntegrationWorkflowExecutionFacade.class), mock(TaskExecutionService.class)));

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolCallbacks).allMatch(EnvironmentScopedToolCallback.class::isInstance);
        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder("getIntegrationWorkflowExecution", "listIntegrationWorkflowExecutions");
        assertThat(mcpServerToolCallbackContributor.getPlatformTypes("getIntegrationWorkflowExecution"))
            .containsExactly(PlatformType.EMBEDDED);
        assertThat(mcpServerToolCallbackContributor.isAdminRequired("getIntegrationWorkflowExecution")).isTrue();
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("getIntegrationWorkflowExecution")))
            .hasSize(1);
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void testAbsentToolsContributeNothing() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(null);

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static McpServerToolCallbackContributor createContributor(
        IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools) {

        ObjectProvider<IntegrationWorkflowExecutionTools> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(integrationWorkflowExecutionTools);

        EmbeddedWorkflowExecutionMcpContributorConfiguration configuration =
            new EmbeddedWorkflowExecutionMcpContributorConfiguration();

        return configuration.embeddedWorkflowExecutionMcpContributor(provider);
    }
}
