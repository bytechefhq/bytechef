/*
 * Copyright 2025 ByteChef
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
public record IntegrationInstanceConfigurationSearchResult(Long id, String name, @Nullable String description,
    Long integrationId) implements EmbeddedSearchResult {

    @Override
    public EmbeddedSearchAssetType type() {
        return EmbeddedSearchAssetType.INTEGRATION_INSTANCE_CONFIGURATION;
    }
}
