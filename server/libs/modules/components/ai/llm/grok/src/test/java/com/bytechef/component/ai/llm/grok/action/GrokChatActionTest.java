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

package com.bytechef.component.ai.llm.grok.action;

import static com.bytechef.component.ai.llm.ChatModel.ResponseFormat.JSON;
import static com.bytechef.component.ai.llm.constant.LLMConstants.FREQUENCY_PENALTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.LOGIT_BIAS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MAX_COMPLETION_TOKENS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.N;
import static com.bytechef.component.ai.llm.constant.LLMConstants.PRESENCE_PENALTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.REASONING_EFFORT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_FORMAT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.STOP;
import static com.bytechef.component.ai.llm.constant.LLMConstants.TEMPERATURE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static com.bytechef.component.ai.llm.constant.LLMConstants.TOP_P;
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER;
import static com.bytechef.component.definition.Authorization.TOKEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientAsync;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.client.okhttp.OpenAIOkHttpClientAsync;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat.Type;
import org.springframework.ai.openai.OpenAiChatOptions;

/**
 * @author Ivica Cardic
 */
class GrokChatActionTest {

    private static final String BASE_URL = "https://api.x.ai/v1";
    private static final String GROK_MODEL = "grok-4.7";

    private final OpenAIOkHttpClientAsync.Builder mockedAsyncClientBuilder =
        mock(OpenAIOkHttpClientAsync.Builder.class, RETURNS_SELF);
    private final OpenAIOkHttpClient.Builder mockedClientBuilder =
        mock(OpenAIOkHttpClient.Builder.class, RETURNS_SELF);
    private final Parameters mockedConnectionParameters = MockParametersFactory.create(Map.of(TOKEN, "token"));

    @Test
    void testCreateChatModel() {
        OpenAiChatOptions options = createChatOptions(
            Map.of(
                MODEL, GROK_MODEL, MAX_COMPLETION_TOKENS, 1000, N, 1, RESPONSE, Map.of(RESPONSE_FORMAT, JSON),
                TEMPERATURE, 0.7, TOP_P, 0.9, USER, "test-user"),
            true);

        assertEquals("token", options.getApiKey());
        assertEquals(GROK_MODEL, options.getModel());
        assertEquals(1000, options.getMaxCompletionTokens());
        assertNull(options.getMaxTokens());
        assertEquals(1, options.getN());
        assertEquals(0.7, options.getTemperature());
        assertEquals(0.9, options.getTopP());
        assertEquals("test-user", options.getUser());

        ResponseFormat responseFormat = options.getResponseFormat();

        assertNotNull(responseFormat);
        assertEquals(Type.JSON_OBJECT, responseFormat.getType());
    }

    @Test
    void testCreateChatModelPointsBothClientsToXai() {
        createChatOptions(Map.of(MODEL, GROK_MODEL), false);

        verify(mockedClientBuilder).apiKey("token");
        verify(mockedClientBuilder).baseUrl(BASE_URL);
        verify(mockedClientBuilder).timeout(Duration.ofMinutes(5));
        verify(mockedAsyncClientBuilder).apiKey("token");
        verify(mockedAsyncClientBuilder).baseUrl(BASE_URL);
        verify(mockedAsyncClientBuilder).timeout(Duration.ofMinutes(5));
    }

    @Test
    void testCreateChatModelNeverSendsParametersXaiRejects() {
        OpenAiChatOptions options = createChatOptions(
            Map.of(
                MODEL, GROK_MODEL, FREQUENCY_PENALTY, 0, LOGIT_BIAS, Map.of("100", 1), PRESENCE_PENALTY, 0, STOP,
                List.of("STOP")),
            false);

        assertNull(options.getFrequencyPenalty());
        assertNull(options.getLogitBias());
        assertNull(options.getPresencePenalty());
        assertNull(options.getStop());
    }

    @Test
    void testCreateChatModelWithThinkingSendsReasoningEffort() {
        OpenAiChatOptions options = createChatOptions(
            Map.of(MODEL, GROK_MODEL, THINKING, true, REASONING_EFFORT, "high"), false);

        assertEquals("high", options.getReasoningEffort());
    }

    @Test
    void testCreateChatModelWithoutThinkingOmitsReasoningEffort() {
        OpenAiChatOptions options = createChatOptions(Map.of(MODEL, GROK_MODEL, REASONING_EFFORT, "high"), false);

        assertNull(options.getReasoningEffort());
    }

    private OpenAiChatOptions createChatOptions(Map<String, Object> inputParameters, boolean responseFormatRequired) {
        doReturn(mock(OpenAIClient.class)).when(mockedClientBuilder)
            .build();
        doReturn(mock(OpenAIClientAsync.class)).when(mockedAsyncClientBuilder)
            .build();

        try (MockedStatic<OpenAIOkHttpClient> clientMockedStatic = mockStatic(OpenAIOkHttpClient.class);
            MockedStatic<OpenAIOkHttpClientAsync> asyncClientMockedStatic = mockStatic(OpenAIOkHttpClientAsync.class)) {

            clientMockedStatic.when(OpenAIOkHttpClient::builder)
                .thenReturn(mockedClientBuilder);
            asyncClientMockedStatic.when(OpenAIOkHttpClientAsync::builder)
                .thenReturn(mockedAsyncClientBuilder);

            OpenAiChatModel chatModel = (OpenAiChatModel) GrokChatAction.CHAT_MODEL.createChatModel(
                MockParametersFactory.create(inputParameters), mockedConnectionParameters, responseFormatRequired);

            return chatModel.getOptions();
        }
    }
}
