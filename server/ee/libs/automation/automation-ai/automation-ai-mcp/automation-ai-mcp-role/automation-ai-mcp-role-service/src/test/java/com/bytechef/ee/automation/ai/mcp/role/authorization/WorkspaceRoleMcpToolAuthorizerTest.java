/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer.McpToolAuthorization;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.service.McpComponentRoleService;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.security.web.authentication.ExternalIssuerAuthentication;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceRoleMcpToolAuthorizerTest {

    private static final long ADMIN_AUTHORITY_ID = 1L;
    private static final long MCP_COMPONENT_ID = 20L;
    private static final long MCP_SERVER_ID = 10L;
    private static final long USER_ID = 5L;
    private static final long WORKSPACE_ID = 30L;

    private final AuthorityService authorityService = mock(AuthorityService.class);
    private final McpComponentRoleService mcpComponentRoleService = mock(McpComponentRoleService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);
    private final WorkspaceUserService workspaceUserService = mock(WorkspaceUserService.class);
    private final WorkspaceRoleMcpToolAuthorizer authorizer = new WorkspaceRoleMcpToolAuthorizer(
        authorityService, mcpComponentRoleService, permissionService, userService, workspaceMcpServerService,
        workspaceUserService);

    @BeforeEach
    void beforeEach() {
        Authority authority = new Authority();

        authority.setId(ADMIN_AUTHORITY_ID);
        authority.setName("ROLE_ADMIN");

        when(authorityService.fetchAuthority(ADMIN_AUTHORITY_ID)).thenReturn(Optional.of(authority));
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(MCP_SERVER_ID)).thenReturn(Optional.of(WORKSPACE_ID));

        givenUser(true, List.of());
        givenAuthentication(new UsernamePasswordAuthenticationToken("member", "n/a", List.of()));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "ADMIN, ADMIN, true", "EDITOR, ADMIN, false", "VIEWER, ADMIN, false", "ADMIN, EDITOR, true",
        "EDITOR, EDITOR, true", "VIEWER, EDITOR, false", "ADMIN, VIEWER, true", "EDITOR, VIEWER, true",
        "VIEWER, VIEWER, true"
    })
    void testBuiltInRoleIncludesTheRolesBelowIt(
        WorkspaceRole callerRole, WorkspaceRole requiredRole, boolean authorized) {

        givenMembership(WorkspaceUser.forRole(USER_ID, WORKSPACE_ID, callerRole));
        givenRequiredRoles(RequiredRoleDTO.of(requiredRole));

        assertAuthorized(authorized);
    }

    @Test
    void testCustomRoleMatchesOnlyItself() {
        givenMembership(WorkspaceUser.forCustomRole(USER_ID, WORKSPACE_ID, 7L));

        givenRequiredRoles(RequiredRoleDTO.ofCustomRole(7L));
        assertAuthorized(true);

        givenRequiredRoles(RequiredRoleDTO.ofCustomRole(8L));
        assertAuthorized(false);

        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.VIEWER));
        assertAuthorized(false);
    }

    @Test
    void testBuiltInRoleDoesNotMatchACustomRole() {
        givenMembership(WorkspaceUser.forRole(USER_ID, WORKSPACE_ID, WorkspaceRole.ADMIN));
        givenRequiredRoles(RequiredRoleDTO.ofCustomRole(7L));

        assertAuthorized(false);
    }

    @Test
    void testAnyOfSeveralRequiredRolesIsEnough() {
        givenMembership(WorkspaceUser.forCustomRole(USER_ID, WORKSPACE_ID, 7L));
        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.ADMIN), RequiredRoleDTO.ofCustomRole(7L));

        assertAuthorized(true);
    }

    @Test
    void testComponentWithoutRolesIsHiddenFromAMember() {
        givenMembership(WorkspaceUser.forRole(USER_ID, WORKSPACE_ID, WorkspaceRole.ADMIN));

        assertAuthorized(false);
    }

    @Test
    void testTenantAdminIsUnrestricted() {
        when(permissionService.isTenantAdmin()).thenReturn(true);

        assertThat(authorize().unrestricted()).isTrue();
    }

    @Test
    void testExternalTokenWithAStaticAdminAuthorityIsNotATenantAdmin() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        givenAuthentication(new ExternalAuthenticationToken());

        assertAuthorized(false);
    }

    @Test
    void testExternalTokenOfAnAdminUserIsUnrestricted() {
        givenUser(true, List.of(ADMIN_AUTHORITY_ID));
        givenAuthentication(new ExternalAuthenticationToken());

        assertThat(authorize().unrestricted()).isTrue();
    }

    @Test
    void testDeactivatedUserGetsNothing() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        givenUser(false, List.of(ADMIN_AUTHORITY_ID));
        givenMembership(WorkspaceUser.forRole(USER_ID, WORKSPACE_ID, WorkspaceRole.ADMIN));
        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.VIEWER));

        assertAuthorized(false);

        givenAuthentication(new ExternalAuthenticationToken());

        assertAuthorized(false);
    }

    @Test
    void testUnknownUserGetsNothing() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(userService.fetchUserByLogin("member")).thenReturn(Optional.empty());

        assertAuthorized(false);
    }

    @Test
    void testAnonymousCallerGetsNothing() {
        givenAuthentication(
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.VIEWER));

        assertAuthorized(false);
    }

    @Test
    void testRoleIsLookedUpInTheEnvironmentOfTheServer() {
        when(workspaceUserService.fetchWorkspaceUser(USER_ID, WORKSPACE_ID, Environment.DEVELOPMENT))
            .thenReturn(Optional.of(WorkspaceUser.forRole(USER_ID, WORKSPACE_ID, WorkspaceRole.ADMIN)));
        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.VIEWER));

        assertAuthorized(false);
    }

    @Test
    void testServerWithoutAWorkspaceShowsNothing() {
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(MCP_SERVER_ID)).thenReturn(Optional.empty());
        givenRequiredRoles(RequiredRoleDTO.of(WorkspaceRole.VIEWER));

        assertAuthorized(false);
    }

    @Test
    void testFailedLookupIsNotSwallowed() {
        when(workspaceUserService.fetchWorkspaceUser(USER_ID, WORKSPACE_ID, Environment.PRODUCTION))
            .thenThrow(new IllegalStateException("database is down"));

        assertThatThrownBy(this::authorize).isInstanceOf(IllegalStateException.class);
    }

    private void assertAuthorized(boolean authorized) {
        assertThat(authorize()).isEqualTo(
            new McpToolAuthorization(authorized ? Set.of(MCP_COMPONENT_ID) : Set.of(), false));
    }

    private McpToolAuthorization authorize() {
        McpServer mcpServer = new McpServer("server", PlatformType.AUTOMATION, Environment.PRODUCTION);

        mcpServer.setId(MCP_SERVER_ID);

        McpComponent mcpComponent = new McpComponent();

        mcpComponent.setId(MCP_COMPONENT_ID);

        return authorizer.authorize(mcpServer, List.of(mcpComponent));
    }

    private static void givenAuthentication(Authentication authentication) {
        SecurityContextHolder.getContext()
            .setAuthentication(authentication);
    }

    private void givenMembership(WorkspaceUser workspaceUser) {
        when(workspaceUserService.fetchWorkspaceUser(USER_ID, WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(Optional.of(workspaceUser));
    }

    private void givenRequiredRoles(RequiredRoleDTO... requiredRoles) {
        when(mcpComponentRoleService.getRequiredRoles(Set.of(MCP_COMPONENT_ID)))
            .thenReturn(Map.of(MCP_COMPONENT_ID, List.of(requiredRoles)));
    }

    private void givenUser(boolean activated, List<Long> authorityIds) {
        User user = new User();

        user.setActivated(activated);
        user.setAuthorityIds(authorityIds);
        user.setId(USER_ID);
        user.setLogin("member");

        when(userService.fetchUserByLogin("member")).thenReturn(Optional.of(user));
    }

    private static class ExternalAuthenticationToken extends UsernamePasswordAuthenticationToken
        implements ExternalIssuerAuthentication {

        ExternalAuthenticationToken() {
            super("member", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        }
    }
}
