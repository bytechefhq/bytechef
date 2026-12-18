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

import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.PROVIDER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.bytechef.component.ai.universal.text.action.definition.AiTextActionDefinition.ChatModelResult;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class AiTextActionDefinitionTest {

    private static final long ENVIRONMENT_ID = 1L;

    @ParameterizedTest
    @CsvSource({
        "GROK, grok-api-key, https://api.x.ai/v1",
        "GROQ, groq-api-key, https://api.groq.com/openai/v1",
        "NVIDIA, nvidia-api-key, https://integrate.api.nvidia.com/v1",
        "PERPLEXITY, perplexity-api-key, https://api.perplexity.ai"
    })
    void testPerformCallsTheSelectedProvider(String provider, String apiKey, String baseUrl) {
        AiTextActionDefinition aiTextActionDefinition = new AiTextActionDefinition(
            mock(ActionDefinition.class), createAiProvider(), inputParameters -> inputParameters,
            mock(PropertyService.class));

        Parameters inputParameters = MockParametersFactory.create(Map.of(MODEL, "model", PROVIDER, provider));
        Parameters connectionParameters = MockParametersFactory.create(Map.of());
        ActionContext actionContext = mock(ActionContextAware.class);

        OpenAIOkHttpClient.Builder mockedClientBuilder = mock(OpenAIOkHttpClient.Builder.class, RETURNS_SELF);

        doThrow(new ClientConfiguredException()).when(mockedClientBuilder)
            .build();

        try (MockedStatic<OpenAIOkHttpClient> clientMockedStatic = mockStatic(OpenAIOkHttpClient.class)) {
            clientMockedStatic.when(OpenAIOkHttpClient::builder)
                .thenReturn(mockedClientBuilder);

            assertThrows(
                ClientConfiguredException.class,
                () -> aiTextActionDefinition.perform(inputParameters, connectionParameters, actionContext));
        }

        verify(mockedClientBuilder).apiKey(apiKey);
        verify(mockedClientBuilder).baseUrl(baseUrl);
    }

    @ParameterizedTest
    @MethodSource("provideChatModels")
    void testGetChatModelUsesTheApplicationPropertiesApiKey(Provider provider, ChatModel chatModel) {
        AiTextActionDefinition aiTextActionDefinition = createAiTextActionDefinition(
            createAiProvider(), mock(PropertyService.class));

        ChatModelResult chatModelResult = aiTextActionDefinition.getChatModel(
            createInputParameters(provider), List.of(), ENVIRONMENT_ID);

        assertThat(chatModelResult.chatModel()).isSameAs(chatModel);
        assertThat(chatModelResult.token()).isEqualTo(provider.getName() + "-api-key");
    }

    @Test
    void testGetChatModelPrefersTheApiKeySavedInSettings() {
        PropertyService propertyService = mock(PropertyService.class);

        Property property = new Property();

        property.setValue(Map.of("apiKey", "settings-api-key"));

        when(propertyService.getProperty(Provider.OPEN_AI.getKey(), Scope.PLATFORM, null, ENVIRONMENT_ID))
            .thenReturn(property);

        AiTextActionDefinition aiTextActionDefinition = createAiTextActionDefinition(
            createAiProvider(), propertyService);

        ChatModelResult chatModelResult = aiTextActionDefinition.getChatModel(
            createInputParameters(Provider.OPEN_AI), List.of(Provider.OPEN_AI.getKey()), ENVIRONMENT_ID);

        assertThat(chatModelResult.chatModel()).isSameAs(OpenAiChatAction.CHAT_MODEL);
        assertThat(chatModelResult.token()).isEqualTo("settings-api-key");
    }

    @Test
    void testGetChatModelResolvesABlankApplicationPropertiesApiKeyAsNull() {
        ApplicationProperties.Ai.Provider aiProvider = createAiProvider();

        ApplicationProperties.Ai.Provider.OpenAi openAi = aiProvider.getOpenAi();

        openAi.setApiKey(" ");

        AiTextActionDefinition aiTextActionDefinition = createAiTextActionDefinition(
            aiProvider, mock(PropertyService.class));

        ChatModelResult chatModelResult = aiTextActionDefinition.getChatModel(
            createInputParameters(Provider.OPEN_AI), List.of(), ENVIRONMENT_ID);

        assertThat(chatModelResult.chatModel()).isSameAs(OpenAiChatAction.CHAT_MODEL);
        assertThat(chatModelResult.token()).isNull();
    }

    @Test
    void testGetChatModelRejectsAProviderWithoutAChatModel() {
        AiTextActionDefinition aiTextActionDefinition = createAiTextActionDefinition(
            createAiProvider(), mock(PropertyService.class));

        Parameters inputParameters = createInputParameters(Provider.STABILITY);

        assertThrows(
            IllegalArgumentException.class,
            () -> aiTextActionDefinition.getChatModel(inputParameters, List.of(), ENVIRONMENT_ID));
    }

    private static Stream<Arguments> provideChatModels() {
        return Stream.of(
            Arguments.of(Provider.ANTHROPIC, AnthropicChatAction.CHAT_MODEL),
            Arguments.of(Provider.AZURE_OPEN_AI, AzureOpenAiChatAction.CHAT_MODEL),
            Arguments.of(Provider.DEEPSEEK, DeepSeekChatAction.CHAT_MODEL),
            Arguments.of(Provider.GROK, GrokChatAction.CHAT_MODEL),
            Arguments.of(Provider.GROQ, GroqChatAction.CHAT_MODEL),
            Arguments.of(Provider.MISTRAL, MistralChatAction.CHAT_MODEL),
            Arguments.of(Provider.NVIDIA, NvidiaChatAction.CHAT_MODEL),
            Arguments.of(Provider.OLLAMA, OllamaChatAction.CHAT_MODEL),
            Arguments.of(Provider.OPEN_AI, OpenAiChatAction.CHAT_MODEL),
            Arguments.of(Provider.PERPLEXITY, PerplexityChatAction.CHAT_MODEL),
            Arguments.of(Provider.VERTEX_GEMINI, GeminiChatAction.CHAT_MODEL));
    }

    private static ApplicationProperties.Ai.Provider createAiProvider() {
        ApplicationProperties.Ai.Provider aiProvider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.Anthropic anthropic = aiProvider.getAnthropic();

        anthropic.setApiKey("anthropic-api-key");

        ApplicationProperties.Ai.Provider.AzureOpenAi azureOpenAi = aiProvider.getAzureOpenAi();

        azureOpenAi.setApiKey("azureOpenAi-api-key");

        ApplicationProperties.Ai.Provider.DeepSeek deepSeek = aiProvider.getDeepSeek();

        deepSeek.setApiKey("deepseek-api-key");

        ApplicationProperties.Ai.Provider.Grok grok = aiProvider.getGrok();

        grok.setApiKey("grok-api-key");

        ApplicationProperties.Ai.Provider.Groq groq = aiProvider.getGroq();

        groq.setApiKey("groq-api-key");

        ApplicationProperties.Ai.Provider.Mistral mistral = aiProvider.getMistral();

        mistral.setApiKey("mistral-api-key");

        ApplicationProperties.Ai.Provider.Nvidia nvidia = aiProvider.getNvidia();

        nvidia.setApiKey("nvidia-api-key");

        ApplicationProperties.Ai.Provider.Ollama ollama = aiProvider.getOllama();

        ollama.setApiKey("ollama-api-key");

        ApplicationProperties.Ai.Provider.OpenAi openAi = aiProvider.getOpenAi();

        openAi.setApiKey("openAi-api-key");

        ApplicationProperties.Ai.Provider.Perplexity perplexity = aiProvider.getPerplexity();

        perplexity.setApiKey("perplexity-api-key");

        ApplicationProperties.Ai.Provider.VertexGemini vertexGemini = aiProvider.getVertexGemini();

        vertexGemini.setApiKey("vertexGemini-api-key");

        return aiProvider;
    }

    private static AiTextActionDefinition createAiTextActionDefinition(
        ApplicationProperties.Ai.Provider aiProvider, PropertyService propertyService) {

        return new AiTextActionDefinition(
            mock(ActionDefinition.class), aiProvider, inputParameters -> inputParameters, propertyService);
    }

    private static Parameters createInputParameters(Provider provider) {
        return MockParametersFactory.create(Map.of(MODEL, "model", PROVIDER, provider.name()));
    }

    private static class ClientConfiguredException extends RuntimeException {
    }
}
