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

package com.bytechef.component.slack.trigger;

import static com.bytechef.component.definition.AgentChannelDefinition.ATTACHMENTS;
import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE;
import static com.bytechef.component.definition.AgentChannelDefinition.THREAD_ID;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.slack.constant.SlackConstants.BOT_ID;
import static com.bytechef.component.slack.constant.SlackConstants.CHANNEL;
import static com.bytechef.component.slack.constant.SlackConstants.EVENT;
import static com.bytechef.component.slack.constant.SlackConstants.NAME;
import static com.bytechef.component.slack.constant.SlackConstants.SUBTYPE;
import static com.bytechef.component.slack.constant.SlackConstants.TEXT;
import static com.bytechef.component.slack.constant.SlackConstants.THREAD_TS;
import static com.bytechef.component.slack.constant.SlackConstants.TYPE;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.slack.util.SlackFileUtils;
import com.bytechef.component.slack.util.SlackWebhookUtils;
import com.bytechef.messaging.commons.AttachmentUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class SlackNewMessageTrigger {

    private static final String MESSAGE_EVENT_TYPE = "message";
    private static final String USER = "user";
    private static final Set<String> USER_CONTENT_SUBTYPES = Set.of("file_share", "thread_broadcast");
    private static final String USER_ID = "userId";

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description("Triggers when a user posts a message to a subscribed Slack channel. Events that are not " +
            "messages, system messages such as channel joins and messages carrying neither text nor a file are " +
            "ignored, as are messages the bot itself posted, so an automation never responds to its own reply.")
        .type(TriggerType.STATIC_WEBHOOK)
        .output(
            outputSchema(
                agentChannelRequest(
                    string(THREAD_ID)
                        .description("Timestamp of the thread the message was posted to; empty outside a thread."),
                    string(USER_ID)
                        .description("ID of the user who posted the message; empty when Slack does not name one."))))
        .agentRequest(
            agentRequest()
                .attachments(ATTACHMENTS)
                .threadId(THREAD_ID)
                .personId(USER_ID))
        .webhookDeliveryId(WebhookDeliveryId.bodyProperty("event_id"))
        .webhookRequest(SlackNewMessageTrigger::webhookRequest)
        .webhookValidateOnEnable(SlackAnyEventTrigger::webhookValidateOnEnable)
        .webhookValidateWithConnection(SlackWebhookUtils::validate)
        .help("", "https://docs.bytechef.io/reference/components/slack_v1#new-message");

    private SlackNewMessageTrigger() {
    }

    protected static List<Map<String, Object>> webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        if (!(content.get(EVENT) instanceof Map<?, ?> event)) {
            return List.of();
        }

        if (event.get(BOT_ID) != null) {
            return List.of();
        }

        Object subtype = event.get(SUBTYPE);

        if (subtype != null && !USER_CONTENT_SUBTYPES.contains(subtype)) {
            return List.of();
        }

        if (!Objects.equals(event.get(TYPE), MESSAGE_EVENT_TYPE)) {
            return List.of();
        }

        List<Map<?, ?>> files = SlackFileUtils.getFiles(event);

        String text = getText(event, files);

        if (text == null) {
            return List.of();
        }

        Map<String, Object> request = new HashMap<>();

        request.put(CONVERSATION_ID, event.get(CHANNEL));
        request.put(MESSAGE, text);
        request.put(ATTACHMENTS, SlackFileUtils.download(files, context));
        request.put(THREAD_ID, event.get(THREAD_TS) instanceof String threadTs ? threadTs : "");
        request.put(USER_ID, event.get(USER) instanceof String userId ? userId : "");

        return List.of(request);
    }

    private static @Nullable String getText(Map<?, ?> event, List<Map<?, ?>> files) {
        if (event.get(TEXT) instanceof String text && !text.isBlank()) {
            return text;
        }

        if (files.isEmpty()) {
            return null;
        }

        Map<?, ?> file = files.getFirst();

        return AttachmentUtils.getPlaceholder("file", file.get(NAME) instanceof String name ? name : null);
    }
}
