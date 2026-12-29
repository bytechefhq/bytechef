/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteSubflowEntries;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteSubflowEntry;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubWorkflowsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowDataSourceRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowPropertyResult;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkflowUuidRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.domain.SubflowEntry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SubflowDataSourceRemoteServiceGrpcServer
    extends SubflowDataSourceRemoteServiceGrpc.SubflowDataSourceRemoteServiceImplBase {

    private final SubflowDataSource subflowDataSource;
    private final SubflowPropertyProtoMapper subflowPropertyProtoMapper;

    @SuppressFBWarnings("EI")
    public SubflowDataSourceRemoteServiceGrpcServer(
        SubflowDataSource subflowDataSource, SubflowPropertyProtoMapper subflowPropertyProtoMapper) {

        this.subflowDataSource = subflowDataSource;
        this.subflowPropertyProtoMapper = subflowPropertyProtoMapper;
    }

    @Override
    public void getSubWorkflowInputSchema(
        WorkflowUuidRequest request, StreamObserver<SubflowPropertyResult> responseObserver) {

        responseObserver.onNext(
            subflowPropertyProtoMapper.toResult(
                subflowDataSource.getSubWorkflowInputSchema(request.getWorkflowUuid())));
        responseObserver.onCompleted();
    }

    @Override
    public void getSubWorkflowOutputSchema(
        WorkflowUuidRequest request, StreamObserver<SubflowPropertyResult> responseObserver) {

        responseObserver.onNext(
            subflowPropertyProtoMapper.toResult(
                subflowDataSource.getSubWorkflowOutputSchema(request.getWorkflowUuid())));
        responseObserver.onCompleted();
    }

    @Override
    public void getSubWorkflows(SubWorkflowsRequest request, StreamObserver<RemoteSubflowEntries> responseObserver) {
        List<SubflowEntry> subflowEntries = subflowDataSource.getSubWorkflows(
            PlatformType.valueOf(request.getPlatformType()), request.getTriggerName(),
            request.hasSearch() ? request.getSearch() : null);

        RemoteSubflowEntries.Builder builder = RemoteSubflowEntries.newBuilder();

        for (SubflowEntry subflowEntry : subflowEntries) {
            builder.addEntries(
                RemoteSubflowEntry.newBuilder()
                    .setName(subflowEntry.name())
                    .setWorkflowUuid(subflowEntry.workflowUuid()));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }
}
