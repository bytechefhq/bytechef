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

package com.bytechef.component.rocketchat.trigger;

import static com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.BOT;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.CHANNEL_ID;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.ID;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.NAME;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.TEXT;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.USERNAME;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.USER_ID;
import static com.bytechef.component.rocketchat.constant.RocketchatConstants.X_USER_ID;

import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * @author Marija Horvat
 */
public class RocketchatNewMessageTrigger {

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description(
            "Trigger off whenever a new message is posted to any public channel, private group or direct messages. " +
                "Messages posted by bots or by the connection's own user are ignored, so an automation never " +
                "responds to its own reply.")
        .help("", "https://docs.bytechef.io/reference/components/rocketchat_v1#new-message")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .output()
        .agentRequest(
            agentRequest()
                .conversationId(CHANNEL_ID)
                .message(TEXT))
        .webhookDisable(RocketchatNewMessageTrigger::webhookDisable)
        .webhookEnable(RocketchatNewMessageTrigger::webhookEnable)
        .webhookRequest(RocketchatNewMessageTrigger::webhookRequest);

    private RocketchatNewMessageTrigger() {
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl,
        String workflowExecutionId, TriggerContext context) {

        Map<String, ?> body = context.http(http -> http.post("/integrations.create"))
            .body(
                Body.of(
                    "type", "webhook-outgoing",
                    USERNAME, "rocket.cat",
                    "channel", "all_public_channels, all_private_groups, all_direct_messages",
                    "event", "sendMessage",
                    "urls", List.of(webhookUrl),
                    "enabled", true,
                    NAME, "Message Sent Trigger",
                    "scriptEnabled", false))
            .configuration(responseType(ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (body.get("integration") instanceof Map<?, ?> integration) {
            return new WebhookEnableOutput(Map.of(ID, (String) integration.get("_id")), null);
        }

        return null;
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext context) {

        context.http(http -> http.post("/integrations.remove"))
            .body(
                Body.of(
                    "integrationId", outputParameters.getRequiredString(ID),
                    "type", "webhook-outgoing"))
            .execute();
    }

    protected static Object webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        Object bot = content.get(BOT);

        if (bot != null && !Boolean.FALSE.equals(bot)) {
            return List.of();
        }

        Object userId = content.get(USER_ID);

        if (userId != null && Objects.equals(userId, connectionParameters.getString(X_USER_ID))) {
            return List.of();
        }

        return content;
    }
}
