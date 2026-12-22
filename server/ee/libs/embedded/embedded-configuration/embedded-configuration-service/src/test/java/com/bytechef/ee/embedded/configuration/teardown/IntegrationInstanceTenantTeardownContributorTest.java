/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.teardown;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class IntegrationInstanceTenantTeardownContributorTest {

    private final ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService = mock(
        IntegrationInstanceConfigurationService.class);
    private final IntegrationInstanceFacade integrationInstanceFacade = mock(IntegrationInstanceFacade.class);
    private final IntegrationInstanceService integrationInstanceService = mock(IntegrationInstanceService.class);
    private final IntegrationInstanceTenantTeardownContributor integrationInstanceTenantTeardownContributor =
        new IntegrationInstanceTenantTeardownContributor(
            connectedUserService, integrationInstanceConfigurationService, integrationInstanceFacade,
            integrationInstanceService);

    @Test
    void testTearDownKeepsAConfigurationEnabledUntilItsTriggersAreDisabled() {
        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations = List.of(
            integrationInstanceConfiguration(1L, true), integrationInstanceConfiguration(2L, false),
            integrationInstanceConfiguration(3L, true));
        List<IntegrationInstance> failingIntegrationInstances = List.of(
            integrationInstance(11L, 101L, true), integrationInstance(12L, 101L, true));
        List<IntegrationInstance> skippedIntegrationInstances = List.of(
            integrationInstance(31L, 101L, false), integrationInstance(32L, 102L, true));

        when(integrationInstanceConfigurationService.getIntegrationInstanceConfigurations())
            .thenReturn(integrationInstanceConfigurations);
        when(integrationInstanceService.getIntegrationInstances(1L)).thenReturn(failingIntegrationInstances);
        when(integrationInstanceService.getIntegrationInstances(3L)).thenReturn(skippedIntegrationInstances);

        mockConnectedUser(101L, true);
        mockConnectedUser(102L, false);

        when(integrationInstanceFacade.disableIntegrationInstanceTriggers(11L)).thenReturn(List.of("trigger failed"));

        assertThat(integrationInstanceTenantTeardownContributor.tearDown())
            .containsExactly("integration instance 11, trigger failed");

        verify(integrationInstanceFacade).disableIntegrationInstanceTriggers(12L);
        verify(integrationInstanceFacade, never()).disableIntegrationInstanceTriggers(31L);
        verify(integrationInstanceFacade, never()).disableIntegrationInstanceTriggers(32L);
        verify(integrationInstanceConfigurationService, never()).updateEnabled(eq(1L), anyBoolean());
        verify(integrationInstanceConfigurationService, never()).updateEnabled(eq(2L), anyBoolean());
        verify(integrationInstanceConfigurationService).updateEnabled(3L, false);
    }

    private void mockConnectedUser(long id, boolean enabled) {
        ConnectedUser connectedUser = mock(ConnectedUser.class);

        when(connectedUser.isEnabled()).thenReturn(enabled);
        when(connectedUserService.getConnectedUser(id)).thenReturn(connectedUser);
    }

    private static IntegrationInstance integrationInstance(long id, long connectedUserId, boolean enabled) {
        IntegrationInstance integrationInstance = mock(IntegrationInstance.class);

        when(integrationInstance.getConnectedUserId()).thenReturn(connectedUserId);
        when(integrationInstance.getId()).thenReturn(id);
        when(integrationInstance.isEnabled()).thenReturn(enabled);

        return integrationInstance;
    }

    private static IntegrationInstanceConfiguration integrationInstanceConfiguration(long id, boolean enabled) {
        IntegrationInstanceConfiguration integrationInstanceConfiguration = mock(
            IntegrationInstanceConfiguration.class);

        when(integrationInstanceConfiguration.getId()).thenReturn(id);
        when(integrationInstanceConfiguration.isEnabled()).thenReturn(enabled);

        return integrationInstanceConfiguration;
    }
}
