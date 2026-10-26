/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.ee.ai.hub.tool.artifact.AiHubChatArtifactKinds;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AiHubIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatArtifactServiceIntTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final String THREAD_ID = "thread-abc-123";
    private static final long USER_ID = 42L;
    private static final long WORKSPACE_ID = 7L;

    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AiHubToolApprovalRepository approvalRepository;

    @Autowired
    private AiHubChatArtifactRepository chatArtifactRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    private AiHubChatArtifactServiceImpl chatArtifactService;
    private ListAppender<ILoggingEvent> logAppender;

    @SuppressWarnings("PMD")
    private Logger serviceLogger;

    private ProjectWorkflowService projectWorkflowService;

    @BeforeEach
    public void beforeEach() {
        AiHubChatServiceImpl chatService = new AiHubChatServiceImpl(
            chatRepository, new AiHubToolApprovalServiceImpl(approvalRepository),
            new AiHubSessionMemory(InMemorySessionRepository.builder()
                .build(), null),
            new InFlightAiHubRunRegistry(), transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        projectWorkflowService = mock(ProjectWorkflowService.class);

        when(projectWorkflowService.getWorkflowProjectWorkflows(anyList())).thenAnswer(
            invocation -> projectWorkflows(invocation.<List<String>>getArgument(0)));

        chatArtifactService = new AiHubChatArtifactServiceImpl(
            chatArtifactRepository, chatService, jsonMapper, projectWorkflowService);

        serviceLogger = (Logger) LoggerFactory.getLogger(AiHubChatArtifactServiceImpl.class);
        logAppender = new ListAppender<>();

        logAppender.start();
        serviceLogger.addAppender(logAppender);
    }

    @AfterEach
    public void afterEach() {
        serviceLogger.detachAppender(logAppender);

        chatArtifactRepository.deleteAll();
        approvalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    public void testRecordSavesArtifactWhenChatFound() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        chatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-001", "My Workflow", null);

        List<AiHubChatArtifact> artifacts = findArtifacts(chat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getChatId()).isEqualTo(chat.getId());
        assertThat(saved.getKind()).isEqualTo(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(saved.getArtifactId()).isEqualTo("wf-001");
        assertThat(saved.getArtifactName()).isEqualTo("My Workflow");
        assertThat(saved.getMetadataJson()).isNull();
    }

    @Test
    public void testRecordWarnsAndSkipsSaveWhenChatNotFound() {
        chatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1", "My Flow", null);

        assertThat(chatArtifactRepository.count()).isZero();

        List<ILoggingEvent> warnEvents = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .toList();

        assertThat(warnEvents).hasSize(1);

        String formattedMessage = warnEvents.getFirst()
            .getFormattedMessage();

        assertThat(formattedMessage).contains(THREAD_ID);
        assertThat(formattedMessage).contains(String.valueOf(USER_ID));
        assertThat(formattedMessage).contains(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(formattedMessage).contains("wf-1");
        assertThat(formattedMessage).contains("My Flow");
    }

    @Test
    public void testListByChatReturnsArtifactsOrderedNewestFirst() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact firstArtifact = saveArtifact(chat.getId(), "WORKFLOW_CREATED", "wf-001", 1);
        AiHubChatArtifact secondArtifact = saveArtifact(chat.getId(), "KB_DOCUMENT_ADDED", "doc-1", 2);

        List<AiHubChatArtifact> result = chatArtifactService.listByChat(chat.getId(), WORKSPACE_ID);

        assertThat(result).extracting(AiHubChatArtifact::getId)
            .containsExactly(secondArtifact.getId(), firstArtifact.getId());
    }

    @Test
    public void testListByChatDropsWorkflowArtifactsWhoseWorkflowWasDeleted() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(chat.getId(), "WORKFLOW_CREATED", "wf-deleted", 1);

        AiHubChatArtifact updatedWorkflowArtifact = saveArtifact(chat.getId(), "WORKFLOW_UPDATED", "wf-kept", 2);

        saveArtifact(chat.getId(), "WORKFLOW_REFERENCED", "wf-deleted", 3);

        AiHubChatArtifact documentArtifact = saveArtifact(chat.getId(), "KB_DOCUMENT_ADDED", "doc-1", 4);

        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-deleted", "wf-kept")))
            .thenReturn(projectWorkflows(List.of("wf-kept")));

        assertThat(chatArtifactService.listByChat(chat.getId(), WORKSPACE_ID))
            .extracting(AiHubChatArtifact::getId)
            .containsExactly(documentArtifact.getId(), updatedWorkflowArtifact.getId());
    }

    @Test
    public void testListByChatPropagatesAnyOtherWorkflowLookupFailure() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(chat.getId(), "WORKFLOW_CREATED", "wf-001", 1);

        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-001")))
            .thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> chatArtifactService.listByChat(chat.getId(), WORKSPACE_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("database down");
    }

    @Test
    public void testListByChatThrowsWhenWorkspaceMismatch() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(chat.getId(), "KB_DOCUMENT_ADDED", "doc-1", 1);

        assertThatThrownBy(() -> chatArtifactService.listByChat(chat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testRecordWorkflowArtifactInsertsWhenAbsent() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        chatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1", 7L, 55L, "My Flow");

        List<AiHubChatArtifact> artifacts = findArtifacts(chat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getKind()).isEqualTo(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(saved.getArtifactId()).isEqualTo("wf-1");
        assertThat(saved.getArtifactName()).isEqualTo("My Flow");
        assertThat(saved.getChatId()).isEqualTo(chat.getId());
        assertThat(readMetadata(saved)).isEqualTo(Map.of("projectId", "7", "projectWorkflowId", 55));
    }

    @Test
    public void testRecordWorkflowArtifactDedupsAndKeepsExistingKind() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact existing = buildArtifact(
            chat.getId(), AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1", 1);

        existing.setArtifactName("Old Name");

        AiHubChatArtifact savedExisting = chatArtifactRepository.save(existing);

        chatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, "wf-1", 7L, 55L, "New Name");

        List<AiHubChatArtifact> artifacts = findArtifacts(chat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getId()).isEqualTo(savedExisting.getId());
        assertThat(saved.getKind()).isEqualTo(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(saved.getArtifactName()).isEqualTo("New Name");
        assertThat(readMetadata(saved)).isEqualTo(Map.of("projectId", "7", "projectWorkflowId", 55));
    }

    @Test
    public void testRecordWorkflowArtifactDropsWhenChatMissing() {
        chatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1", 7L, 55L, "My Flow");

        assertThat(chatArtifactRepository.count()).isZero();
    }

    @Test
    public void testRecordWorkflowArtifactSkipsWhenUserIdNull() {
        saveChat(WORKSPACE_ID, THREAD_ID);

        chatArtifactService.recordWorkflowArtifact(
            THREAD_ID, null, AiHubChatArtifactKinds.WORKFLOW_CREATED, "wf-1", 7L, 55L, "My Flow");

        assertThat(chatArtifactRepository.count()).isZero();
    }

    @Test
    public void testRecordReferenceCollapsesWorkflowOntoExistingCreatedRow() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact existing = saveArtifact(chat.getId(), "WORKFLOW_CREATED", "wf-1", 1);

        AiHubChatArtifact result = chatArtifactService.recordReference(
            chat.getId(), WORKSPACE_ID, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, "wf-1", "Gmail to Slack", null);

        assertThat(result.getId()).isEqualTo(existing.getId());
        assertThat(result.getKind()).isEqualTo(AiHubChatArtifactKinds.WORKFLOW_CREATED);
        assertThat(chatArtifactRepository.count()).isEqualTo(1);
    }

    @Test
    public void testDeleteReferenceRemovesWorkflowReferencedRow() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(chat.getId(), "WORKFLOW_REFERENCED", "wf-1", 1);

        chatArtifactService.deleteReference(referenced.getId(), WORKSPACE_ID);

        assertThat(chatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteReferenceRemovesAiAgentReferencedRow() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(chat.getId(), "AI_AGENT_REFERENCED", "42", 1);

        chatArtifactService.deleteReference(referenced.getId(), WORKSPACE_ID);

        assertThat(chatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteReferenceIsIdempotentWhenRowIsGone() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(chat.getId(), "WORKFLOW_REFERENCED", "wf-1", 1);

        chatArtifactService.deleteReference(referenced.getId(), WORKSPACE_ID);
        chatArtifactService.deleteReference(referenced.getId(), WORKSPACE_ID);

        assertThat(chatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteReferenceRefusesNonReferenceKinds() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact created = saveArtifact(chat.getId(), "WORKFLOW_CREATED", "wf-1", 1);

        assertThatThrownBy(() -> chatArtifactService.deleteReference(created.getId(), WORKSPACE_ID))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("WORKFLOW_CREATED");

        assertThat(chatArtifactRepository.findById(created.getId())).isPresent();
    }

    @Test
    public void testDeleteReferenceRefusesReferenceKindsOtherThanWorkflowAndAiAgent() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(chat.getId(), "FILE_REFERENCED", "f-1", 1);

        assertThatThrownBy(() -> chatArtifactService.deleteReference(referenced.getId(), WORKSPACE_ID))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(chatArtifactRepository.findById(referenced.getId())).isPresent();
    }

    @Test
    public void testDeleteReferenceThrowsWhenChatNotViewable() {
        AiHubChat chat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(chat.getId(), "WORKFLOW_REFERENCED", "wf-1", 1);

        assertThatThrownBy(() -> chatArtifactService.deleteReference(referenced.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);

        assertThat(chatArtifactRepository.findById(referenced.getId())).isPresent();
    }

    private List<AiHubChatArtifact> findArtifacts(long chatId) {
        return chatArtifactRepository.findByChatIdOrderByCreatedAtDesc(chatId, Limit.of(100));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMetadata(AiHubChatArtifact artifact) {
        return jsonMapper.readValue(artifact.getMetadataJson(), Map.class);
    }

    private static List<ProjectWorkflow> projectWorkflows(List<String> workflowIds) {
        return workflowIds.stream()
            .map(workflowId -> new ProjectWorkflow(1L, 1, workflowId))
            .toList();
    }

    private AiHubChatArtifact saveArtifact(long chatId, String kind, String artifactId, int minutesAfterCreation) {
        return chatArtifactRepository.save(buildArtifact(chatId, kind, artifactId, minutesAfterCreation));
    }

    private AiHubChat saveChat(long workspaceId, String threadId) {
        AiHubChat chat = new AiHubChat();

        chat.setUserId(USER_ID);
        chat.setThreadId(threadId);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setEnvironment(Environment.DEVELOPMENT);
        chat.setCreatedAt(CREATED_AT);
        chat.setUpdatedAt(CREATED_AT);
        chat.setWorkspaceId(workspaceId);

        return chatRepository.save(chat);
    }

    private static AiHubChatArtifact buildArtifact(
        long chatId, String kind, String artifactId, int minutesAfterCreation) {

        AiHubChatArtifact artifact = new AiHubChatArtifact();

        artifact.setChatId(chatId);
        artifact.setKind(kind);
        artifact.setArtifactId(artifactId);
        artifact.setArtifactName("Artifact " + artifactId);
        artifact.setCreatedAt(CREATED_AT.plusMinutes(minutesAfterCreation));

        return artifact;
    }
}
