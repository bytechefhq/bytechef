/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.domain.McpAutomationProjectConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationWorkflowDTO;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationWorkflowFacade;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UpdateEmbeddedMcpToolEnabledToolCallback extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "updateEmbeddedMcpToolEnabled";

    static final String MCP_AUTOMATION_PROJECT_CONFIGURATION_WORKFLOW_ID =
        "mcpAutomationProjectConfigurationWorkflowId";
    static final String MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID =
        "mcpIntegrationInstanceConfigurationWorkflowId";
    static final String MCP_TOOL_ID = "mcpToolId";

    private static final String DESCRIPTION = """
        Turn one tool of an Embedded MCP server on or off. Supply mcpServerId, enabled and exactly one of mcpToolId
        (a component tool, from getEmbeddedMcpServer), mcpAutomationProjectConfigurationWorkflowId (a workflow tool
        of a linked automation project configuration) or mcpIntegrationInstanceConfigurationWorkflowId (a workflow
        tool of a linked integration instance configuration). The tool must belong to that server. Returns
        {toolType, id, enabled}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "enabled": {"type": "boolean", "description": "true to turn the tool on, false to turn it off."},
                "mcpToolId": {"type": "integer", "description": "The id of a component tool."},
                "mcpAutomationProjectConfigurationWorkflowId": {
                    "type": "integer",
                    "description": "The id of a workflow tool of a linked automation project configuration."
                },
                "mcpIntegrationInstanceConfigurationWorkflowId": {
                    "type": "integer",
                    "description": "The id of a workflow tool of a linked integration instance configuration."
                }
            },
            "required": ["mcpServerId", "enabled"]
        }""";

    private final EmbeddedMcpServerFacade embeddedMcpServerFacade;
    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;
    private final McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;
    private final McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateEmbeddedMcpToolEnabledToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationWorkflowFacade mcpIntegrationInstanceConfigurationWorkflowFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.embeddedMcpServerFacade = embeddedMcpServerFacade;
        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationFacade = mcpIntegrationInstanceConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationWorkflowFacade = mcpIntegrationInstanceConfigurationWorkflowFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        Boolean enabled = readBoolean(inputNode, "enabled");

        if (enabled == null) {
            throw new IllegalArgumentException("enabled is required.");
        }

        Long mcpToolId = readLong(inputNode, MCP_TOOL_ID);
        Long mcpAutomationProjectConfigurationWorkflowId = readLong(
            inputNode, MCP_AUTOMATION_PROJECT_CONFIGURATION_WORKFLOW_ID);
        Long mcpIntegrationInstanceConfigurationWorkflowId = readLong(
            inputNode, MCP_INTEGRATION_INSTANCE_CONFIGURATION_WORKFLOW_ID);

        long suppliedIdCount = Stream.of(
            mcpToolId, mcpAutomationProjectConfigurationWorkflowId, mcpIntegrationInstanceConfigurationWorkflowId)
            .filter(Objects::nonNull)
            .count();

        if (suppliedIdCount != 1) {
            throw new IllegalArgumentException(
                "Supply exactly one of mcpToolId, mcpAutomationProjectConfigurationWorkflowId or " +
                    "mcpIntegrationInstanceConfigurationWorkflowId.");
        }

        if (mcpToolId != null) {
            return updateComponentTool(mcpServer, mcpToolId, enabled);
        }

        if (mcpAutomationProjectConfigurationWorkflowId != null) {
            return updateAutomationWorkflowTool(mcpServer, mcpAutomationProjectConfigurationWorkflowId, enabled);
        }

        return updateIntegrationWorkflowTool(mcpServer, mcpIntegrationInstanceConfigurationWorkflowId, enabled);
    }

    private ToolEnabled updateComponentTool(McpServer mcpServer, long mcpToolId, boolean enabled) {
        if (!isServerComponentTool(mcpServer, mcpToolId)) {
            throw new IllegalArgumentException(
                "Tool " + mcpToolId + " is not a component tool of MCP server " + mcpServer.getId() + ".");
        }

        McpTool mcpTool = embeddedMcpServerFacade.updateEmbeddedMcpToolEnabled(mcpToolId, enabled);

        return new ToolEnabled("COMPONENT_TOOL", mcpToolId, mcpTool.isEnabled());
    }

    private ToolEnabled updateAutomationWorkflowTool(
        McpServer mcpServer, long mcpAutomationProjectConfigurationWorkflowId, boolean enabled) {

        if (!isServerAutomationWorkflowTool(mcpServer, mcpAutomationProjectConfigurationWorkflowId)) {
            throw new IllegalArgumentException(
                "Workflow tool " + mcpAutomationProjectConfigurationWorkflowId +
                    " is not linked to MCP server " + mcpServer.getId() + ".");
        }

        McpAutomationProjectConfigurationWorkflow mcpAutomationProjectConfigurationWorkflow =
            mcpAutomationProjectConfigurationFacade.updateMcpAutomationProjectConfigurationWorkflowEnabled(
                mcpAutomationProjectConfigurationWorkflowId, enabled);

        return new ToolEnabled(
            "AUTOMATION_WORKFLOW_TOOL", mcpAutomationProjectConfigurationWorkflowId,
            mcpAutomationProjectConfigurationWorkflow.isEnabled());
    }

    private ToolEnabled updateIntegrationWorkflowTool(
        McpServer mcpServer, long mcpIntegrationInstanceConfigurationWorkflowId, boolean enabled) {

        if (!isServerIntegrationWorkflowTool(mcpServer, mcpIntegrationInstanceConfigurationWorkflowId)) {
            throw new IllegalArgumentException(
                "Workflow tool " + mcpIntegrationInstanceConfigurationWorkflowId +
                    " is not linked to MCP server " + mcpServer.getId() + ".");
        }

        McpIntegrationInstanceConfigurationWorkflow mcpIntegrationInstanceConfigurationWorkflow =
            mcpIntegrationInstanceConfigurationWorkflowFacade.updateMcpIntegrationInstanceConfigurationWorkflowEnabled(
                mcpIntegrationInstanceConfigurationWorkflowId, enabled);

        return new ToolEnabled(
            "INTEGRATION_WORKFLOW_TOOL", mcpIntegrationInstanceConfigurationWorkflowId,
            mcpIntegrationInstanceConfigurationWorkflow.isEnabled());
    }

    private boolean isServerComponentTool(McpServer mcpServer, long mcpToolId) {
        List<McpComponent> mcpComponents = embeddedMcpServerFacade.getEmbeddedMcpServerMcpComponents(
            mcpServer.getId());

        for (McpComponent mcpComponent : mcpComponents) {
            List<McpTool> mcpTools = embeddedMcpServerFacade.getEmbeddedMcpComponentMcpTools(mcpComponent.getId());

            for (McpTool mcpTool : mcpTools) {
                if (Objects.equals(mcpTool.getId(), mcpToolId)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isServerAutomationWorkflowTool(
        McpServer mcpServer, long mcpAutomationProjectConfigurationWorkflowId) {

        List<McpAutomationProjectConfigurationDTO> mcpAutomationProjectConfigurations =
            mcpAutomationProjectConfigurationFacade.getMcpServerMcpAutomationProjectConfigurations(mcpServer.getId());

        for (McpAutomationProjectConfigurationDTO mcpAutomationProjectConfiguration : mcpAutomationProjectConfigurations) {
            List<McpAutomationProjectConfigurationWorkflowDTO> workflows =
                mcpAutomationProjectConfiguration.workflows();

            for (McpAutomationProjectConfigurationWorkflowDTO workflow : workflows) {
                if (workflow.id() == mcpAutomationProjectConfigurationWorkflowId) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isServerIntegrationWorkflowTool(
        McpServer mcpServer, long mcpIntegrationInstanceConfigurationWorkflowId) {

        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
                mcpServer.getId());

        for (McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration : mcpIntegrationInstanceConfigurations) {
            List<McpIntegrationInstanceConfigurationWorkflow> workflows =
                mcpIntegrationInstanceConfigurationWorkflowFacade
                    .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                        mcpIntegrationInstanceConfiguration.getId());

            for (McpIntegrationInstanceConfigurationWorkflow workflow : workflows) {
                if (Objects.equals(workflow.getId(), mcpIntegrationInstanceConfigurationWorkflowId)) {
                    return true;
                }
            }
        }

        return false;
    }

    public record ToolEnabled(String toolType, long id, boolean enabled) {
    }
}
