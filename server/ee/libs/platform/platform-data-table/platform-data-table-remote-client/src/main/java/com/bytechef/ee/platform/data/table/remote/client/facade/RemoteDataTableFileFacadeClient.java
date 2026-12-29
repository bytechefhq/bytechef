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
import com.bytechef.platform.data.table.domain.DataTableFileUploadRequest;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.google.protobuf.ByteString;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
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

        FileContentResponse fileContentResponse = call(
            () -> getStub().fetchFileContent(
                FetchFileContentRequest.newBuilder()
                    .setDataTableId(dataTableId)
                    .setEnvironmentId(environmentId)
                    .setFile(dataTableProtoMapper.write(file))
                    .build()));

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
}
