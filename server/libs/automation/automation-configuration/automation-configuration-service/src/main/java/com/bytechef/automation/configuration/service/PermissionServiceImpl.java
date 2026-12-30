/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.service;

import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver.ResourceOwner;
import com.bytechef.platform.annotation.ConditionalOnCEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * Community Edition implementation of {@link PermissionService}. Fine-grained RBAC (workspace roles, project scopes,
 * custom roles) is an Enterprise Edition feature, so in CE the workspace/role/scope checks grant access to any
 * authenticated (non-anonymous) caller and deny unauthenticated ones. Resource-level access
 * ({@link #hasResourceScope(Serializable, String, String)}) still fails closed: it denies unauthenticated callers and
 * unknown resource types, and enforces owner isolation for user-owned resources. Coarse-grained access control is
 * otherwise enforced by Spring Security's {@code ROLE_USER}/{@code ROLE_ADMIN} authorities plus the client-side UI
 * gating.
 *
 * @author Ivica Cardic
 */
@SuppressWarnings("PMD.UnusedFormalParameter")
@Service("permissionService")
@ConditionalOnCEVersion
public class PermissionServiceImpl implements PermissionService {

    private final CurrentUserResolver currentUserResolver;
    private final Map<String, List<ResourceOwnershipResolver>> resourceOwnershipResolvers;

    @SuppressFBWarnings("EI")
    public PermissionServiceImpl(
        CurrentUserResolver currentUserResolver, List<ResourceOwnershipResolver> resourceOwnershipResolvers) {

        this.currentUserResolver = currentUserResolver;
        this.resourceOwnershipResolvers = resourceOwnershipResolvers.stream()
            .collect(Collectors.groupingBy(ResourceOwnershipResolver::resourceType));
    }

    @Override
    public boolean isTenantAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN);
    }

    @Override
    public boolean isCurrentUser(long userId) {
        OptionalLong currentUserId = currentUserResolver.fetchCurrentUserId();

        return currentUserId.isPresent() && currentUserId.getAsLong() == userId;
    }

    @Override
    public boolean hasWorkspaceRole(long workspaceId, String minimumRole) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId)) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId)) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    /**
     * Community Edition has no authorization boundary between workspace members, so per-environment roles do not exist
     * here and this matches the environment-unaware overload exactly.
     */
    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope, Environment environment) {
        return hasWorkspaceScope(workspaceId, scope);
    }

    /**
     * See {@link #hasWorkspaceScope(long, String, Environment)} — per-environment roles are an Enterprise feature.
     */
    @Override
    public boolean hasWorkspaceScopeInEveryEnvironment(long workspaceId, String scope) {
        return hasWorkspaceScope(workspaceId, scope);
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(() -> fetchResourceWorkspaceId(projectId, "Project"))) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    /**
     * See {@link #hasWorkspaceScope(long, String, Environment)} — per-environment roles are an Enterprise feature.
     */
    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope, Environment environment) {
        return hasWorkspaceScopeForProject(projectId, scope);
    }

    @Override
    public boolean hasResourceScope(Serializable id, String resourceType, String scope) {
        if (!SecurityUtils.isAuthenticated()) {
            return false;
        }

        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(() -> fetchResourceWorkspaceId(id, resourceType))) {
            return false;
        }

        if (isTenantAdmin()) {
            return true;
        }

        if (!resourceOwnershipResolvers.containsKey(resourceType)) {
            return false;
        }

        ResourceOwner resourceOwner = resolveOwner(resourceType, id);

        OptionalLong ownerUserId = resourceOwner.ownerUserId();

        if (ownerUserId.isPresent()) {
            return isCurrentUser(ownerUserId.getAsLong());
        }

        return resourceOwner.workspaceId()
            .isPresent();
    }

    /**
     * See {@link #hasWorkspaceScope(long, String, Environment)} — per-environment roles are an Enterprise feature, so
     * naming an environment cannot change the answer and this matches the environment-unaware overload exactly. It
     * still delegates rather than returning {@code isAuthenticated()}: owner isolation for user-owned resources is
     * enforced in CE too, and skipping it here would make the environment-aware guard the weaker of the two.
     */
    @Override
    public boolean hasResourceScopeInEnvironment(
        Serializable id, String resourceType, String scope, Environment environment) {

        return hasResourceScope(id, resourceType, scope);
    }

    @Override
    public boolean isAuthorizationSkipped() {
        return AutomationAuthorizationContext.isSkipChecks();
    }

    @Override
    public OptionalLong fetchResourceWorkspaceId(Serializable id, String resourceType) {
        if (!resourceOwnershipResolvers.containsKey(resourceType)) {
            return OptionalLong.empty();
        }

        ResourceOwner resourceOwner = resolveOwner(resourceType, id);

        return resourceOwner.workspaceId();
    }

    @Override
    public boolean isResourceOwner(String resourceType, long id) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(() -> fetchResourceWorkspaceId(id, resourceType))) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    @Override
    public boolean hasResourceRole(long id, String resourceType, String minimumRole) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(() -> fetchResourceWorkspaceId(id, resourceType))) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(OptionalLong::empty)) {
            return false;
        }

        return SecurityUtils.isAuthenticated();
    }

    @Override
    public boolean hasWorkflowScope(String workflowId, String scope, Environment environment) {
        return hasWorkflowScope(workflowId, scope);
    }

    @Override
    public boolean hasWorkflowScopeIfProjectWorkflow(String workflowId, String scope, Environment environment) {
        return hasWorkflowScope(workflowId, scope);
    }

    @Override
    public boolean canUseConnectionInWorkflow(long connectionId, String workflowId, Environment environment) {
        return hasResourceScope(connectionId, "Connection", "CONNECTION_VIEW");
    }

    @Override
    public boolean canUseConnectionInWorkspace(long connectionId, long workspaceId, Environment environment) {
        return hasResourceScope(connectionId, "Connection", "CONNECTION_VIEW");
    }

    @Override
    public boolean canUseEmbeddedConnection(long connectionId, Environment environment) {
        return hasResourceScope(connectionId, "Connection", "CONNECTION_VIEW");
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId) {
        return Collections.emptySet();
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment) {
        return Collections.emptySet();
    }

    @Override
    public String getMyWorkspaceRole(long workspaceId) {
        if (ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId)) {
            return null;
        }

        return "ADMIN";
    }

    @Override
    public boolean hasOwnWorkspaceMembership(long workspaceId) {
        return !ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId);
    }

    @Override
    public boolean hasOwnWorkspaceRole(long workspaceId, Environment environment) {
        return !ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId);
    }

    @Override
    public boolean isCurrentUserWorkspaceMember(long workspaceId) {
        return !ApiKeyBoundPrincipal.isOutsideCurrentBinding(workspaceId);
    }

    @Override
    public void evictWorkspaceScopeCache(long userId, long workspaceId) {
    }

    @Override
    public void evictAllWorkspaceScopeCache() {
    }

    @Override
    public boolean hasEmbeddedScope(String scope) {
        return false;
    }

    @Override
    public boolean hasEmbeddedScope(String scope, Environment environment) {
        return false;
    }

    @Override
    public boolean hasEmbeddedScopeInEveryEnvironment(String scope) {
        return false;
    }

    @Override
    public boolean isEmbeddedMember() {
        return false;
    }

    @Override
    public Set<String> getMyEmbeddedScopes(@Nullable Environment environment) {
        return Set.of();
    }

    @Override
    public void evictEmbeddedScopeCache(long userId) {
    }

    @Override
    public void evictAllEmbeddedScopeCache() {
    }

    private ResourceOwner resolveOwner(String resourceType, Serializable id) {
        for (ResourceOwnershipResolver resourceOwnershipResolver : resourceOwnershipResolvers.get(resourceType)) {
            ResourceOwner resourceOwner = resourceOwnershipResolver.resolveOwner(id);

            if (!resourceOwner.isUnknown()) {
                return resourceOwner;
            }
        }

        return ResourceOwner.unknown();
    }
}
