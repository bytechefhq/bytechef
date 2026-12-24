/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.registry;

import com.bytechef.definition.BaseProperty;
import com.bytechef.ee.automation.configuration.remote.grpc.SubflowPropertyProtoMapper;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteSubflowEntries;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubWorkflowsRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowDataSourceRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowDataSourceRemoteServiceGrpc.SubflowDataSourceRemoteServiceBlockingStub;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.WorkflowUuidRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.domain.SubflowEntry;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteSubflowDataSourceClient implements SubflowDataSource {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;
    private final SubflowPropertyProtoMapper subflowPropertyProtoMapper;

    public RemoteSubflowDataSourceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.subflowPropertyProtoMapper = new SubflowPropertyProtoMapper(objectMapper);
    }

    @Override
    public BaseProperty.@Nullable BaseValueProperty<?> getSubWorkflowInputSchema(String workflowUuid) {
        return subflowPropertyProtoMapper.toProperty(
            getStub().getSubWorkflowInputSchema(toWorkflowUuidRequest(workflowUuid)));
    }

    @Override
    public BaseProperty.@Nullable BaseValueProperty<?> getSubWorkflowOutputSchema(String workflowUuid) {
        return subflowPropertyProtoMapper.toProperty(
            getStub().getSubWorkflowOutputSchema(toWorkflowUuidRequest(workflowUuid)));
    }

    @Override
    public List<SubflowEntry> getSubWorkflows(PlatformType platformType, String triggerName, String search) {
        SubWorkflowsRequest.Builder builder = SubWorkflowsRequest.newBuilder()
            .setPlatformType(platformType.name())
            .setTriggerName(triggerName);

        if (search != null) {
            builder.setSearch(search);
        }

        RemoteSubflowEntries remoteSubflowEntries = getStub().getSubWorkflows(builder.build());

        return remoteSubflowEntries.getEntriesList()
            .stream()
            .map(entry -> new SubflowEntry(entry.getWorkflowUuid(), entry.getName()))
            .toList();
    }

    private SubflowDataSourceRemoteServiceBlockingStub getStub() {
        return SubflowDataSourceRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private static WorkflowUuidRequest toWorkflowUuidRequest(String workflowUuid) {
        return WorkflowUuidRequest.newBuilder()
            .setWorkflowUuid(workflowUuid)
            .build();
    }
}
