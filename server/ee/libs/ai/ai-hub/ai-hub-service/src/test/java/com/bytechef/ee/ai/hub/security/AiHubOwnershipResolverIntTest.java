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
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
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
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    private AiHubChatArtifactOwnershipResolver aiHubChatArtifactOwnershipResolver;
    private AiHubChatOwnershipResolver aiHubChatOwnershipResolver;
    private AiHubChatThreadOwnershipResolver aiHubChatThreadOwnershipResolver;
    private AiHubToolApprovalOwnershipResolver aiHubToolApprovalOwnershipResolver;

    @BeforeEach
    void beforeEach() {
        aiHubChatArtifactOwnershipResolver =
            new AiHubChatArtifactOwnershipResolver(aiHubChatRepository, aiHubChatArtifactRepository);
        aiHubChatOwnershipResolver = new AiHubChatOwnershipResolver(aiHubChatRepository);
        aiHubChatThreadOwnershipResolver = new AiHubChatThreadOwnershipResolver(aiHubChatRepository);
        aiHubToolApprovalOwnershipResolver =
            new AiHubToolApprovalOwnershipResolver(aiHubChatRepository, aiHubToolApprovalRepository);
    }

    @AfterEach
    void afterEach() {
        aiHubChatArtifactRepository.deleteAll();
        aiHubToolApprovalRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    void testChatResolvesToItsWorkspaceAndOwner() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID);

        assertThat(aiHubChatOwnershipResolver.resolveOwner(aiHubChat.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testChatWithoutAWorkspaceResolvesToItsOwnerOnly() {
        AiHubChat aiHubChat = saveChat(null);

        assertThat(aiHubChatOwnershipResolver.resolveOwner(aiHubChat.getId()))
            .isEqualTo(ResourceOwner.of(OptionalLong.empty(), OptionalLong.of(USER_ID)));
    }

    @Test
    void testThreadResolvesToItsChatsWorkspaceAndOwner() {
        saveChat(WORKSPACE_ID);

        assertThat(aiHubChatThreadOwnershipResolver.resolveOwner(THREAD_ID)).isEqualTo(expectedOwner());
        assertThat(aiHubChatThreadOwnershipResolver.resolveOwner("unknown-thread")).isEqualTo(ResourceOwner.unknown());
        assertThat(aiHubChatThreadOwnershipResolver.resolveOwner(1L)).isEqualTo(ResourceOwner.unknown());
    }

    @Test
    void testArtifactResolvesToItsChatsWorkspaceAndOwner() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID);

        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(aiHubChat.getId());
        aiHubChatArtifact.setType(AiHubChatArtifactType.WORKFLOW);
        aiHubChatArtifact.setAction(AiHubChatArtifactAction.REFERENCED);
        aiHubChatArtifact.setArtifactId("workflow-1");
        aiHubChatArtifact.setArtifactName("Workflow");
        aiHubChatArtifact.setCreatedAt(LocalDateTime.now());

        AiHubChatArtifact savedArtifact = aiHubChatArtifactRepository.save(aiHubChatArtifact);

        assertThat(aiHubChatArtifactOwnershipResolver.resolveOwner(savedArtifact.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testToolApprovalResolvesToItsChatsWorkspaceAndOwner() {
        AiHubChat aiHubChat = saveChat(WORKSPACE_ID);

        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setChatId(aiHubChat.getId());
        aiHubToolApproval.setRequestedByUserId(USER_ID);
        aiHubToolApproval.setToolName("createProject");
        aiHubToolApproval.setArguments("{}");
        aiHubToolApproval.setStatus(AiHubToolApproval.Status.PENDING);
        aiHubToolApproval.setMode("BUILD");
        aiHubToolApproval.setExpiresAt(Instant.now()
            .plusSeconds(600));

        AiHubToolApproval savedApproval = aiHubToolApprovalRepository.save(aiHubToolApproval);

        assertThat(aiHubToolApprovalOwnershipResolver.resolveOwner(savedApproval.getId())).isEqualTo(expectedOwner());
    }

    @Test
    void testMissingResourcesResolveToUnknown() {
        assertThat(aiHubChatOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
        assertThat(aiHubChatArtifactOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
        assertThat(aiHubToolApprovalOwnershipResolver.resolveOwner(404L)).isEqualTo(ResourceOwner.unknown());
    }

    private static ResourceOwner expectedOwner() {
        return ResourceOwner.of(OptionalLong.of(WORKSPACE_ID), OptionalLong.of(USER_ID));
    }

    private AiHubChat saveChat(@Nullable Long workspaceId) {
        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setUserId(USER_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(LocalDateTime.now());
        aiHubChat.setUpdatedAt(LocalDateTime.now());
        aiHubChat.setWorkspaceId(workspaceId);

        return aiHubChatRepository.save(aiHubChat);
    }
}
