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

package com.bytechef.component.ai.vectorstore.s3.vectorstore;

import static com.bytechef.component.ai.vectorstore.s3.vectorstore.S3TextPreservingVectorStore.CONTENT_METADATA_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.s3.DocumentUtils;
import org.springframework.ai.vectorstore.s3.S3VectorStore;
import software.amazon.awssdk.services.s3vectors.S3VectorsClient;
import software.amazon.awssdk.services.s3vectors.model.DistanceMetric;
import software.amazon.awssdk.services.s3vectors.model.PutInputVector;
import software.amazon.awssdk.services.s3vectors.model.PutVectorsRequest;

/**
 * @author Marko Krišković
 */
class S3TextPreservingVectorStoreTest {

    private final S3VectorStore s3VectorStore = mock(S3VectorStore.class);
    private final S3TextPreservingVectorStore textPreservingVectorStore =
        new S3TextPreservingVectorStore(DistanceMetric.COSINE, s3VectorStore);

    @Test
    void testAddCopiesTextIntoMetadata() {
        textPreservingVectorStore.add(List.of(new Document("id-1", "some content", Map.of("source", "readme.md"))));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> argumentCaptor = ArgumentCaptor.forClass(List.class);

        verify(s3VectorStore).add(argumentCaptor.capture());

        Document document = argumentCaptor.getValue()
            .getFirst();

        assertEquals("id-1", document.getId());
        assertEquals("some content", document.getText());
        assertEquals("some content", document.getMetadata()
            .get(CONTENT_METADATA_KEY));
        assertEquals("readme.md", document.getMetadata()
            .get("source"));
    }

    @Test
    void testSimilaritySearchRestoresTextAndKey() {
        when(s3VectorStore.similaritySearch(any(SearchRequest.class)))
            .thenReturn(
                List.of(
                    Document.builder()
                        .text("id-1")
                        .metadata(Map.of(CONTENT_METADATA_KEY, "some content", "source", "readme.md"))
                        .build()));

        List<Document> documents = textPreservingVectorStore.similaritySearch(
            SearchRequest.builder()
                .query("content")
                .build());

        Document document = documents.getFirst();

        assertEquals("id-1", document.getId());
        assertEquals("some content", document.getText());
        assertEquals("readme.md", document.getMetadata()
            .get("source"));
        assertFalse(document.getMetadata()
            .containsKey(CONTENT_METADATA_KEY));
    }

    @Test
    void testSimilaritySearchKeepsDocumentsWithoutStoredText() {
        when(s3VectorStore.similaritySearch(any(SearchRequest.class)))
            .thenReturn(
                List.of(
                    Document.builder()
                        .text("id-1")
                        .metadata(Map.of("source", "readme.md"))
                        .build()));

        List<Document> documents = textPreservingVectorStore.similaritySearch(
            SearchRequest.builder()
                .query("content")
                .build());

        Document document = documents.getFirst();

        assertEquals("id-1", document.getText());
        assertEquals("readme.md", document.getMetadata()
            .get("source"));
    }

    @Test
    void testSimilaritySearchReturnsEmptyListWhenStoreReturnsNull() {
        when(s3VectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(null);

        List<Document> documents = textPreservingVectorStore.similaritySearch(
            SearchRequest.builder()
                .query("content")
                .build());

        assertEquals(List.of(), documents);
    }

    @Test
    void testAddSplitsLargeLoadsIntoSmallerRequests() {
        textPreservingVectorStore.add(Collections.nCopies(201, new Document("id-1", "some content", Map.of())));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> argumentCaptor = ArgumentCaptor.forClass(List.class);

        verify(s3VectorStore, times(3)).add(argumentCaptor.capture());

        List<Integer> sizes = argumentCaptor.getAllValues()
            .stream()
            .map(List::size)
            .toList();

        assertEquals(List.of(100, 100, 1), sizes);
    }

    @Test
    void testSimilaritySearchAppliesTheSimilarityThreshold() {
        when(s3VectorStore.similaritySearch(any(SearchRequest.class)))
            .thenReturn(List.of(createResult("near", 0.25f), createResult("far", 0.75f)));

        List<Document> documents = textPreservingVectorStore.similaritySearch(
            SearchRequest.builder()
                .query("content")
                .similarityThreshold(0.5)
                .build());

        assertEquals(1, documents.size());

        Document document = documents.getFirst();

        assertEquals("near", document.getId());
        assertEquals(0.75, document.getScore());
    }

    @Test
    void testSimilaritySearchScoresEuclideanDistance() {
        S3TextPreservingVectorStore euclideanVectorStore = new S3TextPreservingVectorStore(
            DistanceMetric.EUCLIDEAN, s3VectorStore);

        when(s3VectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(createResult("id-1", 3f)));

        List<Document> documents = euclideanVectorStore.similaritySearch(
            SearchRequest.builder()
                .query("content")
                .build());

        Document document = documents.getFirst();

        assertEquals(0.25, document.getScore());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testAddEmbedsTheTextOnceAndStoresReadableMetadata() {
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        S3VectorsClient s3VectorsClient = mock(S3VectorsClient.class);

        when(embeddingModel.embed(anyList(), any(), any())).thenReturn(List.of(new float[] {
            0.1f, 0.2f
        }));

        S3TextPreservingVectorStore vectorStore = new S3TextPreservingVectorStore(
            DistanceMetric.COSINE,
            new S3VectorStore.Builder(s3VectorsClient, embeddingModel)
                .vectorBucketName("bucket")
                .indexName("index")
                .build());

        Document document = new Document(
            "id-1", "some content", Map.of("linkUrls", List.of("https://a.test", "https://b.test"), "page", 3));

        vectorStore.add(List.of(document));

        ArgumentCaptor<List<Document>> documentsArgumentCaptor = ArgumentCaptor.forClass(List.class);

        verify(embeddingModel).embed(documentsArgumentCaptor.capture(), any(), any());

        Document embeddedDocument = documentsArgumentCaptor.getValue()
            .getFirst();

        assertEquals(
            document.getFormattedContent(MetadataMode.ALL), embeddedDocument.getFormattedContent(MetadataMode.ALL));

        ArgumentCaptor<PutVectorsRequest> requestArgumentCaptor = ArgumentCaptor.forClass(PutVectorsRequest.class);

        verify(s3VectorsClient).putVectors(requestArgumentCaptor.capture());

        PutVectorsRequest putVectorsRequest = requestArgumentCaptor.getValue();

        PutInputVector putInputVector = putVectorsRequest.vectors()
            .getFirst();

        Map<String, Object> metadata = DocumentUtils.fromDocument(putInputVector.metadata());

        assertEquals("some content", metadata.get(CONTENT_METADATA_KEY));
        assertEquals("https://a.test, https://b.test", metadata.get("linkUrls"));
        assertEquals(new BigDecimal(3), metadata.get("page"));
    }

    private static Document createResult(String key, float distance) {
        return Document.builder()
            .text(key)
            .metadata(Map.of(CONTENT_METADATA_KEY, "some content", "SPRING_AI_S3_DISTANCE", distance))
            .build();
    }
}
