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
import com.bytechef.config.ApplicationProperties;
import com.bytechef.pgvector.util.PgVectorSchemaUtils;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.observation.VectorStoreObservationConvention;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@Configuration
@EnableJdbcRepositories(
    basePackages = "com.bytechef.ai.copilot.repository",
    jdbcAggregateOperationsRef = "pgVectorJdbcAggregateTemplate",
    transactionManagerRef = "pgVectorTransactionManager")
@EnableConfigurationProperties(PgVectorStoreProperties.class)
@ConditionalOnCopilot
@ConditionalOnProperty(prefix = "bytechef.ai.vectorstore", name = "provider", havingValue = "pgvector")
@ConditionalOnProperty(prefix = "bytechef.ai.vectorstore.pgvector", name = "url")
public class CopilotPgVectorConfiguration {

    @Bean
    public VectorStore copilotPgVectorStore(
        @Qualifier("pgVectorJdbcTemplate") JdbcTemplate pgVectorJdbcTemplate,
        @Qualifier("copilotQueryEmbeddingModel") EmbeddingModel embeddingModel, PgVectorStoreProperties properties,
        ObjectProvider<ObservationRegistry> observationRegistry,
        ObjectProvider<VectorStoreObservationConvention> customObservationConvention,
        BatchingStrategy batchingStrategy) {

        PgVectorSchemaUtils.initializeSchema(
            () -> buildVectorStore(
                pgVectorJdbcTemplate, embeddingModel, properties, observationRegistry, customObservationConvention,
                batchingStrategy, true)
                    .afterPropertiesSet());

        return buildVectorStore(
            pgVectorJdbcTemplate, embeddingModel, properties, observationRegistry, customObservationConvention,
            batchingStrategy, false);
    }

    @Bean
    @ConditionalOnProperty(prefix = "bytechef.ai.copilot.embedding", name = "provider")
    public VectorStore copilotDocsLoaderVectorStore(
        @Qualifier("pgVectorJdbcTemplate") JdbcTemplate pgVectorJdbcTemplate,
        @Qualifier("copilotEmbeddingModel") EmbeddingModel copilotEmbeddingModel, PgVectorStoreProperties properties,
        ObjectProvider<ObservationRegistry> observationRegistry,
        ObjectProvider<VectorStoreObservationConvention> customObservationConvention,
        BatchingStrategy batchingStrategy) {

        PgVectorSchemaUtils.initializeSchema(
            () -> buildVectorStore(
                pgVectorJdbcTemplate, copilotEmbeddingModel, properties, observationRegistry,
                customObservationConvention, batchingStrategy, true)
                    .afterPropertiesSet());

        return buildVectorStore(
            pgVectorJdbcTemplate, copilotEmbeddingModel, properties, observationRegistry, customObservationConvention,
            batchingStrategy, false);
    }

    private static PgVectorStore buildVectorStore(
        JdbcTemplate pgVectorJdbcTemplate, EmbeddingModel embeddingModel, PgVectorStoreProperties properties,
        ObjectProvider<ObservationRegistry> observationRegistry,
        ObjectProvider<VectorStoreObservationConvention> customObservationConvention,
        BatchingStrategy batchingStrategy, boolean initializeSchema) {

        return PgVectorStore.builder(pgVectorJdbcTemplate, embeddingModel)
            .schemaName(properties.getSchemaName())
            .idType(properties.getIdType())
            .vectorTableName("copilot_" + properties.getTableName())
            .vectorTableValidationsEnabled(properties.isSchemaValidation())
            .dimensions(properties.getDimensions())
            .distanceType(properties.getDistanceType())
            .removeExistingVectorStoreTable(properties.isRemoveExistingVectorStoreTable())
            .indexType(properties.getIndexType())
            .initializeSchema(initializeSchema)
            .observationRegistry(observationRegistry.getIfUnique(() -> ObservationRegistry.NOOP))
            .customObservationConvention(customObservationConvention.getIfAvailable(() -> null))
            .batchingStrategy(batchingStrategy)
            .maxDocumentBatchSize(properties.getMaxDocumentBatchSize())
            .build();
    }

    @Bean(defaultCandidate = false)
    @ConditionalOnProperty(prefix = "bytechef.ai.copilot.embedding", name = "provider")
    public EmbeddingModel copilotEmbeddingModel(ApplicationProperties applicationProperties) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot.Embedding embedding = ai.getCopilot()
            .getEmbedding();

        if (embedding.getProvider() == ApplicationProperties.Ai.Copilot.Embedding.Provider.OLLAMA) {
            ApplicationProperties.Ai.Provider.Ollama ollama = ai.getProvider()
                .getOllama();

            return ollamaEmbeddingModel(ai, ollama.getApiKey(), ollama.getUrl());
        }

        String apiKey = embedding.getApiKey();

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                "Copilot embedding provider is set to OPENAI but 'bytechef.ai.copilot.embedding.api-key' " +
                    "is not configured");
        }

        return openAiEmbeddingModel(apiKey, openAiEmbeddingModelName(ai));
    }

    @Bean(defaultCandidate = false)
    public EmbeddingProviderStatusProvider copilotEmbeddingProviderStatusProvider(
        ApplicationProperties applicationProperties, AiProviderFacade aiProviderFacade) {

        Provider provider = queryEmbeddingProvider(applicationProperties.getAi());

        return environment -> {
            Optional<CopilotQueryEmbeddingModel.Credentials> credentials = CopilotQueryEmbeddingModel.fetchCredentials(
                aiProviderFacade, provider, environment);

            return credentials.isPresent();
        };
    }

    @Bean(defaultCandidate = false)
    public EmbeddingModel copilotQueryEmbeddingModel(
        ApplicationProperties applicationProperties, AiProviderFacade aiProviderFacade,
        PgVectorStoreProperties properties,
        ObjectProvider<WorkspaceGuardrailsProvider> workspaceGuardrailsProviderProvider) {

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        Provider provider = queryEmbeddingProvider(ai);
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = workspaceGuardrailsProviderProvider
            .orderedStream()
            .toList();

        if (provider == Provider.OLLAMA) {
            return new CopilotQueryEmbeddingModel(
                aiProviderFacade, provider,
                credentials -> ollamaEmbeddingModel(ai, credentials.apiKey(), credentials.url()),
                properties.getDimensions(), workspaceGuardrailsProviders);
        }

        String model = openAiEmbeddingModelName(ai);

        return new CopilotQueryEmbeddingModel(
            aiProviderFacade, provider, credentials -> openAiEmbeddingModel(credentials.apiKey(), model),
            properties.getDimensions(), workspaceGuardrailsProviders);
    }

    private static Provider queryEmbeddingProvider(ApplicationProperties.Ai ai) {
        ApplicationProperties.Ai.Copilot.Embedding embedding = ai.getCopilot()
            .getEmbedding();

        return embedding.getProvider() == ApplicationProperties.Ai.Copilot.Embedding.Provider.OLLAMA
            ? Provider.OLLAMA : Provider.OPEN_AI;
    }

    private static EmbeddingModel ollamaEmbeddingModel(
        ApplicationProperties.Ai ai, @Nullable String apiKey, @Nullable String url) {

        String model = ai.getProvider()
            .getEmbedding()
            .getOllama()
            .getOptions()
            .getModel();

        OllamaApi.Builder ollamaApiBuilder = OllamaApi.builder();

        if (url != null && !url.isBlank()) {
            ollamaApiBuilder.baseUrl(url);
        }

        if (apiKey != null && !apiKey.isBlank()) {
            ollamaApiBuilder.restClientBuilder(
                RestClient.builder()
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey));
        }

        return OllamaEmbeddingModel.builder()
            .ollamaApi(ollamaApiBuilder.build())
            .options(
                OllamaEmbeddingOptions.builder()
                    .model(model)
                    .build())
            .build();
    }

    private static EmbeddingModel openAiEmbeddingModel(String apiKey, String model) {
        return new OpenAiEmbeddingModel(
            OpenAIOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(60))
                .build(),
            MetadataMode.ALL,
            OpenAiEmbeddingOptions.builder()
                .model(model)
                .build());
    }

    private static String openAiEmbeddingModelName(ApplicationProperties.Ai ai) {
        return ai.getProvider()
            .getEmbedding()
            .getOpenAi()
            .getOptions()
            .getModel();
    }
}
