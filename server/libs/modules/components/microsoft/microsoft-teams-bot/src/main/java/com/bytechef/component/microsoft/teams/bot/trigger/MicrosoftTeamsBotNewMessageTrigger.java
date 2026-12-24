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

package com.bytechef.component.microsoft.teams.bot.trigger;

import static com.bytechef.component.definition.AgentChannelDefinition.ATTACHMENTS;
import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE;
import static com.bytechef.component.definition.Authorization.AUTHORIZATION;
import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.ACTIVITY_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.CHANNEL_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.CONVERSATION_TYPE;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.FROM_AAD_OBJECT_ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.FROM_NAME;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.ID;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.NAME;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.SERVICE_URL;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TEXT;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TYPE;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Invalid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.NotEndorsed;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Verification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotNewMessageTrigger {

    private static final String BOT_ID_PREFIX = "28:";
    private static final Pattern MENTION_PATTERN = Pattern.compile("<at\\b[^<>]*>([^<]*)</at>");
    private static final String MESSAGE_ACTIVITY_TYPE = "message";

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotNewMessageTrigger.class);

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description(
            "Triggers when a user writes to the bot in a Microsoft Teams chat or mentions it in a channel. Messages " +
                "from bots and messages without text are ignored.")
        .type(TriggerType.STATIC_WEBHOOK)
        .output(
            outputSchema(
                agentChannelRequest(
                    string(SERVICE_URL)
                        .description("Microsoft Teams address to send replies to."),
                    string(ACTIVITY_ID)
                        .description("ID of the message."),
                    string(FROM_AAD_OBJECT_ID)
                        .description("Microsoft Entra object ID of the user; empty when Teams does not send it."),
                    string(FROM_NAME)
                        .description("Name of the user."),
                    string(CONVERSATION_TYPE)
                        .description("Type of the conversation: personal, groupChat or channel."),
                    string(CHANNEL_ID)
                        .description("ID of the channel; empty outside a channel."))))
        .agentRequest(
            agentRequest()
                .threadId(SERVICE_URL))
        .webhookRequest(MicrosoftTeamsBotNewMessageTrigger::webhookRequest)
        .webhookValidateWithConnection(
            (inputParameters, connectionParameters, headers, parameters, body, method, context) -> webhookValidate(
                connectionParameters, headers, body, BotFrameworkTokenVerifier.getInstance()))
        .help("", "https://docs.bytechef.io/reference/components/microsoft-teams-bot_v1#new-message");

    private MicrosoftTeamsBotNewMessageTrigger() {
    }

    protected static List<Map<String, Object>> webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        Map<?, ?> activity = getActivity(body);

        Map<?, ?> conversation = getMap(activity, "conversation");
        Map<?, ?> from = getMap(activity, "from");
        String recipientId = getString(getMap(activity, "recipient"), ID);

        String conversationId = getString(conversation, ID);

        if (!isMessage(activity) || conversationId.isBlank() || !isPerson(from, recipientId)) {
            return List.of();
        }

        String message = getMessage(activity, recipientId);

        if (message.isEmpty()) {
            return List.of();
        }

        return List.of(
            Map.of(
                CONVERSATION_ID, conversationId,
                MESSAGE, message,
                ATTACHMENTS, List.of(),
                SERVICE_URL, getString(activity, SERVICE_URL),
                ACTIVITY_ID, getString(activity, ID),
                FROM_AAD_OBJECT_ID, getString(from, "aadObjectId"),
                FROM_NAME, getString(from, NAME),
                CONVERSATION_TYPE, getString(conversation, "conversationType"),
                CHANNEL_ID, getString(getMap(getMap(activity, "channelData"), "channel"), ID)));
    }

    static WebhookValidateResponse webhookValidate(
        @Nullable Parameters connectionParameters, HttpHeaders headers, @Nullable WebhookBody body,
        BotFrameworkTokenVerifier botFrameworkTokenVerifier) {

        String clientId = connectionParameters == null ? null : connectionParameters.getString(CLIENT_ID);

        if (StringUtils.isBlank(clientId)) {
            return reject(WebhookValidateResponse.unauthorized(), "The connection has no App ID");
        }

        List<String> authorizations = getAuthorizations(headers);

        if (authorizations.size() != 1) {
            return reject(
                WebhookValidateResponse.unauthorized(), "The request does not have exactly one Authorization header");
        }

        Map<?, ?> activity = getActivity(body);

        Verification verification = botFrameworkTokenVerifier.verify(
            authorizations.getFirst(), activity.get(SERVICE_URL) instanceof String serviceUrl ? serviceUrl : null,
            activity.get("channelId") instanceof String channelId ? channelId : null);

        return switch (verification) {
            case Invalid invalid -> reject(WebhookValidateResponse.unauthorized(), invalid.reason());
            case NotEndorsed notEndorsed -> reject(new WebhookValidateResponse(403), notEndorsed.reason());
            case Valid valid -> {
                if (!StringUtils.strip(clientId)
                    .equalsIgnoreCase(valid.audience())) {
                    yield reject(WebhookValidateResponse.unauthorized(), "The token is for another app");
                }

                yield isMessage(activity) ? WebhookValidateResponse.ok() : WebhookValidateResponse.ignore();
            }
        };
    }

    private static Map<?, ?> getActivity(@Nullable WebhookBody body) {
        return body != null && body.getContent() instanceof Map<?, ?> activity ? activity : Map.of();
    }

    private static List<String> getAuthorizations(HttpHeaders headers) {
        List<String> authorizations = new ArrayList<>();

        Map<String, List<String>> headerMap = headers.toMap();

        for (Map.Entry<String, List<String>> entry : headerMap.entrySet()) {
            if (AUTHORIZATION.equalsIgnoreCase(entry.getKey())) {
                authorizations.addAll(entry.getValue());
            }
        }

        return authorizations;
    }

    private static Map<?, ?> getMap(Map<?, ?> map, String key) {
        return map.get(key) instanceof Map<?, ?> value ? value : Map.of();
    }

    private static String getMessage(Map<?, ?> activity, String recipientId) {
        String text = getString(activity, TEXT);

        if (activity.get("entities") instanceof List<?> entities) {
            for (Object entity : entities) {
                if (entity instanceof Map<?, ?> mention && isMentionOf(mention, recipientId)) {
                    text = removeMention(text, mention);
                }
            }
        }

        Matcher matcher = MENTION_PATTERN.matcher(text);

        String message = StringEscapeUtils.unescapeHtml4(matcher.replaceAll("$1"));

        return StringUtils.strip(message.replace(' ', ' '));
    }

    private static String getString(Map<?, ?> map, String key) {
        return map.get(key) instanceof String value ? value : "";
    }

    private static boolean isMentionOf(Map<?, ?> mention, String id) {
        Map<?, ?> mentioned = getMap(mention, "mentioned");

        return "mention".equals(mention.get(TYPE)) && !id.isEmpty() && id.equals(mentioned.get(ID));
    }

    private static boolean isMessage(Map<?, ?> activity) {
        return MESSAGE_ACTIVITY_TYPE.equals(activity.get(TYPE));
    }

    private static boolean isPerson(Map<?, ?> from, String recipientId) {
        String fromId = getString(from, ID);

        return !fromId.isBlank() && !fromId.equals(recipientId) && !fromId.startsWith(BOT_ID_PREFIX) &&
            !"bot".equals(from.get("role"));
    }

    private static WebhookValidateResponse reject(WebhookValidateResponse webhookValidateResponse, String reason) {
        log.warn("Rejected a Microsoft Teams webhook call: {}", reason);

        return webhookValidateResponse;
    }

    private static String removeMention(String text, Map<?, ?> mention) {
        String mentionText = getString(mention, TEXT);

        if (!mentionText.isBlank() && text.contains(mentionText)) {
            return text.replace(mentionText, "");
        }

        String name = getString(getMap(mention, "mentioned"), NAME);

        Matcher matcher = MENTION_PATTERN.matcher(text);

        return matcher.replaceAll(
            matchResult -> name.equals(StringEscapeUtils.unescapeHtml4(matchResult.group(1)))
                ? "" : Matcher.quoteReplacement(matchResult.group()));
    }
}
