/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.listener;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacadeImpl;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.EmbeddedUserService;
import com.bytechef.ee.automation.configuration.service.ScimGroupMembershipReconciler;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.event.UserDeletingEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkspaceUserDeletionListenerTest {

    private static final long USER_ID = 7L;

    private final EmbeddedUserService embeddedUserService = mock(EmbeddedUserService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final WorkspaceUserService workspaceUserService = mock(WorkspaceUserService.class);

    private final WorkspaceUserDeletionListener workspaceUserDeletionListener = new WorkspaceUserDeletionListener(
        embeddedUserService, new WorkspaceUserFacadeImpl(
            permissionService, mock(ScimGroupMembershipReconciler.class), workspaceUserService),
        workspaceUserService);

    @Test
    void testOnUserDeletingRemovesEveryMembershipAndEvictsItsScopes() {
        List<WorkspaceUser> workspaceUsers = List.of(
            WorkspaceUser.forRole(USER_ID, 1L, WorkspaceRole.ADMIN),
            WorkspaceUser.forRole(USER_ID, 2L, WorkspaceRole.EDITOR));

        when(workspaceUserService.getUserWorkspaceUsers(USER_ID)).thenReturn(workspaceUsers);

        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(workspaceUserService).deleteWorkspaceUser(USER_ID, 1L);
        verify(workspaceUserService).deleteWorkspaceUser(USER_ID, 2L);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 1L);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 2L);
    }

    @Test
    void testOnUserDeletingRemovesAWorkspaceWithEnvironmentRolesOnce() {
        List<WorkspaceUser> workspaceUsers = List.of(
            WorkspaceUser.forRole(USER_ID, 1L, WorkspaceRole.VIEWER, Environment.DEVELOPMENT),
            WorkspaceUser.forRole(USER_ID, 1L, WorkspaceRole.ADMIN, Environment.PRODUCTION));

        when(workspaceUserService.getUserWorkspaceUsers(USER_ID)).thenReturn(workspaceUsers);

        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(workspaceUserService, times(1)).deleteWorkspaceUser(USER_ID, 1L);
    }

    @Test
    void testOnUserDeletingRemovesTheEmbeddedMemberships() {
        when(embeddedUserService.isEmbeddedMember(USER_ID)).thenReturn(true);

        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(embeddedUserService).deleteEmbeddedMemberships(USER_ID);
    }

    @Test
    void testOnUserDeletingWithoutMembershipsRemovesNothing() {
        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(permissionService, never()).evictWorkspaceScopeCache(anyLong(), anyLong());
        verify(embeddedUserService, never()).deleteEmbeddedMemberships(anyLong());
    }
}
