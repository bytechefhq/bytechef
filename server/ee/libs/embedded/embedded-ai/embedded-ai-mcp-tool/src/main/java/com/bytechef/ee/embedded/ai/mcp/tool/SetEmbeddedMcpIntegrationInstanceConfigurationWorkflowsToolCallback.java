/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallback
    extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "setEmbeddedMcpIntegrationInstanceConfigurationWorkflows";

    private static final String DESCRIPTION = """
        Choose which workflows of an integration instance configuration are tools of an Embedded MCP server. Links
        the configuration to the server when it is not linked yet, otherwise replaces the linked workflows: new
        workflows are added, workflows left out are removed, kept workflows keep their tool parameters. Supply
        mcpServerId, integrationInstanceConfigurationId (in the server's environment) and workflowIds (from
        listEmbeddedMcpServerEligibleWorkflows; each must be enabled in the configuration). To unlink the
        configuration use removeEmbeddedMcpIntegrationInstanceConfiguration. Returns
        {mcpIntegrationInstanceConfigurationId, integrationInstanceConfigurationId, workflowIds, created}.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."},
                "integrationInstanceConfigurationId": {
                    "type": "integer",
                    "description": "The id of the integration instance configuration."
                },
                "workflowIds": {
                    "type": "array",
                    "items": {"type": "string"},
                    "description": "The workflow ids of every workflow that should be a tool after this call."
                }
            },
            "required": ["mcpServerId", "integrationInstanceConfigurationId", "workflowIds"]
        }""";

    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public SetEmbeddedMcpIntegrationInstanceConfigurationWorkflowsToolCallback(
        EmbeddedMcpServerFacade embeddedMcpServerFacade,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        McpIntegrationInstanceConfigurationFacade mcpIntegrationInstanceConfigurationFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.mcpIntegrationInstanceConfigurationFacade = mcpIntegrationInstanceConfigurationFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        long integrationInstanceConfigurationId = requireLong(inputNode, "integrationInstanceConfigurationId");
        List<String> workflowIds = requireStringList(inputNode, "workflowIds");

        IntegrationInstanceConfigurationDTO integrationInstanceConfiguration =
            integrationInstanceConfigurationFacade.getIntegrationInstanceConfiguration(
                integrationInstanceConfigurationId);

        if (integrationInstanceConfiguration.environment() != mcpServer.getEnvironment()) {
            throw new IllegalArgumentException(
                "Integration instance configuration " + integrationInstanceConfigurationId +
                    " is not in the environment of MCP server " + mcpServer.getId() + ".");
        }

        McpIntegrationInstanceConfiguration existingLink = fetchLink(mcpServer, integrationInstanceConfigurationId);

        McpIntegrationInstanceConfiguration link;

        if (existingLink == null) {
            link = mcpIntegrationInstanceConfigurationFacade.createMcpIntegrationInstanceConfiguration(
                mcpServer.getId(), integrationInstanceConfigurationId, workflowIds);
        } else {
            link = mcpIntegrationInstanceConfigurationFacade.updateMcpIntegrationInstanceConfiguration(
                existingLink.getId(), workflowIds);
        }

        return new IntegrationInstanceConfigurationWorkflowsSet(
            link.getId(), integrationInstanceConfigurationId, workflowIds, existingLink == null);
    }

    private @Nullable McpIntegrationInstanceConfiguration fetchLink(
        McpServer mcpServer, long integrationInstanceConfigurationId) {

        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationFacade.getMcpServerMcpIntegrationInstanceConfigurations(
                mcpServer.getId());

        for (McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration : mcpIntegrationInstanceConfigurations) {
            Long linkedIntegrationInstanceConfigurationId =
                mcpIntegrationInstanceConfiguration.getIntegrationInstanceConfigurationId();

            if (Objects.equals(linkedIntegrationInstanceConfigurationId, integrationInstanceConfigurationId)) {
                return mcpIntegrationInstanceConfiguration;
            }
        }

        return null;
    }

    public record IntegrationInstanceConfigurationWorkflowsSet(
        @Nullable Long mcpIntegrationInstanceConfigurationId, long integrationInstanceConfigurationId,
        List<String> workflowIds, boolean created) {

        public IntegrationInstanceConfigurationWorkflowsSet {
            workflowIds = List.copyOf(workflowIds);
        }
    }
}
