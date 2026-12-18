/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.toolsearch.ToolIndex;
import org.springframework.ai.tool.toolsearch.ToolReference;
import org.springframework.ai.tool.toolsearch.ToolSearchRequest;
import org.springframework.ai.tool.toolsearch.ToolSearchResponse;
import org.springframework.ai.tool.toolsearch.index.vectorstore.VectorToolIndex;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CatalogToolIndex implements ToolIndex {

    static final String METADATA_SESSION_ID = "sessionId";

    private static final Logger log = LoggerFactory.getLogger(CatalogToolIndex.class);

    private static final double EXACT_NAME_SCORE = 1.0;
    private static final Pattern NON_IDENTIFIER = Pattern.compile("[^A-Za-z0-9_]+");
    private static final double SIMILARITY_THRESHOLD = 0.2;

    private final VectorStore vectorStore;
    private final Set<String> catalogSessionIds;
    private final Set<String> hiddenToolNames;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CatalogToolIndex(VectorStore vectorStore, Set<String> catalogSessionIds) {
        this(vectorStore, catalogSessionIds, Set.of());
    }

    private CatalogToolIndex(VectorStore vectorStore, Set<String> catalogSessionIds, Set<String> hiddenToolNames) {
        this.vectorStore = vectorStore;
        this.catalogSessionIds = Set.copyOf(catalogSessionIds);
        this.hiddenToolNames = Set.copyOf(hiddenToolNames);
    }

    public CatalogToolIndex withoutTools(Set<String> hiddenToolNames) {
        return new CatalogToolIndex(vectorStore, catalogSessionIds, hiddenToolNames);
    }

    @Override
    public void indexTool(String sessionId, ToolReference toolReference) {
        indexTools(sessionId, List.of(toolReference));
    }

    @Override
    public void indexTools(String sessionId, List<ToolReference> toolReferences) {
        if (log.isTraceEnabled()) {
            log.trace("Not indexing {} request tools under session {}", toolReferences.size(), sessionId);
        }
    }

    @Override
    public void clearIndex(String sessionId) {
        if (catalogSessionIds.contains(sessionId)) {
            return;
        }

        vectorStore.delete(
            new FilterExpressionBuilder()
                .eq(METADATA_SESSION_ID, sessionId)
                .build());
    }

    @Override
    public ToolSearchResponse search(ToolSearchRequest toolSearchRequest) {
        List<String> sessionIds = new ArrayList<>(catalogSessionIds);

        Integer maxResults = toolSearchRequest.maxResults();
        int perSessionTopK = maxResults != null ? maxResults : 10;

        int topK = perSessionTopK * sessionIds.size();

        SearchRequest searchRequest = SearchRequest.builder()
            .query(toolSearchRequest.query())
            .topK(topK)
            .similarityThreshold(SIMILARITY_THRESHOLD)
            .filterExpression(visibleToolsFilter(sessionIds))
            .build();

        Map<String, ToolReference> bestByToolName = new LinkedHashMap<>();

        mergeBest(bestByToolName, exactNameDocuments(toolSearchRequest.query(), sessionIds), EXACT_NAME_SCORE);
        mergeBest(bestByToolName, vectorStore.similaritySearch(searchRequest), null);

        List<ToolReference> merged = new ArrayList<>(bestByToolName.values());

        merged.sort((left, right) -> Double.compare(score(right), score(left)));

        if (maxResults != null && merged.size() > maxResults) {
            merged = new ArrayList<>(merged.subList(0, maxResults));
        }

        return new ToolSearchResponse(merged, merged.size(), null);
    }

    private @Nullable List<Document> exactNameDocuments(String query, List<String> sessionIds) {
        List<String> toolNames = identifierTokens(query)
            .stream()
            .filter(toolName -> !hiddenToolNames.contains(toolName))
            .toList();

        if (toolNames.isEmpty()) {
            return null;
        }

        FilterExpressionBuilder filterExpressionBuilder = new FilterExpressionBuilder();

        SearchRequest searchRequest = SearchRequest.builder()
            .query(query)
            .topK(toolNames.size() * sessionIds.size())
            .similarityThresholdAll()
            .filterExpression(
                filterExpressionBuilder.and(
                    filterExpressionBuilder.in(METADATA_SESSION_ID, sessionIds.toArray()),
                    filterExpressionBuilder.in(VectorToolIndex.METADATA_TOOL_NAME, toolNames.toArray()))
                    .build())
            .build();

        return vectorStore.similaritySearch(searchRequest);
    }

    private Filter.Expression visibleToolsFilter(List<String> sessionIds) {
        FilterExpressionBuilder filterExpressionBuilder = new FilterExpressionBuilder();

        FilterExpressionBuilder.Op sessionFilter = filterExpressionBuilder.in(
            METADATA_SESSION_ID, sessionIds.toArray());

        if (hiddenToolNames.isEmpty()) {
            return sessionFilter.build();
        }

        return filterExpressionBuilder.and(
            sessionFilter,
            filterExpressionBuilder.nin(VectorToolIndex.METADATA_TOOL_NAME, hiddenToolNames.toArray()))
            .build();
    }

    static List<String> identifierTokens(@Nullable String query) {
        if (query == null) {
            return List.of();
        }

        List<String> identifierTokens = new ArrayList<>();

        for (String token : NON_IDENTIFIER.split(query)) {
            if (looksLikeToolName(token) && !identifierTokens.contains(token)) {
                identifierTokens.add(token);
            }
        }

        return identifierTokens;
    }

    private static boolean looksLikeToolName(String token) {
        if (token.isEmpty() || !Character.isLetter(token.charAt(0))) {
            return false;
        }

        if (token.indexOf('_') >= 0) {
            return true;
        }

        for (int index = 1; index < token.length(); index++) {
            if (Character.isUpperCase(token.charAt(index))) {
                return true;
            }
        }

        return false;
    }

    private static void mergeBest(
        Map<String, ToolReference> bestByToolName, @Nullable List<Document> documents, @Nullable Double score) {

        if (documents == null) {
            return;
        }

        for (Document document : documents) {
            ToolReference toolReference = toToolReference(document, score);

            bestByToolName.merge(
                toolReference.toolName(), toolReference,
                (existing, candidate) -> score(candidate) > score(existing) ? candidate : existing);
        }
    }

    private static ToolReference toToolReference(Document document, @Nullable Double score) {
        Map<String, Object> metadata = document.getMetadata();

        return ToolReference.builder()
            .toolName((String) Objects.requireNonNull(metadata.get(VectorToolIndex.METADATA_TOOL_NAME)))
            .relevanceScore(score == null ? Objects.requireNonNullElse(document.getScore(), 0.0) : score)
            .summary((String) Objects.requireNonNull(metadata.get(VectorToolIndex.METADATA_TOOL_DESCRIPTION)))
            .build();
    }

    private static double score(@Nullable ToolReference toolReference) {
        if (toolReference == null) {
            return 0.0;
        }

        Double relevanceScore = toolReference.relevanceScore();

        return relevanceScore == null ? 0.0 : relevanceScore;
    }
}
