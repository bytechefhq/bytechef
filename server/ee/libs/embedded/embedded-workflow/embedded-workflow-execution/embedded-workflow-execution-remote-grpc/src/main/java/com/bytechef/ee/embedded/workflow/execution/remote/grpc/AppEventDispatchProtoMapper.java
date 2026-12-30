/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.grpc;

import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchRequest;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchResponse;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.List;
import java.util.Objects;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppEventDispatchProtoMapper {

    private final JsonBytes jsonBytes;

    public AppEventDispatchProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public AppEventDispatchRequestDTO toAppEventDispatchRequestDTO(AppEventDispatchRequest appEventDispatchRequest) {
        return new AppEventDispatchRequestDTO(
            appEventDispatchRequest.getConnectedUserId(), appEventDispatchRequest.getAppEventId(),
            appEventDispatchRequest.getIdempotencyKey(),
            Objects.requireNonNull(jsonBytes.read(appEventDispatchRequest.getPayload()), "payload"),
            toWorkflowExecutionIds(appEventDispatchRequest.getWorkflowExecutionIdsList()));
    }

    public AppEventDispatchResultDTO toAppEventDispatchResultDTO(AppEventDispatchResponse appEventDispatchResponse) {
        return new AppEventDispatchResultDTO(
            appEventDispatchResponse.getPayloadConflict(),
            toWorkflowExecutionIds(appEventDispatchResponse.getFailedWorkflowExecutionIdsList()));
    }

    public AppEventDispatchRequest toProto(AppEventDispatchRequestDTO appEventDispatchRequestDTO) {
        return AppEventDispatchRequest.newBuilder()
            .setConnectedUserId(appEventDispatchRequestDTO.connectedUserId())
            .setAppEventId(appEventDispatchRequestDTO.appEventId())
            .setIdempotencyKey(appEventDispatchRequestDTO.idempotencyKey())
            .setPayload(jsonBytes.write(appEventDispatchRequestDTO.payload()))
            .addAllWorkflowExecutionIds(toStrings(appEventDispatchRequestDTO.workflowExecutionIds()))
            .build();
    }

    public AppEventDispatchResponse toProto(AppEventDispatchResultDTO appEventDispatchResultDTO) {
        return AppEventDispatchResponse.newBuilder()
            .setPayloadConflict(appEventDispatchResultDTO.payloadConflict())
            .addAllFailedWorkflowExecutionIds(toStrings(appEventDispatchResultDTO.failedWorkflowExecutionIds()))
            .build();
    }

    private static List<String> toStrings(List<WorkflowExecutionId> workflowExecutionIds) {
        return workflowExecutionIds.stream()
            .map(WorkflowExecutionId::toString)
            .toList();
    }

    private static List<WorkflowExecutionId> toWorkflowExecutionIds(List<String> workflowExecutionIds) {
        return workflowExecutionIds.stream()
            .map(WorkflowExecutionId::parse)
            .toList();
    }
}
