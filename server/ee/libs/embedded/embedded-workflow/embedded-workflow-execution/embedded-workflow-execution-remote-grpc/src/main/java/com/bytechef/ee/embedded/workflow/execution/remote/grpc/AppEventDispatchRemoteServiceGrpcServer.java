/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.grpc;

import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchRemoteServiceGrpc;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchResponse;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppEventDispatchRemoteServiceGrpcServer
    extends AppEventDispatchRemoteServiceGrpc.AppEventDispatchRemoteServiceImplBase {

    private final AppEventDispatchFacade appEventDispatchFacade;
    private final AppEventDispatchProtoMapper appEventDispatchProtoMapper;

    @SuppressFBWarnings("EI")
    public AppEventDispatchRemoteServiceGrpcServer(
        AppEventDispatchFacade appEventDispatchFacade, AppEventDispatchProtoMapper appEventDispatchProtoMapper) {

        this.appEventDispatchFacade = appEventDispatchFacade;
        this.appEventDispatchProtoMapper = appEventDispatchProtoMapper;
    }

    @Override
    public void dispatch(AppEventDispatchRequest request, StreamObserver<AppEventDispatchResponse> responseObserver) {
        AppEventDispatchResultDTO appEventDispatchResultDTO = appEventDispatchFacade.dispatch(
            appEventDispatchProtoMapper.toAppEventDispatchRequestDTO(request));

        responseObserver.onNext(appEventDispatchProtoMapper.toProto(appEventDispatchResultDTO));
        responseObserver.onCompleted();
    }
}
