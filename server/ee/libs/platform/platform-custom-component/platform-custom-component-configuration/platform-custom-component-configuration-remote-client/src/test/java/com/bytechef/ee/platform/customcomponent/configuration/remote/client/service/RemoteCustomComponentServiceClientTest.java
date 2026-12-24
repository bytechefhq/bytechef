/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.CustomComponentProtoMapper;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.CustomComponentRemoteServiceGrpcServer;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.file.storage.domain.FileEntry;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteCustomComponentServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final CustomComponentService customComponentService = mock(CustomComponentService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteCustomComponentServiceClient remoteCustomComponentServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new CustomComponentRemoteServiceGrpcServer(customComponentService,
                new CustomComponentProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteCustomComponentServiceClient = new RemoteCustomComponentServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testFetchCustomComponent() {
        CustomComponent customComponent = createCustomComponent();

        when(customComponentService.fetchCustomComponent("acmeTasks", 2)).thenReturn(Optional.of(customComponent));

        assertThat(remoteCustomComponentServiceClient.fetchCustomComponent("acmeTasks", 2))
            .get()
            .usingRecursiveComparison()
            .isEqualTo(customComponent);
        assertThat(remoteCustomComponentServiceClient.fetchCustomComponent("acmeTasks", 3)).isEmpty();
    }

    @Test
    void testGetCustomComponents() {
        CustomComponent customComponent = createCustomComponent();

        when(customComponentService.getCustomComponents()).thenReturn(List.of(customComponent));

        assertThat(remoteCustomComponentServiceClient.getCustomComponents())
            .usingRecursiveComparison()
            .isEqualTo(List.of(customComponent));
    }

    private static CustomComponent createCustomComponent() {
        CustomComponent customComponent = new CustomComponent();

        customComponent.setComponent(new FileEntry("acmeTasks_2.js", "js", "text/javascript", "file:/acmeTasks_2.js"));
        customComponent.setComponentVersion(2);
        customComponent.setDescription("Tasks of Acme");
        customComponent.setEnabled(true);
        customComponent.setId(7L);
        customComponent.setLanguage(CustomComponent.Language.JAVASCRIPT);
        customComponent.setName("acmeTasks");
        customComponent.setPublishedDate(Instant.parse("2026-12-23T10:00:00Z"));
        customComponent.setStatus(CustomComponent.Status.PUBLISHED);
        customComponent.setTitle("Acme Tasks");
        customComponent.setVersion(3);

        return customComponent;
    }
}
