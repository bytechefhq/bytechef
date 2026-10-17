/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AiHubChatArtifactRecorderTest {

    private static final String THREAD_ID = "thread-abc";
    private static final long USER_ID = 7L;

    @Mock
    private AiHubChatArtifactService chatArtifactService;

    @Mock
    private AiHubChatService chatService;

    private AiHubChatArtifactRecorderImpl recorder;
    private ListAppender<ILoggingEvent> logAppender;
    @SuppressWarnings("PMD")
    private Logger recorderLogger;

    @BeforeEach
    void setUp() {
        recorder = new AiHubChatArtifactRecorderImpl(chatArtifactService, chatService);

        recorderLogger = (Logger) LoggerFactory.getLogger(AiHubChatArtifactRecorderImpl.class);
        logAppender = new ListAppender<>();

        logAppender.start();
        recorderLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        recorderLogger.detachAppender(logAppender);
    }

    @Test
    void testRecordDelegatesWhenUserIdProvided() {
        recorder.record(THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1",
            "Workflow A");

        verify(chatArtifactService).record(
            eq(THREAD_ID), eq(USER_ID), eq(AiHubChatArtifactKinds.WORKFLOW_CREATED),
            eq("wf-1"), eq("Workflow A"), any());
    }

    @Test
    void testRecordSkipsAndWarnsWhenUserIdMissing() {
        recorder.record(THREAD_ID, null, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1",
            "Workflow A");

        verify(chatArtifactService, never()).record(
            any(), anyLong(), any(), any(), any(), any());

        List<ILoggingEvent> warnEvents = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .toList();

        assertThat(warnEvents).hasSize(1);

        String formattedMessage = warnEvents.get(0)
            .getFormattedMessage();

        assertThat(formattedMessage).contains(THREAD_ID);
        assertThat(formattedMessage).contains(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(formattedMessage).contains("wf-1");
        assertThat(formattedMessage).contains("Workflow A");
    }

    @Test
    void testRecordWorkflowReferenceDelegatesAsWorkflowReferenced() {
        recorder.recordWorkflowReference(THREAD_ID, USER_ID, "wf-1", 9L, 55L, "Workflow A");

        verify(chatArtifactService).recordWorkflowArtifact(
            eq(THREAD_ID), eq(USER_ID), eq(AiHubChatArtifactKinds.WORKFLOW_REFERENCED), eq("wf-1"), eq(9L), eq(55L),
            eq("Workflow A"));
    }

    @Test
    void testRecordReferenceDelegatesToTheUsersChat() {
        AiHubChat chat = new AiHubChat(USER_ID);

        chat.setId(11L);
        chat.setWorkspaceId(3L);

        when(chatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenReturn(Optional.of(chat));

        recorder.recordReference(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, "wf-1", "Workflow A");

        verify(chatArtifactService).recordReference(
            11L, 3L, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, "wf-1", "Workflow A", null);
    }

    @Test
    void testRecordReferenceSkipsWhenTheThreadHasNoChatOfTheUser() {
        when(chatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenReturn(Optional.empty());

        recorder.recordReference(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, "wf-1", "Workflow A");

        verify(chatArtifactService, never()).recordReference(
            anyLong(), anyLong(), any(), any(), any(), any());
    }
}
