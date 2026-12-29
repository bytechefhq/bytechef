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

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.SHORT_RESUME_ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT_ID;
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
import com.bytechef.component.telegram.util.TelegramQuestionKeyboard;
import com.bytechef.component.telegram.util.TelegramQuestionKeyboard.Keyboard;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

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
                    .required(true))
            .object(() -> TelegramApprovalChannel::perform);

    private static final int MAX_DESCRIPTION_LENGTH = 3_000;
    private static final String PLACE = "TELEGRAM";

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        boolean respondentsRestricted = ApprovalMessageUtils.isRestricted(inputParameters);
        boolean placeListed = ApprovalMessageUtils.isPlaceListed(inputParameters, PLACE);

        ApprovalMessageUtils.checkRespondents(
            respondentsRestricted && placeListed, connectionParameters.getString(WEBHOOK_SECRET_TOKEN),
            "the Webhook Secret Token");

        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        boolean approvalWithoutInputs =
            inputs.isEmpty() && !ApprovalChannelFunction.isAnswerRequest(inputParameters.getString(REQUEST_KIND));

        String text = buildSummaryText(inputParameters, formUrl);

        String requestKind = inputParameters.getString(REQUEST_KIND);

        Map<String, Object> content = new LinkedHashMap<>();

        content.put(CHAT_ID, inputParameters.getRequiredString(CHAT_ID));

        if (ApprovalChannelFunction.isAnswerRequest(requestKind)) {
            content.put("link_preview_options", Map.of("is_disabled", true));
        }

        if (formUrl == null || formUrl.isBlank()) {
            ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Telegram");

            content.put(TEXT, text + "\n" + ApprovalMessageUtils.unavailableLinkText(requestKind));
        } else {
            String webhookSecretToken = connectionParameters.getString(WEBHOOK_SECRET_TOKEN);

            boolean inPlace = webhookSecretToken != null && !webhookSecretToken.isBlank() &&
                (!respondentsRestricted || placeListed);

            String shortId = approvalWithoutInputs && inPlace
                ? getShortResumeId(inputParameters)
                : null;

            List<List<Map<String, String>>> inlineKeyboard;

            Optional<Keyboard> questionKeyboard = Optional.empty();

            if (inPlace && ApprovalChannelFunction.isAnswerRequest(requestKind)) {
                questionKeyboard = TelegramQuestionKeyboard.of(
                    inputs, text, getShortResumeId(inputParameters), formUrl, requestKind);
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
                ApprovalMessageUtils.checkLinkOnly(inputParameters, PLACE, "Telegram");

                String linkLabel = ApprovalMessageUtils.formLinkLabel(requestKind);

                inlineKeyboard = List.of(List.of(urlButton(linkLabel, formUrl)));
            }

            content.put(TEXT, text);
            content.put("reply_markup", Map.of("inline_keyboard", inlineKeyboard));
        }

        Http.Body body = Http.Body.of(content);

        return context
            .http(http -> http.post("/sendMessage"))
            .body(body)
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static @Nullable String getShortResumeId(Parameters inputParameters) {
        String shortResumeId = inputParameters.getString(SHORT_RESUME_ID);

        return shortResumeId == null || shortResumeId.isBlank() ? null : shortResumeId;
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
