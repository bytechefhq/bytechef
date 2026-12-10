/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.grpc;

import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogRemoteServiceGrpc;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogRequest;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogResult;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.RecordExternalInvocationRequest;
import com.bytechef.ee.platform.external.invocation.log.service.ExternalInvocationLogService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ExternalInvocationLogRemoteServiceGrpcServer
    extends ExternalInvocationLogRemoteServiceGrpc.ExternalInvocationLogRemoteServiceImplBase {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final ExternalInvocationEventProtoMapper externalInvocationEventProtoMapper;
    private final ExternalInvocationLogService externalInvocationLogService;

    @SuppressFBWarnings("EI")
    public ExternalInvocationLogRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher,
        ExternalInvocationEventProtoMapper externalInvocationEventProtoMapper,
        ExternalInvocationLogService externalInvocationLogService) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.externalInvocationEventProtoMapper = externalInvocationEventProtoMapper;
        this.externalInvocationLogService = externalInvocationLogService;
    }

    @Override
    public void
        recordExternalInvocation(RecordExternalInvocationRequest request, StreamObserver<Empty> responseObserver) {
        applicationEventPublisher.publishEvent(externalInvocationEventProtoMapper.toExternalInvocationEvent(request));

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void fetchLastFailedExternalInvocationLog(
        ExternalInvocationLogRequest request, StreamObserver<ExternalInvocationLogResult> responseObserver) {

        responseObserver.onNext(
            externalInvocationEventProtoMapper.toProto(
                externalInvocationLogService.fetchLastFailedExternalInvocationLog(
                    PlatformType.valueOf(request.getType()), request.getEnvironment())));
        responseObserver.onCompleted();
    }

    @Override
    public void hasExternalInvocationLog(
        ExternalInvocationLogRequest request, StreamObserver<BoolResponse> responseObserver) {

        boolean hasExternalInvocationLog = externalInvocationLogService.hasExternalInvocationLog(
            PlatformType.valueOf(request.getType()), request.getEnvironment(),
            ExternalInvocationStatus.valueOf(request.getStatus()));

        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(hasExternalInvocationLog)
                .build());
        responseObserver.onCompleted();
    }
}
