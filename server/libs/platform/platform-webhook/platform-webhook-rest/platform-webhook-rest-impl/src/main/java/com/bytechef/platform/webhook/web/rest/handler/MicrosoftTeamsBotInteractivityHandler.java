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
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Invalid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.NotEndorsed;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
import com.bytechef.platform.botframework.BotFrameworkTokens;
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
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotInteractivityHandler {

    public static final int MAX_BODY_LENGTH = 1024 * 1024;

    private static final String APPROVAL_UNAVAILABLE_TEXT = "This approval is no longer available.";
    private static final String BYTECHEF = "bytechef";
    private static final String CORRECT_ANSWER_TEXT =
        "Correct the form and send it again, or use the link in the message to answer on the page.";
    private static final Pattern ENTITY_START_PATTERN = Pattern.compile("&(?=#?\\w+;)");
    private static final Pattern GUID_PATTERN = Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final Pattern MARKDOWN_CHARACTER_PATTERN = Pattern.compile(
        "[\\\\`*\\[\\]<>~]|(?<![A-Za-z0-9])_|_(?![A-Za-z0-9])");
    private static final int MAX_ERROR_LENGTH = 500;
    private static final String MESSAGE_CONTENT_TYPE = "application/vnd.microsoft.activity.message";
    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String QUESTION_CLOSED_TEXT = "This question was already answered or has expired.";
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT =
        "This request is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";
    private static final Set<String> RESERVED_KEYS = Set.of(
        "answeredBy", "approved", "approvedBy", BYTECHEF, "msteams", "resumeId");
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final Pattern TEMPLATE_START_PATTERN = Pattern.compile("\\{(?=\\{)");
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotInteractivityHandler.class);

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final @Nullable ApprovalTokens approvalTokens;
    private final BotFrameworkTokenVerifier botFrameworkTokenVerifier;
    private final MicrosoftTeamsBotCardUpdater cardUpdater;
    private final ConnectionService connectionService;
    private final JobResumeFacade jobResumeFacade;

    @SuppressFBWarnings("EI")
    public MicrosoftTeamsBotInteractivityHandler(
        ApprovalResolutionLookup approvalResolutionLookup, @Nullable ApprovalTokens approvalTokens,
        BotFrameworkTokens botFrameworkTokens, BotFrameworkTokenVerifier botFrameworkTokenVerifier,
        ConnectionService connectionService, JobResumeFacade jobResumeFacade, RestClient restClient,
        Executor updateExecutor) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.approvalTokens = approvalTokens;
        this.botFrameworkTokenVerifier = botFrameworkTokenVerifier;
        this.cardUpdater = new MicrosoftTeamsBotCardUpdater(
            botFrameworkTokens, Clock.systemUTC(), restClient, updateExecutor);
        this.connectionService = connectionService;
        this.jobResumeFacade = jobResumeFacade;
    }

    public Result handle(String rawBody, @Nullable String authorizationHeader) {
        if (rawBody.length() > MAX_BODY_LENGTH) {
            return Result.refused(HttpStatus.CONTENT_TOO_LARGE);
        }

        Map<String, ?> activity = parse(rawBody);

        if (activity == null) {
            return Result.refused(HttpStatus.UNAUTHORIZED);
        }

        return switch (botFrameworkTokenVerifier.verify(
            authorizationHeader, getString(activity, "serviceUrl"), getString(activity, "channelId"))) {

            case Invalid invalid -> {
                log.warn("Rejected a Microsoft Teams request: {}", invalid.reason());

                yield Result.refused(HttpStatus.UNAUTHORIZED);
            }
            case NotEndorsed notEndorsed -> {
                log.warn("Rejected a Microsoft Teams request: {}", notEndorsed.reason());

                yield Result.refused(HttpStatus.FORBIDDEN);
            }
            case Valid valid -> handleVerified(activity, valid);
        };
    }

    private Result handleVerified(Map<String, ?> activity, Valid valid) {
        Map<String, ?> data = getCardData(activity);

        Kind kind = data == null ? null : Kind.of(getString(data, BYTECHEF));

        if (kind == null) {
            return Result.passedOn();
        }

        String resumeId = getString(data, "resumeId");
        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (resumeId == null || tenantId == null) {
            log.info("Microsoft Teams card answer with an expired or unverifiable resume id");

            return Result.message(kind == Kind.ANSWER ? QUESTION_CLOSED_TEXT : APPROVAL_UNAVAILABLE_TEXT);
        }

        ConnectionLookup connectionLookup = TenantContext.callWithTenantId(
            tenantId, () -> findConnections(valid.audience(), getMicrosoftTenantId(activity)));

        List<Connection> connections = connectionLookup.connections();

        if (connections.isEmpty()) {
            if (connectionLookup.failed()) {
                return Result.refused(HttpStatus.SERVICE_UNAVAILABLE);
            }

            log.warn("Rejected a Microsoft Teams card answer: no connection belongs to the bot that received it");

            return Result.refused(HttpStatus.UNAUTHORIZED);
        }

        VerifiedConnection verifiedConnection = VerifiedConnection.of(connections);

        String name = getResponderName(activity);
        Responder responder = Responder.microsoftTeamsBot(
            getResponderId(activity), name, verifiedConnection.connectionIds());

        Reply reply = kind == Kind.ANSWER
            ? answer(tenantId, resumeId, getAnswers(data), responder)
            : decide(tenantId, resumeId, kind == Kind.APPROVE, responder);

        if (reply.card() == null) {
            return Result.message(reply.message());
        }

        cardUpdater.scheduleUpdate(
            valid.serviceUrl(), getString(asMap(activity.get("conversation")), "id"), getString(activity, "replyToId"),
            connections, reply.card(), reply.isResolved());

        return reply.isResolved() ? Result.card(reply.card()) : Result.message(reply.message());
    }

    private Reply answer(String tenantId, String resumeId, Map<String, Object> answers, Responder responder) {
        JobResumeOutcome outcome;

        try {
            outcome = resume(tenantId, resumeId, answers, responder);
        } catch (ApprovalInputException approvalInputException) {
            return Reply.message(toInvalidAnswerText(approvalInputException.getErrors()));
        } catch (RuntimeException runtimeException) {
            logFailedResume(resumeId, runtimeException);

            return Reply.message(QUESTION_NOT_READY_TEXT);
        }

        return switch (outcome) {
            case OK -> Reply.resolved("Answered", responder.displayName());
            case GONE -> Reply.closed(QUESTION_CLOSED_TEXT);
            case JOB_FAILED -> Reply.closed("The run ended, so this question can no longer be answered.");
            case NOT_ALLOWED -> Reply.message(JobResumeFacade.NOT_ALLOWED_TEXT);
            case INVALID_ID -> Reply.message(
                approvalResolutionLookup.isQueued(resumeId)
                    ? QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT : QUESTION_NOT_READY_TEXT);
            case NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED -> Reply.message(QUESTION_NOT_READY_TEXT);
        };
    }

    private Reply decide(String tenantId, String resumeId, boolean approved, Responder responder) {
        JobResumeOutcome outcome;

        try {
            outcome = resume(tenantId, resumeId, Map.of("approved", approved), responder);
        } catch (ApprovalInputException approvalInputException) {
            return Reply.message(NOT_A_DECISION_TEXT);
        } catch (RuntimeException runtimeException) {
            logFailedResume(resumeId, runtimeException);

            return Reply.message(JobResumeFacade.NOT_YET_SUSPENDED_TEXT);
        }

        return switch (outcome) {
            case OK -> Reply.resolved(approved ? "Approved" : "Discarded", responder.displayName());
            case GONE -> Reply.closed(
                switch (approvalResolutionLookup.describe(resumeId)) {
                    case RESOLVED -> "This approval was already resolved.";
                    case EXPIRED -> "This approval expired before it was resolved.";
                    case UNAVAILABLE -> APPROVAL_UNAVAILABLE_TEXT;
                });
            case JOB_FAILED -> Reply.closed(APPROVAL_UNAVAILABLE_TEXT);
            case NOT_ALLOWED -> Reply.message(JobResumeFacade.NOT_ALLOWED_TEXT);
            case NOT_YET_SUSPENDED -> Reply.message(JobResumeFacade.NOT_YET_SUSPENDED_TEXT);
            case REVIEWER_REQUIRED -> Reply.message(REVIEWER_REQUIRED_TEXT);
            case INVALID_ID, STREAMING_NOT_ALLOWED -> Reply.message(toRefusedDecisionText(resumeId));
        };
    }

    private String toRefusedDecisionText(String resumeId) {
        if (approvalResolutionLookup.isQueued(resumeId)) {
            return WAITING_FOR_ANOTHER_STEP_TEXT;
        }

        return approvalResolutionLookup.isAwaitingAnswer(resumeId) ? NOT_A_DECISION_TEXT : APPROVAL_UNAVAILABLE_TEXT;
    }

    private JobResumeOutcome resume(
        String tenantId, String resumeId, Map<String, Object> data, Responder responder) {

        try {
            return TenantContext.callWithTenantId(
                tenantId, () -> jobResumeFacade.resumeJob(resumeId, data, responder));
        } catch (RuntimeException runtimeException) {
            if (runtimeException.getCause() instanceof ApprovalInputException approvalInputException) {
                throw approvalInputException;
            }

            throw runtimeException;
        }
    }

    private ConnectionLookup findConnections(String clientId, @Nullable String microsoftTenantId) {
        List<Connection> connections = new ArrayList<>();
        boolean failed = false;

        for (PlatformType platformType : PlatformType.values()) {
            try {
                for (Connection connection : connectionService.getConnections("microsoftTeamsBot", 1, platformType)) {
                    try {
                        Map<String, ?> parameters = connection.getParameters();

                        String connectionClientId = getString(parameters, "clientId");

                        if (connectionClientId != null && clientId.equalsIgnoreCase(connectionClientId.strip()) &&
                            isSameMicrosoftTenant(getString(parameters, "tenantId"), microsoftTenantId)) {

                            connections.add(connection);
                        }
                    } catch (RuntimeException runtimeException) {
                        log.warn(
                            "Could not read a Microsoft Teams Bot connection: {}",
                            MicrosoftTeamsBotCardUpdater.getFailureName(runtimeException));

                        failed = true;
                    }
                }
            } catch (RuntimeException runtimeException) {
                log.warn(
                    "Could not enumerate {} Microsoft Teams Bot connections: {}", platformType,
                    MicrosoftTeamsBotCardUpdater.getFailureName(runtimeException));

                failed = true;
            }
        }

        return new ConnectionLookup(connections, failed);
    }

    private static boolean isSameMicrosoftTenant(
        @Nullable String connectionTenantId, @Nullable String microsoftTenantId) {

        if (connectionTenantId == null || microsoftTenantId == null) {
            return true;
        }

        Matcher matcher = GUID_PATTERN.matcher(connectionTenantId);

        return !matcher.matches() || connectionTenantId.equalsIgnoreCase(microsoftTenantId);
    }

    private @Nullable String resolveTenantId(String resumeId) {
        JobResumeId jobResumeId = resolveJobResumeId(resumeId);

        return jobResumeId == null ? null : jobResumeId.getTenantId();
    }

    private @Nullable JobResumeId resolveJobResumeId(String resumeId) {
        String innerToken = approvalTokens == null
            ? resumeId
            : approvalTokens.resolveInnerToken(resumeId)
                .orElse(null);

        if (innerToken == null) {
            return null;
        }

        try {
            return JobResumeId.parse(innerToken);
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }

    private static Map<String, Object> getAnswers(Map<String, ?> data) {
        Map<String, Object> answers = new HashMap<>();

        for (Map.Entry<String, ?> entry : data.entrySet()) {
            Object value = entry.getValue();

            if (!RESERVED_KEYS.contains(entry.getKey()) &&
                (value instanceof String || value instanceof Number || value instanceof Boolean)) {

                answers.put(entry.getKey(), value);
            }
        }

        return answers;
    }

    private static @Nullable Map<String, ?> getCardData(Map<String, ?> activity) {
        if (!"invoke".equals(activity.get("type")) || !"adaptiveCard/action".equals(activity.get("name"))) {
            return null;
        }

        Map<String, ?> value = asMap(activity.get("value"));

        Map<String, ?> action = value == null ? null : asMap(value.get("action"));

        return action == null ? null : asMap(action.get("data"));
    }

    private static @Nullable String getMicrosoftTenantId(Map<String, ?> activity) {
        String tenantId = getString(asMap(activity.get("conversation")), "tenantId");

        if (tenantId != null) {
            return tenantId;
        }

        Map<String, ?> channelData = asMap(activity.get("channelData"));

        return channelData == null ? null : getString(asMap(channelData.get("tenant")), "id");
    }

    private static String getResponderId(Map<String, ?> activity) {
        String id = getString(asMap(activity.get("from")), "aadObjectId");

        return id == null ? "" : id;
    }

    private static @Nullable String getResponderName(Map<String, ?> activity) {
        String name = getString(asMap(activity.get("from")), "name");

        if (name == null) {
            return null;
        }

        String cleanName = name.replaceAll("[\\p{Cntrl}\\s]+", " ")
            .strip();

        return cleanName.isEmpty() ? null : cleanName;
    }

    private static String toInvalidAnswerText(List<String> errors) {
        String text = String.join("; ", errors);

        if (text.length() <= MAX_ERROR_LENGTH) {
            return text + ". " + CORRECT_ANSWER_TEXT;
        }

        int end = Character.isHighSurrogate(text.charAt(MAX_ERROR_LENGTH - 1))
            ? MAX_ERROR_LENGTH - 1 : MAX_ERROR_LENGTH;

        return text.substring(0, end) + "... " + CORRECT_ANSWER_TEXT;
    }

    private static String escape(String text) {
        String escapedText = replaceAll(TEMPLATE_START_PATTERN, text, "{​");

        escapedText = replaceAll(MARKDOWN_CHARACTER_PATTERN, escapedText, "\\\\$0");

        return replaceAll(ENTITY_START_PATTERN, escapedText, "\\\\&");
    }

    private static String replaceAll(Pattern pattern, String text, String replacement) {
        Matcher matcher = pattern.matcher(text);

        return matcher.replaceAll(replacement);
    }

    private void logFailedResume(String resumeId, RuntimeException runtimeException) {
        JobResumeId jobResumeId = resolveJobResumeId(resumeId);

        log.error(
            "Could not resume the run of job {} from a Microsoft Teams card: {}",
            jobResumeId == null ? null : jobResumeId.getJobId(),
            MicrosoftTeamsBotCardUpdater.getFailureName(runtimeException));
    }

    private static @Nullable Map<String, ?> parse(String rawBody) {
        try {
            return JsonUtils.readMap(rawBody);
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    private static @Nullable String getString(@Nullable Map<String, ?> map, String key) {
        return map != null && map.get(key) instanceof String value && !value.isBlank() ? value : null;
    }

    private enum Kind {

        ANSWER, APPROVE, DISCARD;

        private static @Nullable Kind of(@Nullable String value) {
            return switch (value) {
                case "answer" -> ANSWER;
                case "approve" -> APPROVE;
                case "discard" -> DISCARD;
                case null, default -> null;
            };
        }
    }

    private record ConnectionLookup(List<Connection> connections, boolean failed) {
    }

    private record Reply(@Nullable String message, @Nullable Map<String, Object> card) {

        private static Reply closed(String text) {
            return new Reply(text, toCard(text, text));
        }

        private static Reply message(String text) {
            return new Reply(text, null);
        }

        private boolean isResolved() {
            return message == null;
        }

        private static Reply resolved(String text, @Nullable String name) {
            return new Reply(null, toCard(name == null ? text : text + " by " + escape(name), text));
        }

        private static Map<String, Object> toCard(String text, String fallbackText) {
            return Map.of(
                "type", "AdaptiveCard", "$schema", "https://adaptivecards.io/schemas/adaptive-card.json", "version",
                "1.5", "fallbackText", fallbackText, "body",
                List.of(Map.of("type", "TextBlock", "text", text, "wrap", true)));
        }
    }

    @SuppressFBWarnings("EI")
    public record Result(int status, @Nullable Map<String, Object> body, boolean handled) {

        private static Result card(Map<String, Object> card) {
            return answered(MicrosoftTeamsBotCardUpdater.CARD_CONTENT_TYPE, card);
        }

        private static Result message(@Nullable String text) {
            return answered(MESSAGE_CONTENT_TYPE, text == null ? "" : text);
        }

        private static Result passedOn() {
            return new Result(HttpStatus.OK.value(), null, false);
        }

        private static Result refused(HttpStatus httpStatus) {
            return new Result(httpStatus.value(), null, true);
        }

        private static Result answered(String type, Object value) {
            return new Result(
                HttpStatus.OK.value(), Map.of("statusCode", HttpStatus.OK.value(), "type", type, "value", value), true);
        }
    }
}
