/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.domain.McpAutomationProjectConfiguration;
import com.bytechef.ee.embedded.ai.mcp.dto.McpAutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "setEmbeddedMcpAutomationProjectConfigurationWorkflows";

    private static final String DESCRIPTION = """
        Choose which workflows of an automation project configuration are tools of an Embedded MCP server. Links
        the configuration to the server when it is not linked yet, otherwise replaces the linked workflows: new
        workflows are added, workflows left out are removed, kept workflows keep their tool parameters. Supply
        mcpServerId, automationProjectConfigurationId and workflowUuids (from
        listEmbeddedMcpServerEligibleWorkflows; each must be enabled in the configuration). To unlink the
        configuration use removeEmbeddedMcpAutomationProjectConfiguration. Returns the link as
        listEmbeddedMcpServerAutomationProjectConfigurations does.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "automationProjectConfigurationId": {
                    "type": "integer",
                    "description": "The id of the automation project configuration."
                },
                "workflowUuids": {
                    "type": "array",
                    "items": {"type": "string"},
                    "description": "The uuids of every workflow that should be a tool after this call."
                }
            },
            "required": ["mcpServerId", "automationProjectConfigurationId", "workflowUuids"]
        }""";

    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public SetEmbeddedMcpAutomationProjectConfigurationWorkflowsToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        long automationProjectConfigurationId = requireLong(inputNode, "automationProjectConfigurationId");
        List<String> workflowUuids = requireStringList(inputNode, "workflowUuids");

        McpAutomationProjectConfigurationDTO existingLink = fetchLink(mcpServer, automationProjectConfigurationId);

        long linkId;

        if (existingLink == null) {
            McpAutomationProjectConfiguration mcpAutomationProjectConfiguration =
                mcpAutomationProjectConfigurationFacade.createMcpAutomationProjectConfiguration(
                    mcpServer.getId(), automationProjectConfigurationId, workflowUuids, List.of());

            linkId = mcpAutomationProjectConfiguration.getId();
        } else {
            mcpAutomationProjectConfigurationFacade.updateMcpAutomationProjectConfiguration(
                existingLink.id(), workflowUuids, List.of());

            linkId = existingLink.id();
        }

        return mcpAutomationProjectConfigurationFacade.getMcpAutomationProjectConfiguration(linkId);
    }

    private @Nullable McpAutomationProjectConfigurationDTO fetchLink(
        McpServer mcpServer, long automationProjectConfigurationId) {

        List<McpAutomationProjectConfigurationDTO> mcpAutomationProjectConfigurations =
            mcpAutomationProjectConfigurationFacade.getMcpServerMcpAutomationProjectConfigurations(mcpServer.getId());

        for (McpAutomationProjectConfigurationDTO link : mcpAutomationProjectConfigurations) {
            if (link.automationProjectConfigurationId() == automationProjectConfigurationId) {
                return link;
            }
        }

        return null;
    }
}
