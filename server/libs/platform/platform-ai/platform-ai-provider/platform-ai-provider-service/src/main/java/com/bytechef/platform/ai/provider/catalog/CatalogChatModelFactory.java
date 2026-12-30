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

package com.bytechef.platform.ai.provider.catalog;

import static com.bytechef.component.ai.llm.constant.LLMConstants.ENDPOINT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.REASONING_EFFORT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.TEMPERATURE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static com.bytechef.component.ai.llm.ollama.constant.OllamaConstants.URL;
import static com.bytechef.component.definition.Authorization.TOKEN;

import com.bytechef.component.ai.llm.anthropic.action.AnthropicChatAction;
import com.bytechef.component.ai.llm.azure.openai.action.AzureOpenAiChatAction;
import com.bytechef.component.ai.llm.deepseek.action.DeepSeekChatAction;
import com.bytechef.component.ai.llm.gemini.action.GeminiChatAction;
import com.bytechef.component.ai.llm.grok.action.GrokChatAction;
import com.bytechef.component.ai.llm.groq.action.GroqChatAction;
import com.bytechef.component.ai.llm.mistral.action.MistralChatAction;
import com.bytechef.component.ai.llm.nvidia.action.NvidiaChatAction;
import com.bytechef.component.ai.llm.ollama.action.OllamaChatAction;
import com.bytechef.component.ai.llm.openai.action.OpenAiChatAction;
import com.bytechef.component.ai.llm.perplexity.action.PerplexityChatAction;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.usage.AiUsageRecordingChatModel;
import com.bytechef.platform.component.definition.ParametersFactory;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class CatalogChatModelFactory {

    private final List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders;

    @SuppressFBWarnings("EI")
    public CatalogChatModelFactory(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {
        this.workspaceGuardrailsProviders = workspaceGuardrailsProviders;
    }

    public @Nullable ChatModel createChatModel(
        Provider provider, String model, @Nullable String apiKey, @Nullable String url) {

        return createChatModel(provider, model, apiKey, url, null, null);
    }

    public @Nullable ChatModel createChatModel(
        Provider provider, String model, @Nullable String apiKey, @Nullable String url,
        @Nullable ReasoningEffort reasoningEffort, @Nullable Double temperature) {

        com.bytechef.component.ai.llm.ChatModel chatModelFactory = resolveFactory(provider);

        if (chatModelFactory == null) {
            return null;
        }

        if (provider.requiresEndpoint() && (url == null || url.isBlank())) {
            return null;
        }

        Parameters inputParameters = ParametersFactory.create(
            createInputParameters(provider, model, reasoningEffort, temperature));
        Parameters connectionParameters = ParametersFactory.create(createConnectionParameters(apiKey, url));

        ChatModel chatModel = chatModelFactory.createChatModel(inputParameters, connectionParameters, false);

        return CatalogGuardedChatModel.of(
            AiUsageRecordingChatModel.of(chatModel, provider.getName()), workspaceGuardrailsProviders);
    }

    static Map<String, Object> createInputParameters(
        Provider provider, String model, @Nullable ReasoningEffort reasoningEffort, @Nullable Double temperature) {

        Map<String, Object> inputParameters = new HashMap<>();

        inputParameters.put(MODEL, model);

        boolean thinking = false;

        if (reasoningEffort == ReasoningEffort.OFF) {
            inputParameters.put(THINKING, false);
        } else if (reasoningEffort != null) {
            String wireValue = reasoningEffort.toWireValue(provider);

            if (wireValue != null) {
                inputParameters.put(THINKING, true);
                inputParameters.put(REASONING_EFFORT, wireValue);

                thinking = true;
            }
        }

        if (temperature != null && !thinking) {
            inputParameters.put(TEMPERATURE, temperature);
        }

        return inputParameters;
    }

    private static Map<String, Object> createConnectionParameters(@Nullable String apiKey, @Nullable String url) {
        Map<String, Object> connectionParameters = new HashMap<>();

        if (apiKey != null) {
            connectionParameters.put(TOKEN, apiKey);
        }

        if (url != null && !url.isBlank()) {
            connectionParameters.put(URL, url);
            connectionParameters.put(ENDPOINT, url);
        }

        return connectionParameters;
    }

    private static com.bytechef.component.ai.llm.@Nullable ChatModel resolveFactory(Provider provider) {
        return switch (provider) {
            case ANTHROPIC -> AnthropicChatAction.CHAT_MODEL;
            case AZURE_OPEN_AI -> AzureOpenAiChatAction.CHAT_MODEL;
            case DEEPSEEK -> DeepSeekChatAction.CHAT_MODEL;
            case GROK -> GrokChatAction.CHAT_MODEL;
            case GROQ -> GroqChatAction.CHAT_MODEL;
            case MISTRAL -> MistralChatAction.CHAT_MODEL;
            case NVIDIA -> NvidiaChatAction.CHAT_MODEL;
            case OLLAMA -> OllamaChatAction.CHAT_MODEL;
            case OPEN_AI -> OpenAiChatAction.CHAT_MODEL;
            case PERPLEXITY -> PerplexityChatAction.CHAT_MODEL;
            case VERTEX_GEMINI -> GeminiChatAction.CHAT_MODEL;
            default -> null;
        };
    }
}
