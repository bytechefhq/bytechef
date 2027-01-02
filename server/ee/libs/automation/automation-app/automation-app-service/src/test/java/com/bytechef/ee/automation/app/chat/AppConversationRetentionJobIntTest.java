/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class, properties = "bytechef.public-url=https://bc.example")
@Import(PostgreSQLContainerConfiguration.class)
class AppConversationRetentionJobIntTest {

    @Autowired
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private AppChatAnswerSweepJob appChatAnswerSweepJob;

    @Autowired
    private AppConversationRetentionJob appConversationRetentionJob;

    @Autowired
    private AppConversationService appConversationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long userId;

    @BeforeEach
    void beforeEach() {
        Long id = jdbcTemplate.queryForObject(
            """
                INSERT INTO "user" (login, password_hash, activated, created_by, created_date, last_modified_date, uuid)
                     VALUES ('ana@example.com', 'hash', true, 'system', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                             gen_random_uuid())
                  RETURNING id
                """,
            Long.class);

        userId = Objects.requireNonNull(id);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM app_conversation");
        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);

        reset(actionDefinitionFacade);
    }

    @Test
    void testRetentionKeepsAConversationWithANewMessage() {
        AppConversation oldConversation = createConversation(Duration.ofDays(91));
        AppConversation answeredConversation = createConversation(Duration.ofDays(91));
        AppConversation runningConversation = createConversation(Duration.ofDays(91));

        finish(startAnswer(oldConversation));
        finish(startAnswer(answeredConversation));
        startAnswer(runningConversation);

        age(oldConversation);
        age(runningConversation);

        appConversationRetentionJob.purgeExpiredConversations();

        assertThat(getConversationIds()).containsExactly(answeredConversation.getId(), runningConversation.getId());
        assertThat(appConversationService.getMessages(oldConversation.getId(), 10)).isEmpty();
    }

    @Test
    void testFailingMemoryKeepsTheRowButNotTheMessages() {
        AppConversation appConversation = createConversation(Duration.ofDays(1));

        finish(startAnswer(appConversation));
        age(appConversation);

        when(actionDefinitionFacade.executePerform(
            anyString(), anyInt(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            anyBoolean(), any(), any(), any()))
                .thenThrow(new IllegalStateException("no store"))
                .thenReturn(null);

        appConversationRetentionJob.purgeExpiredConversations();

        assertThat(getConversationIds()).containsExactly(appConversation.getId());
        assertThat(appConversationService.getMessages(appConversation.getId(), 10)).isEmpty();

        appConversationRetentionJob.purgeExpiredConversations();

        assertThat(getConversationIds()).isEmpty();
    }

    @Test
    void testConversationWithoutAnOwnerIsRemovedByTheSweep() {
        AppConversation appConversation = createConversation(Duration.ZERO);

        AppConversationMessage answer = startAnswer(appConversation);

        assertThat(appConversationService.disown(appConversation.getId(), userId)).isTrue();

        appChatAnswerSweepJob.sweepAnswers();

        assertThat(getConversationIds()).containsExactly(appConversation.getId());

        finish(answer);

        appChatAnswerSweepJob.sweepAnswers();

        assertThat(getConversationIds()).isEmpty();
    }

    private void age(AppConversation appConversation) {
        jdbcTemplate.update(
            "UPDATE app_conversation SET last_message_date = last_message_date - INTERVAL '91 days' WHERE id = ?",
            appConversation.getId());
    }

    private AppConversation createConversation(Duration age) {
        AppConversation appConversation = new AppConversation();
        String memoryId = String.valueOf(UUID.randomUUID());

        appConversation.setAgentKey("support");
        appConversation.setAgentWorkflowUuid("5f0c2a7e-0000-4000-8000-000000000001");
        appConversation.setLastMessageDate(
            Instant.now()
                .minus(age));
        appConversation.setMemoryId(memoryId);
        appConversation.setMemoryKey("agent:2:live:" + memoryId);
        appConversation.setMemoryVersion(2);
        appConversation.setPublicId(String.valueOf(UUID.randomUUID()));
        appConversation.setUserId(userId);

        return appConversationService.getOrCreateConversation(appConversation);
    }

    private void finish(AppConversationMessage answer) {
        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Hi");
    }

    private List<Long> getConversationIds() {
        return jdbcTemplate.queryForList("SELECT id FROM app_conversation ORDER BY id", Long.class);
    }

    private AppConversationMessage startAnswer(AppConversation appConversation) {
        return appConversationService.startAnswer(
            appConversation.getId(), String.valueOf(UUID.randomUUID()), "Hello");
    }
}
