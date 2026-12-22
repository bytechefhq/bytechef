/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.ApiConnectorProtoMapper;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.ApiConnectorRemoteServiceGrpcServer;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.file.storage.domain.FileEntry;
import java.io.IOException;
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
class RemoteApiConnectorServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final ApiConnectorService apiConnectorService = mock(ApiConnectorService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteApiConnectorServiceClient remoteApiConnectorServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ApiConnectorRemoteServiceGrpcServer(apiConnectorService, new ApiConnectorProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteApiConnectorServiceClient = new RemoteApiConnectorServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testFetchApiConnector() {
        ApiConnector apiConnector = createApiConnector();

        when(apiConnectorService.fetchApiConnector(7L)).thenReturn(Optional.of(apiConnector));

        assertThat(remoteApiConnectorServiceClient.fetchApiConnector(7L))
            .get()
            .usingRecursiveComparison()
            .isEqualTo(apiConnector);
        assertThat(remoteApiConnectorServiceClient.fetchApiConnector(8L)).isEmpty();
    }

    @Test
    void testFetchApiConnectorByName() {
        ApiConnector apiConnector = createApiConnector();

        when(apiConnectorService.fetchApiConnector("petStore", 1)).thenReturn(Optional.of(apiConnector));

        assertThat(remoteApiConnectorServiceClient.fetchApiConnector("petStore", 1))
            .get()
            .usingRecursiveComparison()
            .isEqualTo(apiConnector);
        assertThat(remoteApiConnectorServiceClient.fetchApiConnector("petStore", 2)).isEmpty();
    }

    @Test
    void testGetApiConnectors() {
        ApiConnector apiConnector = createApiConnector();

        when(apiConnectorService.getApiConnectors()).thenReturn(List.of(apiConnector));

        assertThat(remoteApiConnectorServiceClient.getApiConnectors())
            .usingRecursiveComparison()
            .isEqualTo(List.of(apiConnector));
    }

    private static ApiConnector createApiConnector() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setConnectorVersion(1);
        apiConnector.setDefinition(new FileEntry("petStore.json", "json", "application/json", "file:/petStore.json"));
        apiConnector.setDescription("Pets");
        apiConnector.setEnabled(true);
        apiConnector.setId(7L);
        apiConnector.setName("petStore");
        apiConnector.setSpecification(new FileEntry("petStore.yaml", "yaml", "text/yaml", "file:/petStore.yaml"));
        apiConnector.setTitle("Pet Store");
        apiConnector.setVersion(3);

        return apiConnector;
    }
}
