/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.knowledgebase.remote.client;

import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentResponse;
import com.bytechef.ee.platform.knowledgebase.remote.grpc.proto.KnowledgeBaseDocumentsResponse;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.dto.DocumentStatusUpdate;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.google.protobuf.ByteString;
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
public class RemoteKnowledgeBaseDocumentServiceClient extends AbstractRemoteKnowledgeBaseClient
    implements KnowledgeBaseDocumentService {

    public RemoteKnowledgeBaseDocumentServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        super(grpcChannels, objectMapper);
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public KnowledgeBaseDocument getKnowledgeBaseDocument(long id) {
        KnowledgeBaseDocumentResponse knowledgeBaseDocumentResponse = call(
            () -> getStub().getKnowledgeBaseDocument(idRequest(id)));

        return knowledgeBaseProtoMapper.toKnowledgeBaseDocument(
            knowledgeBaseDocumentResponse.getKnowledgeBaseDocument());
    }

    @Override
    public List<KnowledgeBaseDocument> getKnowledgeBaseDocuments(long knowledgeBaseId) {
        KnowledgeBaseDocumentsResponse knowledgeBaseDocumentsResponse = call(
            () -> getStub().getKnowledgeBaseDocuments(idRequest(knowledgeBaseId)));

        return knowledgeBaseProtoMapper.toKnowledgeBaseDocuments(
            knowledgeBaseDocumentsResponse.getKnowledgeBaseDocuments());
    }

    @Override
    public DocumentStatusUpdate getKnowledgeBaseDocumentStatus(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public KnowledgeBaseDocument saveKnowledgeBaseDocument(KnowledgeBaseDocument knowledgeBaseDocument) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<KnowledgeBaseDocument> fetchKnowledgeBaseDocument(long id) {
        KnowledgeBaseDocumentResponse knowledgeBaseDocumentResponse = call(
            () -> getStub().fetchKnowledgeBaseDocument(idRequest(id)));

        ByteString bytes = knowledgeBaseDocumentResponse.getKnowledgeBaseDocument();

        return bytes.isEmpty()
            ? Optional.empty() : Optional.of(knowledgeBaseProtoMapper.toKnowledgeBaseDocument(bytes));
    }
}
