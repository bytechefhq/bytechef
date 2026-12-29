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

package com.bytechef.component.microsoft.teams.cluster;

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.BODY;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.CHANNEL_ID;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.CHAT_ID;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.CONTENT;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.CONTENT_TYPE;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.DESTINATION;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.DESTINATION_CHANNEL;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.DESTINATION_CHAT;
import static com.bytechef.component.microsoft.teams.constant.MicrosoftTeamsConstants.TEAM_ID;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.microsoft.teams.util.MicrosoftTeamsUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import com.bytechef.microsoft.commons.MicrosoftUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsApprovalChannel {

    private static final int MAX_DESCRIPTION_LENGTH = 12_000;

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement("microsoftTeams")
            .title("Microsoft Teams")
            .description(
                "Sends an approval request, a question or a form to a Microsoft Teams channel or chat as links.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(DESTINATION)
                    .label("Destination")
                    .description("Where to send the message.")
                    .options(
                        option("Channel", DESTINATION_CHANNEL),
                        option("Chat", DESTINATION_CHAT))
                    .defaultValue(DESTINATION_CHANNEL)
                    .required(true),
                string(TEAM_ID)
                    .label("Team ID")
                    .description("ID of the team where the channel is located.")
                    .options((OptionsFunction<String>) MicrosoftTeamsUtils::getTeamIdOptions)
                    .displayCondition("%s == '%s'".formatted(DESTINATION, DESTINATION_CHANNEL))
                    .required(true),
                string(CHANNEL_ID)
                    .label("Channel ID")
                    .description("Channel to send the message to.")
                    .optionsLookupDependsOn(TEAM_ID)
                    .options((OptionsFunction<String>) MicrosoftTeamsUtils::getChannelIdOptions)
                    .displayCondition("%s == '%s'".formatted(DESTINATION, DESTINATION_CHANNEL))
                    .required(true),
                string(CHAT_ID)
                    .label("Chat ID")
                    .description("Chat to send the message to.")
                    .options((OptionsFunction<String>) MicrosoftTeamsUtils::getChatIdOptions)
                    .displayCondition("%s == '%s'".formatted(DESTINATION, DESTINATION_CHAT))
                    .required(true))
            .processErrorResponse(MicrosoftUtils::processErrorResponse)
            .object(() -> MicrosoftTeamsApprovalChannel::perform);

    private MicrosoftTeamsApprovalChannel() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        String path;

        if (DESTINATION_CHAT.equals(inputParameters.getString(DESTINATION))) {
            path = "/chats/" + inputParameters.getRequiredString(CHAT_ID) + "/messages";
        } else {
            path = "/teams/" + inputParameters.getRequiredString(TEAM_ID) + "/channels/"
                + inputParameters.getRequiredString(CHANNEL_ID) + "/messages";
        }

        context.http(http -> http.post(path))
            .body(Http.Body.of(BODY, Map.of(CONTENT_TYPE, "html", CONTENT, buildContent(inputParameters, formUrl))))
            .execute();

        return null;
    }

    static String escapeHtml(String text) {
        StringBuilder builder = new StringBuilder(text.length());

        for (char character : text.toCharArray()) {
            switch (character) {
                case '&' -> builder.append("&amp;");
                case '<' -> builder.append("&lt;");
                case '>' -> builder.append("&gt;");
                case '"' -> builder.append("&quot;");
                case '\'' -> builder.append("&#39;");
                default -> builder.append(character);
            }
        }

        return builder.toString();
    }

    private static String buildContent(Parameters inputParameters, String formUrl) {
        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());
        String requestKind = inputParameters.getString(REQUEST_KIND);
        boolean answerRequest = ApprovalChannelFunction.isAnswerRequest(requestKind);

        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append("<b>")
                .append(escapeHtml(ApprovalMessageUtils.shortenTitle(formTitle.trim())))
                .append("</b><br>");
        }

        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        if (formDescription != null && !formDescription.isBlank()) {
            String shortenedDescription = ApprovalMessageUtils.shortenDescription(
                formDescription.trim(), MAX_DESCRIPTION_LENGTH, formUrl);

            builder.append(escapeHtml(shortenedDescription).replaceAll("\r\n|\r|\n", "<br>"))
                .append("<br>");
        }

        if (builder.isEmpty()) {
            builder.append("You have a new request.<br>");
        }

        String expiresAt = inputParameters.getString(EXPIRES_AT);

        if (expiresAt != null && !expiresAt.isBlank()) {
            builder.append("Expires: ")
                .append(escapeHtml(expiresAt))
                .append("<br>");
        }

        if (formUrl == null || formUrl.isBlank()) {
            builder.append(escapeHtml(ApprovalMessageUtils.unavailableLinkText(requestKind)));
        } else if (inputs.isEmpty() && !answerRequest && !ApprovalMessageUtils.isRestricted(inputParameters)) {
            String separator = formUrl.contains("?") ? "&" : "?";

            builder.append("<a href=\"")
                .append(escapeHtml(formUrl + separator + "approved=true"))
                .append("\">Approve</a> | <a href=\"")
                .append(escapeHtml(formUrl + separator + "approved=false"))
                .append("\">Discard</a>");
        } else {
            builder.append("<a href=\"")
                .append(escapeHtml(formUrl))
                .append("\">")
                .append(escapeHtml(ApprovalMessageUtils.formLinkLabel(requestKind)))
                .append("</a>");
        }

        return builder.toString();
    }
}
