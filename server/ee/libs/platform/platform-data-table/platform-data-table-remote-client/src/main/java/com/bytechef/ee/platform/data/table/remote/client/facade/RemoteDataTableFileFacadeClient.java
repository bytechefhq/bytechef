/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.data.table.remote.client.facade;

import com.bytechef.ee.platform.data.table.remote.client.service.AbstractRemoteDataTableClient;
import com.bytechef.ee.platform.data.table.remote.grpc.proto.FetchFileContentRequest;
import com.bytechef.ee.platform.data.table.remote.grpc.proto.FileContentResponse;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.google.protobuf.ByteString;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteDataTableFileFacadeClient extends AbstractRemoteDataTableClient implements DataTableFileFacade {

    private static final String DEADLINE_PROPERTY = "bytechef.remote.grpc.deadline";
    private static final String MAX_INBOUND_MESSAGE_SIZE_PROPERTY = "bytechef.remote.grpc.max-inbound-message-size";

    private static final Logger log = LoggerFactory.getLogger(RemoteDataTableFileFacadeClient.class);

    public RemoteDataTableFileFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        super(grpcChannels, objectMapper);
    }

    @Override
    public void checkUpload(DataTableFileUploadRequest dataTableFileUploadRequest) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int cleanUpFiles(Instant uploadedBefore) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<DataTableFileContent> fetchFileContent(
        long dataTableId, long environmentId, DataTableFileInfo file) {

        FileContentResponse fileContentResponse;

        try {
            fileContentResponse = call(
                () -> getStub().fetchFileContent(
                    FetchFileContentRequest.newBuilder()
                        .setDataTableId(dataTableId)
                        .setEnvironmentId(environmentId)
                        .setFile(dataTableProtoMapper.write(file))
                        .build()));
        } catch (StatusRuntimeException statusRuntimeException) {
            Status status = statusRuntimeException.getStatus();

            Status.Code code = status.getCode();

            if (code == Status.Code.RESOURCE_EXHAUSTED) {
                logFailure(file.id(), dataTableId, environmentId, code, MAX_INBOUND_MESSAGE_SIZE_PROPERTY);

                throw new DataTableException(
                    "The file is too large to be sent between the apps of ByteChef. Ask your administrator to raise " +
                        MAX_INBOUND_MESSAGE_SIZE_PROPERTY,
                    DataTableErrorType.FILE_NOT_READ);
            }

            if (code == Status.Code.DEADLINE_EXCEEDED) {
                logFailure(file.id(), dataTableId, environmentId, code, DEADLINE_PROPERTY);

                throw new DataTableException(
                    "Reading the file took too long. Run the step again", DataTableErrorType.FILE_NOT_READ);
            }

            throw statusRuntimeException;
        }

        if (!fileContentResponse.hasContent()) {
            return Optional.empty();
        }

        ByteString content = fileContentResponse.getContent();

        return Optional.of(new DataTableFileContent(file, content.toByteArray()));
    }

    @Override
    public long getMaxFileSizeBytes() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void removeFiles(Collection<Long> fileIds) {
        throw new UnsupportedOperationException();
    }

    @Override
    public DataTableStoredUpload storeUpload(NewDataTableFile newDataTableFile, byte[] content) {
        throw new UnsupportedOperationException();
    }

    @Override
    public DataTableStoredUpload uploadFile(DataTableFileUploadRequest dataTableFileUploadRequest, byte[] content) {
        throw new UnsupportedOperationException();
    }

    private static void logFailure(
        long fileId, long dataTableId, long environmentId, Status.Code code, String property) {

        log.error(
            "File {} of data table {} in environment {} could not be read: {}. Raise {}", fileId, dataTableId,
            environmentId, code, property);
    }
}
