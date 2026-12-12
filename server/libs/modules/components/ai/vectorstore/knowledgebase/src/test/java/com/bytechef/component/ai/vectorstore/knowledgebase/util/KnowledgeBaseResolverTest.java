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
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.QUERY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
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
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class KnowledgeBaseResolverTest {

    private static final int DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    private static final int PRODUCTION = Environment.PRODUCTION.ordinal();
    private static final String WORKFLOW_ID = "workflow-1";
    private static final long WORKSPACE_ID = 7L;

    private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService =
        mock(KnowledgeBaseDocumentChunkService.class);
    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService = mock(KnowledgeBaseDocumentService.class);
    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
    private final KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver =
        mock(KnowledgeBaseWorkspaceResolver.class);

    private final KnowledgeBaseResolver knowledgeBaseResolver = new KnowledgeBaseResolver(
        knowledgeBaseDocumentChunkService, knowledgeBaseDocumentService, knowledgeBaseService,
        knowledgeBaseWorkspaceResolver);

    @BeforeEach
    void beforeEach() {
        when(knowledgeBaseWorkspaceResolver.resolveByWorkflowId(anyString())).thenReturn(OptionalLong.empty());
        when(knowledgeBaseWorkspaceResolver.resolveByWorkflowId(WORKFLOW_ID)).thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(knowledgeBaseService.fetchKnowledgeBase(anyLong(), anyString(), anyInt())).thenReturn(Optional.empty());
    }

    @AfterEach
    void afterEach() {
        EnvironmentContext.clear();
    }

    @Test
    void testResolvesNameInTheWorkspaceAndEnvironmentOfTheRun() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), actionContext(PRODUCTION))).isEqualTo(20L);

        verify(knowledgeBaseService, never()).getKnowledgeBases(anyString(), anyInt());
    }

    @Test
    void testResolvesNameFromAClusterElementContext() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        ActionContextAware actionContext = actionContext(PRODUCTION);
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.getEnvironmentId()).thenReturn((long) PRODUCTION);
        when(clusterElementContext.toActionContext(anyString(), anyInt(), anyString(), any()))
            .thenReturn(actionContext);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), clusterElementContext)).isEqualTo(20L);
    }

    @Test
    void testResolvesTheWorkspaceFromTheDeploymentWithoutAWorkflowId() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getEnvironmentId()).thenReturn((long) PRODUCTION);
        when(actionContext.getJobPrincipalId()).thenReturn(1051L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(knowledgeBaseWorkspaceResolver.resolveByJobPrincipalId(1051L, PlatformType.AUTOMATION))
            .thenReturn(OptionalLong.of(WORKSPACE_ID));

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), actionContext)).isEqualTo(20L);
    }

    @Test
    void testDoesNotUseAKnowledgeBaseOfAnotherWorkspace() {
        KnowledgeBase otherWorkspaceKnowledgeBase = knowledgeBase(30L, "Docs", PRODUCTION, 8L);

        when(knowledgeBaseService.getKnowledgeBases("Docs", PRODUCTION))
            .thenReturn(List.of(otherWorkspaceKnowledgeBase));

        ActionContextAware actionContext = actionContext(PRODUCTION);

        assertThatThrownBy(() -> resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), actionContext))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Knowledge base 'Docs' does not exist in this workspace and environment");
    }

    @Test
    void testUnknownWorkspaceUsesTheOnlyKnowledgeBaseWithTheName() {
        KnowledgeBase knowledgeBase = knowledgeBase(20L, "Docs", PRODUCTION, WORKSPACE_ID);

        when(knowledgeBaseService.getKnowledgeBases("Docs", PRODUCTION)).thenReturn(List.of(knowledgeBase));

        EnvironmentContext.set(Environment.PRODUCTION);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), null)).isEqualTo(20L);
    }

    @Test
    void testUnknownWorkspaceRejectsAnAmbiguousName() {
        KnowledgeBase firstKnowledgeBase = knowledgeBase(20L, "Docs", PRODUCTION, WORKSPACE_ID);
        KnowledgeBase secondKnowledgeBase = knowledgeBase(30L, "Docs", PRODUCTION, 8L);

        when(knowledgeBaseService.getKnowledgeBases("Docs", PRODUCTION))
            .thenReturn(List.of(firstKnowledgeBase, secondKnowledgeBase));

        EnvironmentContext.set(Environment.PRODUCTION);

        assertThatThrownBy(() -> resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(
                "Several workspaces have a knowledge base 'Docs' in this environment and the workspace of the " +
                    "workflow is not known");
    }

    @Test
    void testNamePreferredOverStoredId() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        assertThat(
            resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs", KNOWLEDGE_BASE_ID, 10L), actionContext(PRODUCTION)))
                .isEqualTo(20L);

        verify(knowledgeBaseService, never()).getKnowledgeBase(anyLong());
    }

    @Test
    void testStoredIdIsReplacedByTheSameNamedKnowledgeBaseOfTheEnvironment() {
        givenKnowledgeBase(10L, "Docs", DEVELOPMENT);
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_ID, 10L), actionContext(PRODUCTION))).isEqualTo(20L);
    }

    @Test
    void testStoredIdInTheEnvironmentOfTheRunIsUsedDirectly() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_ID, 20L), actionContext(PRODUCTION))).isEqualTo(20L);

        verify(knowledgeBaseService, never()).fetchKnowledgeBase(anyLong(), anyString(), anyInt());
    }

    @Test
    void testStoredIdIsKeptWithoutASameNamedKnowledgeBaseInTheEnvironment() {
        givenKnowledgeBase(10L, "Docs", DEVELOPMENT);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_ID, 10L), actionContext(PRODUCTION))).isEqualTo(10L);
    }

    @Test
    void testStoredIdIsKeptWhenTheEnvironmentIsNotKnown() {
        givenKnowledgeBase(10L, "Docs", DEVELOPMENT);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_ID, 10L), null)).isEqualTo(10L);
    }

    @Test
    void testStoredIdOfADeletedKnowledgeBaseFails() {
        when(knowledgeBaseService.getKnowledgeBase(10L))
            .thenThrow(new NoSuchElementException("Knowledge base 10 not found"));

        ActionContextAware actionContext = actionContext(PRODUCTION);

        assertThatThrownBy(() -> resolveId(Map.of(KNOWLEDGE_BASE_ID, 10L), actionContext))
            .isInstanceOf(NoSuchElementException.class)
            .hasMessage("Knowledge base 10 not found");
    }

    @Test
    void testNeitherKeyFails() {
        ActionContextAware actionContext = actionContext(PRODUCTION);

        assertThatThrownBy(() -> resolveId(Map.of(), actionContext))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Knowledge base is required");
    }

    @Test
    void testNameWithoutAnEnvironmentFails() {
        assertThatThrownBy(() -> resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("The environment is not known, so the knowledge base cannot be resolved");
    }

    @Test
    void testContextEnvironmentIsPreferredOverTheThreadLocal() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        EnvironmentContext.set(Environment.DEVELOPMENT);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), actionContext(PRODUCTION))).isEqualTo(20L);
    }

    @Test
    void testThreadLocalEnvironmentIsUsedWhenTheContextHasNone() {
        givenKnowledgeBase(15L, "Docs", Environment.STAGING.ordinal());

        EnvironmentContext.set(Environment.STAGING);

        assertThat(resolveId(Map.of(KNOWLEDGE_BASE_NAME, "Docs"), actionContext(null))).isEqualTo(15L);
    }

    @Test
    void testOtherParametersAreKept() {
        givenKnowledgeBase(20L, "Docs", PRODUCTION);

        Parameters resolvedParameters = knowledgeBaseResolver.resolveParameters(
            ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs", QUERY, "invoices")),
            actionContext(PRODUCTION));

        assertThat(resolvedParameters.getString(QUERY)).isEqualTo("invoices");
    }

    @Test
    void testDevelopmentKnowledgeBasesAreLimitedToTheWorkspace() {
        KnowledgeBase knowledgeBase = knowledgeBase(10L, "Docs", DEVELOPMENT, WORKSPACE_ID);

        when(knowledgeBaseService.getKnowledgeBases(WORKSPACE_ID, DEVELOPMENT)).thenReturn(List.of(knowledgeBase));

        assertThat(knowledgeBaseResolver.getDevelopmentKnowledgeBases(actionContext(null)))
            .containsExactly(knowledgeBase);

        verify(knowledgeBaseService, never()).getKnowledgeBases(anyInt());
    }

    @Test
    void testFetchDevelopmentKnowledgeBaseIdIsEmptyWhenNothingMatches() {
        assertThat(
            knowledgeBaseResolver.fetchDevelopmentKnowledgeBaseId(
                ParametersFactory.create(Map.of(KNOWLEDGE_BASE_NAME, "Docs")), actionContext(null)))
                    .isEmpty();
        assertThat(
            knowledgeBaseResolver.fetchDevelopmentKnowledgeBaseId(
                ParametersFactory.create(Map.of()), actionContext(null)))
                    .isEmpty();
    }

    @Nested
    class Documents {

        private static final long DEVELOPMENT_DOCUMENT_ID = 100L;
        private static final long PRODUCTION_DOCUMENT_ID = 200L;

        @BeforeEach
        void beforeEach() {
            givenKnowledgeBase(10L, "Docs", DEVELOPMENT);
            givenKnowledgeBase(20L, "Docs", PRODUCTION);
            givenDocument(DEVELOPMENT_DOCUMENT_ID, 10L, "guide.pdf");
            givenDocument(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf");
        }

        @Test
        void testDocumentIsTranslatedToTheSameNamedDocumentOfTheEnvironment() {
            givenDocumentsOfKnowledgeBase(
                20L, document(199L, 20L, "other.pdf"), document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));

            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_ID)).isEqualTo(20L);
            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isEqualTo(PRODUCTION_DOCUMENT_ID);
        }

        @Test
        void testDocumentOfTheResolvedKnowledgeBaseIsKept() {
            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, PRODUCTION_DOCUMENT_ID));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isEqualTo(PRODUCTION_DOCUMENT_ID);
        }

        @Test
        void testDocumentMissingInTheEnvironmentFails() {
            givenDocumentsOfKnowledgeBase(20L, document(199L, 20L, "other.pdf"));

            assertThatThrownBy(() -> resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Document 'guide.pdf' does not exist in knowledge base 'Docs' of this environment");
        }

        @Test
        void testAmbiguousDocumentNameFails() {
            givenDocumentsOfKnowledgeBase(
                20L, document(199L, 20L, "guide.pdf"), document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));

            assertThatThrownBy(() -> resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                    "Knowledge base 'Docs' of this environment has several documents named 'guide.pdf', so the " +
                        "document to update is not clear");
        }

        @Test
        void testDocumentOfADifferentKnowledgeBaseIsNotTranslated() {
            givenKnowledgeBase(11L, "Invoices", DEVELOPMENT);
            givenDocument(101L, 11L, "guide.pdf");
            givenDocumentsOfKnowledgeBase(20L, document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));

            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 101L));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isEqualTo(101L);
        }

        @Test
        void testDocumentOfTheSameNamedKnowledgeBaseOfAnotherWorkspaceIsNotTranslated() {
            KnowledgeBase otherWorkspaceKnowledgeBase = knowledgeBase(12L, "Docs", DEVELOPMENT, 8L);

            when(knowledgeBaseService.getKnowledgeBase(12L)).thenReturn(otherWorkspaceKnowledgeBase);

            givenDocument(102L, 12L, "guide.pdf");
            givenDocumentsOfKnowledgeBase(20L, document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));

            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_ID, 102L));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isEqualTo(102L);
        }

        @Test
        void testChunkIsTranslatedByItsPositionInTheDocument() {
            givenDocumentsOfKnowledgeBase(20L, document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));
            givenChunks(DEVELOPMENT_DOCUMENT_ID, 1002L, 1001L);
            givenChunks(PRODUCTION_DOCUMENT_ID, 2002L, 2001L);

            Parameters resolvedParameters = resolve(
                Map.of(
                    KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID, KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 1002L));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isEqualTo(PRODUCTION_DOCUMENT_ID);
            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID)).isEqualTo(2002L);
        }

        @Test
        void testChunkWithoutADocumentIsTranslated() {
            givenDocumentsOfKnowledgeBase(20L, document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));
            givenChunks(DEVELOPMENT_DOCUMENT_ID, 1001L);
            givenChunks(PRODUCTION_DOCUMENT_ID, 2001L);

            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 1001L));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID)).isNull();
            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID)).isEqualTo(2001L);
        }

        @Test
        void testChunkOfADocumentWithADifferentNumberOfChunksFails() {
            givenDocumentsOfKnowledgeBase(20L, document(PRODUCTION_DOCUMENT_ID, 20L, "guide.pdf"));
            givenChunks(DEVELOPMENT_DOCUMENT_ID, 1001L, 1002L);
            givenChunks(PRODUCTION_DOCUMENT_ID, 2001L);

            assertThatThrownBy(() -> resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 1001L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                    "Document 'guide.pdf' has a different number of chunks in this environment, so the chunk to " +
                        "update cannot be determined");
        }

        @Test
        void testChunkThatNoLongerExistsIsKept() {
            when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(1009L)))
                .thenReturn(List.of());

            Parameters resolvedParameters = resolve(Map.of(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, 1009L));

            assertThat(resolvedParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID)).isEqualTo(1009L);
        }

        @Test
        void testMultipleUpdateIgnoresTheDocument() {
            resolve(Map.of(IS_MULTIPLE, true, KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID));

            verifyNoInteractions(knowledgeBaseDocumentService, knowledgeBaseDocumentChunkService);
        }

        private KnowledgeBaseDocument document(long id, long knowledgeBaseId, String name) {
            KnowledgeBaseDocument knowledgeBaseDocument = new KnowledgeBaseDocument();

            knowledgeBaseDocument.setId(id);
            knowledgeBaseDocument.setKnowledgeBaseId(knowledgeBaseId);
            knowledgeBaseDocument.setName(name);

            return knowledgeBaseDocument;
        }

        private void givenChunks(long documentId, long... chunkIds) {
            List<KnowledgeBaseDocumentChunk> chunks = new ArrayList<>();

            for (long chunkId : chunkIds) {
                KnowledgeBaseDocumentChunk chunk = new KnowledgeBaseDocumentChunk();

                chunk.setId(chunkId);
                chunk.setKnowledgeBaseDocumentId(documentId);

                chunks.add(chunk);

                when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(chunkId)))
                    .thenReturn(List.of(chunk));
            }

            when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunksByDocumentId(documentId))
                .thenReturn(chunks);
        }

        private void givenDocument(long id, long knowledgeBaseId, String name) {
            KnowledgeBaseDocument document = document(id, knowledgeBaseId, name);

            when(knowledgeBaseDocumentService.fetchKnowledgeBaseDocument(id)).thenReturn(Optional.of(document));
            when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(id)).thenReturn(document);
        }

        private void givenDocumentsOfKnowledgeBase(long knowledgeBaseId, KnowledgeBaseDocument... documents) {
            when(knowledgeBaseDocumentService.getKnowledgeBaseDocuments(knowledgeBaseId))
                .thenReturn(List.of(documents));
        }

        private Parameters resolve(Map<String, Object> documentParameters) {
            Map<String, Object> parameters = new HashMap<>(documentParameters);

            parameters.put(KNOWLEDGE_BASE_NAME, "Docs");

            return knowledgeBaseResolver.resolveUpdateParameters(
                ParametersFactory.create(parameters), actionContext(PRODUCTION));
        }
    }

    private static ActionContextAware actionContext(@Nullable Integer environmentId) {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getEnvironmentId())
            .thenReturn(environmentId == null ? null : Long.valueOf(environmentId.longValue()));
        when(actionContext.getWorkflowId()).thenReturn(WORKFLOW_ID);

        return actionContext;
    }

    private void givenKnowledgeBase(long id, String name, int environment) {
        KnowledgeBase knowledgeBase = knowledgeBase(id, name, environment, WORKSPACE_ID);

        when(knowledgeBaseService.getKnowledgeBase(id)).thenReturn(knowledgeBase);
        when(knowledgeBaseService.fetchKnowledgeBase(WORKSPACE_ID, name, environment))
            .thenReturn(Optional.of(knowledgeBase));
    }

    private static KnowledgeBase knowledgeBase(long id, String name, int environment, long workspaceId) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        Environment[] environments = Environment.values();

        knowledgeBase.setId(id);
        knowledgeBase.setEnvironment(environments[environment]);
        knowledgeBase.setName(name);
        knowledgeBase.setWorkspaceId(workspaceId);

        return knowledgeBase;
    }

    private @Nullable Long resolveId(
        Map<String, Object> parameters, @Nullable Context context) {

        Parameters resolvedParameters = knowledgeBaseResolver.resolveParameters(
            ParametersFactory.create(parameters), context);

        return resolvedParameters.getLong(KNOWLEDGE_BASE_ID);
    }
}
