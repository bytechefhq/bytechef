/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.service;

import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.IdRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.OptionalStringResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.PermissionRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ProjectScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceOwnerRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceRoleRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResourceScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.StringsResponse;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkflowScopeRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceRoleRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkspaceScopeRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.Serializable;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemotePermissionServiceClient implements PermissionService {

    @Override
    public boolean isTenantAdmin() {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isCurrentUser(long userId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceRole(long workspaceId, String minimumRole) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceScopeInEveryEnvironment(long workspaceId, String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasResourceScope(Serializable id, String resourceType, String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasResourceScopeInEnvironment(
        Serializable id, String resourceType, String scope, Environment environment) {

        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isAuthorizationSkipped() {
        return AutomationAuthorizationContext.isSkipChecks();
    }

    @Override
    public boolean isResourceOwner(String resourceType, long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasResourceRole(long id, String resourceType, String minimumRole) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasWorkflowScopeIfProjectWorkflow(String workflowId, String scope, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean canUseConnectionInWorkflow(long connectionId, String workflowId, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean canUseConnectionInWorkspace(long connectionId, long workspaceId, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean canUseEmbeddedConnection(long connectionId, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public @Nullable String getMyWorkspaceRole(long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void evictWorkspaceScopeCache(long userId, long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void evictAllWorkspaceScopeCache() {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasEmbeddedScope(String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasEmbeddedScope(String scope, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasEmbeddedScopeInEveryEnvironment(String scope) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isEmbeddedMember() {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<String> getMyEmbeddedScopes(@Nullable Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void evictEmbeddedScopeCache(long userId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void evictAllEmbeddedScopeCache() {
        throw new UnsupportedOperationException();
    }
}
