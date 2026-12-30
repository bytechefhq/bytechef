/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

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

    @Test
    void testGenerateOpenApiSpecificationRunsInAnInstallationScopedUsageContext() {
        AtomicReference<AiUsageContext> capturedAiUsageContext = new AtomicReference<>();
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            capturedAiUsageContext.set(AiUsageContextHolder.fetchCurrent());

            return new ChatResponse(List.of(new Generation(new AssistantMessage("openapi: \"3.0.0\""))));
        });

        ApiConnectorAiService apiConnectorAiService = createApiConnectorAiService(List.of(), chatModel);

        String specification = apiConnectorAiService.generateOpenApiSpecificationFromContent("GET /pets", null);

        assertThat(specification).isEqualTo("openapi: \"3.0.0\"");

        AiUsageContext aiUsageContext = capturedAiUsageContext.get();

        assertThat(aiUsageContext.guardrailsRun()
            .isInstallationScoped()).isTrue();
    }

    @Test
    void testGenerateOpenApiSpecificationShowsWhyTheGuardrailsStoppedIt() {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.call(any(Prompt.class)))
            .thenThrow(new GuardrailsException("The workspace guardrails could not be read"));

        ApiConnectorAiService apiConnectorAiService = createApiConnectorAiService(List.of(), chatModel);

        assertThatThrownBy(() -> apiConnectorAiService.generateOpenApiSpecificationFromContent("GET /pets", null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("The workspace guardrails could not be read");
    }

    private static ApiConnectorAiService createApiConnectorAiService(List<String> allowedPrivateHosts) {
        return createApiConnectorAiService(allowedPrivateHosts, mock(ChatModel.class));
    }

    private static ApiConnectorAiService createApiConnectorAiService(
        List<String> allowedPrivateHosts, ChatModel chatModel) {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.AgentUtils agentUtils = ai.getAgentUtils();

        agentUtils.setAllowedPrivateHosts(allowedPrivateHosts);

        return new ApiConnectorAiServiceImpl(applicationProperties, chatModel);
    }
}
