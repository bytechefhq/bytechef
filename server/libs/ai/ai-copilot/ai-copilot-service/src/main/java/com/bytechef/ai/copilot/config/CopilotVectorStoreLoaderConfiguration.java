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

package com.bytechef.ai.copilot.config;

import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.domain.CopilotVectorStore;
import com.bytechef.ai.copilot.service.CopilotVectorStoreService;
import com.knuddels.jtokkit.api.EncodingType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.TokenCountBatchingStrategy;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Marko Kriskovic
 */
@Configuration
@ConditionalOnCopilot
@ConditionalOnProperty(prefix = "bytechef.ai.vectorstore", name = "provider", havingValue = "pgvector")
@ConditionalOnProperty(prefix = "bytechef.ai.vectorstore.pgvector", name = "url")
class CopilotVectorStoreLoaderConfiguration {

    private static final String CATEGORY = "category";
    private static final String CLASSPATH_DOCS_PATTERN = "classpath*:docs/**/*.md*";
    private static final String DOCS = "docs";
    private static final long DOCS_LOAD_LOCK_KEY = 3_227_000_001L;
    private static final String LOCK_SQL = "SELECT pg_advisory_lock(?)";
    private static final int MAX_TOKENS = 1536;
    private static final String NAME = "name";
    private static final String UNLOCK_SQL = "SELECT pg_advisory_unlock(?)";

    private static final Logger log = LoggerFactory.getLogger(CopilotVectorStoreLoaderConfiguration.class);

    private final TokenCountBatchingStrategy batchingStrategy;
    private final ObjectProvider<VectorStore> copilotDocsLoaderVectorStoreProvider;
    private final CopilotVectorStoreService copilotVectorStoreService;
    private final JdbcTemplate pgVectorJdbcTemplate;
    private final ResourcePatternResolver resourcePatternResolver;
    private final ObjectProvider<Executor> workerExecutorProvider;

    @SuppressFBWarnings(value = "EI")
    public CopilotVectorStoreLoaderConfiguration(
        CopilotVectorStoreService copilotVectorStoreService,
        @Qualifier("copilotDocsLoaderVectorStore") ObjectProvider<VectorStore> copilotDocsLoaderVectorStoreProvider,
        @Qualifier("pgVectorJdbcTemplate") JdbcTemplate pgVectorJdbcTemplate,
        @Qualifier("workerExecutor") ObjectProvider<Executor> workerExecutorProvider) {

        this.batchingStrategy = new TokenCountBatchingStrategy(
            EncodingType.CL100K_BASE, 8191, 0.1, Document.DEFAULT_CONTENT_FORMATTER, MetadataMode.ALL);
        this.copilotDocsLoaderVectorStoreProvider = copilotDocsLoaderVectorStoreProvider;
        this.copilotVectorStoreService = copilotVectorStoreService;
        this.pgVectorJdbcTemplate = pgVectorJdbcTemplate;
        this.resourcePatternResolver = new PathMatchingResourcePatternResolver();
        this.workerExecutorProvider = workerExecutorProvider;
    }

    @EventListener(ApplicationStartedEvent.class)
    public void onApplicationStartedEvent() {
        Thread thread = Thread.ofVirtual()
            .name("copilot-docs-indexing")
            .unstarted(this::startIndexDocs);

        thread.start();
    }

    void indexDocs() {
        VectorStore vectorStore = copilotDocsLoaderVectorStoreProvider.getIfAvailable();

        if (vectorStore == null) {
            log.warn(
                "Skipping copilot documentation indexing: no internal Copilot embedding key " +
                    "(bytechef.ai.copilot.embedding.api-key) is set. Set it and restart to index copilot docs.");

            return;
        }

        pgVectorJdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            lockDocsLoad(connection);

            try {
                storeDocsDocuments(vectorStore, getVectorsMetadataList());
            } finally {
                unlockDocsLoad(connection);
            }

            return null;
        });
    }

    private void startIndexDocs() {
        Executor executor = workerExecutorProvider.getIfAvailable(() -> Runnable::run);

        try {
            executor.execute(this::indexDocsAndLogFailure);
        } catch (RejectedExecutionException exception) {
            log.warn("Copilot documentation indexing could not start", exception);
        }
    }

    private void indexDocsAndLogFailure() {
        log.info("Copilot documentation indexing started");

        try {
            indexDocs();
        } catch (RuntimeException exception) {
            log.error("Copilot documentation indexing failed", exception);
        }
    }

    private void addDocumentChunks(
        String name, List<Document> documents, String cleanedDocument, int hash) {

        List<String> chunks = splitDocument(cleanedDocument.split("\\s+"));

        for (String chunk : chunks) {
            documents.add(new Document(chunk, Map.of(CATEGORY, DOCS, NAME, name, "hash", hash)));
        }
    }

    private void addToDocuments(
        VectorStore vectorStore, List<Map<String, Object>> vectorStoreMetadataList, String name, String content,
        List<Document> documents) {

        String cleanedDocument = preprocessDocument(content);
        int hash = cleanedDocument.hashCode();

        if (!containsVectorStoreFile(vectorStoreMetadataList, name)) {
            if (!cleanedDocument.isEmpty()) {
                addDocumentChunks(name, documents, cleanedDocument, hash);
            }
        } else {
            Optional<Map<String, Object>> vectorStoreFileMetadata = getVectorStoreFile(
                vectorStoreMetadataList, name);

            if (vectorStoreFileMetadata.isPresent()) {
                Map<String, Object> fileMetadata = vectorStoreFileMetadata.get();
                int vectorHash = (int) fileMetadata.get("hash");

                if (vectorHash != hash) {
                    deleteFromVectorStore(vectorStore, name);

                    addDocumentChunks(name, documents, cleanedDocument, hash);
                }
            }
        }
    }

    private static boolean containsVectorStoreFile(
        List<Map<String, Object>> vectorStoreList, String fileName) {

        return !vectorStoreList.isEmpty() && vectorStoreList.stream()
            .anyMatch(map -> fileName.equals(map.get(NAME)) && DOCS.equals(map.get(CATEGORY)));
    }

    private void deleteFromVectorStore(VectorStore vectorStore, String name) {
        vectorStore.delete(String.format("name == '%s' AND category == '%s'", name, DOCS));
    }

    private static String extractDocName(Resource resource) {
        try {
            String uri = resource.getURI()
                .toString();
            int docsIndex = uri.indexOf("/docs/");

            if (docsIndex != -1) {
                return uri.substring(docsIndex + 6)
                    .replaceAll("\\.(md|mdx)$", "");
            }

            String filename = resource.getFilename();

            if (filename != null) {
                return filename.replaceAll("\\.(md|mdx)$", "");
            }
        } catch (IOException ignored) {
        }

        return "unknown";
    }

    private static Optional<Map<String, Object>> getVectorStoreFile(
        List<Map<String, Object>> vectorStoreList, String fileName) {

        return vectorStoreList.stream()
            .filter(map -> fileName.equals(map.get(NAME)) && DOCS.equals(map.get(CATEGORY)))
            .findFirst();
    }

    private List<Map<String, Object>> getVectorsMetadataList() {
        if (copilotVectorStoreService.count() > 0) {
            return copilotVectorStoreService.findAll()
                .stream()
                .map(CopilotVectorStore::getMetadata)
                .toList();
        }

        return List.of();
    }

    private static void lockDocsLoad(Connection connection) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(LOCK_SQL)) {
            preparedStatement.setLong(1, DOCS_LOAD_LOCK_KEY);

            preparedStatement.execute();
        }
    }

    private static String preprocessDocument(String document) {
        Pattern htmlTagsPattern = Pattern.compile("<[^>]*>");

        Matcher matcher = htmlTagsPattern.matcher(document);

        document = matcher.replaceAll("");

        Pattern pixelLinkPattern = Pattern.compile("^!.+$", Pattern.MULTILINE);

        Matcher pixelLinkMatcher = pixelLinkPattern.matcher(document);

        document = pixelLinkMatcher.replaceAll("");

        Pattern colonPattern = Pattern.compile("^\\|:.+$", Pattern.MULTILINE);

        Matcher colonMatcher = colonPattern.matcher(document);

        document = colonMatcher.replaceAll("");

        Pattern linkPattern = Pattern.compile("^\\[.*\\)$", Pattern.MULTILINE);

        Matcher linkMatcher = linkPattern.matcher(document);

        document = linkMatcher.replaceAll("");

        Pattern headerPattern = Pattern.compile("^---.*\\n([\\s\\S]*?)^---\n", Pattern.MULTILINE);

        Matcher headerMatcher = headerPattern.matcher(document);

        document = headerMatcher.replaceAll("");

        Pattern propertiesPattern = Pattern.compile("^#### Properties.*$", Pattern.MULTILINE);

        Matcher propertiesMatcher = propertiesPattern.matcher(document);

        document = propertiesMatcher.replaceAll("");

        Pattern tablePattern = Pattern.compile("^\\|.*\\|$", Pattern.MULTILINE);

        Matcher tableMatcher = tablePattern.matcher(document);

        document = tableMatcher.replaceAll("");

        Pattern spacePattern = Pattern.compile("\\s+");

        Matcher spaceMatcher = spacePattern.matcher(document);

        document = spaceMatcher.replaceAll(" ");

        return document.trim();
    }

    private static List<String> splitDocument(String[] tokens) {
        List<String> chunks = new ArrayList<>();
        StringBuilder currentChunk = new StringBuilder();
        int tokenCount = 0;

        for (String token : tokens) {
            if (tokenCount + 1 > MAX_TOKENS) {
                chunks.add(StringUtils.trim(currentChunk.toString()));
                currentChunk.setLength(0);

                tokenCount = 0;
            }

            currentChunk.append(token);
            currentChunk.append(" ");

            tokenCount++;
        }

        if (!currentChunk.isEmpty()) {
            chunks.add(StringUtils.trim(currentChunk.toString()));
        }

        return chunks;
    }

    private void deleteStaleDocsFromVectorStore(
        VectorStore vectorStore, List<Map<String, Object>> vectorsMetadataList, Set<String> resourceNames) {

        Set<String> deleted = new HashSet<>();

        for (Map<String, Object> metadata : vectorsMetadataList) {
            if (!DOCS.equals(metadata.get(CATEGORY))) {
                continue;
            }

            String name = (String) metadata.get(NAME);

            if (name != null && !resourceNames.contains(name) && deleted.add(name)) {
                deleteFromVectorStore(vectorStore, name);
            }
        }
    }

    private void storeDocsDocuments(VectorStore vectorStore, List<Map<String, Object>> vectorsMetadataList) {
        List<Document> documents = new ArrayList<>();
        Set<String> resourceNames = new HashSet<>();

        storeDocsFromClasspath(vectorStore, vectorsMetadataList, documents, resourceNames);

        for (List<Document> batch : batchingStrategy.batch(documents)) {
            vectorStore.add(batch);
        }

        deleteStaleDocsFromVectorStore(vectorStore, vectorsMetadataList, resourceNames);

        log.info(
            "Copilot documentation indexing completed: {} docs scanned, {} chunks added to the vector store",
            resourceNames.size(), documents.size());
    }

    private void storeDocsFromClasspath(
        VectorStore vectorStore, List<Map<String, Object>> vectorsMetadataList, List<Document> documents,
        Set<String> resourceNames) {

        try {
            Resource[] resources = resourcePatternResolver.getResources(CLASSPATH_DOCS_PATTERN);

            for (Resource resource : resources) {
                if (resource.isReadable()) {
                    try (InputStream inputStream = resource.getInputStream()) {
                        String content = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
                        String docName = extractDocName(resource);

                        resourceNames.add(docName);
                        addToDocuments(vectorStore, vectorsMetadataList, docName, content, documents);
                    }
                }
            }
        } catch (IOException ioException) {
            throw new RuntimeException("Error loading docs from classpath", ioException);
        }
    }

    private static void unlockDocsLoad(Connection connection) {
        try (PreparedStatement preparedStatement = connection.prepareStatement(UNLOCK_SQL)) {
            preparedStatement.setLong(1, DOCS_LOAD_LOCK_KEY);

            preparedStatement.execute();
        } catch (SQLException sqlException) {
            log.warn("Could not release the copilot documentation indexing lock", sqlException);
        }
    }
}
