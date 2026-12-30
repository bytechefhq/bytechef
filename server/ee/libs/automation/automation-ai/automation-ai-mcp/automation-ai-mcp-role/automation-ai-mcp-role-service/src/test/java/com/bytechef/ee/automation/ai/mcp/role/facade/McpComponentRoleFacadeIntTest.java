/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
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
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = McpComponentRoleFacadeIntTest.McpComponentRoleFacadeIntTestConfiguration.class,
    properties = "bytechef.edition=ee")
class McpComponentRoleFacadeIntTest {

    private static final long CUSTOM_ROLE_ID = 7;
    private static final long MCP_COMPONENT_ID = 10;
    private static final long MCP_SERVER_ID = 1;
    private static final long OTHER_MCP_COMPONENT_ID = 11;
    private static final long WORKSPACE_ID = 5;

    @MockitoBean
    private CustomRoleService customRoleService;

    @Autowired
    private McpComponentRoleFacade mcpComponentRoleFacade;

    @MockitoBean
    private McpComponentRoleService mcpComponentRoleService;

    @MockitoBean
    private McpComponentService mcpComponentService;

    @MockitoBean
    private McpServerService mcpServerService;

    @Autowired
    private PermissionService permissionService;

    @MockitoBean
    private WorkspaceMcpServerService workspaceMcpServerService;

    @BeforeEach
    void beforeEach() {
        reset(permissionService);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "member", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        McpComponent mcpComponent = createMcpComponent(MCP_COMPONENT_ID);

        when(mcpComponentService.getMcpComponent(MCP_COMPONENT_ID)).thenReturn(mcpComponent);
        when(mcpComponentService.getMcpServerMcpComponents(MCP_SERVER_ID))
            .thenReturn(List.of(mcpComponent, createMcpComponent(OTHER_MCP_COMPONENT_ID)));
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(MCP_SERVER_ID)).thenReturn(Optional.of(WORKSPACE_ID));

        givenMcpServer(PlatformType.AUTOMATION);
        givenCustomRole("MCP_VIEW");
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAnEditorCannotChangeTheRoles() {
        when(permissionService.hasResourceScope(MCP_COMPONENT_ID, "McpComponent", "MCP_EDIT")).thenReturn(true);

        assertThatThrownBy(
            () -> mcpComponentRoleFacade.updateRequiredRoles(
                MCP_COMPONENT_ID, List.of(RequiredRoleDTO.of(WorkspaceRole.EDITOR))))
                    .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(mcpComponentRoleService);
    }

    @Test
    void testAMemberManagerChangesTheRoles() {
        givenMemberManager();

        List<RequiredRoleDTO> requiredRoles = List.of(
            RequiredRoleDTO.of(WorkspaceRole.EDITOR), RequiredRoleDTO.ofCustomRole(CUSTOM_ROLE_ID));

        when(mcpComponentRoleService.updateRequiredRoles(MCP_COMPONENT_ID, requiredRoles))
            .thenReturn(new RequiredRolesChangeDTO(MCP_COMPONENT_ID, List.of(), requiredRoles));

        assertThat(mcpComponentRoleFacade.updateRequiredRoles(MCP_COMPONENT_ID, requiredRoles)).isEqualTo(
            new McpComponentRequiredRolesDTO(
                MCP_COMPONENT_ID,
                List.of(
                    new McpRequiredRoleDTO(WorkspaceRole.EDITOR, null, "Editor", true),
                    new McpRequiredRoleDTO(null, CUSTOM_ROLE_ID, "Finance", true))));
    }

    @Test
    void testAnEmbeddedMcpServerIsRefused() {
        givenMemberManager();
        givenMcpServer(PlatformType.EMBEDDED);

        assertRefused(RequiredRoleDTO.of(WorkspaceRole.VIEWER), McpComponentRoleErrorType.MCP_SERVER_NOT_SUPPORTED);
    }

    @Test
    void testAnUnknownCustomRoleIsRefused() {
        givenMemberManager();

        assertRefused(RequiredRoleDTO.ofCustomRole(99), McpComponentRoleErrorType.CUSTOM_ROLE_NOT_FOUND);
    }

    @Test
    void testACustomRoleThatCannotConnectIsRefused() {
        givenMemberManager();
        givenCustomRole("WORKFLOW_VIEW");

        assertRefused(
            RequiredRoleDTO.ofCustomRole(CUSTOM_ROLE_ID), McpComponentRoleErrorType.CUSTOM_ROLE_CANNOT_CONNECT);
    }

    @Test
    void testReadingNeedsMcpView() {
        assertThatThrownBy(() -> mcpComponentRoleFacade.getMcpServerRequiredRoles(MCP_SERVER_ID))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAViewerReadsTheRolesOfEveryComponent() {
        givenCustomRole("WORKFLOW_VIEW");

        when(permissionService.hasResourceScope(MCP_SERVER_ID, "McpServer", "MCP_VIEW")).thenReturn(true);
        when(mcpComponentRoleService.getRequiredRoles(List.of(MCP_COMPONENT_ID, OTHER_MCP_COMPONENT_ID))).thenReturn(
            Map.of(
                MCP_COMPONENT_ID,
                List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER), RequiredRoleDTO.ofCustomRole(CUSTOM_ROLE_ID))));

        assertThat(mcpComponentRoleFacade.getMcpServerRequiredRoles(MCP_SERVER_ID)).containsExactly(
            new McpComponentRequiredRolesDTO(
                MCP_COMPONENT_ID,
                List.of(
                    new McpRequiredRoleDTO(WorkspaceRole.VIEWER, null, "Viewer", true),
                    new McpRequiredRoleDTO(null, CUSTOM_ROLE_ID, "Finance", false))),
            new McpComponentRequiredRolesDTO(OTHER_MCP_COMPONENT_ID, List.of()));
    }

    private void assertRefused(RequiredRoleDTO requiredRole, McpComponentRoleErrorType errorType) {
        assertThatThrownBy(() -> mcpComponentRoleFacade.updateRequiredRoles(MCP_COMPONENT_ID, List.of(requiredRole)))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(errorType.getErrorKey()));

        verifyNoInteractions(mcpComponentRoleService);
    }

    private static McpComponent createMcpComponent(long id) {
        McpComponent mcpComponent = new McpComponent("stripe", 1, MCP_SERVER_ID, null);

        mcpComponent.setId(id);

        return mcpComponent;
    }

    private void givenCustomRole(String scopeName) {
        CustomRole customRole = new CustomRole("Finance", Set.of(scopeName));

        ReflectionTestUtils.setField(customRole, "id", CUSTOM_ROLE_ID);

        when(customRoleService.getCustomRoles(WORKSPACE_ID)).thenReturn(List.of(customRole));
    }

    private void givenMcpServer(PlatformType type) {
        when(mcpServerService.fetchMcpServer(MCP_SERVER_ID))
            .thenReturn(Optional.of(new McpServer("server", type, Environment.PRODUCTION)));
    }

    private void givenMemberManager() {
        when(permissionService.hasResourceScope(MCP_COMPONENT_ID, "McpComponent", "WORKSPACE_MEMBER_MANAGE"))
            .thenReturn(true);
    }

    @SpringBootConfiguration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import(McpComponentRoleFacadeImpl.class)
    static class McpComponentRoleFacadeIntTestConfiguration {

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}
