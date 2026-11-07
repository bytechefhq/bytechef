/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.ee.platform.customcomponent.tool.ReadCustomComponentTools;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class CodeCustomComponentViewerMcpContributorConfiguration {

    static final String CODE_WORKFLOW_VIEWER_URI = "ui://bytechef/code-workflow-viewer";

    static final String CUSTOM_COMPONENT_VIEWER_URI = "ui://bytechef/custom-component-viewer";

    @Bean
    McpServerToolCallbackContributor codeCustomComponentViewerMcpContributor(
        ObjectProvider<ProjectCodeWorkflowFacade> projectCodeWorkflowFacadeProvider,
        ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
        ObjectProvider<CustomComponentFacade> customComponentFacadeProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                List<ToolCallback> toolCallbacks = new ArrayList<>();

                ProjectCodeWorkflowFacade projectCodeWorkflowFacade =
                    projectCodeWorkflowFacadeProvider.getIfAvailable();
                ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier =
                    projectCodeWorkflowInfoSupplierProvider.getIfAvailable();

                if (projectCodeWorkflowFacade != null && projectCodeWorkflowInfoSupplier != null) {
                    toolCallbacks.addAll(List.of(ToolCallbacks.from(
                        new ReadCodeWorkflowTools(projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier))));
                }

                CustomComponentFacade customComponentFacade = customComponentFacadeProvider.getIfAvailable();

                if (customComponentFacade != null) {
                    toolCallbacks.addAll(List.of(ToolCallbacks.from(
                        new ReadCustomComponentTools(customComponentFacade))));
                }

                return toolCallbacks;
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    "getCodeWorkflowSource",
                    new McpAppUiDescriptor(
                        CODE_WORKFLOW_VIEWER_URI, "ByteChef Code Workflow Viewer",
                        "Read-only code workflow source rendered while code workflows are read via MCP tools",
                        "getCodeWorkflowSource shows the source of a code workflow project (find its id by name with listCodeWorkflows)",
                        CodeCustomComponentViewerMcpContributorConfiguration::shapeCodeWorkflow),
                    "getCustomComponentSource",
                    new McpAppUiDescriptor(
                        CUSTOM_COMPONENT_VIEWER_URI, "ByteChef Custom Component Viewer",
                        "Read-only custom component source rendered while custom components are read via MCP tools",
                        "getCustomComponentSource shows the source of a custom component (find its id by name with listCustomComponents)",
                        CodeCustomComponentViewerMcpContributorConfiguration::shapeCustomComponent));
            }
        };
    }

    private static @Nullable Map<String, Object> shapeCodeWorkflow(String resultText) {
        return Map.of("source", toSource(resultText));
    }

    private static @Nullable Map<String, Object> shapeCustomComponent(String resultText) {
        return Map.of("source", toSource(resultText));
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
