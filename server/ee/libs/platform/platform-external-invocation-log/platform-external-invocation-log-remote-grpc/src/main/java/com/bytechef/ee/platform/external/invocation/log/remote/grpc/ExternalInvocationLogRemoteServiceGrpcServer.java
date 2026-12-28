/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.grpc;

import com.bytechef.ee.platform.external.invocation.log.dto.ExternalInvocationLogDTO;
import com.bytechef.ee.platform.external.invocation.log.facade.ExternalInvocationLogFacade;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogPage;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogRemoteServiceGrpc;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogRequest;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogResult;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogsRequest;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.RecordExternalInvocationRequest;
import com.bytechef.ee.platform.external.invocation.log.service.ExternalInvocationLogService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ExternalInvocationLogRemoteServiceGrpcServer
    extends ExternalInvocationLogRemoteServiceGrpc.ExternalInvocationLogRemoteServiceImplBase {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final ExternalInvocationEventProtoMapper externalInvocationEventProtoMapper;
    private final ExternalInvocationLogFacade externalInvocationLogFacade;
    private final ExternalInvocationLogService externalInvocationLogService;

    @SuppressFBWarnings("EI")
    public ExternalInvocationLogRemoteServiceGrpcServer(
        ApplicationEventPublisher applicationEventPublisher,
        ExternalInvocationEventProtoMapper externalInvocationEventProtoMapper,
        ExternalInvocationLogFacade externalInvocationLogFacade,
        ExternalInvocationLogService externalInvocationLogService) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.externalInvocationEventProtoMapper = externalInvocationEventProtoMapper;
        this.externalInvocationLogFacade = externalInvocationLogFacade;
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

    @Override
    public void getExternalInvocationLogs(
        ExternalInvocationLogsRequest request, StreamObserver<ExternalInvocationLogPage> responseObserver) {

        Page<ExternalInvocationLogDTO> page = externalInvocationLogFacade.getExternalInvocationLogs(
            PlatformType.valueOf(request.getType()), request.hasEnvironmentId() ? request.getEnvironmentId() : null,
            request.hasSource() ? ExternalInvocationSource.valueOf(request.getSource()) : null,
            request.hasStatus() ? ExternalInvocationStatus.valueOf(request.getStatus()) : null,
            request.hasMcpServerId() ? request.getMcpServerId() : null,
            request.hasA2AServerId() ? request.getA2AServerId() : null,
            request.hasConnectedUserId() ? request.getConnectedUserId() : null,
            request.hasIntegrationInstanceId() ? request.getIntegrationInstanceId() : null,
            request.hasAppId() ? request.getAppId() : null,
            request.hasStartDate() ? Instant.parse(request.getStartDate()) : null,
            request.hasEndDate() ? Instant.parse(request.getEndDate()) : null, request.getPageNumber());

        responseObserver.onNext(externalInvocationEventProtoMapper.toProto(page));
        responseObserver.onCompleted();
    }

    @Override
    public void getWorkspaceExternalInvocationLogs(
        ExternalInvocationLogsRequest request, StreamObserver<ExternalInvocationLogPage> responseObserver) {

        Page<ExternalInvocationLogDTO> page = externalInvocationLogFacade.getWorkspaceExternalInvocationLogs(
            PlatformType.valueOf(request.getType()), request.getWorkspaceId(), request.getEnvironmentId(),
            request.hasSource() ? ExternalInvocationSource.valueOf(request.getSource()) : null,
            request.hasStatus() ? ExternalInvocationStatus.valueOf(request.getStatus()) : null,
            request.hasMcpServerId() ? request.getMcpServerId() : null,
            request.hasA2AServerId() ? request.getA2AServerId() : null,
            request.hasConnectedUserId() ? request.getConnectedUserId() : null,
            request.hasIntegrationInstanceId() ? request.getIntegrationInstanceId() : null,
            request.hasAppId() ? request.getAppId() : null,
            request.hasAppInstanceId() ? request.getAppInstanceId() : null,
            request.hasStartDate() ? Instant.parse(request.getStartDate()) : null,
            request.hasEndDate() ? Instant.parse(request.getEndDate()) : null, request.getPageNumber());

        responseObserver.onNext(externalInvocationEventProtoMapper.toProto(page));
        responseObserver.onCompleted();
    }
}
