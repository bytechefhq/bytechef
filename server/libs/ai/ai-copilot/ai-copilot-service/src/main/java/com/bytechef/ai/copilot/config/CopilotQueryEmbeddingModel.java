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

import com.bytechef.platform.ai.guardrails.RunGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * @author Ivica Cardic
 */
class CopilotQueryEmbeddingModel implements EmbeddingModel {

    private final AiProviderFacade aiProviderFacade;
    private final Map<Integer, CredentialedEmbeddingModel> delegates = new ConcurrentHashMap<>();
    private final int dimensions;
    private final Function<Credentials, EmbeddingModel> embeddingModelFactory;
    private final Provider provider;
    private final List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders;

    CopilotQueryEmbeddingModel(
        AiProviderFacade aiProviderFacade, Provider provider,
        Function<Credentials, EmbeddingModel> embeddingModelFactory, int dimensions,
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        this.aiProviderFacade = aiProviderFacade;
        this.dimensions = dimensions;
        this.embeddingModelFactory = embeddingModelFactory;
        this.provider = provider;
        this.workspaceGuardrailsProviders = workspaceGuardrailsProviders;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        EmbeddingModel delegate = resolveDelegate();

        List<String> instructions = request.getInstructions();

        List<String> redactedInstructions = instructions.stream()
            .map(this::redact)
            .toList();

        return delegate.call(new EmbeddingRequest(redactedInstructions, request.getOptions()));
    }

    @Override
    public float[] embed(Document document) {
        EmbeddingModel delegate = resolveDelegate();

        String text = document.getText();

        if (text == null) {
            return delegate.embed(document);
        }

        Document.Builder builder = document.mutate();

        return delegate.embed(
            builder.text(redact(text))
                .build());
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    private String redact(String text) {
        return RunGuardrails.redactQuery(workspaceGuardrailsProviders, text);
    }

    private EmbeddingModel resolveDelegate() {
        Environment environment = EnvironmentContext.getCurrentEnvironment();

        Credentials credentials = fetchCredentials(aiProviderFacade, provider, environment.ordinal())
            .orElseThrow(() -> new IllegalStateException(
                "Searching the ByteChef documentation and the AI Hub tool catalog needs an API key for the " +
                    provider.getLabel() + " provider. Add one for the " + environment +
                    " environment on the Settings > AI Providers page."));

        CredentialedEmbeddingModel credentialedEmbeddingModel = delegates.compute(
            environment.ordinal(),
            (ignoredOrdinal, current) -> current != null && credentials.equals(current.credentials())
                ? current
                : new CredentialedEmbeddingModel(credentials, embeddingModelFactory.apply(credentials)));

        return credentialedEmbeddingModel.embeddingModel();
    }

    static Optional<Credentials>
        fetchCredentials(AiProviderFacade aiProviderFacade, Provider provider, int environment) {
        String apiKey = aiProviderFacade.getApiKey(provider.getKey(), environment);

        if ((apiKey == null || apiKey.isBlank()) && provider.requiresApiKey()) {
            return Optional.empty();
        }

        return Optional.of(new Credentials(apiKey, aiProviderFacade.getUrl(provider.getKey(), environment)));
    }

    record Credentials(@Nullable String apiKey, @Nullable String url) {
    }

    private record CredentialedEmbeddingModel(Credentials credentials, EmbeddingModel embeddingModel) {
    }
}
