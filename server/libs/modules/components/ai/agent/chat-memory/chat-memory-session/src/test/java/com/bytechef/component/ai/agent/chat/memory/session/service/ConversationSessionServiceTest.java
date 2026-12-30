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

package com.bytechef.component.ai.agent.chat.memory.session.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.ai.agent.chat.memory.session.compaction.EventCountTrigger;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;

/**
 * @author Ivica Cardic
 */
class ConversationSessionServiceTest {

    private static final String SESSION_ID = "conversation-1";

    private SessionService delegate;

    @BeforeEach
    void beforeEach() {
        delegate = DefaultSessionService.builder()
            .sessionRepository(
                InMemorySessionRepository.builder()
                    .build())
            .build();
    }

    @Test
    void testCreateAssignsTheDefaultUser() {
        SessionService sessionService = new ConversationSessionService(delegate, "user-1", null, null);

        Session session = sessionService.create(CreateSessionRequest.builder()
            .id(SESSION_ID)
            .metadata(Map.of("title", "Leads"))
            .build());

        assertThat(SessionAttributes.principalName(session)).isEqualTo("user-1");
        assertThat(session.metadata()).containsEntry("title", "Leads");
        assertThat(session.expiresAt()).isNotNull();
    }

    @Test
    void testCreateKeepsTheUserOfTheRequest() {
        SessionService sessionService = new ConversationSessionService(delegate, "user-1", null, null);

        Session session = sessionService.create(CreateSessionRequest.builder()
            .id(SESSION_ID)
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-2")
            .build());

        assertThat(SessionAttributes.principalName(session)).isEqualTo("user-2");
    }

    @Test
    void testCompactsOnlyOnceTheReplyThatEndsTheTurnIsStored() {
        SessionService sessionService = createSessionService(
            WindowCompactionStrategy.builder()
                .lastEvents(2)
                .build());

        List<Message> toolLoopMessages = List.of(
            new UserMessage("first question"), new AssistantMessage("first answer"), new UserMessage("question"),
            AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "lookup", "{}")))
                .build(),
            ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "lookup", "found")))
                .build());

        sessionService.appendMessage(SESSION_ID, toolLoopMessages.getFirst());

        for (Message message : toolLoopMessages.subList(1, toolLoopMessages.size())) {
            delegate.appendMessage(SESSION_ID, message);
        }

        sessionService.appendMessage(SESSION_ID, toolLoopMessages.get(3));

        assertThat(sessionService.getActiveMessages(SESSION_ID)).hasSize(6);

        sessionService.appendMessage(SESSION_ID, new AssistantMessage("answer"));

        assertThat(sessionService.getActiveMessages(SESSION_ID)).hasSizeLessThan(6)
            .last()
            .extracting(Message::getText)
            .isEqualTo("answer");
    }

    @Test
    void testAFailedCompactionKeepsTheStoredReply() {
        SessionService sessionService = createSessionService(compactionRequest -> {
            throw new IllegalStateException("Model is unavailable");
        });

        sessionService.appendMessage(SESSION_ID, new UserMessage("question"));
        sessionService.appendMessage(SESSION_ID, new AssistantMessage("answer"));

        assertThat(sessionService.getActiveMessages(SESSION_ID)).extracting(Message::getText)
            .containsExactly("question", "answer");
    }

    private SessionService createSessionService(CompactionStrategy compactionStrategy) {
        SessionService sessionService = new ConversationSessionService(
            delegate, "user-1", new EventCountTrigger(1), compactionStrategy);

        sessionService.create(CreateSessionRequest.builder()
            .id(SESSION_ID)
            .build());

        return sessionService;
    }
}
