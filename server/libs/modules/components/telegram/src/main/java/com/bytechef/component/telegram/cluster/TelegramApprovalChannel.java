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

package com.bytechef.component.telegram.cluster;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.ANSWERED_THROUGH_TRIGGER;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT_ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.TELEGRAM;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT;
import static com.bytechef.component.telegram.constant.TelegramConstants.WEBHOOK_SECRET_TOKEN;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalButtonPayload;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.telegram.util.TelegramQuestionKeyboard;
import com.bytechef.component.telegram.util.TelegramQuestionKeyboard.Keyboard;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class TelegramApprovalChannel {

    public static final ModifiableClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement(TELEGRAM)
            .title("Telegram")
            .description("Sends an approval request message to a Telegram chat.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(CHAT_ID)
                    .label("Chat ID")
                    .description(
                        "Unique identifier for the target chat or username of the target channel. Your bot has to " +
                            "be a member of that chat or group.")
                    .required(true),
                string(QUESTION_PERSON_ID)
                    .label("Question Person")
                    .description(
                        "Telegram user who can type the answer to a question. Set for agents that Telegram messages " +
                            "start.")
                    .hidden(true)
                    .required(false),
                bool(ANSWERED_THROUGH_TRIGGER)
                    .label("Answered Through Trigger")
                    .description(
                        "Button presses arrive through the trigger of the bot. Set for agents that Telegram messages " +
                            "start.")
                    .hidden(true)
                    .required(false))
            .object(() -> TelegramApprovalChannel::perform);

    private static final int MAX_DESCRIPTION_LENGTH = 3_000;
    private static final String PLACE = "TELEGRAM";

    private static final Logger log = LoggerFactory.getLogger(TelegramApprovalChannel.class);

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        boolean respondentsRestricted = ApprovalMessageUtils.isRestricted(inputParameters);
        boolean placeListed = ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE);

        boolean answeredThroughTrigger = inputParameters.getBoolean(ANSWERED_THROUGH_TRIGGER, false);

        ApprovalMessageUtils.checkRespondents(
            respondentsRestricted && placeListed && !answeredThroughTrigger,
            connectionParameters.getString(WEBHOOK_SECRET_TOKEN),
            "the Webhook Secret Token");

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        boolean approvalWithoutInputs =
            inputs.isEmpty() && !ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND));

        String text = buildSummaryText(inputParameters, formUrl);

        String chatId = inputParameters.getRequiredString(CHAT_ID);
        String requestKind = inputParameters.getString(REQUEST_KIND);

        boolean typedAnswer = REQUEST_KIND_QUESTION.equals(requestKind) &&
            StringUtils.isNotBlank(inputParameters.getString(QUESTION_PERSON_ID)) &&
            (!respondentsRestricted || placeListed);

        String typedAnswerHint = typedAnswer ? getTypedAnswerHint(chatId) : null;

        Map<String, Object> content = new LinkedHashMap<>();

        content.put(CHAT_ID, chatId);

        if (ApprovalChannelFunction.isAnswerRequest(requestKind)) {
            content.put("link_preview_options", Map.of("is_disabled", true));
        }

        if (formUrl == null || formUrl.isBlank()) {
            if (!typedAnswer) {
                ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Telegram");
            }

            content.put(
                TEXT,
                addTypedAnswerHint(
                    text + "\n" + ApprovalMessageUtils.unavailableLinkText(requestKind), typedAnswerHint));
        } else {
            String webhookSecretToken = connectionParameters.getString(WEBHOOK_SECRET_TOKEN);

            boolean inPlace = (answeredThroughTrigger || StringUtils.isNotBlank(webhookSecretToken)) &&
                (!respondentsRestricted || placeListed);

            String shortId = approvalWithoutInputs && inPlace
                ? getShortResumeId(inputParameters)
                : null;

            List<List<Map<String, String>>> inlineKeyboard;

            Optional<Keyboard> questionKeyboard = Optional.empty();

            if (inPlace && ApprovalChannelFunction.isAnswerRequest(requestKind)) {
                questionKeyboard = TelegramQuestionKeyboard.of(
                    inputs, text, getShortResumeId(inputParameters), formUrl, requestKind, typedAnswerHint);
            }

            if (questionKeyboard.isPresent()) {
                Keyboard keyboard = questionKeyboard.get();

                text = keyboard.text();
                inlineKeyboard = keyboard.rows();
            } else if (shortId != null) {
                inlineKeyboard = List.of(
                    List.of(
                        callbackButton("Approve", ApprovalButtonPayload.encode(shortId, true)),
                        callbackButton("Discard", ApprovalButtonPayload.encode(shortId, false))));

                text = text + "\nApprove or Discard below, or open the form: " + formUrl;
            } else if (approvalWithoutInputs && !respondentsRestricted) {
                inlineKeyboard = List.of(
                    List.of(
                        urlButton("Approve", formUrl + "?approved=true"),
                        urlButton("Discard", formUrl + "?approved=false")));
            } else {
                if (!typedAnswer) {
                    ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Telegram");
                }

                text = addTypedAnswerHint(text, typedAnswerHint);

                String linkLabel = ApprovalMessageUtils.formLinkLabel(requestKind);

                inlineKeyboard = List.of(List.of(urlButton(linkLabel, formUrl)));
            }

            content.put(TEXT, text);
            content.put("reply_markup", Map.of("inline_keyboard", inlineKeyboard));
        }

        Http.Body body = Http.Body.of(content);

        Map<String, ?> response = context
            .http(http -> http.post("/sendMessage"))
            .body(body)
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        return typedAnswer ? toReceiptOrResponse(response) : response;
    }

    private static String addTypedAnswerHint(String text, @Nullable String typedAnswerHint) {
        return typedAnswerHint == null ? text : text + "\n\n" + typedAnswerHint;
    }

    private static @Nullable String getShortResumeId(Parameters inputParameters) {
        String shortResumeId = inputParameters.getString(SHORT_RESUME_ID);

        return shortResumeId == null || shortResumeId.isBlank() ? null : shortResumeId;
    }

    private static String getTypedAnswerHint(String chatId) {
        return chatId.startsWith("-") || chatId.startsWith("@")
            ? "You can also type your answer: reply to this message." : "You can also type your answer here.";
    }

    private static Object toReceiptOrResponse(Map<String, ?> response) {
        if (response.get("result") instanceof Map<?, ?> message && message.get(CHAT) instanceof Map<?, ?> chat &&
            message.get("message_id") instanceof Number messageId && chat.get(ID) instanceof Number chatId) {

            return new DeliveryReceipt(String.valueOf(chatId), null, String.valueOf(messageId));
        }

        log.warn(
            "Telegram did not return the chat and the id of a question it accepted, so the question cannot be " +
                "answered with a typed reply");

        return response;
    }

    private static Map<String, String> urlButton(String label, String url) {
        return Map.of(TEXT, label, "url", url);
    }

    private static Map<String, String> callbackButton(String label, String callbackData) {
        return Map.of(TEXT, label, "callback_data", callbackData);
    }

    private static String buildSummaryText(Parameters inputParameters, String formUrl) {
        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append(ApprovalMessageUtils.shortenTitle(formTitle.trim()));
        }

        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        if (formDescription != null && !formDescription.isBlank()) {
            if (!builder.isEmpty()) {
                builder.append("\n");
            }

            builder.append(
                ApprovalMessageUtils.shortenDescription(formDescription.trim(), MAX_DESCRIPTION_LENGTH, formUrl));
        }

        if (builder.isEmpty()) {
            builder.append("You have a new approval request.");
        }

        String expiresAt = inputParameters.getString(EXPIRES_AT);

        if (expiresAt != null && !expiresAt.isBlank()) {
            builder.append("\nExpires: ")
                .append(expiresAt);
        }

        return builder.toString();
    }
}
