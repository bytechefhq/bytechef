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

package com.bytechef.component.whatsapp.trigger;

import static com.bytechef.component.definition.AgentChannelDefinition.ATTACHMENTS;
import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE_ID;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import static com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import static com.bytechef.component.definition.TriggerDefinition.TriggerType;
import static com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import static com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.DEFAULT_TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.FALLBACK_TEMPLATE_LANGUAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.FALLBACK_TEMPLATE_NAME;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGES;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.SENDER_NUMBER;
import static com.bytechef.component.whatsapp.util.WhatsAppConversationUtils.getDigits;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.whatsapp.util.WhatsAppConversationUtils;
import com.bytechef.component.whatsapp.util.WhatsAppIncomingMessageUtils;
import com.bytechef.component.whatsapp.util.WhatsAppWebhookUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Luka Ljubić
 */
public class WhatsAppNewIncomingMessageTrigger {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppNewIncomingMessageTrigger.class);

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("messageReceived")
        .title("Message Received")
        .description(
            "Triggers when your WhatsApp number receives a new message: text, a photo, document, video, audio or a " +
                "reply to a button. Status updates, reactions and answers to approval requests are ignored.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            string(SENDER_NUMBER)
                .label("Sender Number")
                .description(
                    "Only trigger on messages from this phone number. Leave empty to accept messages from everyone. " +
                        "For some countries, e.g. Mexico, Argentina and Brazil, WhatsApp reports the number with or " +
                        "without an extra digit; use the number from a received message.")
                .required(false),
            string(FALLBACK_TEMPLATE_NAME)
                .label("Reply Template")
                .description(
                    "Used by an AI agent channel: the approved template to reply with when the sender's last message " +
                        "is older than 24 hours. If its body has a variable, the variable is filled with the reply.")
                .required(false)
                .advancedOption(true),
            string(FALLBACK_TEMPLATE_LANGUAGE)
                .label("Reply Template Language")
                .description("Language code of the reply template, e.g. en_US or hr.")
                .defaultValue(DEFAULT_TEMPLATE_LANGUAGE)
                .required(false)
                .advancedOption(true))
        .output(
            outputSchema(
                agentChannelRequest(
                    string(MESSAGE_ID)
                        .description("ID of the message."))))
        .help("", "https://docs.bytechef.io/reference/components/whatsapp_v1#message-received")
        .agentRequest(
            agentRequest()
                .attachments(ATTACHMENTS)
                .messageId(MESSAGE_ID))
        .webhookDisable(WhatsAppNewIncomingMessageTrigger::webhookDisable)
        .webhookEnable(WhatsAppNewIncomingMessageTrigger::webhookEnable)
        .webhookRequest(WhatsAppNewIncomingMessageTrigger::webhookRequest)
        .webhookValidateOnEnableWithConnection(WhatsAppWebhookUtils::validate)
        .webhookValidateWithConnection(WhatsAppWebhookUtils::validate);

    private WhatsAppNewIncomingMessageTrigger() {
    }

    protected static Object webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders httpHeaders,
        HttpParameters httpParameters, WebhookBody body, WebhookMethod webhookMethod,
        Parameters webhookEnableOutput, TriggerContext context) {

        if (body == null) {
            return List.of();
        }

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        List<Map<String, Object>> requests = new ArrayList<>();
        String senderNumber = getDigits(inputParameters.getString(SENDER_NUMBER));

        for (Object entry : getList(content, "entry")) {
            for (Object change : getList(entry, "changes")) {
                Object value = change instanceof Map<?, ?> changeMap ? changeMap.get("value") : null;

                if (!isForPhoneNumber(value, connectionParameters.getRequiredString(PHONE_NUMBER_ID))) {
                    continue;
                }

                logFailedMessages(value);

                for (Object message : getList(value, MESSAGES)) {
                    if (message instanceof Map<?, ?> messageMap) {
                        addRequest(requests, messageMap, senderNumber, connectionParameters, context);
                    }
                }
            }
        }

        return requests;
    }

    private static void addRequest(
        List<Map<String, Object>> requests, Map<?, ?> message, String senderNumber, Parameters connectionParameters,
        TriggerContext context) {

        if (!(message.get("from") instanceof String from)) {
            return;
        }

        if (!senderNumber.isEmpty() && !senderNumber.equals(getDigits(from))) {
            return;
        }

        String messageId = message.get(ID) instanceof String id ? id : null;

        if (!WhatsAppConversationUtils.registerMessage(
            from, messageId, message.get("timestamp"), connectionParameters, context)) {

            return;
        }

        String text = WhatsAppIncomingMessageUtils.getText(message);

        if (text == null) {
            return;
        }

        Map<String, Object> request = new HashMap<>();

        request.put(ATTACHMENTS, WhatsAppIncomingMessageUtils.getAttachments(message, connectionParameters, context));
        request.put(CONVERSATION_ID, from);
        request.put(MESSAGE, text);
        request.put(MESSAGE_ID, messageId == null ? "" : messageId);

        requests.add(request);
    }

    private static boolean isForPhoneNumber(@Nullable Object value, String phoneNumberId) {
        if (value instanceof Map<?, ?> valueMap && valueMap.get("metadata") instanceof Map<?, ?> metadata) {
            Object messagePhoneNumberId = metadata.get("phone_number_id");

            return messagePhoneNumberId == null || phoneNumberId.equals(messagePhoneNumberId.toString());
        }

        return true;
    }

    private static void logFailedMessages(@Nullable Object value) {
        for (Object status : getList(value, "statuses")) {
            if (status instanceof Map<?, ?> statusMap && "failed".equals(statusMap.get("status"))) {
                log.warn("WhatsApp did not deliver the message {}: {}", statusMap.get(ID), statusMap.get("errors"));
            }
        }
    }

    private static List<?> getList(@Nullable Object object, String key) {
        if (object instanceof Map<?, ?> map && map.get(key) instanceof List<?> list) {
            return list;
        }

        return List.of();
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl, String workflowExecutionId,
        TriggerContext context) {

        return WhatsAppWebhookUtils.enableWebhook(connectionParameters, webhookUrl, context);
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext context) {

        WhatsAppWebhookUtils.disableWebhook(
            connectionParameters, outputParameters.getString(PHONE_NUMBER_ID),
            outputParameters.getString(WhatsAppWebhookUtils.WEBHOOK_URL), context);
    }
}
