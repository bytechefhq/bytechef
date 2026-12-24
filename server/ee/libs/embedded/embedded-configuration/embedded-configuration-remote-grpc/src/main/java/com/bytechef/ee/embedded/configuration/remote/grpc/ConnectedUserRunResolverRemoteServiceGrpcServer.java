/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserRunResolverRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserRunResult;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserRun;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ResolveConnectedUserRunRequest;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserRunResolverRemoteServiceGrpcServer
    extends ConnectedUserRunResolverRemoteServiceGrpc.ConnectedUserRunResolverRemoteServiceImplBase {

    private final ConnectedUserRunResolver connectedUserRunResolver;

    @SuppressFBWarnings("EI")
    public ConnectedUserRunResolverRemoteServiceGrpcServer(ConnectedUserRunResolver connectedUserRunResolver) {
        this.connectedUserRunResolver = connectedUserRunResolver;
    }

    @Override
    public void resolve(
        ResolveConnectedUserRunRequest request, StreamObserver<ConnectedUserRunResult> responseObserver) {

        Optional<ConnectedUserRun> connectedUserRunOptional = connectedUserRunResolver.resolve(
            request.hasWorkflowId() ? request.getWorkflowId() : null,
            request.hasPlatformType() ? PlatformType.valueOf(request.getPlatformType()) : null,
            request.getEditorEnvironment(), request.hasJobPrincipalId() ? request.getJobPrincipalId() : null);

        ConnectedUserRunResult.Builder builder = ConnectedUserRunResult.newBuilder();

        connectedUserRunOptional.ifPresent(
            connectedUserRun -> builder.setConnectedUserRun(toProto(connectedUserRun)));

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static RemoteConnectedUserRun toProto(ConnectedUserRun connectedUserRun) {
        Environment environment = connectedUserRun.environment();

        RemoteConnectedUserRun.Builder builder = RemoteConnectedUserRun.newBuilder()
            .setConnectedUserId(connectedUserRun.connectedUserId())
            .setEnvironment(environment.ordinal())
            .setExternalUserId(connectedUserRun.externalUserId());

        String agentWorkflowUuid = connectedUserRun.agentWorkflowUuid();

        if (agentWorkflowUuid != null) {
            builder.setAgentWorkflowUuid(agentWorkflowUuid);
        }

        return builder.build();
    }
}
