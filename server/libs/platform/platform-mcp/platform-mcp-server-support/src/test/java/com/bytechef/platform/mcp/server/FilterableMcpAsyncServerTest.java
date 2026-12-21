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

package com.bytechef.platform.mcp.server;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStreamableServerSession;
import io.modelcontextprotocol.spec.McpStreamableServerTransport;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
class FilterableMcpAsyncServerTest {

    private final List<String> calledToolNames = new ArrayList<>();
    private final List<McpServerFeatures.AsyncToolSpecification> enabledToolSpecifications = new ArrayList<>();
    private final CapturingTransportProvider transportProvider = new CapturingTransportProvider();

    private McpStreamableServerSession session;

    @BeforeEach
    void beforeEach() {
        enabledToolSpecifications.add(createToolSpecification("getProject"));
        enabledToolSpecifications.add(createToolSpecification("deleteProject"));

        new FilterableMcpServerBuilder(transportProvider)
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .tools(false)
                    .build())
            .toolFilter(exchange -> List.copyOf(enabledToolSpecifications))
            .build();

        McpSchema.ClientCapabilities clientCapabilities = McpSchema.ClientCapabilities.builder()
            .build();

        session = transportProvider.sessionFactory
            .startSession(
                new McpSchema.InitializeRequest(
                    "2025-06-18", clientCapabilities, new McpSchema.Implementation("test", "1.0.0")))
            .session();
    }

    @Test
    void testCallRunsAToolTheFilterReturns() {
        McpSchema.JSONRPCResponse response = callTool("deleteProject");

        assertThat(response.error()).isNull();
        assertThat(calledToolNames).containsExactly("deleteProject");
    }

    @Test
    void testCallRefusesAToolTheFilterLeavesOut() {
        enabledToolSpecifications.removeIf(toolSpecification -> {
            McpSchema.Tool tool = toolSpecification.tool();

            return "deleteProject".equals(tool.name());
        });

        McpSchema.JSONRPCResponse response = callTool("deleteProject");

        assertThat(response.error()).isNotNull();
        assertThat(response.error()
            .message()).isEqualTo("Unknown tool: deleteProject");
        assertThat(calledToolNames).isEmpty();
    }

    private McpSchema.JSONRPCResponse callTool(String toolName) {
        CapturingTransport transport = new CapturingTransport();

        session.responseStream(
            new McpSchema.JSONRPCRequest(
                McpSchema.METHOD_TOOLS_CALL, "1", Map.of("name", toolName, "arguments", Map.of())),
            transport)
            .block();

        assertThat(transport.messages).hasSize(1);

        return (McpSchema.JSONRPCResponse) transport.messages.getFirst();
    }

    private McpServerFeatures.AsyncToolSpecification createToolSpecification(String toolName) {
        McpSchema.Tool tool = McpSchema.Tool.builder(toolName, Map.of("type", "object"))
            .build();

        return new McpServerFeatures.AsyncToolSpecification(tool, (exchange, request) -> {
            calledToolNames.add(request.name());

            return Mono.just(
                McpSchema.CallToolResult.builder()
                    .content(List.of())
                    .build());
        });
    }

    private static class CapturingTransport implements McpStreamableServerTransport {

        private final McpJsonMapper jsonMapper = McpJsonDefaults.getMapper();
        private final List<McpSchema.JSONRPCMessage> messages = new ArrayList<>();

        @Override
        public Mono<Void> closeGracefully() {
            return Mono.empty();
        }

        @Override
        public Mono<Void> sendMessage(McpSchema.JSONRPCMessage message) {
            return Mono.fromRunnable(() -> messages.add(message));
        }

        @Override
        public Mono<Void> sendMessage(McpSchema.JSONRPCMessage message, String messageId) {
            return sendMessage(message);
        }

        @Override
        public <T> T unmarshalFrom(Object data, TypeRef<T> typeRef) {
            return jsonMapper.convertValue(data, typeRef);
        }
    }

    private static class CapturingTransportProvider implements McpStreamableServerTransportProvider {

        private McpStreamableServerSession.Factory sessionFactory;

        @Override
        public Mono<Void> closeGracefully() {
            return Mono.empty();
        }

        @Override
        public Mono<Void> notifyClients(String method, Object params) {
            return Mono.empty();
        }

        @Override
        public void setSessionFactory(McpStreamableServerSession.Factory sessionFactory) {
            this.sessionFactory = sessionFactory;
        }
    }
}
