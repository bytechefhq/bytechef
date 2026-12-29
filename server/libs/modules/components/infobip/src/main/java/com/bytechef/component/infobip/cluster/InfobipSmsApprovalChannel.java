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

package com.bytechef.component.infobip.cluster;

import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.EXPIRES_AT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_DESCRIPTION;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FORM_TITLE;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.INPUTS;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.DESTINATIONS;
import static com.bytechef.component.infobip.constant.InfobipConstants.MESSAGES;
import static com.bytechef.component.infobip.constant.InfobipConstants.SENDER;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.messaging.commons.ApprovalMessageUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class InfobipSmsApprovalChannel {

    public static final ClusterElementDefinition<ApprovalChannelFunction> CLUSTER_ELEMENT_DEFINITION =
        ComponentDsl.<ApprovalChannelFunction>clusterElement("sms")
            .title("SMS")
            .description("Sends an approval request SMS via Infobip.")
            .type(APPROVAL_CHANNELS)
            .properties(
                string(SENDER)
                    .label("From")
                    .description("The sender ID which can be alphanumeric or numeric (e.g., CompanyName).")
                    .required(true),
                string(TO)
                    .label("To")
                    .description("Message recipient number. Must be in international format.")
                    .maxLength(24)
                    .required(true))
            .object(() -> InfobipSmsApprovalChannel::perform);

    private static final int MAX_TEXT_LENGTH = 1_000;

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object perform(
        Parameters inputParameters, Parameters connectionParameters, String formUrl, ClusterElementContext context) {

        return context
            .http(http -> http.post("/sms/3/messages"))
            .body(
                Http.Body.of(
                    MESSAGES, List.of(
                        Map.of(
                            SENDER, inputParameters.getRequiredString(SENDER),
                            DESTINATIONS, List.of(Map.of(TO, inputParameters.getRequiredString(TO))),
                            CONTENT, Map.of(TEXT, buildMessageText(inputParameters, formUrl))))))
            .configuration(responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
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
