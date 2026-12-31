/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.client.service;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionEndpointProtoMapper;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionEndpointRemoteServiceGrpc;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.GetApiEndpointsRequest;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteApiCollectionEndpointServiceClient implements ApiCollectionEndpointService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final ApiCollectionEndpointProtoMapper apiCollectionEndpointProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteApiCollectionEndpointServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.apiCollectionEndpointProtoMapper = new ApiCollectionEndpointProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public ApiCollectionEndpoint create(ApiCollectionEndpoint apiCollectionEndpoint) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<ApiCollectionEndpoint> fetchApiCollectionEndpoint(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiCollectionEndpoint getOpenApiEndpoint(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ApiCollectionEndpoint> getApiEndpoints(long apiCollectionId) {
        return apiCollectionEndpointProtoMapper.toApiCollectionEndpoints(
            getStub().getApiEndpoints(
                GetApiEndpointsRequest.newBuilder()
                    .setApiCollectionId(apiCollectionId)
                    .build()));
    }

    @Override
    public ApiCollectionEndpoint update(ApiCollectionEndpoint apiCollectionEndpoint) {
        throw new UnsupportedOperationException();
    }

    private ApiCollectionEndpointRemoteServiceGrpc.ApiCollectionEndpointRemoteServiceBlockingStub getStub() {
        return ApiCollectionEndpointRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
