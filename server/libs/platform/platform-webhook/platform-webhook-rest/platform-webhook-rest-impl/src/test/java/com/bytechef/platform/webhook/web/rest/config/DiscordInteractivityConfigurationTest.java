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

package com.bytechef.platform.webhook.web.rest.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.DiscordTypedAnswerHandler;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
class DiscordInteractivityConfigurationTest {

    @Test
    void testATypedAnswerIsTriedEverySecondForAMinute() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        DiscordInteractivityConfiguration discordInteractivityConfiguration = new DiscordInteractivityConfiguration();

        DiscordTypedAnswerHandler discordTypedAnswerHandler =
            discordInteractivityConfiguration.discordTypedAnswerHandler(
                mock(ConnectionService.class), mock(JobResumeFacade.class), mock(JobService.class),
                mock(OpenQuestionService.class), beanFactory.getBeanProvider(ApprovalTokens.class));

        assertThat(discordTypedAnswerHandler)
            .hasFieldOrPropertyWithValue("typedAnswerRetry.maxResendAge", Duration.ZERO)
            .hasFieldOrPropertyWithValue("typedAnswerRetry.pauseTime", Duration.ofSeconds(1))
            .hasFieldOrPropertyWithValue("typedAnswerRetry.waitTime", Duration.ofSeconds(60));
    }

    @Test
    void testAMessageCanBeEdited() throws IOException {
        List<String> requests = new CopyOnWriteArrayList<>();

        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", exchange -> {
            Headers headers = exchange.getRequestHeaders();

            requests.add(
                exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + headers.getFirst("User-Agent"));

            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        httpServer.start();

        try {
            InetSocketAddress address = httpServer.getAddress();

            RestClient restClient = DiscordInteractivityConfiguration.createRestClient(
                "http://127.0.0.1:" + address.getPort() + "/api");

            restClient.patch()
                .uri("/channels/1")
                .body("x")
                .retrieve()
                .toBodilessEntity();

            assertThat(requests).containsExactly(
                "PATCH /api/channels/1 DiscordBot (https://www.bytechef.io, 1.0)");
        } finally {
            httpServer.stop(0);
        }
    }
}
