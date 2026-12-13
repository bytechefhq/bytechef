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
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    private ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallback(
            embeddedMcpServerFacade, mcpAutomationProjectConfigurationFacade);
    }

    @Test
    void testListsOnlyTheLinksOfTheServerWithTheirWorkflows() {
        McpServer mcpServer = createMcpServer(Environment.DEVELOPMENT);
        McpServer otherMcpServer = createMcpServer("Sales", Environment.DEVELOPMENT);

        long automationProjectConfigurationId = createAutomationProjectConfiguration();

        McpAutomationProjectConfiguration link = createLink(
            mcpServer, automationProjectConfigurationId, FIRST_WORKFLOW_UUID);

        createLink(otherMcpServer, automationProjectConfigurationId, SECOND_WORKFLOW_UUID);

        JsonNode resultNode = readResult(
            toolCallback.call("{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.DEVELOPMENT)));

        assertThat(resultNode.size()).isEqualTo(1);
        assertThat(resultNode.at("/0/id")
            .asLong()).isEqualTo(link.getId());
        assertThat(resultNode.at("/0/automationProjectConfigurationId")
            .asLong()).isEqualTo(automationProjectConfigurationId);
        assertThat(resultNode.at("/0/projectName")
            .asString()).isEqualTo("CRM");
        assertThat(resultNode.at("/0/workflows")
            .size()).isEqualTo(1);
        assertThat(resultNode.at("/0/workflows/0/workflowUuid")
            .asString()).isEqualTo(FIRST_WORKFLOW_UUID);
    }

    private McpAutomationProjectConfiguration createLink(
        McpServer mcpServer, long automationProjectConfigurationId, String workflowUuid) {

        return mcpAutomationProjectConfigurationFacade.createMcpAutomationProjectConfiguration(
            mcpServer.getId(), automationProjectConfigurationId, List.of(workflowUuid), List.of());
    }
}
