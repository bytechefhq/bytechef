/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool;

import com.bytechef.ee.embedded.ai.mcp.facade.EmbeddedMcpServerFacade;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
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
public class GetEmbeddedMcpServerToolCallback extends AbstractEmbeddedMcpServerToolCallback {

    static final String TOOL_NAME = "getEmbeddedMcpServer";

    private static final String DESCRIPTION = """
        Get one Embedded MCP server of the current environment by its id. Returns {server: {id, name, environment,
        enabled, enforceToolAuthorization, authenticationRequired}, components}; each component is {id,
        componentName, componentVersion, integrationId, requiredAuthorities, tools}, and each tool is {id, name,
        enabled, parameters}. The server's secret key is never returned.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "mcpServerId": {"type": "integer", "description": "The id of the Embedded MCP server."}
            },
            "required": ["mcpServerId"]
        }""";

    private final EmbeddedMcpServerFacade embeddedMcpServerFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetEmbeddedMcpServerToolCallback(EmbeddedMcpServerFacade embeddedMcpServerFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, embeddedMcpServerFacade);

        this.embeddedMcpServerFacade = embeddedMcpServerFacade;
    }

    @Override
    protected Object execute(McpServer mcpServer, ObjectNode inputNode) {
        List<ComponentDetail> components = new ArrayList<>();

        List<McpComponent> mcpComponents = embeddedMcpServerFacade.getEmbeddedMcpServerMcpComponents(
            mcpServer.getId());

        for (McpComponent mcpComponent : mcpComponents) {
            List<ToolDetail> tools = embeddedMcpServerFacade.getEmbeddedMcpComponentMcpTools(mcpComponent.getId())
                .stream()
                .map(ToolDetail::of)
                .toList();

            components.add(
                new ComponentDetail(
                    mcpComponent.getId(), mcpComponent.getComponentName(), mcpComponent.getComponentVersion(),
                    embeddedMcpServerFacade.fetchEmbeddedMcpComponentIntegrationId(mcpComponent.getId()),
                    mcpComponent.getRequiredAuthorities(), tools));
        }

        return new EmbeddedMcpServerDetail(EmbeddedMcpServerInfo.of(mcpServer), components);
    }

    public record EmbeddedMcpServerDetail(EmbeddedMcpServerInfo server, List<ComponentDetail> components) {

        public EmbeddedMcpServerDetail {
            components = List.copyOf(components);
        }
    }

    public record ComponentDetail(
        @Nullable Long id, String componentName, int componentVersion, @Nullable Long integrationId,
        @Nullable Set<String> requiredAuthorities, List<ToolDetail> tools) {

        public ComponentDetail {
            requiredAuthorities = requiredAuthorities == null ? Set.of() : Set.copyOf(requiredAuthorities);
            tools = List.copyOf(tools);
        }
    }

    @SuppressFBWarnings("EI")
    public record ToolDetail(@Nullable Long id, String name, boolean enabled, @Nullable Map<String, ?> parameters) {

        static ToolDetail of(McpTool mcpTool) {
            return new ToolDetail(mcpTool.getId(), mcpTool.getName(), mcpTool.isEnabled(), mcpTool.getParameters());
        }
    }
}
