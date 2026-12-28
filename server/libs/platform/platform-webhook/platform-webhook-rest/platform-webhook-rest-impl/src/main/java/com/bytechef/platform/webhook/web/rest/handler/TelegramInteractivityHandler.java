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
import com.bytechef.component.definition.approval.ApprovalButtonPayload;
import com.bytechef.component.definition.approval.QuestionButtonPayload;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * @author Ivica Cardic
 */
public class TelegramInteractivityHandler {

    private static final String CALLBACK_QUERY = "callback_query";
    private static final Logger log = LoggerFactory.getLogger(TelegramInteractivityHandler.class);

    private static final VerifiedConnection UNAVAILABLE = VerifiedConnection.unverified();

    private static final int MAX_CALLBACK_TEXT_LENGTH = 200;
    private static final String NO_CHOICE_TEXT = "Choose an option first.";
    private static final String NO_LONGER_AVAILABLE_TEXT = "This approval is no longer available.";
    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String NOT_ANSWERABLE_HERE_TEXT =
        "This cannot be answered here. Use the \"Answer on a page\" link.";
    private static final String OLD_MESSAGE_TEXT =
        "This message is too old to answer here. Use the \"Answer on a page\" link.";
    private static final String QUESTION_CLOSED_TEXT = "This question was already answered or has expired.";
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT =
        "This request is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final ConnectionService connectionService;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;
    private final RestClient restClient;

    @SuppressFBWarnings("EI")
    public TelegramInteractivityHandler(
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

    public static boolean isPress(String rawBody) {
        Map<String, ?> payload = parse(rawBody);

        return payload != null && payload.get(CALLBACK_QUERY) != null;
    }

    public Result handle(String rawBody, @Nullable String secretTokenHeader) {
        return handle(rawBody, new SecretToken(secretTokenHeader, false));
    }

    public Result handleFromTrigger(String rawBody, @Nullable String secretTokenHeader) {
        return handle(rawBody, new SecretToken(secretTokenHeader, true));
    }

    private Result handle(String rawBody, SecretToken secretToken) {
        Map<String, ?> payload = parse(rawBody);

        if (payload == null) {
            return Result.IGNORED;
        }

        Map<String, ?> callbackQuery = asMap(payload.get(CALLBACK_QUERY));

        if (callbackQuery == null) {
            return Result.IGNORED;
        }

        String data = callbackQuery.get("data") instanceof String dataString ? dataString : null;

        Optional<QuestionButtonPayload> questionButtonPayloadOptional = QuestionButtonPayload.parse(data);

        if (questionButtonPayloadOptional.isPresent()) {
            return handleQuestionPress(callbackQuery, questionButtonPayloadOptional.get(), secretToken);
        }

        ApprovalButtonPayload approvalButtonPayload = ApprovalButtonPayload.parse(data)
            .orElse(null);

        if (approvalButtonPayload == null) {
            return Result.IGNORED;
        }

        boolean approved = approvalButtonPayload.approved();

        String resumeId = resolveResumeId(approvalButtonPayload.shortId());

        if (resumeId == null) {
            log.info(
                "Telegram approval callback for an unknown or expired short id {}", approvalButtonPayload.shortId());

            answerWithoutTenant(callbackQuery, secretToken, NO_LONGER_AVAILABLE_TEXT);

            return Result.IGNORED;
        }

        String tenantId = resolveTenantId(resumeId);

        if (tenantId == null) {
            log.warn(
                "Telegram approval callback for short id {} carries an unverifiable resume id",
                approvalButtonPayload.shortId());

            answerWithoutTenant(callbackQuery, secretToken, NO_LONGER_AVAILABLE_TEXT);

            return Result.IGNORED;
        }

        VerifiedConnection verifiedConnection = TenantContext.callWithTenantId(
            tenantId, () -> findVerifiedConnection(secretToken));

        if (verifiedConnection == UNAVAILABLE) {
            return Result.UNAVAILABLE;
        }

        if (verifiedConnection == null) {
            log.warn("Rejected Telegram callback with an unverifiable secret token");

            return Result.UNAUTHORIZED;
        }

        Connection connection = verifiedConnection.connection();

        String userName = extractUserName(callbackQuery);

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(
                tenantId,
                () -> jobResumeFacade.resumeJob(
                    resumeId, Map.of("approved", approved),
                    Responder.telegram(extractUserId(callbackQuery), asApprovedBy(userName),
                        verifiedConnection.connectionIds())));
        } catch (ApprovalInputException approvalInputException) {
            answerCallback(connection, callbackQuery, NOT_A_DECISION_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            answerCallback(connection, callbackQuery, WAITING_FOR_ANOTHER_STEP_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            answerCallback(connection, callbackQuery, JobResumeFacade.NOT_YET_SUSPENDED_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.REVIEWER_REQUIRED) {
            answerCallback(connection, callbackQuery, REVIEWER_REQUIRED_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            answerCallback(connection, callbackQuery, JobResumeFacade.NOT_ALLOWED_TEXT);

            return Result.HANDLED;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isAwaitingAnswer(resumeId)) {
            answerCallback(connection, callbackQuery, NOT_A_DECISION_TEXT);

            return Result.HANDLED;
        }

        answerCallback(connection, callbackQuery, null);
        editMessage(connection, callbackQuery, resumeId, outcome, approved, userName);

        return Result.HANDLED;
    }

    private Result handleQuestionPress(
        Map<String, ?> callbackQuery, QuestionButtonPayload payload, SecretToken secretToken) {

        List<List<Map<String, ?>>> keyboard = extractKeyboard(callbackQuery);

        String shortId = switch (payload) {
            case QuestionButtonPayload.AnswerForm answerForm -> answerForm.shortId();
            case QuestionButtonPayload.Pick pick -> pick.shortId();
            case QuestionButtonPayload.Send send -> send.shortId();
            case QuestionButtonPayload.SendForm sendForm -> sendForm.shortId();
            case QuestionButtonPayload.Write write -> write.shortId();
            default -> findSendShortId(keyboard);
        };

        if (shortId == null) {
            log.info("Telegram question callback for a message without a readable Send button");

            answerWithoutTenant(callbackQuery, secretToken, OLD_MESSAGE_TEXT);

            return Result.IGNORED;
        }

        String resumeId = resolveResumeId(shortId);

        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (resumeId == null || tenantId == null) {
            log.info("Telegram question callback for an unknown, expired or unverifiable short id");

            answerWithoutTenant(callbackQuery, secretToken, QUESTION_CLOSED_TEXT);

            return Result.IGNORED;
        }

        VerifiedConnection verifiedConnection = TenantContext.callWithTenantId(
            tenantId, () -> findVerifiedConnection(secretToken));

        if (verifiedConnection == UNAVAILABLE) {
            return Result.UNAVAILABLE;
        }

        if (verifiedConnection == null) {
            log.warn("Rejected Telegram callback with an unverifiable secret token");

            return Result.UNAUTHORIZED;
        }

        if (payload instanceof QuestionButtonPayload.Pick pick) {
            answerQuestion(
                verifiedConnection, callbackQuery, tenantId, resumeId,
                Map.of(pick.questionIndex(), List.of(pick.optionIndex())));
        } else if (payload instanceof QuestionButtonPayload.Send ||
            payload instanceof QuestionButtonPayload.SendForm) {

            sendChoices(
                verifiedConnection, callbackQuery, tenantId, resumeId, keyboard,
                payload instanceof QuestionButtonPayload.SendForm);
        } else if (payload instanceof QuestionButtonPayload.Tick ||
            payload instanceof QuestionButtonPayload.TickSingle) {

            redrawTicks(verifiedConnection, callbackQuery, tenantId, resumeId, keyboard, payload);
        } else {
            answerCallback(verifiedConnection.connection(), callbackQuery, NOT_ANSWERABLE_HERE_TEXT);
        }

        return Result.HANDLED;
    }

    private void sendChoices(
        VerifiedConnection verifiedConnection, Map<String, ?> callbackQuery, String tenantId, String resumeId,
        @Nullable List<List<Map<String, ?>>> keyboard, boolean emptyAllowed) {

        Connection connection = verifiedConnection.connection();

        if (keyboard == null) {
            answerCallback(connection, callbackQuery, OLD_MESSAGE_TEXT);

            return;
        }

        Map<Integer, List<Integer>> choices = extractChoices(keyboard);

        if (choices.isEmpty() && !emptyAllowed) {
            answerCallback(connection, callbackQuery, NO_CHOICE_TEXT);

            return;
        }

        answerQuestion(verifiedConnection, callbackQuery, tenantId, resumeId, choices);
    }

    private void answerQuestion(
        VerifiedConnection verifiedConnection, Map<String, ?> callbackQuery, String tenantId, String resumeId,
        Map<Integer, List<Integer>> choices) {

        Connection connection = verifiedConnection.connection();
        String responderName = extractResponderName(callbackQuery);

        Responder responder = toResponder(verifiedConnection, callbackQuery);

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(
                tenantId, () -> jobResumeFacade.resumeJobWithChoices(resumeId, choices, responder));
        } catch (ApprovalInputException approvalInputException) {
            answerCallback(
                connection, callbackQuery, cutCallbackText(String.join("; ", approvalInputException.getErrors())));

            return;
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            answerCallback(connection, callbackQuery, JobResumeFacade.NOT_ALLOWED_TEXT);

            return;
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            answerCallback(connection, callbackQuery, QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT);

            return;
        }

        String closedText = switch (outcome) {
            case OK -> responderName == null ? "Answered." : "Answered by " + responderName + ".";
            case GONE -> QUESTION_CLOSED_TEXT;
            case JOB_FAILED -> "The run ended, so this question can no longer be answered.";
            case INVALID_ID, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED -> null;
        };

        if (closedText == null) {
            answerCallback(connection, callbackQuery, QUESTION_NOT_READY_TEXT);

            return;
        }

        Map<String, Object> body = createMessageBody(callbackQuery);

        if (body == null) {
            answerCallback(connection, callbackQuery, cutCallbackText(closedText));

            return;
        }

        body.put("text", closedText);
        body.put("link_preview_options", Map.of("is_disabled", true));

        answerCallback(connection, callbackQuery, null);
        callTelegram(connection, "editMessageText", body);
    }

    private static JobResumeOutcome resumeInTenant(String tenantId, Callable<JobResumeOutcome> resume) {
        try {
            return TenantContext.callWithTenantId(tenantId, resume);
        } catch (RuntimeException runtimeException) {
            if (runtimeException.getCause() instanceof ApprovalInputException approvalInputException) {
                throw approvalInputException;
            }

            throw runtimeException;
        }
    }

    private void redrawTicks(
        VerifiedConnection verifiedConnection, Map<String, ?> callbackQuery, String tenantId, String resumeId,
        @Nullable List<List<Map<String, ?>>> keyboard, QuestionButtonPayload pressedPayload) {

        Connection connection = verifiedConnection.connection();

        Map<String, Object> body = createMessageBody(callbackQuery);

        if (body == null || keyboard == null || !hasButton(keyboard, pressedPayload)) {
            answerCallback(connection, callbackQuery, OLD_MESSAGE_TEXT);

            return;
        }

        Responder responder = toResponder(verifiedConnection, callbackQuery);

        JobResumeOutcome outcome;

        try {
            outcome = TenantContext.callWithTenantId(
                tenantId, () -> jobResumeFacade.checkResponder(resumeId, responder));
        } catch (RuntimeException runtimeException) {
            log.warn("Could not check who may answer through Telegram: {}", getFailureName(runtimeException));

            answerCallback(connection, callbackQuery, QUESTION_NOT_READY_TEXT);

            return;
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            answerCallback(connection, callbackQuery, JobResumeFacade.NOT_ALLOWED_TEXT);

            return;
        }

        List<List<Map<String, ?>>> redrawnKeyboard = new ArrayList<>();

        for (List<Map<String, ?>> row : keyboard) {
            List<Map<String, ?>> redrawnRow = new ArrayList<>();

            for (Map<String, ?> button : row) {
                redrawnRow.add(redrawButton(button, pressedPayload));
            }

            redrawnKeyboard.add(redrawnRow);
        }

        body.put("reply_markup", Map.of("inline_keyboard", redrawnKeyboard));

        callTelegram(connection, "editMessageReplyMarkup", body);
        answerCallback(connection, callbackQuery, null);
    }

    private static String getFailureName(RuntimeException runtimeException) {
        Throwable cause = runtimeException.getCause();

        Class<? extends Throwable> failureClass = cause == null ? runtimeException.getClass() : cause.getClass();

        return failureClass.getName();
    }

    private @Nullable String resolveTenantId(String resumeId) {
        String innerToken = approvalTokens == null
            ? resumeId
            : approvalTokens.resolveInnerToken(resumeId)
                .orElse(null);

        if (innerToken == null) {
            return null;
        }

        try {
            JobResumeId jobResumeId = JobResumeId.parse(innerToken);

            return jobResumeId.getTenantId();
        } catch (Exception exception) {
            return null;
        }
    }

    private @Nullable VerifiedConnection findVerifiedConnection(SecretToken secretToken) {
        if (secretToken.isMissing()) {
            return null;
        }

        boolean enumerationFailed = false;
        List<Connection> verifiedConnections = new ArrayList<>();

        for (PlatformType platformType : PlatformType.values()) {
            try {
                for (Connection connection : connectionService.getConnections("telegram", 1, platformType)) {
                    if (secretToken.matches(connection)) {
                        verifiedConnections.add(connection);
                    }
                }
            } catch (Exception exception) {
                log.warn("Could not enumerate {} Telegram connections", platformType, exception);

                enumerationFailed = true;
            }
        }

        if (!verifiedConnections.isEmpty()) {
            return VerifiedConnection.of(verifiedConnections);
        }

        return enumerationFailed ? UNAVAILABLE : null;
    }

    private void answerWithoutTenant(
        Map<String, ?> callbackQuery, SecretToken secretToken, String text) {

        VerifiedConnection verifiedConnection = findVerifiedConnection(secretToken);

        if (verifiedConnection == null || verifiedConnection == UNAVAILABLE) {
            return;
        }

        answerCallback(verifiedConnection.connection(), callbackQuery, text);
    }

    private void answerCallback(Connection connection, Map<String, ?> callbackQuery, @Nullable String text) {
        Object callbackQueryId = callbackQuery.get("id");

        if (callbackQueryId == null) {
            return;
        }

        Map<String, Object> body = text == null
            ? Map.of("callback_query_id", callbackQueryId)
            : Map.of("callback_query_id", callbackQueryId, "text", text);

        callTelegram(connection, "answerCallbackQuery", body);
    }

    private void editMessage(
        Connection connection, Map<String, ?> callbackQuery, String resumeId, JobResumeOutcome outcome,
        boolean approved, @Nullable String userName) {

        Map<String, Object> body = createMessageBody(callbackQuery);

        if (body == null) {
            return;
        }

        String by = userName == null ? "" : " by @" + userName;

        String text = switch (outcome) {
            case OK -> (approved ? "✅ Approved" : "🚫 Discarded") + by + ".";
            case GONE -> switch (approvalResolutionLookup.describe(resumeId)) {
                case RESOLVED -> "ℹ️ This approval was already resolved.";
                case EXPIRED -> "⌛ This approval expired before it was resolved.";
                case UNAVAILABLE -> "⚠️ This approval is no longer available.";
            };
            case INVALID_ID, JOB_FAILED, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED ->
                "⚠️ This approval is no longer available.";
        };

        body.put("text", text);

        callTelegram(connection, "editMessageText", body);
    }

    private void callTelegram(Connection connection, String method, Map<String, Object> body) {
        Map<String, ?> parameters = connection.getParameters();

        Object botToken = parameters.get("botToken");

        if (!(botToken instanceof String botTokenString) || botTokenString.isBlank()) {
            return;
        }

        try {
            restClient.post()
                .uri("https://api.telegram.org/bot" + botTokenString + "/" + method)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientResponseException restClientResponseException) {
            log.warn(
                "Telegram {} call failed with status {}", method, restClientResponseException.getStatusCode());
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn("Telegram {} call failed: {}", method, exceptionClass.getName());
        }
    }

    private static @Nullable String asApprovedBy(@Nullable String userName) {
        return userName == null || userName.isBlank() ? null : "@" + userName;
    }

    private static @Nullable Map<String, Object> createMessageBody(Map<String, ?> callbackQuery) {
        Map<String, ?> message = asMap(callbackQuery.get("message"));

        if (message == null) {
            return null;
        }

        Map<String, ?> chat = asMap(message.get("chat"));

        Object messageId = message.get("message_id");

        if (chat == null || chat.get("id") == null || messageId == null) {
            return null;
        }

        Map<String, Object> body = new HashMap<>();

        body.put("chat_id", chat.get("id"));
        body.put("message_id", messageId);

        return body;
    }

    private static String cutCallbackText(String text) {
        if (text.length() <= MAX_CALLBACK_TEXT_LENGTH) {
            return text;
        }

        String ending = "...";

        int end = MAX_CALLBACK_TEXT_LENGTH - ending.length();

        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }

        return text.substring(0, end) + ending;
    }

    private static Map<Integer, List<Integer>> extractChoices(List<List<Map<String, ?>>> keyboard) {
        Map<Integer, List<Integer>> choices = new LinkedHashMap<>();

        for (List<Map<String, ?>> row : keyboard) {
            for (Map<String, ?> button : row) {
                String label = (String) button.get("text");

                if (!label.startsWith(QuestionButtonPayload.TICK_MARK)) {
                    continue;
                }

                QuestionButtonPayload payload = parsePayload(button);

                if (payload instanceof QuestionButtonPayload.Tick tick) {
                    addChoice(choices, tick.questionIndex(), tick.optionIndex());
                } else if (payload instanceof QuestionButtonPayload.TickSingle tickSingle) {
                    addChoice(choices, tickSingle.questionIndex(), tickSingle.optionIndex());
                }
            }
        }

        return choices;
    }

    private static void addChoice(Map<Integer, List<Integer>> choices, int questionIndex, int optionIndex) {
        List<Integer> optionIndexes = choices.computeIfAbsent(questionIndex, key -> new ArrayList<>());

        optionIndexes.add(optionIndex);
    }

    private static @Nullable List<List<Map<String, ?>>> extractKeyboard(Map<String, ?> callbackQuery) {
        Map<String, ?> message = asMap(callbackQuery.get("message"));

        Map<String, ?> replyMarkup = message == null ? null : asMap(message.get("reply_markup"));

        if (replyMarkup == null || !(replyMarkup.get("inline_keyboard") instanceof List<?> rows)) {
            return null;
        }

        List<List<Map<String, ?>>> keyboard = new ArrayList<>();

        for (Object row : rows) {
            if (!(row instanceof List<?> buttons)) {
                return null;
            }

            List<Map<String, ?>> keyboardRow = new ArrayList<>();

            for (Object buttonObject : buttons) {
                Map<String, ?> button = asMap(buttonObject);

                if (button == null || !(button.get("text") instanceof String) ||
                    button.get("callback_data") != null && !(button.get("callback_data") instanceof String)) {

                    return null;
                }

                keyboardRow.add(button);
            }

            keyboard.add(keyboardRow);
        }

        return keyboard;
    }

    private static Responder toResponder(VerifiedConnection verifiedConnection, Map<String, ?> callbackQuery) {
        return Responder.telegram(
            extractUserId(callbackQuery), extractResponderName(callbackQuery), verifiedConnection.connectionIds());
    }

    private static @Nullable String extractResponderName(Map<String, ?> callbackQuery) {
        Map<String, ?> from = asMap(callbackQuery.get("from"));

        if (from == null) {
            return null;
        }

        if (from.get("username") instanceof String userName && !userName.isBlank()) {
            return "@" + userName;
        }

        if (!(from.get("first_name") instanceof String firstName)) {
            return null;
        }

        String name = firstName.replaceAll("[\\p{Cntrl}\\s]+", " ")
            .replaceAll("^[@ ]+", "")
            .strip();

        return name.isEmpty() ? null : name;
    }

    private static String extractUserId(Map<String, ?> callbackQuery) {
        Map<String, ?> from = asMap(callbackQuery.get("from"));

        Object id = from == null ? null : from.get("id");

        return id instanceof Number || id instanceof String ? String.valueOf(id) : "";
    }

    private static @Nullable String findSendShortId(@Nullable List<List<Map<String, ?>>> keyboard) {
        if (keyboard == null) {
            return null;
        }

        for (List<Map<String, ?>> row : keyboard) {
            for (Map<String, ?> button : row) {
                QuestionButtonPayload payload = parsePayload(button);

                if (payload instanceof QuestionButtonPayload.Send send) {
                    return send.shortId();
                }

                if (payload instanceof QuestionButtonPayload.SendForm sendForm) {
                    return sendForm.shortId();
                }
            }
        }

        return null;
    }

    private static boolean hasButton(List<List<Map<String, ?>>> keyboard, QuestionButtonPayload payload) {
        return keyboard.stream()
            .flatMap(List::stream)
            .anyMatch(button -> payload.equals(parsePayload(button)));
    }

    private static @Nullable QuestionButtonPayload parsePayload(Map<String, ?> button) {
        return QuestionButtonPayload.parse((String) button.get("callback_data"))
            .orElse(null);
    }

    private static Map<String, ?> redrawButton(Map<String, ?> button, QuestionButtonPayload pressedPayload) {
        QuestionButtonPayload payload = parsePayload(button);
        String label = (String) button.get("text");

        boolean ticked = label.startsWith(QuestionButtonPayload.TICK_MARK);
        boolean pressed = pressedPayload.equals(payload);

        boolean otherOfSingleChoice = !pressed && payload instanceof QuestionButtonPayload.TickSingle tickSingle &&
            pressedPayload instanceof QuestionButtonPayload.TickSingle pressedTickSingle &&
            tickSingle.questionIndex() == pressedTickSingle.questionIndex();

        Map<String, Object> redrawnButton = new LinkedHashMap<>(button);

        if (ticked && (pressed || otherOfSingleChoice)) {
            redrawnButton.put("text", label.substring(QuestionButtonPayload.TICK_MARK.length()));
        } else if (pressed) {
            redrawnButton.put("text", QuestionButtonPayload.TICK_MARK + label);
        }

        return redrawnButton;
    }

    private static @Nullable Map<String, ?> parse(String rawBody) {
        try {
            return JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable String extractUserName(Map<String, ?> callbackQuery) {
        Map<String, ?> from = asMap(callbackQuery.get("from"));

        if (from == null) {
            return null;
        }

        Object username = from.get("username") != null ? from.get("username") : from.get("first_name");

        return username instanceof String usernameString ? usernameString : null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    private @Nullable String resolveResumeId(String shortId) {
        if (approvalTokens == null) {
            return null;
        }

        return approvalTokens.parseShortToken(shortId)
            .orElse(null);
    }

    private record SecretToken(@Nullable String value, boolean sentToTrigger) {

        private boolean isMissing() {
            return value == null || value.isBlank();
        }

        private boolean matches(Connection connection) {
            return TelegramRequestVerifier.isSentToInteractivityUrl(connection, value) ||
                sentToTrigger && TelegramRequestVerifier.isSentToTrigger(connection, value);
        }
    }
}
