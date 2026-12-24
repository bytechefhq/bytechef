/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.client.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.ee.automation.assetfile.remote.grpc.AssetFileProtoMapper;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileContent;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileRemoteServiceGrpc;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.CreateAssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.FindAssetFilesRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RenameAssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.UpdateAssetFileContentRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.google.protobuf.ByteString;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnProperty(prefix = "bytechef.asset-file", name = "enabled", havingValue = "true")
public class RemoteAssetFileSystemFacadeClient implements AssetFileSystemFacade {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;

    public RemoteAssetFileSystemFacadeClient(GrpcChannels grpcChannels) {
        this.grpcChannels = grpcChannels;
    }

    @Override
    public AssetFile createFromUpload(
        Long workspaceId, int environment, String filename, String contentType, InputStream data) {

        CreateAssetFileRequest.Builder builder = CreateAssetFileRequest.newBuilder()
            .setContent(toContent(data))
            .setEnvironment(environment)
            .setFilename(filename)
            .setWorkspaceId(workspaceId);

        if (contentType != null) {
            builder.setContentType(contentType);
        }

        return call(() -> AssetFileProtoMapper.toAssetFile(getStub().createFromUpload(builder.build())));
    }

    @Override
    public void deleteInWorkspace(Long id, Long workspaceId, int environment) {
        call(() -> getStub().deleteInWorkspace(toRequest(id, workspaceId, environment)));
    }

    @Override
    public InputStream downloadContentInWorkspace(Long id, Long workspaceId, int environment) {
        AssetFileContent assetFileContent = call(
            () -> getStub().downloadContentInWorkspace(toRequest(id, workspaceId, environment)));

        ByteString content = assetFileContent.getContent();

        return content.newInput();
    }

    @Override
    public Optional<AssetFile> fetchByPublicLinkToken(String token) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<AssetFile> findAllByWorkspaceIdAndEnvironment(
        Long workspaceId, int environment, List<Long> tagIds) {

        FindAssetFilesRequest.Builder builder = FindAssetFilesRequest.newBuilder()
            .setEnvironment(environment)
            .setWorkspaceId(workspaceId);

        if (tagIds != null) {
            builder.addAllTagIds(tagIds);
        }

        return call(
            () -> AssetFileProtoMapper.toAssetFiles(getStub().findAllByWorkspaceIdAndEnvironment(builder.build())));
    }

    @Override
    public AssetFile findByIdInWorkspace(Long id, Long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public AssetFile findByIdInWorkspace(Long id, Long workspaceId, int environment) {
        return call(
            () -> AssetFileProtoMapper.toAssetFile(
                getStub().findByIdInWorkspace(toRequest(id, workspaceId, environment))));
    }

    @Override
    public AssetFile renameInWorkspace(Long id, Long workspaceId, int environment, String newName) {
        return call(
            () -> AssetFileProtoMapper.toAssetFile(
                getStub().renameInWorkspace(
                    RenameAssetFileRequest.newBuilder()
                        .setAssetFile(toRequest(id, workspaceId, environment))
                        .setNewName(newName)
                        .build())));
    }

    @Override
    public AssetFile updateContentInWorkspace(
        Long id, Long workspaceId, int environment, String contentType, InputStream data) {

        UpdateAssetFileContentRequest.Builder builder = UpdateAssetFileContentRequest.newBuilder()
            .setAssetFile(toRequest(id, workspaceId, environment))
            .setContent(toContent(data));

        if (contentType != null) {
            builder.setContentType(contentType);
        }

        return call(() -> AssetFileProtoMapper.toAssetFile(getStub().updateContentInWorkspace(builder.build())));
    }

    private static <T> T call(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (StatusRuntimeException exception) {
            Status status = exception.getStatus();

            throw switch (status.getCode()) {
                case INVALID_ARGUMENT, RESOURCE_EXHAUSTED -> new IllegalArgumentException(
                    status.getDescription(), exception);
                case NOT_FOUND -> new AssetFileNotFoundException(status.getDescription(), exception);
                default -> exception;
            };
        }
    }

    private AssetFileRemoteServiceGrpc.AssetFileRemoteServiceBlockingStub getStub() {
        return AssetFileRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private static ByteString toContent(InputStream data) {
        try {
            return ByteString.readFrom(data);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static AssetFileRequest toRequest(Long id, Long workspaceId, int environment) {
        return AssetFileRequest.newBuilder()
            .setEnvironment(environment)
            .setId(id)
            .setWorkspaceId(workspaceId)
            .build();
    }
}
