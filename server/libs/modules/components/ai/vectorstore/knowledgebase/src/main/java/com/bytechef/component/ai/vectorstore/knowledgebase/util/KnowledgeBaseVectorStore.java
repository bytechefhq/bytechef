/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.vectorstore.knowledgebase.util;

import static com.bytechef.component.ai.vectorstore.constant.VectorStoreConstants.ADDITIONAL_METADATA;
import static com.bytechef.component.ai.vectorstore.constant.VectorStoreConstants.METADATA_FILTER;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.IS_MULTIPLE;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.QUERY;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.TAG_NAMES;
import static com.bytechef.platform.component.definition.VectorStoreComponentDefinition.VECTOR_STORE;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_ENVIRONMENT_ID;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_ID;

import com.bytechef.component.ai.vectorstore.VectorStore;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.VectorStoreFunction;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.file.storage.KnowledgeBaseFileStorage;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentTagService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentReader;
import org.springframework.ai.document.DocumentTransformer;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * Knowledge Base VectorStore cluster element for AI agent integration.
 *
 * @author Ivica Cardic
 */
public final class KnowledgeBaseVectorStore {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseVectorStore.class);

    private KnowledgeBaseVectorStore() {
    }

    public static ClusterElementDefinition<VectorStoreFunction> of(
        org.springframework.ai.vectorstore.VectorStore vectorStore,
        KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService,
        KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade,
        KnowledgeBaseDocumentService knowledgeBaseDocumentService,
        KnowledgeBaseFileStorage knowledgeBaseFileStorage,
        KnowledgeBaseResolver knowledgeBaseResolver, KnowledgeBaseService knowledgeBaseService,
        KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService) {

        VectorStore kbVectorStore = createVectorStore(
            knowledgeBaseDocumentChunkService, knowledgeBaseDocumentFacade, knowledgeBaseDocumentService,
            knowledgeBaseFileStorage,
            knowledgeBaseService, vectorStore);

        return ComponentDsl.<VectorStoreFunction>clusterElement(VECTOR_STORE)
            .title("Knowledge Base VectorStore")
            .description("Knowledge Base VectorStore.")
            .type(VectorStoreFunction.VECTOR_STORE)
            .properties(
                KnowledgeBaseOptionsUtils.knowledgeBaseProperty(
                    "The knowledge base to retrieve documents from.",
                    KnowledgeBaseOptionsUtils.knowledgeBaseOptions(knowledgeBaseResolver)),
                KnowledgeBaseOptionsUtils.legacyKnowledgeBaseIdProperty(
                    KnowledgeBaseOptionsUtils.knowledgeBaseIdOptions(knowledgeBaseResolver)),
                KnowledgeBaseOptionsUtils.tagNamesProperty(
                    KnowledgeBaseOptionsUtils.tagOptions(
                        knowledgeBaseDocumentTagService, knowledgeBaseResolver),
                    KNOWLEDGE_BASE_NAME),
                KnowledgeBaseOptionsUtils.tagNamesProperty(
                    KnowledgeBaseOptionsUtils.tagOptions(
                        knowledgeBaseDocumentTagService, knowledgeBaseResolver),
                    KNOWLEDGE_BASE_ID))
            .object(() -> new KnowledgeBaseVectorStoreFunction(knowledgeBaseResolver, kbVectorStore));
    }

    public static VectorStore createVectorStore(org.springframework.ai.vectorstore.VectorStore vectorStore) {
        return new VectorStoreImpl(null, null, null, null, null, vectorStore);
    }

    public static VectorStore createVectorStore(
        KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService,
        KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade,
        KnowledgeBaseDocumentService knowledgeBaseDocumentService, KnowledgeBaseFileStorage knowledgeBaseFileStorage,
        KnowledgeBaseService knowledgeBaseService, org.springframework.ai.vectorstore.VectorStore vectorStore) {

        return new VectorStoreImpl(
            knowledgeBaseDocumentChunkService, knowledgeBaseDocumentFacade, knowledgeBaseDocumentService,
            knowledgeBaseFileStorage,
            knowledgeBaseService, vectorStore);
    }

    private static long getContentBytes(List<Document> documents) {
        long contentBytes = 0;

        for (Document document : documents) {
            String text = document.getText();

            if (text != null) {
                contentBytes += text.replace("\0", "")
                    .getBytes(StandardCharsets.UTF_8).length;
            }
        }

        return contentBytes;
    }

    private static String deriveDocumentName(List<Document> documents, Parameters inputParameters) {
        if (!documents.isEmpty()) {
            Document document = documents.getLast();

            Map<String, Object> metadata = document.getMetadata();

            Object filename = metadata.get("filename");

            if (filename != null) {
                return filename.toString();
            }
        }

        Map<String, Object> additionalMetadata = inputParameters.getMap(ADDITIONAL_METADATA, new TypeReference<>() {});

        if (additionalMetadata != null) {
            Object filename = additionalMetadata.get("filename");

            if (filename != null) {
                return filename.toString();
            }
        }

        return "Workflow Import";
    }

    private static class KnowledgeBaseVectorStoreFunction implements VectorStoreFunction {

        private final KnowledgeBaseResolver knowledgeBaseResolver;
        private final VectorStore vectorStore;

        private KnowledgeBaseVectorStoreFunction(KnowledgeBaseResolver knowledgeBaseResolver, VectorStore vectorStore) {
            this.knowledgeBaseResolver = knowledgeBaseResolver;
            this.vectorStore = vectorStore;
        }

        @Override
        public org.springframework.ai.vectorstore.VectorStore apply(
            Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
            Map<String, ComponentConnection> componentConnections) {

            return apply(inputParameters, connectionParameters, extensions, componentConnections, null);
        }

        @Override
        public org.springframework.ai.vectorstore.VectorStore apply(
            Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
            Map<String, ComponentConnection> componentConnections, @Nullable Context context) {

            return vectorStore.createVectorStore(
                knowledgeBaseResolver.resolveParameters(inputParameters, context), connectionParameters, null);
        }
    }

    private static class VectorStoreImpl implements VectorStore {

        private final org.springframework.ai.vectorstore.VectorStore vectorStore;
        private final KnowledgeBaseService knowledgeBaseService;
        private final KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade;
        private final KnowledgeBaseDocumentService knowledgeBaseDocumentService;
        private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService;
        private final KnowledgeBaseFileStorage knowledgeBaseFileStorage;

        public VectorStoreImpl(
            KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService,
            KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade,
            KnowledgeBaseDocumentService knowledgeBaseDocumentService,
            KnowledgeBaseFileStorage knowledgeBaseFileStorage, KnowledgeBaseService knowledgeBaseService,
            org.springframework.ai.vectorstore.VectorStore vectorStore) {

            this.knowledgeBaseDocumentChunkService = knowledgeBaseDocumentChunkService;
            this.knowledgeBaseDocumentFacade = knowledgeBaseDocumentFacade;
            this.knowledgeBaseDocumentService = knowledgeBaseDocumentService;
            this.knowledgeBaseFileStorage = knowledgeBaseFileStorage;
            this.knowledgeBaseService = knowledgeBaseService;
            this.vectorStore = vectorStore;
        }

        @Override
        public org.springframework.ai.vectorstore.VectorStore createVectorStore(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel) {

            Long knowledgeBaseId = inputParameters.getRequiredLong(KNOWLEDGE_BASE_ID);
            List<String> tagNames = inputParameters.getList(TAG_NAMES, String.class);

            return new KnowledgeBaseVectorStoreWrapper(vectorStore, knowledgeBaseId, tagNames);
        }

        @Override
        public void load(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel,
            DocumentReader documentReader, List<DocumentTransformer> documentTransformers) {

            load(inputParameters, documentReader, documentTransformers, null, null);
        }

        /**
         * @param replacedChunkBytes the size of the single chunk being replaced in an existing document, or
         *                           {@code null} when the whole document content is replaced
         * @param replacedChunk      the chunk whose row, and so its id, is kept for the first loaded document
         */
        private void load(
            Parameters inputParameters, DocumentReader documentReader, List<DocumentTransformer> documentTransformers,
            @Nullable Long replacedChunkBytes, @Nullable KnowledgeBaseDocumentChunk replacedChunk) {

            Long knowledgeBaseId = inputParameters.getRequiredLong(KNOWLEDGE_BASE_ID);

            KnowledgeBase knowledgeBase = knowledgeBaseService.getKnowledgeBase(knowledgeBaseId);

            org.springframework.ai.vectorstore.VectorStore wrappedVectorStore =
                new KnowledgeBaseVectorStoreWrapper(vectorStore, knowledgeBaseId);

            List<Document> documents = documentReader.read();

            for (DocumentTransformer documentTransformer : documentTransformers) {
                documents = documentTransformer.transform(documents);
            }

            Long existingDocumentId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID);

            long contentBytes = getContentBytes(documents);

            KnowledgeBaseDocument knowledgeBaseDocument;

            if (existingDocumentId != null) {
                knowledgeBaseDocument = knowledgeBaseDocumentService.getKnowledgeBaseDocument(existingDocumentId);

                long documentSize = contentBytes;

                if (replacedChunkBytes != null) {
                    long previousDocumentSize = Objects.requireNonNullElse(knowledgeBaseDocument.getDocumentSize(), 0L);

                    documentSize += Math.max(0, previousDocumentSize - replacedChunkBytes);
                }

                knowledgeBaseDocument.setDocumentSize(documentSize);
                knowledgeBaseDocument.setStatus(KnowledgeBaseDocument.STATUS_PROCESSING);
            } else {
                knowledgeBaseDocument = new KnowledgeBaseDocument();
                knowledgeBaseDocument.setKnowledgeBaseId(knowledgeBaseId);
                knowledgeBaseDocument.setName(deriveDocumentName(documents, inputParameters));
                knowledgeBaseDocument.setDocumentSize(contentBytes);
                knowledgeBaseDocument.setStatus(KnowledgeBaseDocument.STATUS_PROCESSING);
            }

            knowledgeBaseDocument = knowledgeBaseDocumentFacade.saveKnowledgeBaseDocument(knowledgeBaseDocument);

            long knowledgeBaseDocumentId = knowledgeBaseDocument.getId();

            try {
                if (replacedChunk != null && documents.isEmpty()) {
                    knowledgeBaseDocumentChunkService.deleteKnowledgeBaseDocumentChunk(replacedChunk.getId());
                }

                KnowledgeBaseDocumentChunk reusableChunk = replacedChunk;

                for (Document document : documents) {
                    KnowledgeBaseDocumentChunk knowledgeBaseDocumentChunk =
                        reusableChunk == null ? new KnowledgeBaseDocumentChunk() : reusableChunk;

                    reusableChunk = null;

                    knowledgeBaseDocumentChunk.setKnowledgeBaseDocumentId(knowledgeBaseDocumentId);

                    knowledgeBaseDocumentChunk = knowledgeBaseDocumentChunkService.saveKnowledgeBaseDocumentChunk(
                        knowledgeBaseDocumentChunk);

                    long knowledgeBaseDocumentChunkId = knowledgeBaseDocumentChunk.getId();

                    Map<String, Object> metadata = new HashMap<>(document.getMetadata());

                    metadata.put(METADATA_ENVIRONMENT_ID, knowledgeBase.getEnvironmentId());
                    metadata.put(METADATA_KNOWLEDGE_BASE_ID, knowledgeBaseId);
                    metadata.put(METADATA_KNOWLEDGE_BASE_DOCUMENT_ID, knowledgeBaseDocumentId);
                    metadata.put(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, knowledgeBaseDocumentChunkId);

                    Map<String, Object> userMetadata = inputParameters.getMap(
                        ADDITIONAL_METADATA, new TypeReference<>() {});

                    if (userMetadata != null) {
                        metadata.putAll(userMetadata);
                    }

                    String text = document.getText();

                    if (text != null) {
                        text = text.replace("\0", "");
                    }

                    Document enrichedDocument = new Document(document.getId(), text, metadata);

                    wrappedVectorStore.add(List.of(enrichedDocument));

                    knowledgeBaseDocumentChunk.setVectorStoreId(enrichedDocument.getId());

                    FileEntry chunkContent =
                        knowledgeBaseFileStorage.storeChunkContent(knowledgeBaseDocumentChunkId, text);

                    knowledgeBaseDocumentChunk.setContent(chunkContent);

                    knowledgeBaseDocumentChunkService.saveKnowledgeBaseDocumentChunk(knowledgeBaseDocumentChunk);
                }

                knowledgeBaseDocument.setStatus(KnowledgeBaseDocument.STATUS_READY);

                knowledgeBaseDocumentService.saveKnowledgeBaseDocument(knowledgeBaseDocument);
            } catch (RuntimeException exception) {
                knowledgeBaseDocument.setStatus(KnowledgeBaseDocument.STATUS_ERROR);

                knowledgeBaseDocumentService.saveKnowledgeBaseDocument(knowledgeBaseDocument);

                throw exception;
            }
        }

        @Override
        public void update(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel,
            DocumentReader documentReader, List<DocumentTransformer> documentTransformers) {

            Long knowledgeBaseId = inputParameters.getRequiredLong(KNOWLEDGE_BASE_ID);

            if (Boolean.TRUE.equals(inputParameters.getBoolean(IS_MULTIPLE))) {
                updateMultiple(
                    inputParameters, connectionParameters, embeddingModel, knowledgeBaseId, documentReader,
                    documentTransformers);
            } else {
                updateSingle(
                    inputParameters, connectionParameters, embeddingModel, knowledgeBaseId, documentReader,
                    documentTransformers);
            }
        }

        private void updateMultiple(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel,
            Long knowledgeBaseId, DocumentReader documentReader, List<DocumentTransformer> documentTransformers) {

            List<Map<String, Object>> metadata = inputParameters.getList(METADATA_FILTER, new TypeReference<>() {});

            Map<String, Object> deleteParametersMap = new HashMap<>();

            deleteParametersMap.put(KNOWLEDGE_BASE_ID, knowledgeBaseId);
            deleteParametersMap.put(METADATA_FILTER, metadata);

            delete(ParametersFactory.create(deleteParametersMap), connectionParameters, embeddingModel);

            load(
                ParametersFactory.create(deleteParametersMap), connectionParameters, embeddingModel, documentReader,
                documentTransformers);
        }

        private void updateSingle(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel,
            Long knowledgeBaseId, DocumentReader documentReader, List<DocumentTransformer> documentTransformers) {

            Long knowledgeBaseDocumentId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID);
            Long knowledgeBaseDocumentChunkId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID);

            if (knowledgeBaseDocumentId != null) {
                validateDocumentId(knowledgeBaseId, knowledgeBaseDocumentId);
            }

            KnowledgeBaseDocumentChunk replacedChunk = null;

            if (knowledgeBaseDocumentChunkId != null) {
                replacedChunk = fetchChunk(knowledgeBaseDocumentChunkId);

                if (replacedChunk != null) {
                    knowledgeBaseDocumentId = replacedChunk.getKnowledgeBaseDocumentId();

                    validateDocumentId(knowledgeBaseId, knowledgeBaseDocumentId);
                }
            }

            Map<String, Object> loadMetadata = new HashMap<>();

            Long replacedChunkBytes = null;

            if (knowledgeBaseDocumentChunkId != null) {
                FilterExpressionBuilder filterBuilder = new FilterExpressionBuilder();

                Filter.Expression chunkFilter = filterBuilder
                    .eq(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, knowledgeBaseDocumentChunkId)
                    .build();

                List<Document> existingDocuments = new KnowledgeBaseVectorStoreWrapper(vectorStore, knowledgeBaseId)
                    .similaritySearch(SearchRequest.builder()
                        .query(" ")
                        .topK(1)
                        .similarityThreshold(0.0)
                        .filterExpression(chunkFilter)
                        .build());

                replacedChunkBytes = getContentBytes(existingDocuments);

                if (!existingDocuments.isEmpty()) {
                    Map<String, Object> inheritedMetadata = new HashMap<>(existingDocuments.getFirst()
                        .getMetadata());

                    inheritedMetadata.remove(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID);

                    if (!inheritedMetadata.isEmpty()) {
                        loadMetadata.putAll(inheritedMetadata);
                    }
                }
            }

            Map<String, Object> additionalMetadata = inputParameters.getMap(ADDITIONAL_METADATA, Object.class);

            if (additionalMetadata != null && !additionalMetadata.isEmpty()) {
                loadMetadata.putAll(additionalMetadata);
            }

            if (knowledgeBaseDocumentChunkId == null && knowledgeBaseDocumentId != null) {
                List<KnowledgeBaseDocumentChunk> existingChunks =
                    knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunksByDocumentId(
                        knowledgeBaseDocumentId);

                knowledgeBaseDocumentChunkService.deleteKnowledgeBaseDocumentChunks(existingChunks);
            }

            Map<String, Object> deleteFilter = new HashMap<>();

            if (knowledgeBaseDocumentChunkId != null) {
                deleteFilter.put(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, knowledgeBaseDocumentChunkId);
            } else if (knowledgeBaseDocumentId != null) {
                deleteFilter.put(METADATA_KNOWLEDGE_BASE_DOCUMENT_ID, knowledgeBaseDocumentId);
            }

            List<Map<String, Object>> metadataFilters = deleteFilter.isEmpty() ? List.of() : List.of(deleteFilter);

            Map<String, Object> deleteParametersMap = new HashMap<>();

            deleteParametersMap.put(KNOWLEDGE_BASE_ID, knowledgeBaseId);
            deleteParametersMap.put(METADATA_FILTER, metadataFilters);

            delete(ParametersFactory.create(deleteParametersMap), connectionParameters, embeddingModel);

            Map<String, Object> loadParametersMap = new HashMap<>();

            loadParametersMap.put(KNOWLEDGE_BASE_ID, knowledgeBaseId);
            loadParametersMap.put(ADDITIONAL_METADATA, loadMetadata);

            if (knowledgeBaseDocumentId != null) {
                loadParametersMap.put(KNOWLEDGE_BASE_DOCUMENT_ID, knowledgeBaseDocumentId);
            }

            load(
                ParametersFactory.create(loadParametersMap), documentReader, documentTransformers, replacedChunkBytes,
                replacedChunk);
        }

        private @Nullable KnowledgeBaseDocumentChunk fetchChunk(long knowledgeBaseDocumentChunkId) {
            List<KnowledgeBaseDocumentChunk> knowledgeBaseDocumentChunks =
                knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(
                    List.of(knowledgeBaseDocumentChunkId));

            if (knowledgeBaseDocumentChunks.isEmpty()) {
                log.warn(
                    "Knowledge base document chunk {} no longer exists, the content is added as a new chunk",
                    knowledgeBaseDocumentChunkId);

                return null;
            }

            return knowledgeBaseDocumentChunks.getFirst();
        }

        private void validateDocumentId(long knowledgeBaseId, long knowledgeBaseDocumentId) {
            KnowledgeBaseDocument knowledgeBaseDocument = knowledgeBaseDocumentService.getKnowledgeBaseDocument(
                knowledgeBaseDocumentId);

            if (!Objects.equals(knowledgeBaseDocument.getKnowledgeBaseId(), knowledgeBaseId)) {
                throw new IllegalArgumentException(
                    "Document " + knowledgeBaseDocumentId + " does not belong to the selected knowledge base");
            }
        }

        @Override
        public List<Document> search(
            Parameters inputParameters, Parameters connectionParameters, EmbeddingModel embeddingModel) {

            Long knowledgeBaseId = inputParameters.getRequiredLong(KNOWLEDGE_BASE_ID);
            List<String> tagNames = inputParameters.getList(TAG_NAMES, String.class);

            org.springframework.ai.vectorstore.VectorStore wrappedVectorStore =
                new KnowledgeBaseVectorStoreWrapper(vectorStore, knowledgeBaseId, tagNames);

            return wrappedVectorStore.similaritySearch(inputParameters.getRequiredString(QUERY));
        }
    }
}
