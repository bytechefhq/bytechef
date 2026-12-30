/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.facade;

import com.bytechef.ee.automation.configuration.remote.grpc.proto.DiscordBotRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.DiscordBotRemoteServiceGrpc.DiscordBotRemoteServiceBlockingStub;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteDiscordBot;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteDiscordBots;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import com.google.protobuf.Empty;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteDiscordBotFacadeClient implements DiscordBotFacade {

    private static final String CONFIGURATION_APP = "configuration-app";
    private static final Duration DEADLINE = Duration.ofSeconds(8);

    private final Duration deadline;
    private final GrpcChannels grpcChannels;

    @Autowired
    public RemoteDiscordBotFacadeClient(GrpcChannels grpcChannels) {
        this(grpcChannels, DEADLINE);
    }

    RemoteDiscordBotFacadeClient(GrpcChannels grpcChannels, Duration deadline) {
        this.deadline = deadline;
        this.grpcChannels = grpcChannels;
    }

    @Override
    public DiscordBots getDiscordBots() {
        DiscordBotRemoteServiceBlockingStub stub = DiscordBotRemoteServiceGrpc
            .newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP))
            .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS);

        RemoteDiscordBots remoteDiscordBots = stub.getDiscordBots(Empty.getDefaultInstance());

        List<RemoteDiscordBot> botsList = remoteDiscordBots.getBotsList();

        return new DiscordBots(
            botsList.stream()
                .map(RemoteDiscordBotFacadeClient::toDiscordBot)
                .toList(),
            Set.copyOf(remoteDiscordBots.getUnreadableTenantIdsList()));
    }

    private static DiscordBot toDiscordBot(RemoteDiscordBot remoteDiscordBot) {
        return new DiscordBot(
            remoteDiscordBot.getTenantId(), remoteDiscordBot.getBotId(), remoteDiscordBot.getWorkflowExecutionId(),
            remoteDiscordBot.getConnectionId(), remoteDiscordBot.hasGuildId() ? remoteDiscordBot.getGuildId() : null,
            remoteDiscordBot.getAllowDirectMessages());
    }
}
