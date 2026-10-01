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
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.slack.constant.SlackConstants.BOT_ID;
import static com.bytechef.component.slack.constant.SlackConstants.CHANNEL;
import static com.bytechef.component.slack.constant.SlackConstants.EVENT;
import static com.bytechef.component.slack.constant.SlackConstants.SUBTYPE;
import static com.bytechef.component.slack.constant.SlackConstants.TEXT;
import static com.bytechef.component.slack.constant.SlackConstants.TYPE;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public class SlackNewMessageTrigger {

    private static final String MESSAGE_EVENT_TYPE = "message";
    private static final Set<String> USER_CONTENT_SUBTYPES = Set.of("file_share", "thread_broadcast");

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description("Triggers when a user posts a message to a subscribed Slack channel. Events that are not " +
            "messages, system messages such as channel joins and messages carrying no text are ignored, as are " +
            "messages the bot itself posted, so an automation never responds to its own reply.")
        .type(TriggerType.STATIC_WEBHOOK)
        .output(outputSchema(agentChannelRequest()))
        .agentRequest(agentRequest().attachments(ATTACHMENTS))
        .webhookRequest(SlackNewMessageTrigger::webhookRequest)
        .webhookValidateOnEnable(SlackAnyEventTrigger::webhookValidateOnEnable)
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

        if (!(event.get(TEXT) instanceof String text) || text.isBlank()) {
            return List.of();
        }

        Map<String, Object> request = new HashMap<>();

        request.put(CONVERSATION_ID, event.get(CHANNEL));
        request.put(MESSAGE, text);
        request.put(ATTACHMENTS, List.of());

        return List.of(request);
    }
}
