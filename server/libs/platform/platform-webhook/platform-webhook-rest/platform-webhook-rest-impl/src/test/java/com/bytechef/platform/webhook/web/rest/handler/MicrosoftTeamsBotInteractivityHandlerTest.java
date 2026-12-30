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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.botframework.BotFrameworkKeys;
import com.bytechef.platform.botframework.BotFrameworkKeys.SigningKey;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup.Resolution;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler.Result;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class MicrosoftTeamsBotInteractivityHandlerTest {

    private static final String APP_ID = "app-1";
    private static final String APP_TENANT_ID = "11111111-2222-3333-4444-aaaaaaaaaaaa";
    private static final Responder ANA = Responder.microsoftTeamsBot("aad-1", "Ana", Set.of(10L));
    private static final String CARD_TYPE = "application/vnd.microsoft.card.adaptive";
    private static final String FOREIGN_RESUME_ID = createResumeId("foreign");
    private static final KeyPair KEY_PAIR = generateKeyPair();
    private static final String MESSAGE_TYPE = "application/vnd.microsoft.activity.message";
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final KeyPair OTHER_KEY_PAIR = generateKeyPair();
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String RESUME_ID = createResumeId("public");
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";
    private static final String UPDATE_URL = SERVICE_URL + "v3/conversations/C/activities/A";

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
    private final BotFrameworkKeys botFrameworkKeys = mock(BotFrameworkKeys.class);
    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final List<URI> requestUris = new ArrayList<>();
    private final List<Runnable> scheduledUpdates = new ArrayList<>();

    private MicrosoftTeamsBotInteractivityHandler handler;
    private MockRestServiceServer mockRestServiceServer;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .requestInterceptor((request, body, execution) -> {
                requestUris.add(request.getURI());

                return execution.execute(request, body);
            });

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        BotFrameworkTokenVerifier botFrameworkTokenVerifier = new BotFrameworkTokenVerifier(
            botFrameworkKeys, Clock.fixed(NOW, ZoneOffset.UTC));

        handler = new MicrosoftTeamsBotInteractivityHandler(
            approvalResolutionLookup, approvalTokens, botFrameworkTokenVerifier,
            createCardUpdater(restClientBuilder.build(), scheduledUpdates::add), connectionService, jobResumeFacade);

        when(botFrameworkKeys.getSigningKey("key-1"))
            .thenReturn(new SigningKey((RSAPublicKey) KEY_PAIR.getPublic(), List.of("msteams")));
        when(botFrameworkKeys.getSigningKey("skype-key"))
            .thenReturn(new SigningKey((RSAPublicKey) KEY_PAIR.getPublic(), List.of("skype")));
        when(approvalTokens.resolveInnerToken(anyString()))
            .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));
        when(botFrameworkTokens.getToken(APP_TENANT_ID, APP_ID, "secret")).thenReturn("bot-token");
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenReturn(List.of(connection(10, APP_ID, APP_TENANT_ID, "secret")));
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);
    }

    @Test
    void testBadSignatureIs401() {
        assertRefused(401, handler.handle(answerBody(), sign("key-1", claims(), OTHER_KEY_PAIR.getPrivate())));
    }

    @Test
    void testWrongIssuerIs401() {
        assertRefused(401, handler.handle(answerBody(), signWith("iss", "https://evil.example.com")));
    }

    @Test
    void testWrongAudienceIs401() {
        assertRefused(401, handler.handle(answerBody(), signWith("aud", "app-2")));
    }

    @Test
    void testExpiredTokenIs401() {
        assertRefused(401, handler.handle(answerBody(), signWith("exp", NOW.getEpochSecond() - 3600)));
    }

    @Test
    void testServiceAddressMismatchIs401() {
        Map<String, Object> activity = activity(answerData());

        activity.put("serviceUrl", "https://evil.example.com/");

        assertRefused(401, handler.handle(JsonUtils.write(activity), sign()));
    }

    @Test
    void testKeyNotEndorsedForTeamsIs403() {
        assertRefused(403, handler.handle(answerBody(), sign("skype-key", claims(), KEY_PAIR.getPrivate())));
    }

    @Test
    void testOtherChannelIs403() {
        Map<String, Object> activity = activity(answerData());

        activity.put("channelId", "webchat");

        assertRefused(403, handler.handle(JsonUtils.write(activity), sign()));
    }

    @Test
    void testMissingHeaderIs401() {
        assertRefused(401, handler.handle(answerBody(), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "x", "[]", "\"text\"", "null"
    })
    void testUnreadableBodyIs401(String rawBody) {
        assertRefused(401, handler.handle(rawBody, sign()));
    }

    @Test
    void testTooLongBodyIs413() {
        assertRefused(413, handler.handle("x".repeat(1024 * 1024 + 1), sign()));

        verifyNoInteractions(botFrameworkKeys);
    }

    @Test
    void testCardAnswerResumesTheRun() {
        Result result = handler.handle(answerBody(), sign());

        assertAnswerCard(result, "Answered by Ana");

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("question_0", "option_1"), ANA);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testDecisionResumesWithOnlyTheDecision(boolean approved) {
        Map<String, Object> data = data(approved ? "approve" : "discard");

        data.put("approved", !approved);
        data.put("question_0", "option_1");

        Result result = handler.handle(body(data), sign());

        assertAnswerCard(result, approved ? "Approved by Ana" : "Discarded by Ana");

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", approved), ANA);
    }

    @Test
    void testApproveResumesWithApproved() {
        handler.handle(body(data("approve")), sign());

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), ANA);
    }

    @Test
    void testReservedAndNestedValuesNeverReachTheRun() {
        Map<String, Object> data = answerData();

        data.put("approved", true);
        data.put("approvedBy", "admin");
        data.put("answeredBy", "admin");
        data.put("msteams", Map.of("type", "invoke"));
        data.put("list", List.of("a"));

        handler.handle(body(data), sign());

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("question_0", "option_1"), ANA);
    }

    @Test
    void testFieldNamedVerbReachesTheRun() {
        Map<String, Object> data = data("answer");

        data.put("verb", "run");

        handler.handle(body(data), sign());

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("verb", "run"), ANA);
    }

    @Test
    void testCardIsReplacedForEveryone() {
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(method(HttpMethod.PUT))
            .andExpect(header("Authorization", "Bearer bot-token"))
            .andExpect(content().json(updateBody("Answered by Ana"), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        handler.handle(answerBody(), sign());

        runScheduledUpdates();

        mockRestServiceServer.verify();
    }

    @Test
    void testResponseDoesNotWaitForTheUpdate() {
        Result result = handler.handle(answerBody(), sign());

        assertAnswerCard(result, "Answered by Ana");
        assertThat(scheduledUpdates).hasSize(1);

        verifyNoInteractions(botFrameworkTokens);
    }

    @Test
    void testTokenGoesOnlyToTheCheckedAddress() {
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andRespond(withSuccess());

        handler.handle(answerBody(), sign());

        runScheduledUpdates();

        assertThat(requestUris).hasSize(1)
            .allSatisfy(uri -> assertThat(uri.getHost()).isEqualTo("smba.trafficmanager.net"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://evil.example.com/", "http://smba.trafficmanager.net/emea/",
        "https://smba.trafficmanager.net.evil.example.com/emea/", "https://smba.trafficmanager.net/emea/?x="
    })
    void testTokenNeverGoesToAnotherSignedAddress(String serviceUrl) {
        Map<String, Object> activity = activity(answerData());

        activity.put("serviceUrl", serviceUrl);

        Result result = handler.handle(JsonUtils.write(activity), signWith("serviceurl", serviceUrl));

        assertAnswerCard(result, "Answered by Ana");

        runScheduledUpdates();

        assertThat(requestUris).isEmpty();

        verifyNoInteractions(botFrameworkTokens);
    }

    @Test
    void testIdsAreEncodedInThePath() {
        Map<String, Object> activity = activity(answerData());

        activity.put("conversation", Map.of("id", "19:a/../b@thread.tacv2;messageid=1 2"));
        activity.put("replyToId", "1:/?#%");

        mockRestServiceServer.expect(
            requestTo(
                SERVICE_URL + "v3/conversations/19%3Aa%2F..%2Fb%40thread.tacv2%3Bmessageid%3D1%202/activities/" +
                    "1%3A%2F%3F%23%25"))
            .andRespond(withSuccess());

        handler.handle(JsonUtils.write(activity), sign());

        runScheduledUpdates();

        mockRestServiceServer.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", ".", ".."
    })
    void testUnusableIdSkipsTheUpdate(String id) {
        Map<String, Object> activity = activity(answerData());

        activity.put("replyToId", id);

        assertAnswerCard(handler.handle(JsonUtils.write(activity), sign()), "Answered by Ana");

        runScheduledUpdates();

        assertThat(requestUris).isEmpty();
    }

    @Test
    void testRefusedTokenIsRenewedOnce() {
        when(botFrameworkTokens.getToken(APP_TENANT_ID, APP_ID, "secret")).thenReturn("old-token", "new-token");
        when(botFrameworkTokens.invalidateToken(APP_TENANT_ID, APP_ID, "secret", "old-token")).thenReturn(true);

        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(header("Authorization", "Bearer old-token"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(header("Authorization", "Bearer new-token"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        handler.handle(answerBody(), sign());

        runScheduledUpdates();

        mockRestServiceServer.verify();

        verify(botFrameworkTokens, times(1)).invalidateToken(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedUpdateIsLoggedWithoutContent(CapturedOutput capturedOutput) {
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andRespond(withException(new IOException("failure about Ana")));

        Result result = handler.handle(answerBody(), sign());

        runScheduledUpdates();

        assertAnswerCard(result, "Answered by Ana");
        assertThat(capturedOutput.getAll()).contains("Could not update a Microsoft Teams card")
            .doesNotContain("bot-token", "Ana", "aad-1", "option_1", RESUME_ID, SERVICE_URL);
    }

    @Test
    void testRefusedSchedulingDoesNotChangeTheAnswer() {
        MicrosoftTeamsBotInteractivityHandler refusingHandler = new MicrosoftTeamsBotInteractivityHandler(
            approvalResolutionLookup, approvalTokens,
            new BotFrameworkTokenVerifier(botFrameworkKeys, Clock.fixed(NOW, ZoneOffset.UTC)),
            createCardUpdater(RestClient.create(), command -> {
                throw new RejectedExecutionException();
            }), connectionService, jobResumeFacade);

        assertAnswerCard(refusingHandler.handle(answerBody(), sign()), "Answered by Ana");
    }

    @Test
    void testNextCredentialsAreUsedWhenTheFirstGetNoToken() {
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION)).thenReturn(
            List.of(
                connection(9, APP_ID, APP_TENANT_ID, "wrong"), connection(10, APP_ID, APP_TENANT_ID, "secret")));
        when(botFrameworkTokens.getToken(APP_TENANT_ID, APP_ID, "wrong")).thenThrow(new IllegalStateException());

        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(header("Authorization", "Bearer bot-token"))
            .andRespond(withSuccess());

        handler.handle(answerBody(), sign());

        runScheduledUpdates();

        mockRestServiceServer.verify();
    }

    @Test
    void testUnlistedPersonGetsAMessageAndTheCardStays() {
        givenOutcome(JobResumeOutcome.NOT_ALLOWED);

        for (String kind : List.of("answer", "approve", "discard")) {
            assertMessage(handler.handle(body(data(kind)), sign()), JobResumeFacade.NOT_ALLOWED_TEXT);
        }

        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testPersonWithoutAnEntraIdHasAnEmptyId() {
        for (Object from : List.of(Map.of("name", "Ana"), Map.of("aadObjectId", 5, "name", "Ana"))) {
            Map<String, Object> activity = activity(answerData());

            activity.put("from", from);

            handler.handle(JsonUtils.write(activity), sign());
        }

        verify(jobResumeFacade, times(2)).resumeJob(
            RESUME_ID, Map.of("question_0", "option_1"), Responder.microsoftTeamsBot("", "Ana", Set.of(10L)));
    }

    @Test
    void testPersonWithoutANameIsNotNamed() {
        Map<String, Object> activity = activity(answerData());

        activity.remove("from");

        assertAnswerCard(handler.handle(JsonUtils.write(activity), sign()), "Answered");

        verify(jobResumeFacade).resumeJob(
            RESUME_ID, Map.of("question_0", "option_1"), Responder.microsoftTeamsBot("", null, Set.of(10L)));
    }

    @Test
    void testNameIsShownAsPlainText() {
        Map<String, Object> activity = activity(answerData());

        activity.put("from", Map.of("aadObjectId", "aad-1", "name", "[A](https://x)\n{{DATE}} <at>*b*</at> &lt;"));

        assertAnswerCard(
            handler.handle(JsonUtils.write(activity), sign()),
            "Answered by \\[A\\](https://x) {​{DATE}} \\<at\\>\\*b\\*\\</at\\> \\&lt;");
    }

    @Test
    void testPlainMessageIsPassedOn() {
        Map<String, Object> activity = activity(answerData());

        activity.put("type", "message");

        assertPassedOn(activity);
    }

    @Test
    void testOtherInvokesArePassedOn() {
        Map<String, Object> activity = activity(answerData());

        activity.put("name", "task/submit");

        assertPassedOn(activity);
        assertPassedOn(activity(Map.of("question_0", "option_1")));
        assertPassedOn(activity(data("delete")));
    }

    @Test
    void testApproveDataOnAQuestionIsRefused() {
        String text = "This request cannot be approved or discarded here. Open it on the page instead.";

        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isAwaitingAnswer(RESUME_ID)).thenReturn(true);

        assertMessage(handler.handle(body(data("approve")), sign()), text);

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));

        assertMessage(handler.handle(body(data("approve")), sign()), text);
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testAnswerDataOnAnApprovalIsRefused() {
        Map<String, Object> data = answerData();

        data.put("approved", true);

        givenOutcome(JobResumeOutcome.INVALID_ID);

        assertMessage(handler.handle(body(data), sign()), QUESTION_NOT_READY_TEXT);
        assertThat(scheduledUpdates).isEmpty();

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("question_0", "option_1"), ANA);
    }

    @Test
    void testInvalidAnswerTellsWhatIsWrongAndTheCardStays() {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("'Size' is required", "'Count' must be a number")));

        assertMessage(
            handler.handle(answerBody(), sign()),
            "'Size' is required; 'Count' must be a number. Correct the form and send it again, or use the link in " +
                "the message to answer on the page.");
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testLongInvalidAnswerTextIsCut() {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("a".repeat(499) + "😀")));

        assertMessage(
            handler.handle(answerBody(), sign()),
            "a".repeat(499) + "... Correct the form and send it again, or use the link in the message to answer on " +
                "the page.");
    }

    @ParameterizedTest
    @EnumSource(
        value = JobResumeOutcome.class,
        names = {
            "INVALID_ID", "NOT_YET_SUSPENDED", "REVIEWER_REQUIRED", "STREAMING_NOT_ALLOWED"
        })
    void testAnswerThatCannotBeTakenYetKeepsTheCard(JobResumeOutcome outcome) {
        givenOutcome(outcome);

        assertMessage(handler.handle(answerBody(), sign()), QUESTION_NOT_READY_TEXT);
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testQueuedApprovalTellsThePresserAndTheCardStays() {
        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);

        assertMessage(
            handler.handle(body(data("approve")), sign()),
            "This approval is still open, but the run is waiting for another step first. Try again once that step " +
                "is done.");
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testQueuedQuestionTellsThePresserAndTheCardStays() {
        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);

        assertMessage(
            handler.handle(answerBody(), sign()),
            "This request is still open, but the run is waiting for another step first. Try again once that step " +
                "is done.");
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    void testClosedQuestionIsReplaced() {
        givenOutcome(JobResumeOutcome.GONE);

        assertClosed(data("answer"), "This question was already answered or has expired.");

        givenOutcome(JobResumeOutcome.JOB_FAILED);

        assertClosed(data("answer"), "The run ended, so this question can no longer be answered.");
    }

    @Test
    void testClosedApprovalIsReplaced() {
        givenOutcome(JobResumeOutcome.GONE);

        when(approvalResolutionLookup.describe(RESUME_ID))
            .thenReturn(Resolution.RESOLVED, Resolution.EXPIRED, Resolution.UNAVAILABLE);

        assertClosed(data("approve"), "This approval was already resolved.");
        assertClosed(data("approve"), "This approval expired before it was resolved.");
        assertClosed(data("approve"), "This approval is no longer available.");

        givenOutcome(JobResumeOutcome.JOB_FAILED);

        assertClosed(data("discard"), "This approval is no longer available.");
    }

    @ParameterizedTest
    @EnumSource(
        value = JobResumeOutcome.class,
        names = {
            "GONE", "JOB_FAILED"
        })
    void testSecondPressKeepsTheNameOnTheCard(JobResumeOutcome secondOutcome) {
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(content().json(updateBody("Answered by Ana"), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        assertAnswerCard(handler.handle(answerBody(), sign()), "Answered by Ana");

        givenOutcome(secondOutcome);

        assertMessage(
            handler.handle(answerBody(), sign()),
            secondOutcome == JobResumeOutcome.GONE ? "This question was already answered or has expired."
                : "The run ended, so this question can no longer be answered.");

        runScheduledUpdates();

        mockRestServiceServer.verify();

        assertThat(requestUris).hasSize(1);
    }

    @Test
    void testSecondPressHandledFirstKeepsTheNameOnTheCard() {
        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(content().json(updateBody("Answered by Ana"), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        givenOutcome(JobResumeOutcome.GONE);

        handler.handle(answerBody(), sign());

        givenOutcome(JobResumeOutcome.OK);

        handler.handle(answerBody(), sign());

        runScheduledUpdates();

        mockRestServiceServer.verify();

        assertThat(requestUris).hasSize(1);
    }

    @Test
    void testDecisionThatCannotBeTakenKeepsTheCard() {
        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertMessage(handler.handle(body(data("approve")), sign()), "Still preparing. Try again in a moment.");

        givenOutcome(JobResumeOutcome.REVIEWER_REQUIRED);

        assertMessage(
            handler.handle(body(data("approve")), sign()),
            "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.");

        givenOutcome(JobResumeOutcome.INVALID_ID);

        assertMessage(handler.handle(body(data("approve")), sign()), "This approval is no longer available.");
        assertThat(scheduledUpdates).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedResumeKeepsTheCard(CapturedOutput capturedOutput) {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new IllegalStateException("failure about Ana"));

        assertMessage(handler.handle(answerBody(), sign()), QUESTION_NOT_READY_TEXT);
        assertThat(scheduledUpdates).isEmpty();
        assertThat(capturedOutput.getAll())
            .contains("Could not resume the run of job 42 from a Microsoft Teams card", "IllegalStateException")
            .doesNotContain("Ana", "aad-1", "option_1", RESUME_ID);
    }

    @Test
    void testUnreadableResumeIdGetsAMessage() {
        when(approvalTokens.resolveInnerToken(RESUME_ID)).thenReturn(Optional.empty());

        assertMessage(
            handler.handle(answerBody(), sign()), "This question was already answered or has expired.");
        assertMessage(
            handler.handle(body(data("approve")), sign()), "This approval is no longer available.");

        when(approvalTokens.resolveInnerToken(RESUME_ID)).thenReturn(Optional.of("unreadable"));

        assertMessage(
            handler.handle(answerBody(), sign()), "This question was already answered or has expired.");

        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    @Test
    void testResumeIdOfAnotherTenantFindsNoConnection() {
        when(connectionService.getConnections(anyString(), anyInt(), any())).thenAnswer(
            invocation -> "public".equals(TenantContext.getCurrentTenantId())
                ? List.of(connection(10, APP_ID, APP_TENANT_ID, "secret")) : List.of());

        Map<String, Object> data = answerData();

        data.put("resumeId", FOREIGN_RESUME_ID);

        assertRefused(401, handler.handle(body(data), sign()));
        assertThat(
            handler.handle(answerBody(), sign())
                .status()).isEqualTo(200);
    }

    @Test
    void testAppIdOfTheConnectionIsComparedWithoutCaseAndSpaces() {
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenReturn(List.of(connection(10, " APP-1 ", APP_TENANT_ID, "secret")));

        assertAnswerCard(handler.handle(answerBody(), sign()), "Answered by Ana");

        verify(jobResumeFacade).resumeJob(eq(RESUME_ID), any(), eq(ANA));
    }

    @Test
    void testEveryConnectionOfTheBotIsCarried() {
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION)).thenReturn(
            List.of(
                connection(10, APP_ID, APP_TENANT_ID, "secret"), connection(66, "app-2", APP_TENANT_ID, "secret")));
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.EMBEDDED))
            .thenReturn(List.of(connection(12, APP_ID, "example.onmicrosoft.com", "secret")));

        handler.handle(answerBody(), sign());

        verify(jobResumeFacade).resumeJob(
            eq(RESUME_ID), any(), eq(Responder.microsoftTeamsBot("aad-1", "Ana", Set.of(10L, 12L))));
    }

    @Test
    void testConnectionOfAnotherMicrosoftTenantDoesNotCount() {
        Map<String, Object> activity = activity(answerData());

        activity.put("conversation", Map.of("id", "C", "tenantId", "99999999-2222-3333-4444-aaaaaaaaaaaa"));

        assertRefused(401, handler.handle(JsonUtils.write(activity), sign()));

        activity.put("conversation", Map.of("id", "C"));
        activity.put("channelData", Map.of("tenant", Map.of("id", "99999999-2222-3333-4444-aaaaaaaaaaaa")));

        assertRefused(401, handler.handle(JsonUtils.write(activity), sign()));

        activity.put("channelData", Map.of("tenant", Map.of("id", APP_TENANT_ID.toUpperCase())));

        assertAnswerCard(handler.handle(JsonUtils.write(activity), sign()), "Answered by Ana");

        activity.remove("channelData");

        assertAnswerCard(handler.handle(JsonUtils.write(activity), sign()), "Answered by Ana");
    }

    @Test
    void testFailedConnectionLookupIs503() {
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenThrow(new IllegalStateException());

        assertRefused(503, handler.handle(answerBody(), sign()));

        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.EMBEDDED))
            .thenReturn(List.of(connection(10, APP_ID, APP_TENANT_ID, "secret")));

        assertAnswerCard(handler.handle(answerBody(), sign()), "Answered by Ana");
    }

    @Test
    void testUnreadableConnectionDoesNotHideTheNext() {
        Connection unreadableConnection = mock(Connection.class);

        when(unreadableConnection.getParameters()).thenThrow(new IllegalStateException());
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenReturn(List.of(unreadableConnection));

        assertRefused(503, handler.handle(answerBody(), sign()));

        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenReturn(List.of(unreadableConnection, connection(10, APP_ID, APP_TENANT_ID, "secret")));

        assertAnswerCard(handler.handle(answerBody(), sign()), "Answered by Ana");

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("question_0", "option_1"), ANA);
    }

    private static Map<String, Object> activity(Map<String, ?> data) {
        Map<String, Object> activity = new HashMap<>();

        activity.put("type", "invoke");
        activity.put("name", "adaptiveCard/action");
        activity.put("channelId", "msteams");
        activity.put("serviceUrl", SERVICE_URL);
        activity.put("conversation", Map.of("id", "C", "tenantId", APP_TENANT_ID));
        activity.put("replyToId", "A");
        activity.put("from", Map.of("id", "29:1", "aadObjectId", "aad-1", "name", "Ana"));
        activity.put(
            "value",
            Map.of(
                "action", Map.of("type", "Action.Execute", "verb", "bytechef", "data", data), "trigger", "manual"));

        return activity;
    }

    private static String answerBody() {
        return body(answerData());
    }

    private static Map<String, Object> answerData() {
        Map<String, Object> data = data("answer");

        data.put("question_0", "option_1");

        return data;
    }

    private static void assertAnswerCard(Result result, String text) {
        assertThat(result).isEqualTo(
            new Result(200, Map.of("statusCode", 200, "type", CARD_TYPE, "value", card(text)), true));
    }

    private void assertClosed(Map<String, Object> data, String text) {
        mockRestServiceServer.reset();
        scheduledUpdates.clear();

        mockRestServiceServer.expect(requestTo(UPDATE_URL))
            .andExpect(content().json(updateBody(text), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        assertMessage(handler.handle(body(data), sign()), text);

        runScheduledUpdates();

        mockRestServiceServer.verify();
    }

    private static void assertMessage(Result result, String text) {
        assertThat(result).isEqualTo(
            new Result(200, Map.of("statusCode", 200, "type", MESSAGE_TYPE, "value", text), true));
    }

    private void assertPassedOn(Map<String, Object> activity) {
        Result result = handler.handle(JsonUtils.write(activity), sign());

        assertThat(result.handled()).isFalse();
        assertThat(result.body()).isNull();

        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    private void assertRefused(int status, Result result) {
        assertThat(result).isEqualTo(new Result(status, null, true));
        assertThat(scheduledUpdates).isEmpty();

        verify(jobResumeFacade, never()).resumeJob(anyString(), any());
        verify(jobResumeFacade, never()).resumeJob(anyString(), any(), any(Responder.class));
    }

    private static String body(Map<String, ?> data) {
        return JsonUtils.write(activity(data));
    }

    private static Map<String, Object> card(String text) {
        return Map.of(
            "type", "AdaptiveCard", "$schema", "https://adaptivecards.io/schemas/adaptive-card.json", "version", "1.5",
            "fallbackText", text.replaceAll("(?s) by .*", ""), "body",
            List.of(Map.of("type", "TextBlock", "text", text, "wrap", true)));
    }

    private static Map<String, Object> claims() {
        Map<String, Object> claims = new HashMap<>();

        claims.put("iss", "https://api.botframework.com");
        claims.put("aud", APP_ID);
        claims.put("serviceurl", SERVICE_URL);
        claims.put("nbf", NOW.getEpochSecond() - 60);
        claims.put("exp", NOW.getEpochSecond() + 3600);

        return claims;
    }

    private static Connection connection(long id, String clientId, String tenantId, String clientSecret) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(Map.of("clientId", clientId, "clientSecret", clientSecret, "tenantId", tenantId));

        return connection;
    }

    private MicrosoftTeamsBotCardUpdater createCardUpdater(RestClient restClient, Executor updateExecutor) {
        return new MicrosoftTeamsBotCardUpdater(
            new MicrosoftTeamsBotClient(botFrameworkTokens, restClient), Clock.systemUTC(), updateExecutor);
    }

    private static String createResumeId(String tenantId) {
        String resumeId = tenantId + ":42:123e4567-e89b-12d3-a456-426614174000";

        return EncodingUtils.base64EncodeToString(resumeId.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, Object> data(String kind) {
        Map<String, Object> data = new HashMap<>();

        data.put("bytechef", kind);
        data.put("resumeId", RESUME_ID);

        return data;
    }

    private static String encode(Object value) {
        String json = JsonUtils.write(value);

        return encode(json.getBytes(StandardCharsets.UTF_8));
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes);
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

            keyPairGenerator.initialize(2048);

            return keyPairGenerator.generateKeyPair();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void givenOutcome(JobResumeOutcome outcome) {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(outcome);
    }

    private void runScheduledUpdates() {
        scheduledUpdates.forEach(Runnable::run);
    }

    private static String sign() {
        return sign("key-1", claims(), KEY_PAIR.getPrivate());
    }

    private static String sign(String keyId, Map<String, Object> claims, PrivateKey privateKey) {
        String content = encode(Map.of("alg", "RS256", "typ", "JWT", "kid", keyId)) + "." + encode(claims);

        try {
            Signature signature = Signature.getInstance("SHA256withRSA");

            signature.initSign(privateKey);
            signature.update(content.getBytes(StandardCharsets.US_ASCII));

            return "Bearer " + content + "." + encode(signature.sign());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String signWith(String claim, Object value) {
        Map<String, Object> claims = claims();

        claims.put(claim, value);

        return sign("key-1", claims, KEY_PAIR.getPrivate());
    }

    private static String updateBody(String text) {
        return JsonUtils.write(
            Map.of(
                "type", "message", "attachments",
                List.of(Map.of("contentType", "application/vnd.microsoft.card.adaptive", "content", card(text)))));
    }
}
