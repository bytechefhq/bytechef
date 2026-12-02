/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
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
class IntegrationSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final IntegrationService integrationService;

    IntegrationSearchAssetProvider(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @Override
    @SuppressWarnings("PMD.UnusedFormalParameter")
    public List<IntegrationSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        return integrationService.getIntegrations()
            .stream()
            .filter(integration -> containsIgnoreCase(getName(integration), queryLower))
            .limit(limit)
            .map(integration -> new IntegrationSearchResult(
                integration.getId(), getName(integration), integration.getDescription()))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.INTEGRATION;
    }

    @Override
    public String getViewScope() {
        return "WORKFLOW_VIEW";
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }

    private static String getName(Integration integration) {
        String name = integration.getName();

        return name == null ? integration.getComponentName() : name;
    }
}
