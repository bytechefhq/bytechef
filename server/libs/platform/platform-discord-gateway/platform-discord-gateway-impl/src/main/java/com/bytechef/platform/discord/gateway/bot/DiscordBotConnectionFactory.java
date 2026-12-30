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

package com.bytechef.platform.discord.gateway.bot;

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayConnection;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayTimings;
import com.bytechef.platform.discord.gateway.client.DiscordRestClient;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.http.HttpClient;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Supplier;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public class DiscordBotConnectionFactory {

    private static final String TOKEN = "token";

    private final ConnectionService connectionService;
    private final DiscordBotMessageListener discordBotMessageListener;
    private final DiscordGatewayTimings discordGatewayTimings;
    private final DiscordRestClient discordRestClient;
    private final Executor executor;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService scheduledExecutorService;

    @SuppressFBWarnings("EI")
    public DiscordBotConnectionFactory(
        ConnectionService connectionService, DiscordBotMessageListener discordBotMessageListener,
        DiscordGatewayTimings discordGatewayTimings, DiscordRestClient discordRestClient, Executor executor,
        HttpClient httpClient, ObjectMapper objectMapper, ScheduledExecutorService scheduledExecutorService) {

        this.connectionService = connectionService;
        this.discordBotMessageListener = discordBotMessageListener;
        this.discordGatewayTimings = discordGatewayTimings;
        this.discordRestClient = discordRestClient;
        this.executor = executor;
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.scheduledExecutorService = scheduledExecutorService;
    }

    public DiscordBotConnection create(DiscordBot discordBot) {
        Supplier<String> tokenSupplier = () -> TenantContext.callWithTenantId(
            discordBot.tenantId(), () -> getToken(discordBot.connectionId()));

        return new DiscordBotConnection(
            discordBot, discordBotMessageListener, tokenSupplier,
            discordGatewayListener -> new DiscordGatewayConnection(
                discordBot.botId(), tokenSupplier, discordRestClient, httpClient, objectMapper, executor,
                scheduledExecutorService, discordGatewayTimings, discordGatewayListener));
    }

    private String getToken(long connectionId) {
        Connection connection = connectionService.getConnection(connectionId);

        Map<String, ?> parameters = connection.getParameters();

        if (parameters.get(TOKEN) instanceof String token) {
            return token.strip();
        }

        throw new IllegalStateException("The Discord connection has no bot token");
    }
}
