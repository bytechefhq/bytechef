/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.remote.grpc.ComponentRuleSettingsRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteComponentRuleSettingsServiceClientTest {

    private final ComponentRuleSettingsService componentRuleSettingsService = mock(ComponentRuleSettingsService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteComponentRuleSettingsServiceClient remoteComponentRuleSettingsServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ComponentRuleSettingsRemoteServiceGrpcServer(componentRuleSettingsService), List.of(), List.of());

        remoteComponentRuleSettingsServiceClient = new RemoteComponentRuleSettingsServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetSettingsOfAWorkspace() {
        when(componentRuleSettingsService.getSettings(3L)).thenReturn(new ComponentRuleSettings(true, 24));

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(3L))
            .isEqualTo(new ComponentRuleSettings(true, 24));
    }

    @Test
    void testGetSettingsWithoutAWorkspaceSendsNoWorkspaceId() {
        when(componentRuleSettingsService.getSettings(null)).thenReturn(new ComponentRuleSettings(true, 24));

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(null))
            .isEqualTo(new ComponentRuleSettings(true, 24));
    }

    @Test
    void testGetSettingsFallsBackToTheDefaultWhenTheRequestFails() {
        when(componentRuleSettingsService.getSettings(3L)).thenThrow(new IllegalStateException("failed"));

        assertThat(remoteComponentRuleSettingsServiceClient.getSettings(3L)).isEqualTo(ComponentRuleSettings.DEFAULT);
    }
}
