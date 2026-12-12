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
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_LANGUAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.NUMBER;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static com.bytechef.component.infobip.constant.InfobipConstants.WHATSAPP_MESSAGE_OUTPUT_PROPERTY;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.infobip.util.InfobipUtils;
import com.bytechef.component.infobip.util.InfobipWhatsAppTemplateUtils;
import com.bytechef.messaging.commons.MessageUtils;
import com.bytechef.messaging.commons.ReplyWindowUtils;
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
                .required(true),
            string(FALLBACK_TEMPLATE_NAME)
                .label("Fallback Template")
                .description(
                    "Approved template to send when the recipient's last message is older than 24 hours. If its body " +
                        "has a placeholder, the placeholder is filled with the message, shortened to fit.")
                .optionsLookupDependsOn(FROM)
                .options((OptionsFunction<String>) InfobipUtils::getTemplateOptions)
                .required(false)
                .advancedOption(true),
            string(FALLBACK_TEMPLATE_LANGUAGE)
                .label("Fallback Template Language")
                .description(
                    "Language code of the fallback template, e.g. en or hr. When blank, the template's language is " +
                        "looked up by name.")
                .required(false)
                .advancedOption(true))
        .output(outputSchema(WHATSAPP_MESSAGE_OUTPUT_PROPERTY))
        .agentReply(
            agentReply()
                .conversationId(TO)
                .message(TEXT)
                .channelParameter(NUMBER, FROM)
                .channelParameter(FALLBACK_TEMPLATE_NAME, FALLBACK_TEMPLATE_NAME)
                .channelParameter(FALLBACK_TEMPLATE_LANGUAGE, FALLBACK_TEMPLATE_LANGUAGE))
        .help("", "https://docs.bytechef.io/reference/components/infobip_v1#send-whatsapp-text-message")
        .perform(InfobipSendWhatsappTextMessageAction::perform);

    private InfobipSendWhatsappTextMessageAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        String from = inputParameters.getRequiredString(FROM);
        String to = inputParameters.getRequiredString(TO);

        if (ReplyWindowUtils.isReplyWindowClosed(ReplyWindowUtils.getConversationKey(from, to), actionContext)) {
            String fallbackTemplateName = inputParameters.getString(FALLBACK_TEMPLATE_NAME);

            if (fallbackTemplateName != null && !fallbackTemplateName.isBlank()) {
                return RetryUtils.executeWithRetry(
                    () -> InfobipWhatsAppTemplateUtils.sendFallbackTemplate(
                        from, to, fallbackTemplateName, inputParameters.getString(FALLBACK_TEMPLATE_LANGUAGE),
                        inputParameters.getRequiredString(TEXT), actionContext));
            }

            actionContext.log(
                log -> log.warn(
                    "The recipient's last known message is older than 24 hours and no fallback template is set, so " +
                        "WhatsApp may not deliver this message."));
        }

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
