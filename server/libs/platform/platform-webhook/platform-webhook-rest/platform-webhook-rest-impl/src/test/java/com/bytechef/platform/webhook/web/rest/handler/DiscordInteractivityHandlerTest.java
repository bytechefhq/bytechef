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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.webhook.web.rest.handler.ApprovalResolutionLookup.Resolution;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DiscordInteractivityHandlerTest {

    private static final Responder ANA = Responder.discord("80351110224678912", "@ana");
    private static final Responder JA_NE = Responder.discord("80351110224678912", "@ja_ne");
    private static final Responder JANE = Responder.discord("80351110224678912", "@jane");
    private static final String NOT_ALLOWED_TEXT =
        "You can't answer this. Ask the person who set it up for access.";
    private static final String RESUME_ID = EncodingUtils.base64EncodeToString(
        "public:42:123e4567-e89b-12d3-a456-426614174000".getBytes(StandardCharsets.UTF_8));
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String SHORT_ID = "short-id";
    private static final String TIMESTAMP = "1700000000";

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ApprovalTokens defaultApprovalTokens = mock(ApprovalTokens.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

    private PrivateKey privateKey;
    private String publicKeyHex;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("Ed25519");

        KeyPair keyPair = keyPairGenerator.generateKeyPair();

        privateKey = keyPair.getPrivate();

        PublicKey publicKey = keyPair.getPublic();

        byte[] encodedPublicKey = publicKey.getEncoded();

        HexFormat hexFormat = HexFormat.of();

        publicKeyHex = hexFormat.formatHex(
            Arrays.copyOfRange(encodedPublicKey, encodedPublicKey.length - 32, encodedPublicKey.length));

        when(defaultApprovalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(RESUME_ID));
        when(defaultApprovalTokens.resolveInnerToken(anyString()))
            .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));
    }

    @Test
    void testValidSignatureAnswersThePing() throws Exception {
        String rawBody = "{\"type\":1}";

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(Map.of("type", 1));
    }

    @Test
    void testValidSignatureResolvesTheApproval() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of("type", 7, "data", Map.of("content", "✅ Approved by @jane.", "components", List.of())));

        verify(jobResumeFacade).resumeJob(RESUME_ID, Map.of("approved", true), JANE);
    }

    @Test
    void testGoneClickOnAResolvedApprovalSaysItWasAlreadyResolved() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.RESOLVED);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("content", "ℹ️ This approval was already resolved.", "components", List.of())));
    }

    @Test
    void testGoneClickOnAnExpiredApprovalSaysItExpired() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.GONE);
        when(approvalResolutionLookup.describe(RESUME_ID)).thenReturn(Resolution.EXPIRED);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("content", "⌛ This approval expired before it was resolved.", "components", List.of())));
    }

    @Test
    void testNotYetSuspendedRepliesEphemerallyAndKeepsTheMessage() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":d");

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", false)), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of("type", 4, "data", Map.of("content", "Still preparing. Try again in a moment.", "flags", 64)));
    }

    @Test
    void testApprovalWithoutAReviewerRepliesEphemerallyAndKeepsTheMessage() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.REVIEWER_REQUIRED);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of("type", 4, "data",
                Map.of("content",
                    "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.",
                    "flags", 64)));
    }

    @Test
    void testQueuedApprovalRepliesEphemerallyAndKeepsTheMessage() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 4, "data",
                Map.of(
                    "content",
                    "This approval is still open, but the run is waiting for another step first. "
                        + "Try again once that step is done.",
                    "flags", 64)));
    }

    @Test
    void testBadSignatureIsRejectedWithoutResuming() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        String signature = sign(rawBody.replace(":a", ":d"));

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(rawBody, signature, TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(401);

        verifyNeverResumed();
    }

    @Test
    void testMissingSignatureIsRejectedWithoutResuming() {
        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            buttonClickBody(SHORT_ID + ":a"), null, TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(401);

        verifyNeverResumed();
    }

    @Test
    void testMissingTimestampIsRejectedWithoutResuming() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(rawBody, sign(rawBody), null);

        assertThat(response.statusCode()).isEqualTo(401);

        verifyNeverResumed();
    }

    @Test
    void testMissingPublicKeyRejectsEveryCallback() throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler interactivityHandler = handler(null);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(401);

        verifyNeverResumed();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testBlankPublicKeyIsWarnedAboutOnce(CapturedOutput capturedOutput) throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler discordInteractivityHandler = handler(" ");

        discordInteractivityHandler.handle(rawBody, sign(rawBody), TIMESTAMP);
        discordInteractivityHandler.handle(rawBody, sign(rawBody), TIMESTAMP);

        assertThat(countOccurrences(capturedOutput.getAll(), "no Discord application public key is configured"))
            .isEqualTo(1);

        verifyNeverResumed();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testUnparseablePublicKeyIsWarnedAbout(CapturedOutput capturedOutput) throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler interactivityHandler = handler("not-hex");

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(capturedOutput.getAll()).contains("WARN")
            .contains("is not a valid hex-encoded Ed25519 key");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testSignatureMismatchIsNotWarnedAbout(CapturedOutput capturedOutput) throws Exception {
        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody + " "), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(capturedOutput.getAll()).doesNotContain("Rejecting Discord interactions");
    }

    @Test
    void testUnknownShortIdDoesNotResume() throws Exception {
        String rawBody = buttonClickBody("unknown:a");

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        DiscordInteractivityHandler.Response response = interactivityHandler.handle(
            rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.statusCode()).isEqualTo(200);

        verifyNeverResumed();
    }

    @Test
    void testSignedTokenIsUnwrappedBeforeResolvingTheTenant() throws Exception {
        String signedValue = "v1.9999999999." + RESUME_ID + ".signature";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(signedValue)).thenReturn(Optional.of(RESUME_ID));
        when(approvalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(signedValue));
        when(jobResumeFacade.resumeJob(eq(signedValue), eq(Map.of("approved", true)), eq(JANE)))
            .thenReturn(JobResumeOutcome.OK);

        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler signedTokenHandler = new DiscordInteractivityHandler(
            approvalResolutionLookup, jobResumeFacade, approvalTokens, publicKeyHex);

        DiscordInteractivityHandler.Response response = signedTokenHandler.handle(rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.body()).isEqualTo(
            Map.of("type", 7, "data", Map.of("content", "✅ Approved by @jane.", "components", List.of())));

        verify(jobResumeFacade).resumeJob(signedValue, Map.of("approved", true), JANE);
    }

    @Test
    void testTamperedSignedTokenIsIgnoredWithoutResuming() throws Exception {
        String tamperedValue = "v1.9999999999." + RESUME_ID + ".forged";

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.resolveInnerToken(tamperedValue)).thenReturn(Optional.empty());
        when(approvalTokens.parseShortToken(SHORT_ID)).thenReturn(Optional.of(tamperedValue));

        String rawBody = buttonClickBody(SHORT_ID + ":a");

        DiscordInteractivityHandler signedTokenHandler = new DiscordInteractivityHandler(
            approvalResolutionLookup, jobResumeFacade, approvalTokens, publicKeyHex);

        DiscordInteractivityHandler.Response response = signedTokenHandler.handle(rawBody, sign(rawBody), TIMESTAMP);

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("content", "⚠️ This approval is no longer available.", "components", List.of())));

        verifyNeverResumed();
    }

    @Test
    void testOneTapAnswers() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE);
    }

    @Test
    void testMenuChoiceIsKeptInTheMessage() throws Exception {
        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("m1", List.of("2"), menuMessage(false, select("m0", 2, 0), select("m1", 3))));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("components", menuMessageRows(false, select("m0", 2, 0), select("m1", 3, 2)))));

        verifyOnlyChecked();
    }

    @Test
    void testSecondMenuChoiceReplacesTheFirst() throws Exception {
        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("m0", List.of("1"), menuMessage(false, select("m0", 3, 0, 2))));

        assertThat(response.body()).isEqualTo(
            Map.of("type", 7, "data", Map.of("components", menuMessageRows(false, select("m0", 3, 1)))));

        verifyOnlyChecked();
    }

    @Test
    void testUnlistedPersonCannotChangeAMenu() throws Exception {
        when(jobResumeFacade.checkResponder(RESUME_ID, JANE)).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        for (boolean form : List.of(false, true)) {
            DiscordInteractivityHandler.Response response = handleSigned(
                componentBody("m0", List.of("1"), menuMessage(form, select("m0", 3, 0))));

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(privateNote(NOT_ALLOWED_TEXT));
        }
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailedCheckKeepsTheMenuAndSaysToTryAgain(CapturedOutput capturedOutput) throws Exception {
        when(jobResumeFacade.checkResponder(RESUME_ID, JANE)).thenThrow(new IllegalStateException("secret content"));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("m0", List.of("1"), menuMessage(false, select("m0", 3, 0))));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(privateNote(QUESTION_NOT_READY_TEXT));
        assertThat(capturedOutput.getAll())
            .contains("Could not check who may answer through Discord: java.lang.IllegalStateException")
            .doesNotContain("secret content")
            .doesNotContain(RESUME_ID);
    }

    @Test
    void testMenuChoiceIsKeptForEveryOtherOutcome() throws Exception {
        for (JobResumeOutcome outcome : JobResumeOutcome.values()) {
            if (outcome == JobResumeOutcome.NOT_ALLOWED) {
                continue;
            }

            when(jobResumeFacade.checkResponder(RESUME_ID, JANE)).thenReturn(outcome);

            DiscordInteractivityHandler.Response response = handleSigned(
                componentBody("m0", List.of("1"), menuMessage(true, select("m0", 3, 0))));

            assertThat(response.body()).isEqualTo(
                Map.of("type", 7, "data", Map.of("components", menuMessageRows(true, select("m0", 3, 1)))));
        }
    }

    @Test
    void testMenuChoiceInAMessageWithoutAReadableSendButtonIsKept() throws Exception {
        Map<String, Object> row = Map.of("type", 1, "components", List.of(select("m0", 2)));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("m0", List.of("1"), Map.of("content", "Questions", "components", List.of(row))));

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("components", List.of(Map.of("type", 1, "components", List.of(select("m0", 2, 1)))))));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testSendCollectsAllMenus() throws Exception {
        Map<Integer, List<Integer>> choices = Map.of(0, List.of(0), 2, List.of(0, 2));

        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, choices, JANE)).thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody(
                "s:" + SHORT_ID, null,
                menuMessage(false, select("m0", 2, 0), select("m1", 2), select("m2", 3, 0, 2))));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, choices, JANE);
    }

    @Test
    void testSendWithNothingChosenSaysSo() throws Exception {
        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2), select("m1", 2))));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(privateNote("Choose an option first."));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testFormMayBeSentEmpty() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), JANE)).thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("f:" + SHORT_ID, null, menuMessage(true, select("m1", 2))));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));

        verify(jobResumeFacade).resumeJobWithChoices(RESUME_ID, Map.of(), JANE);
    }

    @Test
    void testMissingRequiredFieldIsNamed() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), JANE))
            .thenThrow(new ApprovalInputException(List.of("'Size' is required", "'Color' is required")));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("f:" + SHORT_ID, null, menuMessage(true, select("m1", 2))));

        assertThat(response.body()).isEqualTo(privateNote("'Size' is required; 'Color' is required"));
    }

    @Test
    void testLongErrorIsCutToTheLimitOfAMessage() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), JANE))
            .thenThrow(new ApprovalInputException(List.of("a".repeat(1996) + "😀" + "b".repeat(50))));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("f:" + SHORT_ID, null, menuMessage(true, select("m1", 2))));

        assertThat(response.body()).isEqualTo(privateNote("a".repeat(1996) + "..."));
    }

    @Test
    void testNamesAndErrorsAreShownAsPlainText() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JA_NE))
            .thenReturn(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(), JA_NE))
            .thenThrow(new ApprovalInputException(List.of("'*Size*' is required")));

        DiscordInteractivityHandler.Response answered = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage(), "ja_ne"));
        DiscordInteractivityHandler.Response refused = handleSigned(
            componentBody("f:" + SHORT_ID, null, menuMessage(true, select("m1", 2)), "ja_ne"));

        assertThat(answered.body()).isEqualTo(closedMessage("Answered by @ja\\_ne."));
        assertThat(refused.body()).isEqualTo(privateNote("'\\*Size\\*' is required"));
    }

    @Test
    void testPersonComesFromTheDiscordUserOfADirectMessage() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), ANA))
            .thenReturn(JobResumeOutcome.OK);

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("type", 3);
        body.put("user", Map.of("id", "80351110224678912", "username", "ana"));
        body.put("data", Map.of("custom_id", "p0.1:" + SHORT_ID, "answeredBy", "@mallory"));
        body.put("message", oneTapMessage());

        DiscordInteractivityHandler.Response response = handleSigned(JsonUtils.write(body));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @ana."));
    }

    @Test
    void testPersonWithoutAnIdIsNamedWithABlankId() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(any(), any(), any())).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("type", 3);
        body.put("member", Map.of("user", Map.of("username", "ana")));
        body.put("data", Map.of("custom_id", "p0.1:" + SHORT_ID));

        DiscordInteractivityHandler.Response response = handleSigned(JsonUtils.write(body));

        assertThat(response.body()).isEqualTo(privateNote(NOT_ALLOWED_TEXT));

        verify(jobResumeFacade)
            .resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), Responder.discord("", "@ana"));
    }

    @Test
    void testRefusedApprovalIsUnchanged() throws Exception {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isAwaitingAnswer(RESUME_ID)).thenReturn(false);

        DiscordInteractivityHandler.Response response = handleSigned(buttonClickBody(SHORT_ID + ":a"));

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 7, "data",
                Map.of("content", "⚠️ This approval is no longer available.", "components", List.of())));
    }

    @Test
    void testWriteAnAnswerOpensAPopUp() throws Exception {
        when(jobResumeFacade.fetchQuestionTextFields(RESUME_ID, JANE)).thenReturn(
            new QuestionTextFields(
                JobResumeOutcome.OK,
                List.of(new QuestionTextField(0, "Which plan?"), new QuestionTextField(2, "x".repeat(60)))));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("w:" + SHORT_ID, null, menuMessage(false, select("m0", 2))));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 9, "data",
                Map.of(
                    "custom_id", "a:" + SHORT_ID, "title", "Your answer", "components",
                    List.of(textInputLabel("Which plan?", "t0"), textInputLabel("x".repeat(42) + "...", "t2")))));

        verify(jobResumeFacade, never()).resumeJobWithAnswers(anyString(), any(), any(), any());
        verify(jobResumeFacade, never()).resumeJobWithChoices(anyString(), any(), any());
    }

    @Test
    void testPopUpHasAtMostFiveFields() throws Exception {
        List<QuestionTextField> textFields = new ArrayList<>();

        for (int index = 0; index < 7; index++) {
            textFields.add(new QuestionTextField(index, "Field " + index));
        }

        when(jobResumeFacade.fetchQuestionTextFields(RESUME_ID, JANE))
            .thenReturn(new QuestionTextFields(JobResumeOutcome.OK, textFields));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("w:" + SHORT_ID, null, menuMessage(true, select("m0", 2))));

        Map<String, ?> body = Objects.requireNonNull(response.body());

        Map<String, ?> data = asMap(body.get("data"));

        assertThat((List<?>) data.get("components")).hasSize(5);
    }

    @Test
    void testWriteOnAClosedQuestionClosesTheMessage() throws Exception {
        assertThat(writePressBody(JobResumeOutcome.GONE))
            .isEqualTo(closedMessage("This question was already answered or has expired."));
        assertThat(writePressBody(JobResumeOutcome.JOB_FAILED))
            .isEqualTo(closedMessage("The run ended, so this question can no longer be answered."));
    }

    @Test
    void testWriteOnAnApprovalOrAnUnreadableIdKeepsTheMessage() throws Exception {
        for (JobResumeOutcome outcome : List.of(
            JobResumeOutcome.INVALID_ID, JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK)) {

            assertThat(writePressBody(outcome)).isEqualTo(privateNote(QUESTION_NOT_READY_TEXT));
        }
    }

    @Test
    void testQueuedQuestionSaysItWaitsAndKeepsTheMessage() throws Exception {
        String waitingText =
            "This request is still open, but the run is waiting for another step first. Try again once that step " +
                "is done.";

        when(approvalResolutionLookup.isQueued(RESUME_ID)).thenReturn(true);
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2, 0))));

        assertThat(response.body()).isEqualTo(privateNote(waitingText));
        assertThat(writePressBody(JobResumeOutcome.INVALID_ID)).isEqualTo(privateNote(waitingText));
    }

    @Test
    void testRefusedPopUpGivesTheTextBack() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(0, "Keep *this* text"), JANE))
            .thenThrow(new ApprovalInputException(List.of("'Size' is required")))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        String rawBody = modalBody(Map.of("t0", "Keep *this* text"), menuMessage(true, select("m1", 2)));

        assertThat(handleSigned(rawBody)
            .body())
                .isEqualTo(privateNote("'Size' is required\n\nYour text:\nKeep \\*this\\* text"));
        assertThat(handleSigned(rawBody)
            .body())
                .isEqualTo(privateNote(QUESTION_NOT_READY_TEXT + "\n\nYour text:\nKeep \\*this\\* text"));
    }

    @Test
    void testLongTextOfARefusedPopUpIsCut() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(0, "a".repeat(4000)), JANE))
            .thenThrow(new ApprovalInputException(List.of("b".repeat(3000))));

        DiscordInteractivityHandler.Response response = handleSigned(
            modalBody(Map.of("t0", "a".repeat(4000)), menuMessage(true, select("m1", 2))));

        Map<String, ?> body = Objects.requireNonNull(response.body());

        Map<String, ?> data = asMap(body.get("data"));

        assertThat((String) data.get("content")).hasSize(2000)
            .startsWith("b".repeat(497) + "...\n\nYour text:\naaa")
            .endsWith("a...");
    }

    @Test
    void testPressWithoutTheMessageOrItsComponentsSaysUseTheLink() throws Exception {
        String oldMessageText = "This message is too old to answer here. Use the \"Answer on a page\" link.";

        List<Map<String, Object>> messages = new ArrayList<>();

        messages.add(null);
        messages.add(Map.of("content", "Questions"));
        messages.add(Map.of("components", "unreadable"));

        for (Map<String, Object> message : messages) {
            for (String customId : List.of("s:" + SHORT_ID, "f:" + SHORT_ID)) {
                assertThat(handleSigned(componentBody(customId, null, message))
                    .body())
                        .isEqualTo(privateNote(oldMessageText));
            }

            assertThat(handleSigned(componentBody("m0", List.of("1"), message))
                .body())
                    .isEqualTo(privateNote(oldMessageText));
        }

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testMalformedRowsAndOptionsAreSkipped() throws Exception {
        List<Object> options = new ArrayList<>();

        options.add(null);
        options.add("option");
        options.add(Map.of("default", true));
        options.add(Map.of("value", 1, "default", true));
        options.add(Map.of("value", "one", "default", true));
        options.add(Map.of("value", "1", "default", "true"));
        options.add(Map.of("value", "2", "default", true));

        List<Object> components = new ArrayList<>();

        components.add(null);
        components.add("component");
        components.add(Map.of("type", "3", "custom_id", "m1", "options", options));
        components.add(Map.of("type", 3, "custom_id", 4, "options", options));
        components.add(Map.of("type", 3, "custom_id", "other", "options", options));
        components.add(Map.of("type", 3, "custom_id", "m2", "options", "options"));
        components.add(Map.of("type", 3, "custom_id", "m0", "options", options));

        List<Object> rows = new ArrayList<>();

        rows.add(null);
        rows.add("row");
        rows.add(Map.of("type", 1));
        rows.add(Map.of("type", 1, "components", "components"));
        rows.add(Map.of("type", 1, "components", components));

        Map<String, Object> message = Map.of("components", rows);

        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(2)), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response redrawn = handleSigned(componentBody("m0", List.of("2"), message));
        DiscordInteractivityHandler.Response sent = handleSigned(componentBody("s:" + SHORT_ID, null, message));

        assertThat(redrawn.body()).containsEntry("type", 7);
        assertThat(sent.body()).isEqualTo(closedMessage("Answered by @jane."));
    }

    @Test
    void testPopUpTextWinsOverTheMenu() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(0, List.of(0)), Map.of(0, "Both"), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            modalBody(Map.of("t0", "Both"), menuMessage(false, select("m0", 2, 0))));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));

        verify(jobResumeFacade).resumeJobWithAnswers(RESUME_ID, Map.of(0, List.of(0)), Map.of(0, "Both"), JANE);
    }

    @Test
    void testPopUpAndMenuTogether() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(1, List.of(1)), Map.of(0, "Both"), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            modalBody(Map.of("t0", "Both"), menuMessage(false, select("m0", 2), select("m1", 2, 1))));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));

        verify(jobResumeFacade).resumeJobWithAnswers(RESUME_ID, Map.of(1, List.of(1)), Map.of(0, "Both"), JANE);
    }

    @Test
    void testPopUpWithoutTheMessageSendsTheTextsOnly() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(0, "Both"), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(modalBody(Map.of("t0", "Both"), null));

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 4, "data",
                Map.of("content", "Answered by @jane.", "flags", 64, "allowed_mentions", Map.of("parse", List.of()))));

        verify(jobResumeFacade).resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(0, "Both"), JANE);
    }

    @Test
    void testEmptyPopUpOfAQuestionSaysSo() throws Exception {
        DiscordInteractivityHandler.Response response = handleSigned(
            modalBody(Map.of("t0", "  "), menuMessage(false, select("m0", 2))));

        assertThat(response.body()).isEqualTo(privateNote("Choose an option first."));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testEmptyPopUpOfAFormIsSent() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(
            modalBody(Map.of("t0", ""), menuMessage(true, select("m1", 2))));

        assertThat(response.body()).isEqualTo(closedMessage("Answered by @jane."));
    }

    @Test
    void testBadSignatureIsRefused() throws Exception {
        String writeBody = componentBody("w:" + SHORT_ID, null, menuMessage(false, select("m0", 2)));
        String sendBody = componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2, 0)));
        String popUpBody = modalBody(Map.of("t0", "Both"), menuMessage(false, select("m0", 2)));

        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        for (String rawBody : List.of(writeBody, sendBody, popUpBody)) {
            DiscordInteractivityHandler.Response response = interactivityHandler.handle(
                rawBody, sign(rawBody + " "), TIMESTAMP);

            assertThat(response.statusCode()).isEqualTo(401);
        }

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testQuestionButtonCannotApprove() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2, 0))));

        assertThat(response.body()).isEqualTo(privateNote(QUESTION_NOT_READY_TEXT));

        verify(jobResumeFacade, never()).resumeJob(any(), any());
        verify(jobResumeFacade, never()).resumeJob(any(), any(), any(Responder.class));
    }

    @Test
    void testApproveButtonCannotAnswer() throws Exception {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question")));

        DiscordInteractivityHandler.Response response = handleSigned(buttonClickBody(SHORT_ID + ":a"));

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 4, "data",
                Map.of(
                    "content", "This request cannot be approved or discarded here. Open it on the page instead.",
                    "flags", 64)));
    }

    @Test
    void testDiscardButtonOnAWaitingQuestionKeepsTheMessage() throws Exception {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", false), JANE))
            .thenReturn(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.isAwaitingAnswer(RESUME_ID)).thenReturn(true);

        DiscordInteractivityHandler.Response response = handleSigned(buttonClickBody(SHORT_ID + ":d"));

        assertThat(response.body()).isEqualTo(
            Map.of(
                "type", 4, "data",
                Map.of(
                    "content", "This request cannot be approved or discarded here. Open it on the page instead.",
                    "flags", 64)));
    }

    @Test
    void testClosedQuestionSaysSo() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(JobResumeOutcome.GONE);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()));

        assertThat(response.body()).isEqualTo(closedMessage("This question was already answered or has expired."));
    }

    @Test
    void testFailedRunSaysSo() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(JobResumeOutcome.JOB_FAILED);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()));

        assertThat(response.body()).isEqualTo(
            closedMessage("The run ended, so this question can no longer be answered."));
    }

    @Test
    void testNotYetSuspendedQuestionKeepsTheMessage() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()));

        assertThat(response.body()).isEqualTo(privateNote(QUESTION_NOT_READY_TEXT));
    }

    @Test
    void testRaceLoserIsToldItWasAnswered() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(0)), JANE))
            .thenReturn(JobResumeOutcome.OK, JobResumeOutcome.GONE);

        String rawBody = componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2, 0)));

        DiscordInteractivityHandler.Response first = handleSigned(rawBody);
        DiscordInteractivityHandler.Response second = handleSigned(rawBody);

        assertThat(first.body()).isEqualTo(closedMessage("Answered by @jane."));
        assertThat(second.body()).isEqualTo(closedMessage("This question was already answered or has expired."));
    }

    @Test
    void testUnknownQuestionIdSaysItIsClosed() throws Exception {
        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("p0.1:unknown", null, oneTapMessage()));

        assertThat(response.body()).isEqualTo(closedMessage("This question was already answered or has expired."));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testListedPresserIsAccepted() throws Exception {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response response = handleSigned(buttonClickBody(SHORT_ID + ":a"));

        assertThat(response.body()).isEqualTo(
            Map.of("type", 7, "data", Map.of("content", "✅ Approved by @jane.", "components", List.of())));
    }

    @Test
    void testUnlistedPresserGetsAPrivateNote() throws Exception {
        when(jobResumeFacade.resumeJob(eq(RESUME_ID), any(), eq(JANE))).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        for (String action : List.of(":a", ":d")) {
            DiscordInteractivityHandler.Response response = handleSigned(buttonClickBody(SHORT_ID + action));

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(
                Map.of("type", 4, "data", Map.of("content", NOT_ALLOWED_TEXT, "flags", 64)));
        }
    }

    @Test
    void testListedPresserAnswersAQuestion() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(RESUME_ID, Map.of(0, List.of(1)), JANE))
            .thenReturn(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeJobWithAnswers(RESUME_ID, Map.of(), Map.of(0, "Both"), JANE))
            .thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler.Response press = handleSigned(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()));
        DiscordInteractivityHandler.Response popUp = handleSigned(
            modalBody(Map.of("t0", "Both"), menuMessage(false, select("m0", 2))));

        assertThat(press.body()).isEqualTo(closedMessage("Answered by @jane."));
        assertThat(popUp.body()).isEqualTo(closedMessage("Answered by @jane."));
    }

    @Test
    void testUnlistedPresserOfAQuestionGetsAPrivateNote() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices(eq(RESUME_ID), any(), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);
        when(jobResumeFacade.resumeJobWithAnswers(eq(RESUME_ID), any(), any(), eq(JANE)))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        for (String rawBody : List.of(
            componentBody("p0.1:" + SHORT_ID, null, oneTapMessage()),
            componentBody("s:" + SHORT_ID, null, menuMessage(false, select("m0", 2, 0))),
            componentBody("f:" + SHORT_ID, null, menuMessage(true, select("m0", 2, 0))),
            modalBody(Map.of("t0", "Both"), menuMessage(false, select("m0", 2))),
            modalBody(Map.of("t0", "Both"), null))) {

            DiscordInteractivityHandler.Response response = handleSigned(rawBody);

            assertThat(response.body()).isEqualTo(privateNote(NOT_ALLOWED_TEXT));
        }
    }

    @Test
    void testUnlistedPresserGetsNoPopUp() throws Exception {
        assertThat(writePressBody(JobResumeOutcome.NOT_ALLOWED)).isEqualTo(privateNote(NOT_ALLOWED_TEXT));
    }

    @Test
    void testAVerifiedPressNeedsNoPublicKey() {
        when(jobResumeFacade.resumeJob(RESUME_ID, Map.of("approved", true), JANE)).thenReturn(JobResumeOutcome.OK);

        DiscordInteractivityHandler interactivityHandler = handler(null);

        DiscordInteractivityHandler.Response response = interactivityHandler.handleVerified(
            JsonUtils.readMap(buttonClickBody(SHORT_ID + ":a")), "public");

        assertThat(response.body()).isEqualTo(
            Map.of("type", 7, "data", Map.of("content", "✅ Approved by @jane.", "components", List.of())));
    }

    @Test
    void testAVerifiedPressForARunOfAnotherTenantLeavesTheMessageAlone() {
        DiscordInteractivityHandler interactivityHandler = handler(null);

        DiscordInteractivityHandler.Response approvalResponse = interactivityHandler.handleVerified(
            JsonUtils.readMap(buttonClickBody(SHORT_ID + ":a")), "tenant1");

        assertThat(approvalResponse.body()).isEqualTo(
            Map.of(
                "type", 4, "data",
                Map.of(
                    "content", "This request cannot be approved or discarded here. Open it on the page instead.",
                    "flags", 64)));

        for (String customId : List.of("p0.0:" + SHORT_ID, "w:" + SHORT_ID)) {
            DiscordInteractivityHandler.Response questionResponse = interactivityHandler.handleVerified(
                JsonUtils.readMap(buttonClickBody(customId)), "tenant1");

            assertThat(questionResponse.body()).isEqualTo(
                privateNote("This cannot be answered here. Use the \"Answer on a page\" link."));
        }

        DiscordInteractivityHandler.Response popUpResponse = interactivityHandler.handleVerified(
            JsonUtils.readMap(modalBody(Map.of("t0", "Graz"), Map.of("id", "42"))), "tenant1");

        assertThat(popUpResponse.body()).isEqualTo(
            privateNote("This cannot be answered here. Use the \"Answer on a page\" link."));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAMenuOfAnotherTenantIsNotChanged() throws Exception {
        DiscordInteractivityHandler interactivityHandler = handler(null);

        for (boolean form : List.of(false, true)) {
            DiscordInteractivityHandler.Response response = interactivityHandler.handleVerified(
                JsonUtils.readMap(componentBody("m0", List.of("1"), menuMessage(form, select("m0", 3, 0)))), "tenant1");

            assertThat(response.body()).isEqualTo(
                privateNote("This cannot be answered here. Use the \"Answer on a page\" link."));
        }

        verifyNoInteractions(jobResumeFacade);
    }

    private DiscordInteractivityHandler handler(String publicKey) {
        return new DiscordInteractivityHandler(
            approvalResolutionLookup, jobResumeFacade, defaultApprovalTokens, publicKey);
    }

    private String sign(String rawBody) throws Exception {
        Signature signature = Signature.getInstance("Ed25519");

        signature.initSign(privateKey);
        signature.update((TIMESTAMP + rawBody).getBytes(StandardCharsets.UTF_8));

        HexFormat hexFormat = HexFormat.of();

        return hexFormat.formatHex(signature.sign());
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = text.indexOf(fragment);

        while (index >= 0) {
            count++;

            index = text.indexOf(fragment, index + fragment.length());
        }

        return count;
    }

    private Map<String, Object> writePressBody(JobResumeOutcome outcome) throws Exception {
        when(jobResumeFacade.fetchQuestionTextFields(RESUME_ID, JANE)).thenReturn(
            new QuestionTextFields(outcome, List.of()));

        DiscordInteractivityHandler.Response response = handleSigned(
            componentBody("w:" + SHORT_ID, null, menuMessage(false, select("m0", 2))));

        return response.body();
    }

    private DiscordInteractivityHandler.Response handleSigned(String rawBody) throws Exception {
        DiscordInteractivityHandler interactivityHandler = handler(publicKeyHex);

        return interactivityHandler.handle(rawBody, sign(rawBody), TIMESTAMP);
    }

    private static Map<String, Object> closedMessage(String content) {
        return Map.of(
            "type", 7, "data",
            Map.of("content", content, "components", List.of(), "allowed_mentions", Map.of("parse", List.of())));
    }

    private static Map<String, Object> privateNote(String content) {
        return Map.of(
            "type", 4, "data",
            Map.of("content", content, "flags", 64, "allowed_mentions", Map.of("parse", List.of())));
    }

    private static Map<String, Object> textInputLabel(String label, String customId) {
        return Map.of(
            "type", 18, "label", label, "component",
            Map.of("type", 4, "custom_id", customId, "style", 2, "required", false, "max_length", 4000));
    }

    private static String componentBody(
        String customId, List<String> values, Map<String, Object> message) {

        return componentBody(customId, values, message, "jane");
    }

    private static String componentBody(
        String customId, List<String> values, Map<String, Object> message, String userName) {

        Map<String, Object> data = new LinkedHashMap<>();

        data.put("custom_id", customId);

        if (values != null) {
            data.put("component_type", 3);
            data.put("values", values);
        }

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("type", 3);
        body.put("member", Map.of("user", Map.of("id", JANE.id(), "username", userName)));
        body.put("data", data);

        if (message != null) {
            body.put("message", message);
        }

        return JsonUtils.write(body);
    }

    private static String modalBody(Map<String, String> texts, Map<String, Object> message) {
        List<Map<String, Object>> components = new ArrayList<>();

        for (Map.Entry<String, String> entry : texts.entrySet()) {
            components.add(
                Map.of(
                    "type", 18, "id", components.size() + 1, "component",
                    Map.of("type", 4, "custom_id", entry.getKey(), "value", entry.getValue())));
        }

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("type", 5);
        body.put("member", Map.of("user", Map.of("id", JANE.id(), "username", "jane")));
        body.put("data", Map.of("custom_id", "a:" + SHORT_ID, "components", components));

        if (message != null) {
            body.put("message", message);
        }

        return JsonUtils.write(body);
    }

    private static Map<String, Object> oneTapMessage() {
        List<Map<String, Object>> buttons = List.of(
            Map.of("type", 2, "style", 1, "label", "Basic", "custom_id", "p0.0:" + SHORT_ID),
            Map.of("type", 2, "style", 1, "label", "Pro", "custom_id", "p0.1:" + SHORT_ID));

        return Map.of(
            "content", "Which plan?", "components",
            List.of(Map.of("type", 1, "components", buttons), lastRow(null)));
    }

    private static Map<String, Object> menuMessage(boolean form, Map<String, Object>... selects) {
        return Map.of("content", "Questions", "components", menuMessageRows(form, selects));
    }

    private static List<Map<String, Object>> menuMessageRows(boolean form, Map<String, Object>... selects) {
        List<Map<String, Object>> rows = new ArrayList<>();

        for (Map<String, Object> select : selects) {
            rows.add(Map.of("type", 1, "components", List.of(select)));
        }

        rows.add(lastRow(form ? "f:" + SHORT_ID : "s:" + SHORT_ID));

        return rows;
    }

    private static Map<String, Object> lastRow(String sendCustomId) {
        List<Map<String, Object>> buttons = new ArrayList<>();

        if (sendCustomId != null) {
            buttons.add(Map.of("type", 2, "style", 1, "label", "Send", "custom_id", sendCustomId));
        }

        buttons.add(Map.of("type", 2, "style", 2, "label", "Write an answer", "custom_id", "w:" + SHORT_ID));
        buttons.add(Map.of("type", 2, "style", 5, "label", "Answer on a page", "url", "https://example.com/form"));

        return Map.of("type", 1, "components", buttons);
    }

    private static Map<String, Object> select(String customId, int optionCount, Integer... chosenOptionIndexes) {
        List<Integer> chosen = List.of(chosenOptionIndexes);
        List<Map<String, Object>> options = new ArrayList<>();

        for (int optionIndex = 0; optionIndex < optionCount; optionIndex++) {
            Map<String, Object> option = new HashMap<>();

            option.put("label", "Option " + optionIndex);
            option.put("value", String.valueOf(optionIndex));

            if (chosen.contains(optionIndex)) {
                option.put("default", true);
            }

            options.add(option);
        }

        return Map.of(
            "type", 3, "custom_id", customId, "min_values", 0, "max_values", optionCount, "options", options);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> asMap(Object value) {
        return (Map<String, ?>) value;
    }

    private void verifyOnlyChecked() {
        verify(jobResumeFacade).checkResponder(RESUME_ID, JANE);
        verifyNoMoreInteractions(jobResumeFacade);
    }

    private void verifyNeverResumed() {
        verify(jobResumeFacade, never()).resumeJob(any(), any());
        verify(jobResumeFacade, never()).resumeJob(any(), any(), any(Responder.class));
        verify(jobResumeFacade, never()).resumeJobWithAnswers(any(), any(), any(), any());
        verify(jobResumeFacade, never()).resumeJobWithChoices(any(), any(), any());
    }

    private static String buttonClickBody(String customId) {
        return "{\"type\":3,\"member\":{\"user\":{\"id\":\"80351110224678912\",\"username\":\"jane\"}}," +
            "\"data\":{\"custom_id\":\"" + customId + "\"}}";
    }
}
