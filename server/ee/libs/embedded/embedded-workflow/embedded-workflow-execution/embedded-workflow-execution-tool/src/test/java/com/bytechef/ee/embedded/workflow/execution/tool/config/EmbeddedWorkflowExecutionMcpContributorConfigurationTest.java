/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.tool.IntegrationWorkflowExecutionTools;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionDetailInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowSubflowExecutionInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTaskExecutionInfo;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedWorkflowExecutionMcpContributorConfigurationTest {

    private static final Instant START_DATE = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant END_DATE = Instant.parse("2026-12-01T10:00:04Z");

    @Test
    void testManagementMcpGetsEnvironmentScopedToolsForEmbeddedAdminsOnly() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(
            new IntegrationWorkflowExecutionTools(
                mock(IntegrationWorkflowExecutionFacade.class), mock(TaskExecutionService.class)));

        List<ToolCallback> toolCallbacks = mcpServerToolCallbackContributor.getToolCallbacks();

        assertThat(toolCallbacks).allMatch(EnvironmentScopedToolCallback.class::isInstance);
        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder("getIntegrationWorkflowExecution", "listIntegrationWorkflowExecutions");
        assertThat(mcpServerToolCallbackContributor.getPlatformTypes("getIntegrationWorkflowExecution"))
            .containsExactly(PlatformType.EMBEDDED);
        assertThat(mcpServerToolCallbackContributor.isAdminRequired("getIntegrationWorkflowExecution")).isTrue();
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("getIntegrationWorkflowExecution")))
            .hasSize(1);
        assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void testGetIntegrationWorkflowExecutionOpensInTheWorkflowExecutionViewer() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(null);

        Map<String, McpAppUiDescriptor> descriptors = mcpServerToolCallbackContributor.getMcpAppUiDescriptors();

        assertThat(descriptors).containsOnlyKeys("getIntegrationWorkflowExecution");

        McpAppUiDescriptor descriptor = descriptors.get("getIntegrationWorkflowExecution");

        assertThat(descriptor.resourceUri())
            .isEqualTo(EmbeddedWorkflowExecutionMcpContributorConfiguration.WORKFLOW_EXECUTION_VIEWER_URI);
    }

    @Test
    void testAbsentToolsContributeNothing() {
        McpServerToolCallbackContributor mcpServerToolCallbackContributor = createContributor(null);

        assertThat(mcpServerToolCallbackContributor.getToolCallbacks()).isEmpty();
    }

    @Test
    void testShapeWorkflowExecutionRenamesTheIntegrationForTheViewer() {
        Map<String, Object> structuredContent = shape(
            List.of(taskExecution("Get user", "404 Not Found", List.of(), List.of(), null)));

        assertThat(structuredContent)
            .containsEntry("id", 7)
            .containsEntry("workflowLabel", "Sync contacts")
            .containsEntry("projectName", "Slack")
            .containsEntry("status", "FAILED")
            .containsEntry("startDate", "2026-12-01T10:00:00Z")
            .doesNotContainKey("integrationName");
        assertThat(getTaskExecutions(structuredContent))
            .singleElement()
            .satisfies(taskExecution -> assertThat(taskExecution)
                .containsEntry("name", "Get user")
                .containsEntry("startDate", "2026-12-01T10:00:00Z")
                .containsEntry("endDate", "2026-12-01T10:00:04Z")
                .containsEntry("executionTime", 4000)
                .containsEntry("input", Map.of("userId", 42))
                .containsEntry("error", "404 Not Found"));
    }

    @Test
    void testShapeWorkflowExecutionListsNestedTasksAfterTheirParent() {
        IntegrationWorkflowTaskExecutionInfo leafTaskExecution = taskExecution(
            "Get user", null, List.of(), List.of(), null);

        Map<String, Object> structuredContent = shape(
            List.of(
                taskExecution("Condition", null, List.of(leafTaskExecution), List.of(), null),
                taskExecution(
                    "Loop", null, List.of(), List.of(List.of(leafTaskExecution), List.of(leafTaskExecution)), null),
                taskExecution(
                    "Call workflow", null, List.of(), List.of(),
                    new IntegrationWorkflowSubflowExecutionInfo(
                        8L, "subflow", "FAILED", "Subflow failed", List.of(leafTaskExecution)))));

        List<Map<String, Object>> taskExecutions = getTaskExecutions(structuredContent);

        assertThat(taskExecutions)
            .extracting(taskExecution -> taskExecution.get("name"))
            .containsExactly(
                "Condition", "Condition / Get user", "Loop", "Loop [1] / Get user", "Loop [2] / Get user",
                "Call workflow", "Call workflow / Get user");
        assertThat(taskExecutions)
            .allSatisfy(
                taskExecution -> assertThat(taskExecution).doesNotContainKeys("children", "iterations", "subflow"));
        assertThat(taskExecutions.get(5)).containsEntry("error", "Subflow failed");
    }

    @Test
    void testShapeWorkflowExecutionReturnsNullForAnErrorResult() {
        assertThat(EmbeddedWorkflowExecutionMcpContributorConfiguration
            .shapeWorkflowExecution(JsonUtils.write(Map.of("error", "not found")))).isNull();
    }

    @SuppressWarnings("unchecked")
    private static McpServerToolCallbackContributor createContributor(
        IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools) {

        ObjectProvider<IntegrationWorkflowExecutionTools> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(integrationWorkflowExecutionTools);

        EmbeddedWorkflowExecutionMcpContributorConfiguration configuration =
            new EmbeddedWorkflowExecutionMcpContributorConfiguration();

        return configuration.embeddedWorkflowExecutionMcpContributor(provider);
    }

    private static Map<String, Object> shape(List<IntegrationWorkflowTaskExecutionInfo> taskExecutions) {
        IntegrationWorkflowExecutionDetailInfo detailInfo = new IntegrationWorkflowExecutionDetailInfo(
            7L, "workflow", "Sync contacts", "Slack", 1, 3L, 42L, "FAILED", START_DATE, END_DATE, null, null,
            taskExecutions);

        return Objects.requireNonNull(
            EmbeddedWorkflowExecutionMcpContributorConfiguration.shapeWorkflowExecution(JsonUtils.write(detailInfo)));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getTaskExecutions(Map<String, Object> structuredContent) {
        return (List<Map<String, Object>>) structuredContent.get("taskExecutions");
    }

    private static IntegrationWorkflowTaskExecutionInfo taskExecution(
        String name, @Nullable String error, List<IntegrationWorkflowTaskExecutionInfo> children,
        List<List<IntegrationWorkflowTaskExecutionInfo>> iterations,
        @Nullable IntegrationWorkflowSubflowExecutionInfo subflow) {

        return new IntegrationWorkflowTaskExecutionInfo(
            name, "httpClient/v1/get", error == null ? "COMPLETED" : "FAILED", START_DATE, END_DATE, 4000L,
            Map.of("userId", 42), null, error, children, iterations, subflow, false);
    }
}
