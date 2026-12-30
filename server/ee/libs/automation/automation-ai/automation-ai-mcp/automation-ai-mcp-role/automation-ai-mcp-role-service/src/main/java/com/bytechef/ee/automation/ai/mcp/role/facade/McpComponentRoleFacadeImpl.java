/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.facade;

import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.ee.automation.ai.mcp.role.dto.McpComponentRequiredRolesDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.McpRequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import com.bytechef.ee.automation.ai.mcp.role.exception.McpComponentRoleErrorType;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.domain.CustomRole;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.CustomRoleService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class McpComponentRoleFacadeImpl implements McpComponentRoleFacade {

    private static final String MCP_VIEW = "MCP_VIEW";

    private final CustomRoleService customRoleService;
    private final McpComponentRoleService mcpComponentRoleService;
    private final McpComponentService mcpComponentService;
    private final McpServerService mcpServerService;
    private final WorkspaceMcpServerService workspaceMcpServerService;

    @SuppressFBWarnings("EI")
    public McpComponentRoleFacadeImpl(
        CustomRoleService customRoleService, McpComponentRoleService mcpComponentRoleService,
        McpComponentService mcpComponentService, McpServerService mcpServerService,
        WorkspaceMcpServerService workspaceMcpServerService) {

        this.customRoleService = customRoleService;
        this.mcpComponentRoleService = mcpComponentRoleService;
        this.mcpComponentService = mcpComponentService;
        this.mcpServerService = mcpServerService;
        this.workspaceMcpServerService = workspaceMcpServerService;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    @Transactional(readOnly = true)
    public List<McpComponentRequiredRolesDTO> getMcpServerRequiredRoles(long mcpServerId) {
        checkAutomationMcpServer(mcpServerId);

        List<Long> mcpComponentIds = mcpComponentService.getMcpServerMcpComponents(mcpServerId)
            .stream()
            .map(McpComponent::getId)
            .toList();

        Map<Long, List<RequiredRoleDTO>> requiredRoles = mcpComponentRoleService.getRequiredRoles(mcpComponentIds);
        Map<Long, CustomRole> customRoles = getCustomRoles(mcpServerId);

        return mcpComponentIds.stream()
            .map(
                mcpComponentId -> toMcpComponentRequiredRoles(
                    mcpComponentId, requiredRoles.getOrDefault(mcpComponentId, List.of()), customRoles))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'WORKSPACE_MEMBER_MANAGE')")
    public McpComponentRequiredRolesDTO updateRequiredRoles(long mcpComponentId, List<RequiredRoleDTO> requiredRoles) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpComponentId);

        long mcpServerId = mcpComponent.getMcpServerId();

        checkAutomationMcpServer(mcpServerId);

        Map<Long, CustomRole> customRoles = getCustomRoles(mcpServerId);

        for (RequiredRoleDTO requiredRole : requiredRoles) {
            checkCustomRole(requiredRole, customRoles);
        }

        RequiredRolesChangeDTO requiredRolesChange = mcpComponentRoleService.updateRequiredRoles(
            mcpComponentId, requiredRoles);

        return toMcpComponentRequiredRoles(mcpComponentId, requiredRolesChange.currentRoles(), customRoles);
    }

    private void checkAutomationMcpServer(long mcpServerId) {
        boolean automationMcpServer = mcpServerService.fetchMcpServer(mcpServerId)
            .map(McpServer::getType)
            .filter(type -> type == PlatformType.AUTOMATION)
            .isPresent();

        if (!automationMcpServer) {
            throw new ConfigurationException(
                "Required roles are available only for the MCP servers of a workspace",
                McpComponentRoleErrorType.MCP_SERVER_NOT_SUPPORTED);
        }
    }

    private static void checkCustomRole(RequiredRoleDTO requiredRole, Map<Long, CustomRole> customRoles) {
        Long customRoleId = requiredRole.customRoleId();

        if (customRoleId == null) {
            return;
        }

        CustomRole customRole = customRoles.get(customRoleId);

        if (customRole == null) {
            throw new ConfigurationException(
                "Custom role with id " + customRoleId + " does not exist",
                McpComponentRoleErrorType.CUSTOM_ROLE_NOT_FOUND);
        }

        if (!isConnectable(customRole)) {
            throw new ConfigurationException(
                "Custom role '" + customRole.getName() + "' cannot connect to MCP servers because it does not have " +
                    "the MCP_VIEW permission",
                McpComponentRoleErrorType.CUSTOM_ROLE_CANNOT_CONNECT);
        }
    }

    private Map<Long, CustomRole> getCustomRoles(long mcpServerId) {
        Long workspaceId = workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)
            .orElse(null);

        return customRoleService.getCustomRoles(workspaceId)
            .stream()
            .collect(Collectors.toMap(CustomRole::getId, Function.identity()));
    }

    private static boolean isConnectable(CustomRole customRole) {
        Set<String> scopeNames = customRole.getScopeNames();

        return scopeNames.contains(MCP_VIEW);
    }

    private static McpComponentRequiredRolesDTO toMcpComponentRequiredRoles(
        long mcpComponentId, List<RequiredRoleDTO> requiredRoles, Map<Long, CustomRole> customRoles) {

        return new McpComponentRequiredRolesDTO(
            mcpComponentId,
            requiredRoles.stream()
                .map(requiredRole -> toMcpRequiredRole(requiredRole, customRoles))
                .toList());
    }

    private static McpRequiredRoleDTO toMcpRequiredRole(
        RequiredRoleDTO requiredRole, Map<Long, CustomRole> customRoles) {

        WorkspaceRole workspaceRole = requiredRole.workspaceRole();

        if (workspaceRole != null) {
            String name = StringUtils.capitalize(StringUtils.lowerCase(workspaceRole.name()));

            return new McpRequiredRoleDTO(workspaceRole, null, name, true);
        }

        CustomRole customRole = Objects.requireNonNull(customRoles.get(requiredRole.customRoleId()));

        return new McpRequiredRoleDTO(null, customRole.getId(), customRole.getName(), isConnectable(customRole));
    }
}
