/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "listEmbeddedMcpServerIntegrationInstanceConfigurations";

    private static final String DESCRIPTION = """
        List the integration instance configurations linked to an Embedded MCP server. Each link is {id (the
        mcpIntegrationInstanceConfigurationId), integrationInstanceConfigurationId,
        integrationInstanceConfigurationName, integrationId, integrationVersion,
        integrationInstanceConfigurationEnabled, workflows}; each workflow is an MCP tool {id (the
        mcpIntegrationInstanceConfigurationWorkflowId), workflowId, label, enabled, parameters}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."}
            },
            "required": ["mcpServerId"]
        }""";

    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;
    private final McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListEmbeddedMcpServerIntegrationInstanceConfigurationsToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationFacade = mcpIntegrationInstanceConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationWorkflowFacade = mcpIntegrationInstanceConfigurationWorkflowFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        List<IntegrationInstanceConfigurationLink> links = new ArrayList<>();

        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
                mcpServer.getId());

        for (McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration : mcpIntegrationInstanceConfigurations) {
            links.add(toLink(mcpIntegrationInstanceConfiguration));
        }

        return links;
    }

    private IntegrationInstanceConfigurationLink toLink(
        McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration) {

        IntegrationInstanceConfigurationDTO integrationInstanceConfiguration =
            integrationInstanceConfigurationFacade.getIntegrationInstanceConfiguration(
                mcpIntegrationInstanceConfiguration.getIntegrationInstanceConfigurationId());

        Map<Long, IntegrationInstanceConfigurationWorkflowDTO> integrationInstanceConfigurationWorkflows =
            new HashMap<>();

        List<IntegrationInstanceConfigurationWorkflowDTO> integrationInstanceConfigurationWorkflowDTOs =
            integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows();

        for (IntegrationInstanceConfigurationWorkflowDTO integrationInstanceConfigurationWorkflow : integrationInstanceConfigurationWorkflowDTOs) {
            integrationInstanceConfigurationWorkflows.put(
                integrationInstanceConfigurationWorkflow.id(), integrationInstanceConfigurationWorkflow);
        }

        List<WorkflowTool> workflows = new ArrayList<>();

        List<McpIntegrationInstanceConfigurationWorkflow> mcpIntegrationInstanceConfigurationWorkflows =
            mcpIntegrationInstanceConfigurationWorkflowFacade
                .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                    mcpIntegrationInstanceConfiguration.getId());

        for (McpIntegrationInstanceConfigurationWorkflow mcpIntegrationInstanceConfigurationWorkflow : mcpIntegrationInstanceConfigurationWorkflows) {
            IntegrationInstanceConfigurationWorkflowDTO integrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflows.get(
                    mcpIntegrationInstanceConfigurationWorkflow.getIntegrationInstanceConfigurationWorkflowId());

            workflows.add(toWorkflowTool(mcpIntegrationInstanceConfigurationWorkflow,
                integrationInstanceConfigurationWorkflow));
        }

        Integer integrationVersion = integrationInstanceConfiguration.integrationVersion();

        return new IntegrationInstanceConfigurationLink(
            mcpIntegrationInstanceConfiguration.getId(), integrationInstanceConfiguration.id(),
            integrationInstanceConfiguration.name(), integrationInstanceConfiguration.integrationId(),
            integrationVersion, integrationInstanceConfiguration.enabled(), workflows);
    }

    private static WorkflowTool toWorkflowTool(
        McpIntegrationInstanceConfigurationWorkflow mcpIntegrationInstanceConfigurationWorkflow,
        @Nullable IntegrationInstanceConfigurationWorkflowDTO integrationInstanceConfigurationWorkflow) {

        String workflowId = null;
        String label = null;

        if (integrationInstanceConfigurationWorkflow != null) {
            workflowId = integrationInstanceConfigurationWorkflow.workflowId();

            Workflow workflow = integrationInstanceConfigurationWorkflow.workflow();

            label = workflow == null ? null : workflow.getLabel();
        }

        return new WorkflowTool(
            mcpIntegrationInstanceConfigurationWorkflow.getId(), workflowId, label,
            mcpIntegrationInstanceConfigurationWorkflow.isEnabled(),
            mcpIntegrationInstanceConfigurationWorkflow.getParameters());
    }

    public record IntegrationInstanceConfigurationLink(
        @Nullable Long id, @Nullable Long integrationInstanceConfigurationId,
        @Nullable String integrationInstanceConfigurationName, long integrationId,
        @Nullable Integer integrationVersion, boolean integrationInstanceConfigurationEnabled,
        List<WorkflowTool> workflows) {

        public IntegrationInstanceConfigurationLink {
            workflows = List.copyOf(workflows);
        }
    }

    @SuppressFBWarnings("EI")
    public record WorkflowTool(
        @Nullable Long id, @Nullable String workflowId, @Nullable String label, boolean enabled,
        @Nullable Map<String, ?> parameters) {
    }
}
