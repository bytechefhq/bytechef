/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.client.facade;

import com.bytechef.ee.platform.external.invocation.log.dto.ExternalInvocationLogDTO;
import com.bytechef.ee.platform.external.invocation.log.facade.ExternalInvocationLogFacade;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.ExternalInvocationEventProtoMapper;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogRemoteServiceGrpc;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogsRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteExternalInvocationLogFacadeClient implements ExternalInvocationLogFacade {

    private static final String EXECUTION_APP = "execution-app";

    private final ExternalInvocationEventProtoMapper externalInvocationEventProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteExternalInvocationLogFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.externalInvocationEventProtoMapper = new ExternalInvocationEventProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public Page<ExternalInvocationLogDTO> getExternalInvocationLogs(
        PlatformType type, @Nullable Long environmentId, @Nullable ExternalInvocationSource source,
        @Nullable ExternalInvocationStatus status, @Nullable Long mcpServerId, @Nullable Long a2aServerId,
        @Nullable Long connectedUserId, @Nullable Long integrationInstanceId, @Nullable Long appId,
        @Nullable Instant startDate, @Nullable Instant endDate, int pageNumber) {

        ExternalInvocationLogsRequest.Builder builder = toBuilder(
            type, source, status, mcpServerId, a2aServerId, connectedUserId, integrationInstanceId, appId, startDate,
            endDate, pageNumber);

        if (environmentId != null) {
            builder.setEnvironmentId(environmentId);
        }

        return externalInvocationEventProtoMapper.toPage(getStub().getExternalInvocationLogs(builder.build()));
    }

    @Override
    public Page<ExternalInvocationLogDTO> getWorkspaceExternalInvocationLogs(
        PlatformType type, long workspaceId, long environmentId, @Nullable ExternalInvocationSource source,
        @Nullable ExternalInvocationStatus status, @Nullable Long mcpServerId, @Nullable Long a2aServerId,
        @Nullable Long connectedUserId, @Nullable Long integrationInstanceId, @Nullable Long appId,
        @Nullable Long appInstanceId, @Nullable Instant startDate, @Nullable Instant endDate, int pageNumber) {

        ExternalInvocationLogsRequest.Builder builder = toBuilder(
            type, source, status, mcpServerId, a2aServerId, connectedUserId, integrationInstanceId, appId, startDate,
            endDate, pageNumber);

        builder.setEnvironmentId(environmentId);
        builder.setWorkspaceId(workspaceId);

        if (appInstanceId != null) {
            builder.setAppInstanceId(appInstanceId);
        }

        return externalInvocationEventProtoMapper.toPage(
            getStub().getWorkspaceExternalInvocationLogs(builder.build()));
    }

    private ExternalInvocationLogRemoteServiceGrpc.ExternalInvocationLogRemoteServiceBlockingStub getStub() {
        return ExternalInvocationLogRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private static ExternalInvocationLogsRequest.Builder toBuilder(
        PlatformType type, @Nullable ExternalInvocationSource source,
        @Nullable ExternalInvocationStatus status, @Nullable Long mcpServerId, @Nullable Long a2aServerId,
        @Nullable Long connectedUserId, @Nullable Long integrationInstanceId, @Nullable Long appId,
        @Nullable Instant startDate, @Nullable Instant endDate, int pageNumber) {

        ExternalInvocationLogsRequest.Builder builder = ExternalInvocationLogsRequest.newBuilder()
            .setPageNumber(pageNumber)
            .setType(type.name());

        if (source != null) {
            builder.setSource(source.name());
        }

        if (status != null) {
            builder.setStatus(status.name());
        }

        if (mcpServerId != null) {
            builder.setMcpServerId(mcpServerId);
        }

        if (a2aServerId != null) {
            builder.setA2AServerId(a2aServerId);
        }

        if (connectedUserId != null) {
            builder.setConnectedUserId(connectedUserId);
        }

        if (integrationInstanceId != null) {
            builder.setIntegrationInstanceId(integrationInstanceId);
        }

        if (appId != null) {
            builder.setAppId(appId);
        }

        if (startDate != null) {
            builder.setStartDate(startDate.toString());
        }

        if (endDate != null) {
            builder.setEndDate(endDate.toString());
        }

        return builder;
    }
}
