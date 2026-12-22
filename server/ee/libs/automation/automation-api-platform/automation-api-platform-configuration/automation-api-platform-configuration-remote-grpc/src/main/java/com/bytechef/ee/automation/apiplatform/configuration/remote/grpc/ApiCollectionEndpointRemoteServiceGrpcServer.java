/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.grpc;

import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionEndpointRemoteServiceGrpc;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionEndpointsResponse;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.GetApiEndpointsRequest;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiCollectionEndpointRemoteServiceGrpcServer
    extends ApiCollectionEndpointRemoteServiceGrpc.ApiCollectionEndpointRemoteServiceImplBase {

    private final ApiCollectionEndpointService apiCollectionEndpointService;
    private final ApiCollectionEndpointProtoMapper apiCollectionEndpointProtoMapper;

    @SuppressFBWarnings("EI")
    public ApiCollectionEndpointRemoteServiceGrpcServer(
        ApiCollectionEndpointService apiCollectionEndpointService,
        ApiCollectionEndpointProtoMapper apiCollectionEndpointProtoMapper) {

        this.apiCollectionEndpointService = apiCollectionEndpointService;
        this.apiCollectionEndpointProtoMapper = apiCollectionEndpointProtoMapper;
    }

    @Override
    public void getApiEndpoints(
        GetApiEndpointsRequest request, StreamObserver<ApiCollectionEndpointsResponse> responseObserver) {

        responseObserver.onNext(
            apiCollectionEndpointProtoMapper.toProto(
                apiCollectionEndpointService.getApiEndpoints(request.getApiCollectionId())));
        responseObserver.onCompleted();
    }
}
