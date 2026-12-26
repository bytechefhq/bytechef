/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableServiceImpl;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-data-table-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import({
    DataTableServiceImpl.class, PostgreSQLContainerConfiguration.class
})
@MockitoBean(types = DataTableFileService.class)
public class AiHubChatArtifactServiceIntTest {

    private static final long DATA_TABLE_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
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
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    private AiHubChatArtifactServiceImpl aiHubChatArtifactService;
    private ListAppender<ILoggingEvent> logAppender;

    @SuppressWarnings("PMD")
    private Logger serviceLogger;

    private final List<Long> createdDataTableIds = new ArrayList<>();

    @MockitoSpyBean
    private DataTableService dataTableService;

    private ProjectWorkflowService projectWorkflowService;

    @BeforeEach
    public void beforeEach() {
        AiHubChatServiceImpl aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository),
            new AiHubSessionMemory(InMemorySessionRepository.builder()
                .build(), null),
            new InFlightAiHubRunRegistry(), transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        projectWorkflowService = mock(ProjectWorkflowService.class);

        when(projectWorkflowService.getWorkflowProjectWorkflows(anyList())).thenAnswer(
            invocation -> projectWorkflows(invocation.<List<String>>getArgument(0)));

        aiHubChatArtifactService = new AiHubChatArtifactServiceImpl(
            aiHubChatArtifactRepository, aiHubChatService, dataTableService, jsonMapper, projectWorkflowService);

        serviceLogger = (Logger) LoggerFactory.getLogger(AiHubChatArtifactServiceImpl.class);
        logAppender = new ListAppender<>();

        logAppender.start();
        serviceLogger.addAppender(logAppender);
    }

    @AfterEach
    public void afterEach() {
        serviceLogger.detachAppender(logAppender);

        for (long dataTableId : createdDataTableIds) {
            dataTableService.dropTable(dataTableId, DATA_TABLE_ENVIRONMENT_ID);
        }

        createdDataTableIds.clear();

        aiHubChatArtifactRepository.deleteAll();
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testRecordSavesArtifactWhenChatFound() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-001",
            "My Workflow", null);

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getChatId()).isEqualTo(aiHubChat.getId());
        assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
        assertThat(saved.getArtifactId()).isEqualTo("wf-001");
        assertThat(saved.getArtifactName()).isEqualTo("My Workflow");
        assertThat(saved.getMetadataJson()).isNull();
    }

    @Test
    public void testOpeningBinaryFileKeepsItsArtifact() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.BINARY_FILE, AiHubChatArtifactAction.CREATED, "9", "logo.png",
            null);
        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.FILE, AiHubChatArtifactAction.REFERENCED, "9", "logo.png", null);
        aiHubChatArtifactService.recordReference(
            aiHubChat.getId(), WORKSPACE_ID, AiHubChatArtifactType.FILE, "9", "logo.png", null);

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getType()).isEqualTo(AiHubChatArtifactType.BINARY_FILE);
        assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
    }

    @Test
    public void testRecordWarnsAndSkipsSaveWhenChatNotFound() {
        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-1", "My Flow",
            null);

        assertThat(aiHubChatArtifactRepository.count()).isZero();

        List<ILoggingEvent> warnEvents = logAppender.list.stream()
            .filter(event -> event.getLevel() == Level.WARN)
            .toList();

        assertThat(warnEvents).hasSize(1);

        String formattedMessage = warnEvents.getFirst()
            .getFormattedMessage();

        assertThat(formattedMessage).contains(THREAD_ID);
        assertThat(formattedMessage).contains(String.valueOf(USER_ID));
        assertThat(formattedMessage).contains(AiHubChatArtifactType.WORKFLOW.name());
        assertThat(formattedMessage).contains("wf-1");
        assertThat(formattedMessage).contains("My Flow");
    }

    @Test
    public void testListByChatReturnsArtifactsOrderedNewestFirst() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact firstArtifact =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-001",
                1);
        AiHubChatArtifact secondArtifact =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED,
                "wf-002", 2);

        List<AiHubChatArtifact> result = aiHubChatArtifactService.listByChat(aiHubChat.getId(), WORKSPACE_ID);

        assertThat(result).extracting(AiHubChatArtifact::getId)
            .containsExactly(secondArtifact.getId(), firstArtifact.getId());
    }

    @Test
    public void testListByChatDropsWorkflowArtifactsWhoseWorkflowWasDeleted() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-deleted",
            1);

        AiHubChatArtifact updatedWorkflowArtifact =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.UPDATED, "wf-kept",
                2);

        saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED,
            "wf-deleted", 3);

        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-deleted", "wf-kept")))
            .thenReturn(projectWorkflows(List.of("wf-kept")));

        assertThat(aiHubChatArtifactService.listByChat(aiHubChat.getId(), WORKSPACE_ID))
            .extracting(AiHubChatArtifact::getId)
            .containsExactly(updatedWorkflowArtifact.getId());
    }

    @Test
    public void testListByChatDropsDataTableArtifactsWhoseTableWasDeleted() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        long deletedDataTableId = createDataTable("customers");
        long keptDataTableId = createDataTable("orders");

        dataTableService.dropTable(deletedDataTableId, DATA_TABLE_ENVIRONMENT_ID);

        saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.DATA_TABLE, AiHubChatArtifactAction.UPDATED,
            String.valueOf(deletedDataTableId), 1);

        AiHubChatArtifact keptDataTableArtifact = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.DATA_TABLE, AiHubChatArtifactAction.CREATED,
            String.valueOf(keptDataTableId), 2);

        List<AiHubChatArtifact> artifacts = aiHubChatArtifactService.listByChat(aiHubChat.getId(), WORKSPACE_ID);

        assertThat(artifacts)
            .extracting(AiHubChatArtifact::getId, AiHubChatArtifact::getArtifactId)
            .containsExactly(tuple(keptDataTableArtifact.getId(), String.valueOf(keptDataTableId)));
    }

    @Test
    public void testListByChatSkipsTheDataTableLookupWithoutDataTableArtifacts() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        createDataTable("orders");

        AiHubChatArtifact fileArtifact = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.FILE, AiHubChatArtifactAction.CREATED, "21", 1);

        List<AiHubChatArtifact> artifacts = aiHubChatArtifactService.listByChat(aiHubChat.getId(), WORKSPACE_ID);

        assertThat(artifacts)
            .extracting(AiHubChatArtifact::getId, AiHubChatArtifact::getType, AiHubChatArtifact::getArtifactId)
            .containsExactly(tuple(fileArtifact.getId(), AiHubChatArtifactType.FILE, "21"));

        verify(dataTableService, never()).getWorkspaceDataTables(anyLong());
    }

    @Test
    public void testListByChatPropagatesAnyOtherWorkflowLookupFailure() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-001", 1);

        when(projectWorkflowService.getWorkflowProjectWorkflows(List.of("wf-001")))
            .thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> aiHubChatArtifactService.listByChat(aiHubChat.getId(), WORKSPACE_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("database down");
    }

    @Test
    public void testListByChatThrowsWhenWorkspaceMismatch() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-001", 1);

        assertThatThrownBy(() -> aiHubChatArtifactService.listByChat(aiHubChat.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    public void testRecordWorkflowArtifactInsertsWhenAbsent() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        aiHubChatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactAction.CREATED, "wf-1", 7L, 55L, "My Flow");

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
        assertThat(saved.getArtifactId()).isEqualTo("wf-1");
        assertThat(saved.getArtifactName()).isEqualTo("My Flow");
        assertThat(saved.getChatId()).isEqualTo(aiHubChat.getId());
        assertThat(readMetadata(saved)).isEqualTo(Map.of("projectId", "7", "projectWorkflowId", 55));
    }

    @Test
    public void testRecordWorkflowArtifactDedupsAndKeepsExistingAction() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact existing = buildArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-1", 1);

        existing.setArtifactName("Old Name");

        AiHubChatArtifact savedExisting = aiHubChatArtifactRepository.save(existing);

        aiHubChatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactAction.REFERENCED, "wf-1", 7L, 55L, "New Name");

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).hasSize(1);

        AiHubChatArtifact saved = artifacts.getFirst();

        assertThat(saved.getId()).isEqualTo(savedExisting.getId());
        assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
        assertThat(saved.getArtifactName()).isEqualTo("New Name");
        assertThat(readMetadata(saved)).isEqualTo(Map.of("projectId", "7", "projectWorkflowId", 55));
    }

    @Test
    public void testRecordWorkflowArtifactTurnsAReferenceIntoTheAgentAction() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact savedExisting = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED, "wf-1", 1);

        aiHubChatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactAction.UPDATED, "wf-1", 7L, 55L, "My Flow");

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).singleElement()
            .satisfies(saved -> {
                assertThat(saved.getId()).isEqualTo(savedExisting.getId());
                assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.UPDATED);
            });
    }

    @Test
    public void testRecordUpdatesTheArtifactOfTheSameTypeAndId() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-1", "First",
            Map.of("projectId", "7"));
        aiHubChatArtifactService.record(
            THREAD_ID, USER_ID, AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.UPDATED, "wf-1", "Second",
            Map.of("projectId", "8"));

        List<AiHubChatArtifact> artifacts = findArtifacts(aiHubChat.getId());

        assertThat(artifacts).singleElement()
            .satisfies(saved -> {
                assertThat(saved.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
                assertThat(saved.getArtifactName()).isEqualTo("Second");
                assertThat(readMetadata(saved)).isEqualTo(Map.of("projectId", "8"));
            });
    }

    @Test
    public void testRecordWorkflowArtifactDropsWhenChatMissing() {
        aiHubChatArtifactService.recordWorkflowArtifact(
            THREAD_ID, USER_ID, AiHubChatArtifactAction.CREATED, "wf-1", 7L, 55L, "My Flow");

        assertThat(aiHubChatArtifactRepository.count()).isZero();
    }

    @Test
    public void testRecordWorkflowArtifactSkipsWhenUserIdNull() {
        saveChat(WORKSPACE_ID, THREAD_ID);

        aiHubChatArtifactService.recordWorkflowArtifact(
            THREAD_ID, null, AiHubChatArtifactAction.CREATED, "wf-1", 7L, 55L, "My Flow");

        assertThat(aiHubChatArtifactRepository.count()).isZero();
    }

    @Test
    public void testRecordReferenceCollapsesWorkflowOntoExistingCreatedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact existing =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-1", 1);

        AiHubChatArtifact result = aiHubChatArtifactService.recordReference(
            aiHubChat.getId(), WORKSPACE_ID, AiHubChatArtifactType.WORKFLOW, "wf-1", "Gmail to Slack", null);

        assertThat(result.getId()).isEqualTo(existing.getId());
        assertThat(result.getAction()).isEqualTo(AiHubChatArtifactAction.CREATED);
        assertThat(aiHubChatArtifactRepository.count()).isEqualTo(1);
    }

    @Test
    public void testDeleteRemovesReferencedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED, "wf-1",
                1);

        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteRemovesAiAgentReferencedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced =
            saveArtifact(
                aiHubChat.getId(), AiHubChatArtifactType.AI_AGENT, AiHubChatArtifactAction.REFERENCED, "42", 1);

        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteRemovesCustomComponentReferencedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.CUSTOM_COMPONENT, AiHubChatArtifactAction.REFERENCED, "7", 1);

        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteRemovesCodeWorkflowReferencedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.CODE_WORKFLOW, AiHubChatArtifactAction.REFERENCED, "11", 1);

        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteThrowsForACustomComponentReferenceWhenChatNotViewable() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.CUSTOM_COMPONENT, AiHubChatArtifactAction.REFERENCED, "7", 1);

        assertThatThrownBy(() -> aiHubChatArtifactService.delete(referenced.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isPresent();
    }

    @Test
    public void testDeleteThrowsForACodeWorkflowReferenceWhenChatNotViewable() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced = saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.CODE_WORKFLOW, AiHubChatArtifactAction.REFERENCED, "11", 1);

        assertThatThrownBy(() -> aiHubChatArtifactService.delete(referenced.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isPresent();
    }

    @Test
    public void testDeleteIsIdempotentWhenRowIsGone() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED, "wf-1",
                1);

        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);
        aiHubChatArtifactService.delete(referenced.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isEmpty();
    }

    @Test
    public void testDeleteRemovesAgentCreatedRow() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact created =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.CREATED, "wf-1", 1);

        aiHubChatArtifactService.delete(created.getId(), WORKSPACE_ID);

        assertThat(aiHubChatArtifactRepository.findById(created.getId())).isEmpty();
    }

    @Test
    public void testDeleteThrowsWhenChatNotViewable() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID, THREAD_ID);

        AiHubChatArtifact referenced =
            saveArtifact(aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, AiHubChatArtifactAction.REFERENCED, "wf-1",
                1);

        assertThatThrownBy(() -> aiHubChatArtifactService.delete(referenced.getId(), OTHER_WORKSPACE_ID))
            .isInstanceOf(NotFoundException.class);

        assertThat(aiHubChatArtifactRepository.findById(referenced.getId())).isPresent();
    }

    private long createDataTable(String name) {
        long dataTableId = dataTableService.createTable(
            WORKSPACE_ID, name, null, List.of(new ColumnSpec("title", ColumnType.STRING)), DATA_TABLE_ENVIRONMENT_ID);

        createdDataTableIds.add(dataTableId);

        return dataTableId;
    }

    private List<AiHubChatArtifact> findArtifacts(long chatId) {
        return aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(chatId, Limit.of(100));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMetadata(AiHubChatArtifact aiHubChatArtifact) {
        return jsonMapper.readValue(aiHubChatArtifact.getMetadataJson(), Map.class);
    }

    private static List<ProjectWorkflow> projectWorkflows(List<String> workflowIds) {
        return workflowIds.stream()
            .map(workflowId -> new ProjectWorkflow(1L, 1, workflowId))
            .toList();
    }

    private AiHubChatArtifact
        saveArtifact(
            long chatId, AiHubChatArtifactType aiHubChatArtifactType, AiHubChatArtifactAction aiHubChatArtifactAction,
            String artifactId, int minutesAfterCreation) {
        return aiHubChatArtifactRepository
            .save(buildArtifact(chatId, aiHubChatArtifactType, aiHubChatArtifactAction, artifactId,
                minutesAfterCreation));
    }

    private AiHubChat saveChat(long workspaceId, String threadId) {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(USER_ID);
        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setEnvironment(Environment.DEVELOPMENT);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChatRepository.save(aiHubChat);
    }

    private static AiHubChatArtifact buildArtifact(
        long chatId, AiHubChatArtifactType aiHubChatArtifactType, AiHubChatArtifactAction aiHubChatArtifactAction,
        String artifactId, int minutesAfterCreation) {

        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(chatId);
        aiHubChatArtifact.setType(aiHubChatArtifactType);
        aiHubChatArtifact.setAction(aiHubChatArtifactAction);
        aiHubChatArtifact.setArtifactId(artifactId);
        aiHubChatArtifact.setArtifactName("Artifact " + artifactId);
        aiHubChatArtifact.setCreatedAt(CREATED_AT.plusMinutes(minutesAfterCreation));

        return aiHubChatArtifact;
    }
}
