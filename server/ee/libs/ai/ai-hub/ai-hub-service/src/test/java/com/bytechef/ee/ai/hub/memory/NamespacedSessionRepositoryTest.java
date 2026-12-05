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

    private static final String SESSION_ID = "conversation-1";

    private InMemorySessionRepository sharedSessionRepository;
    private AiHubSessionMemory hubSessionMemory;
    private SessionService workflowSessionService;

    @BeforeEach
    void setUp() {
        sharedSessionRepository = InMemorySessionRepository.builder()
            .build();

        hubSessionMemory = new AiHubSessionMemory(
            new NamespacedSessionRepository(sharedSessionRepository, AiHubSessionMemory.SESSION_NAMESPACE), null);

        workflowSessionService = DefaultSessionService.builder()
            .sessionRepository(sharedSessionRepository)
            .build();

        workflowSessionService.create(CreateSessionRequest.builder()
            .id(SESSION_ID)
            .userId("workflow-user")
            .build());

        workflowSessionService.appendEvent(event(SESSION_ID, "workflow-event", "The workflow's secret"));
    }

    @Test
    void testAHubChatWithAWorkflowConversationIdSeesNoneOfItsMessages() {
        createHubSession();

        assertThat(hubSessionMemory.sessionService()
            .getEvents(SESSION_ID, EventFilter.all())).isEmpty();
    }

    @Test
    void testHubEventsKeepTheThreadIdAndStayOutOfTheWorkflowConversation() {
        createHubSession();

        hubSessionMemory.sessionService()
            .appendEvent(event(SESSION_ID, "hub-event", "Build me a workflow"));

        List<SessionEvent> hubEvents = hubSessionMemory.sessionService()
            .getEvents(SESSION_ID, EventFilter.all());

        assertThat(hubEvents).extracting(SessionEvent::getId)
            .containsExactly("hub-event");
        assertThat(hubEvents).extracting(SessionEvent::getSessionId)
            .containsExactly(SESSION_ID);
        assertThat(workflowSessionService.getEvents(SESSION_ID, EventFilter.all())).extracting(SessionEvent::getId)
            .containsExactly("workflow-event");
    }

    @Test
    void testDeletingTheHubSessionLeavesTheWorkflowConversation() {
        createHubSession();

        hubSessionMemory.sessionRepository()
            .delete(SESSION_ID);

        assertThat(hubSessionMemory.sessionRepository()
            .findById(SESSION_ID)).isNull();
        assertThat(sharedSessionRepository.findById(SESSION_ID)).extracting(Session::id)
            .isEqualTo(SESSION_ID);
        assertThat(workflowSessionService.getEvents(SESSION_ID, EventFilter.all())).hasSize(1);
    }

    @Test
    void testCompactionArchivesOnlyTheHubSessionEvents() {
        createHubSession();

        hubSessionMemory.sessionService()
            .appendEvent(event(SESSION_ID, "hub-event", "Build me a workflow"));

        long eventVersion = hubSessionMemory.sessionRepository()
            .getEventVersion(SESSION_ID);

        boolean compacted = hubSessionMemory.sessionRepository()
            .applyCompaction(SESSION_ID, new CompactionPlan(Set.of("hub-event"), List.of()), eventVersion);

        assertThat(compacted).isTrue();
        assertThat(hubSessionMemory.sessionService()
            .getEvents(SESSION_ID, EventFilter.active())).isEmpty();
        assertThat(workflowSessionService.getEvents(SESSION_ID, EventFilter.active())).hasSize(1);
    }

    @Test
    void testFindByUserIdReturnsOnlyHubSessionsUnderTheirThreadId() {
        createHubSession();

        List<Session> hubSessions = hubSessionMemory.sessionRepository()
            .findByUserId(AiHubSessionMemory.SESSION_USER_ID);

        assertThat(hubSessions).extracting(Session::id)
            .containsExactly(SESSION_ID);
    }

    private void createHubSession() {
        hubSessionMemory.sessionService()
            .create(CreateSessionRequest.builder()
                .id(SESSION_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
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
