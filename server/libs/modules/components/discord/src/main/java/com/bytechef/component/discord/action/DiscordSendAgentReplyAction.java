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

package com.bytechef.component.discord.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.discord.constant.DiscordConstants.CHANNEL_ID;
import static com.bytechef.component.discord.constant.DiscordConstants.CONTENT;
import static com.bytechef.component.discord.constant.DiscordConstants.TEXT;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.messaging.commons.MessageUtils;
import com.bytechef.messaging.commons.RetryUtils;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class DiscordSendAgentReplyAction {

    private static final int MAX_TEXT_LENGTH = 2_000;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendAgentReply")
        .title("Send Reply")
        .description(
            "Answers in the conversation the bot was asked in. The answer never notifies the people or roles it names.")
        .properties(
            string(CHANNEL_ID)
                .label("Channel ID")
                .description("ID of the channel, thread or direct message to answer in.")
                .required(true),
            string(TEXT)
                .label("Text")
                .description("Text of the answer. A text longer than 2000 characters is sent in several messages.")
                .controlType(ControlType.TEXT_AREA)
                .required(true))
        .output(
            outputSchema(
                object()
                    .properties(
                        string("id")
                            .description("ID of the message."),
                        string("channel_id")
                            .description("ID of the channel the message was sent in."),
                        string(CONTENT)
                            .description("Contents of the message."))))
        .agentReply(
            agentReply()
                .conversationId(CHANNEL_ID)
                .message(TEXT))
        .perform(DiscordSendAgentReplyAction::perform)
        .help("", "https://docs.bytechef.io/reference/components/discord_v1#send-reply");

    private DiscordSendAgentReplyAction() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    public static Object perform(Parameters inputParameters, Parameters connectionParameters, Context context) {
        String channelId = inputParameters.getRequiredString(CHANNEL_ID);

        return MessageUtils.sendInParts(
            inputParameters.getRequiredString(TEXT), MAX_TEXT_LENGTH,
            text -> RetryUtils.executeWithRetry(() -> sendMessage(channelId, text, context)));
    }

    private static Map<String, Object> sendMessage(String channelId, String text, Context context) {
        return context.http(http -> http.post("/channels/" + channelId + "/messages"))
            .body(Http.Body.of(Map.of(CONTENT, text, "allowed_mentions", Map.of("parse", List.of()))))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }
}
