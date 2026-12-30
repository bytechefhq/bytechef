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

package com.bytechef.platform.webhook.web.rest.handler;

import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class DiscordGatewayEventHandler implements DiscordEventHandler {

    private static final Set<Integer> PRESS_TYPES = Set.of(3, 5);

    private final DiscordInteractivityHandler discordInteractivityHandler;
    private final DiscordTypedAnswerHandler discordTypedAnswerHandler;

    @SuppressFBWarnings("EI")
    public DiscordGatewayEventHandler(
        DiscordInteractivityHandler discordInteractivityHandler, DiscordTypedAnswerHandler discordTypedAnswerHandler) {

        this.discordInteractivityHandler = discordInteractivityHandler;
        this.discordTypedAnswerHandler = discordTypedAnswerHandler;
    }

    @Override
    public @Nullable Map<String, Object> onInteraction(DiscordBot discordBot, Map<String, ?> interaction) {
        if (!(interaction.get("type") instanceof Integer type) || !PRESS_TYPES.contains(type)) {
            return null;
        }

        DiscordInteractivityHandler.Response response = discordInteractivityHandler.handleVerified(
            interaction, discordBot.tenantId());

        return response.body();
    }

    @Override
    public boolean onMessage(DiscordBot discordBot, DiscordTypedMessage discordTypedMessage) {
        Result result = discordTypedAnswerHandler.handle(discordBot, discordTypedMessage);

        return result.isFinal();
    }
}
