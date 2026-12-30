/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.authorization;

import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.ExternalIssuerAuthentication;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceRoleMcpToolAuthorizer implements McpToolAuthorizer {

    private final AuthorityService authorityService;
    private final McpComponentRoleService mcpComponentRoleService;
    private final PermissionService permissionService;
    private final UserService userService;
    private final WorkspaceMcpServerService workspaceMcpServerService;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public WorkspaceRoleMcpToolAuthorizer(
        AuthorityService authorityService, McpComponentRoleService mcpComponentRoleService,
        PermissionService permissionService, UserService userService,
        WorkspaceMcpServerService workspaceMcpServerService, WorkspaceUserService workspaceUserService) {

        this.authorityService = authorityService;
        this.mcpComponentRoleService = mcpComponentRoleService;
        this.permissionService = permissionService;
        this.userService = userService;
        this.workspaceMcpServerService = workspaceMcpServerService;
        this.workspaceUserService = workspaceUserService;
    }

    @Override
    public McpToolAuthorization authorize(McpServer mcpServer, List<McpComponent> mcpComponents) {
        Optional<User> userOptional = SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userService::fetchUserByLogin)
            .filter(User::isActivated);

        if (userOptional.isEmpty()) {
            return McpToolAuthorization.none();
        }

        User user = userOptional.get();

        if (isTenantAdmin(user)) {
            return new McpToolAuthorization(Set.of(), true);
        }

        Optional<WorkspaceUser> workspaceUserOptional = workspaceMcpServerService
            .fetchMcpServerWorkspaceId(mcpServer.getId())
            .flatMap(
                workspaceId -> workspaceUserService.fetchWorkspaceUser(
                    user.getId(), workspaceId, mcpServer.getEnvironment()));

        if (workspaceUserOptional.isEmpty()) {
            return McpToolAuthorization.none();
        }

        WorkspaceUser workspaceUser = workspaceUserOptional.get();

        Set<Long> mcpComponentIds = mcpComponents.stream()
            .map(McpComponent::getId)
            .collect(Collectors.toSet());

        Map<Long, List<RequiredRoleDTO>> requiredRoles = mcpComponentRoleService.getRequiredRoles(mcpComponentIds);

        Set<Long> authorizedMcpComponentIds = mcpComponentIds.stream()
            .filter(
                mcpComponentId -> isAuthorized(workspaceUser, requiredRoles.getOrDefault(mcpComponentId, List.of())))
            .collect(Collectors.toSet());

        return new McpToolAuthorization(authorizedMcpComponentIds, false);
    }

    private static boolean isAuthorized(WorkspaceUser workspaceUser, List<RequiredRoleDTO> requiredRoles) {
        return requiredRoles.stream()
            .anyMatch(requiredRole -> isAuthorized(workspaceUser, requiredRole));
    }

    private static boolean isAuthorized(WorkspaceUser workspaceUser, RequiredRoleDTO requiredRole) {
        WorkspaceRole requiredWorkspaceRole = requiredRole.workspaceRole();

        if (requiredWorkspaceRole == null) {
            return Objects.equals(requiredRole.customRoleId(), workspaceUser.getCustomRoleId());
        }

        Integer workspaceRoleOrdinal = workspaceUser.getWorkspaceRole();

        if (workspaceRoleOrdinal == null) {
            return false;
        }

        WorkspaceRole workspaceRole = WorkspaceRole.values()[workspaceRoleOrdinal];

        return workspaceRole.hasAtLeast(requiredWorkspaceRole);
    }

    private boolean isTenantAdmin(User user) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (!(authentication instanceof ExternalIssuerAuthentication)) {
            return permissionService.isTenantAdmin();
        }

        return user.getAuthorityIds()
            .stream()
            .map(authorityService::fetchAuthority)
            .flatMap(Optional::stream)
            .map(Authority::getName)
            .anyMatch(AuthorityConstants.ADMIN::equals);
    }
}
