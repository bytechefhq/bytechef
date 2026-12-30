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

package com.bytechef.component.ai.agent.chat.memory.session.compaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionRequest;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;

/**
 * @author Ivica Cardic
 */
class ChatClientSummarizerTest {

    @Test
    void testCompactionReplacesTheOldEventsWithTheSummaryOfTheModel() {
        ChatModel chatModel = createChatModel();

        when(chatModel.call(any(Prompt.class))).thenReturn(
            new ChatResponse(List.of(new Generation(new AssistantMessage("They greeted each other")))));

        CompactionResult compactionResult = compact(chatModel);

        assertThat(compactionResult.toString()).contains("They greeted each other");
    }

    @Test
    void testAFailedModelCallIsThrown() {
        IllegalStateException modelFailure = new IllegalStateException("401 Unauthorized: invalid api key");

        ChatModel chatModel = createChatModel();

        when(chatModel.call(any(Prompt.class))).thenThrow(modelFailure);

        assertThatThrownBy(() -> compact(chatModel)).isSameAs(modelFailure);
    }

    private static ChatModel createChatModel() {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.getOptions()).thenReturn(
            ChatOptions.builder()
                .build());

        return chatModel;
    }

    private static CompactionResult compact(ChatModel chatModel) {
        ChatClient chatClient = ChatClient.create(chatModel);

        WindowCompactionStrategy windowCompactionStrategy = WindowCompactionStrategy.builder()
            .lastEvents(2)
            .summarizer(new ChatClientSummarizer(chatClient, 0))
            .build();

        Session session = Session.builder()
            .id("session-1")
            .createdAt(Instant.now())
            .build();

        List<SessionEvent> events = List.of(
            sessionEvent(new UserMessage("hello")), sessionEvent(new AssistantMessage("hi")),
            sessionEvent(new UserMessage("question")), sessionEvent(new AssistantMessage("answer")));

        return windowCompactionStrategy.compact(CompactionRequest.of(session, events));
    }

    private static SessionEvent sessionEvent(Message message) {
        return SessionEvent.builder()
            .sessionId("session-1")
            .message(message)
            .build();
    }
}
