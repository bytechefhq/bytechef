/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.remote.grpc;

import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorRemoteServiceGrpc;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorResult;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorsResponse;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.FetchApiConnectorByNameRequest;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.FetchApiConnectorRequest;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiConnectorRemoteServiceGrpcServer
    extends ApiConnectorRemoteServiceGrpc.ApiConnectorRemoteServiceImplBase {

    private final ApiConnectorService apiConnectorService;
    private final ApiConnectorProtoMapper apiConnectorProtoMapper;

    @SuppressFBWarnings("EI")
    public ApiConnectorRemoteServiceGrpcServer(
        ApiConnectorService apiConnectorService, ApiConnectorProtoMapper apiConnectorProtoMapper) {

        this.apiConnectorService = apiConnectorService;
        this.apiConnectorProtoMapper = apiConnectorProtoMapper;
    }

    @Override
    public void fetchApiConnector(
        FetchApiConnectorRequest request, StreamObserver<ApiConnectorResult> responseObserver) {

        responseObserver.onNext(
            apiConnectorProtoMapper.toProto(
                apiConnectorService.fetchApiConnector(request.getId())));
        responseObserver.onCompleted();
    }

    @Override
    public void fetchApiConnectorByName(
        FetchApiConnectorByNameRequest request, StreamObserver<ApiConnectorResult> responseObserver) {

        responseObserver.onNext(
            apiConnectorProtoMapper.toProto(
                apiConnectorService.fetchApiConnector(request.getComponentName(), request.getComponentVersion())));
        responseObserver.onCompleted();
    }

    @Override
    public void getApiConnectors(
        Empty request, StreamObserver<ApiConnectorsResponse> responseObserver) {

        responseObserver.onNext(
            apiConnectorProtoMapper.toProto(
                apiConnectorService.getApiConnectors()));
        responseObserver.onCompleted();
    }
}
