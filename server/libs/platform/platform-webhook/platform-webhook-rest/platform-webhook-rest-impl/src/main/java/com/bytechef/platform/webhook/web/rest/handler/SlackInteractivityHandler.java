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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class SlackInteractivityHandler {

    static final String ACTION_APPROVE = "approval_approve";
    static final String ACTION_DISCARD = "approval_discard";
    static final String ACTION_FORM_SUBMIT = "form_submit";
    static final String ACTION_QUESTION_SUBMIT = "question_submit";
    static final String CALLBACK_DISCARD_COMMENT = "approval_discard_comment";

    private static final String ANSWER_ACTION_ID = "value";
    private static final String ANSWER_BLOCK_ID_PREFIX = "answer:";
    private static final String APPROVAL_UNAVAILABLE_TEXT = "This approval is no longer available.";
    private static final String COMMENT_ACTION_ID = "comment";
    private static final String COMMENT_BLOCK_ID = "comment_block";
    private static final String CORRECT_ANSWER_TEXT =
        "Correct the form and send it again, or use the link in the message to answer on the page.";
    private static final int MAX_ERROR_LENGTH = 500;
    private static final String NO_ANSWER_TEXT = "Choose an option or type an answer first.";
    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String QUESTION_CLOSED_TEXT = "This question was already answered or has expired.";
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT =
        "This request is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final long TIMESTAMP_TOLERANCE_SECONDS = 300;
    private static final String VIEWS_OPEN_URL = "https://slack.com/api/views.open";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private static final Logger log = LoggerFactory.getLogger(SlackInteractivityHandler.class);

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final ConnectionService connectionService;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;
    private final RestClient restClient;

    @SuppressFBWarnings("EI")
    public SlackInteractivityHandler(
        ApprovalResolutionLookup approvalResolutionLookup, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, @Nullable ApprovalTokens approvalTokens, RestClient restClient) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.connectionService = connectionService;
        this.jobResumeFacade = jobResumeFacade;
        this.approvalTokens = approvalTokens;
        this.restClient = restClient;
    }

    public enum Result {
        HANDLED, IGNORED, UNAUTHORIZED, UNAVAILABLE
    }

    public Result handle(String rawBody, @Nullable String timestamp, @Nullable String signature) {
        Map<String, ?> payload = parsePayload(rawBody);

        if (payload == null) {
            return Result.IGNORED;
        }

        Object type = payload.get("type");

        if (Objects.equals(type, "block_actions")) {
            return handleBlockActions(payload, rawBody, timestamp, signature);
        }

        if (Objects.equals(type, "view_submission")) {
            return handleViewSubmission(payload, rawBody, timestamp, signature);
        }

        return Result.IGNORED;
    }

    private Result handleBlockActions(
        Map<String, ?> payload, String rawBody, @Nullable String timestamp, @Nullable String signature) {

        Map<String, ?> action = firstAction(payload);

        if (action == null) {
            return Result.IGNORED;
        }

        String actionId = (String) action.get("action_id");

        if (ACTION_FORM_SUBMIT.equals(actionId) || ACTION_QUESTION_SUBMIT.equals(actionId)) {
            return handleAnswerSubmit(payload, action, rawBody, timestamp, signature);
        }

        boolean approved;

        if (ACTION_APPROVE.equals(actionId)) {
            approved = true;
        } else if (ACTION_DISCARD.equals(actionId)) {
            approved = false;
        } else {
            return Result.IGNORED;
        }

        String resumeId = (String) action.get("value");

        VerifiedConnection verifiedConnection = verify(resumeId, rawBody, timestamp, signature);

        if (verifiedConnection == UNVERIFIED) {
            return Result.UNAUTHORIZED;
        }

        if (verifiedConnection == UNAVAILABLE) {
            return Result.UNAVAILABLE;
        }

        if (verifiedConnection == UNPARSEABLE) {
            return Result.IGNORED;
        }

        if (verifiedConnection == EXPIRED) {
            return handleExpired(rawBody, timestamp, signature, (String) payload.get("response_url"),
                APPROVAL_UNAVAILABLE_TEXT);
        }

        String responseUrl = (String) payload.get("response_url");
        Responder responder = toResponder(payload, verifiedConnection);

        if (!approved) {
            String triggerId = (String) payload.get("trigger_id");

            if (triggerId != null &&
                jobResumeFacade.checkResponder(resumeId, responder) == JobResumeOutcome.NOT_ALLOWED) {

                postEphemeral(responseUrl, JobResumeFacade.NOT_ALLOWED_TEXT);

                return Result.HANDLED;
            }

            if (triggerId != null && openDiscardCommentModal(
                verifiedConnection.connection(), triggerId, resumeId, responseUrl)) {
                return Result.HANDLED;
            }
        }

        String userName = extractUserName(payload);

        resolveDecision(
            resumeId, Map.of("approved", approved), responseUrl, approved, userName, responder);

        return Result.HANDLED;
    }

    private Result handleAnswerSubmit(
        Map<String, ?> payload, Map<String, ?> action, String rawBody, @Nullable String timestamp,
        @Nullable String signature) {

        String resumeId = (String) action.get("value");

        VerifiedConnection verifiedConnection = verify(resumeId, rawBody, timestamp, signature);

        if (verifiedConnection == UNVERIFIED) {
            return Result.UNAUTHORIZED;
        }

        if (verifiedConnection == UNAVAILABLE) {
            return Result.UNAVAILABLE;
        }

        if (verifiedConnection == UNPARSEABLE) {
            return Result.IGNORED;
        }

        if (verifiedConnection == EXPIRED) {
            return handleExpired(rawBody, timestamp, signature, (String) payload.get("response_url"),
                QUESTION_CLOSED_TEXT);
        }

        String responseUrl = (String) payload.get("response_url");

        Map<String, Object> answers = extractAnswers(payload);

        boolean form = ACTION_FORM_SUBMIT.equals(action.get("action_id"));

        if (answers.isEmpty() && !form) {
            postEphemeral(responseUrl, NO_ANSWER_TEXT);

            return Result.HANDLED;
        }

        String userName = extractUserName(payload);

        JobResumeOutcome outcome;

        try {
            outcome = jobResumeFacade.resumeJob(resumeId, answers, toResponder(payload, verifiedConnection));
        } catch (ApprovalInputException approvalInputException) {
            postEphemeral(
                responseUrl, form ? invalidFormText(approvalInputException.getErrors()) : QUESTION_NOT_READY_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            postEphemeral(responseUrl, JobResumeFacade.NOT_ALLOWED_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            postEphemeral(responseUrl, QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT);

            return Result.HANDLED;
        }

        String closedText = switch (outcome) {
            case OK -> answeredText(userName);
            case GONE -> ":information_source: " + QUESTION_CLOSED_TEXT;
            case JOB_FAILED -> ":warning: The run ended, so this question can no longer be answered.";
            case INVALID_ID, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED -> null;
        };

        if (closedText == null) {
            postEphemeral(responseUrl, QUESTION_NOT_READY_TEXT);
        } else {
            replaceMessage(responseUrl, closedText);
        }

        return Result.HANDLED;
    }

    private Result handleViewSubmission(
        Map<String, ?> payload, String rawBody, @Nullable String timestamp, @Nullable String signature) {

        Map<String, ?> view = asMap(payload.get("view"));

        if (view == null || !CALLBACK_DISCARD_COMMENT.equals(view.get("callback_id"))) {
            return Result.IGNORED;
        }

        Map<String, ?> privateMetadata = parsePrivateMetadata((String) view.get("private_metadata"));

        if (privateMetadata == null) {
            return Result.IGNORED;
        }

        String resumeId = (String) privateMetadata.get("resumeId");

        VerifiedConnection verifiedConnection = verify(resumeId, rawBody, timestamp, signature);

        if (verifiedConnection == UNVERIFIED) {
            return Result.UNAUTHORIZED;
        }

        if (verifiedConnection == UNAVAILABLE) {
            return Result.UNAVAILABLE;
        }

        if (verifiedConnection == UNPARSEABLE) {
            return Result.IGNORED;
        }

        if (verifiedConnection == EXPIRED) {
            return handleExpired(rawBody, timestamp, signature, (String) privateMetadata.get("responseUrl"),
                APPROVAL_UNAVAILABLE_TEXT);
        }

        String comment = extractComment(view);
        String userName = extractUserName(payload);

        Map<String, Object> data = new LinkedHashMap<>();

        data.put("approved", false);

        if (comment != null && !comment.isBlank()) {
            data.put("comment", comment);
        }

        resolveDecision(
            resumeId, data, (String) privateMetadata.get("responseUrl"), false, userName,
            toResponder(payload, verifiedConnection));

        return Result.HANDLED;
    }

    private void resolveDecision(
        String resumeId, Map<String, Object> data, @Nullable String responseUrl, boolean approved,
        @Nullable String userName, Responder responder) {

        JobResumeOutcome outcome;

        try {
            outcome = jobResumeFacade.resumeJob(resumeId, data, responder);
        } catch (ApprovalInputException approvalInputException) {
            postEphemeral(responseUrl, NOT_A_DECISION_TEXT);

            return;
        }

        rewriteMessage(responseUrl, resumeId, outcome, approved, userName);
    }

    private static final VerifiedConnection EXPIRED = VerifiedConnection.unverified();
    private static final VerifiedConnection UNPARSEABLE = VerifiedConnection.unverified();
    private static final VerifiedConnection UNAVAILABLE = VerifiedConnection.unverified();
    private static final VerifiedConnection UNVERIFIED = VerifiedConnection.unverified();

    private VerifiedConnection verify(
        @Nullable String resumeId, String rawBody, @Nullable String timestamp, @Nullable String signature) {

        if (resumeId == null) {
            return UNPARSEABLE;
        }

        String innerToken = approvalTokens == null
            ? resumeId
            : approvalTokens.resolveInnerToken(resumeId)
                .orElse(null);

        if (innerToken == null) {
            log.warn(
                "Ignored Slack interactivity callback with an unverifiable or expired resume id {}",
                abbreviate(resumeId));

            return EXPIRED;
        }

        JobResumeId jobResumeId;

        try {
            jobResumeId = JobResumeId.parse(innerToken);
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Ignored Slack interactivity callback with a malformed resume id {}: {}", abbreviate(resumeId),
                exceptionClass.getName());

            return UNPARSEABLE;
        }

        if (!isTimestampFresh(timestamp) || signature == null) {
            return UNVERIFIED;
        }

        VerifiedConnection verifiedConnection = TenantContext.callWithTenantId(
            jobResumeId.getTenantId(), () -> findVerifiedConnection(rawBody, timestamp, signature));

        if (verifiedConnection == null) {
            log.warn("Rejected Slack interactivity callback with an unverifiable signature");

            return UNVERIFIED;
        }

        return verifiedConnection;
    }

    private Result handleExpired(
        String rawBody, @Nullable String timestamp, @Nullable String signature, @Nullable String responseUrl,
        String text) {

        if (!isTimestampFresh(timestamp) || signature == null) {
            return Result.IGNORED;
        }

        VerifiedConnection verifiedConnection = findVerifiedConnection(rawBody, timestamp, signature);

        if (verifiedConnection == null || verifiedConnection == UNAVAILABLE) {
            return Result.IGNORED;
        }

        postEphemeral(responseUrl, text);

        return Result.HANDLED;
    }

    private static String abbreviate(String resumeId) {
        return resumeId.length() <= 12 ? resumeId : resumeId.substring(0, 12) + "…";
    }

    private static String answeredText(@Nullable String userName) {
        return ":white_check_mark: Answered" + (userName == null ? "" : " by @" + escapeMrkdwn(userName)) + ".";
    }

    private static @Nullable String asApprovedBy(@Nullable String userName) {
        return userName == null ? null : "@" + userName;
    }

    private static String escapeMrkdwn(String text) {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }

    private static String invalidFormText(List<String> errors) {
        String text = String.join("; ", errors);
        String ending = ". ";

        if (text.length() > MAX_ERROR_LENGTH) {
            int end = Character.isHighSurrogate(text.charAt(MAX_ERROR_LENGTH - 1))
                ? MAX_ERROR_LENGTH - 1 : MAX_ERROR_LENGTH;

            text = text.substring(0, end);
            ending = "... ";
        }

        return escapeMrkdwn(text) + ending + CORRECT_ANSWER_TEXT;
    }

    private static @Nullable Map<String, ?> parsePayload(String rawBody) {
        for (String parameter : rawBody.split("&")) {
            if (!parameter.startsWith("payload=")) {
                continue;
            }

            String json = URLDecoder.decode(parameter.substring("payload=".length()), StandardCharsets.UTF_8);

            try {
                return JsonUtils.readMap(json);
            } catch (Exception exception) {
                return null;
            }
        }

        return null;
    }

    private static @Nullable Map<String, ?> parsePrivateMetadata(@Nullable String privateMetadata) {
        if (privateMetadata == null || privateMetadata.isBlank()) {
            return null;
        }

        try {
            return JsonUtils.readMap(privateMetadata);
        } catch (Exception exception) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> firstAction(Map<String, ?> payload) {
        Object actions = payload.get("actions");

        if (actions instanceof List<?> actionList && !actionList.isEmpty()
            && actionList.getFirst() instanceof Map<?, ?> action) {

            return (Map<String, ?>) action;
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable String extractUserName(Map<String, ?> payload) {
        if (payload.get("user") instanceof Map<?, ?> user) {
            Map<String, ?> userMap = (Map<String, ?>) user;

            return (String) (userMap.get("username") != null ? userMap.get("username") : userMap.get("name"));
        }

        return null;
    }

    private static Responder toResponder(Map<String, ?> payload, VerifiedConnection verifiedConnection) {
        Map<String, ?> user = asMap(payload.get("user"));

        String userId = user != null && user.get("id") instanceof String id ? id : "";

        return Responder.slack(userId, asApprovedBy(extractUserName(payload)), verifiedConnection.connectionIds());
    }

    private static Map<String, Object> extractAnswers(Map<String, ?> payload) {
        Map<String, Object> answers = new LinkedHashMap<>();

        Map<String, ?> values = extractStateValues(payload);

        if (values == null) {
            return answers;
        }

        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String blockId = entry.getKey();

            if (!blockId.startsWith(ANSWER_BLOCK_ID_PREFIX)) {
                continue;
            }

            Map<String, ?> block = asMap(entry.getValue());

            Map<String, ?> element = block == null ? null : asMap(block.get(ANSWER_ACTION_ID));

            Object answer = element == null ? null : extractAnswer(element);

            if (answer != null) {
                answers.put(blockId.substring(ANSWER_BLOCK_ID_PREFIX.length()), answer);
            }
        }

        return answers;
    }

    private static @Nullable Object extractAnswer(Map<String, ?> element) {
        Object type = element.get("type");

        if (Objects.equals(type, "radio_buttons") || Objects.equals(type, "static_select")) {
            return extractOptionValue(element.get("selected_option"));
        }

        if (Objects.equals(type, "checkboxes")) {
            return extractOptionValues(element.get("selected_options"));
        }

        if (Objects.equals(type, "plain_text_input") && element.get("value") instanceof String text
            && !text.isBlank()) {

            return text.strip();
        }

        return null;
    }

    private static @Nullable String extractOptionValue(@Nullable Object option) {
        return option instanceof Map<?, ?> optionMap && optionMap.get("value") instanceof String value
            && !value.isBlank() ? value : null;
    }

    private static @Nullable List<String> extractOptionValues(@Nullable Object options) {
        if (!(options instanceof List<?> optionList)) {
            return null;
        }

        List<String> optionValues = new ArrayList<>();

        for (Object option : optionList) {
            String optionValue = extractOptionValue(option);

            if (optionValue != null) {
                optionValues.add(optionValue);
            }
        }

        return optionValues.isEmpty() ? null : optionValues;
    }

    private static @Nullable Map<String, ?> extractStateValues(Map<String, ?> container) {
        Map<String, ?> state = asMap(container.get("state"));

        return state == null ? null : asMap(state.get("values"));
    }

    private static @Nullable String extractComment(Map<String, ?> view) {
        Map<String, ?> values = extractStateValues(view);

        if (values == null) {
            return null;
        }

        Map<String, ?> commentBlock = asMap(values.get(COMMENT_BLOCK_ID));

        if (commentBlock == null) {
            return null;
        }

        Map<String, ?> commentInput = asMap(commentBlock.get(COMMENT_ACTION_ID));

        return commentInput == null ? null : (String) commentInput.get("value");
    }

    private static boolean isTimestampFresh(@Nullable String timestamp) {
        if (timestamp == null) {
            return false;
        }

        long timestampSeconds;

        try {
            timestampSeconds = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException numberFormatException) {
            return false;
        }

        Instant now = Instant.now();

        return Math.abs(now.getEpochSecond() - timestampSeconds) <= TIMESTAMP_TOLERANCE_SECONDS;
    }

    private @Nullable VerifiedConnection findVerifiedConnection(
        String rawBody, String timestamp, String signature) {

        String baseString = "v0:" + timestamp + ":" + rawBody;

        byte[] signatureBytes = signature.getBytes(StandardCharsets.UTF_8);
        boolean enumerationFailed = false;
        List<Connection> verifiedConnections = new ArrayList<>();

        for (PlatformType platformType : PlatformType.values()) {
            try {
                for (Connection connection : connectionService.getConnections("slack", 1, platformType)) {
                    Object signingSecret = connection.getParameters()
                        .get("signingSecret");

                    if (signingSecret instanceof String signingSecretString && !signingSecretString.isBlank()) {
                        String expected = "v0=" + hmacSha256Hex(signingSecretString, baseString);

                        if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signatureBytes)) {
                            verifiedConnections.add(connection);
                        }
                    }
                }
            } catch (Exception exception) {
                log.warn("Could not enumerate {} Slack connections", platformType, exception);

                enumerationFailed = true;
            }
        }

        if (!verifiedConnections.isEmpty()) {
            return VerifiedConnection.of(verifiedConnections);
        }

        return enumerationFailed ? UNAVAILABLE : null;
    }

    private static String getClassNames(Exception exception) {
        Class<? extends Exception> exceptionClass = exception.getClass();

        Throwable cause = exception.getCause();

        if (cause == null) {
            return exceptionClass.getName();
        }

        Class<? extends Throwable> causeClass = cause.getClass();

        return exceptionClass.getName() + ", cause: " + causeClass.getName();
    }

    private static String hmacSha256Hex(String secret, String baseString) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(baseString.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to compute the Slack request signature", exception);
        }
    }

    private boolean openDiscardCommentModal(
        Connection connection, String triggerId, @Nullable String resumeId, @Nullable String responseUrl) {

        Object botToken = connection.getParameters()
            .get("access_token");

        if (!(botToken instanceof String botTokenString) || botTokenString.isBlank()) {
            log.warn(
                "Could not open the Slack discard-comment modal: the matched Slack connection has no bot token; " +
                    "discarding without a comment");

            return false;
        }

        Map<String, Object> privateMetadata = new LinkedHashMap<>();

        privateMetadata.put("resumeId", resumeId);
        privateMetadata.put("responseUrl", responseUrl == null ? "" : responseUrl);

        Map<String, Object> requestBody = Map.of(
            "trigger_id", triggerId, "view", buildDiscardCommentView(JsonUtils.write(privateMetadata)));

        try {
            Map<String, ?> response = restClient.post()
                .uri(VIEWS_OPEN_URL)
                .header("Authorization", "Bearer " + botTokenString)
                .body(requestBody)
                .retrieve()
                .body(Map.class);

            if (response != null && Boolean.TRUE.equals(response.get("ok"))) {
                return true;
            }

            log.warn(
                "Could not open the Slack discard-comment modal: Slack answered {}; discarding without a comment",
                response == null ? "with an empty body" : response.get("error"));

            return false;
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Could not open the Slack discard-comment modal; discarding without a comment: {}",
                exceptionClass.getName());

            return false;
        }
    }

    private static Map<String, Object> buildDiscardCommentView(String privateMetadata) {
        return Map.of(
            "type", "modal",
            "callback_id", CALLBACK_DISCARD_COMMENT,
            "private_metadata", privateMetadata,
            "title", plainText("Discard approval"),
            "submit", plainText("Discard"),
            "close", plainText("Cancel"),
            "blocks", List.of(
                Map.of(
                    "type", "input",
                    "block_id", COMMENT_BLOCK_ID,
                    "optional", true,
                    "label", plainText("Comment (optional)"),
                    "element", Map.of(
                        "type", "plain_text_input",
                        "action_id", COMMENT_ACTION_ID,
                        "multiline", true))));
    }

    private static Map<String, Object> plainText(String text) {
        return Map.of("type", "plain_text", "text", text);
    }

    private void rewriteMessage(
        @Nullable String responseUrl, String resumeId, JobResumeOutcome outcome, boolean approved,
        @Nullable String userName) {

        if (responseUrl == null || responseUrl.isBlank()) {
            return;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            postToResponseUrl(
                responseUrl,
                Map.of(
                    "response_type", "ephemeral", "replace_original", false, "text", WAITING_FOR_ANOTHER_STEP_TEXT));

            return;
        }

        if (outcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            postToResponseUrl(
                responseUrl,
                Map.of("response_type", "ephemeral", "replace_original", false, "text",
                    JobResumeFacade.NOT_YET_SUSPENDED_TEXT));

            return;
        }

        if (outcome == JobResumeOutcome.REVIEWER_REQUIRED) {
            postToResponseUrl(
                responseUrl,
                Map.of("response_type", "ephemeral", "replace_original", false, "text", REVIEWER_REQUIRED_TEXT));

            return;
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            postEphemeral(responseUrl, JobResumeFacade.NOT_ALLOWED_TEXT);

            return;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isAwaitingAnswer(resumeId)) {
            postEphemeral(responseUrl, NOT_A_DECISION_TEXT);

            return;
        }

        String by = userName == null ? "" : " by @" + userName;

        String text = switch (outcome) {
            case OK -> (approved ? ":white_check_mark: Approved" : ":no_entry_sign: Discarded") + by + ".";
            case GONE -> switch (approvalResolutionLookup.describe(resumeId)) {
                case RESOLVED -> ":information_source: This approval was already resolved.";
                case EXPIRED -> ":hourglass: This approval expired before it was resolved.";
                case UNAVAILABLE -> ":warning: This approval is no longer available.";
            };
            case INVALID_ID, JOB_FAILED, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED ->
                ":warning: This approval is no longer available.";
        };

        postToResponseUrl(responseUrl, Map.of("replace_original", true, "text", text));
    }

    private void postEphemeral(@Nullable String responseUrl, String text) {
        if (responseUrl == null || responseUrl.isBlank()) {
            return;
        }

        postToResponseUrl(
            responseUrl, Map.of("response_type", "ephemeral", "replace_original", false, "text", text));
    }

    private void replaceMessage(@Nullable String responseUrl, String text) {
        if (responseUrl == null || responseUrl.isBlank()) {
            return;
        }

        postToResponseUrl(responseUrl, Map.of("replace_original", true, "text", text));
    }

    private void postToResponseUrl(String responseUrl, Map<String, Object> body) {
        try {
            restClient.post()
                .uri(responseUrl)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        } catch (Exception exception) {
            log.warn("Could not update the Slack message: {}", getClassNames(exception));
        }
    }
}
