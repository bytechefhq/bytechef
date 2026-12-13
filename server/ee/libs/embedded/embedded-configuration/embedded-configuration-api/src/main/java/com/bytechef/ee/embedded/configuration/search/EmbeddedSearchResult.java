/*
 * Copyright 2026 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EmbeddedSearchResult {

    Long id();

    String name();

    @Nullable
    String description();

    EmbeddedSearchAssetType type();
}
