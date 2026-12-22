/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.WorkflowViewerShaper;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationScopedToolCallback;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadEmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationCodeWorkflowTools;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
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

    private static final Logger log = LoggerFactory.getLogger(EmbeddedMcpContributorConfiguration.class);

    static final String CODE_WORKFLOW_VIEWER_URI = "ui://bytechef/code-workflow-viewer";

    static final String WORKFLOW_VIEWER_URI = "ui://bytechef/workflow-viewer";

    private static final String DEFINITION = "definition";

    static final Map<String, String> MCP_TOOL_NAMES = Map.of(
        "deleteWorkflow", "deleteIntegrationWorkflow",
        "getWorkflow", "getIntegrationWorkflow",
        "listWorkflows", "listIntegrationWorkflows",
        "saveWorkflowNodeSampleOutput", "saveIntegrationWorkflowNodeSampleOutput",
        "searchWorkflows", "searchIntegrationWorkflows",
        "updateWorkflow", "updateIntegrationWorkflow");

    static final Map<String, String> AUTOMATION_MCP_TOOL_NAMES = Map.of(
        "createProjectWorkflow", "createEmbeddedAutomationWorkflow",
        "getWorkflow", "getEmbeddedAutomationWorkflow",
        "listWorkflows", "listEmbeddedAutomationWorkflows",
        "saveWorkflowNodeSampleOutput", "saveEmbeddedAutomationWorkflowNodeSampleOutput",
        "updateWorkflow", "updateEmbeddedAutomationWorkflow");

    static final Set<String> ENVIRONMENT_SCOPED_TOOL_NAMES = Set.of(
        "createEmbeddedAutomationWorkflow", "createIntegrationWorkflow",
        "saveEmbeddedAutomationWorkflowNodeSampleOutput", "saveIntegrationWorkflowNodeSampleOutput",
        "updateEmbeddedAutomationWorkflow", "updateIntegrationWorkflow");

    static final Set<String> ADMIN_TOOL_NAMES = Set.of(
        "createEmbeddedAutomationCodeWorkflow", "createEmbeddedAutomationWorkflow", "createIntegrationCodeWorkflow",
        "getEmbeddedAutomationCodeWorkflowSource", "getIntegrationCodeWorkflowSource",
        "listEmbeddedAutomationCodeWorkflows", "listEmbeddedAutomationWorkflows", "listIntegrationCodeWorkflows",
        "updateEmbeddedAutomationCodeWorkflowSource", "updateIntegrationCodeWorkflowSource");

    private static final Pattern TOOL_NAME_PATTERN = toolNamePattern(MCP_TOOL_NAMES);

    private static final Pattern AUTOMATION_TOOL_NAME_PATTERN = toolNamePattern(AUTOMATION_MCP_TOOL_NAMES);

    private static final String INSTRUCTIONS = ToolInstructionsUtils.read("instructions_embedded_integration_mcp.txt");

    private static final String AUTOMATION_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_embedded_automation_mcp.txt");

    private static final String CODE_WORKFLOW_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_embedded_code_workflow_mcp.txt");

    private static final String AUTOMATION_CODE_WORKFLOW_INSTRUCTIONS =
        ToolInstructionsUtils.read("instructions_embedded_automation_code_workflow_mcp.txt");

    @Bean
    McpServerToolCallbackContributor embeddedMcpContributor(
        ObjectProvider<AutomationProjectFacade> automationProjectFacadeProvider,
        ObjectProvider<EmbeddedAutomationCodeWorkflowTools> embeddedAutomationCodeWorkflowToolsProvider,
        ObjectProvider<EmbeddedAutomationTools> embeddedAutomationToolsProvider,
        ObjectProvider<IntegrationCodeWorkflowTools> integrationCodeWorkflowToolsProvider,
        ObjectProvider<IntegrationTools> integrationToolsProvider,
        ObjectProvider<IntegrationWorkflowFacade> integrationWorkflowFacadeProvider,
        ObjectProvider<IntegrationWorkflowTools> integrationWorkflowToolsProvider,
        ObjectProvider<ProjectWorkflowFacade> projectWorkflowFacadeProvider,
        ObjectProvider<ProjectWorkflowTools> projectWorkflowToolsProvider,
        ObjectProvider<ReadEmbeddedAutomationCodeWorkflowTools> readEmbeddedAutomationCodeWorkflowToolsProvider,
        ObjectProvider<ReadIntegrationCodeWorkflowTools> readIntegrationCodeWorkflowToolsProvider) {

        WorkflowViewerShaper workflowViewerShaper = new WorkflowViewerShaper(projectWorkflowFacadeProvider);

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

                if (toolNames.contains("updateIntegrationCodeWorkflowSource")) {
                    instructions.add(CODE_WORKFLOW_INSTRUCTIONS);
                }

                if (toolNames.contains("updateEmbeddedAutomationCodeWorkflowSource")) {
                    instructions.add(AUTOMATION_CODE_WORKFLOW_INSTRUCTIONS);
                }

                return instructions;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    "getEmbeddedAutomationCodeWorkflowSource",
                    new McpAppUiDescriptor(
                        CODE_WORKFLOW_VIEWER_URI, "ByteChef Code Workflow Viewer",
                        "Read-only code workflow source rendered while code workflows are read via MCP tools",
                        "getEmbeddedAutomationCodeWorkflowSource shows the source of an Embedded code workflow " +
                            "automation (find its id by name with listEmbeddedAutomationCodeWorkflows)",
                        EmbeddedMcpContributorConfiguration::shapeCodeWorkflow),
                    "getEmbeddedAutomationWorkflow",
                    new McpAppUiDescriptor(
                        WORKFLOW_VIEWER_URI, "ByteChef Workflow Viewer",
                        "Read-only workflow canvas rendered while workflows are built via MCP tools",
                        "getEmbeddedAutomationWorkflow shows the canvas of an Embedded automation workflow (find its " +
                            "id by name with listEmbeddedAutomationWorkflows)",
                        workflowViewerShaper::shape),
                    "getIntegrationCodeWorkflowSource",
                    new McpAppUiDescriptor(
                        CODE_WORKFLOW_VIEWER_URI, "ByteChef Code Workflow Viewer",
                        "Read-only code workflow source rendered while code workflows are read via MCP tools",
                        "getIntegrationCodeWorkflowSource shows the source of a code workflow integration (find its " +
                            "id by name with listIntegrationCodeWorkflows)",
                        EmbeddedMcpContributorConfiguration::shapeCodeWorkflow),
                    "getIntegrationWorkflow",
                    new McpAppUiDescriptor(
                        WORKFLOW_VIEWER_URI, "ByteChef Workflow Viewer",
                        "Read-only workflow canvas rendered while workflows are built via MCP tools",
                        "getIntegrationWorkflow shows the canvas of an integration workflow (find its id by name " +
                            "with listIntegrationWorkflows or searchIntegrationWorkflows)",
                        resultText -> shapeWorkflow(resultText, integrationWorkflowFacadeProvider)));
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return ADMIN_TOOL_NAMES.contains(toolName);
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

                IntegrationCodeWorkflowTools integrationCodeWorkflowTools =
                    integrationCodeWorkflowToolsProvider.getIfAvailable();
                ReadIntegrationCodeWorkflowTools readIntegrationCodeWorkflowTools =
                    readIntegrationCodeWorkflowToolsProvider.getIfAvailable();

                if (integrationCodeWorkflowTools != null && readIntegrationCodeWorkflowTools != null) {
                    toolCallbacks.addAll(
                        List.of(ToolCallbacks.from(integrationCodeWorkflowTools, readIntegrationCodeWorkflowTools)));
                }

                EmbeddedAutomationCodeWorkflowTools embeddedAutomationCodeWorkflowTools =
                    embeddedAutomationCodeWorkflowToolsProvider.getIfAvailable();
                ReadEmbeddedAutomationCodeWorkflowTools readEmbeddedAutomationCodeWorkflowTools =
                    readEmbeddedAutomationCodeWorkflowToolsProvider.getIfAvailable();

                if (embeddedAutomationCodeWorkflowTools != null && readEmbeddedAutomationCodeWorkflowTools != null) {
                    toolCallbacks.addAll(
                        List.of(
                            ToolCallbacks.from(
                                embeddedAutomationCodeWorkflowTools, readEmbeddedAutomationCodeWorkflowTools)));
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

    private static ErrorType toErrorType(ExecutionException exception) {
        return new AbstractErrorType(exception.getEntityClass(), exception.getErrorKey()) {};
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
        private final Pattern toolNamePattern;
        private final Map<String, String> toolNames;

        private McpNamedToolCallback(ToolCallback delegate, Map<String, String> toolNames, Pattern toolNamePattern) {
            this.delegate = delegate;
            this.toolNamePattern = toolNamePattern;
            this.toolNames = toolNames;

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
            try {
                return delegate.call(toolInput);
            } catch (ToolExecutionException exception) {
                throw toMcpToolExecutionException(exception);
            }
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            try {
                return delegate.call(toolInput, toolContext);
            } catch (ToolExecutionException exception) {
                throw toMcpToolExecutionException(exception);
            }
        }

        private ToolExecutionException toMcpToolExecutionException(ToolExecutionException exception) {
            if (!(exception.getCause() instanceof ExecutionException cause) || cause.getMessage() == null) {
                return exception;
            }

            return new ToolExecutionException(
                toolDefinition,
                new ExecutionException(
                    toMcpToolNames(cause.getMessage(), toolNames, toolNamePattern), cause, toErrorType(cause)));
        }
    }

    private static @Nullable Map<String, Object> shapeCodeWorkflow(String resultText) {
        return Map.of("source", toSource(resultText));
    }

    private static @Nullable Map<String, Object> shapeWorkflow(
        String resultText, ObjectProvider<IntegrationWorkflowFacade> integrationWorkflowFacadeProvider) {

        Map<String, ?> result = JsonUtils.readMap(resultText);

        Object definitionValue = result.get(DEFINITION);

        if (definitionValue == null && result.get("workflow_id") instanceof String workflowId) {
            definitionValue = loadDefinition(workflowId, integrationWorkflowFacadeProvider);
        }

        Map<String, ?> definition = toDefinition(definitionValue);

        if (definition == null) {
            return null;
        }

        return Map.of(DEFINITION, definition);
    }

    private static @Nullable String loadDefinition(
        String workflowId, ObjectProvider<IntegrationWorkflowFacade> integrationWorkflowFacadeProvider) {

        IntegrationWorkflowFacade integrationWorkflowFacade = integrationWorkflowFacadeProvider.getIfAvailable();

        if (integrationWorkflowFacade == null) {
            return null;
        }

        try {
            IntegrationWorkflowDTO integrationWorkflowDTO = integrationWorkflowFacade.getIntegrationWorkflow(
                workflowId);

            return integrationWorkflowDTO.getDefinition();
        } catch (RuntimeException exception) {
            log.warn(
                "Could not load the definition of integration workflow {} for the workflow viewer", workflowId,
                exception);

            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> toDefinition(@Nullable Object definition) {
        if (definition instanceof String string && StringUtils.isNotBlank(string)) {
            return JsonUtils.readMap(string);
        }

        if (definition instanceof Map<?, ?> map) {
            return (Map<String, ?>) map;
        }

        return null;
    }

    private static String toSource(String resultText) {
        if (!resultText.startsWith("\"")) {
            return resultText;
        }

        try {
            return JsonUtils.read(resultText, String.class);
        } catch (RuntimeException exception) {
            return resultText;
        }
    }
}
