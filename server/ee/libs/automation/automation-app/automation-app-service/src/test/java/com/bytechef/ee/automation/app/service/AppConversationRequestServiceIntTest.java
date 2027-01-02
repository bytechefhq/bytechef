/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppConversationRequestServiceIntTest {

    private static final String AGENT_KEY = "support";
    private static final String AGENT_WORKFLOW_UUID = "5f0c2a7e-0000-4000-8000-000000000001";
    private static final Instant PAST = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private AppAgentService appAgentService;

    @Autowired
    private AppConversationRequestService appConversationRequestService;

    @Autowired
    private AppConversationService appConversationService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long appInstanceId;
    private AppConversation appConversation;
    private long messageId;
    private long userId;

    @BeforeEach
    void beforeEach() {
        userId = insertUser("ana@example.com");

        App app = new App();

        app.setName("chat");
        app.setOwnerUserId(1L);
        app.setProjectId(1L);

        App createdApp = appService.create(app);

        appInstanceId = insertAppInstance(createdApp.getId());
        appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
        messageId = startAnswer();
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM app_conversation");

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login = 'ana@example.com'");
    }

    @Test
    void testRequestIsStoredOnceForEachWait() {
        AppConversationRequest appConversationRequest = open("f1", null);

        assertThat(appConversationRequestService.fetchRequest(messageId, appConversationRequest.getPublicId()))
            .get()
            .satisfies(request -> {
                assertThat(request.getContent()).isEqualTo(appConversationRequest.getContent());
                assertThat(request.isOpen()).isTrue();
            });
        assertThat(appConversationRequestService.fetchRequest(messageId + 1, appConversationRequest.getPublicId()))
            .isEmpty();
        assertThat(appConversationRequestService.hasRequest(messageId, "f1")).isTrue();
        assertThat(appConversationRequestService.hasRequest(messageId, "f2")).isFalse();
        assertThatThrownBy(() -> open("f1", null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testOnlyTheFirstPressChangesTheState() {
        Long id = open("f1", null).getId();

        assertThat(changeState(id, AppConversationRequestState.APPROVED)).isTrue();
        assertThat(changeState(id, AppConversationRequestState.REJECTED)).isFalse();
        assertStates(AppConversationRequestState.APPROVED);

        assertThat(
            appConversationRequestService.reopen(
                id, AppConversationRequestState.REJECTED, AppConversationRequestDecider.PERSON)).isFalse();
        assertThat(
            appConversationRequestService.reopen(
                id, AppConversationRequestState.APPROVED, AppConversationRequestDecider.SOMEONE_ELSE)).isTrue();
        assertStates(AppConversationRequestState.OPEN);
        assertThat(appConversationRequestService.getRequests(List.of(messageId)))
            .extracting(AppConversationRequest::getDecider)
            .containsExactly(AppConversationRequestDecider.SOMEONE_ELSE);
    }

    @Test
    void testDecidedRequestIsOpenedAgainAfterATime() {
        Long id = open("f1", null).getId();

        open("f2", null);

        Instant later = Instant.now()
            .plusSeconds(60);

        assertThat(appConversationRequestService.reopenRequest(messageId, "f1", later)).isFalse();

        changeState(id, AppConversationRequestState.APPROVED);

        assertThat(appConversationRequestService.reopenRequest(messageId, "f1", PAST)).isFalse();
        assertThat(appConversationRequestService.reopenRequest(messageId, "f1", later)).isTrue();
        assertStates(AppConversationRequestState.OPEN, AppConversationRequestState.OPEN);

        assertThat(appConversationRequestService.closeRequest(messageId, "f1")).isTrue();
        assertThat(appConversationRequestService.reopenRequest(messageId, "f1", later)).isFalse();
    }

    @Test
    void testClosedRequestTellsWhetherItExpired() {
        open("f1", PAST);
        open("f2", null);

        assertThat(appConversationRequestService.closeRequest(messageId, "f1")).isTrue();
        assertThat(appConversationRequestService.closeRequest(messageId, "f1")).isFalse();
        assertThat(appConversationRequestService.closeRequest(messageId, "f2")).isTrue();
        assertStates(AppConversationRequestState.EXPIRED, AppConversationRequestState.CLOSED);
    }

    @Test
    void testNextWaitClosesTheOtherRequests() {
        open("f1", null);
        open("f2", null);

        assertThat(appConversationRequestService.closeOtherRequests(messageId, "f2")).isEqualTo(1);
        assertStates(AppConversationRequestState.CLOSED, AppConversationRequestState.OPEN);
    }

    @Test
    void testOpenRequestsAreClosedWithTheAnswer() {
        Long id = open("f1", null).getId();

        changeState(id, AppConversationRequestState.APPROVED);

        open("f2", null);

        assertThat(appConversationRequestService.closeOpenRequests(messageId, PAST)).isZero();
        assertThat(
            appConversationRequestService.closeOpenRequests(messageId, AppConversationRequestState.EXPIRED))
                .isEqualTo(1);
        assertStates(AppConversationRequestState.APPROVED, AppConversationRequestState.EXPIRED);
    }

    @Test
    void testRequestsAreDeletedWithTheirConversation() {
        open("f1", null);

        jdbcTemplate.update("DELETE FROM app_conversation");

        assertThat(appConversationRequestService.getRequests(List.of(messageId))).isEmpty();
    }

    private void assertStates(AppConversationRequestState... states) {
        assertThat(appConversationRequestService.getRequests(List.of(messageId)))
            .extracting(AppConversationRequest::getState)
            .containsExactly(states);
    }

    private boolean changeState(long id, AppConversationRequestState state) {
        return appConversationRequestService.changeState(id, AppConversationRequestState.OPEN, state);
    }

    private AppConversation createConversation(long conversationUserId, String agentWorkflowUuid) {
        return appConversationService.getOrCreateConversation(
            newConversation(newUuid(), conversationUserId, agentWorkflowUuid));
    }

    private long insertAppInstance(long appId) {
        AppTestFixture appTestFixture = new AppTestFixture(
            appInstanceService, appService, appVersionService, jdbcTemplate);

        AppInstance appInstance = appTestFixture.insertAppInstance(
            appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        return appInstance.getId();
    }

    private long insertUser(String login) {
        Long id = jdbcTemplate.queryForObject(
            """
                INSERT INTO "user" (login, password_hash, activated, created_by, created_date, last_modified_date, uuid)
                     VALUES (?, 'hash', true, 'system', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, gen_random_uuid())
                  RETURNING id
                """,
            Long.class, login);

        return Objects.requireNonNull(id);
    }

    private AppConversation newConversation(String publicId, long conversationUserId, String agentWorkflowUuid) {
        AppConversation appConversation = new AppConversation();

        appConversation.setAgentKey(AGENT_KEY);
        appConversation.setAgentWorkflowUuid(agentWorkflowUuid);
        appConversation.setAppInstanceId(appInstanceId);
        appConversation.setLastMessageDate(Instant.now());
        appConversation.setMemoryId(newUuid());
        appConversation.setPublicId(publicId);
        appConversation.setUserId(conversationUserId);

        return appConversation;
    }

    private static String newUuid() {
        return String.valueOf(UUID.randomUUID());
    }

    private AppConversationRequest open(String fingerprint, @Nullable Instant expiresDate) {
        return appConversationRequestService.open(
            new AppConversationRequest(
                messageId, AppConversationRequestKind.APPROVAL, AppConversationRequestDecider.PERSON,
                new AppConversationRequestContent("Send it?", null, false, List.of(), null), fingerprint,
                expiresDate));
    }

    private long startAnswer() {
        appConversationService.startAnswer(appConversation.getId(), newUuid(), "Hello");

        List<AppConversationMessage> messages = appConversationService.getMessages(appConversation.getId(), 2);

        AppConversationMessage answer = messages.getLast();

        return answer.getId();
    }
}
