/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditEvents;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@Transactional(propagation = Propagation.MANDATORY)
class ScimGroupMembershipWriter {

    private final WorkspaceScopeCache workspaceScopeCache;
    private final WorkspaceUserRepository workspaceUserRepository;

    @SuppressFBWarnings("EI")
    ScimGroupMembershipWriter(
        WorkspaceScopeCache workspaceScopeCache, WorkspaceUserRepository workspaceUserRepository) {

        this.workspaceScopeCache = workspaceScopeCache;
        this.workspaceUserRepository = workspaceUserRepository;
    }

    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_GRANTED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "userId", value = "#userId"),
        @AuditData(key = "role", value = "#role"),
        @AuditData(key = "group", value = "#scimGroupName"),
        @AuditData(key = "groupLinkId", value = "#scimGroupWorkspaceRoleId")
    })
    public void grant(
        long userId, long workspaceId, String role, @Nullable String scimGroupName, long scimGroupWorkspaceRoleId,
        WorkspaceUser workspaceUser) {

        workspaceUserRepository.save(workspaceUser);

        workspaceScopeCache.evictWorkspaceScopeCache(userId, workspaceId);
    }

    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_REMOVED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "userId", value = "#userId"),
        @AuditData(key = "role", value = "#role"),
        @AuditData(key = "group", value = "#scimGroupName"),
        @AuditData(key = "groupLinkId", value = "#scimGroupWorkspaceRoleId")
    })
    public void remove(
        long userId, long workspaceId, String role, @Nullable String scimGroupName, long scimGroupWorkspaceRoleId,
        WorkspaceUser workspaceUser) {

        workspaceUserRepository.delete(workspaceUser);

        workspaceScopeCache.evictWorkspaceScopeCache(userId, workspaceId);
    }

    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_UPDATED, data = {
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "userId", value = "#userId"),
        @AuditData(key = "role", value = "#role"),
        @AuditData(key = "group", value = "#scimGroupName"),
        @AuditData(key = "groupLinkId", value = "#scimGroupWorkspaceRoleId")
    })
    public void update(
        long userId, long workspaceId, String role, @Nullable String scimGroupName, long scimGroupWorkspaceRoleId,
        WorkspaceUser workspaceUser) {

        workspaceUserRepository.save(workspaceUser);

        workspaceScopeCache.evictWorkspaceScopeCache(userId, workspaceId);
    }
}
