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

package com.bytechef.component.discord.trigger;

import static com.bytechef.component.definition.AgentChannelDefinition.ATTACHMENTS;
import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.sampleOutput;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.discord.constant.DiscordConstants.ALLOW_DIRECT_MESSAGES;
import static com.bytechef.component.discord.constant.DiscordConstants.GUILD_ID;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.OptionsFunction;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.discord.util.DiscordUtils;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public class DiscordNewAgentMessageTrigger {

    private static final Set<String> ATTACHMENT_HOSTS = Set.of("cdn.discordapp.com", "media.discordapp.net");
    private static final int MAX_GUILD_COUNT = 2_500;
    private static final String MESSAGE_ID = "messageId";
    private static final String PERSON_ID = "personId";
    private static final String PERSON_NAME = "personName";
    private static final int UNAUTHORIZED = 401;

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newAgentMessage")
        .title("New Message to Bot")
        .description(
            "Triggers when someone sends the bot a direct message or mentions it in a server. A mention in a " +
                "channel starts a thread, and the conversation goes on there. Works once the workflow is published.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            string(GUILD_ID)
                .label("Server")
                .description("Answer only in this server. Leave it empty to answer in every server the bot is in.")
                .options((OptionsFunction<String>) DiscordUtils::getGuildIdOptions)
                .required(false),
            bool(ALLOW_DIRECT_MESSAGES)
                .label("Allow Direct Messages")
                .description("Answer direct messages too. Anyone who shares a server with the bot can send one.")
                .defaultValue(true)
                .required(false))
        .output(
            outputSchema(
                agentChannelRequest(
                    string(MESSAGE_ID)
                        .description("ID of the message."),
                    string(PERSON_ID)
                        .description("ID of the person who sent the message."),
                    string(PERSON_NAME)
                        .description("Name of the person who sent the message."),
                    string(GUILD_ID)
                        .description("ID of the server; absent in a direct message."))),
            sampleOutput(
                Map.of(
                    CONVERSATION_ID, "1310000000000000001",
                    MESSAGE, "What is the status of my order?",
                    ATTACHMENTS, List.of(),
                    MESSAGE_ID, "1310000000000000002",
                    PERSON_ID, "1310000000000000003",
                    PERSON_NAME, "Ana",
                    GUILD_ID, "1310000000000000004")))
        .agentRequest(
            agentRequest()
                .conversationId(CONVERSATION_ID)
                .message(MESSAGE)
                .attachments(ATTACHMENTS)
                .personId(PERSON_ID))
        .webhookEnable(DiscordNewAgentMessageTrigger::webhookEnable)
        .webhookValidate(DiscordNewAgentMessageTrigger::webhookValidate)
        .webhookRequest(DiscordNewAgentMessageTrigger::webhookRequest)
        .help("", "https://docs.bytechef.io/reference/components/discord_v1#new-message-to-bot");

    private DiscordNewAgentMessageTrigger() {
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl, String workflowExecutionId,
        TriggerContext context) {

        Map<String, Object> application = getApplication(context);

        if (application.get("approximate_guild_count") instanceof Number guildCount &&
            guildCount.intValue() >= MAX_GUILD_COUNT) {

            throw new ProviderException(
                "This Discord bot is in too many servers for ByteChef: Discord asks it to split its connection, and " +
                    "ByteChef does not support that.");
        }

        return new WebhookEnableOutput(Map.of(), null);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    protected static Map<String, Object> webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        Map<String, Object> request = new HashMap<>(body.getContent(new TypeReference<Map<String, Object>>() {}));

        List<Map<?, ?>> files = getFiles(request);

        String message = Objects.toString(request.get(MESSAGE), "");

        if (message.isBlank() && !files.isEmpty()) {
            Map<?, ?> file = files.getFirst();

            request.put(MESSAGE, AttachmentUtils.getPlaceholder("file", getString(file, "filename")));
        }

        request.put(ATTACHMENTS, download(files, context));

        return request;
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    protected static WebhookValidateResponse webhookValidate(
        Parameters inputParameters, HttpHeaders headers, HttpParameters parameters, WebhookBody body,
        WebhookMethod method, TriggerContext context) {

        return WebhookValidateResponse.unauthorized();
    }

    private static List<FileEntry> download(List<Map<?, ?>> files, TriggerContext context) {
        List<FileEntry> attachments = new ArrayList<>();

        for (Map<?, ?> file : files) {
            String url = getString(file, "url");

            if (url == null || AttachmentUtils.isTooLarge(file.get("size"))) {
                continue;
            }

            String mimeType = getString(file, "content_type");

            Optional<FileEntry> attachment = AttachmentUtils.download(
                new Attachment(
                    url, AttachmentUtils.getFilename(getString(file, "filename"), "file", mimeType), mimeType),
                ATTACHMENT_HOSTS::contains, false, context);

            attachment.ifPresent(attachments::add);
        }

        return attachments;
    }

    private static Map<String, Object> getApplication(TriggerContext context) {
        try {
            return context.http(http -> http.get("/applications/@me"))
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});
        } catch (ProviderException providerException) {
            if (Objects.equals(providerException.getStatusCode(), UNAUTHORIZED)) {
                throw new ProviderException(
                    UNAUTHORIZED, "Discord does not accept the bot token of this connection.", providerException);
            }

            throw providerException;
        }
    }

    private static List<Map<?, ?>> getFiles(Map<String, Object> request) {
        List<Map<?, ?>> files = new ArrayList<>();

        if (request.get(ATTACHMENTS) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> file) {
                    files.add(file);
                }
            }
        }

        return files;
    }

    private static String getString(Map<?, ?> file, String key) {
        return file.get(key) instanceof String string ? string : null;
    }
}
