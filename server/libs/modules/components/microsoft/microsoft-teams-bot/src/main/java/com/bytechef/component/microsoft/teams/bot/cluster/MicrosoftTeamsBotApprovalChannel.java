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

package com.bytechef.component.microsoft.teams.bot.cluster;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_FORM;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_QUESTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.CHANNEL_LINK;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.DESTINATION;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.DESTINATION_CHANNEL;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.DESTINATION_PERSON;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.MICROSOFT_TEAMS_BOT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.SERVICE_URL;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TENANT_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPE;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.USER_ID;
import static com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotUtils.PROACTIVE_SERVICE_URL;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction.DeliveryReceipt;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotCards;
import com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import com.bytechef.messaging.commons.RetryUtils;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotApprovalChannel {

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement(MICROSOFT_TEAMS_BOT)
            .title("Microsoft Teams Bot")
            .description(
                "Sends an approval request, a question or a form as a card to a Microsoft Teams channel or person.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(DESTINATION)
                    .label("Destination")
                    .description("Where to send the card.")
                    .options(
                        option("Channel", DESTINATION_CHANNEL),
                        option("Person", DESTINATION_PERSON))
                    .defaultValue(DESTINATION_CHANNEL)
                    .required(false),
                string(CHANNEL_LINK)
                    .label("Channel Link")
                    .description(
                        "The link to the channel. In Teams, open the menu of the channel and copy its link. The app " +
                            "with the bot must be installed in the team.")
                    .displayCondition("%s == '%s'".formatted(DESTINATION, DESTINATION_CHANNEL))
                    .required(true),
                string(USER_ID)
                    .label("User ID")
                    .description(
                        "The Entra object ID of the person, not the email address. The app with the bot must be " +
                            "installed for the person.")
                    .displayCondition("%s == '%s'".formatted(DESTINATION, DESTINATION_PERSON))
                    .required(true),
                string(CONVERSATION_ID)
                    .label("Conversation ID")
                    .description("The conversation to send the card to, instead of the destination.")
                    .hidden(true)
                    .required(false),
                string(SERVICE_URL)
                    .label("Service URL")
                    .description("The Microsoft Teams address of the conversation.")
                    .hidden(true)
                    .required(false),
                string(QUESTION_PERSON_ID)
                    .label("Question Person")
                    .description(
                        "Microsoft Teams user who can type the answer to a question. Set for agents that Microsoft " +
                            "Teams messages start.")
                    .hidden(true)
                    .required(false))
            .object(() -> MicrosoftTeamsBotApprovalChannel::perform);

    private static final Pattern ENTRA_OBJECT_ID =
        Pattern.compile("\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");
    private static final int FORBIDDEN = 403;
    private static final String PLACE = "MICROSOFT_TEAMS_BOT";
    private static final String TYPED_ANSWER_HINT =
        "You can also type your answer. In a channel or a group chat, mention me.";

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotApprovalChannel.class);

    private MicrosoftTeamsBotApprovalChannel() {
    }

    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, @Nullable String formUrl,
        ClusterElementContext context) {

        boolean typedAnswer = isTypedAnswer(inputParameters);

        Map<String, Object> card = toCard(inputParameters, formUrl, typedAnswer ? TYPED_ANSWER_HINT : null);

        if (!typedAnswer && MicrosoftTeamsBotCards.isLinkOnly(card)) {
            ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Microsoft Teams");
        }

        String tenantId = connectionParameters.getRequiredString(TENANT_ID);

        Map<String, Object> activity = Map.of(
            TYPE, "message", "summary", getSummary(inputParameters.getString(REQUEST_KIND)), "attachments",
            List.of(Map.of("contentType", "application/vnd.microsoft.card.adaptive", "content", card)), "channelData",
            toChannelData(tenantId));

        String conversationId = inputParameters.getString(CONVERSATION_ID);

        if (StringUtils.isNotBlank(conversationId)) {
            String serviceUrl = StringUtils.defaultIfBlank(
                inputParameters.getString(SERVICE_URL), PROACTIVE_SERVICE_URL);

            Map<String, ?> response = sendActivity(
                serviceUrl, conversationId, activity, connectionParameters, context);

            return typedAnswer ? toReceiptOrResponse(conversationId, response) : response;
        }

        String destination = inputParameters.getString(DESTINATION, DESTINATION_CHANNEL);

        return switch (destination) {
            case DESTINATION_CHANNEL -> sendActivity(
                PROACTIVE_SERVICE_URL,
                MicrosoftTeamsBotUtils.getChannelConversationId(inputParameters.getString(CHANNEL_LINK)), activity,
                connectionParameters, context);
            case DESTINATION_PERSON -> sendToPerson(
                getPersonId(inputParameters.getString(USER_ID)), activity, connectionParameters, context);
            default -> throw new IllegalArgumentException(
                "The destination '%s' is not supported.".formatted(destination));
        };
    }

    private static String createConversation(
        String personId, Parameters connectionParameters, ClusterElementContext context) {

        String tenantId = connectionParameters.getRequiredString(TENANT_ID);

        Map<String, ?> conversation = post(
            MicrosoftTeamsBotUtils.getConversationsUrl(PROACTIVE_SERVICE_URL),
            Map.of(
                "bot", Map.of(ID, connectionParameters.getRequiredString(CLIENT_ID)), "members",
                List.of(Map.of(ID, personId)), "isGroup", false, TENANT_ID, tenantId, "channelData",
                toChannelData(tenantId)),
            connectionParameters, context);

        if (conversation == null || !(conversation.get(ID) instanceof String conversationId) ||
            conversationId.isBlank()) {

            throw new IllegalStateException("Microsoft Teams did not open a chat with this person.");
        }

        return conversationId;
    }

    private static String getPersonId(@Nullable String userId) {
        if (StringUtils.isBlank(userId)) {
            throw new IllegalArgumentException("Enter the person's Entra object ID.");
        }

        String personId = userId.trim();

        if (personId.contains("@")) {
            throw new IllegalArgumentException(
                "Enter the person's Entra object ID; an email address does not work here.");
        }

        Matcher matcher = ENTRA_OBJECT_ID.matcher(personId);

        if (!matcher.matches()) {
            throw new IllegalArgumentException("This is not an Entra object ID.");
        }

        return personId;
    }

    private static String getSummary(@Nullable String requestKind) {
        if (REQUEST_KIND_FORM.equals(requestKind)) {
            return "You have a new form.";
        }

        return ApprovalChannelFunction.isAnswerRequest(requestKind)
            ? "You have a new question." : "You have a new approval request.";
    }

    private static boolean isTypedAnswer(Parameters inputParameters) {
        return REQUEST_KIND_QUESTION.equals(inputParameters.getString(REQUEST_KIND)) &&
            StringUtils.isNotBlank(inputParameters.getString(CONVERSATION_ID)) &&
            StringUtils.isNotBlank(inputParameters.getString(QUESTION_PERSON_ID)) &&
            (!ApprovalMessageUtils.isRestricted(inputParameters) ||
                ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE));
    }

    private static @Nullable Map<String, ?> post(
        String url, Map<String, ?> content, Parameters connectionParameters, ClusterElementContext context) {

        return RetryUtils.executeWithRetry(
            () -> MicrosoftTeamsBotUtils.executeWithToken(
                () -> context.http(http -> http.post(url))
                    .body(Http.Body.of(content))
                    .configuration(Http.responseType(Http.ResponseType.JSON))
                    .execute()
                    .getBody(new TypeReference<>() {}),
                connectionParameters));
    }

    private static @Nullable Map<String, ?> sendActivity(
        String serviceUrl, String conversationId, Map<String, ?> activity, Parameters connectionParameters,
        ClusterElementContext context) {

        return post(
            MicrosoftTeamsBotUtils.getActivitiesUrl(serviceUrl, conversationId, null), activity,
            connectionParameters, context);
    }

    private static @Nullable Map<String, ?> sendToPerson(
        String personId, Map<String, ?> activity, Parameters connectionParameters, ClusterElementContext context) {

        try {
            String conversationId = createConversation(personId, connectionParameters, context);

            return sendActivity(PROACTIVE_SERVICE_URL, conversationId, activity, connectionParameters, context);
        } catch (ProviderException exception) {
            if (Objects.equals(exception.getStatusCode(), FORBIDDEN)) {
                throw new ProviderException(
                    FORBIDDEN,
                    "The bot cannot write to this person. The app is not installed for them in Teams yet, or they " +
                        "blocked it.",
                    exception);
            }

            throw exception;
        }
    }

    private static Map<String, Object> toCard(
        Parameters inputParameters, @Nullable String formUrl, @Nullable String typedAnswerHint) {

        String requestKind = inputParameters.getString(REQUEST_KIND);

        MicrosoftTeamsBotCards.Request request = new MicrosoftTeamsBotCards.Request(
            inputParameters.getString(FORM_TITLE), inputParameters.getString(FORM_DESCRIPTION),
            inputParameters.getString(EXPIRES_AT), requestKind, inputParameters.getString(RESUME_ID), formUrl,
            typedAnswerHint);

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        if (ApprovalMessageUtils.isRestricted(inputParameters) &&
            !ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE)) {

            return MicrosoftTeamsBotCards.link(request);
        }

        if (ApprovalChannelFunction.isAnswerRequest(requestKind)) {
            return MicrosoftTeamsBotCards.question(request, inputs);
        }

        return inputs.isEmpty() ? MicrosoftTeamsBotCards.approval(request) : MicrosoftTeamsBotCards.link(request);
    }

    private static Map<String, Object> toChannelData(String tenantId) {
        return Map.of("tenant", Map.of(ID, tenantId));
    }

    private static @Nullable Object toReceiptOrResponse(String conversationId, @Nullable Map<String, ?> response) {
        if (response != null && response.get(ID) instanceof String messageId && !messageId.isBlank()) {
            return new DeliveryReceipt(conversationId, null, messageId);
        }

        log.warn(
            "Microsoft Teams did not return the id of a question it accepted, so the question cannot be answered " +
                "with a typed reply");

        return response;
    }
}
