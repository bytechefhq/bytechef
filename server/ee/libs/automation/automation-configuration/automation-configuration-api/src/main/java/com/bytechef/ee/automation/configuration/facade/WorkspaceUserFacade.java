/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.WorkspaceScimGroupsDTO;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface WorkspaceUserFacade {

    WorkspaceUser addWorkspaceUser(long userId, long workspaceId, WorkspaceRole workspaceRole, Long customRoleId);

    WorkspaceUser assignCustomRole(long userId, long workspaceId, long customRoleId);

    WorkspaceScimGroupsDTO getWorkspaceScimGroups(long workspaceId);

    List<WorkspaceUser> getWorkspaceWorkspaceUsers(long workspaceId);

    WorkspaceUser inviteWorkspaceUser(long workspaceId, String email, WorkspaceRole workspaceRole, Long customRoleId);

    void removeEnvironmentRole(long userId, long workspaceId, Environment environment);

    void removeDeletedUserWorkspaceUser(long userId, long workspaceId);

    boolean removeWorkspaceUser(long userId, long workspaceId);

    WorkspaceUser setEnvironmentRole(
        long userId, long workspaceId, Environment environment, WorkspaceRole workspaceRole, Long customRoleId);

    void setManagedByGroup(long workspaceId, List<Long> userIds, boolean managed);

    WorkspaceUser updateWorkspaceUserRole(long userId, long workspaceId, WorkspaceRole workspaceRole);
}
