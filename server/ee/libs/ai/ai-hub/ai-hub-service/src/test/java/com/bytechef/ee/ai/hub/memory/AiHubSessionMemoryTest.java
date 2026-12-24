/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubSessionMemoryTest {

    private static final String SESSION_ID = "thread-1";
    private static final String USER_MESSAGE_ID = "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed";

    private AiHubSessionMemory aiHubSessionMemory;

    @BeforeEach
    void setUp() {
        aiHubSessionMemory = new AiHubSessionMemory(InMemorySessionRepository.builder()
            .build(), null);

        aiHubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(SESSION_ID)
                .metadata(SessionAttributes.PRINCIPAL_NAME, AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    @Test
    void testStoresANewUserMessageUnderItsAgUiMessageId() {
        SessionEvent storedEvent = store(USER_MESSAGE_ID, new UserMessage("Now rename it"));

        assertThat(storedEvent.getId()).isEqualTo(USER_MESSAGE_ID);
        assertThat(storedEvent.getMessage()).isEqualTo(new UserMessage("Now rename it"));
    }

    @Test
    void testLeavesOutTheSameMessageSentAgain() {
        append(new UserMessage("Now rename it"), false);

        ChatClientRequest preparedRequest = aiHubSessionMemory.prepareRequest(
            request(USER_MESSAGE_ID, new UserMessage("Now rename it")));

        assertThat(preparedRequest.prompt()
            .getInstructions()).isEmpty();
    }

    @Test
    void testStoresAMessageSentUnderATruncatedIdAsANewRow() {
        append(new UserMessage("Now rename it"), true);

        SessionEvent storedEvent = store(USER_MESSAGE_ID, new UserMessage("Now rename it"));

        assertThat(storedEvent.getId()).isNotEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresADifferentTextSentUnderAStoredIdAsANewRow() {
        append(new UserMessage("Now rename it"), false);

        SessionEvent storedEvent = store(USER_MESSAGE_ID, new UserMessage("Now delete it"));

        assertThat(storedEvent.getId()).isNotEqualTo(USER_MESSAGE_ID);
        assertThat(storedEvent.getMessage()).isEqualTo(new UserMessage("Now delete it"));
    }

    @Test
    void testStoresAUserMessageWhoseIdIsNotAUuidUnderARandomId() {
        SessionEvent storedEvent = store("message-1", new UserMessage("Now rename it"));

        assertThat(storedEvent.getId()).isNotEqualTo("message-1");
        assertThat(UUID.fromString(storedEvent.getId())).isNotNull();
    }

    @Test
    void testStoresAToolResponseUnderARandomId() {
        Message toolResponse = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "listConnections", "[]")))
            .build();

        SessionEvent storedEvent = store(USER_MESSAGE_ID, toolResponse);

        assertThat(storedEvent.getId()).isNotEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresTheContextResourcesOnANewUserMessage() {
        List<Map<String, String>> resources = List.of(Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring"));

        SessionEvent storedEvent = store(
            request(
                Map.of(
                    ChatMemory.CONVERSATION_ID, SESSION_ID, AiHubSessionMemory.USER_MESSAGE_ID_PARAM, USER_MESSAGE_ID,
                    AiHubSessionMemory.USER_MESSAGE_RESOURCES_PARAM, resources),
                new UserMessage("Rename this")));

        assertThat(storedEvent.getMetadata())
            .containsEntry(AiHubSessionMemory.REFERENCED_RESOURCES_METADATA_KEY, resources);
        assertThat(storedEvent.getMessage()).isEqualTo(new UserMessage("Rename this"));
    }

    @Test
    void testStoresNoResourcesOnAUserMessageSentWithoutContext() {
        SessionEvent storedEvent = store(USER_MESSAGE_ID, new UserMessage("Rename this"));

        assertThat(storedEvent.getMetadata())
            .doesNotContainKey(AiHubSessionMemory.REFERENCED_RESOURCES_METADATA_KEY);
    }

    @Test
    void testCreatesTheSessionOfANewChatForTheAiHubUser() {
        ChatClientRequest request = request(
            Map.of(ChatMemory.CONVERSATION_ID, "thread-2", AiHubSessionMemory.USER_MESSAGE_ID_PARAM, USER_MESSAGE_ID),
            new UserMessage("Rename this"));

        aiHubSessionMemory.createSessionMemoryAdvisor()
            .before(aiHubSessionMemory.prepareRequest(request), mock(AdvisorChain.class));

        Session session = aiHubSessionMemory.sessionService()
            .findById("thread-2");

        assertThat(session).isNotNull();
        assertThat(SessionAttributes.principalName(session)).isEqualTo(AiHubSessionMemory.SESSION_USER_ID);
    }

    private SessionEvent store(String userMessageId, Message message) {
        return store(request(userMessageId, message));
    }

    private SessionEvent store(ChatClientRequest request) {
        aiHubSessionMemory.createSessionMemoryAdvisor()
            .before(aiHubSessionMemory.prepareRequest(request), mock(AdvisorChain.class));

        List<SessionEvent> events = aiHubSessionMemory.sessionService()
            .getEvents(SESSION_ID, EventFilter.all());

        return events.getLast();
    }

    private void append(Message message, boolean archived) {
        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(USER_MESSAGE_ID)
                .sessionId(SESSION_ID)
                .message(message)
                .build());

        if (archived) {
            aiHubSessionMemory.sessionService()
                .appendEvent(compactionEvent(SESSION_ID, List.of()));
        }
    }

    private static ChatClientRequest request(String userMessageId, Message message) {
        return request(
            Map.of(ChatMemory.CONVERSATION_ID, SESSION_ID, AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId),
            message);
    }

    private static ChatClientRequest request(Map<String, Object> context, Message message) {
        return ChatClientRequest.builder()
            .prompt(new Prompt(List.of(message)))
            .context(context)
            .build();
    }

    private static SessionEvent compactionEvent(String sessionId, List<String> preservedEventIds) {
        CompactionBoundary compactionBoundary = new CompactionBoundary(
            String.valueOf(UUID.randomUUID()), List.of(), List.of(), preservedEventIds, 1, 0, "test");

        return SessionEvent.builder()
            .id(compactionBoundary.id())
            .sessionId(sessionId)
            .type(EventType.COMPACTION)
            .payload(compactionBoundary.toPayload())
            .build();
    }
}
