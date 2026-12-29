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
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionPlan;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class UserEventMetadataSessionRepository implements SessionRepository {

    private final SessionRepository delegate;
    private final Map<EventKey, Map<String, Object>> pendingMetadata = new ConcurrentHashMap<>();

    UserEventMetadataSessionRepository(SessionRepository delegate) {
        this.delegate = delegate;
    }

    void putPendingMetadata(String sessionId, String eventId, Map<String, Object> metadata) {
        pendingMetadata.put(new EventKey(sessionId, eventId), metadata);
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
    public List<Session> findByUserId(String userId) {
        return delegate.findByUserId(userId);
    }

    @Override
    public void delete(String sessionId) {
        delegate.delete(sessionId);
    }

    @Override
    public int deleteExpiredSessions(Instant now) {
        return delegate.deleteExpiredSessions(now);
    }

    @Override
    public void appendEvent(SessionEvent event) {
        Map<String, Object> metadata = pendingMetadata.remove(
            new EventKey(event.getSessionId(), event.getId()));

        if (metadata == null) {
            delegate.appendEvent(event);

            return;
        }

        Map<String, Object> mergedMetadata = new HashMap<>();

        if (event.getMetadata() != null) {
            mergedMetadata.putAll(event.getMetadata());
        }

        mergedMetadata.putAll(metadata);

        delegate.appendEvent(
            SessionEvent.builder()
                .id(event.getId())
                .sessionId(event.getSessionId())
                .timestamp(event.getTimestamp())
                .message(event.getMessage())
                .metadata(mergedMetadata)
                .archived(event.isArchived())
                .build());
    }

    @Override
    public boolean applyCompaction(String sessionId, CompactionPlan compactionPlan, long expectedVersion) {
        return delegate.applyCompaction(sessionId, compactionPlan, expectedVersion);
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
    public List<SessionEvent> findEventsByUserId(String userId, EventFilter eventFilter) {
        return delegate.findEventsByUserId(userId, eventFilter);
    }

    private record EventKey(String sessionId, String eventId) {
    }
}
