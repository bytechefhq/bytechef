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

package com.bytechef.component.ai.llm.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.ContextConsumer;
import com.bytechef.component.definition.Context.Log;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.openai.credential.Credential;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.mistralai.MistralAiChatOptions;
import org.springframework.ai.mistralai.api.MistralAiApi;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ContextLoggerAdvisorTest {

    private static final List<String> LOGGED_SETTINGS = List.of(
        "frequencyPenalty", "maxCompletionTokens", "maxTokens", "model", "presencePenalty", "reasoningEffort",
        "stopSequences", "temperature", "toolNames", "topK", "topP");
    private static final String MADE_UP_SECRET = "made-up-secret-for-this-test";

    private final List<String> logMessages = new ArrayList<>();

    @ParameterizedTest
    @MethodSource("createChatOptions")
    void testOnlyTheModelSettingsOfTheRequestAreLogged(ChatOptions chatOptions) {
        Map<String, Object> modelSettings = getLoggedModelSettings(chatOptions);

        assertThat(logMessages.getFirst()).contains("Hello");
        assertThat(modelSettings)
            .containsAllEntriesOf(
                Map.of(
                    "maxTokens", 100, "model", "test-model", "stopSequences", List.of("END"), "temperature", 0.5,
                    "toolNames", List.of("sendMessage"), "topP", 0.9));

        assertThat(LOGGED_SETTINGS).containsAll(modelSettings.keySet());
    }

    @Test
    void testTheMaxCompletionTokensAndTheReasoningEffortAreLogged() {
        assertThat(
            getLoggedModelSettings(
                OpenAiChatOptions.builder()
                    .apiKey(MADE_UP_SECRET)
                    .maxCompletionTokens(200)
                    .reasoningEffort("high")
                    .build()))
                        .containsEntry("maxCompletionTokens", 200)
                        .containsEntry("reasoningEffort", "high");
        assertThat(
            getLoggedModelSettings(
                DeepSeekChatOptions.builder()
                    .reasoningEffort(DeepSeekApi.ChatCompletionRequest.ReasoningEffort.HIGH)
                    .build()))
                        .containsEntry("reasoningEffort", "high")
                        .doesNotContainKey("maxCompletionTokens");
        assertThat(
            getLoggedModelSettings(
                MistralAiChatOptions.builder()
                    .reasoningEffort(MistralAiApi.ChatCompletionRequest.ReasoningEffort.HIGH)
                    .build()))
                        .containsEntry("reasoningEffort", "high")
                        .doesNotContainKey("maxCompletionTokens");
    }

    @Test
    void testPenaltiesAndTopKAreLogged() {
        adviseCall(
            new Prompt(
                "Hello",
                ChatOptions.builder()
                    .frequencyPenalty(0.1)
                    .presencePenalty(0.2)
                    .topK(5)
                    .build()));

        Map<String, Object> requestLogEntry = JsonUtils.readMap(logMessages.getFirst(), Object.class);

        assertThat(requestLogEntry).containsEntry(
            "chatOptions", Map.of("frequencyPenalty", 0.1, "presencePenalty", 0.2, "topK", 5));
    }

    @Test
    void testARequestWithoutOptionsAndTheResponseAreLogged() {
        adviseCall(new Prompt("Hello"));

        assertThat(logMessages).hasSize(2);
        assertThat(logMessages.getFirst()).contains("Hello");
        assertThat(logMessages.getLast()).contains("Hi there");
    }

    @Test
    void testARequestThatCannotBeWrittenDoesNotStopTheCall() {
        UserMessage userMessage = UserMessage.builder()
            .text("Hello")
            .metadata(Map.of("context", new UnreadableContext()))
            .build();
        ChatClientResponse chatClientResponse = createChatClientResponse(new AssistantMessage("Hi there"));

        assertThat(adviseCall(new Prompt(userMessage), chatClientResponse, createActionContext()))
            .isSameAs(chatClientResponse);
        assertThat(logMessages).hasSize(1);
        assertThat(logMessages.getFirst()).contains("Hi there");
    }

    @Test
    void testASettingThatCannotBeReadDoesNotStopTheCall() {
        OpenAiChatOptions chatOptions = mock(OpenAiChatOptions.class);

        when(chatOptions.getReasoningEffort()).thenThrow(new IllegalStateException("The setting cannot be read"));

        ChatClientResponse chatClientResponse = createChatClientResponse(new AssistantMessage("Hi there"));

        assertThat(adviseCall(new Prompt("Hello", chatOptions), chatClientResponse, createActionContext()))
            .isSameAs(chatClientResponse);
        assertThat(logMessages).hasSize(1);
        assertThat(logMessages.getFirst()).contains("Hi there");
    }

    @Test
    void testAResponseThatCannotBeWrittenDoesNotStopTheCall() {
        ChatClientResponse chatClientResponse = createChatClientResponse(
            AssistantMessage.builder()
                .content("Hi there")
                .properties(Map.of("context", new UnreadableContext()))
                .build());

        assertThat(adviseCall(new Prompt("Hello"), chatClientResponse, createActionContext()))
            .isSameAs(chatClientResponse);
        assertThat(logMessages).hasSize(1);
        assertThat(logMessages.getFirst()).contains("Hello");
    }

    @Test
    void testALogThatFailsDoesNotStopTheCall() {
        ActionContext actionContext = mock(ActionContext.class);

        doThrow(new IllegalStateException("The log could not be stored")).when(actionContext)
            .log(any());

        ChatClientResponse chatClientResponse = createChatClientResponse(new AssistantMessage("Hi there"));

        assertThat(adviseCall(new Prompt("Hello"), chatClientResponse, actionContext)).isSameAs(chatClientResponse);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getLoggedModelSettings(ChatOptions chatOptions) {
        logMessages.clear();

        adviseCall(new Prompt("Hello", chatOptions));

        String requestLogMessage = logMessages.getFirst();

        assertThat(requestLogMessage).doesNotContain(MADE_UP_SECRET);

        Map<String, ?> requestLogEntry = JsonUtils.readMap(requestLogMessage);

        return (Map<String, Object>) requestLogEntry.get("chatOptions");
    }

    private void adviseCall(Prompt prompt) {
        adviseCall(prompt, createChatClientResponse(new AssistantMessage("Hi there")), createActionContext());

        assertThat(logMessages).hasSize(2);
        assertThat(logMessages.getLast()).doesNotContain(MADE_UP_SECRET);
    }

    private static ChatClientResponse adviseCall(
        Prompt prompt, ChatClientResponse chatClientResponse, ActionContext actionContext) {

        ChatClientRequest chatClientRequest = ChatClientRequest.builder()
            .prompt(prompt)
            .context(Map.of("secret", MADE_UP_SECRET))
            .build();

        CallAdvisorChain callAdvisorChain = mock(CallAdvisorChain.class);

        when(callAdvisorChain.nextCall(any())).thenReturn(chatClientResponse);

        ContextLoggerAdvisor contextLoggerAdvisor = new ContextLoggerAdvisor(actionContext);

        return contextLoggerAdvisor.adviseCall(chatClientRequest, callAdvisorChain);
    }

    private static ChatClientResponse createChatClientResponse(AssistantMessage assistantMessage) {
        return ChatClientResponse.builder()
            .chatResponse(new ChatResponse(List.of(new Generation(assistantMessage))))
            .context(Map.of("secret", MADE_UP_SECRET))
            .build();
    }

    private ActionContext createActionContext() {
        ActionContext actionContext = mock(ActionContext.class);
        Log log = mock(Log.class);

        doAnswer(invocation -> {
            logMessages.add(invocation.getArgument(0));

            return null;
        }).when(log)
            .debug(anyString());
        doAnswer(invocation -> {
            ContextConsumer<Log> logConsumer = invocation.getArgument(0);

            logConsumer.accept(log);

            return null;
        }).when(actionContext)
            .log(any());

        return actionContext;
    }

    private static Stream<ChatOptions> createChatOptions() {
        Map<String, String> secretMap = Map.of("Authorization", MADE_UP_SECRET);
        String secretUrl = "https://example.com/?key=" + MADE_UP_SECRET;

        return Stream.of(
            setCommonOptions(ToolCallingChatOptions.builder()),
            setCommonOptions(
                AnthropicChatOptions.builder()
                    .apiKey(MADE_UP_SECRET)
                    .baseUrl(secretUrl)
                    .customHeaders(secretMap)
                    .httpHeaders(secretMap)),
            setCommonOptions(
                BedrockChatOptions.builder()
                    .requestParameters(Map.of("Authorization", MADE_UP_SECRET))),
            setCommonOptions(DeepSeekChatOptions.builder()),
            setCommonOptions(
                GoogleGenAiChatOptions.builder()
                    .labels(secretMap)),
            setCommonOptions(MistralAiChatOptions.builder()),
            setCommonOptions(OllamaChatOptions.builder()),
            setCommonOptions(
                OpenAiChatOptions.builder()
                    .apiKey(MADE_UP_SECRET)
                    .baseUrl(secretUrl)
                    .customHeaders(secretMap)
                    .extraBody(Map.of("token", MADE_UP_SECRET))
                    .metadata(secretMap)
                    .organizationId(MADE_UP_SECRET)),
            setCommonOptions(
                OpenAiChatOptions.builder()
                    .credential(mock(Credential.class))));
    }

    private static ChatOptions setCommonOptions(ToolCallingChatOptions.Builder<?> builder) {
        builder.toolCallbacks(List.of(new TestToolCallback()));
        builder.toolContext(Map.of("actionContext", new UnreadableContext(), "secret", MADE_UP_SECRET));

        DefaultToolCallingChatOptions.Builder<?> chatOptionsBuilder =
            (DefaultToolCallingChatOptions.Builder<?>) builder;

        chatOptionsBuilder.maxTokens(100);
        chatOptionsBuilder.model("test-model");
        chatOptionsBuilder.stopSequences(List.of("END"));
        chatOptionsBuilder.temperature(0.5);
        chatOptionsBuilder.topP(0.9);

        return builder.build();
    }

    private static final class TestToolCallback implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("sendMessage")
                .inputSchema("{}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return "sent";
        }
    }

    private static final class UnreadableContext {

        @SuppressWarnings("unused")
        public String getTraceId() {
            throw new UnsupportedOperationException();
        }
    }
}
