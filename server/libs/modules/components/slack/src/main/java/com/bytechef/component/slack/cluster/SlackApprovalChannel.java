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

package com.bytechef.component.slack.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_THREAD_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_FORM;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;
import static com.bytechef.component.slack.constant.SlackConstants.CHANNEL;
import static com.bytechef.component.slack.constant.SlackConstants.SIGNING_SECRET;
import static com.bytechef.component.slack.constant.SlackConstants.TEXT;
import static com.bytechef.component.slack.constant.SlackConstants.TYPE;
import static com.bytechef.component.slack.util.SlackSendMessageUtils.sendMessage;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.slack.util.SlackQuestionBlocks;
import com.bytechef.component.slack.util.SlackUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class SlackApprovalChannel {

    private static final String RESPONDENT_SEARCH = "respondentSearch";

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement("slack")
            .title("Slack")
            .description("Sends an approval request message via Slack.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(CHANNEL)
                    .label("Channel")
                    .description("Channel, private group, or IM channel to send the approval request to.")
                    .options((OptionsFunction<String>) SlackUtils::getChannelIdOptions)
                    .required(true),
                string(RESPONDENT_SEARCH)
                    .label("Respondent Search")
                    .description("Searches Slack users for Who Can Answer in the editor. Leave it empty.")
                    .options((OptionsFunction<String>) SlackUtils::getPersonIdOptions)
                    .hidden(true)
                    .required(false),
                string(QUESTION_THREAD_ID)
                    .label("Question Thread")
                    .description("Slack thread that a question is asked in. Set for agents that Slack messages start.")
                    .hidden(true)
                    .required(false),
                string(QUESTION_PERSON_ID)
                    .label("Question Person")
                    .description(
                        "Slack user who can type the answer to a question. Set for agents that Slack messages start.")
                    .hidden(true)
                    .required(false))
            .object(() -> SlackApprovalChannel::perform);

    private static final Pattern BROKEN_ENTITY = Pattern.compile("&(?!(amp|lt|gt);)");
    private static final String DIRECT_MESSAGE_PREFIX = "D";
    private static final int MAX_DESCRIPTION_LENGTH = 2_500;
    private static final int MAX_ENTITY_LENGTH = 5;
    private static final String MESSAGE_ID = "ts";
    private static final String PLACE = "SLACK";
    private static final String SHORTENED_MARKER = "...\n\nThis request is shortened.";

    private static final Logger log = LoggerFactory.getLogger(SlackApprovalChannel.class);

    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        boolean respondentsRestricted = ApprovalMessageUtils.isRestricted(inputParameters);
        boolean placeListed = ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE);

        ApprovalMessageUtils.checkRespondents(
            respondentsRestricted && placeListed, connectionParameters.getString(SIGNING_SECRET),
            "the Signing Secret");

        String channel = inputParameters.getRequiredString(CHANNEL);

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        String signingSecret = connectionParameters.getString(SIGNING_SECRET);

        boolean inPlace = signingSecret != null && !signingSecret.isBlank() &&
            (!respondentsRestricted || placeListed);

        String text = buildSummaryText(inputParameters, formUrl);

        String resumeId = formUrl.substring(formUrl.lastIndexOf('/') + 1);

        String requestKind = inputParameters.getString(REQUEST_KIND);
        String formLinkLabel = ApprovalMessageUtils.formLinkLabel(requestKind);

        boolean form = REQUEST_KIND_FORM.equals(requestKind);
        boolean question = REQUEST_KIND_QUESTION.equals(requestKind);

        String threadId = question ? StringUtils.trimToNull(inputParameters.getString(QUESTION_THREAD_ID)) : null;
        boolean typedAnswer = question && StringUtils.isNotBlank(inputParameters.getString(QUESTION_PERSON_ID));

        boolean answerInPlace = ApprovalChannelFunction.isAnswerRequest(requestKind) &&
            (!form || SlackQuestionBlocks.supportsAll(inputs));

        if (answerInPlace && inPlace) {
            List<Map<String, Object>> questionBlocks = SlackQuestionBlocks.of(
                inputs, text, resumeId, formUrl,
                form ? SlackQuestionBlocks.FORM_SUBMIT_ACTION_ID : SlackQuestionBlocks.SUBMIT_ACTION_ID,
                typedAnswer ? getTypedAnswerHint(channel) : null);

            if (!questionBlocks.isEmpty()) {
                Object response = sendMessage(channel, text, null, questionBlocks, threadId, context);

                return typedAnswer ? toReceiptOrResponse(response, threadId) : response;
            }
        }

        boolean approvalInPlace =
            inPlace && inputs.isEmpty() && !ApprovalChannelFunction.isAnswerRequest(requestKind);

        if (!approvalInPlace) {
            ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Slack");
        }

        List<Map<String, Object>> elements;

        if (ApprovalChannelFunction.isAnswerRequest(requestKind)) {
            elements = List.of(
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, formLinkLabel),
                    "style", "primary", "url", formUrl));
        } else if (approvalInPlace) {
            elements = List.of(
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, "Approve"),
                    "style", "primary", "action_id", "approval_approve", "value", resumeId),
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, "Discard"),
                    "style", "danger", "action_id", "approval_discard", "value", resumeId));
        } else if (inputs.isEmpty() && !respondentsRestricted) {
            elements = List.of(
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, "Approve"),
                    "style", "primary", "url", formUrl + "?approved=true"),
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, "Discard"),
                    "style", "danger", "url", formUrl + "?approved=false"));
        } else {
            elements = List.of(
                Map.of(
                    TYPE, "button", TEXT, Map.of(TYPE, "plain_text", TEXT, formLinkLabel),
                    "style", "primary", "url", formUrl));
        }

        List<Map<String, Object>> blocks = new ArrayList<>();

        blocks.add(
            Map.of(
                TYPE, "section", TEXT,
                Map.of(TYPE, "mrkdwn", TEXT, text)));
        blocks.add(
            Map.of(
                TYPE, "actions", "block_id", "actions", "elements", elements));

        if (respondentsRestricted && approvalInPlace) {
            blocks.add(SlackQuestionBlocks.pageLink(formUrl));
        }

        return sendMessage(channel, text, null, blocks, threadId, context);
    }

    private static String buildSummaryText(Parameters inputParameters, String formUrl) {
        String formTitle = inputParameters.getString(FORM_TITLE);
        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        StringBuilder builder = new StringBuilder();

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append("*")
                .append(ApprovalMessageUtils.shortenTitle(escapeMrkdwn(formTitle)))
                .append("*");
        }

        if (formDescription != null && !formDescription.isBlank()) {
            if (!builder.isEmpty()) {
                builder.append("\n");
            }

            builder.append(shortenEscapedDescription(escapeMrkdwn(formDescription), formUrl));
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

    private static String shortenEscapedDescription(String escapedDescription, String formUrl) {
        String shortened = escapedDescription;

        for (int reduction = 0; reduction <= MAX_ENTITY_LENGTH; reduction++) {
            shortened = ApprovalMessageUtils.shortenDescription(
                escapedDescription, MAX_DESCRIPTION_LENGTH - reduction, formUrl);

            int markerIndex = shortened.lastIndexOf(SHORTENED_MARKER);
            String kept = markerIndex < 0 ? shortened : shortened.substring(0, markerIndex);

            if (!BROKEN_ENTITY.matcher(kept)
                .find()) {

                return shortened;
            }
        }

        return shortened;
    }

    private static String getTypedAnswerHint(String conversationId) {
        return conversationId.startsWith(DIRECT_MESSAGE_PREFIX)
            ? "You can also type your answer here." : "You can also type your answer: reply in this thread.";
    }

    private static Object toReceiptOrResponse(Object response, @Nullable String threadId) {
        if (response instanceof Map<?, ?> message && message.get(CHANNEL) instanceof String conversationId &&
            message.get(MESSAGE_ID) instanceof String messageId) {

            return new DeliveryReceipt(conversationId, threadId, messageId);
        }

        log.warn(
            "Slack did not return the channel and the timestamp of a question it accepted, so the question cannot be " +
                "answered with a typed reply");

        return response;
    }

    static String escapeMrkdwn(String text) {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }
}
