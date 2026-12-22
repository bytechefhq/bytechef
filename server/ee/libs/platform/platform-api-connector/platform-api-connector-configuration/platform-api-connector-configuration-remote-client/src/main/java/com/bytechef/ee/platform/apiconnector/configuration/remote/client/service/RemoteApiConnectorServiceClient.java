/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.remote.client.service;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.ApiConnectorProtoMapper;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorRemoteServiceGrpc;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.FetchApiConnectorByNameRequest;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.FetchApiConnectorRequest;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.google.protobuf.Empty;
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
public class RemoteApiConnectorServiceClient implements ApiConnectorService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final ApiConnectorProtoMapper apiConnectorProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteApiConnectorServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.apiConnectorProtoMapper = new ApiConnectorProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public ApiConnector create(ApiConnector apiConnector) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiConnector getApiConnector(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<ApiConnector> fetchApiConnector(long id) {
        return apiConnectorProtoMapper.toApiConnector(
            getStub().fetchApiConnector(
                FetchApiConnectorRequest.newBuilder()
                    .setId(id)
                    .build()));
    }

    @Override
    public Optional<ApiConnector> fetchApiConnector(String componentName, int componentVersion) {
        return apiConnectorProtoMapper.toApiConnector(
            getStub().fetchApiConnectorByName(
                FetchApiConnectorByNameRequest.newBuilder()
                    .setComponentName(componentName)
                    .setComponentVersion(componentVersion)
                    .build()));
    }

    @Override
    public List<ApiConnector> getApiConnectors() {
        return apiConnectorProtoMapper.toApiConnectors(
            getStub().getApiConnectors(Empty.getDefaultInstance()));
    }

    @Override
    public ApiConnector update(ApiConnector apiConnector) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiConnector enableApiConnector(long id, boolean enable) {
        throw new UnsupportedOperationException();
    }

    private ApiConnectorRemoteServiceGrpc.ApiConnectorRemoteServiceBlockingStub getStub() {
        return ApiConnectorRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
