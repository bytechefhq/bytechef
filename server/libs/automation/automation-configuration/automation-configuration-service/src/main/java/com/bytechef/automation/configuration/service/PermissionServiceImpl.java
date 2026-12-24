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

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver.ResourceOwner;
import com.bytechef.automation.configuration.security.ResourceVisibilityProvider;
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
import java.util.function.Function;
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
    private final ProjectRepository projectRepository;
    private final Map<String, List<ResourceOwnershipResolver>> resourceOwnershipResolvers;
    private final Map<String, ResourceVisibilityProvider> resourceVisibilityProviders;
    private final ResourceVisibilityResolver resourceVisibilityResolver;

    @SuppressFBWarnings("EI")
    public PermissionServiceImpl(
        CurrentUserResolver currentUserResolver, ProjectRepository projectRepository,
        List<ResourceOwnershipResolver> resourceOwnershipResolvers,
        List<ResourceVisibilityProvider> resourceVisibilityProviders,
        ResourceVisibilityResolver resourceVisibilityResolver) {

        this.currentUserResolver = currentUserResolver;
        this.projectRepository = projectRepository;
        this.resourceOwnershipResolvers = resourceOwnershipResolvers.stream()
            .collect(Collectors.groupingBy(ResourceOwnershipResolver::resourceType));
        this.resourceVisibilityProviders = resourceVisibilityProviders.stream()
            .collect(Collectors.toMap(ResourceVisibilityProvider::resourceType, Function.identity()));
        this.resourceVisibilityResolver = resourceVisibilityResolver;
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
        return hasResourceScope(projectId, "Project", scope);
    }

    @Override
    public boolean hasWorkspaceScopeForProject(long projectId, String scope, Environment environment) {
        return hasResourceScope(projectId, "Project", scope);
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

        // Visibility is a precondition of every scope check, not a filter running beside it. Without this a member
        // would pass here for a resource the list correctly hides — the by-id half of the same authorization
        // question answering differently from the list half.
        if (!resourceOwner.embedded() && !isResourceVisible(id, resourceType)) {
            return false;
        }

        if (!resourceOwner.embedded() && resourceVisibilityProviders.containsKey(resourceType)) {
            // Visibility already decided this, and it is the stricter answer: CE creates every connection
            // WORKSPACE-visible, so also requiring the caller to be the owner would deny a colleague the list has
            // already shown them. All that remains is that the resource actually exists somewhere.
            return resourceOwner.workspaceId()
                .isPresent() ||
                resourceOwner.ownerUserId()
                    .isPresent();
        }

        // Resource families that have not opted into visibility keep CE owner-isolation unchanged, provided they have
        // a registered ResourceOwnershipResolver. API keys reach this branch through ApiKeyOwnershipResolver;
        // ApiKeyFacadeImpl enforces the same owner-or-tenant-admin rule in plain Java for deployments carrying no
        // PermissionService bean at all.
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

    /**
     * Whether the current principal may see the resource at all, delegating to the same resolver the list path uses so
     * the two cannot drift. A resource type with no registered provider has not opted into visibility and is
     * unrestricted by it; a registered type whose resource does not exist fails closed.
     */
    private boolean isResourceVisible(Serializable id, String resourceType) {
        ResourceVisibilityProvider resourceVisibilityProvider = resourceVisibilityProviders.get(resourceType);

        if (resourceVisibilityProvider == null) {
            return true;
        }

        return resourceVisibilityProvider.fetchVisibility(id)
            .map(visibilityRecord -> {
                // workspaceId is unused by both resolver implementations — they resolve against the current
                // principal, not the argument — so 0 is safe. The parameter exists for a future SQL-predicate
                // implementation.
                Set<Long> visibleIds = resourceVisibilityResolver.filterVisibleIds(
                    resourceVisibilityProvider.visibilityResourceType(), 0L, List.of(visibilityRecord));

                return !visibleIds.isEmpty();
            })
            .orElse(false);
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

        if (!SecurityUtils.isAuthenticated()) {
            return false;
        }

        return projectRepository.findByWorkflowId(workflowId)
            .map(Project::getId)
            .map(projectId -> hasResourceScope(projectId, "Project", scope))
            .orElse(true);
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
    public boolean hasResourceScopeIfProjectWorkflow(
        String workflowId, Serializable id, String resourceType, String scope) {

        return SecurityUtils.isAuthenticated();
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
