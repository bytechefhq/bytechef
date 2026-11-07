/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.knowledgebase.remote.grpc;

import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.DeleteDocumentsByIdsRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.DocumentIdResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.DocumentsRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.DocumentsResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.Empty;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.EnvironmentKnowledgeBasesRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.FilterRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.IdRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.IdsRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.JobPrincipalRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentChunksResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentsResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseNameRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseRemoteServiceGrpc;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBasesResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.LoadDocumentRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.SimilaritySearchRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.TagNamesResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.UpdateDocumentRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.WorkflowIdRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.WorkspaceIdResponse;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentChunkFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentLoader;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentTagService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseWorkspaceResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class KnowledgeBaseRemoteServiceGrpcServer
    extends KnowledgeBaseRemoteServiceGrpc.KnowledgeBaseRemoteServiceImplBase {

    private final KnowledgeBaseDocumentChunkFacade knowledgeBaseDocumentChunkFacade;
    private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService;
    private final KnowledgeBaseDocumentLoader knowledgeBaseDocumentLoader;
    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService;
    private final KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService;
    private final KnowledgeBaseProtoMapper knowledgeBaseProtoMapper;
    private final KnowledgeBaseService knowledgeBaseService;
    private final KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver;
    private final VectorStore vectorStore;

    @SuppressFBWarnings("EI")
    public KnowledgeBaseRemoteServiceGrpcServer(
        KnowledgeBaseService knowledgeBaseService, KnowledgeBaseDocumentService knowledgeBaseDocumentService,
        KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService,
        KnowledgeBaseDocumentChunkFacade knowledgeBaseDocumentChunkFacade,
        KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService,
        KnowledgeBaseDocumentLoader knowledgeBaseDocumentLoader,
        KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver, VectorStore vectorStore,
        KnowledgeBaseProtoMapper knowledgeBaseProtoMapper) {

        this.knowledgeBaseDocumentChunkFacade = knowledgeBaseDocumentChunkFacade;
        this.knowledgeBaseDocumentChunkService = knowledgeBaseDocumentChunkService;
        this.knowledgeBaseDocumentLoader = knowledgeBaseDocumentLoader;
        this.knowledgeBaseDocumentService = knowledgeBaseDocumentService;
        this.knowledgeBaseDocumentTagService = knowledgeBaseDocumentTagService;
        this.knowledgeBaseProtoMapper = knowledgeBaseProtoMapper;
        this.knowledgeBaseService = knowledgeBaseService;
        this.knowledgeBaseWorkspaceResolver = knowledgeBaseWorkspaceResolver;
        this.vectorStore = vectorStore;
    }

    @Override
    public void fetchKnowledgeBase(
        KnowledgeBaseNameRequest request, StreamObserver<KnowledgeBaseResponse> responseObserver) {

        KnowledgeBaseResponse.Builder builder = KnowledgeBaseResponse.newBuilder();

        knowledgeBaseService.fetchKnowledgeBase(request.getWorkspaceId(), request.getName(), request.getEnvironment())
            .map(knowledgeBaseProtoMapper::write)
            .ifPresent(builder::setKnowledgeBase);

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void fetchKnowledgeBaseDocument(
        IdRequest request, StreamObserver<KnowledgeBaseDocumentResponse> responseObserver) {

        KnowledgeBaseDocumentResponse.Builder builder = KnowledgeBaseDocumentResponse.newBuilder();

        knowledgeBaseDocumentService.fetchKnowledgeBaseDocument(request.getId())
            .map(knowledgeBaseProtoMapper::write)
            .ifPresent(builder::setKnowledgeBaseDocument);

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getEnvironmentKnowledgeBases(
        EnvironmentKnowledgeBasesRequest request, StreamObserver<KnowledgeBasesResponse> responseObserver) {

        List<KnowledgeBase> knowledgeBases;

        if (request.hasWorkspaceId()) {
            knowledgeBases = knowledgeBaseService.getKnowledgeBases(
                request.getWorkspaceId(), request.getEnvironment());
        } else if (request.hasName()) {
            knowledgeBases = knowledgeBaseService.getKnowledgeBases(request.getName(), request.getEnvironment());
        } else {
            knowledgeBases = knowledgeBaseService.getKnowledgeBases(request.getEnvironment());
        }

        responseObserver.onNext(
            KnowledgeBasesResponse.newBuilder()
                .setKnowledgeBases(knowledgeBaseProtoMapper.write(knowledgeBases))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getKnowledgeBaseDocument(
        IdRequest request, StreamObserver<KnowledgeBaseDocumentResponse> responseObserver) {

        responseObserver.onNext(
            KnowledgeBaseDocumentResponse.newBuilder()
                .setKnowledgeBaseDocument(
                    knowledgeBaseProtoMapper.write(
                        knowledgeBaseDocumentService.getKnowledgeBaseDocument(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getKnowledgeBase(IdRequest request, StreamObserver<KnowledgeBaseResponse> responseObserver) {
        responseObserver.onNext(
            KnowledgeBaseResponse.newBuilder()
                .setKnowledgeBase(
                    knowledgeBaseProtoMapper.write(knowledgeBaseService.getKnowledgeBase(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getKnowledgeBases(Empty request, StreamObserver<KnowledgeBasesResponse> responseObserver) {
        responseObserver.onNext(
            KnowledgeBasesResponse.newBuilder()
                .setKnowledgeBases(knowledgeBaseProtoMapper.write(knowledgeBaseService.getKnowledgeBases()))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getKnowledgeBaseDocuments(
        IdRequest request, StreamObserver<KnowledgeBaseDocumentsResponse> responseObserver) {

        responseObserver.onNext(
            KnowledgeBaseDocumentsResponse.newBuilder()
                .setKnowledgeBaseDocuments(
                    knowledgeBaseProtoMapper.write(
                        knowledgeBaseDocumentService.getKnowledgeBaseDocuments(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void getAllTagNames(Empty request, StreamObserver<TagNamesResponse> responseObserver) {
        replyTagNames(knowledgeBaseDocumentTagService.getAllTagNames(), responseObserver);
    }

    @Override
    public void getTagNamesByKnowledgeBaseId(IdRequest request, StreamObserver<TagNamesResponse> responseObserver) {
        replyTagNames(
            knowledgeBaseDocumentTagService.getTagNamesByKnowledgeBaseId(request.getId()), responseObserver);
    }

    @Override
    public void getKnowledgeBaseDocumentChunksByDocumentId(
        IdRequest request, StreamObserver<KnowledgeBaseDocumentChunksResponse> responseObserver) {

        replyKnowledgeBaseDocumentChunks(
            knowledgeBaseDocumentChunkFacade.getKnowledgeBaseDocumentChunksByDocumentId(request.getId()),
            responseObserver);
    }

    @Override
    public void getKnowledgeBaseDocumentChunksByIds(
        IdsRequest request, StreamObserver<KnowledgeBaseDocumentChunksResponse> responseObserver) {

        replyKnowledgeBaseDocumentChunks(
            knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.copyOf(request.getIdsList())),
            responseObserver);
    }

    @Override
    public void getStoredKnowledgeBaseDocumentChunksByDocumentId(
        IdRequest request, StreamObserver<KnowledgeBaseDocumentChunksResponse> responseObserver) {

        replyKnowledgeBaseDocumentChunks(
            knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunksByDocumentId(request.getId()),
            responseObserver);
    }

    @Override
    public void resolveWorkspaceByJobPrincipalId(
        JobPrincipalRequest request, StreamObserver<WorkspaceIdResponse> responseObserver) {

        replyWorkspaceId(
            knowledgeBaseWorkspaceResolver.resolveByJobPrincipalId(
                request.getJobPrincipalId(), PlatformType.valueOf(request.getPlatformType())),
            responseObserver);
    }

    @Override
    public void resolveWorkspaceByWorkflowId(
        WorkflowIdRequest request, StreamObserver<WorkspaceIdResponse> responseObserver) {

        replyWorkspaceId(
            knowledgeBaseWorkspaceResolver.resolveByWorkflowId(request.getWorkflowId()), responseObserver);
    }

    @Override
    public void loadDocument(LoadDocumentRequest request, StreamObserver<DocumentIdResponse> responseObserver) {
        Long knowledgeBaseDocumentId = request.hasKnowledgeBaseDocumentId()
            ? request.getKnowledgeBaseDocumentId() : null;

        long id = knowledgeBaseDocumentLoader.load(
            request.getKnowledgeBaseId(), knowledgeBaseDocumentId, request.getDocumentName(),
            knowledgeBaseProtoMapper.toChunks(request.getChunks()),
            knowledgeBaseProtoMapper.toMetadata(request.getAdditionalMetadata()));

        replyDocumentId(id, responseObserver);
    }

    @Override
    public void updateDocument(UpdateDocumentRequest request, StreamObserver<DocumentIdResponse> responseObserver) {
        Long knowledgeBaseDocumentId = request.hasKnowledgeBaseDocumentId()
            ? request.getKnowledgeBaseDocumentId() : null;
        Long knowledgeBaseDocumentChunkId = request.hasKnowledgeBaseDocumentChunkId()
            ? request.getKnowledgeBaseDocumentChunkId() : null;

        long id = knowledgeBaseDocumentLoader.update(
            request.getKnowledgeBaseId(), knowledgeBaseDocumentId, knowledgeBaseDocumentChunkId,
            knowledgeBaseProtoMapper.toChunks(request.getChunks()),
            knowledgeBaseProtoMapper.toMetadata(request.getAdditionalMetadata()));

        replyDocumentId(id, responseObserver);
    }

    @Override
    public void addDocuments(DocumentsRequest request, StreamObserver<Empty> responseObserver) {
        vectorStore.add(knowledgeBaseProtoMapper.toDocuments(request.getDocuments()));

        replyEmpty(responseObserver);
    }

    @Override
    public void deleteDocumentsByIds(DeleteDocumentsByIdsRequest request, StreamObserver<Empty> responseObserver) {
        vectorStore.delete(List.copyOf(request.getIdsList()));

        replyEmpty(responseObserver);
    }

    @Override
    public void deleteDocumentsByFilter(FilterRequest request, StreamObserver<Empty> responseObserver) {
        vectorStore.delete(knowledgeBaseProtoMapper.toFilterExpression(request.getFilter()));

        replyEmpty(responseObserver);
    }

    @Override
    public void similaritySearch(SimilaritySearchRequest request, StreamObserver<DocumentsResponse> responseObserver) {
        SearchRequest.Builder builder = SearchRequest.builder()
            .query(request.getQuery())
            .topK(request.getTopK())
            .similarityThreshold(request.getSimilarityThreshold());

        if (request.hasFilter()) {
            builder.filterExpression(knowledgeBaseProtoMapper.toFilterExpression(request.getFilter()));
        }

        responseObserver.onNext(
            DocumentsResponse.newBuilder()
                .setDocuments(knowledgeBaseProtoMapper.writeDocuments(vectorStore.similaritySearch(builder.build())))
                .build());
        responseObserver.onCompleted();
    }

    private void replyKnowledgeBaseDocumentChunks(
        List<KnowledgeBaseDocumentChunk> knowledgeBaseDocumentChunks,
        StreamObserver<KnowledgeBaseDocumentChunksResponse> responseObserver) {

        responseObserver.onNext(
            KnowledgeBaseDocumentChunksResponse.newBuilder()
                .setKnowledgeBaseDocumentChunks(knowledgeBaseProtoMapper.write(knowledgeBaseDocumentChunks))
                .build());
        responseObserver.onCompleted();
    }

    private static void replyDocumentId(long id, StreamObserver<DocumentIdResponse> responseObserver) {
        responseObserver.onNext(
            DocumentIdResponse.newBuilder()
                .setKnowledgeBaseDocumentId(id)
                .build());
        responseObserver.onCompleted();
    }

    private static void replyEmpty(StreamObserver<Empty> responseObserver) {
        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    private static void replyTagNames(List<String> tagNames, StreamObserver<TagNamesResponse> responseObserver) {
        responseObserver.onNext(
            TagNamesResponse.newBuilder()
                .addAllTagNames(tagNames)
                .build());
        responseObserver.onCompleted();
    }

    private static void replyWorkspaceId(
        OptionalLong workspaceId, StreamObserver<WorkspaceIdResponse> responseObserver) {

        WorkspaceIdResponse.Builder builder = WorkspaceIdResponse.newBuilder();

        workspaceId.ifPresent(builder::setWorkspaceId);

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }
}
