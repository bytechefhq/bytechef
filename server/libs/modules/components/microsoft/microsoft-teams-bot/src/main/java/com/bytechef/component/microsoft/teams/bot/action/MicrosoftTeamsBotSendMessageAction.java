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

package com.bytechef.component.microsoft.teams.bot.action;

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.REPLY_TO_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.SERVICE_URL;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TEXT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TEXT_FORMAT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPE;

import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.microsoft.teams.bot.util.MicrosoftTeamsBotUtils;
import com.bytechef.messaging.commons.MessageUtils;
import com.bytechef.messaging.commons.RetryUtils;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotSendMessageAction {

    private static final int MAX_TEXT_LENGTH = 40_000;

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("sendMessage")
        .title("Send Message")
        .description("Sends a message to a Microsoft Teams conversation as the bot.")
        .properties(
            string(SERVICE_URL)
                .label("Service URL")
                .description(
                    "The Microsoft Teams address of the conversation, as the New Message trigger returns it, for " +
                        "example https://smba.trafficmanager.net/emea/.")
                .required(true),
            string(CONVERSATION_ID)
                .label("Conversation ID")
                .description(
                    "The conversation to send the message to, as the New Message trigger returns it. In a channel, " +
                        "the ID names the thread, too.")
                .required(true),
            string(REPLY_TO_ID)
                .label("Reply To ID")
                .description("The ID of the message to reply to.")
                .required(false),
            string(TEXT)
                .label("Text")
                .description(
                    "The text of the message. Markdown is supported. A text longer than 40,000 characters is sent " +
                        "in several messages.")
                .controlType(ControlType.TEXT_AREA)
                .required(true))
        .output(
            outputSchema(
                object()
                    .properties(
                        string(ID)
                            .description("ID of the message that was sent."))))
        .agentReply(
            agentReply()
                .conversationId(CONVERSATION_ID)
                .message(TEXT)
                .threadId(SERVICE_URL))
        .perform(MicrosoftTeamsBotSendMessageAction::perform)
        .help("", "https://docs.bytechef.io/reference/components/microsoft-teams-bot_v1#send-message");

    private MicrosoftTeamsBotSendMessageAction() {
    }

    public static Object perform(Parameters inputParameters, Parameters connectionParameters, Context context) {
        String activitiesUrl = MicrosoftTeamsBotUtils.getActivitiesUrl(
            inputParameters.getRequiredString(SERVICE_URL), inputParameters.getRequiredString(CONVERSATION_ID),
            inputParameters.getString(REPLY_TO_ID));

        return MessageUtils.sendInParts(
            inputParameters.getRequiredString(TEXT), MAX_TEXT_LENGTH,
            text -> RetryUtils.executeWithRetry(
                () -> MicrosoftTeamsBotUtils.executeWithToken(
                    () -> sendMessage(activitiesUrl, text, context), connectionParameters)));
    }

    private static Object sendMessage(String activitiesUrl, String text, Context context) {
        return context.http(http -> http.post(activitiesUrl))
            .body(Http.Body.of(TYPE, "message", TEXT_FORMAT, "extendedmarkdown", TEXT, text))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody();
    }
}
