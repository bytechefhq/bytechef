/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.listener;

import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceUserDeletionListener {

    private final WorkspaceUserFacade workspaceUserFacade;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public WorkspaceUserDeletionListener(
        WorkspaceUserFacade workspaceUserFacade, WorkspaceUserService workspaceUserService) {

        this.workspaceUserFacade = workspaceUserFacade;
        this.workspaceUserService = workspaceUserService;
    }

    @EventListener
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        long userId = userDeletingEvent.userId();

        for (WorkspaceUser workspaceUser : workspaceUserService.getUserWorkspaceUsers(userId)) {
            workspaceUserFacade.removeDeletedUserWorkspaceUser(userId, workspaceUser.getWorkspaceId());
        }
    }
}
