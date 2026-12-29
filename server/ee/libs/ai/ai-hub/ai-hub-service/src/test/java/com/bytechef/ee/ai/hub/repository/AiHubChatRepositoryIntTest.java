/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;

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
public class AiHubChatRepositoryIntTest {

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    public void afterEach() {
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testSaveAndFindById() {
        long chatId = saveChatInWorkspace(1L, 10L, "thread-1", AiHubChatStatus.ACTIVE);

        Optional<AiHubChat> found = aiHubChatRepository.findById(chatId);

        assertThat(found).isPresent();
        assertThat(found.get()
            .getThreadId()).isEqualTo("thread-1");
        assertThat(found.get()
            .getStatus()).isEqualTo(AiHubChatStatus.ACTIVE);
        assertThat(found.get()
            .isAutoTitled()).isTrue();
    }

    @Test
    public void testChatInsertedWithoutTheSharingColumnsIsPrivate() {
        jdbcTemplate.update(
            "INSERT INTO ai_hub_chat (user_id, thread_id, status, environment, workspace_id, created_at, updated_at) "
                + "VALUES (10, 'thread-raw', 0, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");

        AiHubChat aiHubChat = aiHubChatRepository.findByThreadId("thread-raw")
            .orElseThrow();

        assertThat(aiHubChat.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(aiHubChat.getParticipation()).isEqualTo(AiHubChatParticipation.VIEW);
    }

    @Test
    public void testFindOthersByVisibilityAndIds() {
        long privateChatId = saveChatInWorkspace(1L, 10L, "thread-private", AiHubChatStatus.ACTIVE);
        long sharedChatId = saveChatInWorkspace(1L, 10L, "thread-shared", AiHubChatStatus.ACTIVE);

        assertThat(
            aiHubChatRepository.updateSharingUnlessDeleted(
                sharedChatId, ResourceVisibility.WORKSPACE.ordinal(), AiHubChatParticipation.PARTICIPATE.ordinal(),
                AiHubChatStatus.DELETED.ordinal())).isEqualTo(1);

        assertThat(aiHubChatRepository.findOthersByWorkspaceIdAndVisibility(1L, 1, 20L, 0, 0, 100))
            .extracting(AiHubChat::getId)
            .containsExactly(sharedChatId);
        assertThat(aiHubChatRepository.findOthersByWorkspaceIdAndVisibility(1L, 1, 10L, 0, 0, 100)).isEmpty();
        assertThat(aiHubChatRepository.findOthersByWorkspaceIdAndVisibility(2L, 1, 20L, 0, 0, 100)).isEmpty();
        assertThat(aiHubChatRepository.findOthersByWorkspaceIdAndIdIn(1L, List.of(privateChatId), 20L, 0, 0, 100))
            .extracting(AiHubChat::getId)
            .containsExactly(privateChatId);
        assertThat(aiHubChatRepository.findOthersByWorkspaceIdAndIdIn(2L, List.of(privateChatId), 20L, 0, 0, 100))
            .isEmpty();
    }

    @Test
    public void testFindByThreadId() {
        saveChatInWorkspace(1L, 10L, "thread-find", AiHubChatStatus.ACTIVE);

        assertThat(aiHubChatRepository.findByThreadId("thread-find")).isPresent();
        assertThat(aiHubChatRepository.findByThreadId("thread-missing")).isEmpty();
    }

    @Test
    public void testFindByThreadIdAndUserId() {
        saveChatInWorkspace(1L, 10L, "thread-abc", AiHubChatStatus.ACTIVE);

        Optional<AiHubChat> found = aiHubChatRepository.findByThreadIdAndUserId("thread-abc", 10L);

        assertThat(found).isPresent();

        Optional<AiHubChat> notFound = aiHubChatRepository.findByThreadIdAndUserId("thread-abc", 99L);

        assertThat(notFound).isEmpty();
    }

    @Test
    public void testFindByWorkspaceIdAndUserIdAndStatusOrderByUpdatedAtDesc() {
        AiHubChat active1 = buildChat(10L, "thread-a1", AiHubChatStatus.ACTIVE);

        active1.setUpdatedAt(LocalDateTime.now()
            .minusMinutes(5));

        AiHubChat active2 = buildChat(10L, "thread-a2", AiHubChatStatus.ACTIVE);

        active2.setUpdatedAt(LocalDateTime.now());

        AiHubChat archived = buildChat(10L, "thread-arch", AiHubChatStatus.ARCHIVED);

        saveInWorkspace(active1, 1L);
        saveInWorkspace(active2, 1L);
        saveInWorkspace(archived, 1L);

        List<AiHubChat> activeChats = aiHubChatRepository
            .findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
                1L, 10L, 0, AiHubChatStatus.ACTIVE.ordinal(), 100);

        assertThat(activeChats).hasSize(2);
        assertThat(activeChats.get(0)
            .getThreadId()).isEqualTo("thread-a2");
        assertThat(activeChats.get(1)
            .getThreadId()).isEqualTo("thread-a1");
    }

    @Test
    public void testArchiveChangesTheListing() {
        long chatId = saveChatInWorkspace(1L, 10L, "thread-to-archive", AiHubChatStatus.ACTIVE);

        assertThat(aiHubChatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            1L, 10L, 0, AiHubChatStatus.ACTIVE.ordinal(), 100)).hasSize(1);

        AiHubChat aiHubChat = aiHubChatRepository.findById(chatId)
            .orElseThrow();

        aiHubChat.setStatus(AiHubChatStatus.ARCHIVED);

        aiHubChatRepository.save(aiHubChat);

        assertThat(aiHubChatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            1L, 10L, 0, AiHubChatStatus.ACTIVE.ordinal(), 100)).isEmpty();
        assertThat(aiHubChatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            1L, 10L, 0, AiHubChatStatus.ARCHIVED.ordinal(), 100)).hasSize(1);
    }

    @Test
    public void testFindByWorkspaceIdAndUserIdAndStatusFiltersOtherUsers() {
        saveInWorkspace(buildChat(10L, "thread-user10", AiHubChatStatus.ACTIVE), 1L);
        saveInWorkspace(buildChat(20L, "thread-user20", AiHubChatStatus.ACTIVE), 1L);

        List<AiHubChat> chats = aiHubChatRepository
            .findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
                1L, 10L, 0, AiHubChatStatus.ACTIVE.ordinal(), 100);

        assertThat(chats).hasSize(1);
        assertThat(chats.get(0)
            .getUserId()).isEqualTo(10L);
    }

    @Test
    public void testWorkspaceScopedQueriesIgnoreWorkspaceLessChats() {
        saveInWorkspace(buildChat(10L, "thread-orphan", AiHubChatStatus.ACTIVE), null);

        assertThat(aiHubChatRepository.findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
            1L, 10L, 0, AiHubChatStatus.ACTIVE.ordinal(), 100)).isEmpty();
    }

    @Test
    public void testDeletingAChatCascadesItsArtifacts() {
        long chatId = saveChatInWorkspace(1L, 10L, "thread-cascade", AiHubChatStatus.ACTIVE);

        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(chatId);
        aiHubChatArtifact.setType(AiHubChatArtifactType.WORKFLOW);
        aiHubChatArtifact.setAction(AiHubChatArtifactAction.CREATED);
        aiHubChatArtifact.setArtifactId("artifact-1");
        aiHubChatArtifact.setArtifactName("report.md");
        aiHubChatArtifact.setCreatedAt(LocalDateTime.now());

        aiHubChatArtifactRepository.save(aiHubChatArtifact);

        assertThat(aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(chatId, Limit.of(100))).hasSize(1);

        aiHubChatRepository.deleteById(chatId);

        assertThat(aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(chatId, Limit.of(100))).isEmpty();
    }

    private long saveChatInWorkspace(long workspaceId, long userId, String threadId, AiHubChatStatus aiHubChatStatus) {
        return saveInWorkspace(buildChat(userId, threadId, aiHubChatStatus), workspaceId);
    }

    private long saveInWorkspace(AiHubChat aiHubChat, @Nullable Long workspaceId) {
        aiHubChat.setWorkspaceId(workspaceId);

        AiHubChat saved = aiHubChatRepository.save(aiHubChat);

        return saved.getId();
    }

    private static AiHubChat buildChat(long userId, String threadId, AiHubChatStatus aiHubChatStatus) {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(userId);
        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(aiHubChatStatus);
        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setUpdatedAt(LocalDateTime.now());

        return aiHubChat;
    }
}
