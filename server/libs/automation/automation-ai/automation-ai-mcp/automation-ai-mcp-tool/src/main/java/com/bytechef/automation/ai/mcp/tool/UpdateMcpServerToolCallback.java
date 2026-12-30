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

package com.bytechef.automation.ai.mcp.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.facade.McpProjectFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.mcp.domain.McpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class UpdateMcpServerToolCallback implements ToolCallback {

    static final String TOOL_NAME = "updateMcpServer";

    private static final String DESCRIPTION = """
        Update an existing MCP server's name and/or enabled state. Supply mcpServerId (numeric, from
        listMcpServers). At least one of name or enabled must be supplied; fields you omit are left
        unchanged. Use enabled=true to bring a server online or enabled=false to take it offline. Returns
        {mcpServerId, name, enabled} reflecting the post-update values.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "mcpServerId": {"type": "integer", "description": "Numeric MCP server id from listMcpServers"},
                    "name": {"type": "string", "description": "New server name (optional; leave omitted to keep)"},
                    "enabled": {"type": "boolean", "description": "New enabled state (optional; leave omitted to keep)"}
                },
                "required": ["mcpServerId"]
            }""";

    private final McpProjectFacade mcpProjectFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final WorkspaceMcpServerFacade workspaceMcpServerFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateMcpServerToolCallback(
        McpProjectFacade mcpProjectFacade, ProjectDeploymentFacade projectDeploymentFacade,
        WorkspaceMcpServerFacade workspaceMcpServerFacade) {

        this.mcpProjectFacade = mcpProjectFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.workspaceMcpServerFacade = workspaceMcpServerFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            UpdateMcpServerInput input = JsonUtils.read(toolInput, UpdateMcpServerInput.class);

            String mcpServerIdString = input.mcpServerId();

            if (mcpServerIdString == null || mcpServerIdString.isBlank()) {
                return toolError("mcpServerId is required");
            }

            String name = input.name();

            boolean nameSupplied = name != null && !name.isBlank();
            boolean enabledSupplied = input.enabled() != null;

            if (!nameSupplied && !enabledSupplied) {
                return toolError("Supply at least one of name or enabled to update");
            }

            long mcpServerId;

            try {
                mcpServerId = Long.parseLong(mcpServerIdString);
            } catch (NumberFormatException exception) {
                return toolError("Invalid mcpServerId: must be a numeric id");
            }

            McpServer updated;

            try {
                Map<Long, Integer> projectVersions = new HashMap<>();

                if (Boolean.TRUE.equals(input.enabled())) {
                    Optional<String> approvalLockReasonOptional = fetchApprovalLockReason(
                        mcpServerId, projectVersions);

                    if (approvalLockReasonOptional.isPresent()) {
                        return toolError(approvalLockReasonOptional.get());
                    }
                }

                updated = workspaceMcpServerFacade.updateWorkspaceMcpServer(
                    mcpServerId, nameSupplied ? name : null, input.enabled(), projectVersions);
            } catch (NoSuchElementException exception) {
                return toolError("MCP server " + mcpServerId + " not found. Check the id with listMcpServers.");
            }

            return writeResult(
                new UpdateMcpServerOutput(updated.getId(), updated.getName(), updated.isEnabled()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(UpdateMcpServerToolCallback.class, TOOL_NAME, exception);
        }
    }

    private Optional<String> fetchApprovalLockReason(long mcpServerId, Map<Long, Integer> projectVersions) {
        McpServer mcpServer = workspaceMcpServerFacade.getWorkspaceMcpServer(mcpServerId);

        for (McpProject mcpProject : mcpProjectFacade.getMcpServerMcpProjects(mcpServerId)) {
            Long projectDeploymentId = mcpProject.getProjectDeploymentId();

            ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

            int projectVersion = projectDeployment.projectVersion();

            projectVersions.put(projectDeploymentId, projectVersion);

            Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                projectDeployment.projectId(), mcpServer.getEnvironment(), projectVersion);

            if (approvalLockReasonOptional.isPresent()) {
                return approvalLockReasonOptional;
            }
        }

        return Optional.empty();
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record UpdateMcpServerInput(String mcpServerId, @Nullable String name, @Nullable Boolean enabled) {
    }

    public record UpdateMcpServerOutput(long mcpServerId, String name, boolean enabled) {
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(UpdateMcpServerToolCallback.class, TOOL_NAME, exception);
        }
    }
}
