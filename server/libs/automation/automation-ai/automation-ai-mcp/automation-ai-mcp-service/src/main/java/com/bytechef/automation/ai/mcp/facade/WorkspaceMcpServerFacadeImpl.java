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

package com.bytechef.automation.ai.mcp.facade;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.WorkspaceMcpServer;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.audit.McpToolAuditEvents;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpServerAccessFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of the {@link WorkspaceMcpServerFacade} interface that handles workspace MCP server operations.
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
public class WorkspaceMcpServerFacadeImpl implements WorkspaceMcpServerFacade {

    private final McpComponentService mcpComponentService;
    private final McpProjectFacade mcpProjectFacade;
    private final McpServerService mcpServerService;
    private final McpToolService mcpToolService;
    private final ProjectDeploymentService projectDeploymentService;
    private final TagService tagService;
    private final WorkspaceMcpServerService workspaceMcpServerService;
    private final McpServerAccessFacade mcpServerAccessFacade;
    private final McpProjectAccessFacade mcpProjectAccessFacade;

    @SuppressFBWarnings("EI")
    public WorkspaceMcpServerFacadeImpl(
        McpComponentService mcpComponentService, McpProjectFacade mcpProjectFacade, McpServerService mcpServerService,
        McpToolService mcpToolService, ProjectDeploymentService projectDeploymentService, TagService tagService,
        WorkspaceMcpServerService workspaceMcpServerService, McpServerAccessFacade mcpServerAccessFacade,
        McpProjectAccessFacade mcpProjectAccessFacade) {

        this.mcpComponentService = mcpComponentService;
        this.mcpProjectFacade = mcpProjectFacade;
        this.mcpServerService = mcpServerService;
        this.mcpToolService = mcpToolService;
        this.projectDeploymentService = projectDeploymentService;
        this.tagService = tagService;
        this.workspaceMcpServerService = workspaceMcpServerService;
        this.mcpServerAccessFacade = mcpServerAccessFacade;
        this.mcpProjectAccessFacade = mcpProjectAccessFacade;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'MCP_VIEW')")
    public List<McpProject> getWorkspaceMcpProjects(Long workspaceId) {
        Set<Long> mcpServerIds = workspaceMcpServerService.getWorkspaceMcpServers(workspaceId)
            .stream()
            .map(WorkspaceMcpServer::getMcpServerId)
            .collect(Collectors.toSet());

        return mcpServerIds.stream()
            .flatMap(mcpServerId -> mcpProjectAccessFacade.getMcpServerMcpProjects(mcpServerId)
                .stream())
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'MCP_VIEW')")
    public List<McpServer> getWorkspaceMcpServers(Long workspaceId) {
        List<WorkspaceMcpServer> workspaceMcpServers = workspaceMcpServerService.getWorkspaceMcpServers(workspaceId);

        return workspaceMcpServers.stream()
            .map(workspaceMcpServer -> mcpServerAccessFacade.getMcpServer(workspaceMcpServer.getMcpServerId()))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public McpServer getWorkspaceMcpServer(long mcpServerId) {
        return mcpServerService.getMcpServer(mcpServerId);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'MCP_VIEW')")
    public List<Tag> getWorkspaceMcpServerTags(Long workspaceId) {
        List<Long> tagIds = workspaceMcpServerService.getWorkspaceMcpServers(workspaceId)
            .stream()
            .map(workspaceMcpServer -> mcpServerAccessFacade.getMcpServer(workspaceMcpServer.getMcpServerId()))
            .flatMap(mcpServer -> CollectionUtils.stream(mcpServer.getTagIds()))
            .distinct()
            .toList();

        if (tagIds.isEmpty()) {
            return List.of();
        }

        return tagService.getTags(tagIds);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'MCP_CREATE', #environment)")
    public McpServer createWorkspaceMcpServer(
        String name, PlatformType type, Environment environment, Boolean enabled, Boolean authenticationRequired,
        Long workspaceId) {

        return createWorkspaceMcpServer(
            name, type, environment, enabled, authenticationRequired, null, workspaceId, null);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'MCP_CREATE')")
    public McpServer createWorkspaceMcpServer(
        String name, PlatformType type, Environment environment, Boolean enabled, Boolean authenticationRequired,
        Boolean enforceToolAuthorization, Long workspaceId, @Nullable UUID uuid) {

        if (type != PlatformType.AUTOMATION) {
            throw new IllegalArgumentException("Workspace MCP servers must be automation MCP servers: " + type);
        }

        McpServer mcpServer = new McpServer(name, type, environment);

        if (enabled != null) {
            mcpServer.setEnabled(enabled);
        }

        if (authenticationRequired != null) {
            mcpServer.setAuthenticationRequired(authenticationRequired);
        }

        if (enforceToolAuthorization != null) {
            mcpServer.setEnforceToolAuthorization(enforceToolAuthorization);
        }

        if (uuid != null) {
            mcpServer.setUuid(uuid);
        }

        mcpServer = mcpServerService.create(mcpServer);

        workspaceMcpServerService.assignMcpServerToWorkspace(mcpServer.getId(), workspaceId);

        return mcpServer;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpServer updateWorkspaceMcpServer(
        Long mcpServerId, String name, Boolean enabled, Map<Long, Integer> projectVersions) {

        for (Map.Entry<Long, Integer> entry : projectVersions.entrySet()) {
            projectDeploymentService.confirmProjectVersion(entry.getKey(), entry.getValue());
        }

        return mcpServerService.update(mcpServerId, name, enabled);
    }

    @Override
    @Audited(event = McpToolAuditEvents.MCP_TOOL_ENABLED_UPDATED, data = {
        @AuditData(key = "mcpToolId", value = "#mcpToolId"),
        @AuditData(key = "mcpComponentId", value = "#result?.mcpComponentId"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasPermission(#mcpToolId, 'McpTool', 'MCP_EDIT')")
    public McpTool updateWorkspaceMcpToolEnabled(long mcpToolId, boolean enabled) {
        getAutomationMcpTool(mcpToolId);

        mcpToolService.updateEnabled(mcpToolId, enabled);

        return getAutomationMcpTool(mcpToolId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_DELETE')")
    public void deleteWorkspaceMcpServer(Long mcpServerId) {
        for (McpProject mcpProject : mcpProjectAccessFacade.getMcpServerMcpProjects(mcpServerId)) {
            mcpProjectFacade.deleteMcpProject(mcpProject.getId());
        }

        mcpServerService.delete(mcpServerId);
    }

    private McpTool getAutomationMcpTool(long mcpToolId) {
        McpTool mcpTool = mcpServerAccessFacade.fetchMcpTool(mcpToolId)
            .orElseThrow(() -> new IllegalArgumentException("MCP tool not found: " + mcpToolId));

        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpTool.getMcpComponentId());

        McpServer mcpServer = mcpServerAccessFacade.getMcpServer(mcpComponent.getMcpServerId());

        if (mcpServer.getType() != PlatformType.AUTOMATION) {
            throw new IllegalArgumentException(
                "MCP server %s is not an automation MCP server".formatted(mcpComponent.getMcpServerId()));
        }

        return mcpTool;
    }
}
