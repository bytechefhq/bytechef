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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WhatsAppInteractivityHandlerTest {

    private static final String ACCESS_TOKEN = "graph-access-token";
    private static final String APP_SECRET = "app-secret";
    private static final String GRAPH_MESSAGES_URL = "https://graph.facebook.com/v25.0/1234/messages";
    private static final String FOREIGN_TENANT_RESUME_ID = EncodingUtils.base64EncodeToString(
        "foreign:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
    private static final Responder JANE = Responder.whatsApp("15550001", "Jane", Set.of(10L));
    private static final String NOT_ALLOWED_TEXT =
        "You can't answer this. Ask the person who set it up for access.";
    private static final String RESUME_ID = EncodingUtils.base64EncodeToString(
        "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

    private MockRestServiceServer mockRestServiceServer;
    private WhatsAppInteractivityHandler whatsAppInteractivityHandler;

    @BeforeEach
    void setUp() {
        whatsAppInteractivityHandler = handler(null);

        Connection connection = connection(10, APP_SECRET, "1234");

        when(connectionService.getConnections(eq("whatsApp"), anyInt(), any())).thenReturn(List.of(connection));
    }

    @Test
    void testValidSignatureResolvesTheApproval() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);
    }

    @Test
    void testPressSignedWithAnotherConnectionCarriesOnlyThatConnection() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);
        Responder forgedResponder = Responder.whatsApp("15550001", "Jane", Set.of(66L));

        when(connectionService.getConnections(eq("whatsApp"), anyInt(), any()))
            .thenReturn(List.of(connection(66, "chosen-secret", ""), connection(10, APP_SECRET, "1234")));
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), forgedResponder))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, "chosen-secret"));
        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), forgedResponder);
        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);
    }

    @Test
    void testEveryConnectionThatSharesTheSecretIsCarriedAndTheNumberOfTheMessageReplies() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID)
            .replace("\"contacts\"", "\"metadata\":{\"phone_number_id\":\"1234\"},\"contacts\"");

        when(connectionService.getConnections(eq("whatsApp"), anyInt(), eq(PlatformType.AUTOMATION)))
            .thenReturn(
                List.of(
                    connection(11, APP_SECRET, "5678"), connection(66, "other-secret", "1234"),
                    connection(10, APP_SECRET, "1234")));
        when(connectionService.getConnections(eq("whatsApp"), anyInt(), eq(PlatformType.EMBEDDED)))
            .thenReturn(List.of(connection(12, APP_SECRET, "5678")));
        when(
            jobResumeFacade.resumeJob(
                RESUME_ID, Map.of("approved", true),
                Responder.whatsApp("15550001", "Jane", Set.of(10L, 11L, 12L))))
                    .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        expectReply(NOT_ALLOWED_TEXT);

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testSignatureWithTheWrongSecretIsRejectedWithoutResuming() throws Exception {
        String rawBody = buttonReplyBody("d:" + RESUME_ID);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, "wrong-secret"));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testSignatureOverADifferentBodyIsRejectedWithoutResuming() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(buttonReplyBody("d:" + RESUME_ID), APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testMissingSignatureIsRejectedWithoutResuming() {
        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            buttonReplyBody("a:" + RESUME_ID), null);

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);

        verifyNeverResumed();
    }

    @Test
    void testConnectionEnumerationFailureIsReportedAsUnavailable() throws Exception {
        when(connectionService.getConnections(eq("whatsApp"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.UNAVAILABLE);

        verifyNeverResumed();
    }

    @Test
    void testExpiredApprovalRepliesToTheApprover() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.EXPIRED);

        expectReply("⌛ This approval expired before it was resolved.");

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testAPressWithoutAPhoneNumberIsAnsweredWithTheUserId() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID).replace(
            "\"from\":\"15550001\"", "\"from_user_id\":\"US.13491208655302741918\"");

        when(
            jobResumeFacade.resumeJob(
                RESUME_ID, Map.of("approved", true),
                Responder.whatsApp("US.13491208655302741918", "Jane", Set.of(10L))))
                    .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.EXPIRED);

        expectReply("recipient", "US.13491208655302741918", "⌛ This approval expired before it was resolved.");

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testAlreadyResolvedApprovalRepliesThatItWasResolved() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.RESOLVED);

        expectReply("ℹ️ This approval was already resolved.");

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testNotYetSuspendedRepliesToTheApprover() throws Exception {
        String rawBody = buttonReplyBody("d:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", false)), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        expectReply("Still preparing. Try again in a moment.");

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testApprovalWithoutAReviewerRepliesThatTheRequestIsStillOpen() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.REVIEWER_REQUIRED);

        expectReply("This request needs an identified approver. It is still open under Approval Tasks in ByteChef.");

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testQueuedApprovalRepliesThatTheRequestIsStillOpen() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        expectReply(
            "This approval is still open, but the run is waiting for another step first. "
                + "Try again once that step is done.");

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testInvalidIdRepliesThatTheApprovalIsNoLongerAvailable() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        expectReply("⚠️ This approval is no longer available.");

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testResolvedApprovalSendsNoReply() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));

        mockRestServiceServer.verify();
    }

    @Test
    void testSignedTokenIsUnwrappedBeforeResolvingTheTenant() throws Exception {
        String signedValue = "v1.9999999999." + RESUME_ID + ".signature";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(signedValue)).thenReturn(Optional.of(RESUME_ID));
        when(jobResumeFacade.resumeJob(eq(signedValue), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        String rawBody = buttonReplyBody("a:" + signedValue);

        WhatsAppInteractivityHandler.Result result = handler(approvalTokens).handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(signedValue, Map.of("approved", true), JANE);
    }

    @Test
    void testTamperedSignedTokenIsIgnoredBeforeAnyConnectionLookup() throws Exception {
        String tamperedValue = "v1.9999999999." + FOREIGN_TENANT_RESUME_ID + ".forged";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(tamperedValue)).thenReturn(Optional.empty());

        String rawBody = buttonReplyBody("a:" + tamperedValue);

        WhatsAppInteractivityHandler.Result result = handler(approvalTokens).handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.IGNORED);

        verify(connectionService, never()).getConnections(anyString(), anyInt(), any());

        verifyNeverResumed();
    }

    @Test
    void testUnsignedForeignTenantIsOnlyUsedToScopeSignatureVerification() throws Exception {
        List<String> lookupTenantIds = new ArrayList<>();

        when(connectionService.getConnections(eq("whatsApp"), anyInt(), any())).thenAnswer(invocation -> {
            lookupTenantIds.add(TenantContext.getCurrentTenantId());

            return List.of();
        });

        String rawBody = buttonReplyBody("a:" + FOREIGN_TENANT_RESUME_ID);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);
        assertThat(lookupTenantIds).containsOnly("foreign");

        verifyNeverResumed();
    }

    @Test
    void testEveryApprovalReplyOfABatchIsResolved() throws Exception {
        String rawBody = "{\"entry\":[{\"changes\":[{\"value\":{\"contacts\":[{\"wa_id\":\"1\",\"profile\":"
            + "{\"name\":\"Jane\"}},{\"wa_id\":\"2\",\"profile\":{\"name\":\"John\"}}],\"messages\":["
            + messageJson("1", "a:" + RESUME_ID) + "," + messageJson("2", "d:" + RESUME_ID) + "]}}]}]}";

        when(jobResumeFacade.resumeJob(any(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true),
            Responder.whatsApp("1", "Jane", Set.of(10L)));
        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", false),
            Responder.whatsApp("2", "John", Set.of(10L)));
    }

    @Test
    void testDecisionTheRequestCannotTakeRepliesAndTheBatchGoesOn() throws Exception {
        String rawBody = "{\"entry\":[{\"changes\":[{\"value\":{\"contacts\":[{\"wa_id\":\"15550001\",\"profile\":"
            + "{\"name\":\"Jane\"}},{\"wa_id\":\"2\",\"profile\":{\"name\":\"John\"}}],\"messages\":["
            + messageJson("15550001", "a:" + RESUME_ID) + "," + messageJson("2", "d:" + RESUME_ID) + "]}}]}]}";

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), any(Responder.class)))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", false)), any(Responder.class)))
            .thenReturn(JobResumeOutcome.OK);

        expectReply("This request cannot be approved or discarded here. Open it on the page instead.");

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", false),
            Responder.whatsApp("2", "John", Set.of(10L)));

        mockRestServiceServer.verify();
    }

    @Test
    void testBatchWithAnotherMessageIsHandledPartially() throws Exception {
        String rawBody = "{\"entry\":[{\"changes\":[{\"value\":{\"messages\":["
            + messageJson("1", "a:" + RESUME_ID) + ",{\"from\":\"2\",\"text\":{\"body\":\"Hi\"}}]}}]}]}";

        when(jobResumeFacade.resumeJob(any(), any(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED_PARTIALLY);
    }

    @Test
    void testListedPresserIsAccepted() throws Exception {
        String rawBody = buttonReplyBody("a:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);

        mockRestServiceServer.verify();
    }

    @Test
    void testUnlistedPresserGetsAPrivateNote() throws Exception {
        String rawBody = buttonReplyBody("d:" + RESUME_ID);

        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", false), JANE))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        expectReply(NOT_ALLOWED_TEXT);

        WhatsAppInteractivityHandler.Result result = whatsAppInteractivityHandler.handle(
            rawBody, sign(rawBody, APP_SECRET));

        assertThat(result).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @ParameterizedTest
    @CsvSource({
        "button_reply", "list_reply"
    })
    void testAPickedOptionAnswersTheQuestion(String replyType) throws Exception {
        givenPick(JobResumeOutcome.OK);

        assertThat(handlePick(replyType)).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE);
        verifyNeverResumed();

        mockRestServiceServer.verify();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GONE|This question was already answered or has expired.",
        "JOB_FAILED|The run ended, so this question can no longer be answered.",
        "NOT_ALLOWED|You can't answer this. Ask the person who set it up for access.",
        "INVALID_ID|The run cannot take this answer yet. Try again in a moment, or answer on the page.",
        "NOT_YET_SUSPENDED|The run cannot take this answer yet. Try again in a moment, or answer on the page."
    })
    void testAPickThatIsNotTakenSaysWhy(JobResumeOutcome jobResumeOutcome, String text) throws Exception {
        givenPick(jobResumeOutcome);
        expectReply(text);

        assertThat(handlePick("button_reply")).isEqualTo(WhatsAppInteractivityHandler.Result.HANDLED);

        mockRestServiceServer.verify();
    }

    @Test
    void testAPickBehindAnotherStepSaysThatItWaits() throws Exception {
        givenPick(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);
        expectReply("Another step of this run is waiting first. Please answer again later.");

        handlePick("button_reply");

        mockRestServiceServer.verify();
    }

    @Test
    void testAPickTheFormRefusesRepliesWithItsErrors() throws Exception {
        givenPick(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeJobWithChoices(any(), any(), any()))
            .thenThrow(new ApprovalInputException(List.of("Where to? has no such option")));
        expectReply("Where to? has no such option");

        handlePick("button_reply");

        mockRestServiceServer.verify();
    }

    @Test
    void testAPickWithAnUnknownIdSaysThatTheQuestionIsClosed() throws Exception {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.parseShortToken("short-id")).thenReturn(Optional.empty());

        whatsAppInteractivityHandler = handler(approvalTokens);

        expectReply("This question was already answered or has expired.");

        assertThat(handlePick("button_reply")).isEqualTo(WhatsAppInteractivityHandler.Result.IGNORED);

        mockRestServiceServer.verify();

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAPickWithAnUnknownIdAndAWrongSignatureGetsNoReply() throws Exception {
        String rawBody = pickBody("list_reply");

        assertThat(whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, "wrong-secret")))
            .isEqualTo(WhatsAppInteractivityHandler.Result.IGNORED);
        assertThat(whatsAppInteractivityHandler.handle(rawBody, null))
            .isEqualTo(WhatsAppInteractivityHandler.Result.IGNORED);

        mockRestServiceServer.verify();

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAPickWithAWrongSignatureIsRejected() throws Exception {
        givenPick(JobResumeOutcome.OK);

        String rawBody = pickBody("button_reply");

        assertThat(whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, "wrong-secret")))
            .isEqualTo(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);

        verifyNoInteractions(jobResumeFacade);
    }

    private static Connection connection(long id, String appSecret, String phoneNumberId) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(
            Map.of("appSecret", appSecret, "systemUserAccessToken", ACCESS_TOKEN, "phoneNumberId", phoneNumberId));

        return connection;
    }

    private static String messageJson(String from, String buttonId) {
        return "{\"from\":\"" + from + "\",\"interactive\":{\"button_reply\":{\"id\":\"" + buttonId + "\"}}}";
    }

    private void expectReply(String text) {
        expectReply("to", "15550001", text);
    }

    private void expectReply(String recipientField, String recipient, String text) {
        mockRestServiceServer.expect(requestTo(GRAPH_MESSAGES_URL))
            .andExpect(header("Authorization", "Bearer " + ACCESS_TOKEN))
            .andExpect(
                content().json(
                    JsonUtils.write(
                        Map.of(
                            "messaging_product", "whatsapp", "recipient_type", "individual", recipientField,
                            recipient, "type", "text", "text", Map.of("body", text))),
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());
    }

    private WhatsAppInteractivityHandler handler(ApprovalTokens approvalTokens) {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        return new WhatsAppInteractivityHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, approvalTokens, restClientBuilder.build());
    }

    private void givenPick(JobResumeOutcome jobResumeOutcome) {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.parseShortToken("short-id")).thenReturn(Optional.of(RESUME_ID));
        when(approvalTokens.resolveInnerToken(RESUME_ID)).thenReturn(Optional.of(RESUME_ID));
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(jobResumeOutcome);

        whatsAppInteractivityHandler = handler(approvalTokens);
    }

    private WhatsAppInteractivityHandler.Result handlePick(String replyType) throws Exception {
        String rawBody = pickBody(replyType);

        return whatsAppInteractivityHandler.handle(rawBody, sign(rawBody, APP_SECRET));
    }

    private static String pickBody(String replyType) {
        String rawBody = buttonReplyBody("p0.1:short-id");

        return rawBody.replace("button_reply", replyType);
    }

    private void verifyNeverResumed() {
        verify(jobResumeFacade, never()).resumeJob(any(), any());
        verify(jobResumeFacade, never()).resumeJob(any(), any(), any(Responder.class));
    }

    private static String buttonReplyBody(String buttonId) {
        return "{\"entry\":[{\"changes\":[{\"value\":{\"contacts\":[{\"profile\":{\"name\":\"Jane\"}}],"
            + "\"messages\":[{\"from\":\"15550001\",\"interactive\":{\"button_reply\":{\"id\":\"" + buttonId
            + "\"}}}]}}]}]}";
    }

    private static String sign(String rawBody, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        HexFormat hexFormat = HexFormat.of();

        return "sha256=" + hexFormat.formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
    }
}
