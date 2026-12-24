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

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.session.store.LegacySessionEvents.LegacySessionEvent;
import org.springframework.ai.session.support.SessionEventCodec;
import org.springframework.ai.session.support.SessionEventCodec.EncodedEvent;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
})
public record StoredSession(
    String id, long createdAtEpochMilli, @Nullable Long expiresAtEpochMilli, Map<String, Object> metadata, long version,
    long revision, List<StoredEvent> events) {

    /**
     * How many events that a compaction removed from the prompt a document keeps.
     */
    public static final int DEFAULT_MAX_ARCHIVED_EVENTS = 1000;

    private static final JsonMapper DEFAULT_JSON_MAPPER = JsonMapper.builder()
        .build();

    public StoredSession {
        Objects.requireNonNull(id, "id must not be null");

        if (version < 0) {
            throw new IllegalArgumentException("version must not be negative");
        }

        if (revision < 0) {
            throw new IllegalArgumentException("revision must not be negative");
        }

        metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(metadata));
        events = events == null ? List.of() : List.copyOf(events);

        for (StoredEvent event : events) {
            if (!id.equals(event.sessionId())) {
                throw new IllegalArgumentException(
                    "Event session id " + event.sessionId() + " does not match the stored session id " + id);
            }
        }
    }

    /**
     * Reads a document. A document written before Spring AI 2.1 has a {@code userId}, which becomes the
     * {@link SessionAttributes#PRINCIPAL_NAME} metadata entry, and events in the format that
     * {@link LegacySessionEvents} converts.
     */
    @JsonCreator
    static StoredSession fromDocument(
        @JsonProperty("id") String id, @JsonProperty("userId") @Nullable String userId,
        @JsonProperty("createdAtEpochMilli") Long createdAtEpochMilli,
        @JsonProperty("expiresAtEpochMilli") @Nullable Long expiresAtEpochMilli,
        @JsonProperty("metadata") @Nullable Map<String, Object> metadata, @JsonProperty("version") long version,
        @JsonProperty("revision") @Nullable Long revision,
        @JsonProperty("events") @Nullable List<EventDocument> eventDocuments) {

        Objects.requireNonNull(createdAtEpochMilli, "createdAtEpochMilli must not be null");

        Map<String, Object> sessionMetadata = metadata == null ? new HashMap<>() : new HashMap<>(metadata);

        if (userId != null) {
            sessionMetadata.putIfAbsent(SessionAttributes.PRINCIPAL_NAME, userId);
        }

        return new StoredSession(
            id, createdAtEpochMilli, expiresAtEpochMilli, sessionMetadata, version, revision == null ? 0L : revision,
            toStoredEvents(eventDocuments == null ? List.of() : eventDocuments));
    }

    public static StoredSession fromSession(Session session, long version, List<StoredEvent> events) {
        Instant createdAt = session.createdAt();
        Instant expiresAt = session.expiresAt();

        return new StoredSession(
            session.id(), createdAt.toEpochMilli(), expiresAt != null ? expiresAt.toEpochMilli() : null,
            session.metadata(), version, 0L, events);
    }

    public StoredSession withSession(Session session) {
        if (!id.equals(session.id())) {
            throw new IllegalArgumentException(
                "Session id " + session.id() + " does not match the stored session id " + id);
        }

        Instant expiresAt = session.expiresAt();

        return new StoredSession(
            id, createdAtEpochMilli, expiresAt != null ? expiresAt.toEpochMilli() : null, session.metadata(), version,
            revision + 1, events);
    }

    /**
     * Appends the events in order and advances the version once.
     */
    public StoredSession appendEvents(List<StoredEvent> newEvents, int maxArchivedEvents) {
        Objects.requireNonNull(newEvents, "newEvents must not be null");

        List<StoredEvent> appendedEvents = new ArrayList<>(events);

        appendedEvents.addAll(newEvents);

        return new StoredSession(
            id, createdAtEpochMilli, expiresAtEpochMilli, metadata, version + 1, revision + 1,
            pruneArchivedEvents(appendedEvents, maxArchivedEvents));
    }

    public boolean isExpired(Instant before) {
        return expiresAtEpochMilli != null && expiresAtEpochMilli < before.toEpochMilli();
    }

    public boolean containsEvent(String eventId) {
        for (StoredEvent event : events) {
            if (eventId.equals(event.id())) {
                return true;
            }
        }

        return false;
    }

    public List<SessionEvent> toEvents(SessionEventCodec sessionEventCodec) {
        List<SessionEvent> sessionEvents = new ArrayList<>();

        for (StoredEvent event : events) {
            sessionEvents.add(event.toEvent(sessionEventCodec));
        }

        return sessionEvents;
    }

    public Session toSession() {
        Session.Builder builder = Session.builder()
            .id(id)
            .createdAt(Instant.ofEpochMilli(createdAtEpochMilli))
            .metadata(metadata);

        if (expiresAtEpochMilli != null) {
            builder.expiresAt(Instant.ofEpochMilli(expiresAtEpochMilli));
        }

        return builder.build();
    }

    private static List<StoredEvent> toStoredEvents(List<EventDocument> eventDocuments) {
        List<StoredEvent> storedEvents = new ArrayList<>();
        List<LegacySessionEvent> legacyEvents = new ArrayList<>();

        for (EventDocument eventDocument : eventDocuments) {
            if (eventDocument.payload() == null) {
                legacyEvents.add(eventDocument.toLegacySessionEvent());
            } else {
                storedEvents.add(eventDocument.toStoredEvent());
            }
        }

        if (legacyEvents.isEmpty()) {
            return storedEvents;
        }

        if (!storedEvents.isEmpty()) {
            throw new IllegalArgumentException("Events " + storedEvents.getFirst()
                .id() + " and "
                + legacyEvents.getFirst()
                    .id()
                + " of one session are stored in different formats");
        }

        SessionEventCodec sessionEventCodec = new SessionEventCodec(DEFAULT_JSON_MAPPER);

        for (SessionEvent sessionEvent : LegacySessionEvents.toSessionEvents(legacyEvents, DEFAULT_JSON_MAPPER)) {
            storedEvents.add(StoredEvent.fromEvent(sessionEvent, sessionEventCodec));
        }

        return storedEvents;
    }

    /**
     * Drops the oldest events outside the active view, and with them every compaction event that a later one replaced.
     */
    private static List<StoredEvent> pruneArchivedEvents(List<StoredEvent> events, int maxArchivedEvents) {
        if (maxArchivedEvents < 0) {
            throw new IllegalArgumentException("maxArchivedEvents must not be negative");
        }

        int boundaryIndex = findNewestBoundaryIndex(events);

        if (boundaryIndex < 0) {
            return events;
        }

        Set<String> activeEventIds = getActiveEventIds(events, boundaryIndex);

        int archivedEventsToDrop = -maxArchivedEvents;

        for (StoredEvent event : events) {
            if (!event.isCompaction() && !activeEventIds.contains(event.id())) {
                archivedEventsToDrop++;
            }
        }

        if (archivedEventsToDrop <= 0) {
            return events;
        }

        List<StoredEvent> keptEvents = new ArrayList<>();

        for (StoredEvent event : events) {
            if (!activeEventIds.contains(event.id())) {
                if (event.isCompaction()) {
                    continue;
                }

                if (archivedEventsToDrop > 0) {
                    archivedEventsToDrop--;

                    continue;
                }
            }

            keptEvents.add(event);
        }

        return keptEvents;
    }

    private static int findNewestBoundaryIndex(List<StoredEvent> events) {
        for (int i = events.size() - 1; i >= 0; i--) {
            StoredEvent event = events.get(i);

            if (event.isCompaction()) {
                return i;
            }
        }

        return -1;
    }

    private static Set<String> getActiveEventIds(List<StoredEvent> events, int boundaryIndex) {
        StoredEvent boundaryEvent = events.get(boundaryIndex);

        CompactionBoundary compactionBoundary = CompactionBoundary.from(
            boundaryEvent.toEvent(new SessionEventCodec(DEFAULT_JSON_MAPPER)));

        Set<String> activeEventIds = new HashSet<>();

        activeEventIds.addAll(compactionBoundary.pinnedEventIds());
        activeEventIds.addAll(compactionBoundary.summaryEventIds());
        activeEventIds.addAll(compactionBoundary.preservedEventIds());

        for (StoredEvent event : events.subList(boundaryIndex, events.size())) {
            activeEventIds.add(event.id());
        }

        return activeEventIds;
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record StoredEvent(
        String id, String sessionId, long timestampEpochMilli, int timestampNanoOfMilli, String type,
        @Nullable MessageType messageType, @Nullable String messageContent, String payload,
        Map<String, Object> metadata) {

        private static final int NANOS_PER_MILLI = 1_000_000;

        public StoredEvent {
            Objects.requireNonNull(id, "id must not be null");
            Objects.requireNonNull(sessionId, "sessionId must not be null");
            Objects.requireNonNull(type, "type must not be null");
            Objects.requireNonNull(payload, "payload must not be null");

            if (EventType.MESSAGE.name()
                .equals(type)) {

                Objects.requireNonNull(messageType, "messageType must not be null for " + type + " events");
            }

            metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(metadata));
        }

        public static StoredEvent fromEvent(SessionEvent event, SessionEventCodec sessionEventCodec) {
            EncodedEvent encodedEvent = sessionEventCodec.encode(event);
            EventType eventType = encodedEvent.type();
            Instant timestamp = event.getTimestamp();

            return new StoredEvent(
                event.getId(), event.getSessionId(), timestamp.toEpochMilli(),
                timestamp.getNano() % NANOS_PER_MILLI, eventType.name(), encodedEvent.messageType(),
                encodedEvent.text(), encodedEvent.payload(), event.getMetadata());
        }

        public SessionEvent toEvent(SessionEventCodec sessionEventCodec) {
            EncodedEvent encodedEvent = new EncodedEvent(EventType.of(type), messageType, messageContent, payload);

            return sessionEventCodec.decode(encodedEvent)
                .id(id)
                .sessionId(sessionId)
                .timestamp(
                    Instant.ofEpochMilli(timestampEpochMilli)
                        .plusNanos(timestampNanoOfMilli))
                .metadata(metadata)
                .build();
        }

        private boolean isCompaction() {
            return EventType.COMPACTION.name()
                .equals(type);
        }
    }

    /**
     * The JSON of an event in either format: {@code messageData}, {@code synthetic} and {@code archived} are only
     * present in documents written before Spring AI 2.1, {@code type} and {@code payload} only in later ones.
     */
    record EventDocument(
        String id, String sessionId, long timestampEpochMilli, @Nullable Integer timestampNanoOfMilli,
        @Nullable String type, @Nullable MessageType messageType, @Nullable String messageContent,
        @Nullable String payload,
        @Nullable Map<String, Object> metadata, @Nullable String messageData, @Nullable Boolean synthetic,
        @Nullable Boolean archived) {

        LegacySessionEvent toLegacySessionEvent() {
            if (messageType == MessageType.USER || messageType == MessageType.SYSTEM) {
                Objects.requireNonNull(
                    messageContent, "messageContent must not be null for " + messageType + " events");
            }

            return new LegacySessionEvent(
                id, sessionId, Instant.ofEpochMilli(timestampEpochMilli), messageType, messageContent, messageData,
                Boolean.TRUE.equals(synthetic), Boolean.TRUE.equals(archived), metadata);
        }

        StoredEvent toStoredEvent() {
            return new StoredEvent(
                id, sessionId, timestampEpochMilli, timestampNanoOfMilli == null ? 0 : timestampNanoOfMilli, type,
                messageType, messageContent, payload, metadata);
        }
    }

    public static List<StoredEvent> toStoredEvents(
        List<SessionEvent> events, SessionEventCodec sessionEventCodec) {

        List<StoredEvent> storedEvents = new ArrayList<>();

        for (SessionEvent event : events) {
            storedEvents.add(StoredEvent.fromEvent(event, sessionEventCodec));
        }

        return storedEvents;
    }
}
