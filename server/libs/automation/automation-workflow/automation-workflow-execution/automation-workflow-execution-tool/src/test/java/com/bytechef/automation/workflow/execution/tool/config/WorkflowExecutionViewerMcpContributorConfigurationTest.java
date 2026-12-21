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

package com.bytechef.automation.workflow.execution.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.automation.ai.tool.GrantingPermissionService;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.ScopedProjectGuard;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionTools;
import com.bytechef.automation.workflow.execution.tool.model.WorkflowExecutionSummary;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.domain.PageImpl;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowExecutionViewerMcpContributorConfigurationTest {

    private static final Instant JOB_START = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant JOB_END = Instant.parse("2026-12-01T10:00:04Z");

    private final WorkflowExecutionViewerMcpContributorConfiguration configuration =
        new WorkflowExecutionViewerMcpContributorConfiguration();

    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade =
        mock(ProjectWorkflowExecutionFacade.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);
    private final WorkflowExecutionTools workflowExecutionTools = new WorkflowExecutionTools(
        projectWorkflowExecutionFacade,
        new ScopedProjectGuard(
            new GrantingPermissionService(), mock(ProjectOwnershipService.class), mock(ProjectWorkflowService.class),
            mock(ScopedConnectionGuard.class)));

    @BeforeEach
    void beforeEach() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(42L, "Workspace 42")));
    }

    @Test
    void testContributesTheListAndReadToolsWorkspaceScoped() {
        List<ToolCallback> toolCallbacks = contributor().getToolCallbacks();

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder("listWorkflowExecutions", "getWorkflowExecution");
        assertThat(toolCallbacks)
            .allSatisfy(toolCallback -> {
                assertThat(toolCallback).isInstanceOf(WorkspaceScopedFlatToolCallback.class);
                assertThat(toolCallback.getToolDefinition()
                    .inputSchema()).contains("\"workspaceId\"", "\"environment\"");
            });
    }

    @Test
    void testListWorkflowExecutionsListsTheRunsOfTheRequestedWorkspaceAndEnvironment() {
        when(projectWorkflowExecutionFacade.getWorkflowExecutions(
            false, 1L, null, null, null, null, null, "wf-1", null, 42L, 0)).thenReturn(
                new PageImpl<>(List.of(workflowExecution(42L), workflowExecution(99L))));

        String result = findToolCallback("listWorkflowExecutions").call(
            "{\"workspaceId\":42,\"environment\":\"STAGING\",\"workflowId\":\"wf-1\"}");

        List<WorkflowExecutionSummary> executions = JsonUtils.readList(result, WorkflowExecutionSummary.class);

        assertThat(executions)
            .extracting(WorkflowExecutionSummary::id, WorkflowExecutionSummary::workflowLabel)
            .containsExactly(tuple(7L, "Route leads"));
    }

    @Test
    void testListWorkflowExecutionsRefusesAWorkspaceTheCallerCannotAccess() {
        String result = findToolCallback("listWorkflowExecutions").call("{\"workspaceId\":99}");

        assertThat(result).contains("not accessible");

        verifyNoInteractions(projectWorkflowExecutionFacade);
    }

    @Test
    void testContributesNoToolsWhenTheToolsAreAbsent() {
        McpServerToolCallbackContributor contributor = configuration.workflowExecutionViewerMcpContributor(
            provider(new StaticListableBeanFactory(), WorkflowExecutionTools.class),
            provider(new StaticListableBeanFactory(Map.of("workspaceFacade", workspaceFacade)), WorkspaceFacade.class));

        assertThat(contributor.getToolCallbacks()).isEmpty();
        assertThat(contributor.getMcpAppUiDescriptors()).containsOnlyKeys("getWorkflowExecution", "testWorkflow");
        assertThat(contributor.getMcpAppUiDescriptors()
            .get("getWorkflowExecution")
            .resourceUri())
                .isEqualTo(WorkflowExecutionViewerMcpContributorConfiguration.WORKFLOW_EXECUTION_VIEWER_URI);
    }

    @Test
    void testViewerDescriptorCoversTestWorkflow() {
        Map<String, McpAppUiDescriptor> descriptors = contributor().getMcpAppUiDescriptors();

        assertThat(descriptors).containsKey("testWorkflow");
        assertThat(descriptors.get("testWorkflow")
            .resourceUri()).isEqualTo(WorkflowExecutionViewerMcpContributorConfiguration.WORKFLOW_EXECUTION_VIEWER_URI);

        Map<String, Object> structuredContent = descriptors.get("testWorkflow")
            .structuredContentShaper()
            .apply(
                "{\"testJobId\":7,\"outcome\":\"TIMED_OUT\",\"triggerOutput\":{\"a\":1},\"taskExecutions\":" +
                    "[{\"name\":\"task_1\",\"status\":\"COMPLETED\"}]}");

        assertThat(structuredContent)
            .containsEntry("id", 7)
            .containsEntry("status", "TIMED_OUT")
            .containsEntry("trigger", Map.of("output", Map.of("a", 1), "status", "COMPLETED"))
            .doesNotContainKeys("testJobId", "outcome", "triggerOutput");
        assertThat(structuredContent.get("taskExecutions")).isInstanceOf(List.class);
        assertThat(
            descriptors.get("testWorkflow")
                .structuredContentShaper()
                .apply("{\"error\":\"refused\"}")).isNull();
    }

    @Test
    void testTestWorkflowShaperKeepsTaskTimelineKeys() {
        Map<String, Object> structuredContent = WorkflowExecutionViewerMcpContributorConfiguration
            .shapeWorkflowTestResult(
                "{\"testJobId\":7,\"outcome\":\"COMPLETED\",\"taskExecutions\":[{\"name\":\"task_1\"," +
                    "\"type\":\"testComponent/v1/echo\",\"status\":\"COMPLETED\"," +
                    "\"startDate\":\"2026-12-21T10:00:00Z\",\"endDate\":\"2026-12-21T10:00:02Z\"}]}");

        assertThat(structuredContent).isNotNull();
        assertThat(structuredContent.get("taskExecutions"))
            .isEqualTo(
                List.of(
                    Map.of(
                        "name", "task_1", "type", "testComponent/v1/echo", "status", "COMPLETED", "startDate",
                        "2026-12-21T10:00:00Z", "endDate", "2026-12-21T10:00:02Z")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGetWorkflowExecutionReturnsTheTimelineOfAnExecutionInTheWorkspace() {
        when(projectWorkflowExecutionFacade.getWorkflowExecution(7L)).thenReturn(workflowExecution(42L));
        when(projectWorkflowExecutionFacade.getWorkflowExecutionTaskExecution(7L, 11L)).thenReturn(
            new TaskExecutionDTO(
                taskExecution(), "Get user", "icon", Map.of("url", "https://example.com"), Map.of("status", 404),
                null));

        String result = callGetWorkflowExecution(42L);

        Map<String, Object> structuredContent = Objects.requireNonNull(shape(result));

        assertThat(structuredContent)
            .containsEntry("id", 7)
            .containsEntry("status", "FAILED")
            .containsEntry("workflowLabel", "Route leads")
            .containsEntry("projectName", "Demo")
            .containsEntry("startDate", "2026-12-01T10:00:00Z")
            .containsEntry("endDate", "2026-12-01T10:00:04Z");

        List<Map<String, Object>> taskExecutions = (List<Map<String, Object>>) structuredContent.get("taskExecutions");

        assertThat(taskExecutions).hasSize(1);
        assertThat(taskExecutions.getFirst())
            .containsEntry("name", "Get user")
            .containsEntry("type", "httpClient/v1/get")
            .containsEntry("status", "FAILED")
            .containsEntry("startDate", "2026-12-01T10:00:01Z")
            .containsEntry("endDate", "2026-12-01T10:00:04Z")
            .containsEntry("executionTime", 3000)
            .containsEntry("input", Map.of("url", "https://example.com"))
            .containsEntry("output", Map.of("status", 404))
            .containsEntry("error", "404 Not Found");
    }

    @Test
    void testGetWorkflowExecutionHidesAnExecutionOfAnotherWorkspace() {
        when(projectWorkflowExecutionFacade.getWorkflowExecution(7L)).thenReturn(workflowExecution(99L));

        String result = callGetWorkflowExecution(42L);

        assertThat(result).contains("not found");
        assertThat(shape(result)).isNull();
    }

    @Test
    void testGetWorkflowExecutionHidesARunOfAnotherEnvironment() {
        when(projectWorkflowExecutionFacade.getWorkflowExecution(7L)).thenReturn(
            workflowExecution(42L, projectDeployment(Environment.PRODUCTION)));

        String result = callGetWorkflowExecution(42L);

        assertThat(result).contains("Workflow execution 7 not found");
        assertThat(shape(result)).isNull();

        verify(projectWorkflowExecutionFacade, never()).getWorkflowExecutionTaskExecution(anyLong(), anyLong());
    }

    @Test
    void testGetWorkflowExecutionReadsARunDeployedInTheRequestedEnvironment() {
        when(projectWorkflowExecutionFacade.getWorkflowExecution(7L)).thenReturn(
            workflowExecution(42L, projectDeployment(Environment.DEVELOPMENT)));

        assertThat(shape(callGetWorkflowExecution(42L))).containsEntry("id", 7);
    }

    @Test
    void testGetWorkflowExecutionRefusesAWorkspaceTheCallerCannotAccess() {
        String result = callGetWorkflowExecution(99L);

        assertThat(result).contains("not accessible");

        verify(projectWorkflowExecutionFacade, never()).getWorkflowExecution(anyLong());
    }

    private String callGetWorkflowExecution(long workspaceId) {
        return findToolCallback("getWorkflowExecution").call(
            "{\"workspaceId\":" + workspaceId + ",\"environment\":\"DEVELOPMENT\",\"workflowExecutionId\":7}");
    }

    private ToolCallback findToolCallback(String name) {
        return contributor().getToolCallbacks()
            .stream()
            .filter(toolCallback -> name.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }

    private McpServerToolCallbackContributor contributor() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("workflowExecutionTools", workflowExecutionTools, "workspaceFacade", workspaceFacade));

        return configuration.workflowExecutionViewerMcpContributor(
            provider(beanFactory, WorkflowExecutionTools.class), provider(beanFactory, WorkspaceFacade.class));
    }

    private @Nullable Map<String, Object> shape(String resultText) {
        return contributor().getMcpAppUiDescriptors()
            .get("getWorkflowExecution")
            .structuredContentShaper()
            .apply(resultText);
    }

    private static WorkflowExecutionDTO workflowExecution(long workspaceId) {
        return workflowExecution(workspaceId, null);
    }

    private static WorkflowExecutionDTO workflowExecution(
        long workspaceId, @Nullable ProjectDeployment projectDeployment) {

        Job job = new Job();

        job.setId(7L);
        job.setStatus(Job.Status.FAILED);
        job.setWorkflowId("wf-1");
        job.setStartDate(JOB_START);
        job.setEndDate(JOB_END);

        Project project = new Project();

        project.setName("Demo");
        project.setWorkspaceId(workspaceId);

        return new WorkflowExecutionDTO(
            7L, project, projectDeployment, null,
            new JobDTO(job, Map.of(),
                List.of(new TaskExecutionDTO(taskExecution(), "Get user", "icon", null, null, null))),
            new Workflow("{\"label\": \"Route leads\", \"tasks\": []}", Format.JSON), null);
    }

    private static ProjectDeployment projectDeployment(Environment environment) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);

        return projectDeployment;
    }

    private static TaskExecution taskExecution() {
        TaskExecution taskExecution = TaskExecution.builder()
            .id(11L)
            .workflowTask(new WorkflowTask(Map.of("name", "getUser", "type", "httpClient/v1/get")))
            .status(TaskExecution.Status.FAILED)
            .startDate(Instant.parse("2026-12-01T10:00:01Z"))
            .error(new ExecutionError("404 Not Found", List.of()))
            .build();

        taskExecution.setEndDate(JOB_END);

        return taskExecution;
    }

    private static <T> ObjectProvider<T> provider(StaticListableBeanFactory beanFactory, Class<T> type) {
        return beanFactory.getBeanProvider(type);
    }
}
