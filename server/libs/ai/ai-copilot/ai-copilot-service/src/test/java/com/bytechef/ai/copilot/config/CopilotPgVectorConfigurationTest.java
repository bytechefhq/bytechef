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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Ai.Copilot.Embedding.Provider;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.configuration.ai.EmbeddingProviderStatusProvider;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreProperties;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class CopilotPgVectorConfigurationTest {

    private final List<String> authorizations = new CopyOnWriteArrayList<>();
    private final List<String> requestPaths = new CopyOnWriteArrayList<>();

    private HttpServer ollamaServer;
    private volatile String requestBody;

    @BeforeEach
    void beforeEach() throws IOException {
        ollamaServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);

        ollamaServer.createContext("/", exchange -> {
            try (InputStream inputStream = exchange.getRequestBody()) {
                requestBody = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            }

            requestPaths.add(exchange.getRequestURI()
                .getPath());

            String authorization = exchange.getRequestHeaders()
                .getFirst("Authorization");

            authorizations.add(authorization == null ? "" : authorization);

            byte[] body = "{\"model\":\"nomic-embed-text\",\"embeddings\":[[0.1,0.2,0.3]]}"
                .getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders()
                .add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);

            try (OutputStream outputStream = exchange.getResponseBody()) {
                outputStream.write(body);
            }
        });

        ollamaServer.start();
    }

    @AfterEach
    void afterEach() {
        ollamaServer.stop(0);
    }

    @Test
    void testOllamaDocsEmbeddingModelUsesConfiguredUrl() {
        ApplicationProperties applicationProperties = mockOllamaApplicationProperties();

        EmbeddingModel embeddingModel = new CopilotPgVectorConfiguration().copilotEmbeddingModel(applicationProperties);

        float[] embedding = embeddingModel.embed("ByteChef");

        assertThat(embedding).containsExactly(0.1f, 0.2f, 0.3f);
        assertThat(requestPaths).containsExactly("/api/embed");
        assertThat(authorizations).containsExactly("");
    }

    @Test
    void testOllamaDocsEmbeddingModelSendsConfiguredApiKeyAsBearerToken() {
        ApplicationProperties applicationProperties = mockOllamaApplicationProperties();

        when(applicationProperties.getAi()
            .getProvider()
            .getOllama()
            .getApiKey()).thenReturn("secret-token");

        EmbeddingModel embeddingModel = new CopilotPgVectorConfiguration().copilotEmbeddingModel(applicationProperties);

        embeddingModel.embed("ByteChef");

        assertThat(authorizations).containsExactly("Bearer secret-token");
    }

    @Test
    void testOllamaQueryEmbeddingModelUsesTheCredentialsOfTheAiProviders() {
        ApplicationProperties applicationProperties = mockOllamaApplicationProperties();

        ApplicationProperties.Ai.Provider.Ollama ollama = applicationProperties.getAi()
            .getProvider()
            .getOllama();

        String url = ollama.getUrl();

        AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);

        when(aiProviderFacade.getApiKey("ai.provider.ollama", Environment.DEVELOPMENT.ordinal()))
            .thenReturn("server-token", "user-token");
        when(aiProviderFacade.getUrl("ai.provider.ollama", Environment.DEVELOPMENT.ordinal())).thenReturn(url);

        EmbeddingModel embeddingModel = new CopilotPgVectorConfiguration().copilotQueryEmbeddingModel(
            applicationProperties, aiProviderFacade, new PgVectorStoreProperties(),
            new StaticListableBeanFactory().getBeanProvider(WorkspaceGuardrailsProvider.class));

        EnvironmentContext.set(Environment.DEVELOPMENT);

        try {
            embeddingModel.embed(new Document("ByteChef"));
            embeddingModel.embed(new Document("ByteChef"));
        } finally {
            EnvironmentContext.clear();
        }

        assertThat(requestPaths).containsExactly("/api/embed", "/api/embed");
        assertThat(authorizations).containsExactly("Bearer server-token", "Bearer user-token");
    }

    @Test
    void testQueryEmbeddingModelHidesTheTextWithTheRegisteredProvider() {
        ApplicationProperties applicationProperties = mockOllamaApplicationProperties();

        ApplicationProperties.Ai.Provider.Ollama ollama = applicationProperties.getAi()
            .getProvider()
            .getOllama();

        String url = ollama.getUrl();

        AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);

        when(aiProviderFacade.getApiKey("ai.provider.ollama", Environment.DEVELOPMENT.ordinal()))
            .thenReturn("server-token");
        when(aiProviderFacade.getUrl("ai.provider.ollama", Environment.DEVELOPMENT.ordinal())).thenReturn(url);

        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrails.redactForMemory(any())).thenReturn(List.of(new UserMessage("Mail [EMAIL]")));
        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenReturn(Optional.of(workspaceGuardrails));

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("workspaceGuardrailsProvider", workspaceGuardrailsProvider));

        EmbeddingModel embeddingModel = new CopilotPgVectorConfiguration().copilotQueryEmbeddingModel(
            applicationProperties, aiProviderFacade, new PgVectorStoreProperties(),
            beanFactory.getBeanProvider(WorkspaceGuardrailsProvider.class));

        EnvironmentContext.set(Environment.DEVELOPMENT);

        try {
            embeddingModel.embed("Mail jane.doe@example.com");
        } finally {
            EnvironmentContext.clear();
        }

        assertThat(requestBody).contains("Mail [EMAIL]")
            .doesNotContain("jane.doe@example.com");
    }

    @Test
    void testOpenAiQueryEmbeddingModelTakesTheKeyFromTheAiProviders() {
        ApplicationProperties applicationProperties = mock(ApplicationProperties.class, RETURNS_DEEP_STUBS);

        when(applicationProperties.getAi()
            .getCopilot()
            .getEmbedding()
            .getProvider()).thenReturn(Provider.OPENAI);

        EmbeddingModel embeddingModel = new CopilotPgVectorConfiguration().copilotQueryEmbeddingModel(
            applicationProperties, mock(AiProviderFacade.class), new PgVectorStoreProperties(),
            new StaticListableBeanFactory().getBeanProvider(WorkspaceGuardrailsProvider.class));

        assertThat(embeddingModel).isInstanceOf(CopilotQueryEmbeddingModel.class);
    }

    @Test
    void testSearchIsActiveWhenTheIndexingProviderHasItsCredentials() {
        AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);

        when(aiProviderFacade.getApiKey("ai.provider.openAi", 0)).thenReturn("server-or-user-key");

        EmbeddingProviderStatusProvider ollamaStatusProvider = new CopilotPgVectorConfiguration()
            .copilotEmbeddingProviderStatusProvider(mockOllamaApplicationProperties(), aiProviderFacade);

        ApplicationProperties openAiApplicationProperties = mock(ApplicationProperties.class, RETURNS_DEEP_STUBS);

        when(openAiApplicationProperties.getAi()
            .getCopilot()
            .getEmbedding()
            .getProvider()).thenReturn(Provider.OPENAI);

        EmbeddingProviderStatusProvider openAiStatusProvider = new CopilotPgVectorConfiguration()
            .copilotEmbeddingProviderStatusProvider(openAiApplicationProperties, aiProviderFacade);

        assertThat(ollamaStatusProvider.isEmbeddingActive(0)).isTrue();
        assertThat(ollamaStatusProvider.isEmbeddingActive(1)).isTrue();
        assertThat(openAiStatusProvider.isEmbeddingActive(0)).isTrue();
        assertThat(openAiStatusProvider.isEmbeddingActive(1)).isFalse();
    }

    private ApplicationProperties mockOllamaApplicationProperties() {
        ApplicationProperties applicationProperties = mock(ApplicationProperties.class, RETURNS_DEEP_STUBS);

        when(applicationProperties.getAi()
            .getCopilot()
            .getEmbedding()
            .getProvider()).thenReturn(Provider.OLLAMA);
        when(applicationProperties.getAi()
            .getProvider()
            .getEmbedding()
            .getOllama()
            .getOptions()
            .getModel()).thenReturn("nomic-embed-text");
        when(applicationProperties.getAi()
            .getProvider()
            .getOllama()
            .getUrl()).thenReturn("http://localhost:"
                + ollamaServer.getAddress()
                    .getPort());

        return applicationProperties;
    }
}
