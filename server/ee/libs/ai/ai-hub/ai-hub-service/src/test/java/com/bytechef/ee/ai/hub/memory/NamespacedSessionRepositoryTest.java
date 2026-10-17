/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionPlan;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class NamespacedSessionRepositoryTest {

    private static final String NAMESPACE = "namespace:";
    private static final String NAMESPACED_USER_ID = "namespaced-user";
    private static final String SESSION_ID = "conversation-1";

    private InMemorySessionRepository sharedSessionRepository;
    private NamespacedSessionRepository namespacedSessionRepository;
    private SessionService namespacedSessionService;
    private SessionService sharedSessionService;

    @BeforeEach
    void setUp() {
        sharedSessionRepository = InMemorySessionRepository.builder()
            .build();

        namespacedSessionRepository = new NamespacedSessionRepository(sharedSessionRepository, NAMESPACE);

        namespacedSessionService = DefaultSessionService.builder()
            .sessionRepository(namespacedSessionRepository)
            .build();

        sharedSessionService = DefaultSessionService.builder()
            .sessionRepository(sharedSessionRepository)
            .build();

        sharedSessionService.create(CreateSessionRequest.builder()
            .id(SESSION_ID)
            .userId("shared-user")
            .build());

        sharedSessionService.appendEvent(event(SESSION_ID, "shared-event", "A shared message"));
    }

    @Test
    void testANamespacedSessionWithASharedIdSeesNoneOfItsEvents() {
        createNamespacedSession();

        assertThat(namespacedSessionService
            .getEvents(SESSION_ID, EventFilter.all())).isEmpty();
    }

    @Test
    void testNamespacedEventsKeepTheSessionIdAndStayOutOfTheSharedSession() {
        createNamespacedSession();

        namespacedSessionService
            .appendEvent(event(SESSION_ID, "namespaced-event", "A namespaced message"));

        List<SessionEvent> namespacedEvents = namespacedSessionService
            .getEvents(SESSION_ID, EventFilter.all());

        assertThat(namespacedEvents).extracting(SessionEvent::getId)
            .containsExactly("namespaced-event");
        assertThat(namespacedEvents).extracting(SessionEvent::getSessionId)
            .containsExactly(SESSION_ID);
        assertThat(sharedSessionService.getEvents(SESSION_ID, EventFilter.all())).extracting(SessionEvent::getId)
            .containsExactly("shared-event");
    }

    @Test
    void testDeletingTheNamespacedSessionLeavesTheSharedSession() {
        createNamespacedSession();

        namespacedSessionRepository
            .delete(SESSION_ID);

        assertThat(namespacedSessionRepository
            .findById(SESSION_ID)).isNull();
        assertThat(sharedSessionRepository.findById(SESSION_ID)).extracting(Session::id)
            .isEqualTo(SESSION_ID);
        assertThat(sharedSessionService.getEvents(SESSION_ID, EventFilter.all())).hasSize(1);
    }

    @Test
    void testCompactionArchivesOnlyTheNamespacedSessionEvents() {
        createNamespacedSession();

        namespacedSessionService
            .appendEvent(event(SESSION_ID, "namespaced-event", "A namespaced message"));

        long eventVersion = namespacedSessionRepository
            .getEventVersion(SESSION_ID);

        boolean compacted = namespacedSessionRepository
            .applyCompaction(SESSION_ID, new CompactionPlan(Set.of("namespaced-event"), List.of()), eventVersion);

        assertThat(compacted).isTrue();
        assertThat(namespacedSessionService
            .getEvents(SESSION_ID, EventFilter.active())).isEmpty();
        assertThat(sharedSessionService.getEvents(SESSION_ID, EventFilter.active())).hasSize(1);
    }

    @Test
    void testFindByUserIdReturnsOnlyNamespacedSessionsUnderTheirId() {
        createNamespacedSession();

        List<Session> namespacedSessions = namespacedSessionRepository
            .findByUserId(NAMESPACED_USER_ID);

        assertThat(namespacedSessions).extracting(Session::id)
            .containsExactly(SESSION_ID);
    }

    private void createNamespacedSession() {
        namespacedSessionService
            .create(CreateSessionRequest.builder()
                .id(SESSION_ID)
                .userId(NAMESPACED_USER_ID)
                .build());
    }

    private static SessionEvent event(String sessionId, String eventId, String text) {
        Message message = new UserMessage(text);

        return SessionEvent.builder()
            .id(eventId)
            .sessionId(sessionId)
            .message(message)
            .build();
    }
}
