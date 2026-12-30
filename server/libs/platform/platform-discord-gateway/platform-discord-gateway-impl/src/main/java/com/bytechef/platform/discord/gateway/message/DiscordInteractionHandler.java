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

import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class DiscordInteractionHandler {

    private static final Logger log = LoggerFactory.getLogger(DiscordInteractionHandler.class);

    private final Supplier<@Nullable DiscordEventHandler> discordEventHandlerSupplier;
    private final DiscordRestClient discordRestClient;
    private final Executor executor;

    DiscordInteractionHandler(
        Supplier<@Nullable DiscordEventHandler> discordEventHandlerSupplier, DiscordRestClient discordRestClient,
        Executor executor) {

        this.discordEventHandlerSupplier = discordEventHandlerSupplier;
        this.discordRestClient = discordRestClient;
        this.executor = executor;
    }

    void handle(DiscordBotConnection discordBotConnection, Map<String, ?> interaction) {
        if (!discordBotConnection.startMessage()) {
            return;
        }

        DiscordBot discordBot = discordBotConnection.getDiscordBot();

        try {
            executor.execute(() -> {
                try {
                    answer(discordBot, interaction);
                } catch (RuntimeException exception) {
                    logFailure(discordBot, exception);
                } finally {
                    discordBotConnection.finishMessage();
                }
            });
        } catch (RuntimeException exception) {
            discordBotConnection.finishMessage();

            logFailure(discordBot, exception);
        }
    }

    private void answer(DiscordBot discordBot, Map<String, ?> interaction) {
        DiscordEventHandler discordEventHandler = discordEventHandlerSupplier.get();

        if (discordEventHandler == null || !(interaction.get("id") instanceof String interactionId) ||
            !(interaction.get("token") instanceof String interactionToken)) {

            return;
        }

        Map<String, Object> answer = discordEventHandler.onInteraction(discordBot, interaction);

        if (answer != null) {
            discordRestClient.answerInteraction(interactionId, interactionToken, answer);
        }
    }

    private static void logFailure(DiscordBot discordBot, RuntimeException exception) {
        log.warn(
            "Unable to answer a button press for Discord bot {}: {}", discordBot.botId(),
            DiscordRestException.describe(exception));
    }
}
