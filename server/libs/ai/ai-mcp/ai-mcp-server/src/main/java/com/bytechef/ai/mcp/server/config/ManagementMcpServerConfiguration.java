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

package com.bytechef.ai.mcp.server.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.automation.getting.started.constant.AutomationGettingStartedConstants;
import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.mcp.server.McpApps;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
@DependsOn(JacksonConfiguration.JSON_UTILS_CONFIGURATION)
public class ManagementMcpServerConfiguration {

    static final String WORKFLOW_EDITOR_URI = "ui://bytechef/workflow-editor";

    private static final String WORKFLOW_EDITOR_TOOL_NAME = "getWorkflow";

    private static final String DEFINITION = "definition";

    private static final Logger log = LoggerFactory.getLogger(ManagementMcpServerConfiguration.class);

    private final ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider;
    private final AutomationGettingStartedSignalRecorder mcpUsedSignalRecorder;
    private final List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors;

    @SuppressFBWarnings("EI")
    public ManagementMcpServerConfiguration(
        List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors,
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        PropertyService propertyService) {

        this.agentToolCallbackContributorProvider = agentToolCallbackContributorProvider;
        this.mcpServerToolCallbackContributors = mcpServerToolCallbackContributors;
        this.mcpUsedSignalRecorder = new AutomationGettingStartedSignalRecorder(
            AutomationGettingStartedConstants.MCP_USED_PROPERTY_KEY, propertyService);
    }

    @Bean
    WebMvcStreamableServerTransportProvider webMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint("/api/management/{secretKey}/mcp")
            .build();
    }

    @Bean
    WebMvcStreamableServerTransportProvider canonicalWebMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint("/api/management/mcp")
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> mcpRouterFunction() {
        return webMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    RouterFunction<ServerResponse> canonicalMcpRouterFunction() {
        return canonicalWebMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    McpAsyncServer mcpAsyncServer(ApplicationProperties applicationProperties) {
        return createMcpAsyncServer(
            webMvcStreamableHttpServerTransportProvider(), applicationProperties.getPublicUrl());
    }

    @Bean
    McpAsyncServer canonicalMcpAsyncServer(ApplicationProperties applicationProperties) {
        return createMcpAsyncServer(
            canonicalWebMvcStreamableHttpServerTransportProvider(), applicationProperties.getPublicUrl());
    }

    static List<McpServerFeatures.AsyncToolSpecification> attachApprovalHints(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications, Set<String> approvalRequiredToolNames) {

        return toolSpecifications.stream()
            .map(toolSpecification -> {
                McpSchema.Tool tool = toolSpecification.tool();

                if (tool.annotations() != null) {
                    return toolSpecification;
                }

                McpSchema.Tool annotatedTool = new McpSchema.Tool(
                    tool.name(), tool.title(), tool.description(), tool.inputSchema(), tool.outputSchema(),
                    toApprovalHints(tool.name(), approvalRequiredToolNames), tool.meta(), tool.icons());

                return new McpServerFeatures.AsyncToolSpecification(annotatedTool, toolSpecification.callHandler());
            })
            .toList();
    }

    static McpSchema.ToolAnnotations toApprovalHints(String toolName, Set<String> approvalRequiredToolNames) {
        if (approvalRequiredToolNames.contains(toolName) || ToolApprovalDefaults.isGatedByPrefix(toolName)) {
            return McpSchema.ToolAnnotations.builder()
                .readOnlyHint(false)
                .destructiveHint(true)
                .build();
        }

        if (ToolApprovalDefaults.isReadOnlyByPrefix(toolName)) {
            return McpSchema.ToolAnnotations.builder()
                .readOnlyHint(true)
                .build();
        }

        return McpSchema.ToolAnnotations.builder()
            .readOnlyHint(false)
            .destructiveHint(false)
            .build();
    }

    static List<McpServerFeatures.AsyncToolSpecification> attachWorkflowEditorUi(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications) {

        return attachMcpAppUi(toolSpecifications, Map.of());
    }

    static List<McpServerFeatures.AsyncToolSpecification> attachMcpAppUi(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications,
        Map<String, McpAppUiDescriptor> descriptors) {

        return toolSpecifications.stream()
            .map(toolSpecification -> {
                String name = toolSpecification.tool()
                    .name();

                if (WORKFLOW_EDITOR_TOOL_NAME.equals(name)) {
                    return toWorkflowEditorToolSpecification(toolSpecification);
                }

                McpAppUiDescriptor descriptor = descriptors.get(name);

                return descriptor == null
                    ? toolSpecification
                    : toMcpAppToolSpecification(toolSpecification, descriptor);
            })
            .toList();
    }

    private Map<String, McpAppUiDescriptor> collectMcpAppUiDescriptors() {
        Map<String, McpAppUiDescriptor> descriptors = new HashMap<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            descriptors.putAll(contributor.getMcpAppUiDescriptors());
        }

        return descriptors;
    }

    private List<McpServerFeatures.AsyncResourceSpecification> mcpAppResourceSpecifications(String publicUrl) {
        List<McpServerFeatures.AsyncResourceSpecification> resourceSpecifications =
            new ArrayList<>(McpApps.getResourceSpecifications(
                WORKFLOW_EDITOR_URI, "ByteChef Workflow Editor",
                "Read-only workflow canvas rendered while workflows are built via MCP tools", publicUrl));

        Map<String, McpAppUiDescriptor> descriptorsByResourceUri = new LinkedHashMap<>();

        Map<String, McpAppUiDescriptor> mcpAppUiDescriptors = collectMcpAppUiDescriptors();

        for (McpAppUiDescriptor descriptor : mcpAppUiDescriptors.values()) {
            descriptorsByResourceUri.putIfAbsent(descriptor.resourceUri(), descriptor);
        }

        for (McpAppUiDescriptor descriptor : descriptorsByResourceUri.values()) {
            resourceSpecifications.addAll(
                McpApps.getResourceSpecifications(
                    descriptor.resourceUri(), descriptor.title(), descriptor.description()));
        }

        return resourceSpecifications;
    }

    private static McpServerFeatures.AsyncToolSpecification toMcpAppToolSpecification(
        McpServerFeatures.AsyncToolSpecification toolSpecification, McpAppUiDescriptor descriptor) {

        McpSchema.Tool tool = toolSpecification.tool();

        McpSchema.Tool.Builder toolBuilder = McpSchema.Tool.builder(tool.name(), tool.inputSchema())
            .description(tool.description())
            .meta(Map.of("ui", Map.of("resourceUri", descriptor.resourceUri())));

        String title = tool.title() == null ? toToolTitle(tool.name()) : tool.title();

        toolBuilder.title(title);

        if (tool.outputSchema() != null) {
            toolBuilder.outputSchema(tool.outputSchema());
        }

        if (tool.icons() != null) {
            toolBuilder.icons(tool.icons());
        }

        toolBuilder.annotations(McpSchema.ToolAnnotations.builder()
            .title(title)
            .readOnlyHint(true)
            .build());

        var delegateCallHandler = toolSpecification.callHandler();

        return new McpServerFeatures.AsyncToolSpecification(
            toolBuilder.build(),
            (exchange, callToolRequest) -> delegateCallHandler.apply(exchange, callToolRequest)
                .map(callToolResult -> withShapedStructuredContent(callToolResult, descriptor)));
    }

    static String toToolTitle(String toolName) {
        String words = toolName.replaceAll("([a-z0-9])([A-Z])", "$1 $2");

        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static McpSchema.CallToolResult withShapedStructuredContent(
        McpSchema.CallToolResult callToolResult, McpAppUiDescriptor descriptor) {

        if (Boolean.TRUE.equals(callToolResult.isError()) || callToolResult.structuredContent() != null) {
            return callToolResult;
        }

        McpSchema.TextContent firstTextContent = callToolResult.content()
            .stream()
            .filter(McpSchema.TextContent.class::isInstance)
            .map(McpSchema.TextContent.class::cast)
            .findFirst()
            .orElse(null);

        if (firstTextContent == null) {
            return callToolResult;
        }

        Map<String, Object> structuredContent;

        try {
            structuredContent = descriptor.structuredContentShaper()
                .apply(firstTextContent.text());
        } catch (RuntimeException exception) {
            log.warn("MCP App structuredContent shaper failed for {}; structuredContent omitted",
                descriptor.resourceUri(), exception);

            return callToolResult;
        }

        if (structuredContent == null) {
            return callToolResult;
        }

        return McpSchema.CallToolResult.builder()
            .content(callToolResult.content())
            .structuredContent(structuredContent)
            .build();
    }

    private static McpServerFeatures.AsyncToolSpecification toWorkflowEditorToolSpecification(
        McpServerFeatures.AsyncToolSpecification toolSpecification) {

        McpSchema.Tool tool = toolSpecification.tool();

        McpSchema.Tool.Builder toolBuilder = McpSchema.Tool.builder(tool.name(), tool.inputSchema())
            .description(tool.description())
            .meta(McpApps.getToolMeta(WORKFLOW_EDITOR_URI));

        String title = tool.title() == null ? toToolTitle(tool.name()) : tool.title();

        toolBuilder.title(title);

        if (tool.outputSchema() != null) {
            toolBuilder.outputSchema(tool.outputSchema());
        }

        if (tool.icons() != null) {
            toolBuilder.icons(tool.icons());
        }

        if (WORKFLOW_EDITOR_TOOL_NAME.equals(tool.name())) {
            toolBuilder.annotations(McpSchema.ToolAnnotations.builder()
                .title(title)
                .readOnlyHint(true)
                .build());
        } else if (tool.annotations() != null) {
            toolBuilder.annotations(tool.annotations());
        }

        var delegateCallHandler = toolSpecification.callHandler();

        return new McpServerFeatures.AsyncToolSpecification(
            toolBuilder.build(),
            (exchange, callToolRequest) -> delegateCallHandler.apply(exchange, callToolRequest)
                .map(ManagementMcpServerConfiguration::withDefinitionStructuredContent));
    }

    static McpSchema.CallToolResult withDefinitionStructuredContent(McpSchema.CallToolResult callToolResult) {
        if (Boolean.TRUE.equals(callToolResult.isError()) || callToolResult.structuredContent() != null) {
            return callToolResult;
        }

        Map<String, ?> definition = extractDefinition(callToolResult);

        if (definition == null) {
            return callToolResult;
        }

        return McpSchema.CallToolResult.builder()
            .content(callToolResult.content())
            .structuredContent(Map.of(DEFINITION, definition))
            .build();
    }

    private static Map<String, ?> extractDefinition(McpSchema.CallToolResult callToolResult) {
        McpSchema.TextContent firstTextContent = callToolResult.content()
            .stream()
            .filter(McpSchema.TextContent.class::isInstance)
            .map(McpSchema.TextContent.class::cast)
            .findFirst()
            .orElse(null);

        if (firstTextContent != null) {
            try {
                Map<String, ?> resultMap = JsonUtils.readMap(firstTextContent.text());

                Map<String, ?> definition = toDefinitionMap(resultMap.get(DEFINITION));

                if (definition != null) {
                    return definition;
                }
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace("Tool result text is not a JSON object; skipping definition extraction", exception);
                }
            }
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> toDefinitionMap(Object definition) {
        try {
            if (definition instanceof String string && !string.isBlank()) {
                return JsonUtils.readMap(string);
            }

            if (definition instanceof Map<?, ?> map) {
                return (Map<String, ?>) map;
            }
        } catch (Exception exception) {
            log.warn("Workflow definition is not valid JSON; structuredContent.definition will be omitted", exception);
        }

        return null;
    }

    ToolCallbackProvider toolCallbackProvider() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            for (ToolCallback toolCallback : contributor.getToolCallbacks()) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                toolCallbacks.add(
                    new PlatformTypeGatedToolCallback(
                        toolCallback, contributor.getPlatformTypes(toolDefinition.name())));
            }
        }

        return ToolCallbackProvider.from(toolCallbacks);
    }

    List<McpServerFeatures.AsyncToolSpecification> toolSpecifications() {
        return toolSpecifications(List.of(toolCallbackProvider().getToolCallbacks()));
    }

    private List<McpServerFeatures.AsyncToolSpecification> toolSpecifications(List<ToolCallback> toolCallbacks) {
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = attachMcpAppUi(
            GettingStartedSignalToolSpecifications.recordSuccessfulCalls(
                ToolErrorReportingToolSpecifications.toAsyncToolSpecifications(toolCallbacks), mcpUsedSignalRecorder),
            collectMcpAppUiDescriptors());

        return attachApprovalHints(toolSpecifications, collectApprovalRequiredToolNames());
    }

    private Set<String> collectApprovalRequiredToolNames() {
        return agentToolCallbackContributorProvider.orderedStream()
            .flatMap(agentToolCallbackContributor -> Stream
                .of(AgentToolScope.AI_HUB, AgentToolScope.AI_HUB_ASK, AgentToolScope.MANAGEMENT_MCP)
                .flatMap(scope -> agentToolCallbackContributor.getToolCallbacks(scope)
                    .stream()))
            .filter(ContributedToolCallback::approvalRequired)
            .map(ContributedToolCallback::name)
            .collect(Collectors.toUnmodifiableSet());
    }

    String instructions() {
        Set<String> toolNames = new LinkedHashSet<>();

        for (ToolCallback toolCallback : toolCallbackProvider().getToolCallbacks()) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolNames.add(toolDefinition.name());
        }

        List<String> contributedInstructions = new ArrayList<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            contributedInstructions.addAll(contributor.getInstructions(Set.copyOf(toolNames)));
        }

        Map<String, McpAppUiDescriptor> descriptors = collectMcpAppUiDescriptors();

        List<String> viewerInstructions = new ArrayList<>();

        viewerInstructions.add(ManagementMcpInstructions.WORKFLOW_EDITOR_VIEWER_INSTRUCTION);

        for (String toolName : toolNames) {
            McpAppUiDescriptor descriptor = descriptors.get(toolName);

            if (descriptor != null) {
                viewerInstructions.add(descriptor.viewerInstruction());
            }
        }

        return ManagementMcpInstructions.build(contributedInstructions, viewerInstructions);
    }

    private McpAsyncServer createMcpAsyncServer(
        WebMvcStreamableServerTransportProvider transportProvider, String publicUrl) {

        return McpServer.async(transportProvider)
            .serverInfo("mcp-server", "1.0.0")
            .instructions(instructions())
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .resources(false, true)
                    .tools(true)
                    .prompts(true)
                    .logging()
                    .build())
            .tools(toolSpecifications())
            .resources(mcpAppResourceSpecifications(publicUrl))
            .build();
    }
}
