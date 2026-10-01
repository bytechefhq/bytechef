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

package com.bytechef.component.telegram.trigger;

import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.telegram.constant.TelegramConstants.CAPTION;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT;
import static com.bytechef.component.telegram.constant.TelegramConstants.ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.MESSAGE;
import static com.bytechef.component.telegram.constant.TelegramConstants.MESSAGE_OUTPUT_PROPERTIES;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT_MESSAGES_ONLY;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Monika Kušter
 */
public class TelegramNewMessageTrigger {

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description(
            "Trigger on new incoming message of any kind: text, photo, sticker, and so on. Incoming message has to " +
                "be in a group that your bot is member of.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            bool(TEXT_MESSAGES_ONLY)
                .label("Text Messages Only")
                .description(
                    "Ignore messages that carry neither text nor a caption, such as stickers. A message that has " +
                        "only a caption fires with the caption as its text.")
                .defaultValue(false)
                .advancedOption(true))
        .output(
            outputSchema(
                object()
                    .properties(
                        integer("update_id"),
                        object(MESSAGE)
                            .properties(MESSAGE_OUTPUT_PROPERTIES))))
        .agentRequest(
            agentRequest()
                .conversationId(MESSAGE + "." + CHAT + "." + ID)
                .message(MESSAGE + "." + TEXT))
        .webhookEnable(TelegramNewMessageTrigger::webhookEnable)
        .webhookDisable(TelegramNewMessageTrigger::webhookDisable)
        .webhookRequest(TelegramNewMessageTrigger::webhookRequest)
        .help("", "https://docs.bytechef.io/reference/components/telegram_v1#new-message");

    private TelegramNewMessageTrigger() {
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl,
        String workflowExecutionId, TriggerContext context) {

        context.http(http -> http.post("/setWebhook"))
            .body(Http.Body.of("url", webhookUrl, "allowed_updates", List.of("message")))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute();

        return new WebhookEnableOutput(null, null);
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext context) {

        context.http(http -> http.delete("/deleteWebhook"))
            .execute();
    }

    protected static Object webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        if (!inputParameters.getBoolean(TEXT_MESSAGES_ONLY, false)) {
            return body.getContent();
        }

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        if (!(content.get(MESSAGE) instanceof Map<?, ?> message)) {
            return List.of();
        }

        if (message.get(TEXT) instanceof String text && !text.isBlank()) {
            return List.of(content);
        }

        if (!(message.get(CAPTION) instanceof String caption) || caption.isBlank()) {
            return List.of();
        }

        Map<String, Object> textMessage = new HashMap<>();

        message.forEach((key, value) -> textMessage.put(String.valueOf(key), value));

        textMessage.put(TEXT, caption);

        Map<String, Object> textContent = new HashMap<>(content);

        textContent.put(MESSAGE, textMessage);

        return List.of(textContent);
    }
}
