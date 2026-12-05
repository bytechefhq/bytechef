/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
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
public final class NamespacedSessionRepository implements SessionRepository {

    private final SessionRepository delegate;
    private final String namespace;

    public NamespacedSessionRepository(SessionRepository delegate, String namespace) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.namespace = Objects.requireNonNull(namespace, "namespace must not be null");
    }

    @Override
    public Session save(Session session) {
        return strip(delegate.save(prefix(session)));
    }

    @Override
    public boolean saveIfAbsent(Session session) {
        return delegate.saveIfAbsent(prefix(session));
    }

    @Override
    public @Nullable Session findById(String sessionId) {
        Session session = delegate.findById(prefix(sessionId));

        return session == null ? null : strip(session);
    }

    @Override
    public List<Session> findByUserId(String userId) {
        return delegate.findByUserId(userId)
            .stream()
            .filter(session -> isNamespaced(session.id()))
            .map(this::strip)
            .toList();
    }

    @Override
    public void delete(String sessionId) {
        delegate.delete(prefix(sessionId));
    }

    @Override
    public int deleteExpiredSessions(Instant now) {
        return delegate.deleteExpiredSessions(now);
    }

    @Override
    public void appendEvent(SessionEvent event) {
        delegate.appendEvent(withSessionId(event, prefix(event.getSessionId())));
    }

    @Override
    public boolean applyCompaction(String sessionId, CompactionPlan compactionPlan, long expectedVersion) {
        List<CompactionPlan.Insert> inserts = compactionPlan.inserts()
            .stream()
            .map(insert -> new CompactionPlan.Insert(
                insert.beforeEventId(),
                insert.events()
                    .stream()
                    .map(event -> withSessionId(event, prefix(event.getSessionId())))
                    .toList()))
            .toList();

        return delegate.applyCompaction(
            prefix(sessionId), new CompactionPlan(compactionPlan.archiveIds(), inserts), expectedVersion);
    }

    @Override
    public long getEventVersion(String sessionId) {
        return delegate.getEventVersion(prefix(sessionId));
    }

    @Override
    public List<SessionEvent> findEvents(String sessionId, EventFilter eventFilter) {
        return delegate.findEvents(prefix(sessionId), eventFilter)
            .stream()
            .map(event -> withSessionId(event, sessionId))
            .toList();
    }

    private boolean isNamespaced(String sessionId) {
        return sessionId.startsWith(namespace);
    }

    private String prefix(String sessionId) {
        return namespace + sessionId;
    }

    private Session prefix(Session session) {
        return withId(session, prefix(session.id()));
    }

    private Session strip(Session session) {
        String sessionId = session.id();

        return isNamespaced(sessionId) ? withId(session, sessionId.substring(namespace.length())) : session;
    }

    private static Session withId(Session session, String sessionId) {
        return Session.builder()
            .id(sessionId)
            .userId(session.userId())
            .createdAt(session.createdAt())
            .expiresAt(session.expiresAt())
            .metadata(session.metadata())
            .build();
    }

    private static SessionEvent withSessionId(SessionEvent event, String sessionId) {
        return SessionEvent.builder()
            .id(event.getId())
            .sessionId(sessionId)
            .timestamp(event.getTimestamp())
            .message(event.getMessage())
            .metadata(event.getMetadata())
            .archived(event.isArchived())
            .build();
    }
}
