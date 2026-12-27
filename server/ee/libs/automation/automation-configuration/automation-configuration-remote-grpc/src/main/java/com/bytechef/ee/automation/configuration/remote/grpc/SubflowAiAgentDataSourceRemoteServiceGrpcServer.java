/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import com.bytechef.ee.automation.configuration.remote.grpc.proto.CallableAgentsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteCallableAiAgent;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteCallableAiAgents;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteResolvedAiAgent;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ResolveAgentRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowAiAgentDataSourceRemoteServiceGrpc;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SubflowAiAgentDataSourceRemoteServiceGrpcServer
    extends SubflowAiAgentDataSourceRemoteServiceGrpc.SubflowAiAgentDataSourceRemoteServiceImplBase {

    private final SubflowAiAgentDataSource subflowAiAgentDataSource;

    @SuppressFBWarnings("EI")
    public SubflowAiAgentDataSourceRemoteServiceGrpcServer(SubflowAiAgentDataSource subflowAiAgentDataSource) {
        this.subflowAiAgentDataSource = subflowAiAgentDataSource;
    }

    @Override
    public void getCallableAgents(
        CallableAgentsRequest request, StreamObserver<RemoteCallableAiAgents> responseObserver) {

        List<CallableAiAgentEntry> callableAiAgentEntries = subflowAiAgentDataSource.getCallableAgents(
            request.hasCallerWorkflowId() ? request.getCallerWorkflowId() : null,
            request.hasSearch() ? request.getSearch() : null);

        responseObserver.onNext(
            RemoteCallableAiAgents.newBuilder()
                .addAllAgents(
                    callableAiAgentEntries.stream()
                        .map(SubflowAiAgentDataSourceRemoteServiceGrpcServer::toProto)
                        .toList())
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void resolveAgent(ResolveAgentRequest request, StreamObserver<RemoteResolvedAiAgent> responseObserver) {
        ResolvedAiAgent resolvedAiAgent = subflowAiAgentDataSource.resolveAgent(
            request.getAgentUuid(), request.hasCallerWorkflowId() ? request.getCallerWorkflowId() : null,
            request.getEditorEnvironment());

        RemoteResolvedAiAgent.Builder builder = RemoteResolvedAiAgent.newBuilder()
            .setWorkflowUuid(resolvedAiAgent.workflowUuid());

        if (resolvedAiAgent.name() != null) {
            builder.setName(resolvedAiAgent.name());
        }

        if (resolvedAiAgent.description() != null) {
            builder.setDescription(resolvedAiAgent.description());
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static RemoteCallableAiAgent toProto(CallableAiAgentEntry callableAiAgentEntry) {
        RemoteCallableAiAgent.Builder builder = RemoteCallableAiAgent.newBuilder()
            .setAgentUuid(callableAiAgentEntry.agentUuid());

        if (callableAiAgentEntry.title() != null) {
            builder.setTitle(callableAiAgentEntry.title());
        }

        if (callableAiAgentEntry.description() != null) {
            builder.setDescription(callableAiAgentEntry.description());
        }

        return builder.build();
    }
}
