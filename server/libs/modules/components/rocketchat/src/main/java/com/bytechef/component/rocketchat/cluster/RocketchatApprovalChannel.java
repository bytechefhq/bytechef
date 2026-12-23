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

package com.bytechef.component.rocketchat.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESPONDENTS_RESTRICTED;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.ROCKETCHAT;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.ROOM_ID;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.rocketchat.util.RocketchatUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class RocketchatApprovalChannel {

    public static final ModifiableClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement(ROCKETCHAT)
            .title("Rocket.Chat")
            .description("Sends an approval request message to a Rocket.Chat channel.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(ROOM_ID)
                    .label("Channel")
                    .description("Channel to send the approval request to. Must have the # prefix.")
                    .options((OptionsFunction<String>) RocketchatUtils::getChannelsOptions)
                    .required(true))
            .object(() -> RocketchatApprovalChannel::perform);

    private static final int MAX_DESCRIPTION_LENGTH = 4_000;

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        return RocketchatUtils.sendMessage(
            inputParameters.getRequiredString(ROOM_ID), buildMessageText(inputParameters, formUrl), context);
    }

    private static String buildMessageText(Parameters inputParameters, String formUrl) {
        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append("*")
                .append(escapeMarkdown(ApprovalMessageUtils.shortenTitle(formTitle.trim())))
                .append("*\n");
        }

        String formDescription = inputParameters.getString(FORM_DESCRIPTION);

        if (formDescription != null && !formDescription.isBlank()) {
            builder.append(
                ApprovalMessageUtils.shortenDescription(
                    escapeMarkdown(formDescription.trim()), MAX_DESCRIPTION_LENGTH, formUrl))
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

        if (formUrl == null || formUrl.isBlank()) {
            builder.append("\n")
                .append(ApprovalMessageUtils.unavailableLinkText(inputParameters.getString(REQUEST_KIND)));
        } else if (inputs.isEmpty() && !inputParameters.getBoolean(RESPONDENTS_RESTRICTED, false)
            && !ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND))) {
            builder.append("\n[Approve](")
                .append(formUrl)
                .append("?approved=true) | [Discard](")
                .append(formUrl)
                .append("?approved=false)");
        } else {
            builder.append("\n[")
                .append(ApprovalMessageUtils.formLinkLabel(inputParameters.getString(REQUEST_KIND)))
                .append("](")
                .append(formUrl)
                .append(")");
        }

        return builder.toString();
    }

    static String escapeMarkdown(String text) {
        return text.replace("\\", "\\\\")
            .replace("[", "\\[")
            .replace("]", "\\]")
            .replace("(", "\\(")
            .replace(")", "\\)");
    }
}
