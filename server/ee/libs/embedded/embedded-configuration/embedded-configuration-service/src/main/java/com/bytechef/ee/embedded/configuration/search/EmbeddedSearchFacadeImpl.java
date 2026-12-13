/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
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

    @SuppressFBWarnings("EI")
    EmbeddedSearchFacadeImpl(List<EmbeddedSearchAssetProvider> embeddedSearchAssetProviders) {
        this.embeddedSearchAssetProviders = List.copyOf(embeddedSearchAssetProviders);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<EmbeddedSearchResult> search(
        String query, int limit, Set<EmbeddedSearchAssetType> types, @Nullable Long environmentId) {

        return embeddedSearchAssetProviders.stream()
            .filter(embeddedSearchAssetProvider -> types.contains(embeddedSearchAssetProvider.getAssetType()))
            .flatMap(embeddedSearchAssetProvider -> embeddedSearchAssetProvider.search(query, limit, environmentId)
                .stream())
            .map(EmbeddedSearchResult.class::cast)
            .toList();
    }
}
