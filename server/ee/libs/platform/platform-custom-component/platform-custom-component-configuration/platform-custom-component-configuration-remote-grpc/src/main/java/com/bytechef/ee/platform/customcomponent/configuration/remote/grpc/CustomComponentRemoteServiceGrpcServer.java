/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.remote.grpc;

import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentRemoteServiceGrpc;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentResult;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentsResponse;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.FetchCustomComponentRequest;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CustomComponentRemoteServiceGrpcServer
    extends CustomComponentRemoteServiceGrpc.CustomComponentRemoteServiceImplBase {

    private final CustomComponentService customComponentService;
    private final CustomComponentProtoMapper customComponentProtoMapper;

    @SuppressFBWarnings("EI")
    public CustomComponentRemoteServiceGrpcServer(
        CustomComponentService customComponentService, CustomComponentProtoMapper customComponentProtoMapper) {

        this.customComponentService = customComponentService;
        this.customComponentProtoMapper = customComponentProtoMapper;
    }

    @Override
    public void fetchCustomComponent(
        FetchCustomComponentRequest request, StreamObserver<CustomComponentResult> responseObserver) {

        responseObserver.onNext(
            customComponentProtoMapper.toProto(
                customComponentService.fetchCustomComponent(request.getName(), request.getVersion())));
        responseObserver.onCompleted();
    }

    @Override
    public void getCustomComponents(
        Empty request, StreamObserver<CustomComponentsResponse> responseObserver) {

        responseObserver.onNext(
            customComponentProtoMapper.toProto(
                customComponentService.getCustomComponents()));
        responseObserver.onCompleted();
    }
}
