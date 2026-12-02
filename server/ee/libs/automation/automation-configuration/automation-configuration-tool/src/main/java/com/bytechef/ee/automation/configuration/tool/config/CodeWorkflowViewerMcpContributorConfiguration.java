/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.ReadCodeWorkflowTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class CodeWorkflowViewerMcpContributorConfiguration {

    static final String CODE_WORKFLOW_VIEWER_URI = "ui://bytechef/code-workflow-viewer";

    private static final Set<String> ADMIN_TOOL_NAMES = Set.of("getCodeWorkflowSource", "listCodeWorkflows");

    @Bean
    McpServerToolCallbackContributor codeWorkflowViewerMcpContributor(
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier, WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(ToolCallbacks.from(
                    new ReadCodeWorkflowTools(
                        projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier, workspaceFacade)));
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return ADMIN_TOOL_NAMES.contains(toolName);
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    "getCodeWorkflowSource",
                    new McpAppUiDescriptor(
                        CODE_WORKFLOW_VIEWER_URI, "ByteChef Code Workflow Viewer",
                        "Read-only code workflow source rendered while code workflows are read via MCP tools",
                        "getCodeWorkflowSource shows the source of a code workflow project (find its id by name with listCodeWorkflows)",
                        CodeWorkflowViewerMcpContributorConfiguration::shapeCodeWorkflow));
            }
        };
    }

    private static @Nullable Map<String, Object> shapeCodeWorkflow(String resultText) {
        if (resultText.startsWith("{")) {
            try {
                Map<String, Object> result = JsonUtils.readMap(resultText, Object.class);

                if (result.get("source") instanceof String source) {
                    return Map.of("source", source);
                }
            } catch (RuntimeException exception) {
                return Map.of("source", resultText);
            }
        }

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
