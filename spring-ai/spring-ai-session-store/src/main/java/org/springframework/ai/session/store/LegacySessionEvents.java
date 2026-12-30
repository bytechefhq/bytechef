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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converts events that the community Spring AI Session library (0.10.0 and earlier) stored to the events of the session
 * API that is part of Spring AI since 2.1. The library flagged the events that a compaction removed from the prompt as
 * archived; Spring AI appends a {@link EventType#COMPACTION} event that names the events that stay in the prompt.
 *
 * @author Ivica Cardic
 */
public final class LegacySessionEvents {

    private static final Logger log = LoggerFactory.getLogger(LegacySessionEvents.class);

    private static final String COMPACTION_STRATEGY = "legacy-archived-events";
    private static final TypeReference<List<ToolCall>> TOOL_CALL_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<ToolResponse>> TOOL_RESPONSE_LIST_TYPE = new TypeReference<>() {};

    private LegacySessionEvents() {
    }

    /**
     * Converts the whole log of one session, in log order. The result is the same on every call for the same log.
     */
    public static List<SessionEvent> toSessionEvents(List<LegacySessionEvent> legacyEvents, JsonMapper jsonMapper) {
        List<SessionEvent> sessionEvents = new ArrayList<>(legacyEvents.size() + 1);
        List<String> activeEventIds = new ArrayList<>();

        for (LegacySessionEvent legacyEvent : legacyEvents) {
            sessionEvents.add(toSessionEvent(legacyEvent, jsonMapper));

            if (!legacyEvent.archived()) {
                activeEventIds.add(legacyEvent.id());
            }
        }

        int archivedEventCount = legacyEvents.size() - activeEventIds.size();

        if (archivedEventCount > 0) {
            LegacySessionEvent lastLegacyEvent = legacyEvents.getLast();

            sessionEvents.add(
                toCompactionEvent(
                    lastLegacyEvent.sessionId(), lastLegacyEvent.timestamp(), activeEventIds, archivedEventCount));
        }

        return sessionEvents;
    }

    private static SessionEvent toCompactionEvent(
        String sessionId, Instant timestamp, List<String> activeEventIds, int archivedEventCount) {

        String name = COMPACTION_STRATEGY + ":" + sessionId;

        UUID uuid = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));

        CompactionBoundary compactionBoundary = new CompactionBoundary(
            uuid.toString(), List.of(), List.of(), activeEventIds, archivedEventCount, 0, COMPACTION_STRATEGY);

        return SessionEvent.builder()
            .id(compactionBoundary.id())
            .sessionId(sessionId)
            .timestamp(timestamp)
            .type(EventType.COMPACTION)
            .payload(compactionBoundary.toPayload())
            .metadata(SessionEvent.METADATA_COMPACTION_SOURCE, COMPACTION_STRATEGY)
            .build();
    }

    private static SessionEvent toSessionEvent(LegacySessionEvent legacyEvent, JsonMapper jsonMapper) {
        Map<String, Object> metadata = new HashMap<>(legacyEvent.metadata());

        if (legacyEvent.synthetic()) {
            metadata.put(SessionEvent.METADATA_SYNTHETIC, true);
        }

        return SessionEvent.builder()
            .id(legacyEvent.id())
            .sessionId(legacyEvent.sessionId())
            .timestamp(legacyEvent.timestamp())
            .message(toMessage(legacyEvent, jsonMapper))
            .metadata(metadata)
            .build();
    }

    private static Message toMessage(LegacySessionEvent legacyEvent, JsonMapper jsonMapper) {
        String messageContent = Objects.requireNonNullElse(legacyEvent.messageContent(), "");
        String messageData = legacyEvent.messageData();

        return switch (legacyEvent.messageType()) {
            case USER -> new UserMessage(messageContent);
            case SYSTEM -> new SystemMessage(messageContent);
            case ASSISTANT -> AssistantMessage.builder()
                .content(messageContent)
                .toolCalls(readList(messageData, TOOL_CALL_LIST_TYPE, jsonMapper))
                .build();
            case TOOL -> ToolResponseMessage.builder()
                .responses(readList(messageData, TOOL_RESPONSE_LIST_TYPE, jsonMapper))
                .build();
        };
    }

    private static <T> List<T> readList(
        @Nullable String json, TypeReference<List<T>> typeReference, JsonMapper jsonMapper) {

        if (json == null || json.isBlank()) {
            return List.of();
        }

        try {
            List<T> values = jsonMapper.readValue(json, typeReference);

            if (values == null) {
                return List.of();
            }

            return values.stream()
                .filter(Objects::nonNull)
                .toList();
        } catch (JacksonException jacksonException) {
            log.warn("Unreadable tool calls or tool responses of a stored message are left out", jacksonException);

            return List.of();
        }
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record LegacySessionEvent(
        String id, String sessionId, Instant timestamp, MessageType messageType, @Nullable String messageContent,
        @Nullable String messageData, boolean synthetic, boolean archived, Map<String, Object> metadata) {

        public LegacySessionEvent {
            Objects.requireNonNull(id, "id must not be null");
            Objects.requireNonNull(sessionId, "sessionId must not be null");
            Objects.requireNonNull(timestamp, "timestamp must not be null");
            Objects.requireNonNull(messageType, "messageType must not be null");

            // SessionEvent copies its metadata with Map.copyOf, which rejects null values
            Map<String, Object> nonNullMetadata = new HashMap<>();

            if (metadata != null) {
                metadata.forEach((key, value) -> {
                    if (value != null) {
                        nonNullMetadata.put(key, value);
                    }
                });
            }

            metadata = Collections.unmodifiableMap(nonNullMetadata);
        }
    }
}
