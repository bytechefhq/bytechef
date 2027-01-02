/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.chat.AppChatAnswerRegistry;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class, properties = "bytechef.public-url=https://bc.example")
@Import(PostgreSQLContainerConfiguration.class)
class AppConversationFacadeIntTest {

    private static final String AGENT_KEY = "support";
    private static final String TENANT_ID = "public";
    private static final String WORKFLOW_ID = "workflow-1";

    @MockitoBean
    private AppAgentResolver appAgentResolver;

    @Autowired
    private AppChatAnswerRegistry appChatAnswerRegistry;

    @Autowired
    private AppConversationFacade appConversationFacade;

    @Autowired
    private AppInstanceService appInstanceService;

    @MockitoBean
    private AppReachResolver appReachResolver;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    private AppInstance appInstance;
    private long userId;

    @BeforeEach
    void beforeEach() {
        userId = insertUser("ana@example.com");

        App app = new App();

        app.setName("chat");
        app.setOwnerUserId(1L);
        app.setProjectId(1L);

        App createdApp = appService.create(app);

        AppTestFixture appTestFixture = new AppTestFixture(
            appInstanceService, appService, appVersionService, jdbcTemplate);

        appInstance = appTestFixture.insertAppInstance(
            createdApp.getId(), Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        AppReach appReach = mock(AppReach.class);

        when(appReach.getAgents(AGENT_KEY)).thenReturn(
            List.of(
                new AgentReach(
                    1L, AGENT_KEY, new AgentNeed(UUID.randomUUID(), "5f0c2a7e-0000-4000-8000-000000000001", null),
                    5L)));
        when(appReachResolver.getReach(any(AppInstance.class))).thenReturn(appReach);
        when(appAgentResolver.getAgent(anyLong(), any(), any())).thenReturn(
            new ResolvedAgent(5L, WORKFLOW_ID, "chat_1", "Support", Map.of()));

        AtomicLong jobIds = new AtomicLong(500);

        when(webhookWorkflowExecutor.executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any()))
            .thenAnswer(invocation -> {
                LongConsumer jobCreatedCallback = invocation.getArgument(6);
                long jobId = jobIds.incrementAndGet();

                jobCreatedCallback.accept(jobId);

                return jobId;
            });

        authenticate(userId);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        jdbcTemplate.update("DELETE FROM app_conversation");

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login IN ('ana@example.com', 'ben@example.com')");

        reset(webhookWorkflowExecutor);
    }

    @Test
    void testMessageIsStoredAndRead() {
        String conversationId = newUuid();

        AppConversationMessageDTO answer = sendMessage(conversationId, newUuid());

        assertThat(answer.state()).isEqualTo(AppConversationMessageState.RUNNING);

        AppConversationDTO conversation = appConversationFacade.getConversation(conversationId);

        assertThat(conversation.messages()).extracting(AppConversationMessageDTO::text)
            .containsExactly("Hello", "");
        assertThat(appConversationFacade.getChat(AGENT_KEY)
            .conversation()).isEqualTo(conversation);
        assertThat(countMessagesOfToday()).isEqualTo(1);
    }

    @Test
    void testConversationOfAnotherPersonIsNotFound() {
        String conversationId = newUuid();
        String clientMessageId = newUuid();

        sendMessage(conversationId, clientMessageId);

        long otherUserId = insertUser("ben@example.com");

        authenticate(otherUserId);

        assertNotFound(() -> appConversationFacade.getConversation(conversationId));
        assertNotFound(() -> sendMessage(conversationId, clientMessageId));
        assertNotFound(() -> sendMessage(conversationId, newUuid()));
        assertNotFound(() -> appConversationFacade.stopAnswer(conversationId));
        assertThat(appConversationFacade.getChat(AGENT_KEY)
            .conversation()).isNull();

        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken(newPrincipal(otherUserId), null, "ROLE_ADMIN"));

        assertNotFound(() -> appConversationFacade.getConversation(conversationId));

        assertThat(countMessagesOfToday()).isEqualTo(1);
    }

    @Test
    void testRepeatedMessageStartsOneJob() throws Exception {
        String conversationId = newUuid();
        String clientMessageId = newUuid();

        AppConversationMessageDTO answer = sendMessage(conversationId, clientMessageId);

        assertThat(sendMessage(conversationId, clientMessageId)).isEqualTo(answer);

        verifyRuns(1);

        for (int round = 0; round < 5; round++) {
            assertSimultaneousMessagesStartOneJob();
        }

        assertThat(countMessagesOfToday()).isEqualTo(6);

        verifyRuns(6);
    }

    @Test
    void testFailedStartLeavesNoJobAndEndsTheAnswer() {
        doThrow(new IllegalStateException("no broker"))
            .when(webhookWorkflowExecutor)
            .executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any());

        String conversationId = newUuid();

        AppConversationMessageDTO answer = sendMessage(conversationId, newUuid());

        assertThat(answer.state()).isEqualTo(AppConversationMessageState.FAILED);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM app_conversation_message WHERE job_id IS NOT NULL", Integer.class)).isZero();
        assertThat(sendMessage(conversationId, newUuid())
            .state()).isEqualTo(AppConversationMessageState.FAILED);
    }

    @Test
    void testListenerGetsTheTextOfTheRunAndItsEnd() {
        AppChatListener appChatListener = mock(AppChatListener.class);
        String conversationId = newUuid();

        AppConversationMessageDTO answer = sendMessage(conversationId, newUuid());

        appConversationFacade.listen(conversationId, appChatListener);

        verify(appChatListener, timeout(10_000)).onSnapshot(answer);

        ArgumentCaptor<SseStreamBridge> sseStreamBridgeArgumentCaptor = ArgumentCaptor.forClass(SseStreamBridge.class);

        verify(webhookWorkflowExecutor).executeStreamed(
            anyString(), anyLong(), any(), any(), any(), sseStreamBridgeArgumentCaptor.capture(), any());

        SseStreamBridge sseStreamBridge = sseStreamBridgeArgumentCaptor.getValue();

        sseStreamBridge.onEvent("Hello");

        verify(appChatListener, timeout(10_000)).onText(0, "Hello");

        sseStreamBridge.onSuspend();

        await().pollInSameThread()
            .untilAsserted(() -> assertThat(getStoredText(conversationId)).isEqualTo("Hello\n\n"));

        jdbcTemplate.update("UPDATE app_conversation_message SET state = 2 WHERE state = 0");

        appChatAnswerRegistry.saveTexts();

        verify(appChatListener, timeout(10_000)).onEnd(
            new AppConversationMessageDTO(
                answer.id(), AppConversationMessageRole.ASSISTANT, AppConversationMessageState.STOPPED, null,
                "Hello\n\n", List.of(), List.of()));
    }

    @Test
    void testListeningAfterTheEndGivesTheLastAnswerOnce() {
        AppChatListener appChatListener = mock(AppChatListener.class);
        String conversationId = newUuid();

        AppConversationMessageDTO answer = sendMessage(conversationId, newUuid());

        jdbcTemplate.update("UPDATE app_conversation_message SET state = 1, text = 'Hi' WHERE state = 0");
        jdbcTemplate.update("UPDATE app_conversation SET running_message_id = NULL");

        appConversationFacade.listen(conversationId, appChatListener);

        InOrder inOrder = inOrder(appChatListener);

        inOrder.verify(appChatListener)
            .onSnapshot(
                new AppConversationMessageDTO(
                    answer.id(), AppConversationMessageRole.ASSISTANT, AppConversationMessageState.COMPLETED, null,
                    "Hi", List.of(), List.of()));
        inOrder.verify(appChatListener)
            .onClose();
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void testListeningToAnotherPersonsAnswerIsNotFound() {
        AppChatListener appChatListener = mock(AppChatListener.class);
        String conversationId = newUuid();

        sendMessage(conversationId, newUuid());

        authenticate(insertUser("ben@example.com"));

        assertNotFound(() -> appConversationFacade.listen(conversationId, appChatListener));

        verifyNoInteractions(appChatListener);
    }

    private static void assertNotFound(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CONVERSATION_NOT_FOUND.getErrorKey()));
    }

    private void assertSimultaneousMessagesStartOneJob() throws Exception {
        String conversationId = newUuid();
        String clientMessageId = newUuid();
        CountDownLatch startLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<AppConversationMessageDTO> firstFuture = executorService.submit(
                () -> sendAfter(startLatch, conversationId, clientMessageId));
            Future<AppConversationMessageDTO> secondFuture = executorService.submit(
                () -> sendAfter(startLatch, conversationId, clientMessageId));

            startLatch.countDown();

            AppConversationMessageDTO firstAnswer = firstFuture.get(20, TimeUnit.SECONDS);
            AppConversationMessageDTO secondAnswer = secondFuture.get(20, TimeUnit.SECONDS);

            assertThat(firstAnswer.id()).isEqualTo(secondAnswer.id());
        }

        jdbcTemplate.update("UPDATE app_conversation_message SET state = 1");
    }

    private void authenticate(long principalUserId) {
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken(newPrincipal(principalUserId), null));
    }

    private int countMessagesOfToday() {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT SUM(message_count) FROM app_chat_usage", Integer.class));
    }

    private String getStoredText(String conversationId) {
        AppConversationDTO conversation = appConversationFacade.getConversation(conversationId);

        List<AppConversationMessageDTO> messages = conversation.messages();

        AppConversationMessageDTO message = messages.getLast();

        return message.text();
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

    private AppPrincipal newPrincipal(long principalUserId) {
        return new AppPrincipal(
            TENANT_ID, appInstance.getAppId(), appInstance.getId(), 1L, Environment.PRODUCTION,
            new AppUser(principalUserId, "person"));
    }

    private static String newUuid() {
        return String.valueOf(UUID.randomUUID());
    }

    private AppConversationMessageDTO sendAfter(
        CountDownLatch startLatch, String conversationId, String clientMessageId) throws Exception {

        assertThat(startLatch.await(10, TimeUnit.SECONDS)).isTrue();

        return TenantContext.callWithTenantId(TENANT_ID, () -> {
            authenticate(userId);

            try {
                return sendMessage(conversationId, clientMessageId);
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private AppConversationMessageDTO sendMessage(String conversationId, String clientMessageId) {
        return appConversationFacade.sendMessage(AGENT_KEY, conversationId, clientMessageId, "Hello", List.of());
    }

    private void verifyRuns(int count) {
        verify(webhookWorkflowExecutor, times(count)).executeStreamed(
            anyString(), anyLong(), any(), any(), any(), any(), any());
    }
}
