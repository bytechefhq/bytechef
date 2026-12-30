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
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class DiscordInteractivityHandler {

    private static final HexFormat HEX_FORMAT = HexFormat.of();
    private static final byte[] ED25519_DER_PREFIX = HEX_FORMAT.parseHex("302a300506032b6570032100");

    private static final int EPHEMERAL_FLAG = 64;
    private static final int LABEL_COMPONENT_TYPE = 18;
    private static final int MAX_CONTENT_LENGTH = 2_000;
    private static final int MAX_LABEL_LENGTH = 45;
    private static final int MAX_REASON_LENGTH = 500;
    private static final int MAX_TEXT_FIELDS = 5;
    private static final int MAX_TEXT_LENGTH = 4_000;
    private static final int MESSAGE_COMPONENT_INTERACTION = 3;
    private static final int MODAL_SUBMIT_INTERACTION = 5;
    private static final int PARAGRAPH_STYLE = 2;
    private static final int SELECT_COMPONENT_TYPE = 3;
    private static final int TEXT_INPUT_COMPONENT_TYPE = 4;

    private static final Logger log = LoggerFactory.getLogger(DiscordInteractivityHandler.class);

    private static final Pattern MARKDOWN_PATTERN = Pattern.compile("[\\\\*_~`|>#<\\[\\]()]");
    private static final Pattern MENU_PATTERN = Pattern.compile("m(\\d{1,9})");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d{1,9}");
    private static final Pattern TEXT_INPUT_PATTERN = Pattern.compile("t(\\d{1,9})");

    private static final String COMPONENTS = "components";
    private static final String CUSTOM_ID = "custom_id";
    private static final String DEFAULT = "default";
    private static final String ELLIPSIS = "...";
    private static final String NO_CHOICE_TEXT = "Choose an option first.";
    private static final String NOT_A_DECISION_TEXT =
        "This request cannot be approved or discarded here. Open it on the page instead.";
    private static final String NOT_ANSWERABLE_HERE_TEXT =
        "This cannot be answered here. Use the \"Answer on a page\" link.";
    private static final String OLD_MESSAGE_TEXT =
        "This message is too old to answer here. Use the \"Answer on a page\" link.";
    private static final String POP_UP_TITLE = "Your answer";
    private static final String QUESTION_CLOSED_TEXT = "This question was already answered or has expired.";
    private static final String QUESTION_NOT_READY_TEXT =
        "The run cannot take this answer yet. Try again in a moment, or answer on the page.";
    private static final String QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT =
        "This request is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";
    private static final String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open under Approval Tasks in ByteChef.";
    private static final String RUN_ENDED_TEXT = "The run ended, so this question can no longer be answered.";
    private static final String TYPE = "type";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "This approval is still open, but the run is waiting for another step first. "
            + "Try again once that step is done.";

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final JobResumeFacade jobResumeFacade;
    private final @Nullable ApprovalTokens approvalTokens;
    private final AtomicBoolean invalidPublicKeyWarned = new AtomicBoolean();
    private final @Nullable String publicKeyHex;

    @SuppressFBWarnings("EI")
    public DiscordInteractivityHandler(
        ApprovalResolutionLookup approvalResolutionLookup, JobResumeFacade jobResumeFacade,
        @Nullable ApprovalTokens approvalTokens, @Nullable String publicKeyHex) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.jobResumeFacade = jobResumeFacade;
        this.approvalTokens = approvalTokens;
        this.publicKeyHex = publicKeyHex;
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    public record Response(int statusCode, @Nullable Map<String, Object> body) {
    }

    public Response handle(String rawBody, @Nullable String signature, @Nullable String timestamp) {
        if (signature == null || timestamp == null || !verifySignature(signature, timestamp, rawBody)) {
            return new Response(401, null);
        }

        Map<String, ?> payload = parse(rawBody);

        if (payload == null) {
            return new Response(400, null);
        }

        return handleVerified(payload, null);
    }

    public Response handleVerified(Map<String, ?> payload, @Nullable String requiredTenantId) {
        Number type = payload.get("type") instanceof Number typeNumber ? typeNumber : null;

        if (type == null) {
            return new Response(400, null);
        }

        if (type.intValue() == 1) {
            return new Response(200, Map.of("type", 1));
        }

        int interactionType = type.intValue();

        if (interactionType != MESSAGE_COMPONENT_INTERACTION && interactionType != MODAL_SUBMIT_INTERACTION) {
            return new Response(200, Map.of("type", 6));
        }

        Map<String, ?> data = asMap(payload.get("data"));

        String customId = data != null && data.get(CUSTOM_ID) instanceof String customIdString ? customIdString : null;

        Optional<QuestionButtonPayload> questionButtonPayloadOptional = QuestionButtonPayload.parse(customId);

        if (interactionType == MODAL_SUBMIT_INTERACTION) {
            if (questionButtonPayloadOptional.isPresent() &&
                questionButtonPayloadOptional.get() instanceof QuestionButtonPayload.AnswerForm answerForm) {

                return handlePopUpAnswer(payload, data, answerForm, requiredTenantId);
            }

            return new Response(200, Map.of("type", 6));
        }

        if (customId != null) {
            Matcher menuMatcher = MENU_PATTERN.matcher(customId);

            if (menuMatcher.matches()) {
                return keepMenuChoice(payload, data, customId, requiredTenantId);
            }
        }

        if (questionButtonPayloadOptional.isPresent()) {
            return handleQuestionPress(payload, questionButtonPayloadOptional.get(), requiredTenantId);
        }

        ApprovalButtonPayload approvalButtonPayload = ApprovalButtonPayload.parse(customId)
            .orElse(null);

        if (approvalButtonPayload == null) {
            return new Response(200, updateMessage("This approval request is malformed."));
        }

        boolean approved = approvalButtonPayload.approved();

        String resumeId = resolveResumeId(approvalButtonPayload.shortId());

        if (resumeId == null) {
            return new Response(200, updateMessage("⚠️ This approval is no longer available (open the form link)."));
        }

        String tenantId = resolveTenantId(resumeId);

        if (tenantId == null) {
            return new Response(200, updateMessage("⚠️ This approval is no longer available."));
        }

        if (isOfAnotherTenant(tenantId, requiredTenantId)) {
            return new Response(200, ephemeralReply(NOT_A_DECISION_TEXT));
        }

        String userName = extractUserName(payload);

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(
                tenantId,
                () -> jobResumeFacade.resumeJob(resumeId, Map.of("approved", approved), toResponder(payload)));
        } catch (ApprovalInputException approvalInputException) {
            return new Response(200, ephemeralReply(NOT_A_DECISION_TEXT));
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            return new Response(200, ephemeralReply(WAITING_FOR_ANOTHER_STEP_TEXT));
        }

        if (outcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            return new Response(200, ephemeralReply(JobResumeFacade.NOT_YET_SUSPENDED_TEXT));
        }

        if (outcome == JobResumeOutcome.REVIEWER_REQUIRED) {
            return new Response(200, ephemeralReply(REVIEWER_REQUIRED_TEXT));
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            return new Response(200, ephemeralReply(JobResumeFacade.NOT_ALLOWED_TEXT));
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isAwaitingAnswer(resumeId)) {
            return new Response(200, ephemeralReply(NOT_A_DECISION_TEXT));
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

        return new Response(200, updateMessage(text));
    }

    private Response handleQuestionPress(
        Map<String, ?> payload, QuestionButtonPayload questionButtonPayload, @Nullable String requiredTenantId) {

        String shortId = switch (questionButtonPayload) {
            case QuestionButtonPayload.Pick pick -> pick.shortId();
            case QuestionButtonPayload.Send send -> send.shortId();
            case QuestionButtonPayload.SendForm sendForm -> sendForm.shortId();
            case QuestionButtonPayload.Write write -> write.shortId();
            default -> null;
        };

        if (shortId == null) {
            return questionNote(NOT_ANSWERABLE_HERE_TEXT);
        }

        String resumeId = resolveResumeId(shortId);

        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (resumeId == null || tenantId == null) {
            return closeQuestion(QUESTION_CLOSED_TEXT);
        }

        if (isOfAnotherTenant(tenantId, requiredTenantId)) {
            return questionNote(NOT_ANSWERABLE_HERE_TEXT);
        }

        Responder responder = toResponder(payload);

        if (questionButtonPayload instanceof QuestionButtonPayload.Write) {
            return openPopUp(tenantId, resumeId, shortId, responder);
        }

        if (questionButtonPayload instanceof QuestionButtonPayload.Pick pick) {
            Map<Integer, List<Integer>> choice = Map.of(pick.questionIndex(), List.of(pick.optionIndex()));

            return answerQuestion(
                tenantId, resumeId, responder.displayName(), true, List.of(),
                () -> jobResumeFacade.resumeJobWithChoices(resumeId, choice, responder));
        }

        List<?> rows = getMessageRows(payload);

        if (rows == null) {
            return questionNote(OLD_MESSAGE_TEXT);
        }

        Map<Integer, List<Integer>> choices = readMenuChoices(rows);

        if (choices.isEmpty() && questionButtonPayload instanceof QuestionButtonPayload.Send) {
            return questionNote(NO_CHOICE_TEXT);
        }

        return answerQuestion(
            tenantId, resumeId, responder.displayName(), true, List.of(),
            () -> jobResumeFacade.resumeJobWithChoices(resumeId, choices, responder));
    }

    private Response handlePopUpAnswer(
        Map<String, ?> payload, @Nullable Map<String, ?> data, QuestionButtonPayload.AnswerForm answerForm,
        @Nullable String requiredTenantId) {

        boolean messagePresent = asMap(payload.get("message")) != null;

        String resumeId = resolveResumeId(answerForm.shortId());

        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (resumeId == null || tenantId == null) {
            return messagePresent ? closeQuestion(QUESTION_CLOSED_TEXT) : questionNote(QUESTION_CLOSED_TEXT);
        }

        if (isOfAnotherTenant(tenantId, requiredTenantId)) {
            return questionNote(NOT_ANSWERABLE_HERE_TEXT);
        }

        List<?> rows = getMessageRows(payload);

        Map<Integer, List<Integer>> choices = rows == null ? Map.of() : readMenuChoices(rows);

        Map<Integer, String> texts = new LinkedHashMap<>();

        if (data != null) {
            readTexts(data.get(COMPONENTS), texts);
        }

        if (choices.isEmpty() && texts.isEmpty() && (rows == null || !hasSendForm(rows))) {
            return questionNote(NO_CHOICE_TEXT);
        }

        Responder responder = toResponder(payload);

        return answerQuestion(
            tenantId, resumeId, responder.displayName(), messagePresent, texts.values(),
            () -> jobResumeFacade.resumeJobWithAnswers(resumeId, choices, texts, responder));
    }

    private Response answerQuestion(
        String tenantId, String resumeId, @Nullable String responderName, boolean messagePresent,
        Collection<String> texts, Callable<JobResumeOutcome> resume) {

        JobResumeOutcome outcome;

        try {
            outcome = resumeInTenant(tenantId, resume);
        } catch (ApprovalInputException approvalInputException) {
            return refusedAnswerNote(escapeMarkdown(String.join("; ", approvalInputException.getErrors())), texts);
        }

        if (outcome == JobResumeOutcome.NOT_ALLOWED) {
            return questionNote(JobResumeFacade.NOT_ALLOWED_TEXT);
        }

        if (outcome == JobResumeOutcome.INVALID_ID && approvalResolutionLookup.isQueued(resumeId)) {
            return refusedAnswerNote(QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT, texts);
        }

        String closedText = switch (outcome) {
            case OK -> responderName == null ? "Answered." : "Answered by " + escapeMarkdown(responderName) + ".";
            case GONE -> QUESTION_CLOSED_TEXT;
            case JOB_FAILED -> RUN_ENDED_TEXT;
            case INVALID_ID, NOT_ALLOWED, NOT_YET_SUSPENDED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED -> null;
        };

        if (closedText == null) {
            return refusedAnswerNote(QUESTION_NOT_READY_TEXT, texts);
        }

        return messagePresent ? closeQuestion(closedText) : questionNote(closedText);
    }

    private Response openPopUp(String tenantId, String resumeId, String shortId, Responder responder) {
        QuestionTextFields questionTextFields = TenantContext.callWithTenantId(
            tenantId, () -> jobResumeFacade.fetchQuestionTextFields(resumeId, responder));

        if (questionTextFields.outcome() == JobResumeOutcome.NOT_ALLOWED) {
            return questionNote(JobResumeFacade.NOT_ALLOWED_TEXT);
        }

        if (questionTextFields.outcome() == JobResumeOutcome.GONE) {
            return closeQuestion(QUESTION_CLOSED_TEXT);
        }

        if (questionTextFields.outcome() == JobResumeOutcome.JOB_FAILED) {
            return closeQuestion(RUN_ENDED_TEXT);
        }

        if (questionTextFields.outcome() == JobResumeOutcome.INVALID_ID
            && approvalResolutionLookup.isQueued(resumeId)) {
            return questionNote(QUESTION_WAITING_FOR_ANOTHER_STEP_TEXT);
        }

        List<QuestionTextField> textFields = questionTextFields.textFields();

        if (textFields.isEmpty()) {
            return questionNote(QUESTION_NOT_READY_TEXT);
        }

        List<Map<String, Object>> components = new ArrayList<>();

        for (QuestionTextField questionTextField : textFields) {
            if (components.size() == MAX_TEXT_FIELDS) {
                break;
            }

            Map<String, Object> textInput = Map.of(
                TYPE, TEXT_INPUT_COMPONENT_TYPE, CUSTOM_ID, "t" + questionTextField.index(), "style", PARAGRAPH_STYLE,
                "required", false, "max_length", MAX_TEXT_LENGTH);

            components.add(
                Map.of(
                    TYPE, LABEL_COMPONENT_TYPE, "label", cut(questionTextField.label(), MAX_LABEL_LENGTH), "component",
                    textInput));
        }

        return new Response(
            200,
            Map.of(
                TYPE, 9, "data",
                Map.of(
                    CUSTOM_ID, QuestionButtonPayload.answerForm(shortId), "title", POP_UP_TITLE, COMPONENTS,
                    components)));
    }

    private Response keepMenuChoice(
        Map<String, ?> payload, @Nullable Map<String, ?> data, String customId,
        @Nullable String requiredTenantId) {

        List<?> rows = getMessageRows(payload);

        if (rows == null || data == null || !(data.get("values") instanceof List<?> values)) {
            return questionNote(OLD_MESSAGE_TEXT);
        }

        try {
            String refusal = findMenuRefusal(payload, rows, requiredTenantId);

            if (refusal != null) {
                return questionNote(refusal);
            }
        } catch (RuntimeException runtimeException) {
            log.warn("Could not check who may answer through Discord: {}", getFailureName(runtimeException));

            return questionNote(QUESTION_NOT_READY_TEXT);
        }

        List<Object> redrawnRows = new ArrayList<>();

        for (Object row : rows) {
            redrawnRows.add(redrawRow(row, customId, values));
        }

        return new Response(200, Map.of(TYPE, 7, "data", Map.of(COMPONENTS, redrawnRows)));
    }

    private static String getFailureName(RuntimeException runtimeException) {
        Throwable cause = runtimeException.getCause();

        Class<? extends Throwable> failureClass = cause == null ? runtimeException.getClass() : cause.getClass();

        return failureClass.getName();
    }

    private @Nullable String findMenuRefusal(
        Map<String, ?> payload, List<?> rows, @Nullable String requiredTenantId) {

        String shortId = findSendShortId(rows);

        String resumeId = shortId == null ? null : resolveResumeId(shortId);

        String tenantId = resumeId == null ? null : resolveTenantId(resumeId);

        if (resumeId == null || tenantId == null) {
            return null;
        }

        if (isOfAnotherTenant(tenantId, requiredTenantId)) {
            return NOT_ANSWERABLE_HERE_TEXT;
        }

        Responder responder = toResponder(payload);

        JobResumeOutcome outcome = TenantContext.callWithTenantId(
            tenantId, () -> jobResumeFacade.checkResponder(resumeId, responder));

        return outcome == JobResumeOutcome.NOT_ALLOWED ? JobResumeFacade.NOT_ALLOWED_TEXT : null;
    }

    private static Object redrawRow(Object row, String customId, List<?> values) {
        Map<String, ?> rowMap = asMap(row);

        if (rowMap == null || !(rowMap.get(COMPONENTS) instanceof List<?> components)) {
            return row;
        }

        List<Object> redrawnComponents = new ArrayList<>();

        for (Object component : components) {
            Map<String, ?> componentMap = asMap(component);

            if (componentMap == null || !isType(componentMap, SELECT_COMPONENT_TYPE) ||
                !customId.equals(componentMap.get(CUSTOM_ID)) ||
                !(componentMap.get("options") instanceof List<?> options)) {

                redrawnComponents.add(component);

                continue;
            }

            Map<String, Object> redrawnComponent = new LinkedHashMap<>(componentMap);

            redrawnComponent.put("options", redrawOptions(options, values));

            redrawnComponents.add(redrawnComponent);
        }

        Map<String, Object> redrawnRow = new LinkedHashMap<>(rowMap);

        redrawnRow.put(COMPONENTS, redrawnComponents);

        return redrawnRow;
    }

    private static List<Object> redrawOptions(List<?> options, List<?> values) {
        List<Object> redrawnOptions = new ArrayList<>();

        for (Object option : options) {
            Map<String, ?> optionMap = asMap(option);

            if (optionMap == null) {
                redrawnOptions.add(option);

                continue;
            }

            Map<String, Object> redrawnOption = new LinkedHashMap<>(optionMap);

            redrawnOption.remove(DEFAULT);

            if (values.contains(optionMap.get("value"))) {
                redrawnOption.put(DEFAULT, true);
            }

            redrawnOptions.add(redrawnOption);
        }

        return redrawnOptions;
    }

    private static Map<Integer, List<Integer>> readMenuChoices(List<?> rows) {
        Map<Integer, List<Integer>> choices = new LinkedHashMap<>();

        for (Map<String, ?> component : getRowComponents(rows)) {
            if (!isType(component, SELECT_COMPONENT_TYPE) ||
                !(component.get(CUSTOM_ID) instanceof String customId) ||
                !(component.get("options") instanceof List<?> options)) {

                continue;
            }

            Matcher menuMatcher = MENU_PATTERN.matcher(customId);

            if (!menuMatcher.matches()) {
                continue;
            }

            List<Integer> optionIndexes = new ArrayList<>();

            for (Object option : options) {
                Map<String, ?> optionMap = asMap(option);

                if (optionMap == null || !Boolean.TRUE.equals(optionMap.get(DEFAULT)) ||
                    !(optionMap.get("value") instanceof String value)) {

                    continue;
                }

                Matcher numberMatcher = NUMBER_PATTERN.matcher(value);

                if (numberMatcher.matches()) {
                    optionIndexes.add(Integer.parseInt(value));
                }
            }

            if (!optionIndexes.isEmpty()) {
                choices.put(Integer.parseInt(menuMatcher.group(1)), optionIndexes);
            }
        }

        return choices;
    }

    private static void readTexts(@Nullable Object components, Map<Integer, String> texts) {
        if (!(components instanceof List<?> componentList)) {
            return;
        }

        for (Object component : componentList) {
            Map<String, ?> componentMap = asMap(component);

            if (componentMap == null) {
                continue;
            }

            if (componentMap.get("component") instanceof Map<?, ?> child) {
                readTexts(List.of(child), texts);
            }

            readTexts(componentMap.get(COMPONENTS), texts);

            if (!isType(componentMap, TEXT_INPUT_COMPONENT_TYPE) ||
                !(componentMap.get(CUSTOM_ID) instanceof String customId) ||
                !(componentMap.get("value") instanceof String text) || text.isBlank()) {

                continue;
            }

            Matcher textInputMatcher = TEXT_INPUT_PATTERN.matcher(customId);

            if (textInputMatcher.matches()) {
                texts.put(Integer.parseInt(textInputMatcher.group(1)), text);
            }
        }
    }

    private static @Nullable String findSendShortId(List<?> rows) {
        for (Map<String, ?> component : getRowComponents(rows)) {
            if (!(component.get(CUSTOM_ID) instanceof String customId)) {
                continue;
            }

            QuestionButtonPayload questionButtonPayload = QuestionButtonPayload.parse(customId)
                .orElse(null);

            if (questionButtonPayload instanceof QuestionButtonPayload.Send send) {
                return send.shortId();
            }

            if (questionButtonPayload instanceof QuestionButtonPayload.SendForm sendForm) {
                return sendForm.shortId();
            }
        }

        return null;
    }

    private static boolean hasSendForm(List<?> rows) {
        for (Map<String, ?> component : getRowComponents(rows)) {
            if (component.get(CUSTOM_ID) instanceof String customId &&
                QuestionButtonPayload.parse(customId)
                    .orElse(null) instanceof QuestionButtonPayload.SendForm) {

                return true;
            }
        }

        return false;
    }

    private static List<Map<String, ?>> getRowComponents(List<?> rows) {
        List<Map<String, ?>> rowComponents = new ArrayList<>();

        for (Object row : rows) {
            Map<String, ?> rowMap = asMap(row);

            if (rowMap == null || !(rowMap.get(COMPONENTS) instanceof List<?> components)) {
                continue;
            }

            for (Object component : components) {
                Map<String, ?> componentMap = asMap(component);

                if (componentMap != null) {
                    rowComponents.add(componentMap);
                }
            }
        }

        return rowComponents;
    }

    private static @Nullable List<?> getMessageRows(Map<String, ?> payload) {
        Map<String, ?> message = asMap(payload.get("message"));

        return message != null && message.get(COMPONENTS) instanceof List<?> rows ? rows : null;
    }

    private static boolean isType(Map<String, ?> component, int type) {
        return component.get(TYPE) instanceof Number typeNumber && typeNumber.intValue() == type;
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

    private static Response closeQuestion(String text) {
        return new Response(
            200,
            Map.of(
                TYPE, 7, "data",
                Map.of("content", text, COMPONENTS, List.of(), "allowed_mentions", Map.of("parse", List.of()))));
    }

    private static Response questionNote(String text) {
        return new Response(
            200,
            Map.of(
                TYPE, 4, "data",
                Map.of(
                    "content", text, "flags", EPHEMERAL_FLAG, "allowed_mentions", Map.of("parse", List.of()))));
    }

    private static Response refusedAnswerNote(String reason, Collection<String> texts) {
        if (texts.isEmpty()) {
            return questionNote(cutContent(reason, MAX_CONTENT_LENGTH));
        }

        String typedText = escapeMarkdown(String.join("\n\n", texts));

        return questionNote(
            cutContent(
                cutContent(reason, MAX_REASON_LENGTH) + "\n\nYour text:\n" + typedText, MAX_CONTENT_LENGTH));
    }

    static String escapeMarkdown(String text) {
        Matcher matcher = MARKDOWN_PATTERN.matcher(text);

        return matcher.replaceAll(matchResult -> Matcher.quoteReplacement("\\" + matchResult.group()));
    }

    private static String cutContent(String text, int maxLength) {
        String cutText = cut(text, maxLength);

        if (cutText.equals(text)) {
            return text;
        }

        int end = cutText.length() - ELLIPSIS.length();

        while (end > 0 && cutText.charAt(end - 1) == '\\') {
            end--;
        }

        return cutText.substring(0, end) + ELLIPSIS;
    }

    private static String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int end = maxLength - ELLIPSIS.length();

        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }

        return text.substring(0, end) + ELLIPSIS;
    }

    private boolean verifySignature(String signatureHex, String timestamp, String body) {
        PublicKey publicKey = resolvePublicKey();

        if (publicKey == null) {
            return false;
        }

        try {
            Signature signature = Signature.getInstance("Ed25519");

            signature.initVerify(publicKey);
            signature.update((timestamp + body).getBytes(StandardCharsets.UTF_8));

            HexFormat hexFormat = HexFormat.of();

            return signature.verify(hexFormat.parseHex(signatureHex.trim()));
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug("Discord signature verification failed: {}", exception.getMessage());
            }

            return false;
        }
    }

    private @Nullable PublicKey resolvePublicKey() {
        if (publicKeyHex == null || publicKeyHex.isBlank()) {
            warnInvalidPublicKeyOnce("Rejecting Discord interactions: no Discord application public key is configured");

            return null;
        }

        try {
            HexFormat hexFormat = HexFormat.of();

            byte[] publicKeyBytes = hexFormat.parseHex(publicKeyHex.trim());

            byte[] der = new byte[ED25519_DER_PREFIX.length + publicKeyBytes.length];

            System.arraycopy(ED25519_DER_PREFIX, 0, der, 0, ED25519_DER_PREFIX.length);
            System.arraycopy(publicKeyBytes, 0, der, ED25519_DER_PREFIX.length, publicKeyBytes.length);

            KeyFactory keyFactory = KeyFactory.getInstance("Ed25519");

            return keyFactory.generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            warnInvalidPublicKeyOnce(
                "Rejecting Discord interactions: the configured Discord application public key is not a valid " +
                    "hex-encoded Ed25519 key (" + exceptionClass.getSimpleName() + ")");

            return null;
        }
    }

    private void warnInvalidPublicKeyOnce(String message) {
        if (invalidPublicKeyWarned.compareAndSet(false, true)) {
            log.warn(message);
        }
    }

    private static boolean isOfAnotherTenant(String tenantId, @Nullable String requiredTenantId) {
        return requiredTenantId != null && !requiredTenantId.equals(tenantId);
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

    private static Map<String, Object> ephemeralReply(String content) {
        return Map.of("type", 4, "data", Map.of("content", content, "flags", EPHEMERAL_FLAG));
    }

    private static Map<String, Object> updateMessage(String content) {
        return Map.of("type", 7, "data", Map.of("content", content, "components", List.of()));
    }

    private static @Nullable String asApprovedBy(@Nullable String userName) {
        return userName == null || userName.isBlank() ? null : "@" + userName;
    }

    private static @Nullable Map<String, ?> parse(String rawBody) {
        try {
            return JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return null;
        }
    }

    private static @Nullable Map<String, ?> extractUser(Map<String, ?> payload) {
        Map<String, ?> member = asMap(payload.get("member"));

        return member != null ? asMap(member.get("user")) : asMap(payload.get("user"));
    }

    private static @Nullable String extractUserName(Map<String, ?> payload) {
        Map<String, ?> user = extractUser(payload);

        return user == null ? null : (String) user.get("username");
    }

    private static Responder toResponder(Map<String, ?> payload) {
        Map<String, ?> user = extractUser(payload);

        String userId = user != null && user.get("id") instanceof String id ? id : "";

        return Responder.discord(userId, asApprovedBy(extractUserName(payload)));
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
}
