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

package com.bytechef.platform.discord.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.message.broker.config.MessageBrokerConfigurer;
import com.bytechef.message.broker.config.MessageBrokerListenerRegistrar;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.discord.gateway.event.DiscordBotsChangedEvent;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManager;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManagerTimings;
import com.bytechef.platform.discord.gateway.message.route.DiscordBotMessageRoute;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class DiscordGatewayConfigurationTest {

    private final DiscordGatewayConfiguration discordGatewayConfiguration = new DiscordGatewayConfiguration();

    @Test
    void testTheHolderIsGoneBeforeItsClaimRunsOut() {
        DiscordBotManagerTimings discordBotManagerTimings = DiscordBotManagerTimings.createDefault();

        Duration closedAfter = discordBotManagerTimings.claimDeadline()
            .plus(discordBotManagerTimings.deadlineCheckInterval());

        assertThat(closedAfter).isLessThan(DiscordGatewayConfiguration.CLAIM_TIME_TO_LIVE);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTheChangedEventReachesTheManager() throws Exception {
        DiscordBotManager discordBotManager = mock(DiscordBotManager.class);
        MessageBrokerListenerRegistrar<Object> messageBrokerListenerRegistrar = mock(
            MessageBrokerListenerRegistrar.class);

        MessageBrokerConfigurer<Object> messageBrokerConfigurer =
            (MessageBrokerConfigurer<Object>) discordGatewayConfiguration.discordBotMessageBrokerConfigurer(
                discordBotManager);

        messageBrokerConfigurer.configure(new Object(), messageBrokerListenerRegistrar);

        ArgumentCaptor<String> methodNameCaptor = ArgumentCaptor.forClass(String.class);

        verify(messageBrokerListenerRegistrar).registerListenerEndpoint(
            any(), eq(DiscordBotMessageRoute.DISCORD_BOTS_CHANGED), eq(1), eq(discordBotManager),
            methodNameCaptor.capture());

        assertThat(
            DiscordBotManager.class.getMethod(methodNameCaptor.getValue(), DiscordBotsChangedEvent.class)).isNotNull();
    }

    @Test
    void testTheChangedEventGoesToEveryServer() {
        JsonMapper jsonMapper = JsonMapper.builder()
            .build();

        String json = jsonMapper.writeValueAsString(new DiscordBotsChangedEvent());

        DiscordBotsChangedEvent discordBotsChangedEvent = jsonMapper.readValue(json, DiscordBotsChangedEvent.class);

        assertThat(discordBotsChangedEvent.getRoute()).isEqualTo(DiscordBotMessageRoute.DISCORD_BOTS_CHANGED);
        assertThat(DiscordBotMessageRoute.DISCORD_BOTS_CHANGED.getExchange()).isEqualTo(MessageRoute.Exchange.CONTROL);
    }
}
