/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.config;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.workflow.execution.tool.IntegrationWorkflowExecutionTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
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
public class EmbeddedWorkflowExecutionMcpContributorConfiguration {

    static final String WORKFLOW_EXECUTION_VIEWER_URI = "ui://bytechef/workflow-execution-viewer";

    private static final String CHILDREN = "children";
    private static final String ERROR = "error";
    private static final String INTEGRATION_NAME = "integrationName";
    private static final String ITERATIONS = "iterations";
    private static final String NAME = "name";
    private static final String SUBFLOW = "subflow";
    private static final String TASK_EXECUTIONS = "taskExecutions";
    private static final String INSTRUCTIONS = ToolInstructionsUtils.read(
        "instructions_embedded_workflow_execution_mcp.txt");

    @Bean
    McpServerToolCallbackContributor embeddedWorkflowExecutionMcpContributor(
        ObjectProvider<IntegrationWorkflowExecutionTools> integrationWorkflowExecutionToolsProvider) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.contains("getIntegrationWorkflowExecution")) {
                    return List.of();
                }

                return List.of(INSTRUCTIONS);
            }

            @Override
            public Map<String, McpAppUiDescriptor> getMcpAppUiDescriptors() {
                return Map.of(
                    "getIntegrationWorkflowExecution",
                    new McpAppUiDescriptor(
                        WORKFLOW_EXECUTION_VIEWER_URI, "ByteChef Workflow Execution Viewer",
                        "Read-only workflow execution timeline rendered while executions are read via MCP tools",
                        "getIntegrationWorkflowExecution shows an integration workflow run's status, timing and the " +
                            "input, output and error of each task (find its id with " +
                            "listIntegrationWorkflowExecutions)",
                        EmbeddedWorkflowExecutionMcpContributorConfiguration::shapeWorkflowExecution));
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools =
                    integrationWorkflowExecutionToolsProvider.getIfAvailable();

                if (integrationWorkflowExecutionTools == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : ToolCallbacks.from(integrationWorkflowExecutionTools)) {
                    toolCallbacks.add(new EnvironmentScopedToolCallback(toolCallback));
                }

                return toolCallbacks;
            }
        };
    }

    static @Nullable Map<String, Object> shapeWorkflowExecution(String resultText) {
        Map<String, ?> result = JsonUtils.readMap(resultText);

        if (!(result.get(TASK_EXECUTIONS) instanceof List<?> taskExecutions)) {
            return null;
        }

        List<Map<String, Object>> shapedTaskExecutions = new ArrayList<>();

        addTaskExecutions(taskExecutions, "", shapedTaskExecutions);

        Map<String, Object> structuredContent = new LinkedHashMap<>(result);

        structuredContent.put("projectName", structuredContent.remove(INTEGRATION_NAME));
        structuredContent.put(TASK_EXECUTIONS, shapedTaskExecutions);

        return structuredContent;
    }

    private static void addTaskExecutions(
        @Nullable Object taskExecutions, String namePrefix, List<Map<String, Object>> shapedTaskExecutions) {

        if (!(taskExecutions instanceof List<?> taskExecutionList)) {
            return;
        }

        for (Object taskExecution : taskExecutionList) {
            if (taskExecution instanceof Map<?, ?> taskExecutionMap) {
                addTaskExecution(taskExecutionMap, namePrefix, shapedTaskExecutions);
            }
        }
    }

    private static void addTaskExecution(
        Map<?, ?> taskExecution, String namePrefix, List<Map<String, Object>> shapedTaskExecutions) {

        Map<String, Object> shapedTaskExecution = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : taskExecution.entrySet()) {
            shapedTaskExecution.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        Object children = shapedTaskExecution.remove(CHILDREN);
        Object iterations = shapedTaskExecution.remove(ITERATIONS);
        Object subflow = shapedTaskExecution.remove(SUBFLOW);

        String name = namePrefix + Objects.requireNonNullElse(shapedTaskExecution.get(NAME), "Unnamed task");

        shapedTaskExecution.put(NAME, name);

        shapedTaskExecutions.add(shapedTaskExecution);

        addTaskExecutions(children, name + " / ", shapedTaskExecutions);

        if (iterations instanceof List<?> iterationList) {
            int iterationNumber = 1;

            for (Object iteration : iterationList) {
                addTaskExecutions(iteration, name + " [" + iterationNumber + "] / ", shapedTaskExecutions);

                iterationNumber++;
            }
        }

        if (subflow instanceof Map<?, ?> subflowMap) {
            if (shapedTaskExecution.get(ERROR) == null) {
                shapedTaskExecution.put(ERROR, subflowMap.get(ERROR));
            }

            addTaskExecutions(subflowMap.get(TASK_EXECUTIONS), name + " / ", shapedTaskExecutions);
        }
    }
}
