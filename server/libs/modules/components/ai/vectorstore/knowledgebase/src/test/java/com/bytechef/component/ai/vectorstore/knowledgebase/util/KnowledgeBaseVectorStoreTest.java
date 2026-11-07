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

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.vectorstore.VectorStore;
import com.bytechef.component.definition.Parameters;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentLoaderImpl;
import com.bytechef.platform.knowledgebase.file.storage.KnowledgeBaseFileStorage;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.DocumentReader;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class KnowledgeBaseVectorStoreTest {

    private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService =
        mock(KnowledgeBaseDocumentChunkService.class);
    private final KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade = mock(KnowledgeBaseDocumentFacade.class);
    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService = mock(KnowledgeBaseDocumentService.class);
    private final KnowledgeBaseFileStorage knowledgeBaseFileStorage = mock(KnowledgeBaseFileStorage.class);
    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
    private final org.springframework.ai.vectorstore.VectorStore springVectorStore =
        mock(org.springframework.ai.vectorstore.VectorStore.class);

    private VectorStore vectorStore;

    @BeforeEach
    void beforeEach() {
        when(knowledgeBaseService.getKnowledgeBase(anyLong())).thenReturn(new KnowledgeBase());
        when(knowledgeBaseDocumentFacade.saveKnowledgeBaseDocument(any())).thenAnswer(invocation -> {
            KnowledgeBaseDocument knowledgeBaseDocument = invocation.getArgument(0);

            if (knowledgeBaseDocument.getId() == null) {
                knowledgeBaseDocument.setId(10L);
            }

            return knowledgeBaseDocument;
        });
        when(knowledgeBaseDocumentService.saveKnowledgeBaseDocument(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
        when(knowledgeBaseDocumentChunkService.saveKnowledgeBaseDocumentChunk(any())).thenAnswer(invocation -> {
            KnowledgeBaseDocumentChunk knowledgeBaseDocumentChunk = invocation.getArgument(0);

            if (knowledgeBaseDocumentChunk.getId() == null) {
                knowledgeBaseDocumentChunk.setId(20L);
            }

            return knowledgeBaseDocumentChunk;
        });
        when(knowledgeBaseFileStorage.storeChunkContent(anyLong(), anyString())).thenReturn(mock(FileEntry.class));

        vectorStore = KnowledgeBaseVectorStore.createVectorStore(
            new KnowledgeBaseDocumentLoaderImpl(
                knowledgeBaseDocumentChunkService, knowledgeBaseDocumentFacade, knowledgeBaseDocumentService,
                knowledgeBaseFileStorage, knowledgeBaseService, springVectorStore),
            springVectorStore);
    }

    @Test
    void testLoadSetsDocumentSizeFromChunkTextInUtf8Bytes() {
        vectorStore.load(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_ID, 1L)), ParametersFactory.create(Map.of()), null,
            reader("hello", "wörld"), List.of());

        assertThat(getFirstSavedDocument().getDocumentSize()).isEqualTo(11L);
    }

    @Test
    void testLoadIntoExistingDocumentReplacesDocumentSize() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(1_000L));

        vectorStore.load(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_ID, 1L, KNOWLEDGE_BASE_DOCUMENT_ID, 5L)),
            ParametersFactory.create(Map.of()), null, reader("hello"), List.of());

        assertThat(getFirstSavedDocument().getDocumentSize()).isEqualTo(5L);
    }

    @Test
    void testChunkUpdateReplacesOnlyTheChunkSize() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(100L));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(7L)))
            .thenReturn(List.of(chunkOfDocument(5L)));
        when(springVectorStore.similaritySearch(any(SearchRequest.class)))
            .thenReturn(List.of(new Document("old-chunk", "0123456789", Map.of())));

        vectorStore.update(
            ParametersFactory.create(
                Map.of(KNOWLEDGE_BASE_ID, 1L, KNOWLEDGE_BASE_DOCUMENT_ID, 5L, KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 7L)),
            ParametersFactory.create(Map.of()), null, reader("hello"), List.of());

        assertThat(getFirstSavedDocument().getDocumentSize()).isEqualTo(95L);
    }

    @Test
    void testUpdateRejectsDocumentFromAnotherKnowledgeBase() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(100L));

        Parameters inputParameters = ParametersFactory.create(
            Map.of(KNOWLEDGE_BASE_ID, 2L, KNOWLEDGE_BASE_DOCUMENT_ID, 5L));
        Parameters connectionParameters = ParametersFactory.create(Map.of());
        DocumentReader documentReader = reader("hello");

        assertThatThrownBy(
            () -> vectorStore.update(inputParameters, connectionParameters, null, documentReader, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Document 5 does not belong to the selected knowledge base");

        verify(knowledgeBaseDocumentChunkService, never()).deleteKnowledgeBaseDocumentChunks(any());
        verify(springVectorStore, never()).delete(any(Filter.Expression.class));
    }

    @Test
    void testUpdateRejectsChunkOfDocumentFromAnotherKnowledgeBase() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(100L));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(7L)))
            .thenReturn(List.of(chunkOfDocument(5L)));

        Parameters inputParameters = ParametersFactory.create(
            Map.of(KNOWLEDGE_BASE_ID, 2L, KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 7L));
        Parameters connectionParameters = ParametersFactory.create(Map.of());
        DocumentReader documentReader = reader("hello");

        assertThatThrownBy(
            () -> vectorStore.update(inputParameters, connectionParameters, null, documentReader, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Document 5 does not belong to the selected knowledge base");

        verify(knowledgeBaseDocumentChunkService, never()).deleteKnowledgeBaseDocumentChunk(anyLong());
    }

    @Test
    void testChunkUpdateKeepsTheChunkIdSoItCanBeRepeated() {
        mockStoredChunk();

        updateChunk(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 5L), reader("hello"));

        verify(knowledgeBaseDocumentChunkService, never()).deleteKnowledgeBaseDocumentChunk(anyLong());
        verify(knowledgeBaseFileStorage).storeChunkContent(7L, "hello");
        assertThat(getAddedChunkIds()).containsExactly(7L);
    }

    @Test
    void testChunkUpdateAppendsTheRemainingDocumentsAsNewChunks() {
        mockStoredChunk();

        updateChunk(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 5L), reader("hello", "world"));

        assertThat(getAddedChunkIds()).containsExactly(7L, 20L);
    }

    @Test
    void testChunkUpdateWithoutNewContentDeletesTheChunk() {
        mockStoredChunk();

        updateChunk(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 5L), reader());

        verify(knowledgeBaseDocumentChunkService).deleteKnowledgeBaseDocumentChunk(7L);
    }

    @Test
    void testChunkUpdateWithoutADocumentStaysInTheDocumentOfTheChunk() {
        mockStoredChunk();

        updateChunk(Map.of(), reader("hello"));

        assertThat(getFirstSavedDocument().getId()).isEqualTo(5L);
        assertThat(getAddedChunkIds()).containsExactly(7L);
    }

    @Test
    void testUpdateOfAChunkThatNoLongerExistsAddsTheContentToTheDocument() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(100L));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(7L))).thenReturn(List.of());

        updateChunk(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 5L), reader("hello"));

        KnowledgeBaseDocument savedDocument = getFirstSavedDocument();

        assertThat(savedDocument.getId()).isEqualTo(5L);
        assertThat(savedDocument.getDocumentSize()).isEqualTo(105L);
        assertThat(getAddedChunkIds()).containsExactly(20L);
    }

    private void mockStoredChunk() {
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(5L)).thenReturn(existingDocument(100L));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(7L)))
            .thenReturn(List.of(chunkOfDocument(5L)));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunk(7L)).thenReturn(chunkOfDocument(5L));
    }

    private void updateChunk(Map<String, Object> documentParameters, DocumentReader documentReader) {
        Map<String, Object> parameters = new HashMap<>(documentParameters);

        parameters.put(KNOWLEDGE_BASE_ID, 1L);
        parameters.put(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 7L);

        vectorStore.update(
            ParametersFactory.create(parameters), ParametersFactory.create(Map.of()), null, documentReader,
            List.of());
    }

    @SuppressWarnings("unchecked")
    private List<Object> getAddedChunkIds() {
        ArgumentCaptor<List<Document>> documentsCaptor = ArgumentCaptor.forClass(List.class);

        verify(springVectorStore, atLeastOnce()).add(documentsCaptor.capture());

        return documentsCaptor.getAllValues()
            .stream()
            .flatMap(List::stream)
            .map(Document::getMetadata)
            .map(metadata -> metadata.get(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID))
            .toList();
    }

    private static KnowledgeBaseDocumentChunk chunkOfDocument(long knowledgeBaseDocumentId) {
        KnowledgeBaseDocumentChunk knowledgeBaseDocumentChunk = new KnowledgeBaseDocumentChunk();

        knowledgeBaseDocumentChunk.setId(7L);
        knowledgeBaseDocumentChunk.setKnowledgeBaseDocumentId(knowledgeBaseDocumentId);

        return knowledgeBaseDocumentChunk;
    }

    private static KnowledgeBaseDocument existingDocument(long documentSize) {
        KnowledgeBaseDocument knowledgeBaseDocument = new KnowledgeBaseDocument();

        knowledgeBaseDocument.setId(5L);
        knowledgeBaseDocument.setKnowledgeBaseId(1L);
        knowledgeBaseDocument.setDocumentSize(documentSize);

        return knowledgeBaseDocument;
    }

    private KnowledgeBaseDocument getFirstSavedDocument() {
        ArgumentCaptor<KnowledgeBaseDocument> captor = ArgumentCaptor.forClass(KnowledgeBaseDocument.class);

        verify(knowledgeBaseDocumentFacade).saveKnowledgeBaseDocument(captor.capture());

        return captor.getAllValues()
            .getFirst();
    }

    private static DocumentReader reader(String... texts) {
        List<Document> documents = Arrays.stream(texts)
            .map(Document::new)
            .toList();

        return () -> documents;
    }
}
