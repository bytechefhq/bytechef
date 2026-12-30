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

package com.bytechef.platform.discord.gateway.message;

import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.bot.DiscordBotMessageListener;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import com.bytechef.platform.discord.gateway.message.DiscordMessage.Place;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public class DiscordMessageHandler implements DiscordBotMessageListener {

    private static final Logger log = LoggerFactory.getLogger(DiscordMessageHandler.class);
    private static final String MIME_TYPE = "application/json";

    private final DiscordConversationQueue discordConversationQueue;
    private final Supplier<@Nullable DiscordEventHandler> discordEventHandlerSupplier;
    private final DiscordInteractionHandler discordInteractionHandler;
    private final DiscordMessageRetry discordMessageRetry;
    private final DiscordRestClient discordRestClient;
    private final DiscordThreadOwners discordThreadOwners;
    private final ObjectMapper objectMapper;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;

    @SuppressFBWarnings("EI")
    public DiscordMessageHandler(
        DiscordConversationQueue discordConversationQueue, DiscordMessageRetry discordMessageRetry,
        DiscordRestClient discordRestClient, Supplier<@Nullable DiscordEventHandler> discordEventHandlerSupplier,
        Executor executor, ObjectMapper objectMapper, WebhookWorkflowExecutor webhookWorkflowExecutor) {

        this.discordConversationQueue = discordConversationQueue;
        this.discordEventHandlerSupplier = discordEventHandlerSupplier;
        this.discordInteractionHandler = new DiscordInteractionHandler(
            discordEventHandlerSupplier, discordRestClient, executor);
        this.discordMessageRetry = discordMessageRetry;
        this.discordRestClient = discordRestClient;
        this.discordThreadOwners = new DiscordThreadOwners(discordRestClient);
        this.objectMapper = objectMapper;
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
    }

    @Override
    public void onInteraction(DiscordBotConnection discordBotConnection, Map<String, ?> interaction) {
        discordInteractionHandler.handle(discordBotConnection, interaction);
    }

    @Override
    public void onMessage(DiscordBotConnection discordBotConnection, Map<String, ?> message) {
        Optional<DiscordMessage> discordMessageOptional = DiscordMessageFilter.filter(discordBotConnection, message);

        if (discordMessageOptional.isEmpty() || !discordBotConnection.startMessage()) {
            return;
        }

        DiscordBot discordBot = discordBotConnection.getDiscordBot();
        DiscordMessage discordMessage = discordMessageOptional.get();
        long receivedNanoTime = discordMessageRetry.getNanoTime();

        try {
            discordConversationQueue.add(
                discordBot.botId() + ":" + discordMessage.channelId(),
                () -> handle(new RunStart(discordBot, discordBotConnection, discordMessage, receivedNanoTime)));
        } catch (RuntimeException exception) {
            discordBotConnection.finishMessage();

            log.error(
                "Unable to take a message to Discord bot {}, so nobody answers it: {}", discordBot.botId(),
                DiscordRestException.describe(exception));
        }
    }

    private void handle(RunStart runStart) {
        try {
            discordMessageRetry.run(runStart, runStart.receivedNanoTime);
        } catch (RuntimeException exception) {
            log.error(
                "Unable to start the workflow of Discord bot {} for a message, so nobody answers it: {}",
                runStart.discordBot.botId(), DiscordRestException.describe(exception));
        } finally {
            runStart.discordBotConnection.finishMessage();
        }
    }

    private WebhookRequest toWebhookRequest(DiscordMessage discordMessage, String conversationId) {
        Map<String, Object> content = new HashMap<>();

        content.put("attachments", discordMessage.files());
        content.put("conversationId", conversationId);
        content.put("message", discordMessage.text());
        content.put("messageId", discordMessage.id());
        content.put("personId", discordMessage.personId());
        content.put("personName", discordMessage.personName());

        if (discordMessage.guildId() != null) {
            content.put("guildId", discordMessage.guildId());
        }

        WebhookBodyImpl webhookBody = new WebhookBodyImpl(
            content, ContentType.JSON, MIME_TYPE, objectMapper.writeValueAsString(content));

        WebhookRequest webhookRequest = new WebhookRequest(
            Map.of("content-type", List.of(MIME_TYPE)), Map.of(), webhookBody, WebhookMethod.POST);

        return webhookRequest.asValidated();
    }

    private final class RunStart implements Runnable {

        private @Nullable String conversationId;
        private final DiscordBot discordBot;
        private final DiscordBotConnection discordBotConnection;
        private final DiscordMessage discordMessage;
        private boolean passedOn;
        private final long receivedNanoTime;

        private RunStart(
            DiscordBot discordBot, DiscordBotConnection discordBotConnection, DiscordMessage discordMessage,
            long receivedNanoTime) {

            this.discordBot = discordBot;
            this.discordBotConnection = discordBotConnection;
            this.discordMessage = discordMessage;
            this.receivedNanoTime = receivedNanoTime;
        }

        @Override
        public void run() {
            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.parse(discordBot.workflowExecutionId());

            Place place = getPlace();

            boolean forBot = isForBot(place);

            if (!forBot && !discordMessage.repliesToBot()) {
                return;
            }

            if (isWorkflowDisabled(workflowExecutionId)) {
                log.info(
                    "A message to Discord bot {} is not answered, because its workflow is switched off",
                    discordBot.botId());

                return;
            }

            if (isAnswer(place) || !forBot) {
                return;
            }

            if (conversationId == null) {
                conversationId = getConversationId(place);
            }

            WebhookRequest webhookRequest = toWebhookRequest(discordMessage, conversationId);

            TenantContext.runWithTenantId(
                discordBot.tenantId(), () -> webhookWorkflowExecutor.executeAsync(workflowExecutionId, webhookRequest));
        }

        private String getConversationId(Place place) {
            if (place != Place.CHANNEL) {
                return discordMessage.channelId();
            }

            try {
                return discordRestClient.createThread(
                    discordBotConnection.getToken(), discordMessage.channelId(), discordMessage.id(),
                    DiscordThreadName.of(discordMessage));
            } catch (DiscordRestException exception) {
                if (exception.isRefused()) {
                    log.info(
                        "Discord bot {} cannot create a thread (status {}, code {}), so it answers in the channel",
                        discordBot.botId(), exception.getStatus(), exception.getCode());

                    return discordMessage.channelId();
                }

                throw exception;
            }
        }

        private Place getPlace() {
            if (discordMessage.place() != Place.UNKNOWN) {
                return discordMessage.place();
            }

            return discordThreadOwners.isThread(discordBotConnection, discordMessage.channelId())
                ? Place.THREAD : Place.CHANNEL;
        }

        private boolean isAnswer(Place place) {
            String text = discordMessage.text();
            List<Map<String, Object>> files = discordMessage.files();

            if (passedOn || text.isEmpty() || !files.isEmpty()) {
                return false;
            }

            DiscordEventHandler discordEventHandler = discordEventHandlerSupplier.get();

            boolean taken = discordEventHandler != null && offer(discordEventHandler, place);

            passedOn = !taken;

            return taken;
        }

        private boolean offer(DiscordEventHandler discordEventHandler, Place place) {
            try {
                return discordEventHandler.onMessage(
                    discordBot,
                    new DiscordTypedMessage(
                        discordMessage.channelId(), discordMessage.id(), discordMessage.personId(),
                        discordMessage.personName(), discordMessage.text(), discordMessage.repliedMessageId(),
                        discordMessage.repliesToBot(), place == Place.CHANNEL));
            } catch (RuntimeException exception) {
                log.warn(
                    "Unable to check whether a message to Discord bot {} answers a question: {}", discordBot.botId(),
                    DiscordRestException.describe(exception));

                return false;
            }
        }

        private boolean isForBot(Place place) {
            return discordMessage.botMentioned() || place == Place.DIRECT_MESSAGE ||
                (place == Place.THREAD &&
                    discordThreadOwners.isOwner(discordBotConnection, discordMessage.channelId()));
        }

        private boolean isWorkflowDisabled(WorkflowExecutionId workflowExecutionId) {
            return TenantContext.callWithTenantId(
                discordBot.tenantId(), () -> {
                    try {
                        return webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId);
                    } catch (IllegalArgumentException | NoSuchElementException exception) {
                        log.warn(
                            "The workflow of Discord bot {} cannot be found: {}", discordBot.botId(),
                            DiscordRestException.describe(exception));

                        return true;
                    }
                });
        }
    }
}
