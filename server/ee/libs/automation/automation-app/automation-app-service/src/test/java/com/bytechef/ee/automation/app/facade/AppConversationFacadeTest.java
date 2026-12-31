/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.BuiltInMemory;
import com.bytechef.ee.automation.app.chat.AppChatAgentReader.ChatMemory;
import com.bytechef.ee.automation.app.chat.AppChatAnswerFinisher;
import com.bytechef.ee.automation.app.chat.AppChatAnswerRegistry;
import com.bytechef.ee.automation.app.chat.AppChatFileStore;
import com.bytechef.ee.automation.app.chat.AppChatJobStopper;
import com.bytechef.ee.automation.app.chat.AppChatRequestAnswerer;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.chat.AppConversationMessageReader;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileLimitsDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.AgentReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppChatRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppChatUsageService;
import com.bytechef.ee.automation.app.service.AppConversationFileService;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongConsumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConversationFacadeTest {

    private static final String AGENT_KEY = "support";
    private static final String AGENT_WORKFLOW_UUID = "5f0c2a7e-0000-4000-8000-000000000001";
    private static final long ANSWER_ID = 71L;
    private static final long APP_ID = 11L;
    private static final long APP_INSTANCE_ID = 21L;
    private static final String FILE_ID = "5f0c2a7e-0000-4000-8000-0000000000f1";
    private static final String OTHER_FILE_ID = "5f0c2a7e-0000-4000-8000-0000000000f2";
    private static final long QUESTION_ID = 4001L;
    private static final String CLIENT_MESSAGE_ID = "7a0c2a7e-0000-4000-8000-000000000001";
    private static final String CONVERSATION_ID = "6a0c2a7e-0000-4000-8000-000000000001";
    private static final long CONVERSATION_ROW_ID = 61L;
    private static final long JOB_ID = 99L;
    private static final String MEMORY_ID = "8a0c2a7e-0000-4000-8000-000000000001";
    private static final Instant NOW = Instant.parse("2026-12-31T23:30:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    private static final long USER_ID = 41L;
    private static final String WORKFLOW_ID = "workflow-1";
    private static final long WORKSPACE_ID = 1L;

    private final AppAgentResolver appAgentResolver = mock(AppAgentResolver.class);
    private final AppChatAgentReader appChatAgentReader = mock(AppChatAgentReader.class);
    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppChatJobStopper appChatJobStopper = mock(AppChatJobStopper.class);
    private final AppChatFileStore appChatFileStore = mock(AppChatFileStore.class);
    private final AppChatRequestAnswerer appChatRequestAnswerer = mock(AppChatRequestAnswerer.class);
    private final AppChatUsageService appChatUsageService = mock(AppChatUsageService.class);
    private final AppConversationFileService appConversationFileService = mock(AppConversationFileService.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final AppInstance appInstance = mock(AppInstance.class);
    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final AppReach appReach = mock(AppReach.class);
    private final AppReachResolver appReachResolver = mock(AppReachResolver.class);
    private final AppService appService = mock(AppService.class);
    private final ExternalInvocationRecorder externalInvocationRecorder = mock(ExternalInvocationRecorder.class);
    private final PlatformTransactionManager platformTransactionManager = mock(PlatformTransactionManager.class);
    private final TransactionStatus transactionStatus = mock(TransactionStatus.class);
    private final AtomicBoolean transactionOpen = new AtomicBoolean();
    private final SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);

    private AppConversationMessage answer;
    private AppConversationFacade appConversationFacade;
    private AppPrincipal appPrincipal;
    private ApplicationProperties.App.Chat chat;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        chat = app.getChat();

        chat.setMaxFilesPerMessage(2);
        chat.setMaxMessageLength(8000);
        chat.setMaxPictureSizeBytes(4000);
        chat.setMaxRunningAnswers(3);
        chat.setMaxTextSizeBytes(100);
        chat.setMessagesPerDay(200);
        chat.setMessagesPerDayOfApp(2000);
        chat.setMessagesPerMinute(10);

        appConversationFacade = new AppConversationFacadeImpl(
            appAgentResolver, appChatAgentReader,
            new AppChatAnswerFinisher(
                appChatAnswerRegistry, appChatFileStore, mock(AppConversationRequestService.class),
                appConversationService, applicationProperties, mock(TaskExecutionService.class),
                mock(TaskFileStorage.class)),
            appChatAnswerRegistry, appChatFileStore, appChatJobStopper, new AppChatRateLimiter(applicationProperties),
            appChatRequestAnswerer, appChatUsageService, appConversationFileService,
            new AppConversationMessageReader(
                mock(AppConversationRequestService.class), applicationProperties, mock(ApprovalTokens.class),
                mock(JobService.class)),
            appConversationService, appInstanceService, applicationProperties, appReachResolver,
            appService, Clock.fixed(NOW, ZoneOffset.ofHours(5)), externalInvocationRecorder,
            platformTransactionManager, webhookWorkflowExecutor);

        when(appChatAnswerRegistry.open(ANSWER_ID)).thenReturn(sseStreamBridge);
        when(platformTransactionManager.getTransaction(any())).thenAnswer(invocation -> {
            transactionOpen.set(true);

            return transactionStatus;
        });

        lenient().doAnswer(invocation -> closeTransaction())
            .when(platformTransactionManager)
            .commit(any());
        lenient().doAnswer(invocation -> closeTransaction())
            .when(platformTransactionManager)
            .rollback(any());

        when(appInstance.getAppId()).thenReturn(APP_ID);
        when(appInstance.getEnvironment()).thenReturn(Environment.PRODUCTION);
        when(appInstance.getEnvironmentId()).thenReturn(Environment.PRODUCTION.ordinal());
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.BYTECHEF);
        when(appInstance.getId()).thenReturn(APP_INSTANCE_ID);
        when(appInstance.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);
        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);
        App storedApp = new App();

        storedApp.setStatus(AppStatus.ACTIVE);

        when(appService.getApp(APP_ID)).thenReturn(storedApp);
        when(appReachResolver.getReach(appInstance)).thenReturn(appReach);

        AgentReach agentReach = newAgentReach(31L);

        when(appReach.getAgents(AGENT_KEY)).thenReturn(List.of(agentReach));
        when(appAgentResolver.getAgent(WORKSPACE_ID, Environment.PRODUCTION, agentReach)).thenReturn(
            new ResolvedAgent(5L, WORKFLOW_ID, "chat_1", "Support", Map.of("region", "eu")));
        when(appChatAgentReader.readMemory(WORKFLOW_ID)).thenReturn(
            new ChatMemory(true, new BuiltInMemory(2, "agent-uuid")));
        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY)).thenReturn(1);
        when(appConversationService.getOrCreateConversation(any())).thenReturn(newConversation());

        answer = newAnswer(AppConversationMessageState.RUNNING, null);

        when(appConversationService.startAnswer(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID, "Hello")).thenReturn(answer);
        when(appConversationService.fetchAnswer(ANSWER_ID)).thenAnswer(invocation -> Optional.of(answer));
        when(webhookWorkflowExecutor.executeStreamed(
            anyString(), anyLong(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
                LongConsumer jobCreatedCallback = invocation.getArgument(6);

                jobCreatedCallback.accept(JOB_ID);

                return JOB_ID;
            });

        appPrincipal = new AppPrincipal(
            "public", APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION, new AppUser(USER_ID, "ada"));

        authenticate(appPrincipal);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testChatWithoutAConversation() {
        assertThat(appConversationFacade.getChat(AGENT_KEY))
            .isEqualTo(new AppChatDTO("Support", true, null, 8000, new AppChatFileLimitsDTO(2, 4000, 100)));
    }

    @Test
    void testAnswerToARequestIsPassedOnAndCounted() {
        AppChatRequestDecision appChatRequestDecision = new AppChatRequestDecision(true, null);

        AppConversation appConversation = newConversation();

        appConversation.setRunningMessageId(ANSWER_ID);
        chat.setMessagesPerMinute(1);

        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(appConversation));

        appConversationFacade.answerRequest(CONVERSATION_ID, "r1", appChatRequestDecision);

        verify(appChatRequestAnswerer).answer(answer, "r1", appChatRequestDecision, "ada");
        verify(externalInvocationRecorder).record(any());

        assertThatThrownBy(
            () -> appConversationFacade.answerRequest(CONVERSATION_ID, "r1", appChatRequestDecision))
                .isInstanceOf(AppCallLimitExceededException.class);

        verify(appChatRequestAnswerer).answer(any(), anyString(), any(), anyString());
    }

    @Test
    void testRequestOfAnEndedAnswerIsClosed() {
        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));

        assertError(
            () -> appConversationFacade.answerRequest(CONVERSATION_ID, "r1", new AppChatRequestDecision(true, null)),
            AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verifyNoInteractions(appChatRequestAnswerer);
    }

    @Test
    void testRequestOfSomeoneElseIsNotFound() {
        assertError(
            () -> appConversationFacade.answerRequest(CONVERSATION_ID, "r1", new AppChatRequestDecision(true, null)),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);

        verifyNoInteractions(appChatRequestAnswerer);
    }

    @Test
    void testMemoryKeyIsNotReturned() {
        when(appConversationService.fetchLatestConversation(
            APP_INSTANCE_ID, USER_ID, AGENT_KEY, AGENT_WORKFLOW_UUID)).thenReturn(Optional.of(newConversation()));
        when(appConversationService.getMessages(CONVERSATION_ROW_ID, 200)).thenReturn(List.of(answer));

        AppChatDTO chatDTO = appConversationFacade.getChat(AGENT_KEY);

        assertThat(chatDTO.conversation()).isEqualTo(
            new AppConversationDTO(
                CONVERSATION_ID, List.of(
                    new AppConversationMessageDTO(
                        answer.getPublicId(), AppConversationMessageRole.ASSISTANT,
                        AppConversationMessageState.RUNNING, null, "", List.of(), List.of()))));
        assertThat(String.valueOf(chatDTO)).doesNotContain(MEMORY_ID, "agent-uuid");
    }

    @Test
    void testRunCarriesAppAndPerson() {
        AppConversationMessageDTO messageDTO = sendMessage("Hello");

        assertThat(messageDTO).isEqualTo(new AppConversationMessageDTO(answer));

        verify(webhookWorkflowExecutor).executeStreamed(
            eq(WORKFLOW_ID), eq(5L), eq(PlatformType.AUTOMATION),
            eq(Map.of(
                JobInputConstants.CALLER_INPUT, Map.of("id", USER_ID, "login", "ada"), "region", "eu", "chat_1",
                Map.of("attachments", List.of(), "conversationId", MEMORY_ID, "message", "Hello"),
                JobInputConstants.TRIGGER_NAME_INPUT, "chat_1")),
            eq(AppRunMetadata.of(appPrincipal)), eq(sseStreamBridge), any(LongConsumer.class));
        verify(appConversationService).linkJob(ANSWER_ID, JOB_ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "fromAi('owner')", "${owner}", "=owner"
    })
    @SuppressWarnings("unchecked")
    void testLoginThatLooksLikeAnExpressionIsNotGivenToTheRun(String login) {
        authenticate(
            new AppPrincipal(
                "public", APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION, new AppUser(USER_ID, login)));

        sendMessage("Hello");

        ArgumentCaptor<Map<String, Object>> inputsArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(webhookWorkflowExecutor).executeStreamed(
            eq(WORKFLOW_ID), eq(5L), eq(PlatformType.AUTOMATION), inputsArgumentCaptor.capture(), any(),
            eq(sseStreamBridge), any(LongConsumer.class));

        assertThat(inputsArgumentCaptor.getValue()).doesNotContainKey(JobInputConstants.CALLER_INPUT);
    }

    @Test
    void testFilesOfAMessageGoToTheRun() {
        FileEntry runFile = new FileEntry("notes.txt", "file:///temp/notes.txt");

        when(appConversationService.getQuestionId(answer)).thenReturn(QUESTION_ID);
        when(appConversationFileService.send(List.of(FILE_ID), QUESTION_ID, APP_INSTANCE_ID, USER_ID)).thenReturn(1);
        when(appConversationFileService.getFileInfos(List.of(QUESTION_ID))).thenReturn(
            List.of(new AppConversationFileInfo(FILE_ID, QUESTION_ID, "notes.txt", 100, 2)));
        when(appChatFileStore.copyForRun(QUESTION_ID)).thenAnswer(invocation -> {
            assertThat(transactionOpen).isFalse();

            return List.of(runFile);
        });

        sendMessage("Hello", List.of(FILE_ID));

        verify(webhookWorkflowExecutor).executeStreamed(
            eq(WORKFLOW_ID), eq(5L), eq(PlatformType.AUTOMATION),
            eq(Map.of(
                JobInputConstants.CALLER_INPUT, Map.of("id", USER_ID, "login", "ada"), "region", "eu", "chat_1",
                Map.of("attachments", List.of(runFile), "conversationId", MEMORY_ID, "message", "Hello"),
                JobInputConstants.TRIGGER_NAME_INPUT, "chat_1")),
            eq(AppRunMetadata.of(appPrincipal)), eq(sseStreamBridge), any(LongConsumer.class));
    }

    @Test
    void testMessageWithAnUnknownFileIsNotStored() {
        when(appConversationService.getQuestionId(answer)).thenReturn(QUESTION_ID);

        assertError(() -> sendMessage("Hello", List.of(FILE_ID)), AppErrorType.APP_FILE_NOT_FOUND);

        verify(platformTransactionManager).rollback(any());
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testTextFilesOfAMessageAreLimitedTogether() {
        when(appConversationService.getQuestionId(answer)).thenReturn(QUESTION_ID);
        when(appConversationFileService.send(any(), anyLong(), anyLong(), anyLong())).thenReturn(2);
        when(appConversationFileService.getFileInfos(List.of(QUESTION_ID))).thenReturn(
            List.of(
                new AppConversationFileInfo(FILE_ID, QUESTION_ID, "a.txt", 60, 2),
                new AppConversationFileInfo(OTHER_FILE_ID, QUESTION_ID, "b.csv", 60, 3)));

        assertError(() -> sendMessage("Hello", List.of(FILE_ID, OTHER_FILE_ID)), AppErrorType.APP_FILE_TOO_LARGE);

        verify(platformTransactionManager).rollback(any());
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testWrongFileIdsAreRefused() {
        for (List<String> fileIds : List.of(
            List.of("a"), List.of(FILE_ID, FILE_ID), List.of(FILE_ID, OTHER_FILE_ID, CLIENT_MESSAGE_ID))) {

            assertError(() -> sendMessage("Hello", fileIds), AppErrorType.APP_CHAT_MESSAGE_INVALID);
        }

        verifyNoInteractions(appConversationFileService, webhookWorkflowExecutor);
    }

    @Test
    void testFailedCopyEndsTheAnswer() {
        when(appConversationService.getQuestionId(answer)).thenReturn(QUESTION_ID);
        when(appConversationFileService.send(any(), anyLong(), anyLong(), anyLong())).thenReturn(1);
        when(appChatFileStore.copyForRun(QUESTION_ID)).thenThrow(new IllegalStateException("no storage"));

        sendMessage("Hello", List.of(FILE_ID));

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED);
        verify(appChatFileStore).deleteRunFiles(CONVERSATION_ROW_ID, ANSWER_ID);
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testNewConversationTakesTheKeyOfTheMemory() {
        sendMessage("Hello");

        ArgumentCaptor<AppConversation> conversationCaptor = ArgumentCaptor.forClass(AppConversation.class);

        verify(appConversationService).getOrCreateConversation(conversationCaptor.capture());

        AppConversation appConversation = conversationCaptor.getValue();

        assertThat(appConversation.getPublicId()).isEqualTo(CONVERSATION_ID);
        assertThat(appConversation.getAgentKey()).isEqualTo(AGENT_KEY);
        assertThat(appConversation.getAgentWorkflowUuid()).isEqualTo(AGENT_WORKFLOW_UUID);
        assertThat(appConversation.getMemoryVersion()).isEqualTo(2);
        assertThat(appConversation.getMemoryKey()).isEqualTo(
            "agent-uuid:%s:live:%s".formatted(Environment.PRODUCTION.ordinal(), appConversation.getMemoryId()));
        assertThat(appConversation.getMemoryId()).isNotEqualTo(CONVERSATION_ID);
    }

    @Test
    void testAgentWithoutMemoryStoresNoKey() {
        when(appChatAgentReader.readMemory(WORKFLOW_ID)).thenReturn(new ChatMemory(false, null));

        sendMessage("Hello");

        ArgumentCaptor<AppConversation> conversationCaptor = ArgumentCaptor.forClass(AppConversation.class);

        verify(appConversationService).getOrCreateConversation(conversationCaptor.capture());

        assertThat(conversationCaptor.getValue()).extracting(
            AppConversation::getMemoryKey, AppConversation::getMemoryVersion)
            .containsOnlyNulls();
    }

    @Test
    void testUnconfirmedAgentIsNotFound() {
        assertError(() -> appConversationFacade.getChat("other"), AppErrorType.APP_AGENT_NOT_FOUND);
        assertError(
            () -> appConversationFacade.sendMessage("other", CONVERSATION_ID, CLIENT_MESSAGE_ID, "Hello", List.of()),
            AppErrorType.APP_AGENT_NOT_FOUND);
    }

    @Test
    void testSecondBindingRunsWhenTheFirstIsUnavailable() {
        AgentReach firstReach = newAgentReach(31L);
        AgentReach secondReach = newAgentReach(32L);

        when(appReach.getAgents(AGENT_KEY)).thenReturn(List.of(firstReach, secondReach));
        when(appAgentResolver.getAgent(WORKSPACE_ID, Environment.PRODUCTION, firstReach)).thenThrow(
            new ConfigurationException("gone", AppErrorType.APP_AGENT_UNAVAILABLE));
        when(appAgentResolver.getAgent(WORKSPACE_ID, Environment.PRODUCTION, secondReach)).thenReturn(
            new ResolvedAgent(6L, WORKFLOW_ID, "chat_1", "Second", Map.of()));

        assertThat(appConversationFacade.getChat(AGENT_KEY)
            .agentLabel()).isEqualTo("Second");
    }

    @Test
    void testAgentIsReadOutsideATransaction() {
        when(appChatAgentReader.readMemory(WORKFLOW_ID)).thenAnswer(invocation -> {
            assertThat(transactionOpen).isFalse();

            return new ChatMemory(true, null);
        });
        doAnswer(invocation -> {
            assertThat(transactionOpen).isFalse();

            return JOB_ID;
        })
            .when(webhookWorkflowExecutor)
            .executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any());
        when(appConversationService.startAnswer(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID, "Hello"))
            .thenAnswer(invocation -> {
                assertThat(transactionOpen).isTrue();

                return answer;
            });

        sendMessage("Hello");

        verify(webhookWorkflowExecutor).executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void testAgentUnavailableStoresNothing() {
        when(appAgentResolver.getAgent(anyLong(), any(), any())).thenThrow(
            new ConfigurationException("gone", AppErrorType.APP_AGENT_UNAVAILABLE));

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_AGENT_UNAVAILABLE);

        verifyNoInteractions(appChatUsageService, platformTransactionManager, webhookWorkflowExecutor);
    }

    @Test
    void testMessageOfAnotherAgentsConversationIsNotFound() {
        AppConversation appConversation = newConversation();

        appConversation.setAgentKey("other");

        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(appConversation));
        when(appConversationService.fetchMessage(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID))
            .thenReturn(Optional.of(answer));
        when(appConversationService.getOrCreateConversation(any())).thenThrow(
            new ConfigurationException("Conversation not found", AppErrorType.APP_CONVERSATION_NOT_FOUND));

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_CONVERSATION_NOT_FOUND);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testBlankAndTooLongMessagesAreRefused() {
        assertError(() -> sendMessage(" \n"), AppErrorType.APP_CHAT_MESSAGE_INVALID);
        assertError(() -> sendMessage("a".repeat(8001)), AppErrorType.APP_CHAT_MESSAGE_INVALID);

        String longestText = "a".repeat(8000);

        when(appConversationService.startAnswer(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID, longestText))
            .thenReturn(answer);

        assertThat(sendMessage(longestText)).isEqualTo(new AppConversationMessageDTO(answer));
    }

    @Test
    void testIdsMustBeUuids() {
        assertError(
            () -> appConversationFacade.sendMessage(AGENT_KEY, "1", CLIENT_MESSAGE_ID, "Hello", List.of()),
            AppErrorType.APP_CHAT_MESSAGE_INVALID);
        assertError(
            () -> appConversationFacade.sendMessage(AGENT_KEY, CONVERSATION_ID, "1-1-1-1-1", "Hello", List.of()),
            AppErrorType.APP_CHAT_MESSAGE_INVALID);

        verifyNoInteractions(appConversationService);
    }

    @Test
    void testRepeatIsAnsweredEvenWhenTheLimitIsReached() {
        chat.setMessagesPerMinute(1);

        sendMessage("Hello");

        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));
        when(appConversationService.fetchMessage(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID))
            .thenReturn(Optional.of(answer));

        assertThat(sendMessage("Hello")).isEqualTo(new AppConversationMessageDTO(answer));

        verify(webhookWorkflowExecutor, times(1)).executeStreamed(
            anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void testMessageStoredMeanwhileIsNotCounted() {
        when(appConversationService.fetchMessage(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID))
            .thenReturn(Optional.of(answer));

        assertThat(sendMessage("Hello")).isEqualTo(new AppConversationMessageDTO(answer));

        verify(transactionStatus).setRollbackOnly();
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testCollisionWithAnotherMessageIsTriedOnceMore() {
        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY))
            .thenThrow(new DuplicateKeyException("app_chat_usage"))
            .thenReturn(2);

        assertThat(sendMessage("Hello")).isEqualTo(new AppConversationMessageDTO(answer));

        verify(webhookWorkflowExecutor, times(1)).executeStreamed(
            anyString(), anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void testSecondCollisionIsNotFound() {
        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY))
            .thenThrow(new DuplicateKeyException("app_chat_usage"));

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_CONVERSATION_NOT_FOUND);

        verify(appChatUsageService, times(2)).increment(USER_ID, APP_INSTANCE_ID, TODAY);
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testFourthRunningAnswerIsRefused() {
        when(appConversationService.countRunningAnswers(USER_ID)).thenReturn(3);

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_CHAT_ANSWER_RUNNING);

        verify(platformTransactionManager).rollback(transactionStatus);
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testDailyLimitOfThePersonAndOfTheAppInUtc() {
        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY)).thenReturn(200);
        when(appChatUsageService.getTotal(APP_INSTANCE_ID, TODAY)).thenReturn(2000L);

        sendMessage("Hello");

        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY)).thenReturn(201);

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED);

        when(appChatUsageService.increment(USER_ID, APP_INSTANCE_ID, TODAY)).thenReturn(1);
        when(appChatUsageService.getTotal(APP_INSTANCE_ID, TODAY)).thenReturn(2001L);

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED);

        verify(platformTransactionManager, times(2)).rollback(transactionStatus);
    }

    @Test
    void testMinuteLimitTellsWhenToRetry() {
        chat.setMessagesPerMinute(1);

        sendMessage("Hello");

        assertThatThrownBy(() -> sendMessage("Hello"))
            .isInstanceOfSatisfying(
                AppCallLimitExceededException.class,
                exception -> assertThat(exception.getRetryAfterSeconds()).isBetween(1L, 60L));

        verify(appChatUsageService, times(1)).increment(anyLong(), anyLong(), any());
    }

    @Test
    void testFailedStartEndsTheAnswer() {
        doThrow(new IllegalStateException("secret detail"))
            .when(webhookWorkflowExecutor)
            .executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any());

        AppConversationMessage failedAnswer = newAnswer(AppConversationMessageState.FAILED, null);

        when(appConversationService.finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED))
            .thenAnswer(invocation -> {
                answer = failedAnswer;

                return true;
            });

        assertThat(sendMessage("Hello")).isEqualTo(new AppConversationMessageDTO(failedAnswer));

        verify(appChatJobStopper, never()).stop(anyLong());

        ExternalInvocationEvent event = captureEvent();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.errorType()).isEqualTo(IllegalStateException.class.getName());
        assertThat(event.errorMessage()).isNull();
    }

    @Test
    void testStopBeforeTheStartPreventsTheJob() {
        answer = newAnswer(AppConversationMessageState.RUNNING, AppConversationEndReason.PERSON);

        doThrow(new IllegalStateException("takes no job"))
            .when(appConversationService)
            .linkJob(ANSWER_ID, JOB_ID);

        sendMessage("Hello");

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.STOPPED);
    }

    @Test
    void testJobOfAFailedStartIsStopped() {
        doAnswer(invocation -> {
            answer.setJobId(JOB_ID);

            throw new IllegalStateException("broker down");
        })
            .when(webhookWorkflowExecutor)
            .executeStreamed(anyString(), anyLong(), any(), any(), any(), any(), any());

        sendMessage("Hello");

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED);
        verify(appChatJobStopper).stop(JOB_ID);
    }

    @Test
    void testStopNeedsOnlyTheRightToUseTheApp() {
        AppConversation appConversation = newConversation();

        appConversation.setRunningMessageId(ANSWER_ID);
        answer.setJobId(JOB_ID);

        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(appConversation));

        appConversationFacade.stopAnswer(CONVERSATION_ID);

        verify(appConversationService).updateEndReason(ANSWER_ID, AppConversationEndReason.PERSON);
        verify(appChatJobStopper).stop(JOB_ID);
    }

    @Test
    void testStopWithoutARunningAnswerDoesNothing() {
        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));

        appConversationFacade.stopAnswer(CONVERSATION_ID);

        verifyNoInteractions(appChatJobStopper);
    }

    @Test
    void testDeletingStopsTheRunningAnswer() {
        answer.setJobId(JOB_ID);

        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));
        when(appConversationService.disown(CONVERSATION_ROW_ID, USER_ID)).thenReturn(true);
        when(appConversationService.getMessages(CONVERSATION_ROW_ID, 1)).thenReturn(List.of(answer));

        appConversationFacade.deleteConversation(CONVERSATION_ID);

        InOrder inOrder = inOrder(appConversationService, appChatJobStopper);

        inOrder.verify(appConversationService)
            .disown(CONVERSATION_ROW_ID, USER_ID);
        inOrder.verify(appConversationService)
            .updateEndReason(ANSWER_ID, AppConversationEndReason.PERSON);
        inOrder.verify(appChatJobStopper)
            .stop(JOB_ID);

        ExternalInvocationEvent event = captureEvent();

        assertThat(event.source()).isEqualTo(ExternalInvocationSource.APP_AGENT);
        assertThat(event.operationName()).isEqualTo("delete conversation");
        assertThat(event.userId()).isEqualTo(USER_ID);
    }

    @Test
    void testDeletingTwiceAtOnceIsNotFound() {
        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));

        assertError(
            () -> appConversationFacade.deleteConversation(CONVERSATION_ID), AppErrorType.APP_CONVERSATION_NOT_FOUND);

        verifyNoInteractions(appChatJobStopper, externalInvocationRecorder);
    }

    @Test
    void testListNeedsNoAgentAndCutsTheTitles() {
        when(appConversationService.getConversations(APP_INSTANCE_ID, USER_ID, AGENT_KEY, 50)).thenReturn(
            List.of(
                new AppConversationSummary("a", "  Which\n\norders  are late? ", NOW, ANSWER_ID),
                new AppConversationSummary("b", "x".repeat(79) + "\uD83D\uDE00", NOW, null),
                new AppConversationSummary("c", null, NOW, null)));

        assertThat(appConversationFacade.getConversations(AGENT_KEY)).containsExactly(
            new AppConversationSummaryDTO("a", "Which orders are late?", NOW, true),
            new AppConversationSummaryDTO("b", "x".repeat(79), NOW, false),
            new AppConversationSummaryDTO("c", "", NOW, false));

        verifyNoInteractions(appAgentResolver);
    }

    @Test
    void testAuditLineHasNoText() {
        when(appConversationService.startAnswer(CONVERSATION_ROW_ID, CLIENT_MESSAGE_ID, "my secret"))
            .thenReturn(answer);

        sendMessage("my secret");

        ExternalInvocationEvent event = captureEvent();

        assertThat(event.source()).isEqualTo(ExternalInvocationSource.APP_AGENT);
        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
        assertThat(event.appId()).isEqualTo(APP_ID);
        assertThat(event.appInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(event.jobId()).isEqualTo(JOB_ID);
        assertThat(event.userId()).isEqualTo(USER_ID);
        assertThat(String.valueOf(event)).contains(AGENT_KEY)
            .doesNotContain("my secret", MEMORY_ID);
    }

    @Test
    void testConversationBelongsToOneAgent() {
        when(appConversationService.fetchConversation(CONVERSATION_ID, APP_INSTANCE_ID, USER_ID))
            .thenReturn(Optional.of(newConversation()));

        appConversationFacade.requireConversation(AGENT_KEY, CONVERSATION_ID);

        assertError(
            () -> appConversationFacade.requireConversation("sales", CONVERSATION_ID),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);
        assertError(
            () -> appConversationFacade.requireConversation(AGENT_KEY, CLIENT_MESSAGE_ID),
            AppErrorType.APP_CONVERSATION_NOT_FOUND);
    }

    @Test
    void testAppWithoutAPersonIsRefused() {
        authenticate(new AppPrincipal("public", APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION));

        assertError(() -> appConversationFacade.getChat(AGENT_KEY), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appConversationFacade.getConversation(CONVERSATION_ID), AppErrorType.APP_USER_REQUIRED);
        assertError(
            () -> appConversationFacade.requireConversation(AGENT_KEY, CONVERSATION_ID),
            AppErrorType.APP_USER_REQUIRED);
        assertError(() -> sendMessage("Hello"), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appConversationFacade.stopAnswer(CONVERSATION_ID), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appConversationFacade.getConversations(AGENT_KEY), AppErrorType.APP_USER_REQUIRED);
        assertError(() -> appConversationFacade.deleteConversation(CONVERSATION_ID), AppErrorType.APP_USER_REQUIRED);
    }

    @Test
    void testDisabledAppIsRefused() {
        when(appInstance.isEnabled()).thenReturn(false);

        assertError(() -> sendMessage("Hello"), AppErrorType.APP_DISABLED);
        assertError(() -> appConversationFacade.getConversation(CONVERSATION_ID), AppErrorType.APP_DISABLED);
    }

    private static void assertError(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(appErrorType.getErrorKey()));
    }

    private static void authenticate(AppPrincipal appPrincipal) {
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken(appPrincipal, null));
    }

    private ExternalInvocationEvent captureEvent() {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder).record(eventCaptor.capture());

        return eventCaptor.getValue();
    }

    private @Nullable Object closeTransaction() {
        transactionOpen.set(false);

        return null;
    }

    private static AgentReach newAgentReach(long id) {
        return new AgentReach(
            id, AGENT_KEY, new AgentNeed(UUID.randomUUID(), AGENT_WORKFLOW_UUID, "Support"), 5L);
    }

    private static AppConversationMessage newAnswer(
        AppConversationMessageState state, @Nullable AppConversationEndReason endReason) {

        AppConversationMessage answer = new AppConversationMessage();

        answer.setConversationId(CONVERSATION_ROW_ID);
        answer.setId(ANSWER_ID);
        answer.setPublicId("9a0c2a7e-0000-4000-8000-000000000001");
        answer.setRole(AppConversationMessageRole.ASSISTANT);
        answer.setState(state);
        answer.setEndReason(endReason);
        answer.setText("");

        return answer;
    }

    private static AppConversation newConversation() {
        AppConversation appConversation = new AppConversation();

        appConversation.setAgentKey(AGENT_KEY);
        appConversation.setAgentWorkflowUuid(AGENT_WORKFLOW_UUID);
        appConversation.setAppInstanceId(APP_INSTANCE_ID);
        appConversation.setId(CONVERSATION_ROW_ID);
        appConversation.setMemoryId(MEMORY_ID);
        appConversation.setMemoryKey("agent-uuid:2:live:" + MEMORY_ID);
        appConversation.setPublicId(CONVERSATION_ID);
        appConversation.setUserId(USER_ID);

        return appConversation;
    }

    private AppConversationMessageDTO sendMessage(String text) {
        return sendMessage(text, List.of());
    }

    private AppConversationMessageDTO sendMessage(String text, List<String> fileIds) {
        return appConversationFacade.sendMessage(AGENT_KEY, CONVERSATION_ID, CLIENT_MESSAGE_ID, text, fileIds);
    }
}
