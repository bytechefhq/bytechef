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
import static com.bytechef.component.definition.Authorization.ACCESS_TOKEN;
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
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.GET_MESSAGE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGES;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.SENDER_NUMBER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.whatsapp.util.WhatsAppUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Luka Ljubić
 */
public class WhatsAppNewIncomingMessageTrigger {

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("messageReceived")
        .title("Message Received")
        .description(
            "Triggers when you get a new text message from certain number. Status updates and messages without " +
                "text are ignored.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            string(SENDER_NUMBER)
                .label("Sender Number")
                .description("Type in the number from whom you want to trigger")
                .required(true))
        .output(outputSchema(agentChannelRequest()))
        .help("", "https://docs.bytechef.io/reference/components/whatsapp_v1#message-received")
        .agentRequest(agentRequest().attachments(ATTACHMENTS))
        .webhookDisable(WhatsAppNewIncomingMessageTrigger::webhookDisable)
        .webhookEnable(WhatsAppNewIncomingMessageTrigger::webhookEnable)
        .webhookRequest(WhatsAppNewIncomingMessageTrigger::webhookRequest);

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

        for (Object entry : getList(content, "entry")) {
            for (Object change : getList(entry, "changes")) {
                Object value = change instanceof Map<?, ?> changeMap ? changeMap.get("value") : null;

                for (Object message : getList(value, MESSAGES)) {
                    addRequest(requests, message);
                }
            }
        }

        return requests;
    }

    private static void addRequest(List<Map<String, Object>> requests, Object message) {
        if (!(message instanceof Map<?, ?> messageMap) || !(messageMap.get(TEXT) instanceof Map<?, ?> textMap)) {
            return;
        }

        if (!(textMap.get(BODY) instanceof String text) || text.isBlank()) {
            return;
        }

        Map<String, Object> request = new HashMap<>();

        request.put(ATTACHMENTS, List.of());
        request.put(CONVERSATION_ID, messageMap.get("from"));
        request.put(MESSAGE, text);

        requests.add(request);
    }

    private static List<?> getList(Object object, String key) {
        if (object instanceof Map<?, ?> map && map.get(key) instanceof List<?> list) {
            return list;
        }

        return List.of();
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl, String workflowExecutionId,
        TriggerContext context) {

        String server = WhatsAppUtils.getWhatsappServer(connectionParameters.getRequiredString(ACCESS_TOKEN), context);
        String url = "/webhooks";

        Map<?, ?> response = context
            .http(http -> http.post(url.formatted(server, inputParameters.getRequiredString(SENDER_NUMBER))))
            .body(
                Http.Body.of(
                    Map.of(
                        "url", webhookUrl,
                        "events", Map.of(GET_MESSAGE, true),
                        "sources", Map.of("api", true))))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (response.containsKey("errors")) {
            List<?> errors = (List<?>) response.get("errors");

            Map<?, ?> firstError = (Map<?, ?>) errors.getFirst();

            throw new IllegalStateException((String) firstError.get("message"));
        }

        return new WebhookEnableOutput(Map.of("id", response.get("id")), null);
    }

    public static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters, String s,
        TriggerContext context) {

        String url = "/webhooks";

        String server = WhatsAppUtils.getWhatsappServer(connectionParameters.getRequiredString(ACCESS_TOKEN), context);

        context.http(http -> http
            .delete(
                url.formatted(server, inputParameters.getRequiredString(SENDER_NUMBER), outputParameters.get("id"))))
            .execute();
    }
}
