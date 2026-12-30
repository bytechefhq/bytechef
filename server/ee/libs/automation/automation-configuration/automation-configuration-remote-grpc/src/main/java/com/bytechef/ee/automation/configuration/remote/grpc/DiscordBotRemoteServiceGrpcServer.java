/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import com.bytechef.ee.automation.configuration.remote.grpc.proto.DiscordBotRemoteServiceGrpc;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteDiscordBot;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteDiscordBots;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class DiscordBotRemoteServiceGrpcServer
    extends DiscordBotRemoteServiceGrpc.DiscordBotRemoteServiceImplBase {

    private final DiscordBotFacade discordBotFacade;

    @SuppressFBWarnings("EI")
    public DiscordBotRemoteServiceGrpcServer(DiscordBotFacade discordBotFacade) {
        this.discordBotFacade = discordBotFacade;
    }

    @Override
    public void getDiscordBots(Empty request, StreamObserver<RemoteDiscordBots> responseObserver) {
        DiscordBots discordBots = discordBotFacade.getDiscordBots();

        RemoteDiscordBots.Builder builder = RemoteDiscordBots.newBuilder()
            .addAllUnreadableTenantIds(discordBots.unreadableTenantIds());

        for (DiscordBot discordBot : discordBots.bots()) {
            builder.addBots(toProto(discordBot));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static RemoteDiscordBot toProto(DiscordBot discordBot) {
        RemoteDiscordBot.Builder builder = RemoteDiscordBot.newBuilder()
            .setTenantId(discordBot.tenantId())
            .setBotId(discordBot.botId())
            .setWorkflowExecutionId(discordBot.workflowExecutionId())
            .setConnectionId(discordBot.connectionId())
            .setAllowDirectMessages(discordBot.allowDirectMessages());

        if (discordBot.guildId() != null) {
            builder.setGuildId(discordBot.guildId());
        }

        return builder.build();
    }
}
