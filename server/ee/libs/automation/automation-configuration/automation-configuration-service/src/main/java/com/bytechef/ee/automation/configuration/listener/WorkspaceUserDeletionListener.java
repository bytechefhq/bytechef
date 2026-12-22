/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.listener;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.PermissionService.UserWorkspacePair;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Removes a user from every workspace when the user is deleted.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceUserDeletionListener {

    private final PermissionService permissionService;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public WorkspaceUserDeletionListener(
        PermissionService permissionService, WorkspaceUserService workspaceUserService) {

        this.permissionService = permissionService;
        this.workspaceUserService = workspaceUserService;
    }

    @EventListener
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        long userId = userDeletingEvent.userId();

        List<WorkspaceUser> workspaceUsers = workspaceUserService.deleteUserWorkspaceUsers(userId);

        if (workspaceUsers.isEmpty()) {
            return;
        }

        permissionService.evictWorkspaceScopeCaches(
            workspaceUsers.stream()
                .map(workspaceUser -> new UserWorkspacePair(userId, workspaceUser.getWorkspaceId()))
                .toList());
    }
}
