/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver.ResourceOwner;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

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
class AiHubOwnershipResolverIntTest {

    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubChatArtifactRepository chatArtifactRepository;

    @Autowired
    private AiHubChatRepository chatRepository;

    @Autowired
    private AiHubToolApprovalRepository toolApprovalRepository;

    private AiHubChatArtifactOwnershipResolver chatArtifactOwnershipResolver;
    private AiHubChatOwnershipResolver chatOwnershipResolver;
    private AiHubChatThreadOwnershipResolver chatThreadOwnershipResolver;
    private AiHubToolApprovalOwnershipResolver toolApprovalOwnershipResolver;

    @BeforeEach
    void beforeEach() {
        chatArtifactOwnershipResolver = new AiHubChatArtifactOwnershipResolver(chatRepository, chatArtifactRepository);
        chatOwnershipResolver = new AiHubChatOwnershipResolver(chatRepository);
        chatThreadOwnershipResolver = new AiHubChatThreadOwnershipResolver(chatRepository);
        toolApprovalOwnershipResolver = new AiHubToolApprovalOwnershipResolver(chatRepository, toolApprovalRepository);
    }

    @AfterEach
    void afterEach() {
        chatArtifactRepository.deleteAll();
        toolApprovalRepository.deleteAll();
        chatRepository.deleteAll();
    }

    @Test
    void testChatResolvesToItsWorkspaceAndOwner() {
        AiHubChat chat = saveChat(WORKSPACE_ID);

        assertThat(chatOwnershipResolver.resolveOwner(chat.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testChatWithoutAWorkspaceResolvesToItsOwnerOnly() {
        AiHubChat chat = saveChat(null);

        assertThat(chatOwnershipResolver.resolveOwner(chat.getId()))
            .isEqualTo(ResourceOwner.of(OptionalLong.empty(), OptionalLong.of(USER_ID)));
    }

    @Test
    void testThreadResolvesToItsChatsWorkspaceAndOwner() {
        saveChat(WORKSPACE_ID);

        assertThat(chatThreadOwnershipResolver.resolveOwner(THREAD_ID)).isEqualTo(expectedOwner());
        assertThat(chatThreadOwnershipResolver.resolveOwner("unknown-thread")).isEqualTo(ResourceOwner.unknown());
        assertThat(chatThreadOwnershipResolver.resolveOwner(1L)).isEqualTo(ResourceOwner.unknown());
    }

    @Test
    void testArtifactResolvesToItsChatsWorkspaceAndOwner() {
        AiHubChat chat = saveChat(WORKSPACE_ID);

        AiHubChatArtifact artifact = new AiHubChatArtifact();

        artifact.setChatId(chat.getId());
        artifact.setKind("WORKFLOW_REFERENCED");
        artifact.setArtifactId("workflow-1");
        artifact.setArtifactName("Workflow");
        artifact.setCreatedAt(LocalDateTime.now());

        AiHubChatArtifact savedArtifact = chatArtifactRepository.save(artifact);

        assertThat(chatArtifactOwnershipResolver.resolveOwner(savedArtifact.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testToolApprovalResolvesToItsChatsWorkspaceAndOwner() {
        AiHubChat chat = saveChat(WORKSPACE_ID);

        AiHubToolApproval approval = new AiHubToolApproval();

        approval.setChatId(chat.getId());
        approval.setRequestedByUserId(USER_ID);
        approval.setToolName("createProject");
        approval.setArguments("{}");
        approval.setStatus(AiHubToolApproval.Status.PENDING);
        approval.setMode("BUILD");
        approval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        AiHubToolApproval savedApproval = toolApprovalRepository.save(approval);

        assertThat(toolApprovalOwnershipResolver.resolveOwner(savedApproval.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testMissingResourcesResolveToUnknown() {
        assertThat(chatOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
        assertThat(chatArtifactOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
        assertThat(toolApprovalOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
    }

    private static ResourceOwner expectedOwner() {
        return ResourceOwner.of(OptionalLong.of(WORKSPACE_ID), OptionalLong.of(USER_ID));
    }

    private AiHubChat saveChat(@Nullable Long workspaceId) {
        AiHubChat chat = new AiHubChat();

        chat.setUserId(USER_ID);
        chat.setThreadId(THREAD_ID);
        chat.setStatus(AiHubChatStatus.ACTIVE);
        chat.setCreatedAt(LocalDateTime.now());
        chat.setUpdatedAt(LocalDateTime.now());
        chat.setWorkspaceId(workspaceId);

        return chatRepository.save(chat);
    }
}
