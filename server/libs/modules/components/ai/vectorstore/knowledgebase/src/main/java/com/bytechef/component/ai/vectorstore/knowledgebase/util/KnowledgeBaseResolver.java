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

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.IS_MULTIPLE;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseWorkspaceResolver;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class KnowledgeBaseResolver {

    private static final int DEVELOPMENT = Environment.DEVELOPMENT.ordinal();

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseResolver.class);

    private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService;
    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver;

    @SuppressFBWarnings("EI")
    public KnowledgeBaseResolver(
        KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService,
        KnowledgeBaseDocumentService knowledgeBaseDocumentService, KnowledgeBaseService knowledgeBaseService,
        KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver) {

        this.knowledgeBaseDocumentChunkService = knowledgeBaseDocumentChunkService;
        this.knowledgeBaseDocumentService = knowledgeBaseDocumentService;
        this.knowledgeBaseService = knowledgeBaseService;
        this.knowledgeBaseWorkspaceResolver = knowledgeBaseWorkspaceResolver;
    }

    public Optional<Long> fetchDevelopmentKnowledgeBaseId(Parameters inputParameters, @Nullable Context context) {
        try {
            KnowledgeBase knowledgeBase = resolveKnowledgeBase(inputParameters, DEVELOPMENT, context);

            return Optional.of(knowledgeBase.getId());
        } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException exception) {
            log.debug("No knowledge base to list options for", exception);

            return Optional.empty();
        }
    }

    public List<KnowledgeBase> getDevelopmentKnowledgeBases(@Nullable Context context) {
        OptionalLong workspaceId = resolveWorkspaceId(context);

        if (workspaceId.isEmpty()) {
            return knowledgeBaseService.getKnowledgeBases(DEVELOPMENT);
        }

        return knowledgeBaseService.getKnowledgeBases(workspaceId.getAsLong(), DEVELOPMENT);
    }

    public Parameters resolveParameters(Parameters inputParameters, @Nullable Context context) {
        KnowledgeBase knowledgeBase = resolveKnowledgeBase(inputParameters, resolveEnvironment(context), context);

        Map<String, Object> resolvedParameters = new HashMap<>(inputParameters);

        resolvedParameters.put(KNOWLEDGE_BASE_ID, knowledgeBase.getId());

        return ParametersFactory.create(resolvedParameters);
    }

    /**
     * Besides the knowledge base, switches a document and a chunk selected in another environment to their counterparts
     * in the environment of the run.
     */
    public Parameters resolveUpdateParameters(Parameters inputParameters, @Nullable Context context) {
        KnowledgeBase knowledgeBase = resolveKnowledgeBase(inputParameters, resolveEnvironment(context), context);

        Map<String, Object> resolvedParameters = new HashMap<>(inputParameters);

        resolvedParameters.put(KNOWLEDGE_BASE_ID, knowledgeBase.getId());

        if (!Boolean.TRUE.equals(inputParameters.getBoolean(IS_MULTIPLE))) {
            Long documentId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID);
            Long chunkId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID);

            if (documentId != null) {
                resolvedParameters.put(KNOWLEDGE_BASE_DOCUMENT_ID, resolveDocumentId(documentId, knowledgeBase));
            }

            if (chunkId != null) {
                resolvedParameters.put(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, resolveChunkId(chunkId, knowledgeBase));
            }
        }

        return ParametersFactory.create(resolvedParameters);
    }

    private Optional<KnowledgeBase> fetchCounterpart(KnowledgeBase storedKnowledgeBase, int environment) {
        String name = storedKnowledgeBase.getName();
        Long workspaceId = storedKnowledgeBase.getWorkspaceId();

        if (workspaceId != null) {
            return knowledgeBaseService.fetchKnowledgeBase(workspaceId, name, environment);
        }

        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases(name, environment);

        if (knowledgeBases.size() == 1) {
            return Optional.of(knowledgeBases.getFirst());
        }

        return Optional.empty();
    }

    private List<Long> getSortedChunkIds(long documentId) {
        List<KnowledgeBaseDocumentChunk> chunks =
            knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunksByDocumentId(documentId);

        return chunks.stream()
            .map(KnowledgeBaseDocumentChunk::getId)
            .sorted()
            .toList();
    }

    private static boolean isCounterpart(KnowledgeBase sourceKnowledgeBase, KnowledgeBase targetKnowledgeBase) {
        return sourceKnowledgeBase.getWorkspaceId() != null &&
            sourceKnowledgeBase.getEnvironmentId() != targetKnowledgeBase.getEnvironmentId() &&
            Objects.equals(sourceKnowledgeBase.getWorkspaceId(), targetKnowledgeBase.getWorkspaceId()) &&
            Objects.equals(sourceKnowledgeBase.getName(), targetKnowledgeBase.getName());
    }

    private long resolveChunkId(long chunkId, KnowledgeBase knowledgeBase) {
        List<KnowledgeBaseDocumentChunk> chunks =
            knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(chunkId));

        if (chunks.isEmpty()) {
            return chunkId;
        }

        KnowledgeBaseDocumentChunk chunk = chunks.getFirst();

        long sourceDocumentId = chunk.getKnowledgeBaseDocumentId();

        long targetDocumentId = resolveDocumentId(sourceDocumentId, knowledgeBase);

        if (targetDocumentId == sourceDocumentId) {
            return chunkId;
        }

        List<Long> sourceChunkIds = getSortedChunkIds(sourceDocumentId);
        List<Long> targetChunkIds = getSortedChunkIds(targetDocumentId);

        int position = sourceChunkIds.indexOf(chunkId);

        if (position == -1 || sourceChunkIds.size() != targetChunkIds.size()) {
            KnowledgeBaseDocument document = knowledgeBaseDocumentService.getKnowledgeBaseDocument(targetDocumentId);

            throw new IllegalArgumentException(
                "Document '" + document.getName() + "' has a different number of chunks in this environment, so the " +
                    "chunk to update cannot be determined");
        }

        return targetChunkIds.get(position);
    }

    private long resolveDocumentId(long documentId, KnowledgeBase knowledgeBase) {
        Optional<KnowledgeBaseDocument> documentOptional = knowledgeBaseDocumentService.fetchKnowledgeBaseDocument(
            documentId);

        if (documentOptional.isEmpty()) {
            return documentId;
        }

        KnowledgeBaseDocument document = documentOptional.get();

        Long sourceKnowledgeBaseId = document.getKnowledgeBaseId();

        if (Objects.equals(sourceKnowledgeBaseId, knowledgeBase.getId())) {
            return documentId;
        }

        KnowledgeBase sourceKnowledgeBase = knowledgeBaseService.getKnowledgeBase(sourceKnowledgeBaseId);

        if (!isCounterpart(sourceKnowledgeBase, knowledgeBase)) {
            return documentId;
        }

        String documentName = document.getName();

        List<KnowledgeBaseDocument> knowledgeBaseDocuments = knowledgeBaseDocumentService.getKnowledgeBaseDocuments(
            knowledgeBase.getId());

        List<KnowledgeBaseDocument> sameNamedDocuments = knowledgeBaseDocuments.stream()
            .filter(knowledgeBaseDocument -> Objects.equals(knowledgeBaseDocument.getName(), documentName))
            .toList();

        if (sameNamedDocuments.isEmpty()) {
            throw new IllegalArgumentException(
                "Document '" + documentName + "' does not exist in knowledge base '" + knowledgeBase.getName() +
                    "' of this environment");
        }

        if (sameNamedDocuments.size() > 1) {
            throw new IllegalArgumentException(
                "Knowledge base '" + knowledgeBase.getName() + "' of this environment has several documents named '" +
                    documentName + "', so the document to update is not clear");
        }

        KnowledgeBaseDocument sameNamedDocument = sameNamedDocuments.getFirst();

        return sameNamedDocument.getId();
    }

    private static @Nullable Integer resolveEnvironment(@Nullable Context context) {
        if (context instanceof JobContextAware jobContextAware) {
            Long environmentId = jobContextAware.getEnvironmentId();

            if (environmentId != null) {
                return environmentId.intValue();
            }
        }

        Environment environment = EnvironmentContext.fetchCurrentEnvironment();

        return environment == null ? null : Integer.valueOf(environment.ordinal());
    }

    private KnowledgeBase resolveKnowledgeBase(
        Parameters inputParameters, @Nullable Integer environment, @Nullable Context context) {

        String name = inputParameters.getString(KNOWLEDGE_BASE_NAME);

        if (name != null && !name.isBlank()) {
            return resolveKnowledgeBaseByName(name, environment, context);
        }

        Long storedKnowledgeBaseId = inputParameters.getLong(KNOWLEDGE_BASE_ID);

        if (storedKnowledgeBaseId == null) {
            throw new IllegalArgumentException("Knowledge base is required");
        }

        return resolveStoredKnowledgeBase(storedKnowledgeBaseId, environment);
    }

    private KnowledgeBase resolveKnowledgeBaseByName(
        String name, @Nullable Integer environment, @Nullable Context context) {

        if (environment == null) {
            throw new IllegalStateException(
                "The environment is not known, so the knowledge base cannot be resolved");
        }

        OptionalLong workspaceId = resolveWorkspaceId(context);

        if (workspaceId.isPresent()) {
            Optional<KnowledgeBase> knowledgeBaseOptional = knowledgeBaseService.fetchKnowledgeBase(
                workspaceId.getAsLong(), name, environment);

            return knowledgeBaseOptional.orElseThrow(
                () -> new IllegalArgumentException(
                    "Knowledge base '" + name + "' does not exist in this workspace and environment"));
        }

        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases(name, environment);

        if (knowledgeBases.isEmpty()) {
            throw new IllegalArgumentException("Knowledge base '" + name + "' does not exist in this environment");
        }

        if (knowledgeBases.size() > 1) {
            throw new IllegalStateException(
                "Several workspaces have a knowledge base '" + name + "' in this environment and the workspace of " +
                    "the workflow is not known");
        }

        return knowledgeBases.getFirst();
    }

    private KnowledgeBase resolveStoredKnowledgeBase(long storedKnowledgeBaseId, @Nullable Integer environment) {
        KnowledgeBase storedKnowledgeBase = knowledgeBaseService.getKnowledgeBase(storedKnowledgeBaseId);

        if (environment == null) {
            log.warn(
                "The environment is not known, using the stored knowledge base id={} name='{}'", storedKnowledgeBaseId,
                storedKnowledgeBase.getName());

            return storedKnowledgeBase;
        }

        if (storedKnowledgeBase.getEnvironmentId() == environment) {
            return storedKnowledgeBase;
        }

        Optional<KnowledgeBase> counterpartOptional = fetchCounterpart(storedKnowledgeBase, environment);

        if (counterpartOptional.isEmpty()) {
            log.warn(
                "Knowledge base '{}' does not exist in environment {}, using the stored id={} from environment {}",
                storedKnowledgeBase.getName(), environment, storedKnowledgeBaseId,
                storedKnowledgeBase.getEnvironmentId());

            return storedKnowledgeBase;
        }

        return counterpartOptional.get();
    }

    private OptionalLong resolveWorkspaceId(@Nullable Context context) {
        ActionContextAware actionContextAware = toActionContextAware(context);

        if (actionContextAware == null) {
            return OptionalLong.empty();
        }

        String workflowId = actionContextAware.getWorkflowId();

        if (workflowId != null) {
            OptionalLong workspaceId = knowledgeBaseWorkspaceResolver.resolveByWorkflowId(workflowId);

            if (workspaceId.isPresent()) {
                return workspaceId;
            }
        }

        Long jobPrincipalId = actionContextAware.getJobPrincipalId();
        PlatformType platformType = actionContextAware.getPlatformType();

        if (jobPrincipalId == null || platformType == null) {
            return OptionalLong.empty();
        }

        return knowledgeBaseWorkspaceResolver.resolveByJobPrincipalId(jobPrincipalId, platformType);
    }

    private static @Nullable ActionContextAware toActionContextAware(@Nullable Context context) {
        if (context instanceof ActionContextAware actionContextAware) {
            return actionContextAware;
        }

        if (context instanceof JobContextAware jobContextAware &&
            jobContextAware.toActionContext(KNOWLEDGE_BASE, 1, KNOWLEDGE_BASE,
                null) instanceof ActionContextAware actionContextAware) {

            return actionContextAware;
        }

        return null;
    }
}
