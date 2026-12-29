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

package com.bytechef.component.discord.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;
import static com.bytechef.component.discord.constant.DiscordConstants.CONTENT;
import static com.bytechef.component.discord.constant.DiscordConstants.GUILD_ID;
import static com.bytechef.component.discord.constant.DiscordConstants.PUBLIC_KEY;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalButtonPayload;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.discord.util.DiscordQuestionComponents;
import com.bytechef.component.discord.util.DiscordQuestionComponents.Message;
import com.bytechef.component.discord.util.DiscordUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class DiscordApprovalChannel {

    private static final String CHANNEL_ID = "channelId";

    public static final ModifiableClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement("discord")
            .title("Discord")
            .description("Sends an approval request message to a Discord channel.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(GUILD_ID)
                    .label("Guild ID")
                    .description("ID of the guild (server) containing the channel.")
                    .options((OptionsFunction<String>) DiscordUtils::getGuildIdOptions)
                    .required(false),
                string(CHANNEL_ID)
                    .label("Channel ID")
                    .description("ID of the channel where to send the approval request.")
                    .options((OptionsFunction<String>) DiscordUtils::getChannelIdOptions)
                    .optionsLookupDependsOn(GUILD_ID)
                    .required(true))
            .object(() -> DiscordApprovalChannel::perform);

    private static final int MAX_DESCRIPTION_LENGTH = 1_300;
    private static final String PLACE = "DISCORD";

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        boolean respondentsRestricted = ApprovalMessageUtils.isRestricted(inputParameters);
        boolean placeListed = ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE);

        ApprovalMessageUtils.checkRespondents(
            respondentsRestricted && placeListed, connectionParameters.getString(PUBLIC_KEY),
            "the Application Public Key");

        String channelId = inputParameters.getRequiredString(CHANNEL_ID);

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        boolean approvalWithoutInputs =
            inputs.isEmpty() && !ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND));

        String content = buildSummaryText(inputParameters, formUrl);

        String requestKind = inputParameters.getString(REQUEST_KIND);

        boolean answerRequest = ApprovalChannelFunction.isAnswerRequest(requestKind);

        Map<String, Object> message = new LinkedHashMap<>();

        if (answerRequest) {
            message.put("allowed_mentions", Map.of("parse", List.of()));
        }

        if (formUrl == null || formUrl.isBlank()) {
            ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Discord");

            message.put(CONTENT, content + "\n" + ApprovalMessageUtils.unavailableLinkText(requestKind));
        } else {
            String publicKey = connectionParameters.getString(PUBLIC_KEY);

            boolean inPlace = publicKey != null && !publicKey.isBlank() &&
                (!respondentsRestricted || placeListed);

            String shortId = approvalWithoutInputs && inPlace
                ? getShortResumeId(inputParameters)
                : null;

            List<Map<String, Object>> rows;

            Optional<Message> questionMessage = Optional.empty();

            if (inPlace && answerRequest) {
                questionMessage = DiscordQuestionComponents.of(
                    inputs, content, getShortResumeId(inputParameters), formUrl, requestKind);
            }

            if (questionMessage.isPresent()) {
                Message question = questionMessage.get();

                content = question.content();
                rows = question.rows();
            } else if (shortId != null) {
                rows = List.of(
                    actionRow(
                        List.of(
                            interactionButton("Approve", 1, ApprovalButtonPayload.encode(shortId, true)),
                            interactionButton("Discard", 4, ApprovalButtonPayload.encode(shortId, false)))));
                content = content + "\nApprove or Discard below, or open the form: " + formUrl;
            } else if (approvalWithoutInputs && !respondentsRestricted) {
                rows = List.of(
                    actionRow(
                        List.of(
                            linkButton("Approve", formUrl + "?approved=true"),
                            linkButton("Discard", formUrl + "?approved=false"))));
            } else {
                ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Discord");

                String linkLabel = ApprovalMessageUtils.formLinkLabel(requestKind);

                rows = List.of(actionRow(List.of(linkButton(linkLabel, formUrl))));
            }

            message.put(CONTENT, content);
            message.put("components", rows);
        }

        Http.Body body = Http.Body.of(message);

        return context
            .http(http -> http.post("/channels/" + channelId + "/messages"))
            .body(body)
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static Map<String, Object> actionRow(List<Map<String, Object>> buttons) {
        return Map.of("type", 1, "components", buttons);
    }

    private static Map<String, Object> linkButton(String label, String url) {
        return Map.of("type", 2, "style", 5, "label", label, "url", url);
    }

    private static Map<String, Object> interactionButton(String label, int style, String customId) {
        return Map.of("type", 2, "style", style, "label", label, "custom_id", customId);
    }

    private static @Nullable String getShortResumeId(Parameters inputParameters) {
        String shortResumeId = inputParameters.getString(SHORT_RESUME_ID);

        return shortResumeId == null || shortResumeId.isBlank() ? null : shortResumeId;
    }

    private static String buildSummaryText(Parameters inputParameters, String formUrl) {
        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append("**")
                .append(ApprovalMessageUtils.shortenTitle(escapeMarkdown(formTitle.trim())))
                .append("**");
        }

        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        if (formDescription != null && !formDescription.isBlank()) {
            if (!builder.isEmpty()) {
                builder.append("\n");
            }

            builder.append(
                ApprovalMessageUtils.shortenDescription(
                    escapeMarkdown(formDescription.trim()), MAX_DESCRIPTION_LENGTH, formUrl));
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

    public static String escapeMarkdown(String text) {
        return text.replace("\\", "\\\\")
            .replace("[", "\\[")
            .replace("]", "\\]")
            .replace("(", "\\(")
            .replace(")", "\\)");
    }
}
