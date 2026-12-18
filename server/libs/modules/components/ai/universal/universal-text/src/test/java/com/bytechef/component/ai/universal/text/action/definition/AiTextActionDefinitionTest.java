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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.configuration.service.PropertyService;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

/**
 * @author Ivica Cardic
 */
class AiTextActionDefinitionTest {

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

    private static ApplicationProperties.Ai.Provider createAiProvider() {
        ApplicationProperties.Ai.Provider aiProvider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.Grok grok = aiProvider.getGrok();

        grok.setApiKey("grok-api-key");

        ApplicationProperties.Ai.Provider.Groq groq = aiProvider.getGroq();

        groq.setApiKey("groq-api-key");

        ApplicationProperties.Ai.Provider.Nvidia nvidia = aiProvider.getNvidia();

        nvidia.setApiKey("nvidia-api-key");

        ApplicationProperties.Ai.Provider.Perplexity perplexity = aiProvider.getPerplexity();

        perplexity.setApiKey("perplexity-api-key");

        return aiProvider;
    }

    private static class ClientConfiguredException extends RuntimeException {
    }
}
