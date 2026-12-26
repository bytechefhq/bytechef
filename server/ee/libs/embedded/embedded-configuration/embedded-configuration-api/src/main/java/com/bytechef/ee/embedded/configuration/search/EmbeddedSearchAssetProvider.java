/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EmbeddedSearchAssetProvider {

    List<? extends EmbeddedSearchResult> search(String query, int limit, @Nullable Long environmentId);

    EmbeddedSearchAssetType getAssetType();

    /**
     * The embedded permission scope a caller needs, in the searched environment, to see this provider's results.
     */
    String getViewScope();
}
