/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.readResult;
import static com.bytechef.ee.embedded.ai.mcp.tool.EmbeddedMcpServerToolTestUtils.toolContext;
import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.ai.mcp.domain.McpAutomationProjectConfiguration;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationWorkflowDTO;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    private long automationProjectConfigurationId;
    private McpServer mcpServer;
    private SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallback(
            embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
        automationProjectConfigurationId = createAutomationProjectConfiguration();
    }

    @Test
    void testLinksAConfigurationThatIsNotLinkedYet() {
        String result = toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"automationProjectConfigurationId\": " +
                automationProjectConfigurationId + ", \"workflowUuids\": [\"" + FIRST_WORKFLOW_UUID + "\"]}",
            toolContext(Environment.DEVELOPMENT));

        McpAutomationProjectConfigurationDTO mcpAutomationProjectConfiguration = getOnlyLink();

        assertThat(readResult(result).path("id")
            .asLong()).isEqualTo(mcpAutomationProjectConfiguration.id());
        assertThat(mcpAutomationProjectConfiguration.automationProjectConfigurationId())
            .isEqualTo(automationProjectConfigurationId);
        assertThat(mcpAutomationProjectConfiguration.workflows())
            .extracting(McpAutomationProjectConfigurationWorkflowDTO::workflowUuid)
            .containsExactly(FIRST_WORKFLOW_UUID);
    }

    @Test
    void testReplacesTheWorkflowsOfALinkedConfiguration() {
        McpAutomationProjectConfiguration existingLink =
            mcpAutomationProjectConfigurationFacade.createMcpAutomationProjectConfiguration(
                mcpServer.getId(), automationProjectConfigurationId, List.of(FIRST_WORKFLOW_UUID), List.of());

        String result = toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"automationProjectConfigurationId\": " +
                automationProjectConfigurationId + ", \"workflowUuids\": [\"" + FIRST_WORKFLOW_UUID + "\", \"" +
                SECOND_WORKFLOW_UUID + "\"]}",
            toolContext(Environment.DEVELOPMENT));

        McpAutomationProjectConfigurationDTO mcpAutomationProjectConfiguration = getOnlyLink();

        assertThat(readResult(result).path("id")
            .asLong()).isEqualTo(existingLink.getId());
        assertThat(mcpAutomationProjectConfiguration.id()).isEqualTo(existingLink.getId());
        assertThat(mcpAutomationProjectConfiguration.workflows())
            .extracting(McpAutomationProjectConfigurationWorkflowDTO::workflowUuid)
            .containsExactlyInAnyOrder(FIRST_WORKFLOW_UUID, SECOND_WORKFLOW_UUID);
    }

    @Test
    void testRejectsAnEmptyWorkflowSelection() {
        String result = toolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"automationProjectConfigurationId\": " +
                automationProjectConfigurationId + ", \"workflowUuids\": []}",
            toolContext(Environment.DEVELOPMENT));

        assertThat(readResult(result).path("error")
            .asString()).contains("workflowUuids must be a non-empty list");
        assertThat(getMcpAutomationProjectConfigurations(mcpServer.getId())).isEmpty();
    }

    private McpAutomationProjectConfigurationDTO getOnlyLink() {
        List<McpAutomationProjectConfigurationDTO> mcpAutomationProjectConfigurations =
            getMcpAutomationProjectConfigurations(mcpServer.getId());

        assertThat(mcpAutomationProjectConfigurations).hasSize(1);

        return mcpAutomationProjectConfigurations.getFirst();
    }
}
