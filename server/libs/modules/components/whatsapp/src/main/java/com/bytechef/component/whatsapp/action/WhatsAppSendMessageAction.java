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

package com.bytechef.component.whatsapp.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.DEFAULT_TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.FALLBACK_TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.FALLBACK_TEMPLATE_NAME;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECEIVE_USER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.SEND_MESSAGE_OUTPUT_PROPERTY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.whatsapp.util.WhatsAppConversationUtils;
import com.bytechef.component.whatsapp.util.WhatsAppSendMessageUtils;
import com.bytechef.component.whatsapp.util.WhatsAppTemplateUtils;
import com.bytechef.messaging.commons.MessageUtils;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Luka Ljubić
 */
public class WhatsAppSendMessageAction {

    private static final int MAX_BODY_LENGTH = 4096;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendMessage")
        .title("Send Message")
        .description(
            "Sends a text message via WhatsApp. WhatsApp delivers it only within 24 hours after the recipient's last " +
                "message; later, only an approved template can be sent.")
        .properties(
            string(BODY)
                .label("Message")
                .description(
                    "Message to send via WhatsApp. A message longer than 4096 characters is sent in several messages.")
                .controlType(ControlType.TEXT_AREA)
                .required(true),
            string(RECEIVE_USER)
                .label("Send Message To")
                .description(
                    "Phone number to send the message. It must start with \"+\" sign. For a person whose phone number "
                        +
                        "WhatsApp hides, use the user ID from a received message.")
                .required(true),
            string(FALLBACK_TEMPLATE_NAME)
                .label("Fallback Template")
                .description(
                    "Approved template to send when the recipient's last message is older than 24 hours. If its body " +
                        "has a variable, the variable is filled with the message, shortened to fit.")
                .options((OptionsFunction<String>) WhatsAppTemplateUtils::getTemplateNameOptions)
                .required(false)
                .advancedOption(true),
            string(FALLBACK_TEMPLATE_LANGUAGE)
                .label("Fallback Template Language")
                .description("Language code of the fallback template, e.g. en_US or hr.")
                .defaultValue(DEFAULT_TEMPLATE_LANGUAGE)
                .required(false)
                .advancedOption(true))
        .output(outputSchema(SEND_MESSAGE_OUTPUT_PROPERTY))
        .help("", "https://docs.bytechef.io/reference/components/whatsapp_v1#send-message")
        .agentReply(
            agentReply()
                .conversationId(RECEIVE_USER)
                .message(BODY)
                .channelParameter(FALLBACK_TEMPLATE_NAME, FALLBACK_TEMPLATE_NAME)
                .channelParameter(FALLBACK_TEMPLATE_LANGUAGE, FALLBACK_TEMPLATE_LANGUAGE))
        .perform(WhatsAppSendMessageAction::perform);

    private WhatsAppSendMessageAction() {
    }

    public static Object perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        boolean fallbackTemplateSet = StringUtils.isNotBlank(inputParameters.getString(FALLBACK_TEMPLATE_NAME));
        String to = inputParameters.getRequiredString(RECEIVE_USER);

        if (WhatsAppConversationUtils.isReplyWindowClosed(to, connectionParameters, actionContext)) {
            if (fallbackTemplateSet) {
                return sendFallbackTemplate(inputParameters, connectionParameters, actionContext);
            }

            actionContext.log(
                log -> log.warn(
                    "The recipient's last known message is older than 24 hours and no fallback template is set, so " +
                        "WhatsApp may not deliver this message."));
        }

        try {
            return MessageUtils.sendInParts(
                inputParameters.getRequiredString(BODY), MAX_BODY_LENGTH,
                text -> WhatsAppSendMessageUtils.sendMessage(
                    to, TEXT, Map.of(BODY, text), connectionParameters, actionContext));
        } catch (ProviderException providerException) {
            if (!WhatsAppSendMessageUtils.isOutsideReplyWindow(providerException)) {
                throw providerException;
            }

            if (fallbackTemplateSet) {
                return sendFallbackTemplate(inputParameters, connectionParameters, actionContext);
            }

            throw new ProviderException(
                providerException.getStatusCode(),
                "WhatsApp did not accept the message because the recipient's last message is older than 24 hours. " +
                    "Set a fallback template or use the Send Template Message action.",
                providerException);
        }
    }

    private static Object sendFallbackTemplate(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        String language = StringUtils.defaultIfBlank(
            inputParameters.getString(FALLBACK_TEMPLATE_LANGUAGE), DEFAULT_TEMPLATE_LANGUAGE);

        return WhatsAppTemplateUtils.sendFallbackTemplate(
            inputParameters.getRequiredString(RECEIVE_USER), inputParameters.getRequiredString(FALLBACK_TEMPLATE_NAME),
            language, inputParameters.getRequiredString(BODY), connectionParameters, actionContext);
    }
}
