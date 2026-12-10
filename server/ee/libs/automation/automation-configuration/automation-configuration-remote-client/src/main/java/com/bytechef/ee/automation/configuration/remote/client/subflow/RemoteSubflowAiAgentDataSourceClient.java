/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.subflow;

import com.bytechef.ee.automation.configuration.remote.grpc.proto.CallableAgentsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteCallableAiAgent;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteCallableAiAgents;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteResolvedAiAgent;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResolveAgentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowAiAgentDataSourceRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowAiAgentDataSourceRemoteServiceGrpc.SubflowAiAgentDataSourceRemoteServiceBlockingStub;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteSubflowAiAgentDataSourceClient implements SubflowAiAgentDataSource {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteSubflowAiAgentDataSourceClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public List<CallableAiAgentEntry> getCallableAgents(@Nullable String callerWorkflowId, @Nullable String search) {
        CallableAgentsRequest.Builder builder = CallableAgentsRequest.newBuilder();

        if (callerWorkflowId != null) {
            builder.setCallerWorkflowId(callerWorkflowId);
        }

        if (search != null) {
            builder.setSearch(search);
        }

        RemoteCallableAiAgents remoteCallableAiAgents = getStub().getCallableAgents(builder.build());

        List<RemoteCallableAiAgent> agentsList = remoteCallableAiAgents.getAgentsList();

        return agentsList.stream()
            .map(
                remoteCallableAiAgent -> new CallableAiAgentEntry(
                    remoteCallableAiAgent.getAgentUuid(),
                    remoteCallableAiAgent.hasTitle() ? remoteCallableAiAgent.getTitle() : null,
                    remoteCallableAiAgent.hasDescription() ? remoteCallableAiAgent.getDescription() : null))
            .toList();
    }

    @Override
    public ResolvedAiAgent resolveAgent(
        String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {

        ResolveAgentRequest.Builder builder = ResolveAgentRequest.newBuilder()
            .setAgentUuid(agentUuid)
            .setEditorEnvironment(editorEnvironment);

        if (callerWorkflowId != null) {
            builder.setCallerWorkflowId(callerWorkflowId);
        }

        RemoteResolvedAiAgent remoteResolvedAiAgent = getStub().resolveAgent(builder.build());

        return new ResolvedAiAgent(
            remoteResolvedAiAgent.getWorkflowUuid(),
            remoteResolvedAiAgent.hasName() ? remoteResolvedAiAgent.getName() : null,
            remoteResolvedAiAgent.hasDescription() ? remoteResolvedAiAgent.getDescription() : null);
    }

    private SubflowAiAgentDataSourceRemoteServiceBlockingStub getStub() {
        return SubflowAiAgentDataSourceRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
