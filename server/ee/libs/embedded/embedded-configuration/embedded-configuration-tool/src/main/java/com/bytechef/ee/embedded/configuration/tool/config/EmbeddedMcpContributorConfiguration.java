/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
class EmbeddedMcpContributorConfiguration {

    static final Map<String, String> MCP_TOOL_NAMES = Map.of(
        "deleteWorkflow", "deleteIntegrationWorkflow",
        "getWorkflow", "getIntegrationWorkflow",
        "listWorkflows", "listIntegrationWorkflows",
        "searchWorkflows", "searchIntegrationWorkflows",
        "updateWorkflow", "updateIntegrationWorkflow");

    static final Set<String> ENVIRONMENT_SCOPED_TOOL_NAMES = Set.of(
        "createIntegrationWorkflow", "updateIntegrationWorkflow");

    private static final Pattern TOOL_NAME_PATTERN = Pattern.compile(
        "\\b(" + String.join("|", MCP_TOOL_NAMES.keySet()) + ")\\b");

    private static final String INSTRUCTIONS = """
        Embedded integrations: an integration wraps one component and owns integration workflows. Find them \
        with listIntegrations, searchIntegrations, listIntegrationWorkflows and searchIntegrationWorkflows. \
        Author an integration workflow yourself: createIntegration (if needed) → createIntegrationWorkflow → \
        getWorkflowBuildInstructions and the component and task tools → updateIntegrationWorkflow with the \
        whole definition and the version getIntegrationWorkflow returned. createIntegrationWorkflow and \
        updateIntegrationWorkflow validate in an environment; publishIntegration releases a version.""";

    @Bean
    McpServerToolCallbackContributor embeddedMcpContributor(
        ObjectProvider<IntegrationTools> integrationToolsProvider,
        ObjectProvider<IntegrationWorkflowTools> integrationWorkflowToolsProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.contains("createIntegrationWorkflow")) {
                    return List.of();
                }

                return List.of(INSTRUCTIONS);
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                IntegrationTools integrationTools = integrationToolsProvider.getIfAvailable();
                IntegrationWorkflowTools integrationWorkflowTools = integrationWorkflowToolsProvider.getIfAvailable();

                if (integrationTools == null || integrationWorkflowTools == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : ToolCallbacks.from(integrationTools, integrationWorkflowTools)) {
                    ToolCallback mcpToolCallback = new McpNamedToolCallback(toolCallback);

                    ToolDefinition toolDefinition = mcpToolCallback.getToolDefinition();

                    if (ENVIRONMENT_SCOPED_TOOL_NAMES.contains(toolDefinition.name())) {
                        mcpToolCallback = new EnvironmentScopedToolCallback(mcpToolCallback);
                    }

                    toolCallbacks.add(mcpToolCallback);
                }

                return toolCallbacks;
            }
        };
    }

    static String toMcpToolNames(String text) {
        Matcher matcher = TOOL_NAME_PATTERN.matcher(text);

        return matcher.replaceAll(matchResult -> MCP_TOOL_NAMES.get(matchResult.group(1)));
    }

    private static final class McpNamedToolCallback implements ToolCallback {

        private final ToolCallback delegate;
        private final ToolDefinition toolDefinition;

        private McpNamedToolCallback(ToolCallback delegate) {
            this.delegate = delegate;

            ToolDefinition delegateToolDefinition = delegate.getToolDefinition();

            this.toolDefinition = ToolDefinition.builder()
                .name(MCP_TOOL_NAMES.getOrDefault(delegateToolDefinition.name(), delegateToolDefinition.name()))
                .description(toMcpToolNames(delegateToolDefinition.description()))
                .inputSchema(toMcpToolNames(delegateToolDefinition.inputSchema()))
                .build();
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            return delegate.call(toolInput);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            return delegate.call(toolInput, toolContext);
        }
    }
}
