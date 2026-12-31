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

package com.bytechef.automation.search.facade;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.automation.search.SearchResult;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
public class AutomationSearchFacadeImpl implements AutomationSearchFacade {

    private static final Logger log = LoggerFactory.getLogger(AutomationSearchFacadeImpl.class);

    private final PermissionService permissionService;
    private final List<SearchAssetProvider> providers;
    private final UserService userService;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public AutomationSearchFacadeImpl(
        PermissionService permissionService, List<SearchAssetProvider> searchAssetProviders, UserService userService,
        WorkspaceFacade workspaceFacade) {

        this.permissionService = permissionService;
        this.providers = List.copyOf(searchAssetProviders);
        this.userService = userService;
        this.workspaceFacade = workspaceFacade;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<SearchResult<?>> search(
        String query, int limit, Set<SearchAssetType> types, @Nullable Long workspaceId,
        @Nullable Long environmentId) {

        if (NonPlatformUserAuthentication.isCurrent()) {
            throw new AccessDeniedException("A connected user may not search the tenant");
        }

        List<CompletableFuture<List<SearchResult<?>>>> futures = new ArrayList<>();

        String currentTenantId = TenantContext.getCurrentTenantId();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Set<Long> accessibleWorkspaceIds = getAccessibleWorkspaceIds(workspaceId);

        if (accessibleWorkspaceIds.isEmpty()) {
            return List.of();
        }

        List<SearchAssetProvider> requestedProviders = providers.stream()
            .filter(provider -> types.contains(provider.getAssetType()))
            .toList();

        if (log.isDebugEnabled()) {
            Set<SearchAssetType> providedTypes = requestedProviders.stream()
                .map(SearchAssetProvider::getAssetType)
                .collect(Collectors.toSet());

            for (SearchAssetType searchAssetType : types) {
                if (!providedTypes.contains(searchAssetType)) {
                    log.debug("No search asset provider is registered for type {}", searchAssetType);
                }
            }
        }

        for (SearchAssetProvider provider : requestedProviders) {
            Set<Long> viewableWorkspaceIds = getViewableWorkspaceIds(
                accessibleWorkspaceIds, provider.getAssetType(), environmentId);

            if (viewableWorkspaceIds.isEmpty()) {
                continue;
            }

            CompletableFuture<List<SearchResult<?>>> future = CompletableFuture.supplyAsync(() -> {
                SecurityContextHolder.setContext(securityContext);

                try {
                    return (List<SearchResult<?>>) TenantContext.callWithTenantId(
                        currentTenantId, () -> provider.search(query, limit, viewableWorkspaceIds, environmentId));
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });

            futures.add(future);
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
            .join();

        return futures.stream()
            .flatMap(future -> future.join()
                .stream())
            .toList();
    }

    private Set<Long> getAccessibleWorkspaceIds(@Nullable Long workspaceId) {
        return workspaceFacade.getUserWorkspaces(userService.getCurrentUser()
            .getId())
            .stream()
            .map(Workspace::getId)
            .filter(accessibleWorkspaceId -> workspaceId == null || accessibleWorkspaceId.equals(workspaceId))
            .collect(Collectors.toUnmodifiableSet());
    }

    private Set<Long> getViewableWorkspaceIds(
        Set<Long> workspaceIds, SearchAssetType searchAssetType, @Nullable Long environmentId) {

        return workspaceIds.stream()
            .filter(workspaceId -> isViewable(workspaceId, searchAssetType, environmentId))
            .collect(Collectors.toUnmodifiableSet());
    }

    private boolean isViewable(long workspaceId, SearchAssetType searchAssetType, @Nullable Long environmentId) {
        String viewScope = searchAssetType.getViewScope();

        if (!searchAssetType.isEnvironmentBound()) {
            return permissionService.hasWorkspaceScope(workspaceId, viewScope);
        }

        if (environmentId == null) {
            return permissionService.hasWorkspaceScopeInEveryEnvironment(workspaceId, viewScope);
        }

        Environment[] environments = Environment.values();

        if (environmentId < 0 || environmentId >= environments.length) {
            return false;
        }

        return permissionService.hasWorkspaceScope(workspaceId, viewScope, environments[environmentId.intValue()]);
    }
}
