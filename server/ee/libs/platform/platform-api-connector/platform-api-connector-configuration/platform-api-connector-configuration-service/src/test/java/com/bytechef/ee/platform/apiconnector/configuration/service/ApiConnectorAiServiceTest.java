/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorAiServiceTest {

    private static final InetAddress LOOPBACK_ADDRESS = InetAddress.getLoopbackAddress();

    private HttpServer httpServer;
    private String documentationUrl;

    @BeforeEach
    void beforeEach() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(LOOPBACK_ADDRESS, 0), 0);

        httpServer.createContext("/", httpExchange -> {
            byte[] body = "<html><body>GET /pets lists the pets</body></html>".getBytes(StandardCharsets.UTF_8);

            httpExchange.sendResponseHeaders(200, body.length);

            try (OutputStream outputStream = httpExchange.getResponseBody()) {
                outputStream.write(body);
            }
        });

        httpServer.start();

        InetSocketAddress address = httpServer.getAddress();

        documentationUrl = "http://" + LOOPBACK_ADDRESS.getHostAddress() + ":" + address.getPort() + "/docs";
    }

    @AfterEach
    void afterEach() {
        httpServer.stop(0);
    }

    @Test
    void testFetchDocumentationRefusesAPrivateAddress() {
        ApiConnectorAiService apiConnectorAiService = createApiConnectorAiService(List.of());

        assertThatThrownBy(() -> apiConnectorAiService.fetchDocumentation(documentationUrl))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("which is not allowed");
    }

    @Test
    void testFetchDocumentationReadsAnAllowedPrivateHost() {
        ApiConnectorAiService apiConnectorAiService =
            createApiConnectorAiService(List.of(LOOPBACK_ADDRESS.getHostAddress()));

        assertThat(apiConnectorAiService.fetchDocumentation(documentationUrl)).isEqualTo("GET /pets lists the pets");
    }

    private static ApiConnectorAiService createApiConnectorAiService(List<String> allowedPrivateHosts) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.AgentUtils agentUtils = ai.getAgentUtils();

        agentUtils.setAllowedPrivateHosts(allowedPrivateHosts);

        return new ApiConnectorAiServiceImpl(applicationProperties, mock(ChatModel.class));
    }
}
