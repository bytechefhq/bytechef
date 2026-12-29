/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionEvent;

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
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());
    }

    @Test
    void testStoresANewUserMessageUnderItsAgUiMessageId() {
        assertThat(aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), new UserMessage("Now rename it")))
            .isEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testReusesTheIdOfTheSameMessageSentAgain() {
        append(new UserMessage("Now rename it"), false);

        assertThat(aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), new UserMessage("Now rename it")))
            .isEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresAMessageSentUnderATruncatedIdAsANewRow() {
        append(new UserMessage("Now rename it"), true);

        assertThat(aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), new UserMessage("Now rename it")))
            .isNotEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresADifferentTextSentUnderAStoredIdAsANewRow() {
        append(new UserMessage("Now rename it"), false);

        assertThat(aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), new UserMessage("Now delete it")))
            .isNotEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresAUserMessageWhoseIdIsNotAUuidUnderARandomId() {
        String eventId = aiHubSessionMemory.requestEventId(request("message-1"), new UserMessage("Now rename it"));

        assertThat(eventId).isNotEqualTo("message-1");
        assertThat(UUID.fromString(eventId)).isNotNull();
    }

    @Test
    void testStoresAToolResponseUnderARandomId() {
        Message toolResponse = ToolResponseMessage.builder()
            .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "listConnections", "[]")))
            .build();

        assertThat(aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), toolResponse))
            .isNotEqualTo(USER_MESSAGE_ID);
    }

    @Test
    void testStoresTheContextResourcesOnANewUserMessage() {
        List<Map<String, String>> resources = List.of(Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring"));

        ChatClientRequest request = request(
            Map.of(
                ChatMemory.CONVERSATION_ID, SESSION_ID, AiHubSessionMemory.USER_MESSAGE_ID_PARAM, USER_MESSAGE_ID,
                AiHubSessionMemory.USER_MESSAGE_RESOURCES_PARAM, resources));

        String eventId = aiHubSessionMemory.requestEventId(request, new UserMessage("Rename this"));

        append(eventId, new UserMessage("Rename this"));

        assertThat(storedEvent().getMetadata())
            .containsEntry(AiHubSessionMemory.REFERENCED_RESOURCES_METADATA_KEY, resources);
    }

    @Test
    void testStoresNoResourcesOnAUserMessageSentWithoutContext() {
        String eventId = aiHubSessionMemory.requestEventId(request(USER_MESSAGE_ID), new UserMessage("Rename this"));

        append(eventId, new UserMessage("Rename this"));

        assertThat(storedEvent().getMetadata())
            .doesNotContainKey(AiHubSessionMemory.REFERENCED_RESOURCES_METADATA_KEY);
    }

    @Test
    void testStoresTheAuthorOnANewUserMessage() {
        String eventId = aiHubSessionMemory.requestEventId(authorRequest(2L, false), new UserMessage("Rename this"));

        append(eventId, new UserMessage("Rename this"));

        assertThat(AiHubSessionMemory.getAuthorUserId(storedEvent())).isEqualTo(2L);
        assertThat(AiHubSessionMemory.isSystemMessage(storedEvent())).isFalse();
    }

    @Test
    void testStoresTheRequesterOnASystemMessage() {
        String eventId = aiHubSessionMemory.requestEventId(authorRequest(2L, true), new UserMessage("Approved"));

        append(eventId, new UserMessage("Approved"));

        assertThat(AiHubSessionMemory.getAuthorUserId(storedEvent())).isNull();
        assertThat(AiHubSessionMemory.getRequestedByUserId(storedEvent())).isEqualTo(2L);
    }

    @Test
    void testForgedMessageIdDoesNotChangeTheAuthor() {
        append(aiHubSessionMemory.requestEventId(authorRequest(2L, false), new UserMessage("Same text")),
            new UserMessage("Same text"));

        ChatClientRequest forgedRequest = authorRequest(3L, false);

        assertThat(aiHubSessionMemory.isResentUserMessage(forgedRequest, new UserMessage("Same text"))).isFalse();

        String forgedEventId = aiHubSessionMemory.requestEventId(forgedRequest, new UserMessage("Same text"));

        assertThat(forgedEventId).isNotEqualTo(USER_MESSAGE_ID);

        append(forgedEventId, new UserMessage("Same text"));

        assertThat(storedEvents()).extracting(AiHubSessionMemory::getAuthorUserId)
            .containsExactly(2L, 3L);
    }

    @Test
    void testChatOwnerResendsAMessageOfAnotherAuthorWithoutTakingItOver() {
        for (boolean systemMessage : List.of(false, true)) {
            String text = "Message " + systemMessage;
            String userMessageId = UUID.randomUUID()
                .toString();

            append(
                aiHubSessionMemory.requestEventId(
                    authorRequest(userMessageId, 2L, systemMessage), new UserMessage(text)),
                new UserMessage(text));

            ChatClientRequest ownerRequest = authorRequest(userMessageId, 1L, false);

            assertThat(aiHubSessionMemory.isResentUserMessage(ownerRequest, new UserMessage(text))).isTrue();
            assertThat(aiHubSessionMemory.requestEventId(ownerRequest, new UserMessage(text)))
                .isEqualTo(userMessageId);
        }

        assertThat(storedEvents()).extracting(AiHubSessionMemory::getAuthorUserId)
            .containsExactly(2L, null);
        assertThat(storedEvents()).extracting(AiHubSessionMemory::getRequestedByUserId)
            .containsExactly(null, 2L);
    }

    @Test
    void testMessageWithoutAnAuthorBelongsToTheChatOwner() {
        append(new UserMessage("Same text"), false);

        assertThat(aiHubSessionMemory.isResentUserMessage(authorRequest(1L, false), new UserMessage("Same text")))
            .isTrue();
        assertThat(aiHubSessionMemory.isResentUserMessage(authorRequest(2L, false), new UserMessage("Same text")))
            .isFalse();
    }

    private static ChatClientRequest authorRequest(long authorUserId, boolean systemMessage) {
        return authorRequest(USER_MESSAGE_ID, authorUserId, systemMessage);
    }

    private static ChatClientRequest authorRequest(String userMessageId, long authorUserId, boolean systemMessage) {
        return request(
            Map.of(
                ChatMemory.CONVERSATION_ID, SESSION_ID, AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId,
                AiHubSessionMemory.USER_MESSAGE_AUTHOR_USER_ID_PARAM, authorUserId,
                AiHubSessionMemory.CHAT_OWNER_USER_ID_PARAM, 1L, AiHubSessionMemory.SYSTEM_MESSAGE_PARAM,
                systemMessage));
    }

    private void append(String eventId, Message message) {
        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(eventId)
                .sessionId(SESSION_ID)
                .message(message)
                .build());
    }

    private List<SessionEvent> storedEvents() {
        return aiHubSessionMemory.sessionService()
            .getEvents(SESSION_ID, EventFilter.all());
    }

    private SessionEvent storedEvent() {
        List<SessionEvent> events = storedEvents();

        return events.getFirst();
    }

    private void append(Message message, boolean archived) {
        aiHubSessionMemory.sessionService()
            .appendEvent(SessionEvent.builder()
                .id(USER_MESSAGE_ID)
                .sessionId(SESSION_ID)
                .message(message)
                .archived(archived)
                .build());
    }

    private static ChatClientRequest request(String userMessageId) {
        return request(
            Map.of(ChatMemory.CONVERSATION_ID, SESSION_ID, AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId));
    }

    private static ChatClientRequest request(Map<String, Object> context) {
        return ChatClientRequest.builder()
            .prompt(new Prompt(List.of()))
            .context(context)
            .build();
    }
}
