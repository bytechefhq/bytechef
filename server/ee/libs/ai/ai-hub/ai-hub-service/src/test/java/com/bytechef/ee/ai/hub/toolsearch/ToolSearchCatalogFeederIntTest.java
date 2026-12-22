/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.advisor.PinnedToolSearchToolCallingAdvisor;
import com.bytechef.ee.ai.hub.config.AiHubPgVectorConfiguration;
import com.bytechef.ee.ai.hub.config.ToolSearchAdvisorConfiguration;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubDisabledToolPolicy;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.toolsearch.ToolReference;
import org.springframework.ai.tool.toolsearch.ToolSearchRequest;
import org.springframework.ai.tool.toolsearch.index.vectorstore.VectorToolIndex;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
@Testcontainers
class ToolSearchCatalogFeederIntTest {

    private static final String[] KEYWORDS = {
        "component", "task", "dispatcher", "project"
    };

    @Container
    private static final PostgreSQLContainer<?> PGVECTOR_CONTAINER = new PostgreSQLContainer<>(
        DockerImageName.parse("pgvector/pgvector:pg16")
            .asCompatibleSubstituteFor("postgres"));

    private static JdbcTemplate jdbcTemplate;
    private static PgVectorStoreProperties properties;
    private static PgVectorStore pgVectorStore;

    @BeforeAll
    static void beforeAll() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            PGVECTOR_CONTAINER.getJdbcUrl(), PGVECTOR_CONTAINER.getUsername(), PGVECTOR_CONTAINER.getPassword());

        jdbcTemplate = new JdbcTemplate(dataSource);
        properties = new PgVectorStoreProperties();

        properties.setDimensions(KEYWORDS.length);

        AiHubPgVectorConfiguration.buildToolSearchVectorStore(
            jdbcTemplate, new KeywordEmbeddingModel(), properties, provider(ObservationRegistry.NOOP),
            provider(null), singleBatch(), true)
            .afterPropertiesSet();

        pgVectorStore = AiHubPgVectorConfiguration.buildToolSearchVectorStore(
            jdbcTemplate, new KeywordEmbeddingModel(), properties, provider(ObservationRegistry.NOOP),
            provider(null), singleBatch(), false);
    }

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.execute("DELETE FROM " + qualifiedVectorTableName());
        jdbcTemplate.execute("DROP TABLE IF EXISTS public." + ToolSearchCatalogFeeder.META_TABLE_NAME);
    }

    @Test
    void testPopulateIndexesEveryToolOnce() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID,
            List.of(toolCallback("listComponents", "List every component"), toolCallback("getTask", "Get a task")));

        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).isEqualTo(2);
    }

    @Test
    void testUnchangedCatalogIsNotReindexedAfterARestart() {
        List<ToolCallback> toolCallbacks = List.of(toolCallback("listComponents", "List every component"));

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        List<String> idsBefore = rowIds(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID);

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        assertThat(rowIds(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).isEqualTo(idsBefore);
    }

    @Test
    void testChangedCatalogReplacesTheRowsOfAnEarlierRun() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(toolCallback("listComponents", "List every component"), toolCallback("getTask", "Get a task")));

        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(toolCallback("listTaskDispatchers", "List every task dispatcher")));

        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID)).isEqualTo(1);
    }

    @Test
    void testPopulatingOneModeLeavesTheOtherModeAlone() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID,
            List.of(toolCallback("listComponents", "List every component")));
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(toolCallback("getTask", "Get a task")));

        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).isEqualTo(1);
        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID)).isEqualTo(1);
    }

    @Test
    void testSearchFindsTheModeCatalogToolsButNotTheOtherMode() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID,
            List.of(toolCallback("listComponents", "List every component")));
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(toolCallback("searchComponents", "Search for a component")));

        CatalogToolIndex catalogToolIndex = new CatalogToolIndex(
            pgVectorStore, Set.of(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID));

        List<String> toolNames = catalogToolIndex.search(
            new ToolSearchRequest("conversation-1", "component", 5, null))
            .toolReferences()
            .stream()
            .map(ToolReference::toolName)
            .toList();

        assertThat(toolNames).containsExactly("listComponents");
    }

    @Test
    void testSearchLeavesOutHiddenToolsEvenWhenTheyAreNamed() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(
                toolCallback("wrike_createProject", "Create a project in Wrike"),
                toolCallback("linear_createProject", "Create a project in Linear")));

        CatalogToolIndex catalogToolIndex = new CatalogToolIndex(
            pgVectorStore, Set.of(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID));

        CatalogToolIndex visibleToolIndex = catalogToolIndex.withoutTools(Set.of("wrike_createProject"));

        for (String query : List.of("project", "wrike_createProject project")) {
            List<String> toolNames = visibleToolIndex.search(
                new ToolSearchRequest("conversation-1", query, 1, null))
                .toolReferences()
                .stream()
                .map(ToolReference::toolName)
                .toList();

            assertThat(toolNames).as(query)
                .containsExactly("linear_createProject");
        }
    }

    @Test
    void testSearchingForAToolNameRanksThatToolFirst() {
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(
                toolCallback("wrike_createProject", "Create a project in Wrike"),
                toolCallback("linear_createProject", "Create a project in Linear"),
                toolCallback("createProjectDeployment", "Deploy a published version to an environment")));

        CatalogToolIndex catalogToolIndex = new CatalogToolIndex(
            pgVectorStore, Set.of(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID));

        List<String> toolNames = catalogToolIndex.search(
            new ToolSearchRequest("conversation-1", "createProjectDeployment", 1, null))
            .toolReferences()
            .stream()
            .map(ToolReference::toolName)
            .toList();

        assertThat(toolNames).containsExactly("createProjectDeployment");
    }

    @Test
    void testTheCatalogIsIndexedWithTheLoaderModelAndSearchedWithTheQueryModel() {
        RecordingEmbeddingModel loaderEmbeddingModel = new RecordingEmbeddingModel();
        RecordingEmbeddingModel queryEmbeddingModel = new RecordingEmbeddingModel();

        new ToolSearchCatalogFeeder(
            mock(ClusterElementDefinitionService.class),
            new VectorToolIndex(toolSearchVectorStore(loaderEmbeddingModel)),
            "OPENAI:text-embedding-3-small:4", jdbcTemplate, properties.getSchemaName(),
            AiHubPgVectorConfiguration.vectorTableName(properties))
                .populateGlobalTools(
                    ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID,
                    List.of(toolCallback("listComponents", "List every component")));

        CatalogToolIndex catalogToolIndex = new CatalogToolIndex(
            toolSearchVectorStore(queryEmbeddingModel), Set.of(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID));

        List<String> toolNames = catalogToolIndex.search(
            new ToolSearchRequest("conversation-1", "component", 5, null))
            .toolReferences()
            .stream()
            .map(ToolReference::toolName)
            .toList();

        assertThat(toolNames).containsExactly("listComponents");
        assertThat(loaderEmbeddingModel.texts()).isNotEmpty()
            .doesNotContain("component");
        assertThat(queryEmbeddingModel.texts()).containsExactly("component");
    }

    @Test
    void testChangedEmbeddingModelReindexesAnUnchangedCatalog() {
        List<ToolCallback> toolCallbacks = List.of(toolCallback("listComponents", "List every component"));

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        List<String> idsBefore = rowIds(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID);

        createFeeder("OLLAMA:nomic-embed-text:4").populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        assertThat(rowIds(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).hasSize(1)
            .doesNotContainAnyElementsOf(idsBefore);
    }

    @Test
    void testCatalogIsIndexedAgainAfterAnotherCatalogFailedToEmbed() {
        List<ToolCallback> toolCallbacks = List.of(
            toolCallback("listComponents", "List every component"), toolCallback("getTask", "Get a task"));

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        ToolSearchCatalogFeeder failingFeeder = createFeeder(
            new VectorToolIndex(toolSearchVectorStore(new FailingEmbeddingModel())));
        List<ToolCallback> otherToolCallbacks = List.of(toolCallback("listProjects", "List every project"));

        assertThatThrownBy(
            () -> failingFeeder.populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, otherToolCallbacks))
                .hasMessageContaining("Embedding provider is down");

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        assertThat(toolNames(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID))
            .containsExactly("getTask", "listComponents");
    }

    @Test
    void testCatalogIsIndexedAgainAfterAnotherCatalogFailedOnceItsRowsWereWritten() {
        List<ToolCallback> toolCallbacks = List.of(toolCallback("listComponents", "List every component"));

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        ToolSearchCatalogFeeder failingFeeder = createFeeder(new FailingAfterWriteVectorToolIndex());
        List<ToolCallback> otherToolCallbacks = List.of(toolCallback("listProjects", "List every project"));

        assertThatThrownBy(
            () -> failingFeeder.populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, otherToolCallbacks))
                .hasMessageContaining("Connection lost");

        createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

        assertThat(toolNames(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).containsExactly("listComponents");
    }

    @Test
    void testUnchangedCatalogWithMissingRowsIsIndexedAgain() {
        List<ToolCallback> toolCallbacks = List.of(
            toolCallback("listComponents", "List every component"), toolCallback("getTask", "Get a task"));

        for (String deletedRows : List.of("TRUE", "metadata->>'toolName' = 'getTask'")) {
            createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

            jdbcTemplate.execute("DELETE FROM " + qualifiedVectorTableName() + " WHERE " + deletedRows);

            createFeeder().populateGlobalTools(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID, toolCallbacks);

            assertThat(toolNames(ToolSearchCatalogFeeder.GLOBAL_ASK_SESSION_ID)).as(deletedRows)
                .containsExactly("getTask", "listComponents");
        }
    }

    @Test
    void testATurnWritesNoRowsForItsConversation() {
        ToolSearchToolCallingAdvisor advisor = ToolSearchAdvisorConfiguration.buildModeAdvisor(
            Mode.BUILD, pgVectorStore, ObservationRegistry.NOOP,
            new AiHubGlobalToolCatalog(
                ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
                List.of(toolCallback("listComponents", "List every component"))),
            null, securityContextRehydrator(), environment -> true, passThroughApprovalGate(),
            new AiHubDisabledToolPolicy(mock(AiHubDisabledToolService.class)));

        assertThat(advisor).isInstanceOf(PinnedToolSearchToolCallingAdvisor.class);

        ChatClientRequest chatClientRequest = ChatClientRequest.builder()
            .prompt(
                new Prompt(
                    List.of(new SystemMessage("system"), new UserMessage("hi")),
                    ToolCallingChatOptions.builder()
                        .toolCallbacks(
                            toolCallback("listProjects", "List every project"),
                            toolCallback("getWorkflow", "Get a workflow"))
                        .build()))
            .context(ChatMemory.CONVERSATION_ID, "conversation-1")
            .build();

        ((PinnedToolSearchToolCallingAdvisor) advisor).doInitializeLoop(
            chatClientRequest, mock(CallAdvisorChain.class));

        assertThat(rowCount("conversation-1")).isZero();
        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID)).isZero();
    }

    @Test
    void testDeletingAChatClearsTheRowsOfItsSession() {
        new VectorToolIndex(pgVectorStore).indexTools(
            "conversation-1",
            List.of(
                ToolReference.builder()
                    .toolName("getAction")
                    .summary("Get a component action")
                    .build()));
        new VectorToolIndex(pgVectorStore).indexTools(
            "conversation-2",
            List.of(
                ToolReference.builder()
                    .toolName("getAction")
                    .summary("Get a component action")
                    .build()));
        createFeeder().populateGlobalTools(
            ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
            List.of(toolCallback("listComponents", "List every component")));

        ToolSearchToolCallingAdvisor advisor = ToolSearchAdvisorConfiguration.buildModeAdvisor(
            Mode.BUILD, pgVectorStore, ObservationRegistry.NOOP,
            new AiHubGlobalToolCatalog(
                ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID,
                List.of(toolCallback("listComponents", "List every component"))),
            null, securityContextRehydrator(), environment -> true, passThroughApprovalGate(),
            new AiHubDisabledToolPolicy(mock(AiHubDisabledToolService.class)));

        new ToolSearchSessionEvictor(() -> List.of(advisor))
            .onChatDeleted(new AiHubChatDeletedEvent(1L, "conversation-1"));

        assertThat(rowCount("conversation-1")).isZero();
        assertThat(rowCount("conversation-2")).isEqualTo(1);
        assertThat(rowCount(ToolSearchCatalogFeeder.GLOBAL_BUILD_SESSION_ID)).isEqualTo(1);
    }

    private static ToolSearchCatalogFeeder createFeeder() {
        return createFeeder("OPENAI:text-embedding-3-small:4");
    }

    private static ToolSearchCatalogFeeder createFeeder(String embeddingModelIdentity) {
        return new ToolSearchCatalogFeeder(
            mock(ClusterElementDefinitionService.class), new VectorToolIndex(pgVectorStore), embeddingModelIdentity,
            jdbcTemplate, properties.getSchemaName(),
            AiHubPgVectorConfiguration.vectorTableName(properties));
    }

    private static ToolSearchCatalogFeeder createFeeder(VectorToolIndex vectorToolIndex) {
        return new ToolSearchCatalogFeeder(
            mock(ClusterElementDefinitionService.class), vectorToolIndex, "OPENAI:text-embedding-3-small:4",
            jdbcTemplate, properties.getSchemaName(), AiHubPgVectorConfiguration.vectorTableName(properties));
    }

    private static PgVectorStore toolSearchVectorStore(EmbeddingModel embeddingModel) {
        return AiHubPgVectorConfiguration.buildToolSearchVectorStore(
            jdbcTemplate, embeddingModel, properties, provider(ObservationRegistry.NOOP), provider(null), singleBatch(),
            false);
    }

    private static String qualifiedVectorTableName() {
        return properties.getSchemaName() + "." + AiHubPgVectorConfiguration.vectorTableName(properties);
    }

    private static int rowCount(String sessionId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM " + qualifiedVectorTableName() + " WHERE metadata->>'sessionId' = ?", Integer.class,
            sessionId);

        return count == null ? 0 : count;
    }

    private static List<String> rowIds(String sessionId) {
        return jdbcTemplate.queryForList(
            "SELECT id FROM " + qualifiedVectorTableName() + " WHERE metadata->>'sessionId' = ? ORDER BY id",
            String.class, sessionId);
    }

    private static List<String> toolNames(String sessionId) {
        return jdbcTemplate.queryForList(
            "SELECT metadata->>'toolName' FROM " + qualifiedVectorTableName()
                + " WHERE metadata->>'sessionId' = ? ORDER BY 1",
            String.class, sessionId);
    }

    private static ToolCallback toolCallback(String name, String description) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition())
            .thenReturn(ToolDefinition.builder()
                .name(name)
                .description(description)
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build());

        return toolCallback;
    }

    private static BatchingStrategy singleBatch() {
        return documents -> List.of(documents);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable(any()))
            .thenAnswer(invocation -> value);
        when(objectProvider.getIfUnique(any()))
            .thenAnswer(invocation -> value);

        return objectProvider;
    }

    private static final class FailingAfterWriteVectorToolIndex extends VectorToolIndex {

        private FailingAfterWriteVectorToolIndex() {
            super(pgVectorStore);
        }

        @Override
        public void indexTools(String sessionId, List<ToolReference> toolReferences) {
            super.indexTools(sessionId, toolReferences);

            throw new IllegalStateException("Connection lost");
        }
    }

    private static final class FailingEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            throw new IllegalStateException("Embedding provider is down");
        }

        @Override
        public float[] embed(Document document) {
            throw new IllegalStateException("Embedding provider is down");
        }

        @Override
        public int dimensions() {
            return KEYWORDS.length;
        }
    }

    private static final class KeywordEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            List<String> instructions = request.getInstructions();

            for (int index = 0; index < instructions.size(); index++) {
                embeddings.add(new Embedding(embed(instructions.get(index)), index));
            }

            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(document.getText());
        }

        @Override
        public float[] embed(String text) {
            String lowerCaseText = text == null ? "" : text.toLowerCase(Locale.ROOT);
            float[] vector = new float[KEYWORDS.length];
            float sumOfSquares = 0;

            for (int index = 0; index < KEYWORDS.length; index++) {
                vector[index] = lowerCaseText.contains(KEYWORDS[index]) ? 1F : 0.01F;
                sumOfSquares += vector[index] * vector[index];
            }

            float norm = (float) Math.sqrt(sumOfSquares);

            for (int index = 0; index < vector.length; index++) {
                vector[index] = vector[index] / norm;
            }

            return vector;
        }

        @Override
        public int dimensions() {
            return KEYWORDS.length;
        }
    }

    private static final class RecordingEmbeddingModel implements EmbeddingModel {

        private final KeywordEmbeddingModel keywordEmbeddingModel = new KeywordEmbeddingModel();
        private final List<String> texts = new ArrayList<>();

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            texts.addAll(request.getInstructions());

            return keywordEmbeddingModel.call(request);
        }

        @Override
        public float[] embed(Document document) {
            texts.add(document.getText());

            return keywordEmbeddingModel.embed(document);
        }

        @Override
        public float[] embed(String text) {
            texts.add(text);

            return keywordEmbeddingModel.embed(text);
        }

        @Override
        public int dimensions() {
            return keywordEmbeddingModel.dimensions();
        }

        List<String> texts() {
            return List.copyOf(texts);
        }
    }

    @SuppressWarnings("unchecked")
    private static SecurityContextRehydrator securityContextRehydrator() {
        SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

        when(securityContextRehydrator.withUserSecurityContext(any(), any()))
            .thenAnswer(invocation -> invocation.getArgument(1, Supplier.class)
                .get());

        return securityContextRehydrator;
    }

    private static AiHubApprovalGate passThroughApprovalGate() {
        AiHubApprovalGate aiHubApprovalGate = mock(AiHubApprovalGate.class);

        when(aiHubApprovalGate.wrap(any())).thenAnswer(invocation -> invocation.getArgument(0));

        return aiHubApprovalGate;
    }
}
