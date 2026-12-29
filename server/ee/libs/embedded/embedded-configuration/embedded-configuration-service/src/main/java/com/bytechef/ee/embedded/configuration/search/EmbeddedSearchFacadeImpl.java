/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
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

        String currentTenantId = TenantContext.getCurrentTenantId();
        SecurityContext securityContext = SecurityContextHolder.getContext();

        List<CompletableFuture<List<? extends EmbeddedSearchResult>>> futures = new ArrayList<>();

        for (EmbeddedSearchAssetProvider embeddedSearchAssetProvider : embeddedSearchAssetProviders) {
            if (!types.contains(embeddedSearchAssetProvider.getAssetType())) {
                continue;
            }

            futures.add(
                CompletableFuture.supplyAsync(() -> {
                    SecurityContextHolder.setContext(securityContext);

                    try {
                        return TenantContext.callWithTenantId(
                            currentTenantId, () -> embeddedSearchAssetProvider.search(query, limit, environmentId));
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
        }

        CompletableFuture<Void> allFutures = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));

        allFutures.join();

        List<EmbeddedSearchResult> results = new ArrayList<>();

        for (CompletableFuture<List<? extends EmbeddedSearchResult>> future : futures) {
            results.addAll(future.join());
        }

        return results;
    }
}
