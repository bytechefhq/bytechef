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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacadeImpl;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl;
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

    private final PermissionService permissionService = mock(PermissionService.class);
    private final WorkspaceUserRepository workspaceUserRepository = mock(WorkspaceUserRepository.class);
    private final WorkspaceUserService workspaceUserService = new WorkspaceUserServiceImpl(workspaceUserRepository);

    private final WorkspaceUserDeletionListener workspaceUserDeletionListener = new WorkspaceUserDeletionListener(
        new WorkspaceUserFacadeImpl(permissionService, workspaceUserService), workspaceUserService);

    @Test
    void testOnUserDeletingRemovesEveryMembershipAndEvictsItsScopes() {
        List<WorkspaceUser> workspaceUsers = List.of(
            WorkspaceUser.forRole(USER_ID, 1L, WorkspaceRole.ADMIN),
            WorkspaceUser.forRole(USER_ID, 2L, WorkspaceRole.EDITOR));

        when(workspaceUserRepository.findAllByUserId(USER_ID)).thenReturn(workspaceUsers);

        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(workspaceUserRepository).deleteByUserIdAndWorkspaceId(USER_ID, 1L);
        verify(workspaceUserRepository).deleteByUserIdAndWorkspaceId(USER_ID, 2L);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 1L);
        verify(permissionService).evictWorkspaceScopeCache(USER_ID, 2L);
    }

    @Test
    void testOnUserDeletingWithoutMembershipsEvictsNothing() {
        when(workspaceUserRepository.findAllByUserId(USER_ID)).thenReturn(List.of());

        workspaceUserDeletionListener.onUserDeleting(new UserDeletingEvent(USER_ID));

        verify(permissionService, never()).evictWorkspaceScopeCache(anyLong(), anyLong());
    }
}
