/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.assetfile.remote.grpc;

import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileContent;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileRemoteServiceGrpc;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.AssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.CreateAssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.FindAssetFilesRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.GetAssetFileTagsRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFile;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFileTags;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RemoteAssetFiles;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.RenameAssetFileRequest;
import com.bytechef.ee.automation.assetfile.remote.grpc.proto.UpdateAssetFileContentRequest;
import com.google.protobuf.ByteString;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.function.Supplier;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AssetFileRemoteServiceGrpcServer
    extends AssetFileRemoteServiceGrpc.AssetFileRemoteServiceImplBase {

    private final AssetFileSystemFacade assetFileSystemFacade;
    private final AssetFileTagService assetFileTagService;

    @SuppressFBWarnings("EI")
    public AssetFileRemoteServiceGrpcServer(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileTagService assetFileTagService) {

        this.assetFileSystemFacade = assetFileSystemFacade;
        this.assetFileTagService = assetFileTagService;
    }

    @Override
    public void createFromUpload(CreateAssetFileRequest request, StreamObserver<RemoteAssetFile> responseObserver) {
        respond(responseObserver, () -> AssetFileProtoMapper.toProto(
            assetFileSystemFacade.createFromUpload(request.getWorkspaceId(), request.getEnvironment(),
                request.getFilename(), request.hasContentType() ? request.getContentType() : null,
                toInputStream(request.getContent()))));
    }

    @Override
    public void deleteInWorkspace(AssetFileRequest request, StreamObserver<Empty> responseObserver) {
        respond(responseObserver, () -> {
            assetFileSystemFacade.deleteInWorkspace(request.getId(), request.getWorkspaceId(),
                request.getEnvironment());

            return Empty.getDefaultInstance();
        });
    }

    @Override
    public void downloadContentInWorkspace(
        AssetFileRequest request, StreamObserver<AssetFileContent> responseObserver) {

        respond(responseObserver, () -> {
            try (InputStream inputStream = assetFileSystemFacade.downloadContentInWorkspace(
                request.getId(), request.getWorkspaceId(), request.getEnvironment())) {

                return AssetFileContent.newBuilder()
                    .setContent(ByteString.readFrom(inputStream))
                    .build();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        });
    }

    @Override
    public void findAllByWorkspaceIdAndEnvironment(
        FindAssetFilesRequest request, StreamObserver<RemoteAssetFiles> responseObserver) {
        respond(responseObserver, () -> AssetFileProtoMapper.toProto(
            assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(request.getWorkspaceId(), request.getEnvironment(),
                request.getTagIdsList())));
    }

    @Override
    public void findByIdInWorkspace(AssetFileRequest request, StreamObserver<RemoteAssetFile> responseObserver) {
        respond(responseObserver, () -> AssetFileProtoMapper.toProto(
            assetFileSystemFacade.findByIdInWorkspace(request.getId(), request.getWorkspaceId(),
                request.getEnvironment())));
    }

    @Override
    public void getAllTags(GetAssetFileTagsRequest request, StreamObserver<RemoteAssetFileTags> responseObserver) {
        respond(responseObserver,
            () -> AssetFileProtoMapper.toTagsProto(assetFileTagService.getAllTags(request.getWorkspaceId())));
    }

    @Override
    public void renameInWorkspace(RenameAssetFileRequest request, StreamObserver<RemoteAssetFile> responseObserver) {
        AssetFileRequest assetFileRequest = request.getAssetFile();

        respond(responseObserver, () -> AssetFileProtoMapper.toProto(
            assetFileSystemFacade.renameInWorkspace(assetFileRequest.getId(), assetFileRequest.getWorkspaceId(),
                assetFileRequest.getEnvironment(), request.getNewName())));
    }

    @Override
    public void updateContentInWorkspace(
        UpdateAssetFileContentRequest request, StreamObserver<RemoteAssetFile> responseObserver) {
        AssetFileRequest assetFileRequest = request.getAssetFile();

        respond(responseObserver, () -> AssetFileProtoMapper.toProto(
            assetFileSystemFacade.updateContentInWorkspace(assetFileRequest.getId(), assetFileRequest.getWorkspaceId(),
                assetFileRequest.getEnvironment(), request.hasContentType() ? request.getContentType() : null,
                toInputStream(request.getContent()))));
    }

    private static <T> void respond(StreamObserver<T> responseObserver, Supplier<T> supplier) {
        T response;

        try {
            response = supplier.get();
        } catch (AssetFileNotFoundException exception) {
            responseObserver.onError(
                Status.NOT_FOUND.withDescription(exception.getMessage())
                    .asRuntimeException());

            return;
        } catch (AssetFileQuotaExceededException exception) {
            responseObserver.onError(
                Status.RESOURCE_EXHAUSTED.withDescription(exception.getMessage())
                    .asRuntimeException());

            return;
        }

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    private static InputStream toInputStream(ByteString content) {
        return content.newInput();
    }
}
