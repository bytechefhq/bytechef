/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationScopedToolCallback;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationTools;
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

    static final Map<String, String> AUTOMATION_MCP_TOOL_NAMES = Map.of(
        "createProjectWorkflow", "createEmbeddedAutomationWorkflow",
        "getWorkflow", "getEmbeddedAutomationWorkflow",
        "listWorkflows", "listEmbeddedAutomationWorkflows",
        "updateWorkflow", "updateEmbeddedAutomationWorkflow");

    static final Set<String> ENVIRONMENT_SCOPED_TOOL_NAMES = Set.of(
        "createEmbeddedAutomationWorkflow", "createIntegrationWorkflow", "updateEmbeddedAutomationWorkflow",
        "updateIntegrationWorkflow");

    private static final Pattern TOOL_NAME_PATTERN = toolNamePattern(MCP_TOOL_NAMES);

    private static final Pattern AUTOMATION_TOOL_NAME_PATTERN = toolNamePattern(AUTOMATION_MCP_TOOL_NAMES);

    private static final String INSTRUCTIONS = """
        Embedded integrations: an integration wraps one component and owns integration workflows. Find them \
        with listIntegrations, searchIntegrations, listIntegrationWorkflows and searchIntegrationWorkflows. \
        Author an integration workflow yourself: createIntegration (if needed) → createIntegrationWorkflow → \
        getWorkflowBuildInstructions and the component and task tools → updateIntegrationWorkflow with the \
        whole definition and the version getIntegrationWorkflow returned. createIntegrationWorkflow and \
        updateIntegrationWorkflow validate in an environment; publishIntegration releases a version.""";

    private static final String AUTOMATION_INSTRUCTIONS = """
        Embedded automations: automation projects an admin publishes to connected users through the Automation \
        Hub; they are not workspace projects, so the automation project tools do not reach them. Find them with \
        listEmbeddedAutomations and listEmbeddedAutomationWorkflows. Author an Embedded automation workflow \
        yourself: createEmbeddedAutomation (if needed) → createEmbeddedAutomationWorkflow → \
        getWorkflowBuildInstructions and the component and task tools → updateEmbeddedAutomationWorkflow with the \
        whole definition and the version getEmbeddedAutomationWorkflow returned. \
        createEmbeddedAutomationWorkflow and updateEmbeddedAutomationWorkflow validate in an environment; \
        publishEmbeddedAutomation releases a version.""";

    @Bean
    McpServerToolCallbackContributor embeddedMcpContributor(
        ObjectProvider<AutomationProjectFacade> automationProjectFacadeProvider,
        ObjectProvider<EmbeddedAutomationTools> embeddedAutomationToolsProvider,
        ObjectProvider<IntegrationTools> integrationToolsProvider,
        ObjectProvider<IntegrationWorkflowTools> integrationWorkflowToolsProvider,
        ObjectProvider<ProjectWorkflowTools> projectWorkflowToolsProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                List<String> instructions = new ArrayList<>();

                if (toolNames.contains("createIntegrationWorkflow")) {
                    instructions.add(INSTRUCTIONS);
                }

                if (toolNames.contains("createEmbeddedAutomationWorkflow")) {
                    instructions.add(AUTOMATION_INSTRUCTIONS);
                }

                return instructions;
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                List<ToolCallback> toolCallbacks = new ArrayList<>();

                IntegrationTools integrationTools = integrationToolsProvider.getIfAvailable();
                IntegrationWorkflowTools integrationWorkflowTools = integrationWorkflowToolsProvider.getIfAvailable();

                if (integrationTools != null && integrationWorkflowTools != null) {
                    for (ToolCallback toolCallback : ToolCallbacks.from(integrationTools, integrationWorkflowTools)) {
                        toolCallbacks.add(
                            scopeToEnvironment(
                                new McpNamedToolCallback(toolCallback, MCP_TOOL_NAMES, TOOL_NAME_PATTERN)));
                    }
                }

                AutomationProjectFacade automationProjectFacade = automationProjectFacadeProvider.getIfAvailable();
                EmbeddedAutomationTools embeddedAutomationTools = embeddedAutomationToolsProvider.getIfAvailable();
                ProjectWorkflowTools projectWorkflowTools = projectWorkflowToolsProvider.getIfAvailable();

                if (automationProjectFacade != null && embeddedAutomationTools != null &&
                    projectWorkflowTools != null) {

                    toolCallbacks.addAll(List.of(ToolCallbacks.from(embeddedAutomationTools)));

                    for (ToolCallback toolCallback : ToolCallbacks.from(projectWorkflowTools)) {
                        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                        if (!AUTOMATION_MCP_TOOL_NAMES.containsKey(toolDefinition.name())) {
                            continue;
                        }

                        ToolCallback mcpToolCallback = new McpNamedToolCallback(
                            toolCallback, AUTOMATION_MCP_TOOL_NAMES, AUTOMATION_TOOL_NAME_PATTERN);

                        toolCallbacks.add(
                            scopeToEnvironment(
                                EmbeddedAutomationScopedToolCallback.of(
                                    mcpToolCallback, mcpToolCallback.getToolDefinition(), automationProjectFacade)));
                    }
                }

                return toolCallbacks;
            }
        };
    }

    static String toMcpToolNames(String text) {
        return toMcpToolNames(text, MCP_TOOL_NAMES, TOOL_NAME_PATTERN);
    }

    static String toAutomationMcpToolNames(String text) {
        return toMcpToolNames(text, AUTOMATION_MCP_TOOL_NAMES, AUTOMATION_TOOL_NAME_PATTERN);
    }

    private static ToolCallback scopeToEnvironment(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        if (ENVIRONMENT_SCOPED_TOOL_NAMES.contains(toolDefinition.name())) {
            return new EnvironmentScopedToolCallback(toolCallback);
        }

        return toolCallback;
    }

    private static String toMcpToolNames(String text, Map<String, String> toolNames, Pattern toolNamePattern) {
        Matcher matcher = toolNamePattern.matcher(text);

        return matcher.replaceAll(matchResult -> toolNames.get(matchResult.group(1)));
    }

    private static Pattern toolNamePattern(Map<String, String> toolNames) {
        return Pattern.compile("\\b(" + String.join("|", toolNames.keySet()) + ")\\b");
    }

    private static final class McpNamedToolCallback implements ToolCallback {

        private final ToolCallback delegate;
        private final ToolDefinition toolDefinition;

        private McpNamedToolCallback(ToolCallback delegate, Map<String, String> toolNames, Pattern toolNamePattern) {
            this.delegate = delegate;

            ToolDefinition delegateToolDefinition = delegate.getToolDefinition();

            this.toolDefinition = ToolDefinition.builder()
                .name(toolNames.getOrDefault(delegateToolDefinition.name(), delegateToolDefinition.name()))
                .description(toMcpToolNames(delegateToolDefinition.description(), toolNames, toolNamePattern))
                .inputSchema(toMcpToolNames(delegateToolDefinition.inputSchema(), toolNames, toolNamePattern))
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
