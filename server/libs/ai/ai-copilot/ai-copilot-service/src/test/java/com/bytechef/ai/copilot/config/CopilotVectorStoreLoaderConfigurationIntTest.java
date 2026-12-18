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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.copilot.domain.CopilotVectorStore;
import com.bytechef.ai.copilot.repository.CopilotVectorStoreRepository;
import com.bytechef.ai.copilot.service.CopilotVectorStoreService;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class CopilotVectorStoreLoaderConfigurationIntTest {

    private static final int DIMENSIONS = 3;
    private static final int NODES = 4;

    @Container
    private static final PostgreSQLContainer<?> PGVECTOR_CONTAINER = new PostgreSQLContainer<>(
        DockerImageName.parse("pgvector/pgvector:pg16")
            .asCompatibleSubstituteFor("postgres"));

    private static final List<HikariDataSource> NODE_DATA_SOURCES = new ArrayList<>();

    private static JdbcTemplate jdbcTemplate;

    @AfterAll
    static void afterAll() {
        NODE_DATA_SOURCES.forEach(HikariDataSource::close);
    }

    @BeforeAll
    static void beforeAll() {
        jdbcTemplate = createJdbcTemplate();

        PgVectorStore pgVectorStore = createPgVectorStore(jdbcTemplate, true);

        pgVectorStore.afterPropertiesSet();
    }

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.execute("TRUNCATE TABLE public.copilot_vector_store");
    }

    @Test
    void testNodesStartingTogetherIndexTheDocsOnce() {
        CopilotVectorStoreLoaderConfiguration loaderConfiguration = createLoaderConfiguration();

        loaderConfiguration.indexDocs();

        long chunkCount = countChunks();

        assertThat(chunkCount).isPositive();

        jdbcTemplate.execute("TRUNCATE TABLE public.copilot_vector_store");

        CyclicBarrier cyclicBarrier = new CyclicBarrier(NODES);
        List<CompletableFuture<Void>> startups = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(NODES)) {
            for (int node = 0; node < NODES; node++) {
                CopilotVectorStoreLoaderConfiguration nodeLoaderConfiguration = createLoaderConfiguration();

                startups.add(CompletableFuture.runAsync(() -> {
                    await(cyclicBarrier);

                    nodeLoaderConfiguration.indexDocs();
                }, executorService));
            }

            startups.forEach(CompletableFuture::join);
        }

        assertThat(countChunks()).isEqualTo(chunkCount);
    }

    @Test
    void testApplicationStartedEventIndexesTheDocsOffTheStartingThread() throws InterruptedException {
        CountDownLatch permitLatch = new CountDownLatch(1);
        CountDownLatch indexedLatch = new CountDownLatch(1);

        Executor workerExecutor = task -> {
            try {
                permitLatch.await();
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();

                return;
            }

            task.run();

            indexedLatch.countDown();
        };

        CopilotVectorStoreLoaderConfiguration loaderConfiguration = createLoaderConfiguration(
            new StaticListableBeanFactory(Map.of("workerExecutor", workerExecutor)).getBeanProvider(Executor.class));

        loaderConfiguration.onApplicationStartedEvent();

        assertThat(countChunks()).isZero();

        permitLatch.countDown();

        assertThat(indexedLatch.await(60, TimeUnit.SECONDS)).isTrue();
        assertThat(countChunks()).isPositive();
    }

    @Test
    void testTheLockIsReleasedAfterTheDocsAreIndexed() {
        CopilotVectorStoreLoaderConfiguration loaderConfiguration = createLoaderConfiguration();

        loaderConfiguration.indexDocs();

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory'", Long.class))
            .isZero();
    }

    private static void await(CyclicBarrier cyclicBarrier) {
        try {
            cyclicBarrier.await();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static long countChunks() {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM public.copilot_vector_store", Long.class);

        return count == null ? 0 : count;
    }

    private static JdbcTemplate createJdbcTemplate() {
        HikariDataSource hikariDataSource = new HikariDataSource();

        hikariDataSource.setJdbcUrl(PGVECTOR_CONTAINER.getJdbcUrl());
        hikariDataSource.setUsername(PGVECTOR_CONTAINER.getUsername());
        hikariDataSource.setPassword(PGVECTOR_CONTAINER.getPassword());
        hikariDataSource.setMaximumPoolSize(3);

        NODE_DATA_SOURCES.add(hikariDataSource);

        return new JdbcTemplate(hikariDataSource);
    }

    private static CopilotVectorStoreLoaderConfiguration createLoaderConfiguration() {
        return createLoaderConfiguration(new StaticListableBeanFactory().getBeanProvider(Executor.class));
    }

    private static CopilotVectorStoreLoaderConfiguration createLoaderConfiguration(
        ObjectProvider<Executor> workerExecutorProvider) {

        JdbcTemplate nodeJdbcTemplate = createJdbcTemplate();

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("copilotDocsLoaderVectorStore", createPgVectorStore(nodeJdbcTemplate, false)));

        return new CopilotVectorStoreLoaderConfiguration(
            new JdbcCopilotVectorStoreService(nodeJdbcTemplate), beanFactory.getBeanProvider(VectorStore.class),
            nodeJdbcTemplate, workerExecutorProvider);
    }

    private static PgVectorStore createPgVectorStore(JdbcTemplate jdbcTemplate, boolean initializeSchema) {
        return PgVectorStore.builder(jdbcTemplate, new FixedEmbeddingModel())
            .dimensions(DIMENSIONS)
            .initializeSchema(initializeSchema)
            .vectorTableName("copilot_vector_store")
            .build();
    }

    private static class FixedEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest embeddingRequest) {
            List<String> instructions = embeddingRequest.getInstructions();
            List<Embedding> embeddings = new ArrayList<>();

            for (int i = 0; i < instructions.size(); i++) {
                embeddings.add(new Embedding(new float[] {
                    1, 0, 0
                }, i));
            }

            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return new float[] {
                1, 0, 0
            };
        }

        @Override
        public int dimensions() {
            return DIMENSIONS;
        }
    }

    private static class JdbcCopilotVectorStoreService extends CopilotVectorStoreService {

        private final JdbcTemplate jdbcTemplate;

        JdbcCopilotVectorStoreService(JdbcTemplate jdbcTemplate) {
            super(mock(CopilotVectorStoreRepository.class));

            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public long count() {
            return countChunks();
        }

        @Override
        public List<CopilotVectorStore> findAll() {
            return jdbcTemplate.query(
                "SELECT metadata ->> 'name' AS name, (metadata ->> 'hash')::int AS hash FROM public.copilot_vector_store",
                (resultSet, rowNumber) -> new CopilotVectorStore(
                    UUID.randomUUID(), "",
                    Map.of("category", "docs", "name", resultSet.getString("name"), "hash", resultSet.getInt("hash")),
                    List.of()));
        }
    }
}
