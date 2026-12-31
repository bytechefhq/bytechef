/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.user.service.WorkspaceMembershipAssigner.WorkspaceAssignment;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;

/**
 * Covers the platform-to-automation seam that places an invited user into workspaces.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceMembershipAssignerTest {

    private static final long USER_ID = 42L;

    private PermissionService permissionService;
    private WorkspaceService workspaceService;
    private WorkspaceUserService workspaceUserService;
    private WorkspaceMembershipAssignerImpl workspaceMembershipAssigner;

    @BeforeEach
    void setUp() {
        permissionService = mock(PermissionService.class);
        workspaceService = mock(WorkspaceService.class);
        workspaceUserService = mock(WorkspaceUserService.class);

        workspaceMembershipAssigner = new WorkspaceMembershipAssignerImpl(
            permissionService, workspaceService, workspaceUserService);
    }

    @Test
    void testAssignDelegatesEachAssignment() {
        workspaceMembershipAssigner.assign(
            USER_ID, List.of(new WorkspaceAssignment(1L, "EDITOR"), new WorkspaceAssignment(2L, "VIEWER")));

        verify(workspaceUserService).addWorkspaceUser(USER_ID, 1L, WorkspaceRole.EDITOR);
        verify(workspaceUserService).addWorkspaceUser(USER_ID, 2L, WorkspaceRole.VIEWER);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 1L);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 2L);
    }

    @Test
    void testAssignTakesTheWorkspacesInTheOrderOfTheirIds() {
        workspaceMembershipAssigner.assign(
            USER_ID, List.of(new WorkspaceAssignment(5L, "EDITOR"), new WorkspaceAssignment(2L, "VIEWER")));

        InOrder inOrder = inOrder(workspaceUserService);

        inOrder.verify(workspaceUserService)
            .addWorkspaceUser(USER_ID, 2L, WorkspaceRole.VIEWER);
        inOrder.verify(workspaceUserService)
            .addWorkspaceUser(USER_ID, 5L, WorkspaceRole.EDITOR);
    }

    @Test
    void testAssignWithNoAssignmentsDoesNothing() {
        workspaceMembershipAssigner.assign(USER_ID, List.of());

        verifyNoInteractions(workspaceUserService);
    }

    @Test
    void testAssignRejectsUnknownRole() {
        assertThatThrownBy(
            () -> workspaceMembershipAssigner.assign(USER_ID, List.of(new WorkspaceAssignment(1L, "SUPERUSER"))))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Unknown workspace role");

        // Substituting a default role would hand out an access level nobody asked for, so nothing is written.
        verify(workspaceUserService, never()).addWorkspaceUser(
            ArgumentMatchers.anyLong(), ArgumentMatchers.anyLong(), ArgumentMatchers.any());
    }

    @Test
    void testValidateAssignmentsRejectsUnknownRoleWithoutTouchingMembership() {
        assertThatThrownBy(
            () -> workspaceMembershipAssigner.validateAssignments(List.of(new WorkspaceAssignment(1L, "SUPERUSER"))))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Unknown workspace role");

        // The whole point of the pre-check: the caller runs it before an account exists, so it must not write.
        verifyNoInteractions(workspaceUserService);
    }

    @Test
    void testValidateAssignmentsRejectsUnknownWorkspace() {
        when(workspaceService.workspaceExists(1L)).thenReturn(false);

        assertThatThrownBy(
            () -> workspaceMembershipAssigner.validateAssignments(List.of(new WorkspaceAssignment(1L, "EDITOR"))))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("does not exist");

        // Left to the insert, an unknown workspace fails on the foreign key, which reads as a 500 rather than as the
        // caller error it is.
        verifyNoInteractions(workspaceUserService);
    }

    @Test
    void testValidateAssignmentsAcceptsAKnownWorkspaceAndRole() {
        when(workspaceService.workspaceExists(1L)).thenReturn(true);

        assertThatCode(
            () -> workspaceMembershipAssigner.validateAssignments(List.of(new WorkspaceAssignment(1L, "EDITOR"))))
                .doesNotThrowAnyException();
    }
}
