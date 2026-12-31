/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditEvents;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditMapper;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.WorkspaceScimGroupsDTO;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.ScimGroupMembershipReconciler;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class WorkspaceUserFacadeImpl implements WorkspaceUserFacade {

    private final PermissionService permissionService;
    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public WorkspaceUserFacadeImpl(
        PermissionService permissionService, ScimGroupMembershipReconciler scimGroupMembershipReconciler,
        WorkspaceUserService workspaceUserService) {

        this.permissionService = permissionService;
        this.scimGroupMembershipReconciler = scimGroupMembershipReconciler;
        this.workspaceUserService = workspaceUserService;
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ADDED, mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public WorkspaceUser addWorkspaceUser(
        long userId, long workspaceId, WorkspaceRole workspaceRole, Long customRoleId) {

        WorkspaceUser savedWorkspaceUser = workspaceUserService.addWorkspaceUser(
            userId, workspaceId, workspaceRole, customRoleId);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);

        return savedWorkspaceUser;
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ROLE_UPDATED, mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public WorkspaceUser assignCustomRole(long userId, long workspaceId, long customRoleId) {
        WorkspaceUser savedWorkspaceUser = workspaceUserService.assignCustomRole(userId, workspaceId, customRoleId);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);

        return savedWorkspaceUser;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKSPACE_VIEW')")
    @Transactional(readOnly = true)
    public WorkspaceScimGroupsDTO getWorkspaceScimGroups(long workspaceId) {
        return workspaceUserService.getWorkspaceScimGroups(workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'WORKSPACE_VIEW')")
    @Transactional(readOnly = true)
    public List<WorkspaceUser> getWorkspaceWorkspaceUsers(long workspaceId) {
        return workspaceUserService.getWorkspaceWorkspaceUsers(workspaceId);
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ADDED, mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public WorkspaceUser inviteWorkspaceUser(
        long workspaceId, String email, WorkspaceRole workspaceRole, Long customRoleId) {

        WorkspaceUser savedWorkspaceUser = workspaceUserService.inviteWorkspaceUser(
            workspaceId, email, workspaceRole, customRoleId);

        permissionService.evictWorkspaceScopeCache(savedWorkspaceUser.getUserId(), workspaceId);

        return savedWorkspaceUser;
    }

    @Override
    @Audited(
        event = WorkspaceUserAuditEvents.WORKSPACE_USER_ENVIRONMENT_ROLE_REMOVED,
        mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE', #environment)")
    public void removeEnvironmentRole(long userId, long workspaceId, Environment environment) {
        workspaceUserService.removeEnvironmentRole(userId, workspaceId, environment);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_REMOVED, mapper = WorkspaceUserAuditMapper.class)
    public void removeDeletedUserWorkspaceUser(long userId, long workspaceId) {
        workspaceUserService.deleteWorkspaceUser(userId, workspaceId);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_REMOVED, mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public boolean removeWorkspaceUser(long userId, long workspaceId) {
        boolean removed = workspaceUserService.removeWorkspaceUser(userId, workspaceId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);

        return removed;
    }

    @Override
    @Audited(
        event = WorkspaceUserAuditEvents.WORKSPACE_USER_ENVIRONMENT_ROLE_UPDATED,
        mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE', #environment)")
    public WorkspaceUser setEnvironmentRole(
        long userId, long workspaceId, Environment environment, WorkspaceRole workspaceRole, Long customRoleId) {

        WorkspaceUser savedWorkspaceUser = workspaceUserService.setEnvironmentRole(
            userId, workspaceId, environment, workspaceRole, customRoleId);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);

        return savedWorkspaceUser;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public void setManagedByGroup(long workspaceId, List<Long> userIds, boolean managed) {
        for (long userId : new LinkedHashSet<>(userIds)) {
            workspaceUserService.setManagedByGroup(userId, workspaceId, managed);

            permissionService.evictWorkspaceScopeCache(userId, workspaceId);
        }
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ROLE_UPDATED, mapper = WorkspaceUserAuditMapper.class)
    @PreAuthorize("hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')")
    public WorkspaceUser updateWorkspaceUserRole(long userId, long workspaceId, WorkspaceRole workspaceRole) {
        WorkspaceUser savedWorkspaceUser = workspaceUserService.updateWorkspaceUserRole(
            userId, workspaceId, workspaceRole);

        permissionService.evictWorkspaceScopeCache(userId, workspaceId);

        return savedWorkspaceUser;
    }
}
