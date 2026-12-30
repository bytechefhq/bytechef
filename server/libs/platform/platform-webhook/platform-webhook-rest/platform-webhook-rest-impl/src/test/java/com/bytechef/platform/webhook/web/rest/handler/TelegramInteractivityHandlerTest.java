/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup.Resolution;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TelegramInteractivityHandlerTest {

    private static final Map<String, Object> ANA = Map.of(
        "id", 279058397, "first_name", "Ana", "username", "ana");
    private static final Responder ANA_RESPONDER = Responder.telegram("279058397", "@ana", Set.of(10L));
    private static final String BOT_TOKEN = "123456:secret-bot-token";
    private static final Responder JANE = Responder.telegram("279058397", "@jane", Set.of(10L));
    private static final String RESUME_ID = EncodingUtils.base64EncodeToString(
        "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
    private static final String FOREIGN_TENANT_RESUME_ID = EncodingUtils.base64EncodeToString(
        "foreign:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
    private static final String NOT_ALLOWED_NOTE =
        "You can't answer this. Ask the person who set it up for access.";
    private static final String NOT_A_DECISION_NOTE =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String NOT_READY_NOTE =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String OLD_MESSAGE_NOTE =
        "This message is too old to answer here. Use the \"Answer on a page\" link.";
    private static final String SECRET_TOKEN = "webhook-secret";
    private static final String SHORT_ID = "short-id";
    private static final String TELEGRAM_API = "https://api.telegram.org/bot" + BOT_TOKEN + "/";
    private static final String TRIGGER_SECRET_TOKEN = TelegramRequestVerifier.getTriggerSecretToken(BOT_TOKEN);

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ApprovalTokens defaultApprovalTokens = mock(ApprovalTokens.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final Connection connection = new Connection();
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

    private MockRestServiceServer mockRestServiceServer;
    private TelegramInteractivityHandler telegramInteractivityHandler;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        telegramInteractivityHandler = new TelegramInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, defaultApprovalTokens,
            restClientBuilder.build());

        connection.setId(10L);
        connection.setParameters(Map.of("botToken", BOT_TOKEN, "webhookSecretToken", SECRET_TOKEN));

        when(defaultApprovalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(RESUME_ID));
        when(defaultApprovalTokens.resolveInnerToken(anyString()))
            .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));
        when(connectionService.getConnections(eq("telegram"), anyInt(), any())).thenReturn(List.of(connection));
    }

    @Test
    void testValidSecretTokenResolvesTheApprovalAndEditsTheMessage() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andExpect(content().json("{\"callback_query_id\":\"cb-1\"}", JsonCompareMode.STRICT))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andExpect(
                content().json(
                    "{\"chat_id\":7,\"message_id\":9,\"text\":\"✅ Approved by @jane.\"}", JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);

        mockRestServiceServer.verify();
    }

    @Test
    void testGoneClickOnAResolvedApprovalSaysItWasAlreadyResolved() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.RESOLVED);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andExpect(
                content().json(
                    "{\"chat_id\":7,\"message_id\":9,\"text\":\"ℹ️ This approval was already resolved.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        telegramInteractivityHandler.handle(callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        mockRestServiceServer.verify();
    }

    @Test
    void testGoneClickOnAnExpiredApprovalSaysItExpired() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.EXPIRED);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andExpect(
                content().json(
                    "{\"chat_id\":7,\"message_id\":9,\"text\":\"⌛ This approval expired before it was resolved.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        telegramInteractivityHandler.handle(callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        mockRestServiceServer.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedTelegramCallDoesNotLogTheBotToken(CapturedOutput capturedOutput) {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withException(new IOException("connection reset")));
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andRespond(withException(new IOException("connection reset")));

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);
        assertThat(capturedOutput.getAll()).contains("Telegram answerCallbackQuery call with connection 10 failed")
            .doesNotContain(BOT_TOKEN);
    }

    @Test
    void testNotYetSuspendedAnswersTheCallbackAndKeepsTheMessage() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", false)), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andExpect(
                content().json(
                    "{\"callback_query_id\":\"cb-1\",\"text\":\"Still preparing. Try again in a moment.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":d"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testApprovalWithoutAReviewerAnswersTheCallbackAndKeepsTheMessage() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.REVIEWER_REQUIRED);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andExpect(
                content().json(
                    "{\"callback_query_id\":\"cb-1\",\"text\":\"This request needs an identified approver. It is still open under Approval Tasks in ByteChef.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testQueuedApprovalAnswersTheCallbackAndKeepsTheMessage() {
        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andExpect(
                content().json(
                    "{\"callback_query_id\":\"cb-1\",\"text\":\"This approval is still open, but the run is waiting "
                        + "for another step first. Try again once that step is done.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testWrongSecretTokenIsRejectedWithoutResuming() {
        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), "wrong-secret");

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testMissingSecretTokenIsRejectedWithoutResuming() {
        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), null);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testPressVerifiedByAnotherConnectionCarriesOnlyThatConnection() {
        Responder forgedResponder = Responder.telegram("279058397", "@jane", Set.of(66L));

        when(connectionService.getConnections(eq("telegram"), anyInt(), any()))
            .thenReturn(List.of(connection(66, "chosen-secret"), connection));
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), forgedResponder))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo("https://api.telegram.org/bot66:token/answerCallbackQuery"))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andRespond(withSuccess());

        telegramInteractivityHandler.handle(callbackBody(SHORT_ID + ":a"), "chosen-secret");
        telegramInteractivityHandler.handle(callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), forgedResponder);
        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);

        mockRestServiceServer.verify();
    }

    @Test
    void testEveryConnectionThatSharesTheSecretIsCarriedAndTheFirstOneReplies() {
        Set<Long> connectionIds = Set.of(10L, 11L, 12L);

        when(connectionService.getConnections(eq("telegram"), anyInt(), eq(PlatformType.AUTOMATION)))
            .thenReturn(List.of(connection, connection(66, "other-secret"), connection(11, SECRET_TOKEN)));
        when(connectionService.getConnections(eq("telegram"), anyInt(), eq(PlatformType.EMBEDDED)))
            .thenReturn(List.of(connection(12, SECRET_TOKEN)));
        when(
            jobResumeFacade.resumeJob(
                RESUME_ID, Map.of("approved", true), Responder.telegram("279058397", "@jane", connectionIds)))
                    .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);
        when(
            jobResumeFacade.resumeJobWithChoices(
                RESUME_ID, Map.of(0, List.of(0)), Responder.telegram("279058397", "@ana", connectionIds)))
                    .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        for (int index = 0; index < 2; index++) {
            mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
                .andRespond(withSuccess());
        }

        assertHandled(callbackBody(SHORT_ID + ":a"));
        assertHandled(pressBody("p0.0:" + SHORT_ID, ANA, message(keyboard(List.of()))));

        mockRestServiceServer.verify();
    }

    @Test
    void testFailedLookupAfterAMatchKeepsTheMatch() {
        when(connectionService.getConnections(eq("telegram"), anyInt(), eq(PlatformType.EMBEDDED)))
            .thenThrow(new IllegalStateException("database unavailable"));
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());

        assertHandled(callbackBody(SHORT_ID + ":a"));

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);
    }

    @Test
    void testConnectionEnumerationFailureIsReportedAsUnavailable() {
        when(connectionService.getConnections(eq("telegram"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.UNAVAILABLE);

        verifyNeverResumed();
    }

    @Test
    void testUnknownShortIdIsIgnoredAndTheCallbackAnswered() {
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andExpect(
                content().json(
                    "{\"callback_query_id\":\"cb-1\",\"text\":\"This approval is no longer available.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody("unknown:a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.IGNORED);

        verifyNeverResumed();

        mockRestServiceServer.verify();
    }

    @Test
    void testUnknownShortIdWithWrongSecretTokenIsNotAnswered() {
        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            callbackBody("unknown:a"), "wrong-secret");

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.IGNORED);

        verifyNeverResumed();

        mockRestServiceServer.verify();
    }

    @Test
    void testSignedTokenIsUnwrappedBeforeResolvingTheTenant() {
        String signedValue = "v1.9999999999." + RESUME_ID + ".signature";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(signedValue)).thenReturn(Optional.of(RESUME_ID));
        when(approvalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(signedValue));
        when(jobResumeFacade.resumeJob(eq(signedValue), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        TelegramInteractivityHandler signedTokenHandler = handler(approvalTokens);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = signedTokenHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(signedValue, Map.of("approved", true), JANE);
    }

    @Test
    void testUnverifiableSignedTokenIsIgnoredBeforeAnyTenantScopedLookup() {
        String tamperedValue = "v1.9999999999." + FOREIGN_TENANT_RESUME_ID + ".forged";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
        List<String> lookupTenantIds = new ArrayList<>();

        when(approvalTokens.resolveInnerToken(tamperedValue)).thenReturn(Optional.empty());
        when(approvalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(tamperedValue));
        when(connectionService.getConnections(eq("telegram"), anyInt(), any())).thenAnswer(invocation -> {
            lookupTenantIds.add(TenantContext.getCurrentTenantId());

            return List.of(connection);
        });

        TelegramInteractivityHandler signedTokenHandler = handler(approvalTokens);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
            .andRespond(withSuccess());

        TelegramInteractivityHandler.Result result = signedTokenHandler.handle(
            callbackBody(SHORT_ID + ":a"), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.IGNORED);
        assertThat(lookupTenantIds).isNotEmpty()
            .doesNotContain("foreign");

        verifyNeverResumed();
    }

    @Test
    void testOneTapAnswers() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");

        assertHandled(pressBody("p0.1:" + SHORT_ID, List.of(button("Basic", "p0.0:" + SHORT_ID))));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA_RESPONDER);
        verifyNoDecision();

        mockRestServiceServer.verify();
    }

    @Test
    void testQueuedQuestionSaysItWaitsAndKeepsTheMessage() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);

        expectAnswerCallback(
            "This request is still open, but the run is waiting for another step first. Try again once that step " +
                "is done.");

        assertHandled(pressBody("p0.1:" + SHORT_ID, List.of(button("Basic", "p0.0:" + SHORT_ID))));

        mockRestServiceServer.verify();
    }

    @Test
    void testTickIsKeptInTheMessage() {
        expectRedrawnKeyboard(
            List.of(
                button("1.1 Basic", "t0.0"), button("✓ 1.2 Pro", "t0.1"), button("Send", "s:" + SHORT_ID),
                pageButton()));
        expectAnswerCallback(null);

        assertHandled(
            pressBody(
                "t0.1",
                List.of(
                    button("1.1 Basic", "t0.0"), button("1.2 Pro", "t0.1"), button("Send", "s:" + SHORT_ID),
                    pageButton())));

        verifyOnlyChecked();

        mockRestServiceServer.verify();
    }

    @Test
    void testSecondPressOfATickClearsIt() {
        expectRedrawnKeyboard(
            List.of(button("✓ 1.1 Basic", "t0.0"), button("1.2 Pro", "t0.1"), button("Send", "f:" + SHORT_ID)));
        expectAnswerCallback(null);

        assertHandled(
            pressBody(
                "t0.1",
                List.of(
                    button("✓ 1.1 Basic", "t0.0"), button("✓ 1.2 Pro", "t0.1"), button("Send", "f:" + SHORT_ID))));

        mockRestServiceServer.verify();
    }

    @Test
    void testSecondTickOfASingleChoiceMovesIt() {
        expectRedrawnKeyboard(
            List.of(
                button("1.1 Basic", "r0.0"), button("✓ 1.2 Pro", "r0.1"), button("✓ 2.1 Red", "r1.0"),
                button("✓ 3.1 Bag", "t2.0"), button("Send", "s:" + SHORT_ID)));
        expectAnswerCallback(null);

        assertHandled(
            pressBody(
                "r0.1",
                List.of(
                    button("✓ 1.1 Basic", "r0.0"), button("1.2 Pro", "r0.1"), button("✓ 2.1 Red", "r1.0"),
                    button("✓ 3.1 Bag", "t2.0"), button("Send", "s:" + SHORT_ID))));

        verifyOnlyChecked();

        mockRestServiceServer.verify();
    }

    @Test
    void testUnlistedPersonCannotChangeATick() {
        when(jobResumeFacade.checkResponder(RESUME_ID, ANA_RESPONDER)).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        List<String> bodies = List.of(
            pressBody(
                "t0.1",
                List.of(button("✓ 1.1 Basic", "t0.0"), button("1.2 Pro", "t0.1"), button("Send", "s:" + SHORT_ID))),
            pressBody(
                "r0.1",
                List.of(button("✓ 1.1 Basic", "r0.0"), button("1.2 Pro", "r0.1"), button("Send", "f:" + SHORT_ID))));

        for (int index = 0; index < bodies.size(); index++) {
            expectAnswerCallback(NOT_ALLOWED_NOTE);
        }

        for (String body : bodies) {
            assertHandled(body);
        }

        mockRestServiceServer.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedCheckKeepsTheTicksAndSaysToTryAgain(CapturedOutput capturedOutput) {
        when(jobResumeFacade.checkResponder(RESUME_ID, ANA_RESPONDER))
            .thenThrow(new IllegalStateException("secret content"));

        expectAnswerCallback(NOT_READY_NOTE);

        assertHandled(
            pressBody("t0.1", List.of(button("1.1 Basic", "t0.0"), button("1.2 Pro", "t0.1"),
                button("Send", "s:" + SHORT_ID))));

        mockRestServiceServer.verify();

        assertThat(capturedOutput.getAll())
            .contains("Could not check who may answer through Telegram: java.lang.IllegalStateException")
            .doesNotContain("secret content")
            .doesNotContain(RESUME_ID);
    }

    @Test
    void testTickIsRedrawnForEveryOtherOutcome() {
        List<JobResumeOutcome> outcomes = Stream.of(JobResumeOutcome.values())
            .filter(outcome -> outcome != JobResumeOutcome.NOT_ALLOWED)
            .toList();

        for (JobResumeOutcome outcome : outcomes) {
            mockRestServiceServer.reset();

            when(jobResumeFacade.checkResponder(RESUME_ID, ANA_RESPONDER)).thenReturn(outcome);

            expectRedrawnKeyboard(List.of(button("✓ 1.1 Basic", "t0.0"), button("Send", "s:" + SHORT_ID)));
            expectAnswerCallback(null);

            assertHandled(
                pressBody("t0.0", List.of(button("1.1 Basic", "t0.0"), button("Send", "s:" + SHORT_ID))));

            mockRestServiceServer.verify();
        }
    }

    @Test
    void testSendCollectsAllQuestions() {
        Map<Integer, List<Integer>> choices = Map.of(0, List.of(0), 1, List.of(0, 1), 2, List.of(1));

        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, choices, ANA_RESPONDER)).thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");

        assertHandled(
            pressBody(
                "s:" + SHORT_ID,
                List.of(
                    button("✓ 1.1 Basic", "r0.0"), button("1.2 Pro", "r0.1"), button("✓ 2.1 Red", "t1.0"),
                    button("✓ 2.2 Blue", "t1.1"), button("3.1 Bag", "r2.0"), button("✓ 3.2 Box", "r2.1"),
                    button("Send", "s:" + SHORT_ID), pageButton())));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, choices, ANA_RESPONDER);

        mockRestServiceServer.verify();
    }

    @Test
    void testSendWithNothingTickedSaysSo() {
        expectAnswerCallback("Choose an option first.");

        assertHandled(
            pressBody("s:" + SHORT_ID, List.of(button("1.1 Basic", "r0.0"), button("Send", "s:" + SHORT_ID))));

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testFormMayBeSentEmpty() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), ANA_RESPONDER)).thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");

        assertHandled(
            pressBody("f:" + SHORT_ID, List.of(button("1.1 Basic", "r0.0"), button("Send", "f:" + SHORT_ID))));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(), ANA_RESPONDER);

        mockRestServiceServer.verify();
    }

    @Test
    void testMissingRequiredFieldIsNamed() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), ANA_RESPONDER))
            .thenThrow(new ApprovalInputException(List.of("'Size' is required", "'Color' is required")));

        expectAnswerCallback("'Size' is required; 'Color' is required");

        assertHandled(
            pressBody("f:" + SHORT_ID, List.of(button("1.1 Small", "r0.0"), button("Send", "f:" + SHORT_ID))));

        mockRestServiceServer.verify();
    }

    @Test
    void testLongErrorIsCutToTheLimitOfACallbackAnswer() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), ANA_RESPONDER))
            .thenThrow(new ApprovalInputException(List.of("a".repeat(196) + "😀" + "b".repeat(50))));

        expectAnswerCallback("a".repeat(196) + "...");

        assertHandled(
            pressBody("f:" + SHORT_ID, List.of(button("1.1 Small", "r0.0"), button("Send", "f:" + SHORT_ID))));

        mockRestServiceServer.verify();
    }

    @Test
    void testRefusedApprovalIsUnchanged() {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isAwaitingAnswer(RESUME_ID)).thenReturn(false);

        expectAnswerCallback(null);

        mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
            .andExpect(
                content().json(
                    "{\"chat_id\":7,\"message_id\":9,\"text\":\"⚠️ This approval is no longer available.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        assertHandled(callbackBody(SHORT_ID + ":a"));

        mockRestServiceServer.verify();
    }

    @Test
    void testSkippedQuestionIsAllowed() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");

        assertHandled(
            pressBody(
                "s:" + SHORT_ID,
                List.of(
                    button("✓ 1.1 Basic", "r0.0"), button("2.1 Red", "t1.0"), button("Send", "s:" + SHORT_ID))));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER);

        mockRestServiceServer.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "s:", "f:"
    })
    void testOldMessageWithoutButtonsSaysUseTheLink(String prefix) {
        String data = prefix + SHORT_ID;

        Map<String, Object> inaccessibleMessage = Map.of("chat", Map.of("id", 7), "message_id", 9, "date", 0);

        List<String> bodies = List.of(
            pressBody(data, ANA, null), pressBody(data, ANA, "unreadable"), pressBody(data, ANA, inaccessibleMessage),
            pressBody(data, ANA, message(Map.of("inline_keyboard", "unreadable"))),
            pressBody(data, ANA, message(Map.of("inline_keyboard", List.of("unreadable")))),
            pressBody(data, ANA, message(Map.of("inline_keyboard", List.of(List.of(Map.of("text", 1)))))),
            pressBody(
                data, ANA,
                message(Map.of("inline_keyboard", List.of(List.of(Map.of("text", "a", "callback_data", 1)))))));

        for (int index = 0; index < bodies.size(); index++) {
            expectAnswerCallback(OLD_MESSAGE_NOTE);
        }

        for (String body : bodies) {
            assertHandled(body);
        }

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testTickThatCannotBeRedrawnSaysUseTheLink() {
        Map<String, Object> messageWithoutChat = Map.of(
            "message_id", 9, "reply_markup",
            keyboard(List.of(button("1.1 Basic", "t0.0"), button("Send", "s:" + SHORT_ID))));

        List<String> bodies = List.of(
            pressBody("t0.0", ANA, null), pressBody("t0.0", List.of(button("1.1 Basic", "t0.0"))),
            pressBody("t0.0", ANA, messageWithoutChat), pressBody("t0.9", List.of(button("Send", "s:" + SHORT_ID))));

        for (int index = 0; index < bodies.size(); index++) {
            expectAnswerCallback(OLD_MESSAGE_NOTE);
        }

        for (String body : bodies) {
            telegramInteractivityHandler.handle(body, SECRET_TOKEN);
        }

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testOneTapOfAnOldMessageStillAnswers() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback("Answered by @ana.");

        assertHandled(pressBody("p0.1:" + SHORT_ID, ANA, null));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA_RESPONDER);

        mockRestServiceServer.verify();
    }

    @Test
    void testBadSecretIsRefused() {
        List<Map<String, String>> buttons = List.of(
            button("✓ 1.1 Basic", "t0.0"), button("Send", "s:" + SHORT_ID));

        for (String data : List.of("s:" + SHORT_ID, "f:" + SHORT_ID, "p0.0:" + SHORT_ID, "t0.0")) {
            String body = pressBody(data, buttons);

            assertThat(telegramInteractivityHandler.handle(body, "wrong-secret"))
                .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);
            assertThat(telegramInteractivityHandler.handle(body, null))
                .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);
        }

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testUnreadableConnectionsMakeAnAnswerUnavailable() {
        when(connectionService.getConnections(eq("telegram"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        assertThat(telegramInteractivityHandler.handle(pressBody("p0.0:" + SHORT_ID, List.of()), SECRET_TOKEN))
            .isEqualTo(TelegramInteractivityHandler.Result.UNAVAILABLE);

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testUnknownQuestionIdIsAnswered() {
        expectAnswerCallback("This question was already answered or has expired.");

        TelegramInteractivityHandler.Result result = telegramInteractivityHandler.handle(
            pressBody("p0.0:unknown", List.of()), SECRET_TOKEN);

        assertThat(result).isEqualTo(TelegramInteractivityHandler.Result.IGNORED);

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testButtonsOfOtherChannelsSayUseTheLink() {
        expectAnswerCallback("This cannot be answered here. Use the \"Answer on a page\" link.");
        expectAnswerCallback("This cannot be answered here. Use the \"Answer on a page\" link.");

        assertHandled(pressBody("w:" + SHORT_ID, List.of()));
        assertHandled(pressBody("a:" + SHORT_ID, List.of()));

        verifyNoInteractions(jobResumeFacade);

        mockRestServiceServer.verify();
    }

    @Test
    void testQuestionButtonCannotApprove() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        expectAnswerCallback(NOT_READY_NOTE);

        assertHandled(
            pressBody("s:" + SHORT_ID, List.of(button("✓ 1.1 Basic", "r0.0"), button("Send", "s:" + SHORT_ID))));

        verifyNoDecision();

        mockRestServiceServer.verify();
    }

    @Test
    void testNotYetSuspendedQuestionKeepsTheMessage() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        expectAnswerCallback(NOT_READY_NOTE);

        assertHandled(pressBody("p0.0:" + SHORT_ID, List.of()));

        mockRestServiceServer.verify();
    }

    @Test
    void testApproveButtonCannotAnswer() {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));

        expectAnswerCallback(NOT_A_DECISION_NOTE);

        assertHandled(callbackBody(SHORT_ID + ":a"));

        verify(jobResumeFacade, never()).resumeJobWithChoices(any(), any(), any());

        mockRestServiceServer.verify();
    }

    @Test
    void testDiscardButtonOnAWaitingFormKeepsTheMessage() {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", false), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isAwaitingAnswer(RESUME_ID)).thenReturn(true);

        expectAnswerCallback(NOT_A_DECISION_NOTE);

        assertHandled(callbackBody(SHORT_ID + ":d"));

        mockRestServiceServer.verify();
    }

    @Test
    void testClosedQuestionSaysSo() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.GONE);

        expectAnswerCallback(null);
        expectEditedText("This question was already answered or has expired.");

        assertHandled(pressBody("p0.0:" + SHORT_ID, List.of()));

        mockRestServiceServer.verify();
    }

    @Test
    void testFailedRunSaysSo() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.JOB_FAILED);

        expectAnswerCallback(null);
        expectEditedText("The run ended, so this question can no longer be answered.");

        assertHandled(pressBody("p0.0:" + SHORT_ID, List.of()));

        mockRestServiceServer.verify();
    }

    @Test
    void testRaceLoserIsToldItWasAnswered() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK, JobResumeOutcome.GONE);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");
        expectAnswerCallback(null);
        expectEditedText("This question was already answered or has expired.");

        String body = pressBody(
            "s:" + SHORT_ID, List.of(button("✓ 1.1 Basic", "r0.0"), button("Send", "s:" + SHORT_ID)));

        assertHandled(body);
        assertHandled(body);

        mockRestServiceServer.verify();
    }

    @Test
    void testPersonIsNamedFromTheTelegramUserOnly() {
        Map<Map<String, Object>, String> responders = new HashMap<>();

        responders.put(Map.of("id", 279058397, "first_name", "Ana", "username", "ana_k"), "@ana_k");
        responders.put(Map.of("id", 279058397, "first_name", "Ana"), "Ana");
        responders.put(Map.of("id", 279058397, "first_name", "@boss"), "boss");
        responders.put(Map.of("id", 279058397, "first_name", "Ana\n<b>x</b>"), "Ana <b>x</b>");
        responders.put(Map.of("id", 279058397, "first_name", " @ "), null);
        responders.put(Map.of("id", 279058397, "username", 5), null);

        when(jobResumeFacade.resumeJobWithChoices(any(), any(), any())).thenReturn(JobResumeOutcome.OK);

        for (Map.Entry<Map<String, Object>, String> entry : responders.entrySet()) {
            String responder = entry.getValue();

            expectAnswerCallback(null);
            expectEditedText(responder == null ? "Answered." : "Answered by " + responder + ".");
        }

        for (Map.Entry<Map<String, Object>, String> entry : responders.entrySet()) {
            assertHandled(pressBody("p0.0:" + SHORT_ID, entry.getKey(), message(keyboard(List.of()))));
        }

        for (String responder : List.of("@ana_k", "Ana", "boss", "Ana <b>x</b>")) {
            verify(jobResumeFacade)
                .resumeJobWithChoices(
                    RESUME_ID, Map.of(0, List.of(0)), Responder.telegram("279058397", responder, Set.of(10L)));
        }

        mockRestServiceServer.verify();
    }

    @Test
    void testPersonIsIdentifiedByTheTelegramIdOnly() {
        when(jobResumeFacade.resumeJobWithChoices(any(), any(), any())).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        Map<Map<String, Object>, String> ids = new HashMap<>();

        ids.put(Map.of("id", 5000000000L, "username", "ana"), "5000000000");
        ids.put(Map.of("id", "42", "username", "ana"), "42");
        ids.put(Map.of("id", List.of(42), "username", "ana"), "");
        ids.put(Map.of("username", "ana"), "");

        for (int index = 0; index < ids.size(); index++) {
            expectAnswerCallback(NOT_ALLOWED_NOTE);
        }

        for (Map.Entry<Map<String, Object>, String> entry : ids.entrySet()) {
            assertHandled(pressBody("p0.0:" + SHORT_ID, entry.getKey(), message(keyboard(List.of()))));
        }

        verify(jobResumeFacade)
            .resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)),
                Responder.telegram("5000000000", "@ana", Set.of(10L)));
        verify(jobResumeFacade)
            .resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), Responder.telegram("42", "@ana", Set.of(10L)));
        verify(jobResumeFacade, times(2))
            .resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), Responder.telegram("", "@ana", Set.of(10L)));

        mockRestServiceServer.verify();
    }

    @Test
    void testListedPresserIsAccepted() {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectCall("editMessageText", Map.of("chat_id", 7, "message_id", 9, "text", "✅ Approved by @jane."));

        assertHandled(callbackBody(SHORT_ID + ":a"));

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);

        mockRestServiceServer.verify();
    }

    @Test
    void testUnlistedPresserGetsAPrivateNote() {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), any(), eq(JANE))).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        expectAnswerCallback(NOT_ALLOWED_NOTE);
        expectAnswerCallback(NOT_ALLOWED_NOTE);

        assertHandled(callbackBody(SHORT_ID + ":a"));
        assertHandled(callbackBody(SHORT_ID + ":d"));

        mockRestServiceServer.verify();
    }

    @Test
    void testListedPresserAnswersAQuestion() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK);

        expectAnswerCallback(null);
        expectEditedText("Answered by @ana.");

        assertHandled(
            pressBody("s:" + SHORT_ID, List.of(button("✓ 1.1 Basic", "t0.0"), button("Send", "s:" + SHORT_ID))));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER);

        mockRestServiceServer.verify();
    }

    @Test
    void testUnlistedPresserOfAQuestionGetsAPrivateNote() {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        List<String> payloads = List.of("p0.0:" + SHORT_ID, "s:" + SHORT_ID, "f:" + SHORT_ID);

        for (int index = 0; index < payloads.size(); index++) {
            expectAnswerCallback(NOT_ALLOWED_NOTE);
        }

        for (String payload : payloads) {
            assertHandled(pressBody(payload, List.of(button("✓ 1.1 Basic", "t0.0"), button("Send", payload))));
        }

        mockRestServiceServer.verify();
    }

    @Test
    void testAPressThroughTheTriggerIsAcceptedWithoutAWebhookSecretToken() {
        connection.setParameters(Map.of("botToken", BOT_TOKEN));

        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), ANA_RESPONDER))
            .thenReturn(JobResumeOutcome.OK);

        for (int index = 0; index < 2; index++) {
            mockRestServiceServer.expect(requestTo(TELEGRAM_API + "answerCallbackQuery"))
                .andRespond(withSuccess());
            mockRestServiceServer.expect(requestTo(TELEGRAM_API + "editMessageText"))
                .andRespond(withSuccess());
        }

        assertThat(telegramInteractivityHandler.handleFromTrigger(callbackBody(SHORT_ID + ":a"), TRIGGER_SECRET_TOKEN))
            .isEqualTo(TelegramInteractivityHandler.Result.HANDLED);
        assertThat(
            telegramInteractivityHandler.handleFromTrigger(
                pressBody("p0.0:" + SHORT_ID, ANA, message(keyboard(List.of()))), TRIGGER_SECRET_TOKEN))
                    .isEqualTo(TelegramInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testThePublicAddressRefusesTheSecretTokenOfTheTrigger() {
        assertThat(telegramInteractivityHandler.handle(callbackBody(SHORT_ID + ":a"), TRIGGER_SECRET_TOKEN))
            .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testAPressThroughTheTriggerWithAnotherSecretTokenIsRefused() {
        assertThat(telegramInteractivityHandler.handleFromTrigger(callbackBody(SHORT_ID + ":a"), "other"))
            .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);
        assertThat(telegramInteractivityHandler.handleFromTrigger(callbackBody(SHORT_ID + ":a"), null))
            .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testAPressForAnotherTenantIsCheckedAgainstTheConnectionsOfThatTenant() {
        List<String> tenantIds = new ArrayList<>();

        when(defaultApprovalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(FOREIGN_TENANT_RESUME_ID));
        when(connectionService.getConnections(eq("telegram"), anyInt(), any())).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return List.of();
        });

        assertThat(telegramInteractivityHandler.handleFromTrigger(callbackBody(SHORT_ID + ":a"), TRIGGER_SECRET_TOKEN))
            .isEqualTo(TelegramInteractivityHandler.Result.UNAUTHORIZED);
        assertThat(tenantIds).isNotEmpty()
            .containsOnly("foreign");

        verifyNeverResumed();
    }

    @Test
    void testOnlyACallbackQueryIsAPress() {
        assertThat(TelegramInteractivityHandler.isPress(callbackBody(SHORT_ID + ":a"))).isTrue();
        assertThat(TelegramInteractivityHandler.isPress("{\"message\":{\"text\":\"callback_query\"}}")).isFalse();
        assertThat(TelegramInteractivityHandler.isPress("not json")).isFalse();
    }

    private void assertHandled(String body) {
        assertThat(telegramInteractivityHandler.handle(body, SECRET_TOKEN))
            .isEqualTo(TelegramInteractivityHandler.Result.HANDLED);
    }

    private void expectAnswerCallback(String text) {
        Map<String, Object> body = text == null
            ? Map.of("callback_query_id", "cb-1") : Map.of("callback_query_id", "cb-1", "text", text);

        expectCall("answerCallbackQuery", body);
    }

    private void expectCall(String method, Map<String, Object> body) {
        mockRestServiceServer.expect(requestTo(TELEGRAM_API + method))
            .andExpect(content().json(JsonUtils.write(body), JsonCompareMode.STRICT))
            .andRespond(withSuccess());
    }

    private void expectEditedText(String text) {
        expectCall(
            "editMessageText",
            Map.of(
                "chat_id", 7, "message_id", 9, "text", text, "link_preview_options", Map.of("is_disabled", true)));
    }

    private void expectRedrawnKeyboard(List<Map<String, String>> buttons) {
        expectCall(
            "editMessageReplyMarkup", Map.of("chat_id", 7, "message_id", 9, "reply_markup", keyboard(buttons)));
    }

    private void verifyOnlyChecked() {
        verify(jobResumeFacade).checkResponder(RESUME_ID, ANA_RESPONDER);
        verifyNoMoreInteractions(jobResumeFacade);
    }

    private void verifyNoDecision() {
        verify(jobResumeFacade, never()).resumeJob(any(), any());
        verify(jobResumeFacade, never()).resumeJob(any(), any(), any(Responder.class));
    }

    private static Map<String, String> button(String text, String callbackData) {
        return Map.of("text", text, "callback_data", callbackData);
    }

    private static Connection connection(long id, String secretToken) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(Map.of("botToken", id + ":token", "webhookSecretToken", secretToken));

        return connection;
    }

    private static Map<String, Object> keyboard(List<Map<String, String>> buttons) {
        List<List<Map<String, String>>> rows = buttons.stream()
            .map(List::of)
            .toList();

        return Map.of("inline_keyboard", rows);
    }

    private static Map<String, Object> message(Map<String, Object> replyMarkup) {
        return Map.of("chat", Map.of("id", 7), "message_id", 9, "reply_markup", replyMarkup);
    }

    private static Map<String, String> pageButton() {
        return Map.of("text", "Answer on a page", "url", "https://example.com/resume/token");
    }

    private static String pressBody(String data, List<Map<String, String>> buttons) {
        return pressBody(data, ANA, message(keyboard(buttons)));
    }

    private static String pressBody(String data, Map<String, Object> user, Object message) {
        Map<String, Object> callbackQuery = new HashMap<>();

        callbackQuery.put("data", data);
        callbackQuery.put("from", user);
        callbackQuery.put("id", "cb-1");

        if (message != null) {
            callbackQuery.put("message", message);
        }

        return JsonUtils.write(Map.of("callback_query", callbackQuery));
    }

    private TelegramInteractivityHandler handler(ApprovalTokens approvalTokens) {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        return new TelegramInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, approvalTokens,
            restClientBuilder.build());
    }

    private void verifyNeverResumed() {
        verifyNoDecision();

        verify(jobResumeFacade, never()).resumeJobWithAnswers(any(), any(), any(), any());
        verify(jobResumeFacade, never()).resumeJobWithChoices(any(), any(), any());
    }

    private static String callbackBody(String data) {
        return "{\"callback_query\":{\"id\":\"cb-1\",\"from\":{\"id\":279058397,\"username\":\"jane\"},\"data\":\""
            + data +
            "\",\"message\":{\"message_id\":9,\"chat\":{\"id\":7}}}}";
    }
}
