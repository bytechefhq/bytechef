/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.mcp.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.mcp.tool.McpServerToolCallbacksFactory;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class McpServerMcpContributorConfiguration {

    private static final Set<String> MCP_SERVER_TOOL_NAMES = Set.of(
        "listMcpServers", "createMcpServer", "updateMcpServer", "createMcpProject");

    private static final Set<String> WORKSPACE_SCOPED_MCP_TOOL_NAMES = Set.of("listMcpServers", "createMcpServer");

    @Bean
    McpServerToolCallbackContributor mcpServerCrudMcpContributor(
        ObjectProvider<McpServerToolCallbacksFactory> mcpServerToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.containsAll(MCP_SERVER_TOOL_NAMES)) {
                    return List.of();
                }

                return List.of(mcpServerInstructions(toolNames));
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                McpServerToolCallbacksFactory mcpServerToolCallbacksFactory = mcpServerToolCallbacksFactoryProvider
                    .getIfAvailable();

                if (mcpServerToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : mcpServerToolCallbacksFactory.writeToolCallbacks()) {
                    String name = toolCallback.getToolDefinition()
                        .name();

                    if (!MCP_SERVER_TOOL_NAMES.contains(name)) {
                        continue;
                    }

                    toolCallbacks.add(
                        WORKSPACE_SCOPED_MCP_TOOL_NAMES.contains(name)
                            ? new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade)
                            : toolCallback);
                }

                return toolCallbacks;
            }
        };
    }

    static String mcpServerInstructions(Set<String> names) {
        StringBuilder sb = new StringBuilder();

        sb.append(
            """
                To expose workflows over MCP: createMcpServer(name, environment, enabled?), leaving enabled \
                unset or false, since a server with any unmapped attached workflow cannot be enabled; then \
                createMcpProject(mcpServerId, projectId, projectVersion, workflowIds) to attach a published \
                project version's workflows (the server must already exist); then\s""");

        if (names.contains("configureMcpServer")) {
            sb.append(
                """
                    configureMcpServer(mcpServerId) to synthesize each attached workflow's tool mapping (tool \
                    name, tool description, fromAi(...) input expressions); then updateMcpServer(mcpServerId, \
                    enabled=true) to bring it online. That last call FAILS with a typed error naming the \
                    still-unmapped workflows if any attached workflow lacks a toolName or a required fromAi \
                    mapping; that is the enable-guard working as intended, not a bug, so call \
                    configureMcpServer again and retry. listMcpServers resolves a user-named server to its \
                    numeric id. configureMcpServer never creates the server, attaches workflows to it, or \
                    enables it; those are the flat tools above.""");
        } else {
            sb.append(
                """
                    set each attached workflow's tool mapping (tool name, tool description, fromAi(...) input \
                    expressions) in the ByteChef UI before enabling; then updateMcpServer(mcpServerId, \
                    enabled=true) to bring it online. That last call FAILS with a typed error naming the \
                    still-unmapped workflows if any attached workflow lacks a toolName or a required fromAi \
                    mapping; that is the enable-guard working as intended, not a bug. listMcpServers resolves a \
                    user-named server to its numeric id.""");
        }

        return sb.toString();
    }
}
