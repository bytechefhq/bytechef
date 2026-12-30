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
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotCardUpdater;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotTypedAnswerHandler;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
class MicrosoftTeamsBotInteractivityConfigurationTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withUserConfiguration(MicrosoftTeamsBotInteractivityConfiguration.class)
        .withBean(ConnectionService.class, () -> mock(ConnectionService.class))
        .withBean(JobResumeFacade.class, () -> mock(JobResumeFacade.class))
        .withBean(JobService.class, () -> mock(JobService.class))
        .withBean(OpenQuestionService.class, () -> mock(OpenQuestionService.class))
        .withBean("taskExecutor", Executor.class, () -> Runnable::run)
        .withBean("webhookDeliveryExecutor", Executor.class, () -> Runnable::run);

    @Test
    void testHandlerNeedsTheCoordinator() {
        applicationContextRunner.run(
            context -> assertThat(context).hasSingleBean(MicrosoftTeamsBotInteractivityHandler.class)
                .hasSingleBean(MicrosoftTeamsBotTypedAnswerHandler.class));
        applicationContextRunner.withPropertyValues("bytechef.coordinator.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(MicrosoftTeamsBotInteractivityHandler.class)
                .doesNotHaveBean(MicrosoftTeamsBotTypedAnswerHandler.class));
    }

    @Test
    void testTypedAnswersWaitTenSecondsAndShareTheCardUpdater() {
        applicationContextRunner.run(context -> {
            MicrosoftTeamsBotCardUpdater cardUpdater = context.getBean(MicrosoftTeamsBotCardUpdater.class);

            assertThat(context.getBean(MicrosoftTeamsBotTypedAnswerHandler.class))
                .hasFieldOrPropertyWithValue("cardUpdater", cardUpdater)
                .hasFieldOrPropertyWithValue("typedAnswerRetry.maxResendAge", Duration.ZERO)
                .hasFieldOrPropertyWithValue("typedAnswerRetry.pauseTime", Duration.ofMillis(500))
                .hasFieldOrPropertyWithValue("typedAnswerRetry.waitTime", Duration.ofSeconds(10));
            assertThat(context.getBean(MicrosoftTeamsBotInteractivityHandler.class))
                .hasFieldOrPropertyWithValue("cardUpdater", cardUpdater);
        });
    }

    @Test
    void testRedirectIsNotFollowed() throws IOException {
        List<String> paths = new CopyOnWriteArrayList<>();

        HttpServer httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/", exchange -> {
            URI uri = exchange.getRequestURI();

            paths.add(uri.getPath());

            exchange.getResponseHeaders()
                .add("Location", "/other");
            exchange.sendResponseHeaders(307, -1);
            exchange.close();
        });
        httpServer.start();

        try {
            RestClient restClient = MicrosoftTeamsBotInteractivityConfiguration.createRestClient();
            InetSocketAddress address = httpServer.getAddress();

            ResponseEntity<Void> responseEntity = restClient.put()
                .uri(URI.create("http://127.0.0.1:" + address.getPort() + "/first"))
                .body("x")
                .retrieve()
                .toBodilessEntity();

            HttpStatusCode statusCode = responseEntity.getStatusCode();

            assertThat(statusCode.value()).isEqualTo(307);
            assertThat(paths).containsExactly("/first");
        } finally {
            httpServer.stop(0);
        }
    }
}
