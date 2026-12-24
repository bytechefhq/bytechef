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

package org.springframework.ai.session.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.session.store.StoredSession.StoredEvent;
import org.springframework.ai.session.support.SessionEventCodec;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "RV_RETURN_VALUE_IGNORED_INFERRED", "VA_FORMAT_STRING_USES_NEWLINE"
})
class StoredSessionTest {

    private static final int MAX_ARCHIVED_EVENTS = StoredSession.DEFAULT_MAX_ARCHIVED_EVENTS;

    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();
    private final SessionEventCodec sessionEventCodec = new SessionEventCodec(jsonMapper);

    @Test
    void testEveryWriteIncrementsTheRevision() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 0L, List.of());

        StoredSession resavedSession = storedSession.withSession(newSession());
        StoredSession appendedSession = resavedSession.appendEvents(
            List.of(newStoredEvent("event-1"), newStoredEvent("event-2")), MAX_ARCHIVED_EVENTS);

        assertEquals(0L, storedSession.revision());
        assertEquals(1L, resavedSession.revision());
        assertEquals(0L, resavedSession.version());
        assertEquals(2L, appendedSession.revision());
        assertEquals(1L, appendedSession.version());
    }

    @Test
    void testAppendEventsAddsTheEventsAfterExistingEvents() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 4L, List.of(newStoredEvent("event-1")));

        StoredSession appendedSession = storedSession.appendEvents(
            List.of(newStoredEvent("event-2"), newStoredEvent("event-3")), MAX_ARCHIVED_EVENTS);

        assertEquals(List.of("event-1", "event-2", "event-3"), eventIds(appendedSession));
        assertEquals(5L, appendedSession.version());
        assertEquals(List.of("event-1"), eventIds(storedSession));
    }

    @Test
    void testRejectsEventOfAnotherSession() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 0L, List.of());

        StoredEvent foreignEvent = StoredEvent.fromEvent(
            SessionEvent.builder()
                .sessionId("session-2")
                .message(new UserMessage("hello"))
                .build(),
            sessionEventCodec);

        assertThrows(
            IllegalArgumentException.class,
            () -> storedSession.appendEvents(List.of(foreignEvent), MAX_ARCHIVED_EVENTS));
        assertThrows(
            IllegalArgumentException.class,
            () -> new StoredSession("session-1", 1L, null, Map.of(), 0L, 0L, List.of(foreignEvent)));
    }

    @Test
    void testDocumentRoundTripKeepsSessionAndEvents() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 0L, List.of())
            .appendEvents(
                List.of(newStoredEvent("event-1"), newCompactionEvent("compaction-1"), newStoredEvent("event-2")),
                MAX_ARCHIVED_EVENTS);

        String json = jsonMapper.writeValueAsString(storedSession);

        assertEquals(storedSession, jsonMapper.readValue(json, StoredSession.class));
    }

    @Test
    void testReadsUserIdOfALegacyDocumentAsPrincipalName() {
        StoredSession storedSession = readLegacyDocument("");

        assertEquals("user-1", SessionAttributes.principalName(storedSession.toSession()));
        assertEquals(3L, storedSession.version());
        assertEquals(0L, storedSession.revision());
    }

    @Test
    void testReadsLegacyMessagesOfEveryType() {
        StoredSession storedSession = readLegacyDocument(
            """
                {"id":"event-1","sessionId":"session-1","timestampEpochMilli":2,"messageType":"USER",
                 "messageContent":"hi","messageData":null,"synthetic":false,"archived":false,"metadata":{"key":"value"}},
                {"id":"event-2","sessionId":"session-1","timestampEpochMilli":3,"messageType":"ASSISTANT",
                 "messageContent":"","synthetic":false,"archived":false,"metadata":{},
                 "messageData":"[{\\"id\\":\\"call-1\\",\\"type\\":\\"function\\",\\"name\\":\\"tool\\",\\"arguments\\":\\"{}\\"}]"},
                {"id":"event-3","sessionId":"session-1","timestampEpochMilli":4,"messageType":"TOOL",
                 "messageContent":null,"synthetic":false,"archived":false,"metadata":{},
                 "messageData":"[{\\"id\\":\\"call-1\\",\\"name\\":\\"tool\\",\\"responseData\\":\\"{}\\"}]"},
                {"id":"event-4","sessionId":"session-1","timestampEpochMilli":5,"messageType":"ASSISTANT",
                 "messageContent":"done","messageData":null,"synthetic":true,"archived":false,"metadata":{}}""");

        List<SessionEvent> sessionEvents = storedSession.toEvents(sessionEventCodec);

        assertEquals(4, sessionEvents.size());

        SessionEvent userEvent = sessionEvents.get(0);

        assertEquals(new UserMessage("hi"), userEvent.getMessage());
        assertEquals(Map.of("key", "value"), userEvent.getMetadata());
        assertEquals(Instant.ofEpochMilli(2), userEvent.getTimestamp());

        AssistantMessage toolCallMessage = assertInstanceOf(
            AssistantMessage.class, sessionEvents.get(1)
                .getMessage());

        assertEquals(
            List.of(new AssistantMessage.ToolCall("call-1", "function", "tool", "{}")),
            toolCallMessage.getToolCalls());

        ToolResponseMessage toolResponseMessage = assertInstanceOf(
            ToolResponseMessage.class, sessionEvents.get(2)
                .getMessage());

        assertEquals(
            List.of(new ToolResponseMessage.ToolResponse("call-1", "tool", "{}")), toolResponseMessage.getResponses());
        assertTrue(sessionEvents.get(3)
            .isSynthetic());
    }

    @Test
    void testArchivedEventsOfALegacyDocumentStayOutOfTheActiveView() {
        String eventDocuments = legacyUserEvent("event-1", true) + "," + legacyUserEvent("event-2", false) + "," +
            legacyUserEvent("event-3", true) + "," + legacyUserEvent("event-4", false);

        StoredSession storedSession = readLegacyDocument(eventDocuments);

        assertEquals(5, storedSession.events()
            .size());
        assertEquals(List.of("event-2", "event-4"), activeEventIds(storedSession));
        assertEquals(storedSession, readLegacyDocument(eventDocuments));

        StoredSession appendedSession = storedSession.appendEvents(
            List.of(newStoredEvent("event-5")), MAX_ARCHIVED_EVENTS);

        StoredSession rereadSession = jsonMapper.readValue(
            jsonMapper.writeValueAsString(appendedSession), StoredSession.class);

        assertEquals(List.of("event-2", "event-4", "event-5"), activeEventIds(rereadSession));
    }

    @Test
    void testUnreadableToolDataOfALegacyEventIsLeftOut() {
        StoredSession storedSession = readLegacyDocument("""
            {"id":"event-1","sessionId":"session-1","timestampEpochMilli":2,"messageType":"ASSISTANT",
             "messageContent":"hi","messageData":"not json","synthetic":false,"archived":false,"metadata":{}}""");

        SessionEvent sessionEvent = storedSession.toEvents(sessionEventCodec)
            .getFirst();

        assertEquals(new AssistantMessage("hi"), sessionEvent.getMessage());
    }

    @Test
    void testReadRejectsLegacyDocumentHoldingEventOfAnotherSession() {
        String eventDocument = legacyUserEvent("event-1", false).replace("session-1", "session-2");

        assertThrows(JacksonException.class, () -> readLegacyDocument(eventDocument));
    }

    @Test
    void testReadRejectsLegacyUserEventWithoutContent() {
        String eventDocument = legacyUserEvent("event-1", false).replace("\"hello\"", "null");

        assertThrows(JacksonException.class, () -> readLegacyDocument(eventDocument));
    }

    @Test
    void testWithSessionRejectsSessionWithDifferentId() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 0L, List.of());

        Session otherSession = Session.builder()
            .id("session-2")
            .createdAt(Instant.now())
            .build();

        assertThrows(IllegalArgumentException.class, () -> storedSession.withSession(otherSession));
    }

    @Test
    void testAppendEventsPrunesTheOldestArchivedEventsAndReplacedCompactionEvents() {
        StoredSession storedSession = StoredSession.fromSession(
            newSession(), 7L,
            List.of(
                newStoredEvent("event-1"), newStoredEvent("event-2"), newCompactionEvent("compaction-1", "event-2"),
                newStoredEvent("event-3"), newStoredEvent("event-4")));

        StoredSession compactedSession = storedSession.appendEvents(
            List.of(newCompactionEvent("compaction-2", "event-2"), newStoredEvent("event-5")), 2);

        assertEquals(
            List.of("event-2", "event-3", "event-4", "compaction-2", "event-5"), eventIds(compactedSession));
        assertEquals(List.of("event-2", "event-5"), activeEventIds(compactedSession));
        assertEquals(8L, compactedSession.version());
        assertEquals(storedSession.revision() + 1, compactedSession.revision());
    }

    @Test
    void testAppendEventsWithZeroArchivedEventLimitKeepsOnlyActiveEvents() {
        StoredSession storedSession = StoredSession.fromSession(
            newSession(), 0L, List.of(newStoredEvent("event-1"), newStoredEvent("event-2")));

        StoredSession compactedSession = storedSession.appendEvents(
            List.of(newCompactionEvent("compaction-1", "event-2")), 0);

        assertEquals(List.of("event-2", "compaction-1"), eventIds(compactedSession));

        StoredSession appendedSession = compactedSession.appendEvents(List.of(newStoredEvent("event-3")), 0);

        assertEquals(List.of("event-2", "compaction-1", "event-3"), eventIds(appendedSession));
        assertEquals(2L, appendedSession.version());
    }

    @Test
    void testAppendEventsKeepsEverythingUnderTheArchivedEventLimit() {
        StoredSession storedSession = StoredSession.fromSession(newSession(), 0L, List.of(newStoredEvent("event-1")));

        StoredSession compactedSession = storedSession.appendEvents(List.of(newCompactionEvent("compaction-1")), 1);

        assertEquals(List.of("event-1", "compaction-1"), eventIds(compactedSession));
        assertThrows(IllegalArgumentException.class, () -> storedSession.appendEvents(List.of(), -1));
    }

    @Test
    void testStoredEventRejectsMissingRequiredFields() {
        String type = EventType.MESSAGE.name();

        assertThrows(
            NullPointerException.class,
            () -> new StoredEvent(null, "session-1", 1L, 0, type, null, "hello", "{}", Map.of()));
        assertThrows(
            NullPointerException.class,
            () -> new StoredEvent("event-1", null, 1L, 0, type, null, "hello", "{}", Map.of()));
        assertThrows(
            NullPointerException.class,
            () -> new StoredEvent("event-1", "session-1", 1L, 0, type, null, "hello", "{}", Map.of()));
    }

    @Test
    void testRejectsInvalidDocuments() {
        assertThrows(
            NullPointerException.class, () -> new StoredSession(null, 1L, null, Map.of(), 0L, 0L, List.of()));
        assertThrows(
            IllegalArgumentException.class,
            () -> new StoredSession("session-1", 1L, null, Map.of(), -1L, 0L, List.of()));
        assertThrows(
            IllegalArgumentException.class,
            () -> new StoredSession("session-1", 1L, null, Map.of(), 0L, -1L, List.of()));
    }

    @Test
    void testStoredEventOfACompactionHasNoMessage() {
        StoredEvent storedEvent = newCompactionEvent("compaction-1", "event-1");

        assertNull(storedEvent.messageType());
        assertNull(storedEvent.messageContent());

        CompactionBoundary compactionBoundary = CompactionBoundary.from(storedEvent.toEvent(sessionEventCodec));

        assertEquals(List.of("event-1"), compactionBoundary.preservedEventIds());
    }

    private List<String> activeEventIds(StoredSession storedSession) {
        return CompactionBoundary.project(storedSession.toEvents(sessionEventCodec))
            .stream()
            .map(SessionEvent::getId)
            .toList();
    }

    private StoredEvent newCompactionEvent(String eventId, String... preservedEventIds) {
        CompactionBoundary compactionBoundary = new CompactionBoundary(
            eventId, List.of(), List.of(), List.of(preservedEventIds), 1, 0, "test");

        return StoredEvent.fromEvent(
            SessionEvent.builder()
                .id(eventId)
                .sessionId("session-1")
                .type(EventType.COMPACTION)
                .payload(compactionBoundary.toPayload())
                .build(),
            sessionEventCodec);
    }

    private StoredEvent newStoredEvent(String eventId) {
        return StoredEvent.fromEvent(
            SessionEvent.builder()
                .id(eventId)
                .sessionId("session-1")
                .message(new UserMessage("hello"))
                .build(),
            sessionEventCodec);
    }

    private StoredSession readLegacyDocument(String eventDocuments) {
        String json = """
            {"id":"session-1","userId":"user-1","createdAtEpochMilli":1,"expiresAtEpochMilli":null,
             "metadata":{},"version":3,"events":[%s]}
            """.formatted(eventDocuments);

        return jsonMapper.readValue(json, StoredSession.class);
    }

    private static List<String> eventIds(StoredSession storedSession) {
        List<String> eventIds = new ArrayList<>();

        for (StoredEvent storedEvent : storedSession.events()) {
            eventIds.add(storedEvent.id());
        }

        return eventIds;
    }

    private static String legacyUserEvent(String eventId, boolean archived) {
        return """
            {"id":"%s","sessionId":"session-1","timestampEpochMilli":2,"messageType":"USER",
             "messageContent":"hello","messageData":null,"synthetic":false,"archived":%s,"metadata":{}}"""
            .formatted(eventId, archived);
    }

    private static Session newSession() {
        return Session.builder()
            .id("session-1")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .build();
    }
}
