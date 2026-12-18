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
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class UpdateEmbeddedMcpToolEnabledToolCallbackIntTest extends AbstractEmbeddedMcpServerToolIntTest {

    private McpComponent mcpComponent;
    private McpServer mcpServer;
    private UpdateEmbeddedMcpToolEnabledToolCallback updateEmbeddedMcpToolEnabledToolCallback;

    @BeforeEach
    void beforeEach() {
        updateEmbeddedMcpToolEnabledToolCallback = new UpdateEmbeddedMcpToolEnabledToolCallback(
            embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade,
            mcpIntegrationInstanceConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
        mcpComponent = createMcpComponent(mcpServer.getId(), createIntegration());
    }

    @Test
    void testTurnsOffAComponentToolOfTheServer() {
        McpTool mcpTool = getMcpTool(mcpComponent);

        String result = updateEmbeddedMcpToolEnabledToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpToolId\": " + mcpTool.getId() +
                ", \"enabled\": false}",
            toolContext(Environment.DEVELOPMENT));

        JsonNode resultNode = readResult(result);

        McpTool updatedMcpTool = getMcpTool(mcpComponent);

        assertThat(resultNode.path("toolType")
            .asString()).isEqualTo("COMPONENT_TOOL");
        assertThat(resultNode.path("enabled")
            .asBoolean()).isFalse();
        assertThat(updatedMcpTool.isEnabled()).isFalse();
    }

    @Test
    void testRefusesAComponentToolOfAnotherServer() {
        McpServer otherMcpServer = createMcpServer("Sales", Environment.DEVELOPMENT);

        McpComponent otherMcpComponent = createMcpComponent(otherMcpServer.getId(), createIntegration());

        McpTool otherMcpTool = getMcpTool(otherMcpComponent);

        String result = updateEmbeddedMcpToolEnabledToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpToolId\": " + otherMcpTool.getId() +
                ", \"enabled\": false}",
            toolContext(Environment.DEVELOPMENT));

        McpTool unchangedMcpTool = getMcpTool(otherMcpComponent);
        McpTool serverMcpTool = getMcpTool(mcpComponent);

        assertThat(readResult(result).path("error")
            .asString()).contains("is not a component tool of MCP server " + mcpServer.getId());
        assertThat(unchangedMcpTool.isEnabled()).isTrue();
        assertThat(serverMcpTool.isEnabled()).isTrue();
    }

    @Test
    void testTurnsOnAWorkflowToolOfALinkedAutomationProjectConfiguration() {
        long automationProjectConfigurationId = createAutomationProjectConfiguration();

        McpAutomationProjectConfiguration mcpAutomationProjectConfiguration =
            mcpAutomationProjectConfigurationFacade.createMcpAutomationProjectConfiguration(
                mcpServer.getId(), automationProjectConfigurationId, List.of(FIRST_WORKFLOW_UUID), List.of());

        long workflowId = getLinkWorkflow(mcpAutomationProjectConfiguration.getId()).id();

        mcpAutomationProjectConfigurationFacade.updateMcpAutomationProjectConfigurationWorkflowEnabled(
            workflowId, false);

        String result = updateEmbeddedMcpToolEnabledToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpAutomationProjectConfigurationWorkflowId\": " +
                workflowId + ", \"enabled\": true}",
            toolContext(Environment.DEVELOPMENT));

        JsonNode resultNode = readResult(result);

        McpAutomationProjectConfigurationWorkflowDTO workflow = getLinkWorkflow(
            mcpAutomationProjectConfiguration.getId());

        assertThat(resultNode.path("toolType")
            .asString()).isEqualTo("AUTOMATION_WORKFLOW_TOOL");
        assertThat(resultNode.path("enabled")
            .asBoolean()).isTrue();
        assertThat(workflow.enabled()).isTrue();
    }

    @Test
    void testRequiresExactlyOneToolId() {
        McpTool mcpTool = getMcpTool(mcpComponent);

        String result = updateEmbeddedMcpToolEnabledToolCallback.call(
            "{\"mcpServerId\": " + mcpServer.getId() + ", \"mcpToolId\": " + mcpTool.getId() +
                ", \"mcpAutomationProjectConfigurationWorkflowId\": 31, \"enabled\": false}",
            toolContext(Environment.DEVELOPMENT));

        McpTool unchangedMcpTool = getMcpTool(mcpComponent);

        assertThat(readResult(result).path("error")
            .asString()).contains("Supply exactly one of");
        assertThat(unchangedMcpTool.isEnabled()).isTrue();
    }

    private McpAutomationProjectConfigurationWorkflowDTO getLinkWorkflow(long mcpAutomationProjectConfigurationId) {
        McpAutomationProjectConfigurationDTO mcpAutomationProjectConfiguration =
            mcpAutomationProjectConfigurationFacade.getMcpAutomationProjectConfiguration(
                mcpAutomationProjectConfigurationId);

        List<McpAutomationProjectConfigurationWorkflowDTO> workflows = mcpAutomationProjectConfiguration.workflows();

        assertThat(workflows).hasSize(1);

        return workflows.getFirst();
    }
}
