/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.grpc;

import com.bytechef.ee.platform.external.invocation.log.domain.ExternalInvocationLog;
import com.bytechef.ee.platform.external.invocation.log.dto.ExternalInvocationLogDTO;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogEntry;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogPage;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.ExternalInvocationLogResult;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.proto.RecordExternalInvocationRequest;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ExternalInvocationEventProtoMapper {

    private static final TypeReference<ExternalInvocationEvent> EXTERNAL_INVOCATION_EVENT_TYPE_REFERENCE =
        new TypeReference<>() {};

    private static final TypeReference<ExternalInvocationLog> EXTERNAL_INVOCATION_LOG_TYPE_REFERENCE =
        new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public ExternalInvocationEventProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public RecordExternalInvocationRequest toProto(ExternalInvocationEvent externalInvocationEvent) {
        return RecordExternalInvocationRequest.newBuilder()
            .setExternalInvocationEvent(jsonBytes.write(externalInvocationEvent))
            .build();
    }

    public ExternalInvocationEvent
        toExternalInvocationEvent(RecordExternalInvocationRequest recordExternalInvocationRequest) {
        return Objects.requireNonNull(
            jsonBytes.read(recordExternalInvocationRequest.getExternalInvocationEvent(),
                EXTERNAL_INVOCATION_EVENT_TYPE_REFERENCE));
    }

    public Optional<ExternalInvocationLog> toExternalInvocationLog(
        ExternalInvocationLogResult externalInvocationLogResult) {

        return Optional.ofNullable(
            jsonBytes.read(
                externalInvocationLogResult.getExternalInvocationLog(), EXTERNAL_INVOCATION_LOG_TYPE_REFERENCE));
    }

    public ExternalInvocationLogResult toProto(Optional<ExternalInvocationLog> externalInvocationLogOptional) {
        ExternalInvocationLogResult.Builder builder = ExternalInvocationLogResult.newBuilder();

        externalInvocationLogOptional.ifPresent(
            externalInvocationLog -> builder.setExternalInvocationLog(jsonBytes.write(externalInvocationLog)));

        return builder.build();
    }

    public Page<ExternalInvocationLogDTO> toPage(ExternalInvocationLogPage externalInvocationLogPage) {
        List<ExternalInvocationLogEntry> entries = externalInvocationLogPage.getEntriesList();

        return new PageImpl<>(
            entries.stream()
                .map(this::toExternalInvocationLogDTO)
                .toList(),
            PageRequest.of(externalInvocationLogPage.getPageNumber(), externalInvocationLogPage.getPageSize()),
            externalInvocationLogPage.getTotalElements());
    }

    public ExternalInvocationLogPage toProto(Page<ExternalInvocationLogDTO> externalInvocationLogPage) {
        return ExternalInvocationLogPage.newBuilder()
            .addAllEntries(
                externalInvocationLogPage.stream()
                    .map(this::toEntry)
                    .toList())
            .setPageNumber(externalInvocationLogPage.getNumber())
            .setPageSize(externalInvocationLogPage.getSize())
            .setTotalElements(externalInvocationLogPage.getTotalElements())
            .build();
    }

    private ExternalInvocationLogEntry toEntry(ExternalInvocationLogDTO externalInvocationLogDTO) {
        ExternalInvocationLogEntry.Builder builder = ExternalInvocationLogEntry.newBuilder()
            .setExternalInvocationLog(jsonBytes.write(externalInvocationLogDTO.externalInvocationLog()));

        String workflowName = externalInvocationLogDTO.workflowName();

        if (workflowName != null) {
            builder.setWorkflowName(workflowName);
        }

        String userName = externalInvocationLogDTO.userName();

        if (userName != null) {
            builder.setUserName(userName);
        }

        return builder.build();
    }

    private ExternalInvocationLogDTO toExternalInvocationLogDTO(ExternalInvocationLogEntry entry) {
        return new ExternalInvocationLogDTO(
            Objects.requireNonNull(
                jsonBytes.read(entry.getExternalInvocationLog(), EXTERNAL_INVOCATION_LOG_TYPE_REFERENCE)),
            entry.hasWorkflowName() ? entry.getWorkflowName() : null,
            entry.hasUserName() ? entry.getUserName() : null);
    }
}
