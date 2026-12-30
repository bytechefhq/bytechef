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
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class DiscordThreadOwners {

    private static final Logger log = LoggerFactory.getLogger(DiscordThreadOwners.class);
    private static final int MAX_SIZE = 10_000;

    private final DiscordRestClient discordRestClient;
    private final Cache<String, String> ownerIds = Caffeine.newBuilder()
        .maximumSize(MAX_SIZE)
        .expireAfterWrite(Duration.ofDays(1))
        .build();

    private final Cache<String, Boolean> threads = Caffeine.newBuilder()
        .maximumSize(MAX_SIZE)
        .expireAfterWrite(Duration.ofDays(1))
        .build();

    DiscordThreadOwners(DiscordRestClient discordRestClient) {
        this.discordRestClient = discordRestClient;
    }

    boolean isOwner(DiscordBotConnection discordBotConnection, String channelId) {
        String ownerId = ownerIds.getIfPresent(channelId);

        if (ownerId == null) {
            try {
                ownerId = discordRestClient.getOwnerId(discordBotConnection.getToken(), channelId);
            } catch (DiscordRestException exception) {
                if (exception.isRefused()) {
                    DiscordBot discordBot = discordBotConnection.getDiscordBot();

                    log.info(
                        "Discord bot {} cannot read a thread, so it leaves its messages alone: {}", discordBot.botId(),
                        DiscordRestException.describe(exception));

                    return false;
                }

                throw exception;
            }

            if (ownerId == null) {
                return false;
            }

            ownerIds.put(channelId, ownerId);
        }

        return ownerId.equals(discordBotConnection.getBotUserId());
    }

    boolean isThread(DiscordBotConnection discordBotConnection, String channelId) {
        Boolean thread = threads.getIfPresent(channelId);

        if (thread == null) {
            try {
                thread = DiscordMessageFilter.isThread(
                    discordRestClient.getChannelType(discordBotConnection.getToken(), channelId));
            } catch (DiscordRestException exception) {
                if (exception.isRefused()) {
                    DiscordBot discordBot = discordBotConnection.getDiscordBot();

                    log.info(
                        "Discord bot {} cannot read the type of a channel, so it is not handled as a thread: {}",
                        discordBot.botId(), DiscordRestException.describe(exception));

                    return false;
                }

                throw exception;
            }

            threads.put(channelId, thread);
        }

        return thread;
    }
}
