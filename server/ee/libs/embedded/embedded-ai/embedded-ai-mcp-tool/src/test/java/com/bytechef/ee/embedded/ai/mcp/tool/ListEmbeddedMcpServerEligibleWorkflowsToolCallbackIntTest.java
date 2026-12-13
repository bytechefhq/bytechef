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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.mcp.domain.McpServer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
class ListEmbeddedMcpServerEligibleWorkflowsToolCallbackIntTest extends AbstractEmbeddedMcpServerToolIntTest {

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    private AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private McpServer mcpServer;
    private ListEmbeddedMcpServerEligibleWorkflowsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        automationProjectConfigurationFacade = mock(AutomationProjectConfigurationFacade.class);

        toolCallback = new ListEmbeddedMcpServerEligibleWorkflowsToolCallback(
            automationProjectConfigurationFacade, embeddedMcpServerFacade, integrationInstanceConfigurationFacade,
            mcpAutomationProjectConfigurationFacade, mcpIntegrationInstanceConfigurationWorkflowFacade);

        mcpServer = createMcpServer(Environment.DEVELOPMENT);
    }

    @Test
    void testListsTheCallableWorkflowsOfAnAutomationProjectConfiguration() {
        long automationProjectConfigurationId = createAutomationProjectConfiguration();

        when(automationProjectConfigurationFacade.getConfiguration(automationProjectConfigurationId))
            .thenReturn(
                automationProjectConfiguration(
                    automationProjectConfigurationId, Environment.DEVELOPMENT,
                    List.of(
                        automationWorkflow(FIRST_WORKFLOW_UUID, true), automationWorkflow(SECOND_WORKFLOW_UUID, false),
                        automationWorkflow("7eed0000-0000-0000-0000-0000000000a3", true))));

        JsonNode resultNode = callTool("\"automationProjectConfigurationId\": " + automationProjectConfigurationId);

        assertThat(resultNode.path("configurationType")
            .asString()).isEqualTo("AUTOMATION_PROJECT_CONFIGURATION");
        assertThat(resultNode.path("workflows")
            .size()).isEqualTo(2);
        assertThat(resultNode.at("/workflows/0/workflowUuid")
            .asString()).isEqualTo(FIRST_WORKFLOW_UUID);
        assertThat(resultNode.at("/workflows/0/enabledInConfiguration")
            .asBoolean()).isTrue();
        assertThat(resultNode.at("/workflows/1/workflowUuid")
            .asString()).isEqualTo(SECOND_WORKFLOW_UUID);
        assertThat(resultNode.at("/workflows/1/enabledInConfiguration")
            .asBoolean()).isFalse();
    }

    @Test
    void testListsTheCallableWorkflowsOfAnIntegrationInstanceConfiguration() {
        long integrationId = createIntegration();

        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            integrationId, Environment.DEVELOPMENT);

        integrationWorkflowService.addWorkflow(integrationId, 1, FIRST_WORKFLOW_ID, UUID.randomUUID());

        String callableWorkflowId = createCallableWorkflow(integrationId, integrationInstanceConfigurationId);

        JsonNode resultNode = callTool(
            "\"integrationInstanceConfigurationId\": " + integrationInstanceConfigurationId);

        assertThat(resultNode.path("configurationType")
            .asString()).isEqualTo("INTEGRATION_INSTANCE_CONFIGURATION");
        assertThat(resultNode.path("workflows")
            .size()).isEqualTo(1);
        assertThat(resultNode.at("/workflows/0/workflowId")
            .asString()).isEqualTo(callableWorkflowId);
        assertThat(resultNode.at("/workflows/0/label")
            .asString()).isEqualTo("Send message");
        assertThat(resultNode.at("/workflows/0/enabledInConfiguration")
            .asBoolean()).isTrue();
    }

    @Test
    void testRefusesConfigurationsOfAnotherEnvironment() {
        when(automationProjectConfigurationFacade.getConfiguration(41L))
            .thenReturn(automationProjectConfiguration(41L, Environment.PRODUCTION, List.of()));

        long integrationInstanceConfigurationId = createIntegrationInstanceConfiguration(
            createIntegration(), Environment.PRODUCTION);

        JsonNode automationResultNode = callTool("\"automationProjectConfigurationId\": 41");
        JsonNode integrationResultNode = callTool(
            "\"integrationInstanceConfigurationId\": " + integrationInstanceConfigurationId);

        assertThat(automationResultNode.path("error")
            .asString()).contains("is not in the environment of MCP server " + mcpServer.getId());
        assertThat(integrationResultNode.path("error")
            .asString()).contains("is not in the environment of MCP server " + mcpServer.getId());
    }

    @Test
    void testRequiresExactlyOneConfigurationId() {
        JsonNode resultNode = callTool(
            "\"automationProjectConfigurationId\": 41, \"integrationInstanceConfigurationId\": 42");

        assertThat(resultNode.path("error")
            .asString()).contains("Supply exactly one of");
    }

    private static AutomationProjectConfigurationDTO.Workflow automationWorkflow(String workflowUuid, boolean enabled) {
        return new AutomationProjectConfigurationDTO.Workflow(
            workflowUuid, "wf-" + workflowUuid, "Workflow", enabled, null, Map.of(), Map.of(), List.of());
    }

    private static AutomationProjectConfigurationDTO automationProjectConfiguration(
        long id, Environment environment, List<AutomationProjectConfigurationDTO.Workflow> workflows) {

        return new AutomationProjectConfigurationDTO(
            id, 31L, environment.ordinal(), "Default", null, 1, true, true, 0, workflows, Instant.now(), null);
    }

    private JsonNode callTool(String configurationId) {
        return readResult(
            toolCallback.call(
                "{\"mcpServerId\": " + mcpServer.getId() + ", " + configurationId + "}",
                toolContext(Environment.DEVELOPMENT)));
    }

    private String createCallableWorkflow(long integrationId, long integrationInstanceConfigurationId) {
        UUID uuid = UUID.randomUUID();

        String workflowId = uuid.toString();

        jdbcTemplate.update(
            """
                INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES (?, '{"label":"Send message","triggers":[{"name":"newWorkflowCall_1","type":"workflow/v1/newWorkflowCall","parameters":{}}],"tasks":[]}',
                    0, now(), 'system', now(), 'system', 0)
                """,
            workflowId);

        integrationWorkflowService.addWorkflow(integrationId, 1, workflowId, UUID.randomUUID());

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            new IntegrationInstanceConfigurationWorkflow();

        integrationInstanceConfigurationWorkflow.setEnabled(true);
        integrationInstanceConfigurationWorkflow.setInputs(Map.of());
        integrationInstanceConfigurationWorkflow.setIntegrationInstanceConfigurationId(
            integrationInstanceConfigurationId);
        integrationInstanceConfigurationWorkflow.setWorkflowId(workflowId);

        integrationInstanceConfigurationWorkflowService.create(integrationInstanceConfigurationWorkflow);

        return workflowId;
    }
}
