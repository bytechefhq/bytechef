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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpNotificationHandler;
import io.modelcontextprotocol.server.McpRequestHandler;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.DefaultMcpStreamableServerSessionFactory;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ErrorCodes;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import io.modelcontextprotocol.util.ToolInputValidator;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
public class FilterableMcpAsyncServer {

    private static final Logger log = LoggerFactory.getLogger(FilterableMcpAsyncServer.class);

    private final McpJsonMapper jsonMapper;

    private final JsonSchemaValidator jsonSchemaValidator;

    private final boolean validateToolInputs;

    private final McpSchema.ServerCapabilities serverCapabilities;

    private final McpSchema.Implementation serverInfo;

    private final String instructions;

    private final List<String> protocolVersions;

    private final Map<String, McpServerFeatures.AsyncResourceSpecification> resourceSpecifications;

    private final Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter;

    @SuppressFBWarnings("EI")
    FilterableMcpAsyncServer(
        McpStreamableServerTransportProvider transportProvider, McpJsonMapper jsonMapper,
        McpSchema.Implementation serverInfo, McpSchema.ServerCapabilities serverCapabilities, String instructions,
        Duration requestTimeout, JsonSchemaValidator jsonSchemaValidator, boolean validateToolInputs,
        Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter,
        List<McpServerFeatures.AsyncResourceSpecification> resourceSpecifications) {

        this.jsonMapper = jsonMapper;
        this.serverInfo = serverInfo;
        this.serverCapabilities = serverCapabilities != null
            ? serverCapabilities.mutate()
                .logging()
                .build()
            : null;
        this.instructions = instructions;
        this.jsonSchemaValidator = jsonSchemaValidator;
        this.validateToolInputs = validateToolInputs;
        this.toolFilter = toolFilter != null ? toolFilter : exchange -> List.of();
        this.protocolVersions = transportProvider.protocolVersions();
        this.resourceSpecifications = toResourceSpecificationsByUri(resourceSpecifications);

        Map<String, McpRequestHandler<?>> requestHandlers = prepareRequestHandlers();
        Map<String, McpNotificationHandler> notificationHandlers = prepareNotificationHandlers();

        transportProvider.setSessionFactory(new DefaultMcpStreamableServerSessionFactory(requestTimeout,
            this::asyncInitializeRequestHandler, requestHandlers, notificationHandlers, sessionId -> Mono.empty(),
            this.jsonSchemaValidator));
    }

    private Map<String, McpRequestHandler<?>> prepareRequestHandlers() {
        Map<String, McpRequestHandler<?>> requestHandlers = new HashMap<>();

        // Ping MUST respond with an empty data, but not NULL response.
        requestHandlers.put(McpSchema.METHOD_PING, (exchange, params) -> Mono.just(Map.of()));

        if (serverCapabilities == null) {
            return requestHandlers;
        }

        if (serverCapabilities.tools() != null) {
            requestHandlers.put(McpSchema.METHOD_TOOLS_LIST, toolsListRequestHandler());
            requestHandlers.put(McpSchema.METHOD_TOOLS_CALL, toolsCallRequestHandler());
        }

        if (serverCapabilities.resources() != null) {
            requestHandlers.put(McpSchema.METHOD_RESOURCES_LIST, resourcesListRequestHandler());
            requestHandlers.put(McpSchema.METHOD_RESOURCES_READ, resourcesReadRequestHandler());
            requestHandlers.put(McpSchema.METHOD_RESOURCES_TEMPLATES_LIST,
                (exchange, params) -> Mono.just(McpSchema.ListResourceTemplatesResult.builder(List.of())
                    .build()));
        }

        if (serverCapabilities.prompts() != null) {
            requestHandlers.put(McpSchema.METHOD_PROMPT_LIST,
                (exchange, params) -> Mono.just(McpSchema.ListPromptsResult.builder(List.of())
                    .build()));
        }

        // Acknowledge logging level changes without broadcasting; ByteChef tools emit no MCP logging notifications.
        if (serverCapabilities.logging() != null) {
            requestHandlers.put(McpSchema.METHOD_LOGGING_SET_LEVEL, (exchange, params) -> Mono.just(Map.of()));
        }

        return requestHandlers;
    }

    private Map<String, McpNotificationHandler> prepareNotificationHandlers() {
        Map<String, McpNotificationHandler> notificationHandlers = new HashMap<>();

        notificationHandlers.put(McpSchema.METHOD_NOTIFICATION_INITIALIZED, (exchange, params) -> Mono.empty());

        return notificationHandlers;
    }

    private Mono<McpSchema.InitializeResult> asyncInitializeRequestHandler(
        McpSchema.InitializeRequest initializeRequest) {

        return Mono.defer(() -> {
            log.info("Client initialize request - Protocol: {}, Capabilities: {}, Info: {}",
                initializeRequest.protocolVersion(), initializeRequest.capabilities(),
                initializeRequest.clientInfo());

            // The server MUST respond with the highest protocol version it supports if it does not support the
            // requested (e.g. Client) version.
            String serverProtocolVersion = this.protocolVersions.get(this.protocolVersions.size() - 1);

            if (this.protocolVersions.contains(initializeRequest.protocolVersion())) {
                // If the server supports the requested protocol version, it MUST respond with the same version.
                serverProtocolVersion = initializeRequest.protocolVersion();
            } else {
                log.warn(
                    "Client requested unsupported protocol version: {}, "
                        + "so the server will suggest the {} version instead",
                    initializeRequest.protocolVersion(), serverProtocolVersion);
            }

            return Mono.just(new McpSchema.InitializeResult(serverProtocolVersion, this.serverCapabilities,
                this.serverInfo, this.instructions));
        });
    }

    private McpRequestHandler<McpSchema.ListResourcesResult> resourcesListRequestHandler() {
        return (exchange, params) -> {
            List<McpSchema.Resource> resources = this.resourceSpecifications.values()
                .stream()
                .map(McpServerFeatures.AsyncResourceSpecification::resource)
                .toList();

            return Mono.just(McpSchema.ListResourcesResult.builder(resources)
                .build());
        };
    }

    private McpRequestHandler<McpSchema.ReadResourceResult> resourcesReadRequestHandler() {
        return (exchange, params) -> {
            McpSchema.ReadResourceRequest readResourceRequest = jsonMapper.convertValue(params,
                new TypeRef<McpSchema.ReadResourceRequest>() {});

            McpServerFeatures.AsyncResourceSpecification resourceSpecification = this.resourceSpecifications.get(
                readResourceRequest.uri());

            if (resourceSpecification == null) {
                return Mono.error(McpError.RESOURCE_NOT_FOUND.apply(readResourceRequest.uri()));
            }

            return resourceSpecification.readHandler()
                .apply(exchange, readResourceRequest);
        };
    }

    private static Map<String, McpServerFeatures.AsyncResourceSpecification> toResourceSpecificationsByUri(
        List<McpServerFeatures.AsyncResourceSpecification> resourceSpecifications) {

        Map<String, McpServerFeatures.AsyncResourceSpecification> resourceSpecificationsByUri = new LinkedHashMap<>();

        for (McpServerFeatures.AsyncResourceSpecification resourceSpecification : resourceSpecifications) {
            McpSchema.Resource resource = resourceSpecification.resource();

            resourceSpecificationsByUri.put(resource.uri(), resourceSpecification);
        }

        return resourceSpecificationsByUri;
    }

    private McpRequestHandler<McpSchema.ListToolsResult> toolsListRequestHandler() {
        return (exchange, params) -> {
            List<Tool> toolList = this.toolFilter.apply(exchange)
                .stream()
                .map(McpServerFeatures.AsyncToolSpecification::tool)
                .toList();

            return Mono.just(McpSchema.ListToolsResult.builder(toolList)
                .build());
        };
    }

    private McpRequestHandler<CallToolResult> toolsCallRequestHandler() {
        return (exchange, params) -> {
            McpSchema.CallToolRequest callToolRequest = jsonMapper.convertValue(params,
                new TypeRef<McpSchema.CallToolRequest>() {});

            Optional<McpServerFeatures.AsyncToolSpecification> toolSpecification = this.toolFilter.apply(exchange)
                .stream()
                .filter(toolSpec -> callToolRequest.name()
                    .equals(toolSpec.tool()
                        .name()))
                .findAny();

            if (toolSpecification.isEmpty()) {
                return Mono.error(McpError.builder(ErrorCodes.INVALID_PARAMS)
                    .message("Unknown tool: " + callToolRequest.name())
                    .data("Tool not found: " + callToolRequest.name())
                    .build());
            }

            Tool tool = toolSpecification.get()
                .tool();

            CallToolResult validationError = ToolInputValidator.validate(
                tool, callToolRequest.arguments(), this.validateToolInputs, this.jsonSchemaValidator);

            if (validationError != null) {
                return Mono.just(validationError);
            }

            return toolSpecification.get()
                .callHandler()
                .apply(exchange, callToolRequest)
                .map(result -> validateStructuredOutput(tool, callToolRequest, result));
        };
    }

    private CallToolResult validateStructuredOutput(
        Tool tool, McpSchema.CallToolRequest request, CallToolResult result) {

        Map<String, Object> outputSchema = tool.outputSchema();

        if (outputSchema == null || Boolean.TRUE.equals(result.isError())) {
            // No validation is required when there is no output schema, or when the tool already returned an error.
            return result;
        }

        if (result.structuredContent() == null) {
            String message = "Tool (" + request.name() + ") response missing structured content which is expected "
                + "when calling tool with non-empty outputSchema";

            log.warn(message);

            return CallToolResult.builder()
                .content(List.of(McpSchema.TextContent.builder(message)
                    .build()))
                .isError(true)
                .build();
        }

        var validation = this.jsonSchemaValidator.validate(outputSchema, result.structuredContent());

        if (!validation.valid()) {
            String message = "Tool (" + request.name() + ") output validation failed: " + validation.errorMessage();

            log.warn(message);

            return CallToolResult.builder()
                .content(List.of(McpSchema.TextContent.builder(message)
                    .build()))
                .isError(true)
                .build();
        }

        return result;
    }
}
