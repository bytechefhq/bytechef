/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.facade;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.variable.domain.Variable;
import com.bytechef.ee.platform.variable.domain.VariableScope;
import com.bytechef.ee.platform.variable.service.VariableService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @version ee
 */
@SpringJUnitConfig(WorkspaceVariableFacadeTest.MethodSecurityTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
class WorkspaceVariableFacadeTest {

    private static final long ENVIRONMENT_ID = 0L;
    private static final long VARIABLE_ID = 5L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private VariableService variableService;

    @Autowired
    private WorkspaceVariableFacade workspaceVariableFacade;

    @BeforeEach
    void beforeEach() {
        reset(permissionService, variableService);

        when(variableService.getVariables(VariableScope.workspace(WORKSPACE_ID), ENVIRONMENT_ID))
            .thenReturn(List.of());
        when(variableService.create(any(), anyLong(), anyString(), anyString()))
            .thenReturn(new Variable(1L, "A", "1", 0, null, null, null, null));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "password", "ROLE_USER"));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testNonMemberIsDeniedEverything() {
        assertThatThrownBy(() -> workspaceVariableFacade.getWorkspaceVariables(WORKSPACE_ID, ENVIRONMENT_ID))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceVariableFacade.createWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, "A", "1"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceVariableFacade.updateWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, 1L, "A", "1"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceVariableFacade.deleteWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, 1L))
                .isInstanceOf(AccessDeniedException.class);

        verify(variableService, never()).getVariables(any(), anyLong());
    }

    @Test
    void testViewScopeReadsButCannotChangeVariables() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "VARIABLE_VIEW")).thenReturn(true);

        assertThatCode(() -> workspaceVariableFacade.getWorkspaceVariables(WORKSPACE_ID, ENVIRONMENT_ID))
            .doesNotThrowAnyException();
        assertThatThrownBy(() -> workspaceVariableFacade.createWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, "A", "1"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceVariableFacade.updateWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, VARIABLE_ID, "A", "1"))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceVariableFacade.deleteWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, 1L))
                .isInstanceOf(AccessDeniedException.class);

        verify(variableService, never()).create(any(), anyLong(), anyString(), anyString());
        verify(variableService, never()).update(any(), anyLong(), anyLong(), anyString(), anyString());
        verify(variableService, never()).delete(any(), anyLong(), anyLong());
    }

    @Test
    void testManageScopeChangesVariables() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "VARIABLE_MANAGE")).thenReturn(true);
        when(variableService.update(VariableScope.workspace(WORKSPACE_ID), ENVIRONMENT_ID, VARIABLE_ID, "B", "2"))
            .thenReturn(new Variable(VARIABLE_ID, "B", "2", 0, null, null, null, null));

        assertThatCode(() -> workspaceVariableFacade.createWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, "A", "1"))
                .doesNotThrowAnyException();
        assertThatCode(() -> workspaceVariableFacade.deleteWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, 1L))
                .doesNotThrowAnyException();

        assertThatCode(() -> workspaceVariableFacade.updateWorkspaceVariable(
            WORKSPACE_ID, ENVIRONMENT_ID, VARIABLE_ID, "B", "2"))
                .doesNotThrowAnyException();

        verify(variableService).delete(VariableScope.workspace(WORKSPACE_ID), ENVIRONMENT_ID, 1L);
        verify(variableService).update(
            VariableScope.workspace(WORKSPACE_ID), ENVIRONMENT_ID, VARIABLE_ID, "B", "2");
    }

    @Test
    void testScopeOnAnotherWorkspaceDoesNotGrantAccess() {
        when(permissionService.hasResourceScope(8L, "Workspace", "VARIABLE_VIEW")).thenReturn(true);

        assertThatThrownBy(() -> workspaceVariableFacade.getWorkspaceVariables(WORKSPACE_ID, ENVIRONMENT_ID))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Configuration
    @EnableMethodSecurity
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import(WorkspaceVariableFacadeImpl.class)
    static class MethodSecurityTestConfiguration {

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }

        @Bean
        VariableService variableService() {
            return mock(VariableService.class);
        }
    }
}
