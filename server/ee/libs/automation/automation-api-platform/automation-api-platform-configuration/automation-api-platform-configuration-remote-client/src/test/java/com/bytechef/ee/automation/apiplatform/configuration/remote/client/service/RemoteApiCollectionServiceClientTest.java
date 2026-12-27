/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionProtoMapper;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionRemoteServiceGrpcServer;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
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
class RemoteApiCollectionServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final ApiCollectionService apiCollectionService = mock(ApiCollectionService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteApiCollectionServiceClient remoteApiCollectionServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ApiCollectionRemoteServiceGrpcServer(apiCollectionService, new ApiCollectionProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteApiCollectionServiceClient = new RemoteApiCollectionServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetApiCollections() {
        ApiCollection apiCollection = new ApiCollection();

        apiCollection.setCollectionVersion(1);
        apiCollection.setContextPath("orders");
        apiCollection.setDescription("Orders API");
        apiCollection.setId(7L);
        apiCollection.setName("Orders");
        apiCollection.setProjectDeploymentId(9L);
        apiCollection.setTagIds(List.of(4L));
        apiCollection.setUuid(UUID.randomUUID());
        apiCollection.setVersion(2);

        when(apiCollectionService.getApiCollections(null, Environment.STAGING, null, null))
            .thenReturn(List.of(apiCollection));
        when(apiCollectionService.getApiCollections(1L, Environment.PRODUCTION, 2L, 3L)).thenReturn(List.of());

        List<ApiCollection> apiCollections = remoteApiCollectionServiceClient.getApiCollections(
            null, Environment.STAGING, null, null);

        assertThat(apiCollections)
            .usingRecursiveComparison()
            .isEqualTo(List.of(apiCollection));
        assertThat(remoteApiCollectionServiceClient.getApiCollections(1L, Environment.PRODUCTION, 2L, 3L)).isEmpty();
    }
}
