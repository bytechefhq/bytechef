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

package com.bytechef.component.twilio.cluster;

import static com.bytechef.component.definition.Authorization.USERNAME;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.BodyContentType.FORM_URL_ENCODED;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.twilio.constant.TwilioConstants.BODY;
import static com.bytechef.component.twilio.constant.TwilioConstants.FROM;
import static com.bytechef.component.twilio.constant.TwilioConstants.TO;
import static com.bytechef.component.twilio.constant.TwilioConstants.WHATS_APP;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class TwilioWhatsAppApprovalChannel {

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement(WHATS_APP)
            .title("WhatsApp")
            .description("Sends an approval request WhatsApp message via Twilio.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(TO)
                    .label("To")
                    .description("The recipient channel address, e.g. whatsapp:+15554449999.")
                    .controlType(ControlType.PHONE)
                    .exampleValue("whatsapp:+15554449999")
                    .required(true),
                string(FROM)
                    .label("From")
                    .description("The sender's Twilio channel address, e.g. whatsapp:+15554449999.")
                    .controlType(ControlType.PHONE)
                    .exampleValue("whatsapp:+15554449999")
                    .required(true))
            .object(() -> TwilioWhatsAppApprovalChannel::perform);

    private static final int MAX_TEXT_LENGTH = 1_600;

    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        Map<String, String> bodyMap = Map.of(
            FROM, normalizeWhatsAppAddress(inputParameters.getRequiredString(FROM)),
            TO, normalizeWhatsAppAddress(inputParameters.getRequiredString(TO)),
            BODY, buildMessageText(inputParameters, formUrl));

        return context
            .http(http -> http.post("/Accounts/" + connectionParameters.getRequiredString(USERNAME) + "/Messages.json"))
            .body(Http.Body.of(bodyMap, FORM_URL_ENCODED))
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static String normalizeWhatsAppAddress(String address) {
        String trimmedAddress = address.trim();

        return trimmedAddress.startsWith("whatsapp:") ? trimmedAddress : "whatsapp:" + trimmedAddress;
    }

    private static String buildMessageText(Parameters inputParameters, String formUrl) {
        List<Map<String, ?>> inputs = inputParameters.getList(INPUTS, new TypeReference<>() {}, List.of());

        boolean inputsRequired = !inputs.isEmpty() || ApprovalMessageUtils.isRestricted(inputParameters);

        return ApprovalMessageUtils.buildText(
            inputParameters.getString(FORM_TITLE), inputParameters.getString(FORM_DESCRIPTION),
            inputParameters.getString(EXPIRES_AT), formUrl, inputsRequired, MAX_TEXT_LENGTH,
            inputParameters.getString(REQUEST_KIND));
    }
}
