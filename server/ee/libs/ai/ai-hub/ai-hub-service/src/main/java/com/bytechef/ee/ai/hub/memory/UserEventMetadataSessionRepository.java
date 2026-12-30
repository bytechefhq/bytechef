/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;

/**
 * Stores a user message that {@link #withEventAttributes} marked under the marked event id and with the marked event
 * metadata, since the session memory advisor generates the id itself. The marks are not stored with the message.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
final class UserEventMetadataSessionRepository implements SessionRepository {

    private static final String EVENT_ID_MESSAGE_METADATA_KEY = "aiHubEventId";
    private static final String EVENT_METADATA_MESSAGE_METADATA_KEY = "aiHubEventMetadata";

    private final SessionRepository delegate;

    UserEventMetadataSessionRepository(SessionRepository delegate) {
        this.delegate = delegate;
    }

    @Override
    public Session save(Session session) {
        return delegate.save(session);
    }

    @Override
    public boolean saveIfAbsent(Session session) {
        return delegate.saveIfAbsent(session);
    }

    @Override
    public @Nullable Session findById(String sessionId) {
        return delegate.findById(sessionId);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        return delegate.findByMetadata(name, value);
    }

    @Override
    public void delete(String sessionId) {
        delegate.delete(sessionId);
    }

    @Override
    public int deleteExpiredSessions(Instant now) {
        return delegate.deleteExpiredSessions(now);
    }

    static UserMessage withEventAttributes(
        UserMessage userMessage, String eventId, Map<String, Object> eventMetadata) {

        Map<String, Object> messageMetadata = new HashMap<>(userMessage.getMetadata());

        messageMetadata.put(EVENT_ID_MESSAGE_METADATA_KEY, eventId);
        messageMetadata.put(EVENT_METADATA_MESSAGE_METADATA_KEY, eventMetadata);

        return userMessage.mutate()
            .metadata(messageMetadata)
            .build();
    }

    @Override
    public void appendEvent(SessionEvent event) {
        delegate.appendEvent(applyEventAttributes(event));
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        return delegate.appendEvents(sessionId, events, expectedVersion);
    }

    @Override
    public long getEventVersion(String sessionId) {
        return delegate.getEventVersion(sessionId);
    }

    @Override
    public List<SessionEvent> findEvents(String sessionId, EventFilter eventFilter) {
        return delegate.findEvents(sessionId, eventFilter);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, EventQuery query) {
        return delegate.searchEvents(sessionId, query);
    }

    private static SessionEvent applyEventAttributes(SessionEvent event) {
        if (!event.hasMessage() || !(event.getMessage() instanceof UserMessage userMessage)) {
            return event;
        }

        Map<String, Object> messageMetadata = new HashMap<>(userMessage.getMetadata());

        if (!(messageMetadata.remove(EVENT_ID_MESSAGE_METADATA_KEY) instanceof String eventId)) {
            return event;
        }

        Map<String, Object> eventMetadata = new HashMap<>(event.getMetadata());

        if (messageMetadata.remove(EVENT_METADATA_MESSAGE_METADATA_KEY) instanceof Map<?, ?> markedEventMetadata) {
            markedEventMetadata.forEach((key, value) -> eventMetadata.put(String.valueOf(key), value));
        }

        return SessionEvent.builder()
            .id(eventId)
            .sessionId(event.getSessionId())
            .timestamp(event.getTimestamp())
            .type(event.getType())
            .message(
                userMessage.mutate()
                    .metadata(messageMetadata)
                    .build())
            .payload(event.getPayload())
            .metadata(eventMetadata)
            .build();
    }
}
