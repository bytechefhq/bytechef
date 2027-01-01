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

package com.bytechef.component.whatsapp.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.APP_SECRET;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGES;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGING_PRODUCT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECEIVE_USER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECIPIENT_TYPE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TYPE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.WHATS_APP;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.whatsapp.util.WhatsAppConversationUtils;
import com.bytechef.component.whatsapp.util.WhatsAppQuestionChoices;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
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
public class WhatsAppApprovalChannel {

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement(WHATS_APP)
            .title("WhatsApp")
            .description("Sends an approval request message via WhatsApp.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(RECEIVE_USER)
                    .label("Send Message To")
                    .description(
                        "Phone number to send the approval request to. It must start with \"+\" sign. For a person " +
                            "whose phone number WhatsApp hides, use the user ID from a received message.")
                    .required(true),
                string(QUESTION_PERSON_ID)
                    .label("Question Person")
                    .description(
                        "WhatsApp number or user ID that can type the answer to a question. Set for agents that " +
                            "WhatsApp messages start.")
                    .hidden(true)
                    .required(false))
            .object(() -> WhatsAppApprovalChannel::perform);

    private static final int MAX_BUTTONS_DESCRIPTION_LENGTH = 800;
    private static final int MIN_BUTTONS_DESCRIPTION_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 3_000;
    private static final String PLACE = "WHATSAPP";
    private static final String TYPED_ANSWER_HINT = "You can also type your answer here.";

    private static final Logger log = LoggerFactory.getLogger(WhatsAppApprovalChannel.class);

    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        boolean respondentsRestricted = ApprovalMessageUtils.isRestricted(inputParameters);
        boolean placeListed = ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE);

        ApprovalMessageUtils.checkRespondents(
            respondentsRestricted && placeListed, connectionParameters.getString(APP_SECRET), "the App secret");

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        String appSecret = connectionParameters.getString(APP_SECRET);

        String resumeId = inputParameters.getString(RESUME_ID);

        boolean answerable = StringUtils.isNotBlank(appSecret) && (!respondentsRestricted || placeListed);
        String requestKind = inputParameters.getString(REQUEST_KIND);

        boolean question = REQUEST_KIND_QUESTION.equals(requestKind);

        boolean typedAnswer = question && answerable &&
            StringUtils.isNotBlank(inputParameters.getString(QUESTION_PERSON_ID));

        Optional<Map<String, Object>> choices = question && answerable && StringUtils.isNotBlank(formUrl)
            ? WhatsAppQuestionChoices.of(
                inputs, addTypedAnswerHint(buildMessageText(inputParameters, formUrl), typedAnswer),
                inputParameters.getString(SHORT_RESUME_ID))
            : Optional.empty();

        String recipient = inputParameters.getRequiredString(RECEIVE_USER);

        String recipientField = WhatsAppConversationUtils.getRecipientField(recipient);

        Body body;

        if (choices.isPresent()) {
            body = Body.of(
                MESSAGING_PRODUCT, "whatsapp",
                RECIPIENT_TYPE, "individual",
                recipientField, recipient,
                TYPE, "interactive",
                "interactive", choices.get());
        } else if (inputs.isEmpty() && !ApprovalChannelFunction.isAnswerRequest(requestKind) && answerable &&
            StringUtils.isNotBlank(resumeId) && StringUtils.isNotBlank(formUrl)) {

            body = Body.of(
                MESSAGING_PRODUCT, "whatsapp",
                RECIPIENT_TYPE, "individual",
                recipientField, recipient,
                TYPE, "interactive",
                "interactive", Map.of(
                    TYPE, "button",
                    BODY, Map.of(TEXT, buildButtonsText(inputParameters, formUrl, respondentsRestricted)),
                    "action", Map.of(
                        "buttons", List.of(
                            replyButton("a:" + resumeId, "Approve"),
                            replyButton("d:" + resumeId, "Discard")))));
        } else {
            if (!typedAnswer) {
                ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "WhatsApp");
            }

            body = Body.of(
                MESSAGING_PRODUCT, "whatsapp",
                RECIPIENT_TYPE, "individual",
                recipientField, recipient,
                TYPE, "text",
                TEXT, Map.of(BODY, addTypedAnswerHint(buildMessageText(inputParameters, formUrl), typedAnswer)));
        }

        Map<String, ?> response = context
            .http(http -> http.post("/" + connectionParameters.getString(PHONE_NUMBER_ID) + "/messages"))
            .body(body)
            .configuration(responseType(ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        return typedAnswer ? toReceiptOrResponse(response, recipient) : response;
    }

    private static String addTypedAnswerHint(String text, boolean typedAnswer) {
        return typedAnswer ? text + "\n\n" + TYPED_ANSWER_HINT : text;
    }

    private static @Nullable Object toReceiptOrResponse(@Nullable Map<String, ?> response, String recipient) {
        if (response != null && response.get(MESSAGES) instanceof List<?> messages && !messages.isEmpty() &&
            messages.getFirst() instanceof Map<?, ?> message && message.get(ID) instanceof String messageId) {

            return new DeliveryReceipt(WhatsAppConversationUtils.getConversationId(recipient), null, messageId);
        }

        log.warn(
            "WhatsApp did not return the id of a question it accepted, so the question cannot be answered with a " +
                "typed reply");

        return response;
    }

    private static Map<String, Object> replyButton(String id, String title) {
        return Map.of(TYPE, "reply", "reply", Map.of("id", id, "title", title));
    }

    private static String buildButtonsText(
        Parameters inputParameters, String formUrl, boolean respondentsRestricted) {

        if (!respondentsRestricted) {
            return buildSummaryText(inputParameters, formUrl, MAX_BUTTONS_DESCRIPTION_LENGTH);
        }

        String pageLink = "\nAnswer on a page instead: " + formUrl;

        int maxDescriptionLength = Math.max(
            MIN_BUTTONS_DESCRIPTION_LENGTH, MAX_BUTTONS_DESCRIPTION_LENGTH - pageLink.length());

        return buildSummaryText(inputParameters, formUrl, maxDescriptionLength) + pageLink;
    }

    private static String buildSummaryText(Parameters inputParameters, String formUrl, int maxDescriptionLength) {
        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append(ApprovalMessageUtils.shortenTitle(formTitle.trim()))
                .append("\n");
        }

        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        if (formDescription != null && !formDescription.isBlank()) {
            builder.append(
                ApprovalMessageUtils.shortenDescription(formDescription.trim(), maxDescriptionLength, formUrl))
                .append("\n");
        }

        if (builder.isEmpty()) {
            builder.append("You have a new approval request.\n");
        }

        String expiresAt = inputParameters.getString(EXPIRES_AT);

        if (expiresAt != null && !expiresAt.isBlank()) {
            builder.append("Expires: ")
                .append(expiresAt)
                .append("\n");
        }

        return builder.toString();
    }

    private static String buildMessageText(Parameters inputParameters, String formUrl) {
        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        StringBuilder builder = new StringBuilder(
            buildSummaryText(inputParameters, formUrl, MAX_DESCRIPTION_LENGTH));

        if (formUrl == null || formUrl.isBlank()) {
            builder.append("\n")
                .append(ApprovalMessageUtils.unavailableLinkText(inputParameters.getString(REQUEST_KIND)));
        } else if (ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND))) {
            builder.append("\nAnswer: ")
                .append(formUrl);
        } else if (inputs.isEmpty() && !ApprovalMessageUtils.isRestricted(inputParameters)) {
            builder.append("\nApprove: ")
                .append(formUrl)
                .append("?approved=true")
                .append("\nDiscard: ")
                .append(formUrl)
                .append("?approved=false");
        } else {
            builder.append("\nReview and respond: ")
                .append(formUrl);
        }

        return builder.toString();
    }
}
