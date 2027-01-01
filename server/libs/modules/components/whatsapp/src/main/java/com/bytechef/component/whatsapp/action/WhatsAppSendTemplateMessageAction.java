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
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY_PARAMETERS;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.DEFAULT_TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECEIVE_USER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.SEND_MESSAGE_OUTPUT_PROPERTY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEMPLATE_NAME;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.whatsapp.util.WhatsAppTemplateUtils;
import java.util.List;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Ivica Cardic
 */
public class WhatsAppSendTemplateMessageAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendTemplateMessage")
        .title("Send Template Message")
        .description(
            "Sends an approved message template via WhatsApp. Use it to write first, or when the recipient's last " +
                "message is older than 24 hours.")
        .properties(
            string(RECEIVE_USER)
                .label("Send Message To")
                .description(
                    "Phone number to send the message. It must start with \"+\" sign. For a person whose phone number "
                        +
                        "WhatsApp hides, use the user ID from a received message.")
                .required(true),
            string(TEMPLATE_NAME)
                .label("Template Name")
                .description("Name of the approved template.")
                .options((OptionsFunction<String>) WhatsAppTemplateUtils::getTemplateNameOptions)
                .required(true),
            string(TEMPLATE_LANGUAGE)
                .label("Template Language")
                .description("Language code of the template, e.g. en_US or hr.")
                .defaultValue(DEFAULT_TEMPLATE_LANGUAGE)
                .required(false),
            array(BODY_PARAMETERS)
                .label("Body Parameters")
                .description("Values for the variables in the template's body, in the order they appear.")
                .items(string())
                .required(false))
        .output(outputSchema(SEND_MESSAGE_OUTPUT_PROPERTY))
        .help("", "https://docs.bytechef.io/reference/components/whatsapp_v1#send-template-message")
        .perform(WhatsAppSendTemplateMessageAction::perform);

    private WhatsAppSendTemplateMessageAction() {
    }

    public static Object perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        String language = StringUtils.defaultIfBlank(
            inputParameters.getString(TEMPLATE_LANGUAGE), DEFAULT_TEMPLATE_LANGUAGE);

        return WhatsAppTemplateUtils.sendTemplate(
            inputParameters.getRequiredString(RECEIVE_USER), inputParameters.getRequiredString(TEMPLATE_NAME), language,
            inputParameters.getList(BODY_PARAMETERS, String.class, List.of()), connectionParameters, actionContext);
    }
}
