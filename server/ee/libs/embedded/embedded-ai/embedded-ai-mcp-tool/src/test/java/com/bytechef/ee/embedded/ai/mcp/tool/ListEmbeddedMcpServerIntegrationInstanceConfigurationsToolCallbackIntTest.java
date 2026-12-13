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

import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallbackIntTest
    extends AbstractEmbeddedMcpServerToolIntTest {

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    private ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallback(
            embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
            mcpIntegrationInstanceConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade);
    }

    @Test
    void testListsOnlyTheLinksOfTheServerWithTheirWorkflows() {
        McpServer mcpServer = createMcpServer(Environment.DEVELOPMENT);
        McpServer otherMcpServer = createMcpServer("Sales", Environment.DEVELOPMENT);

        long integrationId = createIntegration();

        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.DEVELOPMENT);

        integrationWorkflowService.addWorkflow(integrationId, 1, FIRST_WORKFLOW_ID, UUID.randomUUID());

        McpIntegrationInstanceConfiguration link = createLink(
            mcpServer, integrationInstanceConfigurationId, FIRST_WORKFLOW_ID);

        createLink(otherMcpServer, integrationInstanceConfigurationId, SECOND_WORKFLOW_ID);

        JsonNode resultNode = readResult(
            toolCallback.call("{\"mcpServerId\": " + mcpServer.getId() + "}", toolContext(Environment.DEVELOPMENT)));

        assertThat(resultNode.size()).isEqualTo(1);
        assertThat(resultNode.at("/0/id")
            .asLong()).isEqualTo(link.getId());
        assertThat(resultNode.at("/0/integrationInstanceConfigurationId")
            .asLong()).isEqualTo(integrationInstanceConfigurationId);
        assertThat(resultNode.at("/0/integrationInstanceConfigurationName")
            .asString()).isEqualTo("Slack configuration");
        assertThat(resultNode.at("/0/integrationId")
            .asLong()).isEqualTo(integrationId);
        assertThat(resultNode.at("/0/workflows")
            .size()).isEqualTo(1);
        assertThat(resultNode.at("/0/workflows/0/workflowId")
            .asString()).isEqualTo(FIRST_WORKFLOW_ID);
    }

    private McpIntegrationInstanceConfiguration createLink(
        McpServer mcpServer, long integrationInstanceConfigurationId, String workflowId) {

        return mcpIntegrationInstanceConfigurationFacade.createMcpIntegrationInstanceConfiguration(
            mcpServer.getId(), integrationInstanceConfigurationId, List.of(workflowId));
    }
}
