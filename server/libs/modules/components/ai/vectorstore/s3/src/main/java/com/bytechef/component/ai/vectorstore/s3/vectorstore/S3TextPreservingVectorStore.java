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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.ContentFormatter;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.s3.S3VectorStore;
import software.amazon.awssdk.services.s3vectors.model.DistanceMetric;

/**
 * @author Marko Krišković
 */
public class S3TextPreservingVectorStore implements VectorStore {

    public static final String CONTENT_METADATA_KEY = "bytechef_content";

    private static final String DISTANCE_METADATA_KEY = "SPRING_AI_S3_DISTANCE";

    private static final int MAX_VECTORS_PER_REQUEST = 100;

    private final DistanceMetric distanceMetric;
    private final S3VectorStore s3VectorStore;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public S3TextPreservingVectorStore(DistanceMetric distanceMetric, S3VectorStore s3VectorStore) {
        this.distanceMetric = distanceMetric;
        this.s3VectorStore = s3VectorStore;
    }

    @Override
    public void add(List<Document> documents) {
        List<Document> storedDocuments = documents.stream()
            .map(S3TextPreservingVectorStore::storeTextAsMetadata)
            .toList();

        for (int index = 0; index < storedDocuments.size(); index += MAX_VECTORS_PER_REQUEST) {
            int endIndex = Math.min(index + MAX_VECTORS_PER_REQUEST, storedDocuments.size());

            s3VectorStore.add(storedDocuments.subList(index, endIndex));
        }
    }

    @Override
    public void delete(List<String> idList) {
        s3VectorStore.delete(idList);
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        s3VectorStore.delete(filterExpression);
    }

    @Override
    public String getName() {
        return s3VectorStore.getName();
    }

    @Override
    public <T> Optional<T> getNativeClient() {
        return s3VectorStore.getNativeClient();
    }

    @Override
    public List<Document> similaritySearch(SearchRequest searchRequest) {
        List<Document> documents = s3VectorStore.similaritySearch(searchRequest);

        if (documents == null) {
            return List.of();
        }

        return documents.stream()
            .map(this::toSearchResult)
            .filter(document -> isAccepted(document, searchRequest.getSimilarityThreshold()))
            .toList();
    }

    private static Document storeTextAsMetadata(Document document) {
        String text = document.getText();

        if (text == null) {
            return document;
        }

        Map<String, Object> metadata = new HashMap<>(document.getMetadata());

        metadata.replaceAll((key, value) -> toStorableValue(value));
        metadata.put(CONTENT_METADATA_KEY, text);

        Document storedDocument = new Document(document.getId(), text, metadata);

        ContentFormatter contentFormatter = document.getContentFormatter();

        storedDocument.setContentFormatter(
            (formattedDocument, metadataMode) -> contentFormatter.format(document, metadataMode));

        return storedDocument;
    }

    private static Object toStorableValue(Object value) {
        if (value instanceof Collection<?> collection) {
            return collection.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));
        }

        if (value instanceof Boolean || value instanceof Number) {
            return value;
        }

        return String.valueOf(value);
    }

    private Document toSearchResult(Document document) {
        Map<String, Object> metadata = new HashMap<>(document.getMetadata());

        Object text = metadata.remove(CONTENT_METADATA_KEY);
        String key = document.getText();

        Document.Builder builder = Document.builder()
            .text(text == null ? key : text.toString())
            .metadata(metadata)
            .score(getScore(metadata.get(DISTANCE_METADATA_KEY)));

        if (key != null && !key.isBlank()) {
            builder.id(key);
        }

        return builder.build();
    }

    private @Nullable Double getScore(@Nullable Object distance) {
        if (!(distance instanceof Number number)) {
            return null;
        }

        double value = number.doubleValue();

        return distanceMetric == DistanceMetric.EUCLIDEAN ? 1 / (1 + value) : 1 - value;
    }

    private static boolean isAccepted(Document document, double similarityThreshold) {
        if (similarityThreshold == SearchRequest.SIMILARITY_THRESHOLD_ACCEPT_ALL) {
            return true;
        }

        Double score = document.getScore();

        return score != null && score >= similarityThreshold;
    }
}
