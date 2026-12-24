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

package com.bytechef.component.mattermost.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.PUBLIC_URL;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESPONDENTS_RESTRICTED;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.RESUME_ID;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableClusterElementDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.mattermost.util.MattermostUtils;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class MattermostApprovalChannel {

    private static final String CHANNEL_ID = "channel_id";
    private static final String MESSAGE = "message";

    public static final ModifiableClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement("mattermost")
            .title("Mattermost")
            .description("Sends an approval request message to a Mattermost channel.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(CHANNEL_ID)
                    .label("Channel ID")
                    .description("The channel to send the approval request to.")
                    .options((OptionsFunction<String>) MattermostUtils::getChannelIdOptions)
                    .required(true))
            .object(() -> MattermostApprovalChannel::perform);

    private static final int MAX_DESCRIPTION_LENGTH = 14_000;

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        String publicUrl = inputParameters.getString(PUBLIC_URL);
        String resumeId = inputParameters.getString(RESUME_ID);

        Http.Body body;

        boolean answerRequest = ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND));

        if (inputs.isEmpty() && !answerRequest && !inputParameters.getBoolean(RESPONDENTS_RESTRICTED, false) &&
            formUrl != null && !formUrl.isBlank() && publicUrl != null
            && !publicUrl.isBlank() &&
            resumeId != null && !resumeId.isBlank()) {

            String integrationUrl = publicUrl + "/mattermost/interactivity";

            body = Http.Body.of(
                CHANNEL_ID, inputParameters.getRequiredString(CHANNEL_ID),
                MESSAGE, buildSummaryText(inputParameters, formUrl),
                "props", Map.of(
                    "attachments", List.of(
                        Map.of(
                            "actions", List.of(
                                actionButton("Approve", integrationUrl, resumeId, true),
                                actionButton("Discard", integrationUrl, resumeId, false))))));
        } else {
            body = Http.Body.of(
                CHANNEL_ID, inputParameters.getRequiredString(CHANNEL_ID),
                MESSAGE, buildMessageText(inputParameters, formUrl));
        }

        return context
            .http(http -> http.post("/posts"))
            .body(body)
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static Map<String, Object> actionButton(
        String name, String integrationUrl, String resumeId,
        boolean approved) {

        return Map.of(
            "name", name,
            "integration", Map.of(
                "url", integrationUrl,
                "context", Map.of("resumeId", resumeId, "approved", approved)));
    }

    private static String buildSummaryText(Parameters inputParameters, String formUrl) {
        StringBuilder builder = new StringBuilder();

        String formTitle = inputParameters.getString(FORM_TITLE);

        if (formTitle != null && !formTitle.isBlank()) {
            builder.append("**")
                .append(escapeMarkdown(ApprovalMessageUtils.shortenTitle(formTitle.trim())))
                .append("**\n");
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

        return builder.toString();
    }

    private static String buildMessageText(Parameters inputParameters, String formUrl) {
        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        StringBuilder builder = new StringBuilder(buildSummaryText(inputParameters, formUrl));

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
