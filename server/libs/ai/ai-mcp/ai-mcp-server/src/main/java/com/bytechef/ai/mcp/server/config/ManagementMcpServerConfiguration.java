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

import com.bytechef.ai.mcp.server.service.ManagementMcpToolService;
import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.mcp.server.tool.PlatformTypeGatedToolCallback;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.automation.getting.started.constant.AutomationGettingStartedConstants;
import com.bytechef.automation.getting.started.signal.AutomationGettingStartedSignalRecorder;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.mcp.server.FilterableMcpAsyncServer;
import com.bytechef.platform.mcp.server.FilterableMcpServerBuilder;
import com.bytechef.platform.mcp.server.McpApps;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
@DependsOn(JacksonConfiguration.JSON_UTILS_CONFIGURATION)
public class ManagementMcpServerConfiguration {

    private static final Duration REQUEST_TIMEOUT = Duration.ofHours(10);

    private final ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider;
    private final ManagementMcpToolService managementMcpToolService;
    private final AutomationGettingStartedSignalRecorder mcpUsedSignalRecorder;
    private final List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors;

    @SuppressFBWarnings("EI")
    public ManagementMcpServerConfiguration(
        List<McpServerToolCallbackContributor> mcpServerToolCallbackContributors,
        ObjectProvider<AgentToolCallbackContributor> agentToolCallbackContributorProvider,
        ManagementMcpToolService managementMcpToolService, PropertyService propertyService) {

        this.agentToolCallbackContributorProvider = agentToolCallbackContributorProvider;
        this.managementMcpToolService = managementMcpToolService;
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
    FilterableMcpAsyncServer mcpAsyncServer(ApplicationProperties applicationProperties) {
        return createMcpAsyncServer(
            webMvcStreamableHttpServerTransportProvider(), applicationProperties.getPublicUrl());
    }

    @Bean
    FilterableMcpAsyncServer canonicalMcpAsyncServer(ApplicationProperties applicationProperties) {
        return createMcpAsyncServer(
            canonicalWebMvcStreamableHttpServerTransportProvider(), applicationProperties.getPublicUrl());
    }

    static List<McpServerFeatures.AsyncToolSpecification> attachApprovalHints(
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications, Set<String> destructiveToolNames) {

        return toolSpecifications.stream()
            .map(toolSpecification -> {
                McpSchema.Tool tool = toolSpecification.tool();

                McpSchema.ToolAnnotations toolAnnotations = tool.annotations();

                if (toolAnnotations != null && toolAnnotations.readOnlyHint() != null) {
                    return toolSpecification;
                }

                String annotationTitle = toolAnnotations == null ? null : toolAnnotations.title();

                McpSchema.Tool annotatedTool = new McpSchema.Tool(
                    tool.name(), tool.title(), tool.description(), tool.inputSchema(), tool.outputSchema(),
                    toApprovalHints(tool.name(), annotationTitle, destructiveToolNames), tool.meta(), tool.icons());

                return new McpServerFeatures.AsyncToolSpecification(annotatedTool, toolSpecification.callHandler());
            })
            .toList();
    }

    static McpSchema.ToolAnnotations toApprovalHints(
        String toolName, @Nullable String title, Set<String> destructiveToolNames) {

        if (destructiveToolNames.contains(toolName) || ToolApprovalDefaults.isGatedByPrefix(toolName)) {
            return McpSchema.ToolAnnotations.builder()
                .title(title)
                .readOnlyHint(false)
                .destructiveHint(true)
                .build();
        }

        if (ToolApprovalDefaults.isReadOnlyByPrefix(toolName)) {
            return McpSchema.ToolAnnotations.builder()
                .title(title)
                .readOnlyHint(true)
                .build();
        }

        return McpSchema.ToolAnnotations.builder()
            .title(title)
            .readOnlyHint(false)
            .destructiveHint(false)
            .build();
    }

    private Map<String, McpAppUiDescriptor> collectMcpAppUiDescriptors() {
        Map<String, McpAppUiDescriptor> descriptors = new HashMap<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            descriptors.putAll(contributor.getMcpAppUiDescriptors());
        }

        return descriptors;
    }

    private List<McpServerFeatures.AsyncResourceSpecification> mcpAppResourceSpecifications(String publicUrl) {
        List<McpServerFeatures.AsyncResourceSpecification> resourceSpecifications = new ArrayList<>();

        Map<String, McpAppUiDescriptor> descriptorsByResourceUri = new LinkedHashMap<>();

        Map<String, McpAppUiDescriptor> mcpAppUiDescriptors = collectMcpAppUiDescriptors();

        for (McpAppUiDescriptor descriptor : mcpAppUiDescriptors.values()) {
            descriptorsByResourceUri.putIfAbsent(descriptor.resourceUri(), descriptor);
        }

        for (McpAppUiDescriptor descriptor : descriptorsByResourceUri.values()) {
            resourceSpecifications.addAll(
                McpApps.getResourceSpecifications(
                    descriptor.resourceUri(), descriptor.title(), descriptor.description(), publicUrl));
        }

        return resourceSpecifications;
    }

    ToolCallbackProvider toolCallbackProvider() {
        return ToolCallbackProvider.from(List.copyOf(getPlatformTypeGatedToolCallbacks()));
    }

    List<McpServerFeatures.AsyncToolSpecification> toolSpecifications() {
        return toolSpecifications(List.of(toolCallbackProvider().getToolCallbacks()));
    }

    Function<@Nullable Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver() {
        List<PlatformTypeGatedToolCallback> platformTypeGatedToolCallbacks = getPlatformTypeGatedToolCallbacks();

        Map<String, PlatformTypeGatedToolCallback> platformTypeGatedToolCallbackMap = new HashMap<>();

        for (PlatformTypeGatedToolCallback platformTypeGatedToolCallback : platformTypeGatedToolCallbacks) {
            ToolDefinition toolDefinition = platformTypeGatedToolCallback.getToolDefinition();

            platformTypeGatedToolCallbackMap.putIfAbsent(toolDefinition.name(), platformTypeGatedToolCallback);
        }

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = toolSpecifications(
            List.copyOf(platformTypeGatedToolCallbacks));

        return authentication -> {
            Set<String> enabledToolNames = managementMcpToolService.getEnabledToolNames();

            return toolSpecifications.stream()
                .filter(toolSpecification -> {
                    McpSchema.Tool tool = toolSpecification.tool();

                    PlatformTypeGatedToolCallback platformTypeGatedToolCallback =
                        platformTypeGatedToolCallbackMap.get(tool.name());

                    return platformTypeGatedToolCallback != null && enabledToolNames.contains(tool.name()) &&
                        platformTypeGatedToolCallback.isAvailableTo(authentication);
                })
                .toList();
        };
    }

    private List<PlatformTypeGatedToolCallback> getPlatformTypeGatedToolCallbacks() {
        List<PlatformTypeGatedToolCallback> platformTypeGatedToolCallbacks = new ArrayList<>();

        for (McpServerToolCallbackContributor contributor : mcpServerToolCallbackContributors) {
            for (ToolCallback toolCallback : contributor.getToolCallbacks()) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                platformTypeGatedToolCallbacks.add(
                    new PlatformTypeGatedToolCallback(
                        toolCallback, contributor.getPlatformTypes(toolDefinition.name()),
                        contributor.isAdminRequired(toolDefinition.name())));
            }
        }

        return platformTypeGatedToolCallbacks;
    }

    private List<McpServerFeatures.AsyncToolSpecification> toolSpecifications(List<ToolCallback> toolCallbacks) {
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = McpAppToolSpecifications.attachMcpAppUi(
            GettingStartedSignalToolSpecifications.recordSuccessfulCalls(
                ToolErrorReportingToolSpecifications.toAsyncToolSpecifications(toolCallbacks), mcpUsedSignalRecorder),
            collectMcpAppUiDescriptors());

        Set<String> destructiveToolNames = new HashSet<>(collectApprovalRequiredToolNames());

        destructiveToolNames.addAll(collectDestructiveToolNames());

        return attachApprovalHints(toolSpecifications, destructiveToolNames);
    }

    private Set<String> collectDestructiveToolNames() {
        return mcpServerToolCallbackContributors.stream()
            .flatMap(contributor -> contributor.getToolCallbacks()
                .stream()
                .map(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .filter(contributor::isDestructive))
            .collect(Collectors.toUnmodifiableSet());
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

        for (String toolName : toolNames) {
            McpAppUiDescriptor descriptor = descriptors.get(toolName);

            if (descriptor != null) {
                viewerInstructions.add(descriptor.viewerInstruction());
            }
        }

        return ManagementMcpInstructions.build(toolNames, contributedInstructions, viewerInstructions);
    }

    private FilterableMcpAsyncServer createMcpAsyncServer(
        WebMvcStreamableServerTransportProvider transportProvider, String publicUrl) {

        Function<@Nullable Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
            toolSpecificationsResolver();

        return new FilterableMcpServerBuilder(transportProvider)
            .serverInfo("mcp-server", "1.0.0")
            .requestTimeout(REQUEST_TIMEOUT)
            .instructions(instructions())
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .resources(false, true)
                    .tools(true)
                    .prompts(true)
                    .logging()
                    .build())
            .validateToolInputs(true)
            .toolFilter(exchange -> {
                SecurityContext securityContext = SecurityContextHolder.getContext();

                return toolSpecificationsResolver.apply(securityContext.getAuthentication());
            })
            .resources(mcpAppResourceSpecifications(publicUrl))
            .build();
    }
}
