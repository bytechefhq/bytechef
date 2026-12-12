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

package com.bytechef.component.infobip.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.NUMBER;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static com.bytechef.component.infobip.constant.InfobipConstants.WHATSAPP_MESSAGE_OUTPUT_PROPERTY;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.messaging.commons.MessageUtils;
import com.bytechef.messaging.commons.RetryUtils;
import java.util.Map;

/**
 * @author Monika Kušter
 */
public class InfobipSendWhatsappTextMessageAction {

    private static final int MAX_TEXT_LENGTH = 4096;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendWhatsappTextMessage")
        .title("Send WhatsApp Text Message")
        .description("Send a  WhatsApp text message to a single recipient.")
        .properties(
            string(FROM)
                .label("From")
                .description(
                    "Registered WhatsApp sender number. Must be in international format and comply with " +
                        "WhatsApp's requirements.")
                .maxLength(24)
                .required(true),
            string(TO)
                .label("To")
                .description("Message recipient number. Must be in international format.")
                .maxLength(24)
                .required(true),
            string(TEXT)
                .label("Text")
                .description(
                    "Content of the message being sent. A text longer than 4096 characters is sent in several messages.")
                .controlType(ControlType.TEXT_AREA)
                .required(true))
        .output(outputSchema(WHATSAPP_MESSAGE_OUTPUT_PROPERTY))
        .agentReply(
            agentReply()
                .conversationId(TO)
                .message(TEXT)
                .channelParameter(NUMBER, FROM))
        .help("", "https://docs.bytechef.io/reference/components/infobip_v1#send-whatsapp-text-message")
        .perform(InfobipSendWhatsappTextMessageAction::perform);

    private InfobipSendWhatsappTextMessageAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        return MessageUtils.sendInParts(
            inputParameters.getRequiredString(TEXT), MAX_TEXT_LENGTH,
            text -> RetryUtils.executeWithRetry(() -> sendMessage(text, inputParameters, actionContext)));
    }

    private static Map<String, Object> sendMessage(
        String text, Parameters inputParameters, ActionContext actionContext) {

        return actionContext
            .http(http -> http.post("/whatsapp/1/message/text"))
            .body(
                Http.Body.of(
                    FROM, inputParameters.getRequiredString(FROM),
                    TO, inputParameters.getRequiredString(TO),
                    CONTENT, Map.of(TEXT, text)))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }
}
