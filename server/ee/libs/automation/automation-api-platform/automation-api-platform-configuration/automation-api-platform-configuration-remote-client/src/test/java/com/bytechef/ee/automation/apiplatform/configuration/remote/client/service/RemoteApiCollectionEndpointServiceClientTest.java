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

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionEndpointProtoMapper;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionEndpointRemoteServiceGrpcServer;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import java.io.IOException;
import java.util.List;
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
class RemoteApiCollectionEndpointServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final ApiCollectionEndpointService apiCollectionEndpointService = mock(ApiCollectionEndpointService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteApiCollectionEndpointServiceClient remoteApiCollectionEndpointServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ApiCollectionEndpointRemoteServiceGrpcServer(apiCollectionEndpointService,
                new ApiCollectionEndpointProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteApiCollectionEndpointServiceClient = new RemoteApiCollectionEndpointServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetApiEndpoints() {
        ApiCollectionEndpoint apiCollectionEndpoint = new ApiCollectionEndpoint();

        apiCollectionEndpoint.setApiCollectionId(7L);
        apiCollectionEndpoint.setHttpMethod(HttpMethod.POST);
        apiCollectionEndpoint.setId(8L);
        apiCollectionEndpoint.setName("Create order");
        apiCollectionEndpoint.setPath("orders/{id}");
        apiCollectionEndpoint.setProjectDeploymentWorkflowId(9L);
        apiCollectionEndpoint.setVersion(2);

        when(apiCollectionEndpointService.getApiEndpoints(7L)).thenReturn(List.of(apiCollectionEndpoint));

        assertThat(remoteApiCollectionEndpointServiceClient.getApiEndpoints(7L))
            .usingRecursiveComparison()
            .isEqualTo(List.of(apiCollectionEndpoint));
    }
}
