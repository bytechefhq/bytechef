/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationSearchAssetProviderTest {

    private final IntegrationService integrationService = mock(IntegrationService.class);
    private final IntegrationSearchAssetProvider integrationSearchAssetProvider = new IntegrationSearchAssetProvider(
        integrationService);

    @BeforeEach
    void beforeEach() {
        List<Integration> integrations = List.of(
            createIntegration(1L, "Slack chat", "slack"), createIntegration(2L, null, "slack"),
            createIntegration(3L, "Jira", "jira"));

        when(integrationService.getIntegrations()).thenReturn(integrations);
    }

    @Test
    void testMatchesTheNameOrTheComponentNameWhenUnnamed() {
        List<IntegrationSearchResult> results = integrationSearchAssetProvider.search("SLACK", 10, null);

        assertThat(results).extracting(IntegrationSearchResult::id)
            .containsExactly(1L, 2L);
        assertThat(results).extracting(IntegrationSearchResult::name)
            .containsExactly("Slack chat", "slack");
    }

    @Test
    void testIgnoresTheEnvironmentAndStopsAtTheLimit() {
        List<IntegrationSearchResult> results = integrationSearchAssetProvider.search("slack", 1, 2L);

        assertThat(results).extracting(IntegrationSearchResult::id)
            .containsExactly(1L);
        assertThat(integrationSearchAssetProvider.getAssetType()).isEqualTo(EmbeddedSearchAssetType.INTEGRATION);
    }

    private static Integration createIntegration(long id, String name, String componentName) {
        Integration integration = mock(Integration.class);

        when(integration.getComponentName()).thenReturn(componentName);
        when(integration.getId()).thenReturn(id);
        when(integration.getName()).thenReturn(name);

        return integration;
    }
}
