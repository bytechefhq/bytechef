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

package com.bytechef.component.ai.universal.text.action.definition;

import static com.bytechef.component.ai.llm.constant.LLMConstants.PROVIDER;
import static com.bytechef.component.definition.Authorization.TOKEN;

import com.bytechef.component.ai.llm.ChatModel;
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
import com.bytechef.component.ai.universal.text.action.AiTextAction;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.component.definition.AbstractActionDefinitionWrapper;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Marko Kriskovic
 */
public class AiTextActionDefinition extends AbstractActionDefinitionWrapper {

    private final ApplicationProperties.Ai.Provider aiProvider;
    private final AiTextAction aiTextAction;
    private final PropertyService propertyService;

    @SuppressFBWarnings("EI")
    public AiTextActionDefinition(
        ActionDefinition actionDefinition, ApplicationProperties.Ai.Provider aiProvider, AiTextAction aiTextAction,
        PropertyService propertyService) {

        super(actionDefinition);

        this.aiProvider = aiProvider;
        this.aiTextAction = aiTextAction;
        this.propertyService = propertyService;
    }

    @Override
    public Optional<BasePerformFunction> getPerform() {
        return Optional.of((PerformFunction) this::perform);
    }

    protected Object perform(Parameters inputParameters, Parameters connectionParameter, ActionContext context) {
        Map<String, String> modelConnectionParametersMap = new HashMap<>();

        ActionContextAware actionContextAware = (ActionContextAware) context;

        Long environmentId = actionContextAware.getEnvironmentId();

        List<String> providers = Arrays.stream(Provider.values())
            .map(Provider::getKey)
            .toList();

        List<String> activeProviderKeys = propertyService.getProperties(providers, Scope.PLATFORM, null, environmentId)
            .stream()
            .filter(property -> property.getValue() != null && property.isEnabled())
            .map(Property::getKey)
            .toList();

        ChatModelResult chatModelResult = getChatModel(inputParameters, activeProviderKeys, environmentId);
        Parameters modelInputParameters = aiTextAction.createParameters(inputParameters);

        modelConnectionParametersMap.put(TOKEN, chatModelResult.token);

        Provider provider = Provider.valueOf(inputParameters.getRequiredString(PROVIDER));

        return AiUsageContextHolder.callWithProvider(
            provider.getName(),
            () -> chatModelResult.chatModel.getResponse(
                modelInputParameters, ParametersFactory.create(modelConnectionParametersMap), context, false,
                modelInputParameters.containsPath("response.responseFormat")));
    }

    private String getAiProviderToken(String key, List<String> activeProviderKeys, Long environmentId) {
        return activeProviderKeys.stream()
            .filter(key::equals)
            .findFirst()
            .map(curKey -> propertyService.getProperty(curKey, Scope.PLATFORM, null, environmentId))
            .map(property -> (String) property.get("apiKey"))
            .orElse(null);
    }

    ChatModelResult getChatModel(
        Parameters inputParameters, List<String> activeProviderKeys, Long environmentId) {

        Provider provider = Provider.valueOf(inputParameters.getRequiredString(PROVIDER));

        ChatModel chatModel = switch (provider) {
//            case AMAZON_BEDROCK_ANTHROPIC2 -> getAmazonBedrockAnthropic2ChatModel(activeProviderKeys);
//            case AMAZON_BEDROCK_ANTHROPIC3 -> getAmazonBedrockAnthropic3ChatModel(activeProviderKeys);
//            case AMAZON_BEDROCK_COHERE -> getAmazonBedrockCohereChatModel(activeProviderKeys);
//            case AMAZON_BEDROCK_JURASSIC2 -> getAmazonBedrockJurassic2ChatModel(activeProviderKeys);
//            case AMAZON_BEDROCK_LLAMA -> getAmazonBedrockLlamaChatModel(activeProviderKeys);
//            case AMAZON_BEDROCK_TITAN -> getAmazonBedrockTitanChatModel(activeProviderKeys);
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
            default -> throw new IllegalArgumentException("Invalid provider");
        };

        return new ChatModelResult(chatModel, getToken(provider, activeProviderKeys, environmentId));
    }

//    private ChatModelResult getAmazonBedrockAnthropic2ChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_ANTHROPIC2.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockAnthropic2 amazonBedrockAnthropic2 = aiProvider.getAmazonBedrockAnthropic2();
//
//            token = amazonBedrockAnthropic2.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockAnthropic2ChatAction.CHAT_MODEL;
//    }
//
//    private ChatModelResult getAmazonBedrockAnthropic3ChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_ANTHROPIC3.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockAnthropic3 amazonBedrockAnthropic3 = aiProvider.getAmazonBedrockAnthropic3();
//
//            token = amazonBedrockAnthropic3.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockAnthropic3ChatAction.CHAT_MODEL;
//    }
//
//    private ChatModelResult getAmazonBedrockCohereChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_COHERE.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockCohere amazonBedrockCohere = aiProvider.getAmazonBedrockCohere();
//
//            token = amazonBedrockCohere.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockCohereChatAction.CHAT_MODEL;
//    }
//
//    private ChatModelResult getAmazonBedrockJurassic2ChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_JURASSIC2.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockJurassic2 amazonBedrockJurassic2 = aiProvider.getAmazonBedrockJurassic2();
//
//            token = amazonBedrockJurassic2.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockJurassic2ChatAction.CHAT_MODEL;
//    }
//
//    private ChatModelResult getAmazonBedrockLlamaChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_LLAMA.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockLlama amazonBedrockLlama = aiProvider.getAmazonBedrockLlama();
//
//            token = amazonBedrockLlama.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockLlamaChatAction.CHAT_MODEL;
//    }
//
//    private ChatModelResult getAmazonBedrockTitanChatModel(
//        List<String> activeProviderKeys, Map<String, String> modelConnectionParametersMap) {
//
//        String token = getAiProviderToken(AMAZON_BEDROCK_TITAN.getKey(), activeProviderKeys);
//
//        if (token == null) {
//            AmazonBedrockTitan amazonBedrockTitan = aiProvider.getAmazonBedrockTitan();
//
//            token = amazonBedrockTitan.getApiKey();
//        }
//
//        modelConnectionParametersMap.put(TOKEN, token);
//
//        return AmazonBedrockTitanChatAction.CHAT_MODEL;
//    }

    private String getToken(Provider provider, List<String> activeProviderKeys, Long environmentId) {
        String token = getAiProviderToken(provider.getKey(), activeProviderKeys, environmentId);

        if (token == null) {
            token = aiProvider.getApiKey(provider.getName());
        }

        return token;
    }

    record ChatModelResult(ChatModel chatModel, String token) {
    }
}
