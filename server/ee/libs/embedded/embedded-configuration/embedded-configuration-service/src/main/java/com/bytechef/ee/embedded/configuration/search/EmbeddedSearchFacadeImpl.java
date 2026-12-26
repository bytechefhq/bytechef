/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
class EmbeddedSearchFacadeImpl implements EmbeddedSearchFacade {

    private final List<EmbeddedSearchAssetProvider> embeddedSearchAssetProviders;
    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    EmbeddedSearchFacadeImpl(
        List<EmbeddedSearchAssetProvider> embeddedSearchAssetProviders, @Lazy PermissionService permissionService) {

        this.embeddedSearchAssetProviders = List.copyOf(embeddedSearchAssetProviders);
        this.permissionService = permissionService;
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('EMBEDDED_VIEW')")
    public List<EmbeddedSearchResult> search(
        String query, int limit, Set<EmbeddedSearchAssetType> types, @Nullable Long environmentId) {

        return embeddedSearchAssetProviders.stream()
            .filter(embeddedSearchAssetProvider -> types.contains(embeddedSearchAssetProvider.getAssetType()))
            .filter(embeddedSearchAssetProvider -> canView(embeddedSearchAssetProvider, environmentId))
            .flatMap(embeddedSearchAssetProvider -> embeddedSearchAssetProvider.search(query, limit, environmentId)
                .stream())
            .map(EmbeddedSearchResult.class::cast)
            .toList();
    }

    private boolean canView(EmbeddedSearchAssetProvider embeddedSearchAssetProvider, @Nullable Long environmentId) {
        String viewScope = embeddedSearchAssetProvider.getViewScope();

        if (environmentId == null) {
            return permissionService.hasEmbeddedScopeInEveryEnvironment(viewScope);
        }

        Environment[] environments = Environment.values();

        if (environmentId < 0 || environmentId >= environments.length) {
            return false;
        }

        return permissionService.hasEmbeddedScope(viewScope, environments[environmentId.intValue()]);
    }
}
