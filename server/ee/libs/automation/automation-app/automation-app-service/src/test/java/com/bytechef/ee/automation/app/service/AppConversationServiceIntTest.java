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
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppConversationServiceIntTest {

    private static final String AGENT_KEY = "support";
    private static final String AGENT_WORKFLOW_UUID = "5f0c2a7e-0000-4000-8000-000000000001";
    private static final String OTHER_AGENT_WORKFLOW_UUID = "5f0c2a7e-0000-4000-8000-000000000002";

    @Autowired
    private AppAgentService appAgentService;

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
    private long otherUserId;
    private long userId;

    @BeforeEach
    void beforeEach() {
        userId = insertUser("ana@example.com");
        otherUserId = insertUser("ben@example.com");

        App app = new App();

        app.setName("chat");
        app.setOwnerUserId(1L);
        app.setProjectId(1L);

        App createdApp = appService.create(app);

        appInstanceId = insertAppInstance(createdApp.getId());
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM app_conversation");

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login IN ('ana@example.com', 'ben@example.com')");
    }

    @Test
    void testMessageIsStoredAsTwoRows() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        String clientMessageId = newUuid();

        AppConversationMessage answer = appConversationService.startAnswer(
            appConversation.getId(), clientMessageId, "Hello");

        List<AppConversationMessage> messages = appConversationService.getMessages(appConversation.getId(), 200);

        assertThat(messages).extracting(AppConversationMessage::getRole)
            .containsExactly(AppConversationMessageRole.USER, AppConversationMessageRole.ASSISTANT);
        assertThat(messages).extracting(AppConversationMessage::getState)
            .containsExactly(AppConversationMessageState.COMPLETED, AppConversationMessageState.RUNNING);
        assertThat(messages).extracting(AppConversationMessage::getText)
            .containsExactly("Hello", "");
        assertThat(messages.getLast()).isEqualTo(answer);
        assertThat(appConversationService.fetchMessage(appConversation.getId(), clientMessageId)).contains(answer);
        assertThat(appConversationService.getRunningAnswers()).containsExactly(answer);
        assertThat(appConversationService.countRunningAnswers(userId)).isEqualTo(1);
        assertThat(appConversationService.countRunningAnswers(otherUserId)).isZero();
    }

    @Test
    void testMessagesAreTheNewestInOrder() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        for (int i = 1; i <= 3; i++) {
            AppConversationMessage answer = startAnswer(appConversation, "Question " + i);

            appConversationService.finishAnswer(
                answer.getId(), AppConversationMessageState.COMPLETED, "Answer " + i);
        }

        assertThat(appConversationService.getMessages(appConversation.getId(), 4))
            .extracting(AppConversationMessage::getText)
            .containsExactly("Question 2", "Answer 2", "Question 3", "Answer 3");
    }

    @Test
    void testOnlyOneOfTwoSimultaneousAnswersStarts() throws InterruptedException {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        CountDownLatch countDownLatch = new CountDownLatch(1);
        List<Throwable> failures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Callable<AppConversationMessage> callable = () -> {
                countDownLatch.await();

                return startAnswer(appConversation, "Hello");
            };

            List<Future<AppConversationMessage>> futures = List.of(
                executorService.submit(callable), executorService.submit(callable));

            countDownLatch.countDown();

            for (Future<AppConversationMessage> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException executionException) {
                    failures.add(executionException.getCause());
                }
            }
        }

        assertThat(failures).singleElement()
            .satisfies(failure -> assertErrorType(() -> {
                throw failure;
            }, AppErrorType.APP_CHAT_ANSWER_RUNNING));
        assertThat(appConversationService.getMessages(appConversation.getId(), 200)).hasSize(2);
    }

    @Test
    void testSecondAnswerStartsAfterTheFirstEnded() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "Hello");

        assertErrorType(() -> startAnswer(appConversation, "Again"), AppErrorType.APP_CHAT_ANSWER_RUNNING);

        assertThat(
            appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Hi")).isTrue();

        AppConversationMessage secondAnswer = startAnswer(appConversation, "Again");

        assertThat(secondAnswer.getState()).isEqualTo(AppConversationMessageState.RUNNING);
        assertThat(appConversationService.countRunningAnswers(userId)).isEqualTo(1);
    }

    @Test
    void testLateSaveDoesNotChangeAFinishedAnswer() {
        AppConversationMessage answer = startAnswer(createConversation(userId, AGENT_WORKFLOW_UUID), "Hello");

        assertThat(appConversationService.updateText(answer.getId(), "H", Instant.now())).isTrue();

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Hi");

        assertThat(appConversationService.updateText(answer.getId(), "late", Instant.now())).isFalse();

        AppConversationMessage storedAnswer = getAnswer(answer);

        assertThat(storedAnswer.getText()).isEqualTo("Hi");
        assertThat(storedAnswer.getHeartbeatDate()).isNotNull();
        assertThat(storedAnswer.getFinishedDate()).isNotNull();
    }

    @Test
    void testEndWithoutATextKeepsTheStoredText() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "Hello");

        appConversationService.updateText(answer.getId(), "Let me", Instant.now());
        appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.PERSON);

        assertThat(appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.STOPPED)).isTrue();
        assertThat(appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.FAILED)).isFalse();

        AppConversationMessage storedAnswer = getAnswer(answer);

        assertThat(storedAnswer.getEndReason()).isEqualTo(AppConversationEndReason.PERSON);
        assertThat(storedAnswer.getFinishedDate()).isNotNull();
        assertThat(storedAnswer.getState()).isEqualTo(AppConversationMessageState.STOPPED);
        assertThat(storedAnswer.getText()).isEqualTo("Let me");
        assertThat(startAnswer(appConversation, "Again")).isNotNull();
    }

    @Test
    void testFinishingTwiceKeepsTheFirstEnd() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "Hello");

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Hi");

        AppConversationMessage secondAnswer = startAnswer(appConversation, "Again");

        assertThat(
            appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.FAILED, "")).isFalse();

        AppConversationMessage storedAnswer = getAnswer(answer);

        assertThat(storedAnswer.getState()).isEqualTo(AppConversationMessageState.COMPLETED);
        assertThat(storedAnswer.getText()).isEqualTo("Hi");
        assertThat(getConversation(appConversation).getRunningMessageId()).isEqualTo(secondAnswer.getId());
    }

    @Test
    void testFirstEndReasonStays() {
        AppConversationMessage answer = startAnswer(createConversation(userId, AGENT_WORKFLOW_UUID), "Hello");

        assertThat(
            appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.APPROVAL)).isTrue();
        assertThat(
            appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.PERSON)).isFalse();
        assertThat(getAnswer(answer).getEndReason()).isEqualTo(AppConversationEndReason.APPROVAL);
    }

    @Test
    void testStoppedAnswerGetsNoJob() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "Hello");

        appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.PERSON);

        assertThatThrownBy(() -> appConversationService.linkJob(answer.getId(), 7L))
            .isInstanceOf(IllegalStateException.class);
        assertThat(getAnswer(answer).getJobId()).isNull();

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.STOPPED, "");

        AppConversationMessage secondAnswer = startAnswer(appConversation, "Again");

        appConversationService.linkJob(secondAnswer.getId(), 8L);

        assertThat(appConversationService.fetchAnswerByJobId(8L)).contains(secondAnswer);
        assertThat(appConversationService.fetchAnswerByJobId(7L)).isEmpty();

        appConversationService.finishAnswer(secondAnswer.getId(), AppConversationMessageState.COMPLETED, "");

        assertThatThrownBy(() -> appConversationService.linkJob(secondAnswer.getId(), 9L))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testLatestConversationSurvivesANewConfirmation() {
        AgentNeed agentNeed = new AgentNeed(UUID.randomUUID(), AGENT_WORKFLOW_UUID, null);

        AppAgent appAgent = appAgentService.confirm(appInstanceId, AGENT_KEY, agentNeed, 1L);

        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        startAnswer(appConversation, "Hello");

        appAgentService.withdraw(appInstanceId, AGENT_KEY, appAgent.getNeedHash());
        appAgentService.confirm(appInstanceId, AGENT_KEY, agentNeed, 1L);

        assertThat(fetchLatestConversationId(userId, AGENT_WORKFLOW_UUID)).isEqualTo(appConversation.getId());
    }

    @Test
    void testLatestConversationIgnoresAnotherAgentUnderTheSameKey() {
        createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversation latestConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        createConversation(userId, OTHER_AGENT_WORKFLOW_UUID);
        createConversation(otherUserId, AGENT_WORKFLOW_UUID);

        assertThat(fetchLatestConversationId(userId, AGENT_WORKFLOW_UUID)).isEqualTo(latestConversation.getId());
    }

    @Test
    void testIdOfAnotherPersonsConversationIsNotFound() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        String publicId = appConversation.getPublicId();

        assertThat(appConversationService.fetchConversation(publicId, appInstanceId, otherUserId)).isEmpty();
        assertThat(appConversationService.fetchConversation(publicId, appInstanceId + 1, userId)).isEmpty();
        assertThat(appConversationService.getOrCreateConversation(
            newConversation(publicId, userId, AGENT_WORKFLOW_UUID))).isEqualTo(appConversation);
        assertErrorType(
            () -> appConversationService.getOrCreateConversation(
                newConversation(publicId, otherUserId, AGENT_WORKFLOW_UUID)),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);
        assertErrorType(
            () -> appConversationService.getOrCreateConversation(
                newConversation(publicId, userId, OTHER_AGENT_WORKFLOW_UUID)),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);
    }

    @Test
    void testDeletingTheAppInstanceOrThePersonLeavesAnOwnerlessRow() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
        AppConversation otherConversation = createConversation(otherUserId, AGENT_WORKFLOW_UUID);

        assertThat(appConversationService.getOwnerlessConversations(100)).isEmpty();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);

        assertThat(appConversationService.getOwnerlessConversations(100)).containsExactly(appConversation);

        jdbcTemplate.update("DELETE FROM app_instance WHERE id = ?", appInstanceId);

        assertThat(appConversationService.getOwnerlessConversations(100))
            .containsExactly(appConversation, otherConversation);
        assertThat(appConversationService.getOwnerlessConversations(1)).containsExactly(appConversation);
    }

    @Test
    void testExpiredConversationsAreTheOnesWithoutANewMessage() {
        AppConversation expiredConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        Instant now = Instant.now();

        Instant limit = now.minus(Duration.ofDays(90));

        jdbcTemplate.update("UPDATE app_conversation SET last_message_date = CURRENT_TIMESTAMP - INTERVAL '91' DAY");

        startAnswer(appConversation, "Hello");

        assertThat(appConversationService.getExpiredConversations(limit, 100)).containsExactly(expiredConversation);
    }

    @ParameterizedTest
    @CsvSource({
        "COMPLETED, PERSON, ", "COMPLETED, TIME_LIMIT, ", "COMPLETED, TOO_LONG, TOO_LONG", "STOPPED, PERSON, PERSON",
        "FAILED, PAYMENT_REQUIRED, PAYMENT_REQUIRED"
    })
    void testCompletedAnswerKeepsNoReasonOfAStop(
        AppConversationMessageState state, AppConversationEndReason endReason,
        @Nullable AppConversationEndReason expectedEndReason) {

        AppConversationMessage answer = startAnswer(createConversation(userId, AGENT_WORKFLOW_UUID), "Hello");

        appConversationService.updateEndReason(answer.getId(), endReason);
        appConversationService.finishAnswer(answer.getId(), state, "Hi");

        AppConversationMessage storedAnswer = getAnswer(answer);

        assertThat(storedAnswer.getState()).isEqualTo(state);
        assertThat(storedAnswer.getEndReason()).isEqualTo(expectedEndReason);
    }

    @Test
    void testConversationWhoseDeletionStartedIsClosed() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "Hello");

        assertThat(appConversationService.startDeletion(getConversation(appConversation), Instant.now())).isFalse();

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Hi");

        assertThat(appConversationService.startDeletion(appConversation, Instant.now()))
            .as("a message came after the conversation was read")
            .isFalse();

        AppConversation storedConversation = getConversation(appConversation);

        assertThat(appConversationService.startDeletion(storedConversation, Instant.now())).isTrue();
        assertThat(appConversationService.startDeletion(storedConversation, Instant.now())).isFalse();

        Instant tomorrow = Instant.now()
            .plus(Duration.ofDays(1));

        String publicId = appConversation.getPublicId();

        assertThat(appConversationService.getPartlyDeletedConversations()).containsExactly(appConversation);
        assertThat(appConversationService.getExpiredConversations(tomorrow, 100)).isEmpty();
        assertThat(appConversationService.fetchConversation(publicId, appInstanceId, userId)).isEmpty();
        assertThat(
            appConversationService.fetchLatestConversation(appInstanceId, userId, AGENT_KEY, AGENT_WORKFLOW_UUID))
                .isEmpty();
        assertErrorType(
            () -> appConversationService.getOrCreateConversation(
                newConversation(publicId, userId, AGENT_WORKFLOW_UUID)),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);
        assertErrorType(() -> startAnswer(appConversation, "Hello"), AppErrorType.APP_CONVERSATION_NOT_FOUND);

        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);

        assertThat(appConversationService.getOwnerlessConversations(100)).isEmpty();
    }

    @Test
    void testListHasOnlyTheOwnConversationsOfTheKeyNewestFirst() {
        AppConversation firstConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
        AppConversation secondConversation = createConversation(userId, OTHER_AGENT_WORKFLOW_UUID);

        createConversation(otherUserId, AGENT_WORKFLOW_UUID);

        startAnswer(secondConversation, "Second");

        AppConversationMessage answer = startAnswer(firstConversation, "First" + "x".repeat(500));

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "Answer");

        List<AppConversationSummary> summaries = appConversationService.getConversations(
            appInstanceId, userId, AGENT_KEY, 50);

        assertThat(summaries).extracting(AppConversationSummary::publicId)
            .containsExactly(firstConversation.getPublicId(), secondConversation.getPublicId());
        assertThat(summaries).extracting(AppConversationSummary::firstText)
            .containsExactly("First" + "x".repeat(395), "Second");
        assertThat(summaries).extracting(summary -> summary.runningMessageId() != null)
            .containsExactly(false, true);
        assertThat(summaries).extracting(AppConversationSummary::lastMessageDate)
            .doesNotContainNull();
        assertThat(appConversationService.getConversations(appInstanceId, userId, AGENT_KEY, 1)).hasSize(1);
        assertThat(appConversationService.getConversations(appInstanceId, userId, "other", 50)).isEmpty();
    }

    @Test
    void testDisownedConversationIsClosedAndLeftToTheSweep() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        assertThat(appConversationService.disown(appConversation.getId(), otherUserId)).isFalse();
        assertThat(appConversationService.disown(appConversation.getId(), userId)).isTrue();
        assertThat(appConversationService.disown(appConversation.getId(), userId)).isFalse();

        assertThat(appConversationService.fetchConversation(appConversation.getPublicId(), appInstanceId, userId))
            .isEmpty();
        assertThat(appConversationService.getConversations(appInstanceId, userId, AGENT_KEY, 50)).isEmpty();
        assertThat(appConversationService.getOwnerlessConversations(10)).containsExactly(appConversation);
        assertThatThrownBy(() -> startAnswer(appConversation, "Hello"))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CONVERSATION_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testDeletingAConversationDeletesItsMessages() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
        AppConversation otherConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        startAnswer(appConversation, "Hello");
        startAnswer(otherConversation, "Hello");

        appConversationService.deleteMessages(appConversation.getId());

        assertThat(appConversationService.getMessages(appConversation.getId(), 200)).isEmpty();

        appConversationService.deleteConversation(otherConversation.getId());

        assertThat(appConversationService.getMessages(otherConversation.getId(), 200)).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_conversation", Long.class)).isEqualTo(1);
    }

    @Test
    void testNulIsReplaced() {
        AppConversation appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);

        AppConversationMessage answer = startAnswer(appConversation, "a\u0000b");

        appConversationService.updateText(answer.getId(), "\u0000", Instant.now());
        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, "c\u0000");

        assertThat(appConversationService.getMessages(appConversation.getId(), 200))
            .extracting(AppConversationMessage::getText)
            .containsExactly("a?b", "c?");
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(appErrorType.getErrorKey()));
    }

    private AppConversation createConversation(long conversationUserId, String agentWorkflowUuid) {
        return appConversationService.getOrCreateConversation(
            newConversation(newUuid(), conversationUserId, agentWorkflowUuid));
    }

    private long fetchLatestConversationId(long conversationUserId, String agentWorkflowUuid) {
        AppConversation appConversation = appConversationService.fetchLatestConversation(
            appInstanceId, conversationUserId, AGENT_KEY, agentWorkflowUuid)
            .orElseThrow();

        return appConversation.getId();
    }

    private AppConversationMessage getAnswer(AppConversationMessage answer) {
        return appConversationService.fetchAnswer(answer.getId())
            .orElseThrow();
    }

    private AppConversation getConversation(AppConversation appConversation) {
        return appConversationService.fetchConversation(appConversation.getPublicId(), appInstanceId, userId)
            .orElseThrow();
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

    private AppConversationMessage startAnswer(AppConversation appConversation, String text) {
        return appConversationService.startAnswer(appConversation.getId(), newUuid(), text);
    }
}
