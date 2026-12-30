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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.SubAgentAiUsageContext;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * @author Ivica Cardic
 */
class CopilotQueryEmbeddingModelTest {

    private static final String OPEN_AI_KEY = Provider.OPEN_AI.getKey();

    private final AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);
    private final List<String> createdForApiKeys = new CopyOnWriteArrayList<>();
    private final List<String> embeddedTexts = new CopyOnWriteArrayList<>();
    private List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of();

    @AfterEach
    void afterEach() {
        EnvironmentContext.clear();
    }

    @Test
    void testEmbedsWithTheOpenAiKeyOfTheCurrentEnvironment() {
        EnvironmentContext.set(Environment.DEVELOPMENT);

        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, Environment.DEVELOPMENT.ordinal())).thenReturn("user-key");

        float[] embedding = queryEmbeddingModel().embed(new Document("ByteChef"));

        assertThat(embedding).containsExactly(0.5f);
        assertThat(createdForApiKeys).containsExactly("user-key");
    }

    @Test
    void testReusesTheModelUntilTheKeyChanges() {
        EnvironmentContext.set(Environment.DEVELOPMENT);

        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, Environment.DEVELOPMENT.ordinal()))
            .thenReturn("first-key", "first-key", "second-key");

        CopilotQueryEmbeddingModel queryEmbeddingModel = queryEmbeddingModel();

        queryEmbeddingModel.embed(new Document("one"));
        queryEmbeddingModel.embed(new Document("two"));
        queryEmbeddingModel.embed(new Document("three"));

        assertThat(createdForApiKeys).containsExactly("first-key", "second-key");
    }

    @Test
    void testFailsWithAProviderHintWhenNoKeyIsConfigured() {
        EnvironmentContext.set(Environment.STAGING);

        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, Environment.STAGING.ordinal())).thenReturn(" ");

        CopilotQueryEmbeddingModel queryEmbeddingModel = queryEmbeddingModel();

        assertThatThrownBy(() -> queryEmbeddingModel.embed(new Document("ByteChef")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("AI Providers")
            .hasMessageContaining("STAGING");

        assertThat(createdForApiKeys).isEmpty();
    }

    @Test
    void testReportsTheConfiguredDimensionsWithoutCallingTheProvider() {
        assertThat(queryEmbeddingModel().dimensions()).isEqualTo(1536);
        assertThat(createdForApiKeys).isEmpty();
    }

    @Test
    void testHidesSensitiveDataOfTheWorkspaceInAQuery() {
        List<GuardrailsTarget> guardrailsTargets = givenGuardrails();

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        AiUsageContext aiUsageContext = builder.workspaceId(7L)
            .build();

        AiUsageContextHolder.runWith(aiUsageContext, () -> {
            CopilotQueryEmbeddingModel queryEmbeddingModel = queryEmbeddingModel();

            queryEmbeddingModel.embed("mail Jane");
            queryEmbeddingModel.embed(new Document("call Jane"));
        });

        assertThat(embeddedTexts).containsExactly("mail [NAME]", "call [NAME]");
        assertThat(guardrailsTargets).singleElement()
            .extracting(GuardrailsTarget::workspaceId)
            .isEqualTo(7L);
    }

    @Test
    void testQueryWithoutAWorkspaceGetsTheGuardrailsOfTheInstallation() {
        List<GuardrailsTarget> guardrailsTargets = givenGuardrails();

        CopilotQueryEmbeddingModel queryEmbeddingModel = queryEmbeddingModel();

        SubAgentAiUsageContext.callInInstallation("searchDocs", () -> queryEmbeddingModel.embed("mail Jane"));

        assertThat(embeddedTexts).containsExactly("mail [NAME]");
        assertThat(guardrailsTargets).singleElement()
            .satisfies(guardrailsTarget -> assertThat(guardrailsTarget.installationScoped()).isTrue());
    }

    @Test
    void testQueryWithoutAContextIsNotTakenForAQueryOfTheInstallation() {
        List<GuardrailsTarget> guardrailsTargets = givenGuardrails();

        queryEmbeddingModel().embed("mail Jane");

        assertThat(guardrailsTargets).singleElement()
            .satisfies(guardrailsTarget -> assertThat(guardrailsTarget.isUnresolved()).isTrue());
    }

    @Test
    void testUnreadablePolicyStopsAQuery() {
        givenGuardrails();

        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = workspaceGuardrailsProviders.getFirst();

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenThrow(new IllegalStateException("database error"));

        CopilotQueryEmbeddingModel queryEmbeddingModel = queryEmbeddingModel();

        assertThatThrownBy(() -> queryEmbeddingModel.embed("mail Jane")).isInstanceOf(GuardrailsException.class);
        assertThat(embeddedTexts).isEmpty();
    }

    private List<GuardrailsTarget> givenGuardrails() {
        EnvironmentContext.set(Environment.DEVELOPMENT);

        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, Environment.DEVELOPMENT.ordinal())).thenReturn("user-key");

        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        when(workspaceGuardrails.redactForMemory(any())).thenAnswer(invocation -> {
            List<Message> messages = invocation.getArgument(0);

            Message message = messages.getFirst();

            String text = String.valueOf(message.getText());

            return List.of(new UserMessage(text.replace("Jane", "[NAME]")));
        });

        List<GuardrailsTarget> guardrailsTargets = new CopyOnWriteArrayList<>();
        WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

        when(workspaceGuardrailsProvider.getWorkspaceGuardrails(any(GuardrailsTarget.class)))
            .thenAnswer(invocation -> {
                guardrailsTargets.add(invocation.getArgument(0));

                return Optional.of(workspaceGuardrails);
            });

        workspaceGuardrailsProviders = List.of(workspaceGuardrailsProvider);

        return guardrailsTargets;
    }

    private CopilotQueryEmbeddingModel queryEmbeddingModel() {
        return new CopilotQueryEmbeddingModel(
            aiProviderFacade, Provider.OPEN_AI,
            credentials -> {
                createdForApiKeys.add(credentials.apiKey());

                EmbeddingModel embeddingModel = mock(EmbeddingModel.class);

                when(embeddingModel.embed(any(Document.class))).thenAnswer(invocation -> {
                    Document document = invocation.getArgument(0);

                    embeddedTexts.add(document.getText());

                    return new float[] {
                        0.5f
                    };
                });
                when(embeddingModel.call(any())).thenAnswer(invocation -> {
                    EmbeddingRequest embeddingRequest = invocation.getArgument(0);

                    embeddedTexts.addAll(embeddingRequest.getInstructions());

                    return new EmbeddingResponse(List.of(new Embedding(new float[] {
                        0.5f
                    }, 0)));
                });

                return embeddingModel;
            },
            1536, workspaceGuardrailsProviders);
    }
}
