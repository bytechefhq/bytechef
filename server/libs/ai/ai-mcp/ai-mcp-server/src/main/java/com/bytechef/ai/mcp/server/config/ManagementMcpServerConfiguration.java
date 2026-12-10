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

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.automation.getting.started.constant.AutomationGettingStartedConstants;
import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.modelcontextprotocol.server.McpAsyncServer;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    McpAsyncServer mcpAsyncServer() {
        return createMcpAsyncServer(webMvcStreamableHttpServerTransportProvider());
    }

    @Bean
    McpAsyncServer canonicalMcpAsyncServer() {
        return createMcpAsyncServer(canonicalWebMvcStreamableHttpServerTransportProvider());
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

    ToolCallbackProvider toolCallbackProvider() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            toolCallbacks.addAll(contributor.getToolCallbacks());
        }

        return ToolCallbackProvider.from(toolCallbacks);
    }

    List<McpServerFeatures.AsyncToolSpecification> toolSpecifications() {
        return attachApprovalHints(
            GettingStartedSignalToolSpecifications.recordSuccessfulCalls(
                ToolErrorReportingToolSpecifications.toAsyncToolSpecifications(
                    List.of(toolCallbackProvider().getToolCallbacks())),
                mcpUsedSignalRecorder),
            collectApprovalRequiredToolNames());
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

        return ManagementMcpInstructions.build(toolNames, contributedInstructions);
    }

    private McpAsyncServer createMcpAsyncServer(WebMvcStreamableServerTransportProvider transportProvider) {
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
            .build();
    }
}
