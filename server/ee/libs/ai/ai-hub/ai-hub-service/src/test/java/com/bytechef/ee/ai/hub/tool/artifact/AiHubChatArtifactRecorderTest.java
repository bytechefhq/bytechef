/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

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
    private AiHubChatArtifactService aiHubChatArtifactService;

    @Mock
    private AiHubChatService aiHubChatService;

    private AiHubChatArtifactRecorderImpl aiHubChatArtifactRecorder;
    private ListAppender<ILoggingEvent> logAppender;
    @SuppressWarnings("PMD")
    private Logger recorderLogger;

    @BeforeEach
    void setUp() {
        aiHubChatArtifactRecorder = new AiHubChatArtifactRecorderImpl(aiHubChatArtifactService, aiHubChatService);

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
        aiHubChatArtifactRecorder.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW.name(), ToolArtifactAction.CREATED, "wf-1",
            "Workflow A");

        verify(aiHubChatArtifactService).record(
            eq(THREAD_ID), eq(USER_ID), eq(AiHubChatArtifactType.WORKFLOW), eq(AiHubChatArtifactAction.CREATED),
            eq("wf-1"), eq("Workflow A"), any());
    }

    @Test
    void testRecordSkipsAndWarnsWhenUserIdMissing() {
        aiHubChatArtifactRecorder.record(
            THREAD_ID, null, AiHubChatArtifactType.WORKFLOW.name(), ToolArtifactAction.CREATED, "wf-1",
            "Workflow A");

        verify(aiHubChatArtifactService, never()).record(
            any(), anyLong(), any(), any(), any(), any(), any());

        List<ILoggingEvent> warnEvents = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .toList();

        assertThat(warnEvents).hasSize(1);

        String formattedMessage = warnEvents.get(0)
            .getFormattedMessage();

        assertThat(formattedMessage).contains(THREAD_ID);
        assertThat(formattedMessage).contains(AiHubChatArtifactType.WORKFLOW.name());
        assertThat(formattedMessage).contains("wf-1");
        assertThat(formattedMessage).contains("Workflow A");
    }

    @Test
    void testRecordWorkflowReferenceDelegatesAsWorkflowReferenced() {
        aiHubChatArtifactRecorder.recordWorkflowReference(THREAD_ID, USER_ID, "wf-1", 9L, 55L, "Workflow A");

        verify(aiHubChatArtifactService).recordWorkflowArtifact(
            eq(THREAD_ID), eq(USER_ID), eq(AiHubChatArtifactAction.REFERENCED), eq("wf-1"), eq(9L), eq(55L),
            eq("Workflow A"));
    }

    @Test
    void testRecordReferenceDelegatesToTheUsersChat() {
        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setId(11L);
        aiHubChat.setWorkspaceId(3L);

        when(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenReturn(Optional.of(aiHubChat));

        aiHubChatArtifactRecorder.recordReference(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW.name(), "wf-1", "Workflow A");

        verify(aiHubChatArtifactService).recordReference(
            11L, 3L, AiHubChatArtifactType.WORKFLOW, "wf-1", "Workflow A", null);
    }

    @Test
    void testRecordReferenceSkipsWhenTheThreadHasNoChatOfTheUser() {
        when(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenReturn(Optional.empty());

        aiHubChatArtifactRecorder.recordReference(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW.name(), "wf-1", "Workflow A");

        verify(aiHubChatArtifactService, never()).recordReference(
            anyLong(), anyLong(), any(), any(), any(), any());
    }

    @Test
    void testRecordWorkflowArtifactDelegatesWhenConversationIdPresent() {
        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-1")
                .build()
                .toToolContext());

        aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, true, "wf-1", 9L, 55L, "My Flow");

        verify(aiHubChatArtifactService).recordWorkflowArtifact(
            eq("thread-1"), eq(42L), eq(AiHubChatArtifactAction.CREATED), eq("wf-1"), eq(9L), eq(55L),
            eq("My Flow"));
    }

    @Test
    void testRecordWorkflowArtifactMapsUpdateToTheUpdatedAction() {
        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-1")
                .build()
                .toToolContext());

        aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, false, "wf-1", 9L, 55L, "My Flow");

        verify(aiHubChatArtifactService).recordWorkflowArtifact(
            eq("thread-1"), eq(42L), eq(AiHubChatArtifactAction.UPDATED), eq("wf-1"), eq(9L), eq(55L),
            eq("My Flow"));
    }

    @Test
    void testRecordWorkflowArtifactSkipsWhenNoConversationId() {
        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .build()
                .toToolContext());

        aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, true, "wf-1", 9L, 55L, "My Flow");

        verify(aiHubChatArtifactService, never()).recordWorkflowArtifact(
            any(), any(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void testRecordWorkflowArtifactWithoutAThreadIsIgnored() {
        ToolContext toolContext = new ToolContext(Map.of());

        assertThatCode(
            () -> aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, true, "wf-1", 9L, 55L, "My Flow"))
                .doesNotThrowAnyException();

        verify(aiHubChatArtifactService, never()).recordWorkflowArtifact(
            any(), any(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void testRecordWorkflowArtifactSkipsWhenToolContextNull() {
        aiHubChatArtifactRecorder.recordWorkflowArtifact(null, true, "wf-1", 9L, 55L, "My Flow");

        verify(aiHubChatArtifactService, never()).recordWorkflowArtifact(
            any(), any(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void testRecordWorkflowArtifactSwallowsServiceException() {
        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .userId(42L)
                .environmentId(0L)
                .conversationId("thread-1")
                .build()
                .toToolContext());

        doThrow(new RuntimeException("boom"))
            .when(aiHubChatArtifactService)
            .recordWorkflowArtifact(any(), any(), any(), any(), anyLong(), any(), any());

        assertThatCode(
            () -> aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, true, "wf-1", 9L, 55L, "My Flow"))
                .doesNotThrowAnyException();
    }

    @Test
    void testRecordSkipsATypeTheAiHubDoesNotTrackWithoutThrowing() {
        assertThatCode(
            () -> aiHubChatArtifactRecorder.record(
                THREAD_ID, USER_ID, "UNKNOWN_TYPE", ToolArtifactAction.UPDATED, "12", "Orders row 12"))
                    .doesNotThrowAnyException();

        verify(aiHubChatArtifactService, never()).record(any(), anyLong(), any(), any(), any(), any(), any());
        assertThat(warnEvents()).isEmpty();
    }

    @Test
    void testRecordReferenceSkipsATypeTheAiHubDoesNotTrackWithoutThrowing() {
        assertThatCode(
            () -> aiHubChatArtifactRecorder.recordReference(THREAD_ID, USER_ID, "UNKNOWN_TYPE", "wf-1", "Workflow A"))
                .doesNotThrowAnyException();

        verify(aiHubChatService, never()).findByThreadIdAndUserId(any(), anyLong());
    }

    @Test
    void testRecordSwallowsAndWarnsAboutAServiceException() {
        doThrow(new RuntimeException("boom"))
            .when(aiHubChatArtifactService)
            .record(any(), anyLong(), any(), any(), any(), any(), any());

        assertThatCode(
            () -> aiHubChatArtifactRecorder.record(
                THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW.name(), ToolArtifactAction.CREATED, "21",
                "Workflow C"))
                    .doesNotThrowAnyException();

        assertThat(warnEvents()).singleElement()
            .satisfies(event -> assertThat(event.getFormattedMessage()).contains("Failed to record", "21"));
    }

    @Test
    void testRecordReferenceSwallowsAServiceException() {
        when(aiHubChatService.findByThreadIdAndUserId(THREAD_ID, USER_ID)).thenThrow(new RuntimeException("boom"));

        assertThatCode(
            () -> aiHubChatArtifactRecorder.recordReference(
                THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW.name(), "5", "Workflow D"))
                    .doesNotThrowAnyException();
    }

    @Test
    void testRecordWorkflowReferenceSwallowsAServiceException() {
        doThrow(new RuntimeException("boom"))
            .when(aiHubChatArtifactService)
            .recordWorkflowArtifact(any(), any(), any(), any(), anyLong(), any(), any());

        assertThatCode(
            () -> aiHubChatArtifactRecorder.recordWorkflowReference(THREAD_ID, USER_ID, "wf-1", 9L, 55L, "Workflow A"))
                .doesNotThrowAnyException();
    }

    @Test
    void testEveryRecordingWarnsTheSameWayWhenTheUserIsMissing() {
        ToolContext toolContext = new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(7L)
                .environmentId(0L)
                .conversationId(THREAD_ID)
                .build()
                .toToolContext());

        aiHubChatArtifactRecorder.recordReference(
            THREAD_ID, null, AiHubChatArtifactType.WORKFLOW.name(), "5", "Workflow D");
        aiHubChatArtifactRecorder.recordWorkflowReference(THREAD_ID, null, "wf-1", 9L, 55L, "Workflow A");
        aiHubChatArtifactRecorder.recordWorkflowArtifact(toolContext, true, "wf-2", 9L, 56L, "Workflow B");

        verify(aiHubChatService, never()).findByThreadIdAndUserId(any(), anyLong());
        verify(aiHubChatArtifactService, never()).recordWorkflowArtifact(
            any(), any(), any(), any(), anyLong(), any(), any());

        assertThat(warnEvents()).hasSize(3)
            .allSatisfy(event -> assertThat(event.getFormattedMessage()).contains("carries no user", THREAD_ID));
    }

    private List<ILoggingEvent> warnEvents() {
        return logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .toList();
    }
}
