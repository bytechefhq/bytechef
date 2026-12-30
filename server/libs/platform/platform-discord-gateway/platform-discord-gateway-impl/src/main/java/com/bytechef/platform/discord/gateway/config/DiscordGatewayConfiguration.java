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

import com.bytechef.cache.SharedCaches;
import com.bytechef.message.broker.config.MessageBrokerConfigurer;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnectionFactory;
import com.bytechef.platform.discord.gateway.claim.DiscordBotClaims;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayTimings;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import com.bytechef.platform.discord.gateway.handler.DiscordEventHandler;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManager;
import com.bytechef.platform.discord.gateway.manager.DiscordBotManagerTimings;
import com.bytechef.platform.discord.gateway.message.DiscordConversationQueue;
import com.bytechef.platform.discord.gateway.message.DiscordMessageHandler;
import com.bytechef.platform.discord.gateway.message.DiscordMessageRetry;
import com.bytechef.platform.discord.gateway.message.route.DiscordBotMessageRoute;
import com.bytechef.platform.webhook.annotation.ConditionalOnWebhook;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnWebhook
public class DiscordGatewayConfiguration {

    static final String CLAIMS_CACHE_NAME = "com.bytechef.platform.discord.gateway.claim.DiscordBotClaims.claims";
    static final Duration CLAIM_TIME_TO_LIVE = Duration.ofSeconds(30);

    @Bean
    DiscordBotManager discordBotManager(
        CacheManager cacheManager, ConnectionService connectionService, DiscordBotFacade discordBotFacade,
        ObjectProvider<DiscordEventHandler> discordEventHandlerObjectProvider,
        @Qualifier("discordGatewayExecutor") Executor discordGatewayExecutor, ObjectMapper objectMapper,
        WebhookWorkflowExecutor webhookWorkflowExecutor) {

        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        UUID serverId = UUID.randomUUID();
        ScheduledExecutorService timerScheduledExecutorService = createScheduledExecutorService("discord-timer");

        DiscordRestClient discordRestClient = new DiscordRestClient(
            DiscordRestClient.BASE_URI, httpClient, objectMapper);

        DiscordMessageHandler discordMessageHandler = new DiscordMessageHandler(
            new DiscordConversationQueue(discordGatewayExecutor), new DiscordMessageRetry(), discordRestClient,
            discordEventHandlerObjectProvider::getIfAvailable, discordGatewayExecutor, objectMapper,
            webhookWorkflowExecutor);

        DiscordBotConnectionFactory discordBotConnectionFactory = new DiscordBotConnectionFactory(
            connectionService, discordMessageHandler, DiscordGatewayTimings.createDefault(), discordRestClient,
            discordGatewayExecutor, httpClient, objectMapper, timerScheduledExecutorService);

        return new DiscordBotManager(
            new DiscordBotClaims(cacheManager, CLAIMS_CACHE_NAME, serverId.toString()), discordBotConnectionFactory,
            discordBotFacade, DiscordBotManagerTimings.createDefault(), discordGatewayExecutor,
            createScheduledExecutorService("discord-claims"), timerScheduledExecutorService);
    }

    @Bean
    MessageBrokerConfigurer<?> discordBotMessageBrokerConfigurer(DiscordBotManager discordBotManager) {
        return (listenerEndpointRegistrar, messageBrokerListenerRegistrar) -> messageBrokerListenerRegistrar
            .registerListenerEndpoint(
                listenerEndpointRegistrar, DiscordBotMessageRoute.DISCORD_BOTS_CHANGED, 1, discordBotManager,
                "onDiscordBotsChangedEvent");
    }

    @Bean
    SharedCaches discordBotClaimsSharedCaches() {
        return SharedCaches.of(CLAIMS_CACHE_NAME)
            .withTimeToLive(CLAIMS_CACHE_NAME, CLAIM_TIME_TO_LIVE);
    }

    private static ScheduledExecutorService createScheduledExecutorService(String threadName) {
        return Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform()
                .daemon()
                .name(threadName)
                .factory());
    }
}
