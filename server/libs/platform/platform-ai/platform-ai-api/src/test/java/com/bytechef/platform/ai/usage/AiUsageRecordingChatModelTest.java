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

package com.bytechef.platform.ai.usage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * @author Ivica Cardic
 */
class AiUsageRecordingChatModelTest {

    private static final Prompt PROMPT = new Prompt(
        "hello", ChatOptions.builder()
            .model("requested-model")
            .build());

    private final List<AiUsageEvent> aiUsageEvents = new CopyOnWriteArrayList<>();
    private final AiUsageEventListener aiUsageEventListener = aiUsageEvent -> aiUsageEvents.add(aiUsageEvent);
    private final ChatModel chatModel = mock(ChatModel.class);

    @BeforeEach
    void beforeEach() {
        AiUsageContextHolder.clear();
        AiUsageEventPublisher.addListener(aiUsageEventListener);
    }

    @AfterEach
    void afterEach() {
        AiUsageContextHolder.clear();
        AiUsageEventPublisher.removeListener(aiUsageEventListener);
    }

    @Test
    void testCallRecordsTheCallInTheCurrentContext() {
        when(chatModel.call(any(Prompt.class))).thenReturn(createChatResponse(new DefaultUsage(100, 20, 120)));

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        AiUsageContextHolder.runWith(createContext(AiUsageSource.COPILOT), () -> recordingChatModel.call(PROMPT));

        assertThat(aiUsageEvents).hasSize(1);

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertThat(aiUsageEvent.context()).isEqualTo(createContext(AiUsageSource.COPILOT));
        assertThat(aiUsageEvent.provider()).isEqualTo("openAi");
        assertThat(aiUsageEvent.model()).isEqualTo("requested-model");
        assertThat(aiUsageEvent.responseModel()).isEqualTo("response-model");
        assertThat(aiUsageEvent.inputTokens()).isEqualTo(100);
        assertThat(aiUsageEvent.outputTokens()).isEqualTo(20);
    }

    @Test
    void testInputTokensIncludeTheCachedTokensOfEveryProvider() {
        when(chatModel.call(any(Prompt.class)))
            .thenReturn(createChatResponse(new DefaultUsage(100, 20, 120, null, 60L, 10L)));

        AiUsageRecordingChatModel.of(chatModel, "openAi")
            .call(PROMPT);
        AiUsageRecordingChatModel.of(chatModel, "anthropic")
            .call(PROMPT);
        AiUsageRecordingChatModel.of(chatModel, "amazonBedrock")
            .call(PROMPT);

        assertThat(aiUsageEvents).extracting(AiUsageEvent::inputTokens)
            .containsExactly(100L, 170L, 170L);
        assertThat(aiUsageEvents).extracting(AiUsageEvent::cacheReadTokens)
            .containsOnly(60L);
        assertThat(aiUsageEvents).extracting(AiUsageEvent::cacheWriteTokens)
            .containsOnly(10L);
    }

    @Test
    void testCallWithoutReportedUsageIsRecordedWithUnknownTokens() {
        when(chatModel.call(any(Prompt.class))).thenReturn(createChatResponse(new DefaultUsage(0, 0, 0)));

        AiUsageRecordingChatModel.of(chatModel, "ollama")
            .call(PROMPT);

        assertThat(aiUsageEvents).hasSize(1);

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertThat(aiUsageEvent.inputTokens()).isNull();
        assertThat(aiUsageEvent.outputTokens()).isNull();
    }

    @Test
    void testUnreadableUsageDoesNotFailTheCall() {
        ChatResponse chatResponse = createChatResponse(createUnreadableUsage());

        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse);

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        assertThat(recordingChatModel.call(PROMPT)).isSameAs(chatResponse);
        assertThat(aiUsageEvents).hasSize(1);
        assertThat(aiUsageEvents.getFirst()
            .inputTokens()).isNull();
    }

    @Test
    void testUnreadableUsageDoesNotFailTheStream() {
        ChatResponse chatResponse = createChatResponse(createUnreadableUsage());

        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chatResponse, chatResponse));

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        List<ChatResponse> chatResponses = recordingChatModel.stream(PROMPT)
            .collectList()
            .block();

        assertThat(chatResponses).hasSize(2);
        assertThat(aiUsageEvents).hasSize(1);
    }

    @Test
    void testUnreadableModelOptionsDoNotFailTheCall() {
        ChatResponse chatResponse = createChatResponse(new DefaultUsage(100, 20, 120));

        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse);
        when(chatModel.getOptions()).thenThrow(new IllegalStateException("unavailable"));

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        assertThat(recordingChatModel.call(new Prompt("hello"))).isSameAs(chatResponse);
        assertThat(aiUsageEvents).isEmpty();
    }

    @Test
    void testFailedCallIsNotRecorded() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("unavailable"));

        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        assertThatThrownBy(() -> recordingChatModel.call(PROMPT)).isInstanceOf(IllegalStateException.class);

        assertThat(aiUsageEvents).isEmpty();
    }

    @Test
    void testStreamIsRecordedOnceWithTheFinalUsage() {
        when(chatModel.stream(any(Prompt.class))).thenReturn(
            Flux.just(
                createChatResponse(new DefaultUsage(100, 1, 101)), createChatResponse(new DefaultUsage(0, 0, 0)),
                createChatResponse(new DefaultUsage(100, 25, 125))));

        Flux<ChatResponse> flux = AiUsageContextHolder.callWith(
            createContext(AiUsageSource.AI_HUB), () -> AiUsageRecordingChatModel.of(chatModel, "openAi")
                .stream(PROMPT));

        flux.subscribeOn(Schedulers.boundedElastic())
            .blockLast();

        await().untilAsserted(() -> assertThat(aiUsageEvents).hasSize(1));

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertThat(aiUsageEvent.context()).isEqualTo(createContext(AiUsageSource.AI_HUB));
        assertThat(aiUsageEvent.inputTokens()).isEqualTo(100);
        assertThat(aiUsageEvent.outputTokens()).isEqualTo(25);
    }

    @Test
    void testCancelledStreamIsRecorded() {
        when(chatModel.stream(any(Prompt.class))).thenReturn(
            Flux.concat(Flux.just(createChatResponse(new DefaultUsage(100, 1, 101))), Flux.never()));

        AiUsageRecordingChatModel.of(chatModel, "openAi")
            .stream(PROMPT)
            .take(1)
            .blockLast();

        assertThat(aiUsageEvents).hasSize(1);
    }

    @Test
    void testCapturedContextIsUsedWhenTheCallRunsOutsideOfIt() {
        when(chatModel.call(any(Prompt.class))).thenReturn(createChatResponse(new DefaultUsage(1, 1, 2)));

        AiUsageContext aiUsageContext = createContext(AiUsageSource.WORKFLOW).withComponentName("mistral");

        ChatModel recordingChatModel = AiUsageContextHolder.callWith(
            aiUsageContext, () -> AiUsageRecordingChatModel.ofCurrentContext(chatModel, null));

        recordingChatModel.call(PROMPT);

        assertThat(aiUsageEvents).hasSize(1);

        AiUsageEvent aiUsageEvent = aiUsageEvents.getFirst();

        assertThat(aiUsageEvent.context()).isEqualTo(aiUsageContext);
        assertThat(aiUsageEvent.provider()).isEqualTo("mistral");
    }

    @Test
    void testAChatModelIsNotWrappedTwice() {
        ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

        assertThat(AiUsageRecordingChatModel.of(recordingChatModel, "openAi")).isSameAs(recordingChatModel);
        assertThat(AiUsageRecordingChatModel.ofCurrentContext(recordingChatModel, null)).isSameAs(recordingChatModel);
    }

    @Test
    void testAFailingListenerDoesNotFailTheCall() {
        when(chatModel.call(any(Prompt.class))).thenReturn(createChatResponse(new DefaultUsage(1, 1, 2)));

        AiUsageEventListener failingAiUsageEventListener = aiUsageEvent -> {
            throw new IllegalStateException("failed");
        };

        AiUsageEventPublisher.addListener(failingAiUsageEventListener);

        try {
            ChatModel recordingChatModel = AiUsageRecordingChatModel.of(chatModel, "openAi");

            assertThat(recordingChatModel.call(PROMPT)).isNotNull();
        } finally {
            AiUsageEventPublisher.removeListener(failingAiUsageEventListener);
        }
    }

    private static ChatResponse createChatResponse(Usage usage) {
        return new ChatResponse(
            List.of(new Generation(new AssistantMessage("hi"))),
            ChatResponseMetadata.builder()
                .model("response-model")
                .usage(usage)
                .build());
    }

    private static AiUsageContext createContext(AiUsageSource aiUsageSource) {
        return AiUsageContext.builder(aiUsageSource)
            .userId(7L)
            .workspaceId(3L)
            .build();
    }

    private static Usage createUnreadableUsage() {
        Usage usage = mock(Usage.class);

        when(usage.getPromptTokens()).thenThrow(new IllegalStateException("unreadable"));

        return usage;
    }
}
