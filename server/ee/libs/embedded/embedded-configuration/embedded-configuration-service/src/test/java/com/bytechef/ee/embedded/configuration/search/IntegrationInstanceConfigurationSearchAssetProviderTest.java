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

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationInstanceConfigurationSearchAssetProviderTest {

    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService =
        mock(IntegrationInstanceConfigurationService.class);
    private final IntegrationInstanceConfigurationSearchAssetProvider searchAssetProvider =
        new IntegrationInstanceConfigurationSearchAssetProvider(integrationInstanceConfigurationService);

    @BeforeEach
    void beforeEach() {
        List<IntegrationInstanceConfiguration> configurations = List.of(
            createConfiguration(1L, "Slack development", 0L), createConfiguration(2L, "Slack production", 2L),
            createConfiguration(3L, null, 2L));

        when(integrationInstanceConfigurationService.getIntegrationInstanceConfigurations())
            .thenReturn(configurations);
    }

    @Test
    void testReturnsConfigurationsOfEveryEnvironmentWithoutEnvironment() {
        List<IntegrationInstanceConfigurationSearchResult> results = searchAssetProvider.search("slack", 10, null);

        assertThat(results).extracting(IntegrationInstanceConfigurationSearchResult::id)
            .containsExactly(1L, 2L);
        assertThat(results).extracting(IntegrationInstanceConfigurationSearchResult::integrationId)
            .containsOnly(5L);
    }

    @Test
    void testReturnsOnlyConfigurationsOfTheEnvironment() {
        List<IntegrationInstanceConfigurationSearchResult> results = searchAssetProvider.search("slack", 10, 2L);

        assertThat(results).extracting(IntegrationInstanceConfigurationSearchResult::id)
            .containsExactly(2L);
        assertThat(searchAssetProvider.getAssetType())
            .isEqualTo(EmbeddedSearchAssetType.INTEGRATION_INSTANCE_CONFIGURATION);
    }

    private static IntegrationInstanceConfiguration createConfiguration(long id, String name, long environmentId) {
        IntegrationInstanceConfiguration configuration = mock(IntegrationInstanceConfiguration.class);

        when(configuration.getEnvironmentId()).thenReturn(environmentId);
        when(configuration.getId()).thenReturn(id);
        when(configuration.getIntegrationId()).thenReturn(5L);
        when(configuration.getName()).thenReturn(name);

        return configuration;
    }
}
