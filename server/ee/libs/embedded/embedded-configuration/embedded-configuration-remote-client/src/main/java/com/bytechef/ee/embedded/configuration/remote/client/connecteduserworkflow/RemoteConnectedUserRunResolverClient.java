/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.connecteduserworkflow;

import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.remote.grpc.EmbeddedConfigurationProtoMapper;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserRunResolverRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ConnectedUserRunResult;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteConnectedUserRun;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ResolveConnectedUserRunRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteConnectedUserRunResolverClient implements ConnectedUserRunResolver {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteConnectedUserRunResolverClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public Optional<ConnectedUserRun> resolve(
        @Nullable String workflowId, @Nullable PlatformType platformType, boolean editorEnvironment,
        @Nullable Long jobPrincipalId) {

        ResolveConnectedUserRunRequest.Builder builder = ResolveConnectedUserRunRequest.newBuilder()
            .setEditorEnvironment(editorEnvironment);

        if (workflowId != null) {
            builder.setWorkflowId(workflowId);
        }

        if (platformType != null) {
            builder.setPlatformType(platformType.name());
        }

        if (jobPrincipalId != null) {
            builder.setJobPrincipalId(jobPrincipalId);
        }

        ConnectedUserRunResult connectedUserRunResult = ConnectedUserRunResolverRemoteServiceGrpc
            .newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
            .resolve(builder.build());

        if (!connectedUserRunResult.hasConnectedUserRun()) {
            return Optional.empty();
        }

        RemoteConnectedUserRun remoteConnectedUserRun = connectedUserRunResult.getConnectedUserRun();

        return Optional.of(
            new ConnectedUserRun(
                remoteConnectedUserRun.getConnectedUserId(), remoteConnectedUserRun.getExternalUserId(),
                EmbeddedConfigurationProtoMapper.toEnvironment(remoteConnectedUserRun.getEnvironment()),
                remoteConnectedUserRun.hasAgentWorkflowUuid() ? remoteConnectedUserRun.getAgentWorkflowUuid() : null));
    }
}
