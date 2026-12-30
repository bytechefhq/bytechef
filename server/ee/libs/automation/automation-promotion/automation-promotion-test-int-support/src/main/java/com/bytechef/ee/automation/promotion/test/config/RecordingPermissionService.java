/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.test.config;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class RecordingPermissionService implements PermissionService {

    private final List<ResourceScopeCheck> resourceScopeChecks = new ArrayList<>();

    private boolean granted = true;
    private boolean tenantAdmin = true;

    public List<ResourceScopeCheck> getResourceScopeChecks() {
        return List.copyOf(resourceScopeChecks);
    }

    public void reset() {
        resourceScopeChecks.clear();

        granted = true;
        tenantAdmin = true;
    }

    public void setGranted(boolean granted) {
        this.granted = granted;
    }

    public void setTenantAdmin(boolean tenantAdmin) {
        this.tenantAdmin = tenantAdmin;
    }

    @Override
    public void evictWorkspaceScopeCache(long userId, long workspaceId) {
    }

    @Override
    public void evictAllWorkspaceScopeCache() {
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId) {
        return Set.of();
    }

    @Override
    public @Nullable String getMyWorkspaceRole(long workspaceId) {
        return null;
    }

    @Override
    public boolean hasResourceRole(long id, String resourceType, String minimumRole) {
        return granted;
    }

    @Override
    public boolean hasResourceScope(Serializable id, String resourceType, String scope) {
        resourceScopeChecks.add(new ResourceScopeCheck(id, resourceType, scope));

        return granted;
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope) {
        return granted;
    }

    @Override
    public boolean hasWorkspaceRole(long workspaceId, String minimumRole) {
        return granted;
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope) {
        return granted;
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope) {
        return granted;
    }

    @Override
    public boolean isCurrentUser(long userId) {
        return granted;
    }

    @Override
    public boolean hasOwnWorkspaceMembership(long workspaceId) {
        return granted;
    }

    @Override
    public boolean hasOwnWorkspaceRole(long workspaceId, Environment environment) {
        return granted;
    }

    @Override
    public boolean isCurrentUserWorkspaceMember(long workspaceId) {
        return granted;
    }

    @Override
    public boolean isResourceOwner(String resourceType, long id) {
        return granted;
    }

    @Override
    public boolean isTenantAdmin() {
        return granted && tenantAdmin;
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope, Environment environment) {
        return granted;
    }

    @Override
    public boolean hasWorkspaceScopeInEveryEnvironment(long workspaceId, String scope) {
        return granted;
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope, Environment environment) {
        return granted;
    }

    @Override
    public boolean hasResourceScopeInEnvironment(
        Serializable id, String resourceType, String scope, Environment environment) {

        resourceScopeChecks.add(new ResourceScopeCheck(id, resourceType, scope));

        return granted;
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope, Environment environment) {
        return granted;
    }

    @Override
    public boolean hasWorkflowScopeIfProjectWorkflow(String workflowId, String scope, Environment environment) {
        return granted;
    }

    @Override
    public boolean canUseConnectionInWorkflow(long connectionId, String workflowId, Environment environment) {
        return granted;
    }

    @Override
    public boolean canUseConnectionInWorkspace(long connectionId, long workspaceId, Environment environment) {
        return granted;
    }

    @Override
    public boolean canUseEmbeddedConnection(long connectionId, Environment environment) {
        return granted;
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment) {
        return Set.of();
    }

    @Override
    public void evictEmbeddedScopeCache(long userId) {
    }

    @Override
    public void evictAllEmbeddedScopeCache() {
    }

    @Override
    public boolean hasEmbeddedScope(String scope) {
        return granted;
    }

    @Override
    public boolean hasEmbeddedScope(String scope, Environment environment) {
        return granted;
    }

    @Override
    public boolean hasEmbeddedScopeInEveryEnvironment(String scope) {
        return granted;
    }

    @Override
    public boolean isEmbeddedMember() {
        return granted;
    }

    @Override
    public Set<String> getMyEmbeddedScopes(@Nullable Environment environment) {
        return Set.of();
    }

    @Override
    public boolean isAuthorizationSkipped() {
        return false;
    }

    public record ResourceScopeCheck(Serializable id, String resourceType, String scope) {
    }
}
