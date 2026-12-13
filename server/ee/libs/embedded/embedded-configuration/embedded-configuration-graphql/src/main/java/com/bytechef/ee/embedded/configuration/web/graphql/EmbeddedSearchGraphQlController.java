/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchFacade;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchResult;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
@ConditionalOnEEVersion
class EmbeddedSearchGraphQlController {

    private static final int DEFAULT_LIMIT = 100;

    private final EmbeddedSearchFacade embeddedSearchFacade;

    @SuppressFBWarnings("EI")
    EmbeddedSearchGraphQlController(EmbeddedSearchFacade embeddedSearchFacade) {
        this.embeddedSearchFacade = embeddedSearchFacade;
    }

    @QueryMapping
    public List<EmbeddedSearchResult> embeddedSearch(
        @Argument String query, @Argument @Nullable Integer limit,
        @Argument @Nullable List<EmbeddedSearchAssetType> types, @Argument @Nullable Long environmentId) {

        int effectiveLimit = limit != null ? limit : DEFAULT_LIMIT;

        Set<EmbeddedSearchAssetType> requestedTypes = types == null || types.isEmpty()
            ? EnumSet.allOf(EmbeddedSearchAssetType.class)
            : EnumSet.copyOf(types);

        return embeddedSearchFacade.search(query, effectiveLimit, requestedTypes, environmentId);
    }
}
