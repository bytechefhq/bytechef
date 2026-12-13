/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ListEmbeddedMcpServerEligibleWorkflowsToolCallback extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "listEmbeddedMcpServerEligibleWorkflows";

    static final String AUTOMATION_PROJECT_CONFIGURATION_ID = "automationProjectConfigurationId";
    static final String INTEGRATION_INSTANCE_CONFIGURATION_ID = "integrationInstanceConfigurationId";

    private static final String DESCRIPTION = """
        List the workflows of one configuration that can become tools of an Embedded MCP server: the workflows
        with the workflow call trigger. Supply exactly one of automationProjectConfigurationId or
        integrationInstanceConfigurationId; the configuration must be in the server's environment. Returns
        {configurationType (AUTOMATION_PROJECT_CONFIGURATION or INTEGRATION_INSTANCE_CONFIGURATION),
        configurationId, configurationName, workflows: [{workflowUuid, workflowId, label,
        enabledInConfiguration}]}. Only workflows enabled in the configuration can be added as tools.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "automationProjectConfigurationId": {
                    "type": "integer",
                    "description": "The id of an automation project configuration."
                },
                "integrationInstanceConfigurationId": {
                    "type": "integer",
                    "description": "The id of an integration instance configuration."
                }
            },
            "required": ["mcpServerId"]
        }""";

    private final AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;
    private final McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListEmbeddedMcpServerEligibleWorkflowsToolCallback(
        AutomationProjectConfigurationFacade automationProjectConfigurationFacade,
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade,
        McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.automationProjectConfigurationFacade = automationProjectConfigurationFacade;
        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationWorkflowFacade = mcpIntegrationInstanceConfigurationWorkflowFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        Long automationProjectConfigurationId = readLong(inputNode, AUTOMATION_PROJECT_CONFIGURATION_ID);
        Long integrationInstanceConfigurationId = readLong(inputNode, INTEGRATION_INSTANCE_CONFIGURATION_ID);

        if ((automationProjectConfigurationId == null) == (integrationInstanceConfigurationId == null)) {
            throw new IllegalArgumentException(
                "Supply exactly one of automationProjectConfigurationId or integrationInstanceConfigurationId.");
        }

        if (automationProjectConfigurationId != null) {
            return getAutomationProjectConfigurationWorkflows(mcpServer, automationProjectConfigurationId);
        }

        return getIntegrationInstanceConfigurationWorkflows(mcpServer, integrationInstanceConfigurationId);
    }

    private EligibleWorkflows getAutomationProjectConfigurationWorkflows(
        McpServer mcpServer, long automationProjectConfigurationId) {

        AutomationProjectConfigurationDTO automationProjectConfiguration =
            automationProjectConfigurationFacade.getConfiguration(automationProjectConfigurationId);

        if (automationProjectConfiguration.environmentId() != mcpServer.getEnvironmentId()) {
            throw new IllegalArgumentException(
                "Automation project configuration " + automationProjectConfigurationId +
                    " is not in the environment of MCP server " + mcpServer.getId() + ".");
        }

        Set<String> toolWorkflowUuids = new HashSet<>(
            mcpAutomationProjectConfigurationFacade.getToolWorkflowUuids(automationProjectConfigurationId));

        List<EligibleWorkflow> workflows = new ArrayList<>();

        List<AutomationProjectConfigurationDTO.Workflow> configurationWorkflows =
            automationProjectConfiguration.workflows();

        for (AutomationProjectConfigurationDTO.Workflow configurationWorkflow : configurationWorkflows) {
            if (!toolWorkflowUuids.contains(configurationWorkflow.workflowUuid())) {
                continue;
            }

            workflows.add(
                new EligibleWorkflow(
                    configurationWorkflow.workflowUuid(), configurationWorkflow.workflowId(),
                    configurationWorkflow.label(), configurationWorkflow.enabled()));
        }

        return new EligibleWorkflows(
            "AUTOMATION_PROJECT_CONFIGURATION", automationProjectConfigurationId,
            automationProjectConfiguration.name(), workflows);
    }

    private EligibleWorkflows getIntegrationInstanceConfigurationWorkflows(
        McpServer mcpServer, long integrationInstanceConfigurationId) {

        IntegrationInstanceConfigurationDTO integrationInstanceConfiguration =
            integrationInstanceConfigurationFacade.getIntegrationInstanceConfiguration(
                integrationInstanceConfigurationId);

        if (integrationInstanceConfiguration.environment() != mcpServer.getEnvironment()) {
            throw new IllegalArgumentException(
                "Integration instance configuration " + integrationInstanceConfigurationId +
                    " is not in the environment of MCP server " + mcpServer.getId() + ".");
        }

        Map<String, Boolean> enabledByWorkflowId = new HashMap<>();

        List<IntegrationInstanceConfigurationWorkflowDTO> integrationInstanceConfigurationWorkflows =
            integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows();

        for (IntegrationInstanceConfigurationWorkflowDTO integrationInstanceConfigurationWorkflow : integrationInstanceConfigurationWorkflows) {
            enabledByWorkflowId.put(
                integrationInstanceConfigurationWorkflow.workflowId(),
                integrationInstanceConfigurationWorkflow.enabled());
        }

        List<EligibleWorkflow> workflows = new ArrayList<>();

        List<IntegrationWorkflowDTO> integrationWorkflows =
            mcpIntegrationInstanceConfigurationWorkflowFacade.getToolEligibleIntegrationInstanceConfigurationWorkflows(
                integrationInstanceConfigurationId);

        for (IntegrationWorkflowDTO integrationWorkflow : integrationWorkflows) {
            String workflowId = integrationWorkflow.getId();

            workflows.add(
                new EligibleWorkflow(
                    integrationWorkflow.getWorkflowUuid(), workflowId, integrationWorkflow.getLabel(),
                    Boolean.TRUE.equals(enabledByWorkflowId.get(workflowId))));
        }

        return new EligibleWorkflows(
            "INTEGRATION_INSTANCE_CONFIGURATION", integrationInstanceConfigurationId,
            integrationInstanceConfiguration.name(), workflows);
    }

    public record EligibleWorkflows(
        String configurationType, long configurationId, @Nullable String configurationName,
        List<EligibleWorkflow> workflows) {

        public EligibleWorkflows {
            workflows = List.copyOf(workflows);
        }
    }

    public record EligibleWorkflow(
        @Nullable String workflowUuid, @Nullable String workflowId, @Nullable String label,
        boolean enabledInConfiguration) {
    }
}
