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
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.dynamicProperties;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.infobip.constant.InfobipConstants.CALLBACK_DATA;
import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.LANGUAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.NOTIFY_URL;
import static com.bytechef.component.infobip.constant.InfobipConstants.PLACEHOLDERS;
import static com.bytechef.component.infobip.constant.InfobipConstants.PLACEHOLDER_VALUES;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEMPLATE_NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static com.bytechef.component.infobip.constant.InfobipConstants.WHATSAPP_MESSAGE_OUTPUT_PROPERTY;
import static com.bytechef.component.infobip.util.InfobipUtils.getTemplates;

import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.infobip.util.InfobipUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Monika Kušter
 */
public class InfobipSendWhatsAppTemplateMessageAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendWhatsappTemplateMessage")
        .title("Send Whatsapp Template Message")
        .description("Send a template message.")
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
            string(TEMPLATE_NAME)
                .label("Template Name")
                .description("Name of the WhatsApp template to use.")
                .optionsLookupDependsOn(FROM)
                .options((OptionsFunction<String>) InfobipUtils::getTemplateOptions)
                .required(true),
            dynamicProperties(PLACEHOLDERS, InfobipUtils::createPlaceholderProperties)
                .propertiesLookupDependsOn(TEMPLATE_NAME),
            string(LANGUAGE)
                .label("Language")
                .description(
                    "Language code of the template, e.g. en or hr. Needed when templates with the same name exist " +
                        "in several languages; when blank, the template's language is looked up by name.")
                .required(false),
            array(PLACEHOLDER_VALUES)
                .label("Placeholder Values")
                .description(
                    "Values for the template's placeholders, in order ({{1}}, {{2}}, …). When set, used instead " +
                        "of the Placeholders fields, so values can be passed in at runtime.")
                .items(string())
                .required(false),
            string(NOTIFY_URL)
                .label("Notify URL")
                .description("URL Infobip sends the delivery report for this message to.")
                .required(false),
            string(CALLBACK_DATA)
                .label("Callback Data")
                .description(
                    "Your own reference for this message, e.g. an appointment id. Infobip returns it in the " +
                        "delivery report, so the report can be matched to the message.")
                .maxLength(4000)
                .required(false))
        .output(
            outputSchema(
                object()
                    .properties(
                        array("messages")
                            .items(WHATSAPP_MESSAGE_OUTPUT_PROPERTY))))
        .help("", "https://docs.bytechef.io/reference/components/infobip_v1#send-whatsapp-template-message")
        .perform(InfobipSendWhatsAppTemplateMessageAction::perform);

    private InfobipSendWhatsAppTemplateMessageAction() {
    }

    public static Map<String, Object> perform(
        Parameters inputParameters, Parameters connectionParameters, Context context) {

        String from = inputParameters.getRequiredString(FROM);
        String templateName = inputParameters.getRequiredString(TEMPLATE_NAME);
        String language = inputParameters.getString(LANGUAGE);

        if (language == null || language.isBlank()) {
            language = findTemplateLanguage(from, templateName, context);
        }

        List<String> placeholders = extractPlaceholders(inputParameters);

        Map<String, Object> message = new HashMap<>();

        message.put(FROM, from);
        message.put(TO, inputParameters.getRequiredString(TO));
        message.put(
            CONTENT, Map.of(
                TEMPLATE_NAME, templateName,
                "templateData", Map.of(
                    "body", Map.of(
                        PLACEHOLDERS, placeholders)),
                LANGUAGE, language));

        String notifyUrl = inputParameters.getString(NOTIFY_URL);

        if (notifyUrl != null && !notifyUrl.isBlank()) {
            message.put(NOTIFY_URL, notifyUrl);
        }

        String callbackData = inputParameters.getString(CALLBACK_DATA);

        if (callbackData != null && !callbackData.isBlank()) {
            message.put(CALLBACK_DATA, callbackData);
        }

        return context
            .http(http -> http.post("/whatsapp/1/message/template"))
            .body(Http.Body.of("messages", List.of(message)))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static String findTemplateLanguage(String from, String templateName, Context context) {
        for (Map<String, Object> map : getTemplates(from, context)) {
            Object name = map.get(NAME);

            if (name.equals(templateName)) {
                return (String) map.get(LANGUAGE);
            }
        }

        return "";
    }

    private static List<String> extractPlaceholders(Parameters inputParameters) {
        List<String> placeholderValues = inputParameters.getList(PLACEHOLDER_VALUES, String.class);

        if (placeholderValues != null && !placeholderValues.isEmpty()) {
            return placeholderValues;
        }

        Map<String, String> placeholdersMap = inputParameters.getMap(PLACEHOLDERS, String.class, Map.of());

        // Keys are "_1", "_2", … "_10": order by the number, not the string ("_10" sorts before "_2").
        return placeholdersMap.entrySet()
            .stream()
            .sorted(Comparator.comparingInt(entry -> placeholderIndex(entry.getKey())))
            .map(Map.Entry::getValue)
            .toList();
    }

    private static int placeholderIndex(String key) {
        String digits = key.replaceAll("\\D", "");

        return digits.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(digits);
    }
}
