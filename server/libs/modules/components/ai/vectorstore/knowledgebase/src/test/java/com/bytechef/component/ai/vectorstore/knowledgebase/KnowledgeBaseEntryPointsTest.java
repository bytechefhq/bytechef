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

package com.bytechef.component.ai.vectorstore.knowledgebase;

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.IS_MULTIPLE;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID;
import static com.bytechef.platform.knowledgebase.constant.KnowledgeBaseConstants.METADATA_KNOWLEDGE_BASE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.VectorStoreFunction;
import com.bytechef.platform.component.definition.ai.vectorstore.DocumentReaderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentChunkFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentFacade;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentLoaderImpl;
import com.bytechef.platform.knowledgebase.file.storage.KnowledgeBaseFileStorage;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentChunkService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentTagService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseWorkspaceResolver;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class KnowledgeBaseEntryPointsTest {

    private static final long DEVELOPMENT_CHUNK_ID = 100L;
    private static final long DEVELOPMENT_DOCUMENT_ID = 11L;
    private static final long DEVELOPMENT_KNOWLEDGE_BASE_ID = 10L;
    private static final long PRODUCTION_CHUNK_ID = 200L;
    private static final long PRODUCTION_DOCUMENT_ID = 21L;
    private static final long PRODUCTION_KNOWLEDGE_BASE_ID = 20L;
    private static final String WORKFLOW_ID = "workflow-1";
    private static final long WORKSPACE_ID = 7L;

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final KnowledgeBaseDocumentChunkService knowledgeBaseDocumentChunkService =
        mock(KnowledgeBaseDocumentChunkService.class);
    private final KnowledgeBaseDocumentFacade knowledgeBaseDocumentFacade = mock(KnowledgeBaseDocumentFacade.class);
    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService = mock(KnowledgeBaseDocumentService.class);
    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
    private final KnowledgeBaseWorkspaceResolver knowledgeBaseWorkspaceResolver =
        mock(KnowledgeBaseWorkspaceResolver.class);
    private final VectorStore vectorStore = mock(VectorStore.class);

    private final ComponentDefinition componentDefinition = new KnowledgeBaseComponentHandler(
        clusterElementDefinitionService, mock(KnowledgeBaseDocumentChunkFacade.class),
        knowledgeBaseDocumentChunkService,
        new KnowledgeBaseDocumentLoaderImpl(
            knowledgeBaseDocumentChunkService, knowledgeBaseDocumentFacade, knowledgeBaseDocumentService,
            mock(KnowledgeBaseFileStorage.class), knowledgeBaseService, vectorStore),
        knowledgeBaseDocumentService, mock(KnowledgeBaseDocumentTagService.class), knowledgeBaseService,
        knowledgeBaseWorkspaceResolver, vectorStore).getDefinition();

    @BeforeEach
    void beforeEach() {
        when(knowledgeBaseWorkspaceResolver.resolveByWorkflowId(WORKFLOW_ID)).thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(knowledgeBaseService.fetchKnowledgeBase(anyLong(), anyString(), anyInt())).thenReturn(Optional.empty());
        when(knowledgeBaseDocumentFacade.saveKnowledgeBaseDocument(any())).thenAnswer(invocation -> {
            KnowledgeBaseDocument knowledgeBaseDocument = invocation.getArgument(0);

            if (knowledgeBaseDocument.getId() == null) {
                knowledgeBaseDocument.setId(30L);
            }

            return knowledgeBaseDocument;
        });
        when(knowledgeBaseDocumentChunkService.saveKnowledgeBaseDocumentChunk(any())).thenAnswer(invocation -> {
            KnowledgeBaseDocumentChunk knowledgeBaseDocumentChunk = invocation.getArgument(0);

            if (knowledgeBaseDocumentChunk.getId() == null) {
                knowledgeBaseDocumentChunk.setId(300L);
            }

            return knowledgeBaseDocumentChunk;
        });

        mockKnowledgeBase(
            DEVELOPMENT_KNOWLEDGE_BASE_ID, Environment.DEVELOPMENT, DEVELOPMENT_DOCUMENT_ID, DEVELOPMENT_CHUNK_ID);
        mockKnowledgeBase(
            PRODUCTION_KNOWLEDGE_BASE_ID, Environment.PRODUCTION, PRODUCTION_DOCUMENT_ID, PRODUCTION_CHUNK_ID);
    }

    @Test
    void testDeleteActionDeletesFromTheKnowledgeBaseOfTheRun() throws Exception {
        perform("delete", Map.of("metadataFilter", List.of(Map.of("team", "support"))), Map.of());

        ArgumentCaptor<Filter.Expression> expressionCaptor = ArgumentCaptor.forClass(Filter.Expression.class);

        verify(vectorStore).delete(expressionCaptor.capture());

        assertProductionFilter(expressionCaptor.getValue());
    }

    @Test
    void testLoadActionLoadsIntoTheKnowledgeBaseOfTheRun() throws Exception {
        DocumentReaderFunction documentReaderFunction = (inputParameters, connectionParameters, context) -> () -> List
            .of(new Document("hello"));

        when(clusterElementDefinitionService.getClusterElement("reader", 1, "read"))
            .thenReturn(documentReaderFunction);

        perform(
            "load", Map.of(),
            Map.of(
                "clusterElements",
                Map.of(
                    "documentReader",
                    Map.of("name", "reader_1", "type", "reader/v1/read", "parameters", Map.of()))));

        assertAddedToProduction(300L);
    }

    @Test
    void testSearchActionSearchesTheKnowledgeBaseOfTheRun() throws Exception {
        perform("search", Map.of("query", "refunds"), Map.of());

        assertSearchedProduction();
    }

    @Test
    void testUpdateActionUpdatesTheSameDocumentAndChunkInTheKnowledgeBaseOfTheRun() throws Exception {
        perform("update", getUpdateParameters(), Map.of());

        assertUpdatedProduction();
    }

    @Test
    void testLoadToolLoadsIntoTheKnowledgeBaseOfTheRun() throws Exception {
        callTool("load", Map.of("content", "hello"));

        assertAddedToProduction(300L);
    }

    @Test
    void testSearchToolSearchesTheKnowledgeBaseOfTheRun() throws Exception {
        callTool("search", Map.of("query", "refunds"));

        assertSearchedProduction();
    }

    @Test
    void testUpdateToolUpdatesTheSameDocumentAndChunkInTheKnowledgeBaseOfTheRun() throws Exception {
        callTool("update", getUpdateParameters());

        assertUpdatedProduction();
    }

    @Test
    void testVectorStoreElementReadsTheKnowledgeBaseOfTheRun() throws Exception {
        VectorStoreFunction vectorStoreFunction = (VectorStoreFunction) getClusterElement("vectorStore");

        VectorStore knowledgeBaseVectorStore = vectorStoreFunction.apply(
            getParameters(Map.of()), ParametersFactory.create(Map.of()), ParametersFactory.create(Map.of()), Map.of(),
            mockActionContext());

        knowledgeBaseVectorStore.similaritySearch("refunds");

        assertSearchedProduction();
    }

    private void assertAddedToProduction(long chunkId) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Document>> documentsCaptor = ArgumentCaptor.forClass(List.class);

        verify(vectorStore).add(documentsCaptor.capture());

        List<Document> documents = documentsCaptor.getValue();

        Document document = documents.getFirst();

        assertThat(document.getMetadata())
            .containsEntry(METADATA_KNOWLEDGE_BASE_ID, PRODUCTION_KNOWLEDGE_BASE_ID)
            .containsEntry(METADATA_KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID, chunkId);
    }

    private static void assertProductionFilter(Filter.Expression expression) {
        assertThat(expression.toString())
            .contains("Key[key=" + METADATA_KNOWLEDGE_BASE_ID + "], right=Value[value=" + PRODUCTION_KNOWLEDGE_BASE_ID);
    }

    private void assertSearchedProduction() {
        ArgumentCaptor<SearchRequest> searchRequestCaptor = ArgumentCaptor.forClass(SearchRequest.class);

        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());

        SearchRequest searchRequest = searchRequestCaptor.getValue();

        assertProductionFilter(searchRequest.getFilterExpression());
    }

    private void assertUpdatedProduction() {
        ArgumentCaptor<KnowledgeBaseDocument> documentCaptor = ArgumentCaptor.forClass(KnowledgeBaseDocument.class);

        verify(knowledgeBaseDocumentFacade).saveKnowledgeBaseDocument(documentCaptor.capture());

        KnowledgeBaseDocument knowledgeBaseDocument = documentCaptor.getValue();

        assertThat(knowledgeBaseDocument.getId()).isEqualTo(PRODUCTION_DOCUMENT_ID);

        assertAddedToProduction(PRODUCTION_CHUNK_ID);
    }

    private void callTool(String name, Map<String, Object> parameters) throws Exception {
        MultipleConnectionsToolFunction toolFunction = (MultipleConnectionsToolFunction) getClusterElement(name);

        ClusterElementContextAware context = mock(
            ClusterElementContextAware.class, withSettings().extraInterfaces(ClusterElementContext.class));

        ActionContext actionContext = mockActionContext();

        when(context.getEnvironmentId()).thenReturn(Long.valueOf(Environment.PRODUCTION.ordinal()));
        when(context.toActionContext(anyString(), anyInt(), anyString(), any())).thenReturn(actionContext);

        toolFunction.apply(
            getParameters(parameters), ParametersFactory.create(Map.of()), ParametersFactory.create(Map.of()),
            Map.of(), (ClusterElementContext) context);
    }

    private Object getClusterElement(String name) {
        ClusterElementDefinition<?> clusterElementDefinition = componentDefinition.getClusterElements()
            .stream()
            .filter(definition -> name.equals(definition.getName()))
            .findFirst()
            .orElseThrow();

        return clusterElementDefinition.getElement();
    }

    private static Parameters getParameters(Map<String, Object> parameters) {
        Map<String, Object> allParameters = new HashMap<>(parameters);

        allParameters.put(KNOWLEDGE_BASE_NAME, "Docs");
        allParameters.put(KNOWLEDGE_BASE_ID, DEVELOPMENT_KNOWLEDGE_BASE_ID);

        return ParametersFactory.create(allParameters);
    }

    private static Map<String, Object> getUpdateParameters() {
        return Map.of(
            IS_MULTIPLE, false, KNOWLEDGE_BASE_DOCUMENT_ID, DEVELOPMENT_DOCUMENT_ID, KNOWLEDGE_BASE_DOCUMENT_CHUNK_ID,
            DEVELOPMENT_CHUNK_ID, "content", "hello");
    }

    private static ActionContext mockActionContext() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getEnvironmentId()).thenReturn(Long.valueOf(Environment.PRODUCTION.ordinal()));
        when(actionContext.getWorkflowId()).thenReturn(WORKFLOW_ID);

        return actionContext;
    }

    private void mockKnowledgeBase(long knowledgeBaseId, Environment environment, long documentId, long chunkId) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setId(knowledgeBaseId);
        knowledgeBase.setEnvironment(environment);
        knowledgeBase.setName("Docs");
        knowledgeBase.setWorkspaceId(WORKSPACE_ID);

        when(knowledgeBaseService.getKnowledgeBase(knowledgeBaseId)).thenReturn(knowledgeBase);
        when(knowledgeBaseService.fetchKnowledgeBase(WORKSPACE_ID, "Docs", environment.ordinal()))
            .thenReturn(Optional.of(knowledgeBase));

        KnowledgeBaseDocument document = new KnowledgeBaseDocument();

        document.setId(documentId);
        document.setKnowledgeBaseId(knowledgeBaseId);
        document.setName("guide.md");

        when(knowledgeBaseDocumentService.fetchKnowledgeBaseDocument(documentId)).thenReturn(Optional.of(document));
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocument(documentId)).thenReturn(document);
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocuments(knowledgeBaseId)).thenReturn(List.of(document));

        KnowledgeBaseDocumentChunk chunk = new KnowledgeBaseDocumentChunk();

        chunk.setId(chunkId);
        chunk.setKnowledgeBaseDocumentId(documentId);

        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunks(List.of(chunkId)))
            .thenReturn(List.of(chunk));
        when(knowledgeBaseDocumentChunkService.getKnowledgeBaseDocumentChunksByDocumentId(documentId))
            .thenReturn(List.of(chunk));
    }

    private void perform(String name, Map<String, Object> parameters, Map<String, Object> extensions)
        throws Exception {

        ActionDefinition actionDefinition = componentDefinition.getActions()
            .stream()
            .filter(definition -> name.equals(definition.getName()))
            .findFirst()
            .orElseThrow();

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        performFunction.apply(
            getParameters(parameters), Map.of(), ParametersFactory.create(extensions), mockActionContext());
    }
}
