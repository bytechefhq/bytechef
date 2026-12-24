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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup.Resolution;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SlackInteractivityHandlerTest {

    private static final String CORRECT_ANSWER_TEXT =
        "Correct the form and send it again, or use the link in the message to answer on the page.";
    private static final Responder JANE = Responder.slack("U1", "@jane", Set.of(10L));
    private static final Map<String, Object> NOT_ALLOWED_REPLY = Map.of(
        "response_type", "ephemeral", "replace_original", false, "text",
        "You can't answer this. Ask the person who set it up for access.");
    private static final Map<String, Object> NOT_A_DECISION_REPLY = Map.of(
        "response_type", "ephemeral", "replace_original", false, "text",
        "This request cannot be approved or discarded here. Open it on the page instead.");
    private static final String SIGNING_SECRET = "test-signing-secret";

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

    private SlackInteractivityHandler slackInteractivityHandler;

    @BeforeEach
    void setUp() throws Exception {
        slackInteractivityHandler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, null,
            RestClient.create("http://localhost:1"));

        Connection connection = connection(10, SIGNING_SECRET);

        when(connectionService.getConnections(eq("slack"), anyInt(), any())).thenReturn(List.of(connection));
    }

    @Test
    void testVerifiedApproveCallbackResolvesTheApproval() throws Exception {
        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(anyString(), eq(Map.of("approved", true)), eq(JANE));
    }

    @Test
    void testPressSignedWithAnotherConnectionCarriesOnlyThatConnection() throws Exception {
        when(connectionService.getConnections(eq("slack"), anyInt(), any()))
            .thenReturn(List.of(connection(66, "chosen-secret"), connection(10, SIGNING_SECRET)));

        Responder forgedResponder = Responder.slack("U1", "@jane", Set.of(66L));

        when(jobResumeFacade.resumeJob(defaultResumeId(), Map.of("approved", true), forgedResponder))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);
        when(jobResumeFacade.resumeJob(defaultResumeId(), Map.of("approved", true), JANE))
            .thenReturn(JobResumeOutcome.OK);

        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(NOT_ALLOWED_REPLY);
        questionServer.expect(Map.of("replace_original", true, "text", ":white_check_mark: Approved by @jane."));

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);

        questionServer.handle(rawBody, "chosen-secret");
        questionServer.handle(rawBody, SIGNING_SECRET);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("approved", true), forgedResponder);
        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("approved", true), JANE);

        questionServer.verify();
    }

    @Test
    void testEveryConnectionThatSharesTheSecretIsCarried() throws Exception {
        Responder responder = Responder.slack("U1", "@jane", Set.of(10L, 11L, 12L));

        when(connectionService.getConnections(eq("slack"), anyInt(), eq(PlatformType.AUTOMATION)))
            .thenReturn(
                List.of(
                    connection(10, SIGNING_SECRET), connection(66, "other-secret"), connection(11, SIGNING_SECRET)));
        when(connectionService.getConnections(eq("slack"), anyInt(), eq(PlatformType.EMBEDDED)))
            .thenReturn(List.of(connection(12, SIGNING_SECRET)));
        when(jobResumeFacade.resumeJob(anyString(), any(), eq(responder))).thenReturn(JobResumeOutcome.OK);

        Instant now = Instant.now();

        String timestamp = String.valueOf(now.getEpochSecond());

        for (String rawBody : List.of(
            rawBody(SlackInteractivityHandler.ACTION_APPROVE),
            viewSubmissionBody(SlackInteractivityHandler.CALLBACK_DISCARD_COMMENT, "risky"),
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))))) {

            slackInteractivityHandler.handle(rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));
        }

        verify(jobResumeFacade, times(3)).resumeJob(anyString(), any(), eq(responder));
    }

    @Test
    void testInvalidSignatureIsRejectedWithoutActing() throws Exception {
        String rawBody = rawBody(SlackInteractivityHandler.ACTION_DISCARD);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, "wrong-secret"));

        assertEquals(SlackInteractivityHandler.Result.UNAUTHORIZED, result);

        verifyNeverResumed();
    }

    @Test
    void testConnectionEnumerationFailureIsReportedAsUnavailable() throws Exception {
        when(connectionService.getConnections(eq("slack"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.UNAVAILABLE, result);

        verifyNeverResumed();
    }

    @Test
    void testStaleTimestampIsRejectedWithoutActing() throws Exception {
        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond() - 3600);

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.UNAUTHORIZED, result);

        verifyNeverResumed();
    }

    @Test
    void testUnrelatedActionIsIgnored() {
        String rawBody = rawBody("some_other_action");
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(rawBody, timestamp, "v0=whatever");

        assertEquals(SlackInteractivityHandler.Result.IGNORED, result);

        verifyNeverResumed();
    }

    @Test
    void testVerifiedDiscardWithoutModalResolvesImmediately() throws Exception {
        String rawBody = rawBody(SlackInteractivityHandler.ACTION_DISCARD);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", false)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(anyString(), eq(Map.of("approved", false)), eq(JANE));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testRejectedDiscardModalIsWarnedAboutAndDiscardsWithoutComment(CapturedOutput capturedOutput)
        throws Exception {

        RestClient.Builder restClientBuilder = RestClient.builder();

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, null, restClientBuilder.build());

        Connection connection = new Connection();

        connection.setId(10L);
        connection.setParameters(Map.of("signingSecret", SIGNING_SECRET, "access_token", "xoxb-token"));

        when(connectionService.getConnections(eq("slack"), anyInt(), any())).thenReturn(List.of(connection));
        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", false)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo("https://slack.com/api/views.open"))
            .andRespond(withSuccess("{\"ok\":false,\"error\":\"missing_scope\"}", MediaType.APPLICATION_JSON));
        mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andRespond(withSuccess());

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_DISCARD, defaultResumeId(), "trigger-1");
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = handler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);
        assertThat(capturedOutput.getAll()).contains("Could not open the Slack discard-comment modal")
            .contains("missing_scope");

        verify(jobResumeFacade).resumeJob(anyString(), eq(Map.of("approved", false)), eq(JANE));

        mockRestServiceServer.verify();
    }

    @Test
    void testGoneClickOnAResolvedApprovalSaysItWasAlreadyResolved() throws Exception {
        assertGoneClickRewritesTheMessageWith(Resolution.RESOLVED,
            ":information_source: This approval was already resolved.");
    }

    @Test
    void testGoneClickOnAnExpiredApprovalSaysItExpired() throws Exception {
        assertGoneClickRewritesTheMessageWith(Resolution.EXPIRED,
            ":hourglass: This approval expired before it was resolved.");
    }

    @Test
    void testGoneClickOnACancelledApprovalSaysItIsNoLongerAvailable() throws Exception {
        assertGoneClickRewritesTheMessageWith(
            Resolution.UNAVAILABLE, ":warning: This approval is no longer available.");
    }

    @Test
    void testApproveOfAQueuedApprovalKeepsTheMessageAndRepliesEphemerally() throws Exception {
        assertRefusedDecisionPosts(rawBody(SlackInteractivityHandler.ACTION_APPROVE), true, queuedApprovalReply());
    }

    @Test
    void testDiscardOfAQueuedApprovalKeepsTheMessageAndRepliesEphemerally() throws Exception {
        assertRefusedDecisionPosts(rawBody(SlackInteractivityHandler.ACTION_DISCARD), true, queuedApprovalReply());
    }

    @Test
    void testDiscardWithCommentOfAQueuedApprovalKeepsTheMessageAndRepliesEphemerally() throws Exception {
        assertRefusedDecisionPosts(
            viewSubmissionBody(SlackInteractivityHandler.CALLBACK_DISCARD_COMMENT, "looks risky"), true,
            queuedApprovalReply());
    }

    @Test
    void testInvalidIdOfAnApprovalThatIsNotQueuedRewritesTheMessage() throws Exception {
        assertRefusedDecisionPosts(
            rawBody(SlackInteractivityHandler.ACTION_APPROVE), false,
            Map.of("replace_original", true, "text", ":warning: This approval is no longer available."));
    }

    private void assertRefusedDecisionPosts(String rawBody, boolean queued, Map<String, Object> expectedBody)
        throws Exception {

        Job job = new Job(42L);

        String activeJobResumeId = EncodingUtils.base64EncodeToString(
            "public:42:223e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));

        job.setStatus(Job.Status.STOPPED);
        job.setMetadata(
            queued
                ? Map.of(
                    MetadataConstants.JOB_RESUME_ID, activeJobResumeId, MetadataConstants.QUEUED_SUSPENDS,
                    List.of(Map.of(MetadataConstants.JOB_RESUME_ID, defaultResumeId())))
                : Map.of(MetadataConstants.JOB_RESUME_ID, activeJobResumeId));

        JobService jobService = mock(JobService.class);

        when(jobService.fetchJob(42L)).thenReturn(Optional.of(job));
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        RestClient.Builder restClientBuilder = RestClient.builder();

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            new ApprovalResolutionLookup(jobService, null), connectionService, jobResumeFacade, null,
            restClientBuilder.build());

        mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andExpect(content().json(JsonUtils.write(expectedBody), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = handler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        mockRestServiceServer.verify();
    }

    private static Map<String, Object> queuedApprovalReply() {
        return Map.of(
            "response_type", "ephemeral", "replace_original", false, "text",
            "This approval is still open, but the run is waiting for another step first. "
                + "Try again once that step is done.");
    }

    private void assertGoneClickRewritesTheMessageWith(Resolution resolution, String expectedText)
        throws Exception {

        RestClient.Builder restClientBuilder = RestClient.builder();

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, null, restClientBuilder.build());

        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(defaultResumeId())).thenReturn(resolution);

        mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andExpect(
                content().json(
                    JsonUtils.write(Map.of("replace_original", true, "text", expectedText)), JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        handler.handle(rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testViewSubmissionResolvesWithComment() throws Exception {
        String rawBody = viewSubmissionBody(SlackInteractivityHandler.CALLBACK_DISCARD_COMMENT, "looks risky");
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(
            anyString(), eq(Map.of("approved", false, "comment", "looks risky")), eq(JANE)))
                .thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(
            anyString(), eq(Map.of("approved", false, "comment", "looks risky")), eq(JANE));
    }

    @Test
    void testViewSubmissionWithUnknownCallbackIsIgnored() throws Exception {
        String rawBody = viewSubmissionBody("some_other_modal", "whatever");
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        SlackInteractivityHandler.Result result = slackInteractivityHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.IGNORED, result);

        verifyNeverResumed();
    }

    @Test
    void testSignedTokenValueIsUnwrappedBeforeParsing() throws Exception {
        String innerToken = EncodingUtils.base64EncodeToString(
            "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
        String signedValue = "v1.9999999999." + innerToken + ".signature";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(signedValue)).thenReturn(Optional.of(innerToken));

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, approvalTokens,
            RestClient.create("http://localhost:1"));

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE, signedValue);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(eq(signedValue), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = handler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(eq(signedValue), eq(Map.of("approved", true)), eq(JANE));
    }

    @ParameterizedTest
    @CsvSource({
        "approval_approve, This approval is no longer available.",
        "approval_discard, This approval is no longer available.",
        "form_submit, This question was already answered or has expired.",
        "question_submit, This question was already answered or has expired."
    })
    @ExtendWith(OutputCaptureExtension.class)
    void testExpiredTokenIsLoggedAndTellsThePerson(String actionId, String text, CapturedOutput capturedOutput)
        throws Exception {

        String expiredValue = "v1.9999999999.expired-token.signature";

        QuestionServer questionServer = new QuestionServer(mockUnresolvableToken(expiredValue));

        questionServer.expect(Map.of("response_type", "ephemeral", "replace_original", false, "text", text));

        assertEquals(
            SlackInteractivityHandler.Result.HANDLED,
            questionServer.handle(rawBody(actionId, expiredValue), SIGNING_SECRET));
        assertThat(capturedOutput.getAll()).contains("unverifiable or expired resume id v1.999999999…");

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testExpiredTokenOfADiscardCommentTellsThePerson() throws Exception {
        QuestionServer questionServer = new QuestionServer(mockUnresolvableToken(defaultResumeId()));

        questionServer.expect(
            Map.of(
                "response_type", "ephemeral", "replace_original", false, "text",
                "This approval is no longer available."));

        assertEquals(
            SlackInteractivityHandler.Result.HANDLED,
            questionServer.handle(
                viewSubmissionBody(SlackInteractivityHandler.CALLBACK_DISCARD_COMMENT, "Not now"), SIGNING_SECRET));

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testExpiredTokenWithAWrongSignatureIsIgnoredAndPostsNothing() throws Exception {
        String expiredValue = "v1.9999999999.expired-token.signature";

        QuestionServer questionServer = new QuestionServer(mockUnresolvableToken(expiredValue));

        assertEquals(
            SlackInteractivityHandler.Result.IGNORED,
            questionServer.handle(rawBody("question_submit", expiredValue), "wrong-secret"));

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testNotYetSuspendedLeavesTheCardInPlaceAndRepliesEphemerally() throws Exception {
        RestClient.Builder restClientBuilder = RestClient.builder();

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, null, restClientBuilder.build());

        mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"response_type\":\"ephemeral\",\"replace_original\":false,"
                        + "\"text\":\"Still preparing. Try again in a moment.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        SlackInteractivityHandler.Result result = handler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        mockRestServiceServer.verify();
    }

    @Test
    void testApprovalWithoutAReviewerRepliesEphemerallyAndKeepsTheMessage() throws Exception {
        RestClient.Builder restClientBuilder = RestClient.builder();

        MockRestServiceServer mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        SlackInteractivityHandler handler = new SlackInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, null, restClientBuilder.build());

        mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"response_type\":\"ephemeral\",\"replace_original\":false,"
                        + "\"text\":\"This request needs an identified approver. It is still open under Approval Tasks in ByteChef.\"}",
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());

        String rawBody = rawBody(SlackInteractivityHandler.ACTION_APPROVE);
        String timestamp = String.valueOf(Instant.now()
            .getEpochSecond());

        when(jobResumeFacade.resumeJob(anyString(), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.REVIEWER_REQUIRED);

        SlackInteractivityHandler.Result result = handler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, SIGNING_SECRET));

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        mockRestServiceServer.verify();
    }

    @Test
    void testSingleAnswerResumesTheRun() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of("answer:question_0", radioButtons("option_1")), Map.of("question_0", "option_1"));
    }

    @Test
    void testMultipleAnswerResumesTheRun() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of("answer:question_0", checkboxes("option_0", "option_1")),
            Map.of("question_0", List.of("option_0", "option_1")));
    }

    @Test
    void testOtherAnswerResumesTheRun() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of(
                "answer:question_0", radioButtons(null), "answer:question_0_other", plainTextInput("  Both \n")),
            Map.of("question_0_other", "Both"));
    }

    @Test
    void testOnlyAnsweredQuestionsAreSent() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of(
                "answer:question_0", radioButtons("option_0"), "answer:question_1", checkboxes(),
                "answer:question_1_other", plainTextInput(null), "answer:question_2", Map.of()),
            Map.of("question_0", "option_0"));
    }

    @Test
    void testAnswerWithABadSignatureIsRefused() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))), "wrong-secret");

        assertEquals(SlackInteractivityHandler.Result.UNAUTHORIZED, result);

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testEmptyAnswerWithABadSignatureIsRefusedWithoutAReply() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(questionBody(Map.of()), "wrong-secret");

        assertEquals(SlackInteractivityHandler.Result.UNAUTHORIZED, result);

        questionServer.verify();
    }

    @Test
    void testPickingAnOptionSubmitsNothing() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(List.of("value"), "jane", Map.of("answer:question_0", radioButtons("option_1"))),
            SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.IGNORED, result);

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testOnlyTheFirstActionOfAPayloadIsRead() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(
                List.of("value", SlackInteractivityHandler.ACTION_QUESTION_SUBMIT), "jane",
                Map.of("answer:question_0", radioButtons("option_1"))),
            SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.IGNORED, result);

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testEmptyAnswerKeepsTheMessage() throws Exception {
        assertUnansweredQuestionKeepsTheMessage(
            Map.of("answer:question_0", radioButtons(null), "answer:question_1", checkboxes()));
    }

    @Test
    void testBlankTextKeepsTheMessage() throws Exception {
        assertUnansweredQuestionKeepsTheMessage(Map.of("answer:question_0_other", plainTextInput("  \n ")));
    }

    @Test
    void testMissingStateKeepsTheMessage() throws Exception {
        assertUnansweredQuestionKeepsTheMessage(null);
    }

    @Test
    void testOnlyQuestionFieldsAreRead() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of(
                "answer:question_0", radioButtons("option_1"), "comment_block", plainTextInput("ignored"),
                "approved", radioButtons("true")),
            Map.of("question_0", "option_1"));
    }

    @Test
    void testClosedQuestionSaysSo() throws Exception {
        assertOutcomeReplacesTheMessageWith(
            JobResumeOutcome.GONE, ":information_source: This question was already answered or has expired.");
    }

    @Test
    void testFailedRunSaysTheQuestionCanNoLongerBeAnswered() throws Exception {
        assertOutcomeReplacesTheMessageWith(
            JobResumeOutcome.JOB_FAILED, ":warning: The run ended, so this question can no longer be answered.");
    }

    @Test
    void testRunNotReadyKeepsTheMessage() throws Exception {
        for (JobResumeOutcome outcome : List.of(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.INVALID_ID)) {

            when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(outcome);

            assertAnswerGetsThePrivateNote();
        }
    }

    @Test
    void testInvalidAnswerKeepsTheMessage() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));

        assertAnswerGetsThePrivateNote();
    }

    @Test
    void testUserNameIsEscapedInTheQuestionMessage() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of(
                "replace_original", true, "text", ":white_check_mark: Answered by @&lt;!channel&gt; &amp; co."));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        questionServer.handle(
            questionBody(
                List.of(SlackInteractivityHandler.ACTION_QUESTION_SUBMIT), "<!channel> & co",
                Map.of("answer:question_0", radioButtons("option_1"))),
            SIGNING_SECRET);

        verify(jobResumeFacade).resumeJob(
            defaultResumeId(), Map.of("question_0", "option_1"),
            Responder.slack("U1", "@<!channel> & co", Set.of(10L)));

        questionServer.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedReplyDoesNotLogTheResponseUrl(CapturedOutput capturedOutput) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andRespond(withException(new IOException("connection reset")));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(Map.of("answer:question_0_other", plainTextInput("secret answer"))), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);
        assertThat(capturedOutput.getAll()).contains("Could not update the Slack message")
            .doesNotContain("hooks.slack.invalid")
            .doesNotContain("secret answer")
            .doesNotContain(defaultResumeId());

        questionServer.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedReplyLogsTheClassOfItsCauseOnly(CapturedOutput capturedOutput) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
            .andRespond(withException(new IOException("connection reset")));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        questionServer.handle(
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))), SIGNING_SECRET);

        assertThat(capturedOutput.getAll())
            .contains(
                "Could not update the Slack message: org.springframework.web.client.ResourceAccessException, cause: " +
                    "java.io.IOException")
            .doesNotContain("connection reset");
    }

    @Test
    void testSlackIdsMatchTheOnesOfTheQuestionMessage() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of("replace_original", true, "text", ":white_check_mark: Answered by @jane."));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        questionServer.handle(
            questionBody(
                List.of("question_submit"), "jane",
                Map.of(
                    "answer:question_0",
                    Map.of("value", Map.of("type", "radio_buttons", "selected_option", Map.of("value", "option_1"))))),
            SIGNING_SECRET);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("question_0", "option_1"), JANE);

        questionServer.verify();
    }

    @Test
    void testConnectionEnumerationFailureWithAQuestionIsReportedAsUnavailable() throws Exception {
        when(connectionService.getConnections(eq("slack"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.UNAVAILABLE, result);

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testMalformedPayloadIsIgnored() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        for (String rawBody : List.of("", "payload", "payload=", "payload=not-json", "payload=%7B%22type%22", "a=b")) {
            assertEquals(
                SlackInteractivityHandler.Result.IGNORED, questionServer.handle(rawBody, SIGNING_SECRET), rawBody);
        }

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testQuestionWithMalformedFieldsKeepsTheMessage() throws Exception {
        assertUnansweredQuestionKeepsTheMessage(
            Map.of(
                "answer:question_0", "option_1", "answer:question_1", Map.of("value", "option_1"),
                "answer:question_2", Map.of("value", Map.of("type", "radio_buttons", "selected_option", "option_1")),
                "answer:question_3", Map.of("value", Map.of("type", "checkboxes", "selected_options", "option_1"))));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testQuestionWithAMalformedResumeIdIsIgnored(CapturedOutput capturedOutput) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        SlackInteractivityHandler.Result result = questionServer.handle(
            rawBody("question_submit", "malformed"), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.IGNORED, result);
        assertThat(capturedOutput.getAll())
            .contains(
                "Ignored Slack interactivity callback with a malformed resume id malformed: java.lang.IllegalArgumentException");

        verifyNeverResumed();

        questionServer.verify();
    }

    @Test
    void testFormAnswerFromSlackResumesTheRun() throws Exception {
        assertFormAnswerResumesTheRunWith(
            Map.of("answer:reason", plainTextInput("ok"), "answer:size", radioButtons(null)), Map.of("reason", "ok"));
    }

    @Test
    void testEmptyFormAnswerResumesTheRun() throws Exception {
        assertFormAnswerResumesTheRunWith(
            Map.of("answer:reason", plainTextInput(null), "answer:size", radioButtons(null)), Map.of());
    }

    @Test
    void testSingleSelectAnswerResumesTheRun() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of("answer:color", staticSelect("red")), Map.of("color", "red"));
    }

    @Test
    void testFormAnswerWithoutARequiredFieldKeepsTheMessage() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("'Size' is required", "'A & <B>' is required")));

        assertFormSubmitGetsThePrivateNote(
            Map.of("answer:reason", plainTextInput("ok"), "answer:size", radioButtons(null)),
            "'Size' is required; 'A &amp; &lt;B&gt;' is required. " + CORRECT_ANSWER_TEXT);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("reason", "ok"), JANE);
    }

    @Test
    void testLongFormErrorsAreCut() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("x".repeat(499) + "\uD83D\uDE00 is required")));

        assertFormSubmitGetsThePrivateNote(Map.of(), "x".repeat(499) + "... " + CORRECT_ANSWER_TEXT);
    }

    @Test
    void testRunNotReadyForAFormAnswerKeepsTheMessage() throws Exception {
        for (JobResumeOutcome outcome : List.of(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.INVALID_ID)) {

            when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(outcome);

            assertFormSubmitGetsThePrivateNote(
                Map.of("answer:reason", plainTextInput("ok")),
                "The run cannot take this answer yet. Try again in a moment, or answer on the page.");
        }
    }

    @Test
    void testQueuedFormAnswerSaysItWaitsAndKeepsTheMessage() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isQueued(defaultResumeId())).thenReturn(true);

        assertFormSubmitGetsThePrivateNote(
            Map.of("answer:reason", plainTextInput("ok")),
            "This request is still open, but the run is waiting for another step first. Try again once that step " +
                "is done.");
    }

    @Test
    void testEmptyFormSubmitCannotAnswerAQuestion() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));

        assertFormSubmitGetsThePrivateNote(
            Map.of("answer:question_0", radioButtons(null)), "Answer at least one question. " + CORRECT_ANSWER_TEXT);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of(), JANE);
    }

    @Test
    void testApprovalPressCannotAnswerAForm() throws Exception {
        doThrow(new ApprovalInputException(List.of("'Reason' is required")))
            .when(jobResumeFacade)
            .resumeJob(anyString(), any(), any(Responder.class));

        assertApprovalPressIsAnsweredWith(NOT_A_DECISION_REPLY);

        doReturn(JobResumeOutcome.INVALID_ID)
            .when(jobResumeFacade)
            .resumeJob(anyString(), any(), any(Responder.class));

        when(approvalResolutionLookup.isAwaitingAnswer(defaultResumeId())).thenReturn(true);

        assertApprovalPressIsAnsweredWith(NOT_A_DECISION_REPLY);

        verify(jobResumeFacade, times(2)).resumeJob(defaultResumeId(), Map.of("approved", true), JANE);
    }

    @Test
    void testRefusedPressOnAnApprovalReplacesTheMessage() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        assertApprovalPressIsAnsweredWith(
            Map.of("replace_original", true, "text", ":warning: This approval is no longer available."));
    }

    @Test
    void testPersonWithoutAnIdIsNamedWithABlankId() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        String rawBody = "payload=" + URLEncoder.encode(
            "{\"type\":\"block_actions\",\"user\":{\"username\":\"U1\",\"name\":\"U1\"},"
                + "\"actions\":[{\"action_id\":\"approval_approve\",\"value\":\"" + defaultResumeId() + "\"}]}",
            StandardCharsets.UTF_8);

        new QuestionServer().handle(rawBody, SIGNING_SECRET);

        verify(jobResumeFacade).resumeJob(
            defaultResumeId(), Map.of("approved", true), Responder.slack("", "@U1", Set.of(10L)));
    }

    @Test
    void testFormSubmitCannotApprove() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        assertFormSubmitGetsThePrivateNote(
            Map.of("answer:approved", radioButtons("true"), "answer:reason", plainTextInput("ok")),
            "The run cannot take this answer yet. Try again in a moment, or answer on the page.");

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("approved", "true", "reason", "ok"), JANE);
    }

    @Test
    void testListedPresserIsAccepted() throws Exception {
        when(jobResumeFacade.resumeJob(defaultResumeId(), Map.of("approved", true), JANE))
            .thenReturn(JobResumeOutcome.OK);

        assertApprovalPressIsAnsweredWith(
            Map.of("replace_original", true, "text", ":white_check_mark: Approved by @jane."));

        verify(jobResumeFacade).resumeJob(defaultResumeId(), Map.of("approved", true), JANE);
    }

    @Test
    void testUnlistedPresserGetsAPrivateNote() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), eq(JANE))).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        for (String rawBody : List.of(
            rawBody(SlackInteractivityHandler.ACTION_APPROVE), rawBody(SlackInteractivityHandler.ACTION_DISCARD),
            viewSubmissionBody(SlackInteractivityHandler.CALLBACK_DISCARD_COMMENT, "risky"))) {

            assertPressGetsTheNotAllowedNote(rawBody);
        }
    }

    @Test
    void testUnlistedPresserOfDiscardGetsNoCommentWindow() throws Exception {
        Connection connection = new Connection();

        connection.setId(10L);
        connection.setParameters(Map.of("signingSecret", SIGNING_SECRET, "access_token", "xoxb-token"));

        when(connectionService.getConnections(eq("slack"), anyInt(), any())).thenReturn(List.of(connection));
        when(jobResumeFacade.checkResponder(defaultResumeId(), JANE)).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        assertPressGetsTheNotAllowedNote(
            rawBody(SlackInteractivityHandler.ACTION_DISCARD, defaultResumeId(), "trigger-1"));

        verifyNeverResumed();
    }

    @Test
    void testDiscardOpensTheCommentWindowForEveryOtherOutcome() throws Exception {
        Connection connection = new Connection();

        connection.setId(10L);
        connection.setParameters(Map.of("signingSecret", SIGNING_SECRET, "access_token", "xoxb-token"));

        when(connectionService.getConnections(eq("slack"), anyInt(), any())).thenReturn(List.of(connection));

        for (JobResumeOutcome outcome : JobResumeOutcome.values()) {
            if (outcome == JobResumeOutcome.NOT_ALLOWED) {
                continue;
            }

            when(jobResumeFacade.checkResponder(defaultResumeId(), JANE)).thenReturn(outcome);

            QuestionServer questionServer = new QuestionServer();

            questionServer.expectCommentWindow();

            SlackInteractivityHandler.Result result = questionServer.handle(
                rawBody(SlackInteractivityHandler.ACTION_DISCARD, defaultResumeId(), "trigger-1"), SIGNING_SECRET);

            assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

            questionServer.verify();
        }

        verifyNeverResumed();
    }

    @Test
    void testListedPresserAnswersAQuestion() throws Exception {
        assertAnswerResumesTheRunWith(
            Map.of("answer:question_0", radioButtons("option_1")), Map.of("question_0", "option_1"));
        assertFormAnswerResumesTheRunWith(
            Map.of("answer:reason", plainTextInput("ok")), Map.of("reason", "ok"));
    }

    @Test
    void testUnlistedPresserOfAQuestionGetsAPrivateNote() throws Exception {
        when(jobResumeFacade.resumeJob(anyString(), any(), eq(JANE))).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        assertPressGetsTheNotAllowedNote(questionBody(Map.of("answer:question_0", radioButtons("option_1"))));
        assertPressGetsTheNotAllowedNote(formBody(Map.of("answer:reason", plainTextInput("ok"))));
    }

    private void assertPressGetsTheNotAllowedNote(String rawBody) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(NOT_ALLOWED_REPLY);

        SlackInteractivityHandler.Result result = questionServer.handle(rawBody, SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        questionServer.verify();
    }

    private void assertApprovalPressIsAnsweredWith(Map<String, Object> reply) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(reply);

        SlackInteractivityHandler.Result result = questionServer.handle(
            rawBody(SlackInteractivityHandler.ACTION_APPROVE), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        questionServer.verify();
    }

    private void assertFormAnswerResumesTheRunWith(Map<String, ?> values, Map<String, Object> expectedData)
        throws Exception {

        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of("replace_original", true, "text", ":white_check_mark: Answered by @jane."));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = questionServer.handle(formBody(values), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), expectedData, JANE);

        questionServer.verify();
    }

    private void assertFormSubmitGetsThePrivateNote(Map<String, ?> values, String text) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(Map.of("response_type", "ephemeral", "replace_original", false, "text", text));

        SlackInteractivityHandler.Result result = questionServer.handle(formBody(values), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        questionServer.verify();
    }

    private void assertAnswerResumesTheRunWith(Map<String, ?> values, Map<String, Object> expectedData)
        throws Exception {

        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of("replace_original", true, "text", ":white_check_mark: Answered by @jane."));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        SlackInteractivityHandler.Result result = questionServer.handle(questionBody(values), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verify(jobResumeFacade).resumeJob(defaultResumeId(), expectedData, JANE);

        questionServer.verify();
    }

    private void assertAnswerGetsThePrivateNote() throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of(
                "response_type", "ephemeral", "replace_original", false, "text",
                "The run cannot take this answer yet. Try again in a moment, or answer on the page."));

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        questionServer.verify();
    }

    private void assertOutcomeReplacesTheMessageWith(JobResumeOutcome outcome, String expectedText)
        throws Exception {

        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(Map.of("replace_original", true, "text", expectedText));

        when(jobResumeFacade.resumeJob(anyString(), any(), any(Responder.class))).thenReturn(outcome);

        SlackInteractivityHandler.Result result = questionServer.handle(
            questionBody(Map.of("answer:question_0", radioButtons("option_1"))), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        questionServer.verify();
    }

    private void assertUnansweredQuestionKeepsTheMessage(Map<String, ?> values) throws Exception {
        QuestionServer questionServer = new QuestionServer();

        questionServer.expect(
            Map.of(
                "response_type", "ephemeral", "replace_original", false, "text",
                "Choose an option or type an answer first."));

        SlackInteractivityHandler.Result result = questionServer.handle(questionBody(values), SIGNING_SECRET);

        assertEquals(SlackInteractivityHandler.Result.HANDLED, result);

        verifyNeverResumed();

        questionServer.verify();
    }

    private void verifyNeverResumed() {
        verify(jobResumeFacade, never()).resumeJob(any(), any());
        verify(jobResumeFacade, never()).resumeJob(any(), any(), any(Responder.class));
        verify(jobResumeFacade, never()).resumeJobWithAnswers(any(), any(), any(), any());
        verify(jobResumeFacade, never()).resumeJobWithChoices(any(), any(), any());
    }

    private static Map<String, Object> checkboxes(String... optionValues) {
        List<Map<String, String>> selectedOptions = Arrays.stream(optionValues)
            .map(optionValue -> Map.of("value", optionValue))
            .toList();

        return Map.of("value", Map.of("type", "checkboxes", "selected_options", selectedOptions));
    }

    private static Connection connection(long id, String signingSecret) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(Map.of("signingSecret", signingSecret));

        return connection;
    }

    private static Map<String, Object> plainTextInput(String text) {
        Map<String, Object> element = new HashMap<>();

        element.put("type", "plain_text_input");
        element.put("value", text);

        return Map.of("value", element);
    }

    private static Map<String, Object> radioButtons(String optionValue) {
        Map<String, Object> element = new HashMap<>();

        element.put("type", "radio_buttons");
        element.put("selected_option", optionValue == null ? null : Map.of("value", optionValue));

        return Map.of("value", element);
    }

    private static Map<String, Object> staticSelect(String optionValue) {
        return Map.of("value", Map.of("type", "static_select", "selected_option", Map.of("value", optionValue)));
    }

    private static String formBody(Map<String, ?> values) {
        return questionBody(List.of("form_submit"), "jane", values);
    }

    private static String questionBody(Map<String, ?> values) {
        return questionBody(List.of(SlackInteractivityHandler.ACTION_QUESTION_SUBMIT), "jane", values);
    }

    private static String questionBody(List<String> actionIds, String userName, Map<String, ?> values) {
        List<Map<String, String>> actions = actionIds.stream()
            .map(actionId -> Map.of("action_id", actionId, "value", defaultResumeId()))
            .toList();

        Map<String, Object> payload = new HashMap<>();

        payload.put("type", "block_actions");
        payload.put("user", Map.of("id", "U1", "username", userName));
        payload.put("response_url", "https://hooks.slack.invalid/actions/x");
        payload.put("actions", actions);

        if (values != null) {
            payload.put("state", Map.of("values", values));
        }

        return "payload=" + URLEncoder.encode(JsonUtils.write(payload), StandardCharsets.UTF_8);
    }

    private static String rawBody(String actionId) {
        return rawBody(actionId, defaultResumeId());
    }

    private static String rawBody(String actionId, String value) {
        return rawBody(actionId, value, null);
    }

    private static String rawBody(String actionId, String value, String triggerId) {
        String triggerIdField = triggerId == null ? "" : "\"trigger_id\":\"" + triggerId + "\",";

        String payload = "{\"type\":\"block_actions\"," + triggerIdField
            + "\"user\":{\"id\":\"U1\",\"username\":\"jane\"},\"response_url\":"
            + "\"https://hooks.slack.invalid/actions/x\",\n"
            + " \"actions\":[{\"action_id\":\"" + actionId + "\",\"value\":\"" + value + "\"}]}";

        return "payload=" + URLEncoder.encode(payload, StandardCharsets.UTF_8);
    }

    private static ApprovalTokens mockUnresolvableToken(String token) {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(token)).thenReturn(Optional.empty());

        return approvalTokens;
    }

    private static String defaultResumeId() {
        return EncodingUtils.base64EncodeToString(
            "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
    }

    private static String viewSubmissionBody(String callbackId, String comment) {
        String resumeId = EncodingUtils.base64EncodeToString(
            "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));

        String privateMetadata = JsonUtils.write(
            Map.of("resumeId", resumeId, "responseUrl", "https://hooks.slack.invalid/actions/x"));

        String payload = JsonUtils.write(
            Map.of(
                "type", "view_submission",
                "user", Map.of("id", "U1", "username", "jane"),
                "view", Map.of(
                    "callback_id", callbackId,
                    "private_metadata", privateMetadata,
                    "state", Map.of(
                        "values", Map.of(
                            "comment_block", Map.of("comment", Map.of("value", comment)))))));

        return "payload=" + URLEncoder.encode(payload, StandardCharsets.UTF_8);
    }

    private static String sign(String timestamp, String rawBody, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        HexFormat hexFormat = HexFormat.of();

        return "v0=" + hexFormat.formatHex(
            mac.doFinal(("v0:" + timestamp + ":" + rawBody).getBytes(StandardCharsets.UTF_8)));
    }

    private final class QuestionServer {

        private final MockRestServiceServer mockRestServiceServer;
        private final SlackInteractivityHandler slackInteractivityHandler;

        private QuestionServer() {
            this(mock(ApprovalTokens.class, invocation -> Optional.of(invocation.getArgument(0))));
        }

        private QuestionServer(ApprovalTokens approvalTokens) {
            RestClient.Builder restClientBuilder = RestClient.builder();

            mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
                .build();
            slackInteractivityHandler = new SlackInteractivityHandler(
                approvalResolutionLookup, connectionService, jobResumeFacade, approvalTokens,
                restClientBuilder.build());
        }

        private void expect(Map<String, Object> body) {
            mockRestServiceServer.expect(requestTo("https://hooks.slack.invalid/actions/x"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json(JsonUtils.write(body), JsonCompareMode.STRICT))
                .andRespond(withSuccess());
        }

        private void expectCommentWindow() {
            mockRestServiceServer.expect(requestTo("https://slack.com/api/views.open"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));
        }

        private SlackInteractivityHandler.Result handle(String rawBody, String secret) throws Exception {
            Instant now = Instant.now();

            String timestamp = String.valueOf(now.getEpochSecond());

            return slackInteractivityHandler.handle(rawBody, timestamp, sign(timestamp, rawBody, secret));
        }

        private void verify() {
            mockRestServiceServer.verify();
        }
    }
}
