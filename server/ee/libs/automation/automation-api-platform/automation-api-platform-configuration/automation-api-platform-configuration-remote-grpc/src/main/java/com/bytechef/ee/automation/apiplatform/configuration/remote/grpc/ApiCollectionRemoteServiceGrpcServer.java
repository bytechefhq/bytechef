/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.grpc;

import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionRemoteServiceGrpc;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionsResponse;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.GetApiCollectionsRequest;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiCollectionRemoteServiceGrpcServer
    extends ApiCollectionRemoteServiceGrpc.ApiCollectionRemoteServiceImplBase {

    private final ApiCollectionService apiCollectionService;
    private final ApiCollectionProtoMapper apiCollectionProtoMapper;

    @SuppressFBWarnings("EI")
    public ApiCollectionRemoteServiceGrpcServer(
        ApiCollectionService apiCollectionService, ApiCollectionProtoMapper apiCollectionProtoMapper) {

        this.apiCollectionService = apiCollectionService;
        this.apiCollectionProtoMapper = apiCollectionProtoMapper;
    }

    @Override
    public void getApiCollections(
        GetApiCollectionsRequest request, StreamObserver<ApiCollectionsResponse> responseObserver) {

        responseObserver.onNext(
            apiCollectionProtoMapper.toProto(
                apiCollectionService.getApiCollections(request.hasWorkspaceId() ? request.getWorkspaceId() : null,
                    Environment.valueOf(request.getEnvironment()),
                    request.hasProjectId() ? request.getProjectId() : null,
                    request.hasTagId() ? request.getTagId() : null)));
        responseObserver.onCompleted();
    }
}
