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
public record AutomationProjectConfigurationSearchResult(
    Long id, String name, @Nullable String description, Long projectId, String projectName)
    implements EmbeddedSearchResult {

    @Override
    public EmbeddedSearchAssetType type() {
        return EmbeddedSearchAssetType.AUTOMATION_PROJECT_CONFIGURATION;
    }
}
