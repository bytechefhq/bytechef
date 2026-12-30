/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.remote.grpc.DiscordBotRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import io.grpc.Status;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteDiscordBotFacadeClientTest {

    private final DiscordBotFacade discordBotFacade = mock(DiscordBotFacade.class);

    private InProcessGrpc inProcessGrpc;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new DiscordBotRemoteServiceGrpcServer(discordBotFacade), List.of(), List.of());
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetDiscordBots() {
        DiscordBots discordBots = new DiscordBots(
            List.of(
                new DiscordBot("000001", "111", "execution-1", 7, "g1", true),
                new DiscordBot("000002", "222", "execution-2", 8, "g2", false)),
            Set.of("000003", "000004"));

        when(discordBotFacade.getDiscordBots()).thenReturn(discordBots);

        assertThat(createClient(Duration.ofSeconds(8)).getDiscordBots()).isEqualTo(discordBots);
    }

    @Test
    void testAMissingServerStaysMissing() {
        DiscordBots discordBots = new DiscordBots(
            List.of(new DiscordBot("public", "111", "execution-1", 7, null, true)), Set.of());

        when(discordBotFacade.getDiscordBots()).thenReturn(discordBots);

        assertThat(createClient(Duration.ofSeconds(8)).getDiscordBots()).isEqualTo(discordBots);
    }

    @Test
    void testAnEmptyListStaysEmpty() {
        DiscordBots discordBots = new DiscordBots(List.of(), Set.of());

        when(discordBotFacade.getDiscordBots()).thenReturn(discordBots);

        assertThat(createClient(Duration.ofSeconds(8)).getDiscordBots()).isEqualTo(discordBots);
    }

    @Test
    void testGivesUpAfterItsDeadline() {
        CountDownLatch countDownLatch = new CountDownLatch(1);

        when(discordBotFacade.getDiscordBots()).thenAnswer(invocation -> {
            assertThat(countDownLatch.await(10, TimeUnit.SECONDS)).isTrue();

            return new DiscordBots(List.of(), Set.of());
        });

        try {
            assertThatThrownBy(() -> createClient(Duration.ofMillis(100)).getDiscordBots())
                .satisfies(
                    throwable -> assertThat(Status.fromThrowable(throwable))
                        .extracting(Status::getCode)
                        .isEqualTo(Status.Code.DEADLINE_EXCEEDED));
        } finally {
            countDownLatch.countDown();
        }
    }

    private RemoteDiscordBotFacadeClient createClient(Duration deadline) {
        return new RemoteDiscordBotFacadeClient(new FixedGrpcChannels(inProcessGrpc.channel()), deadline);
    }
}
