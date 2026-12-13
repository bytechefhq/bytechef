/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "listEmbeddedMcpServerAutomationProjectConfigurations";

    private static final String DESCRIPTION = """
        List the automation project configurations linked to an Embedded MCP server. Each link is {id (the
        mcpAutomationProjectConfigurationId), mcpServerId, automationProjectConfigurationId,
        automationProjectConfigurationName, projectId, projectName, projectVersion,
        automationProjectConfigurationEnabled, workflows}; each workflow is an MCP tool {id (the
        mcpAutomationProjectConfigurationWorkflowId), workflowUuid, workflowId, label, parameters, enabled,
        available}. available is false when the workflow no longer exists at the pinned project version.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."}
            },
            "required": ["mcpServerId"]
        }""";

    private final McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListEmbeddedMcpServerAutomationProjectConfigurationsToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        McpAutomationProjectConfigurationFacade mcpAutomationProjectConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.mcpAutomationProjectConfigurationFacade = mcpAutomationProjectConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        return mcpAutomationProjectConfigurationFacade.getMcpServerMcpAutomationProjectConfigurations(
            mcpServer.getId());
    }
}
