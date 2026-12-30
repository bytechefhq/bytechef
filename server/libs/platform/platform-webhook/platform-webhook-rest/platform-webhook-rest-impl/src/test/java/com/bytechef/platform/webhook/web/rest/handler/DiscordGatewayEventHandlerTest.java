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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.webhook.web.rest.handler.DiscordInteractivityHandler.Response;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class DiscordGatewayEventHandlerTest {

    private static final DiscordBot DISCORD_BOT = new DiscordBot("tenant1", "42", "workflow", 1, null, true);

    private final DiscordInteractivityHandler discordInteractivityHandler = mock(DiscordInteractivityHandler.class);

    private final DiscordTypedAnswerHandler discordTypedAnswerHandler = mock(DiscordTypedAnswerHandler.class);

    private final DiscordGatewayEventHandler discordGatewayEventHandler = new DiscordGatewayEventHandler(
        discordInteractivityHandler, discordTypedAnswerHandler);

    @Test
    void testAPressIsHandledInTheTenantOfTheBot() {
        for (int type : new int[] {
            3, 5
        }) {
            Map<String, Object> interaction = Map.of("type", type);

            when(discordInteractivityHandler.handleVerified(interaction, "tenant1"))
                .thenReturn(new Response(200, Map.of("type", 6)));

            assertThat(discordGatewayEventHandler.onInteraction(DISCORD_BOT, interaction))
                .isEqualTo(Map.of("type", 6));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "ANSWERED, true", "PASSED_ON, false", "RETRY, true"
    })
    void testAMessageIsTakenUnlessItPassesOn(Result result, boolean taken) {
        DiscordTypedMessage discordTypedMessage = new DiscordTypedMessage(
            "500", "43", "7", "Ana", "Graz", null, false, false);

        when(discordTypedAnswerHandler.handle(DISCORD_BOT, discordTypedMessage)).thenReturn(result);

        assertThat(discordGatewayEventHandler.onMessage(DISCORD_BOT, discordTypedMessage)).isEqualTo(taken);
    }

    @Test
    void testOtherInteractionsAreNotAnswered() {
        for (Map<String, Object> interaction : List.<Map<String, Object>>of(
            Map.of(), Map.of("type", 1), Map.of("type", 2), Map.of("type", 4))) {
            assertThat(discordGatewayEventHandler.onInteraction(DISCORD_BOT, interaction)).isNull();
        }

        verifyNoInteractions(discordInteractivityHandler);
    }
}
