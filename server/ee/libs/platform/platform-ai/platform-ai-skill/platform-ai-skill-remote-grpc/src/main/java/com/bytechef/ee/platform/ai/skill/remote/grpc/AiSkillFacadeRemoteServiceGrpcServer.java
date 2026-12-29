/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.skill.remote.grpc;

import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillDownloadResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillFacadeRemoteServiceGrpc;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillIdRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillVersionDownloadRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillVersionDownloadResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.AiSkillsResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.ArchiveResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.CreateAiSkillFromInstructionsRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.CreateAiSkillRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.FileContentResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.FilePathsResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.SkillFileRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.SkillFilesRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.TagIdsRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.TagsResponse;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.UpdateAiSkillContentRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.UpdateAiSkillRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.UpdateAiSkillTagsRequest;
import com.bytechef.ee.platform.ai.skill.remote.grpc.proto.UpdateAiSkillWithFilesRequest;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionDownload;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionSelector;
import com.google.protobuf.ByteString;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiSkillFacadeRemoteServiceGrpcServer
    extends AiSkillFacadeRemoteServiceGrpc.AiSkillFacadeRemoteServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(AiSkillFacadeRemoteServiceGrpcServer.class);

    private final AiSkillFacade aiSkillFacade;
    private final AiSkillProtoMapper aiSkillProtoMapper;

    @SuppressFBWarnings("EI")
    public AiSkillFacadeRemoteServiceGrpcServer(AiSkillFacade aiSkillFacade, AiSkillProtoMapper aiSkillProtoMapper) {
        this.aiSkillFacade = aiSkillFacade;
        this.aiSkillProtoMapper = aiSkillProtoMapper;
    }

    @Override
    public void createAdditionalFilesInSkill(
        SkillFilesRequest request, StreamObserver<AiSkillResponse> responseObserver) {

        reply(aiSkillFacade.createAdditionalFilesInSkill(request.getId(), request.getFilesMap()), responseObserver);
    }

    @Override
    public void createAiSkill(CreateAiSkillRequest request, StreamObserver<AiSkillResponse> responseObserver) {
        ByteString archive = request.getArchive();

        reply(
            aiSkillFacade.createAiSkill(
                request.getName(), request.hasDescription() ? request.getDescription() : null, request.getFilename(),
                archive.toByteArray()),
            responseObserver);
    }

    @Override
    public void createAiSkillFromInstructions(
        CreateAiSkillFromInstructionsRequest request, StreamObserver<AiSkillResponse> responseObserver) {

        reply(
            aiSkillFacade.createAiSkillFromInstructions(
                request.getName(), request.hasDescription() ? request.getDescription() : null,
                request.getInstructions(), request.getAdditionalFilesMap()),
            responseObserver);
    }

    @Override
    public void deleteAiSkill(AiSkillIdRequest request, StreamObserver<Empty> responseObserver) {
        aiSkillFacade.deleteAiSkill(request.getId());

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkill(AiSkillIdRequest request, StreamObserver<AiSkillResponse> responseObserver) {
        reply(aiSkillFacade.getAiSkill(request.getId()), responseObserver);
    }

    @Override
    public void getAiSkillDownload(AiSkillIdRequest request, StreamObserver<ArchiveResponse> responseObserver) {
        responseObserver.onNext(
            ArchiveResponse.newBuilder()
                .setArchive(ByteString.copyFrom(aiSkillFacade.getAiSkillDownload(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkillFileContent(SkillFileRequest request, StreamObserver<FileContentResponse> responseObserver) {
        responseObserver.onNext(
            FileContentResponse.newBuilder()
                .setContent(aiSkillFacade.getAiSkillFileContent(request.getId(), request.getPath()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkillFilePaths(AiSkillIdRequest request, StreamObserver<FilePathsResponse> responseObserver) {
        responseObserver.onNext(
            FilePathsResponse.newBuilder()
                .addAllPaths(aiSkillFacade.getAiSkillFilePaths(request.getId()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkillVersionDownload(
        AiSkillVersionDownloadRequest request, StreamObserver<AiSkillVersionDownloadResponse> responseObserver) {

        AiSkillVersionSelector selector = new AiSkillVersionSelector(
            request.hasWorkflowId() ? request.getWorkflowId() : null, request.hasJobId() ? request.getJobId() : null,
            request.hasPinnedVersion() ? request.getPinnedVersion() : null);

        AiSkillVersionDownload aiSkillVersionDownload;

        try {
            aiSkillVersionDownload = aiSkillFacade.getAiSkillVersionDownload(request.getId(), selector);
        } catch (IllegalStateException illegalStateException) {
            String unknownWorkflowMessage = selector.toUnknownWorkflowMessage(request.getId());

            if (!unknownWorkflowMessage.equals(illegalStateException.getMessage())) {
                throw illegalStateException;
            }

            log.warn(unknownWorkflowMessage, illegalStateException);

            responseObserver.onError(
                Status.FAILED_PRECONDITION.withDescription(unknownWorkflowMessage)
                    .asRuntimeException());

            return;
        }

        AiSkillVersionDownloadResponse.Builder builder = AiSkillVersionDownloadResponse.newBuilder()
            .setArchive(ByteString.copyFrom(aiSkillVersionDownload.bytes()))
            .setName(aiSkillVersionDownload.name())
            .setVersion(aiSkillVersionDownload.version());

        String description = aiSkillVersionDownload.description();

        if (description != null) {
            builder.setDescription(description);
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkillWithDownload(
        AiSkillIdRequest request, StreamObserver<AiSkillDownloadResponse> responseObserver) {

        AiSkillFacade.AiSkillDownload aiSkillDownload = aiSkillFacade.getAiSkillWithDownload(request.getId());

        responseObserver.onNext(
            AiSkillDownloadResponse.newBuilder()
                .setAiSkill(aiSkillProtoMapper.write(aiSkillDownload.aiSkill()))
                .setArchive(ByteString.copyFrom(aiSkillDownload.bytes()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAiSkills(Empty request, StreamObserver<AiSkillsResponse> responseObserver) {
        AiSkillsResponse.Builder builder = AiSkillsResponse.newBuilder();

        for (AiSkill aiSkill : aiSkillFacade.getAiSkills()) {
            builder.addAiSkills(aiSkillProtoMapper.write(aiSkill));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getTags(TagIdsRequest request, StreamObserver<TagsResponse> responseObserver) {
        responseObserver.onNext(
            TagsResponse.newBuilder()
                .setTags(aiSkillProtoMapper.write(aiSkillFacade.getTags(request.getTagIdsList())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void removeFileInSkill(SkillFileRequest request, StreamObserver<AiSkillResponse> responseObserver) {
        reply(aiSkillFacade.removeFileInSkill(request.getId(), request.getPath()), responseObserver);
    }

    @Override
    public void updateAiSkill(UpdateAiSkillRequest request, StreamObserver<AiSkillResponse> responseObserver) {
        reply(
            aiSkillFacade.updateAiSkill(
                request.getId(), request.getName(), request.hasDescription() ? request.getDescription() : null),
            responseObserver);
    }

    @Override
    public void updateAiSkillContent(
        UpdateAiSkillContentRequest request, StreamObserver<AiSkillResponse> responseObserver) {

        reply(
            aiSkillFacade.updateAiSkillContent(
                request.getId(), request.hasPath() ? request.getPath() : null, request.getContent()),
            responseObserver);
    }

    @Override
    public void updateAiSkillTags(UpdateAiSkillTagsRequest request, StreamObserver<AiSkillResponse> responseObserver) {
        reply(
            aiSkillFacade.updateAiSkillTags(request.getId(), aiSkillProtoMapper.toTags(request.getTags())),
            responseObserver);
    }

    @Override
    public void updateAiSkillWithFiles(
        UpdateAiSkillWithFilesRequest request, StreamObserver<AiSkillResponse> responseObserver) {

        reply(
            aiSkillFacade.updateAiSkill(
                request.getId(), request.hasName() ? request.getName() : null,
                request.hasDescription() ? request.getDescription() : null, request.getFilesMap()),
            responseObserver);
    }

    private void reply(AiSkill aiSkill, StreamObserver<AiSkillResponse> responseObserver) {
        responseObserver.onNext(
            AiSkillResponse.newBuilder()
                .setAiSkill(aiSkillProtoMapper.write(aiSkill))
                .build());
        responseObserver.onCompleted();
    }
}
