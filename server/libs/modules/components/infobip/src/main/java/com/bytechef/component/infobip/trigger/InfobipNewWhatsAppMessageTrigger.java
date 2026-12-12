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

package com.bytechef.component.infobip.trigger;

import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.infobip.constant.InfobipConstants.CONFIGURATION_KEY;
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_LANGUAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.KEYWORD;
import static com.bytechef.component.infobip.constant.InfobipConstants.KEYWORD_PROPERTY;
import static com.bytechef.component.infobip.constant.InfobipConstants.MESSAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.MESSAGE_ID;
import static com.bytechef.component.infobip.constant.InfobipConstants.NUMBER;
import static com.bytechef.component.infobip.constant.InfobipConstants.RESULTS;
import static com.bytechef.component.infobip.constant.InfobipConstants.SIMPLIFIED_OUTPUT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static com.bytechef.component.infobip.util.InfobipUtils.getWebhookEnableOutput;
import static com.bytechef.component.infobip.util.InfobipUtils.unsubscribeWebhook;

import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.infobip.util.InfobipWhatsAppMessageUtils;
import com.bytechef.messaging.commons.ReplyWindowUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Monika Kušter
 */
public class InfobipNewWhatsAppMessageTrigger {

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newWhatsappMessage")
        .title("New WhatsApp Message")
        .description("Triggers when a new WhatsApp message is received.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            string(NUMBER)
                .label("Number")
                .description("Number to monitor for new WhatsApp messages.")
                .required(true),
            KEYWORD_PROPERTY,
            bool(SIMPLIFIED_OUTPUT)
                .label("Simplified Output")
                .description(
                    "Emit one event per received message carrying only the sender as conversationId, the text or " +
                        "caption as message, the messageId and the downloaded files as attachments, instead of " +
                        "Infobip's raw payload. Messages without text and files are ignored.")
                .defaultValue(false)
                .advancedOption(true),
            string(FALLBACK_TEMPLATE_NAME)
                .label("Reply Template")
                .description(
                    "Used by an AI agent channel: the approved template to reply with when the sender's last message " +
                        "is older than 24 hours. If its body has a placeholder, the placeholder is filled with the " +
                        "reply.")
                .required(false)
                .advancedOption(true),
            string(FALLBACK_TEMPLATE_LANGUAGE)
                .label("Reply Template Language")
                .description(
                    "Language code of the reply template, e.g. en or hr. When blank, the template's language is " +
                        "looked up by name.")
                .required(false)
                .advancedOption(true))
        .output()
        .agentRequest(
            agentRequest()
                .attachments(AgentChannelDefinition.ATTACHMENTS)
                .messageId(AgentChannelDefinition.MESSAGE_ID))
        .help("", "https://docs.bytechef.io/reference/components/infobip_v1#new-whatsapp-message")
        .webhookEnable(InfobipNewWhatsAppMessageTrigger::webhookEnable)
        .webhookDisable(InfobipNewWhatsAppMessageTrigger::webhookDisable)
        .webhookRequest(InfobipNewWhatsAppMessageTrigger::dynamicWebhookRequest);

    private InfobipNewWhatsAppMessageTrigger() {
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl,
        String workflowExecutionId, TriggerContext triggerContext) {

        return getWebhookEnableOutput(
            inputParameters.getRequiredString(NUMBER), "WHATSAPP", inputParameters.getString(KEYWORD), webhookUrl,
            triggerContext);
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext triggerContext) {

        unsubscribeWebhook(outputParameters.getRequiredString(CONFIGURATION_KEY), triggerContext);
    }

    protected static Object dynamicWebhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext triggerContext) {

        Object rawContent = body.getContent();

        registerInboundMessages(rawContent, triggerContext);

        if (!inputParameters.getBoolean(SIMPLIFIED_OUTPUT, false)) {
            return rawContent;
        }

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        if (!(content.get(RESULTS) instanceof List<?> results)) {
            return List.of();
        }

        List<Map<String, Object>> requests = new ArrayList<>();

        for (Object result : results) {
            if (!(result instanceof Map<?, ?> resultMap) || !(resultMap.get(MESSAGE) instanceof Map<?, ?> message)) {
                continue;
            }

            String text = InfobipWhatsAppMessageUtils.getText(message);

            if (text == null) {
                continue;
            }

            Map<String, Object> request = new HashMap<>();

            request.put(
                AgentChannelDefinition.ATTACHMENTS,
                InfobipWhatsAppMessageUtils.getAttachments(message, connectionParameters, triggerContext));
            request.put(AgentChannelDefinition.CONVERSATION_ID, resultMap.get(FROM));
            request.put(AgentChannelDefinition.MESSAGE, text);
            request.put(
                AgentChannelDefinition.MESSAGE_ID, Objects.requireNonNullElse(resultMap.get(MESSAGE_ID), ""));

            requests.add(request);
        }

        return requests;
    }

    private static void registerInboundMessages(@Nullable Object content, TriggerContext triggerContext) {
        if (!(content instanceof Map<?, ?> contentMap) || !(contentMap.get(RESULTS) instanceof List<?> results)) {
            return;
        }

        for (Object result : results) {
            if (result instanceof Map<?, ?> resultMap && resultMap.get(FROM) != null) {
                ReplyWindowUtils.registerInboundMessage(
                    ReplyWindowUtils.getConversationKey(resultMap.get(TO), resultMap.get(FROM)), triggerContext);
            }
        }
    }
}
