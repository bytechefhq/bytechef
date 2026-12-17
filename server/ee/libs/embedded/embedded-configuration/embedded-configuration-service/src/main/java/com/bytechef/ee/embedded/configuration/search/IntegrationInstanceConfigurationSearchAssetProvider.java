/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class IntegrationInstanceConfigurationSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

    IntegrationInstanceConfigurationSearchAssetProvider(
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService) {

        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
    }

    @Override
    public List<IntegrationInstanceConfigurationSearchResult> search(
        String query, int limit, @Nullable Long environmentId) {

        String queryLower = query.toLowerCase(Locale.ROOT);

        return integrationInstanceConfigurationService.getIntegrationInstanceConfigurations()
            .stream()
            .filter(configuration -> environmentId == null || configuration.getEnvironmentId() == environmentId)
            .filter(configuration -> containsIgnoreCase(configuration.getName(), queryLower))
            .limit(limit)
            .map(configuration -> new IntegrationInstanceConfigurationSearchResult(
                configuration.getId(), configuration.getName(), configuration.getDescription(),
                configuration.getIntegrationId()))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.INTEGRATION_INSTANCE_CONFIGURATION;
    }

    @Override
    public String getViewScope() {
        return "INTEGRATION_INSTANCE_CONFIGURATION_VIEW";
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }
}
