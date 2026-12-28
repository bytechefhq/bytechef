/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.knowledgebase.remote.client;

import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.IdsRequest;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentChunksResponse;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import java.util.List;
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
public class RemoteKnowledgeBaseDocumentChunkServiceClient extends AbstractRemoteKnowledgeBaseClient
    implements KnowledgeBaseDocumentChunkService {

    public RemoteKnowledgeBaseDocumentChunkServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        super(grpcChannels, objectMapper);
    }

    @Override
    public Optional<KnowledgeBaseDocumentChunk> fetchKnowledgeBaseDocumentChunk(long id) {
        List<KnowledgeBaseDocumentChunk> knowledgeBaseDocumentChunks = getKnowledgeBaseDocumentChunks(List.of(id));

        return knowledgeBaseDocumentChunks.stream()
            .findFirst();
    }

    @Override
    public KnowledgeBaseDocumentChunk getKnowledgeBaseDocumentChunk(Long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<KnowledgeBaseDocumentChunk> getKnowledgeBaseDocumentChunkByVectorStoreId(String vectorStoreId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<KnowledgeBaseDocumentChunk> getKnowledgeBaseDocumentChunks(List<Long> ids) {
        KnowledgeBaseDocumentChunksResponse knowledgeBaseDocumentChunksResponse = call(
            () -> getStub().getKnowledgeBaseDocumentChunksByIds(
                IdsRequest.newBuilder()
                    .addAllIds(ids)
                    .build()));

        return knowledgeBaseProtoMapper.toKnowledgeBaseDocumentChunks(
            knowledgeBaseDocumentChunksResponse.getKnowledgeBaseDocumentChunks());
    }

    @Override
    public List<KnowledgeBaseDocumentChunk> getKnowledgeBaseDocumentChunksByDocumentId(Long documentId) {
        KnowledgeBaseDocumentChunksResponse knowledgeBaseDocumentChunksResponse = call(
            () -> getStub().getStoredKnowledgeBaseDocumentChunksByDocumentId(idRequest(documentId)));

        return knowledgeBaseProtoMapper.toKnowledgeBaseDocumentChunks(
            knowledgeBaseDocumentChunksResponse.getKnowledgeBaseDocumentChunks());
    }

    @Override
    public KnowledgeBaseDocumentChunk saveKnowledgeBaseDocumentChunk(
        KnowledgeBaseDocumentChunk knowledgeBaseDocumentChunk) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<KnowledgeBaseDocumentChunk> saveKnowledgeBaseDocumentChunks(
        List<KnowledgeBaseDocumentChunk> knowledgeBaseDocumentChunks) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteKnowledgeBaseDocumentChunk(Long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteKnowledgeBaseDocumentChunks(List<KnowledgeBaseDocumentChunk> knowledgeBaseDocumentChunks) {
        throw new UnsupportedOperationException();
    }
}
