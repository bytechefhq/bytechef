/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.exception.WorkspaceErrorType;
import com.bytechef.ee.automation.configuration.exception.WorkspaceUserErrorType;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.service.WorkspaceMembershipAssigner;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@Transactional
public class WorkspaceMembershipAssignerImpl implements WorkspaceMembershipAssigner {

    private final PermissionService permissionService;
    private final WorkspaceService workspaceService;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public WorkspaceMembershipAssignerImpl(
        PermissionService permissionService, WorkspaceService workspaceService,
        WorkspaceUserService workspaceUserService) {

        this.permissionService = permissionService;
        this.workspaceService = workspaceService;
        this.workspaceUserService = workspaceUserService;
    }

    @Override
    public void assign(long userId, List<WorkspaceAssignment> assignments) {
        List<WorkspaceAssignment> sortedAssignments = assignments.stream()
            .sorted(Comparator.comparingLong(WorkspaceAssignment::workspaceId))
            .toList();

        for (WorkspaceAssignment assignment : sortedAssignments) {
            long workspaceId = assignment.workspaceId();

            workspaceUserService.addWorkspaceUser(userId, workspaceId, parseRole(assignment.roleName()));

            permissionService.evictWorkspaceScopeCache(userId, workspaceId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void validateAssignments(List<WorkspaceAssignment> assignments) {
        for (WorkspaceAssignment assignment : assignments) {
            parseRole(assignment.roleName());

            long workspaceId = assignment.workspaceId();

            if (!workspaceService.workspaceExists(workspaceId)) {
                throw new ConfigurationException(
                    "Workspace " + workspaceId + " does not exist", WorkspaceErrorType.WORKSPACE_NOT_FOUND);
            }
        }
    }

    private static WorkspaceRole parseRole(String roleName) {
        try {
            return WorkspaceRole.valueOf(roleName);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ConfigurationException(
                "Unknown workspace role '" + roleName + "'", WorkspaceUserErrorType.INVALID_WORKSPACE_ROLE);
        }
    }
}
