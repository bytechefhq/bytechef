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

package com.bytechef.automation.workflow.execution.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.automation.ai.tool.GrantingPermissionService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.ScopedProjectGuard;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.tool.model.WorkflowExecutionDetailInfo;
import com.bytechef.automation.workflow.execution.tool.model.WorkflowExecutionSummary;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowExecutionToolsTest {

    private static final long OWN_PROJECT_ID = 7L;

    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);

    private final ProjectWorkflowExecutionFacade facade = mock(ProjectWorkflowExecutionFacade.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowExecutionTools workflowExecutionTools = new WorkflowExecutionTools(
        facade, new ScopedProjectGuard(new GrantingPermissionService(), projectOwnershipService, projectWorkflowService,
            mock(ScopedConnectionGuard.class)));

    @Test
    void testGetWorkflowExecutionMapsTaskFailure() {
        Job job = new Job();
        job.setId(7L);
        job.setStatus(Job.Status.FAILED);
        job.setWorkflowId("wf-1");

        TaskExecution taskExecution = TaskExecution.builder()
            .id(11L)
            .workflowTask(new WorkflowTask(
                Map.of("label", "Get user", "name", "getUser", "type", "httpClient/v1/get")))
            .status(TaskExecution.Status.FAILED)
            .error(new ExecutionError("boom", List.of("at x", "at y")))
            .build();

        TaskExecutionDTO taskExecutionDTO = new TaskExecutionDTO(
            taskExecution, "HTTP Client", "icon", Map.of("url", "https://x"), null, null);

        JobDTO jobDTO = new JobDTO(job, Map.of(), List.of(taskExecutionDTO));

        Project project = new Project();
        project.setName("Demo");
        project.setWorkspaceId(42L);

        Workflow workflow = new Workflow("{\"label\": \"My Workflow\", \"tasks\": []}", Format.JSON);

        WorkflowExecutionDTO dto = new WorkflowExecutionDTO(7L, project, null, null, jobDTO, workflow, null);

        when(facade.getWorkflowExecution(7L)).thenReturn(dto);

        ToolContext toolContext = new ToolContext(Map.of(WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        WorkflowExecutionDetailInfo result = workflowExecutionTools.getWorkflowExecution(7L, toolContext);

        assertThat(result.id()).isEqualTo(7L);
        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.workflowLabel()).isEqualTo("My Workflow");
        assertThat(result.taskExecutions()).hasSize(1);
        assertThat(result.taskExecutions()
            .get(0)
            .error()).isEqualTo("boom");
        assertThat(result.taskExecutions()
            .get(0)
            .name()).isEqualTo("Get user");
        assertThat(result.taskExecutions()
            .get(0)
            .type()).isEqualTo("httpClient/v1/get");
    }

    @Test
    void testGetWorkflowExecutionDeniesCrossWorkspaceAccess() {
        Job job = new Job();
        job.setId(7L);
        job.setStatus(Job.Status.COMPLETED);

        JobDTO jobDTO = new JobDTO(job, Map.of(), List.of());

        Project project = new Project();
        project.setName("Other workspace");
        project.setWorkspaceId(99L);

        WorkflowExecutionDTO dto = new WorkflowExecutionDTO(7L, project, null, null, jobDTO, null, null);

        when(facade.getWorkflowExecution(7L)).thenReturn(dto);

        ToolContext toolContext = new ToolContext(Map.of(WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("not found");
    }

    @Test
    void testListWorkflowExecutionsScopesByWorkspaceFromToolContext() {
        Job job = new Job();
        job.setId(7L);
        job.setStatus(Job.Status.COMPLETED);

        JobDTO jobDTO = new JobDTO(job, Map.of(), List.of());

        Project project = new Project();
        project.setName("Demo");
        project.setWorkspaceId(42L);

        Workflow workflow = new Workflow("{\"label\": \"My Workflow\", \"tasks\": []}", Format.JSON);

        WorkflowExecutionDTO dto = new WorkflowExecutionDTO(7L, project, null, null, jobDTO, workflow, null);

        Page<WorkflowExecutionDTO> page = new PageImpl<>(List.of(dto));

        when(
            facade.getWorkflowExecutions(
                eq(false), eq(2L), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq(42L),
                anyInt()))
                    .thenReturn(page);

        ToolContext toolContext = new ToolContext(
            Map.of(
                WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L,
                WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, 2L));

        List<WorkflowExecutionSummary> result =
            workflowExecutionTools.listWorkflowExecutions(null, null, toolContext);

        assertThat(result).hasSize(1);
        assertThat(result.get(0)
            .id()).isEqualTo(7L);
        assertThat(result.get(0)
            .status()).isEqualTo("COMPLETED");
    }

    @Test
    void testListWorkflowExecutionsHidesTheTriggerExecutionIdOfARunThatNeverStarted() {
        Project project = new Project();
        project.setWorkspaceId(42L);

        TriggerExecution triggerExecution = new TriggerExecution();

        triggerExecution.setId(7L);
        triggerExecution.setError(new ExecutionError("Invalid credentials", List.of()));
        triggerExecution.setRetryDelay("1s");
        triggerExecution.setWorkflowTrigger(new WorkflowTrigger(Map.of("name", "trigger", "type", "manual/v1/manual")));

        TriggerExecutionDTO triggerExecutionDTO = new TriggerExecutionDTO(
            triggerExecution, "Trigger", null, Map.of(), null);

        WorkflowExecutionDTO workflowExecutionDTO = new WorkflowExecutionDTO(
            7L, project, null, null, null, null, triggerExecutionDTO);

        when(
            facade.getWorkflowExecutions(
                eq(false), isNull(), eq(Job.Status.FAILED), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), eq(42L), anyInt()))
                    .thenReturn(new PageImpl<>(List.of(workflowExecutionDTO)));

        ToolContext toolContext = new ToolContext(Map.of(WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        List<WorkflowExecutionSummary> result = workflowExecutionTools.listWorkflowExecutions(
            "FAILED", null, toolContext);

        assertThat(result).hasSize(1);

        WorkflowExecutionSummary workflowExecutionSummary = result.getFirst();

        assertThat(workflowExecutionSummary.id()).isNull();
        assertThat(workflowExecutionSummary.status()).isNull();
        assertThat(workflowExecutionSummary.triggerError()).isEqualTo("Invalid credentials");
    }

    @Test
    void testListWorkflowExecutionsDropsTheRunsOfAWorkflowOfAnotherWorkspace() {
        Job job = new Job();
        job.setId(8L);
        job.setStatus(Job.Status.FAILED);

        JobDTO jobDTO = new JobDTO(job, Map.of(), List.of());

        Project project = new Project();
        project.setName("Other workspace");
        project.setWorkspaceId(99L);

        WorkflowExecutionDTO dto = new WorkflowExecutionDTO(8L, project, null, null, jobDTO, null, null);

        when(
            facade.getWorkflowExecutions(
                eq(false), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq("foreign-workflow"),
                isNull(), eq(42L), anyInt()))
                    .thenReturn(new PageImpl<>(List.of(dto)));

        ToolContext toolContext = new ToolContext(Map.of(WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        List<WorkflowExecutionSummary> result =
            workflowExecutionTools.listWorkflowExecutions(null, "foreign-workflow", toolContext);

        assertThat(result).isEmpty();
    }

    @Test
    void testGetWorkflowExecutionRefusesWhenWorkspaceMissing() {
        ToolContext toolContext = new ToolContext(Map.of());

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Workspace context unavailable")
            .hasMessageNotContaining("not found");
        verifyNoInteractions(facade);
    }

    @Test
    void testListWorkflowExecutionsRefusesWhenWorkspaceMissing() {
        ToolContext toolContext = new ToolContext(Map.of());

        assertThatThrownBy(() -> workflowExecutionTools.listWorkflowExecutions(null, null, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Workspace context unavailable");
        verifyNoInteractions(facade);
    }

    @Test
    void testListWorkflowExecutionsRejectsAnUnknownJobStatus() {
        ToolContext toolContext = new ToolContext(
            Map.of(WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        assertThatThrownBy(() -> workflowExecutionTools.listWorkflowExecutions("FAILURE", null, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("FAILURE")
            .hasMessageContaining("FAILED");
    }

    @Test
    void testScopedRunReadsAnExecutionOfItsOwnProjectWithoutAWorkspace() {
        when(facade.getWorkflowExecution(7L)).thenReturn(newExecution(OWN_PROJECT_ID));

        WorkflowExecutionDetailInfo result = workflowExecutionTools.getWorkflowExecution(7L, scopedToolContext());

        assertThat(result.id()).isEqualTo(7L);
    }

    @Test
    void testScopedRunCannotReadAnExecutionOfAnotherProject() {
        when(facade.getWorkflowExecution(7L)).thenReturn(newExecution(9L));

        ToolContext toolContext = new ToolContext(
            Map.of(
                ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID,
                WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L));

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("not found");
    }

    @Test
    void testScopedRunListsOnlyTheExecutionsOfItsOwnProject() {
        when(
            facade.getWorkflowExecutions(
                isNull(), isNull(), isNull(), isNull(), isNull(), eq(OWN_PROJECT_ID), isNull(), isNull(), isNull(),
                anyLong(), anyInt()))
                    .thenReturn(new PageImpl<>(List.of(newExecution(OWN_PROJECT_ID))));

        List<WorkflowExecutionSummary> result =
            workflowExecutionTools.listWorkflowExecutions(null, null, scopedToolContext());

        assertThat(result).hasSize(1);
    }

    @Test
    void testScopedRunCannotListTheExecutionsOfAWorkflowOfAnotherProject() {
        when(projectWorkflowService.getWorkflowProjectWorkflow("wf-other"))
            .thenReturn(new ProjectWorkflow(9L, 1, "wf-other"));

        assertThatThrownBy(() -> workflowExecutionTools.listWorkflowExecutions(null, "wf-other", scopedToolContext()))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("was not found in this chat's project");

        verifyNoInteractions(facade);
    }

    @Test
    void testGetWorkflowExecutionHidesARunDeployedInAnotherEnvironment() {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);

        when(facade.getWorkflowExecution(7L)).thenReturn(newWorkspaceExecution(projectDeployment));

        ToolContext toolContext = new ToolContext(
            Map.of(
                WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L,
                WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, (long) Environment.DEVELOPMENT.ordinal()));

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Workflow execution 7 not found");

        verify(facade, never()).getWorkflowExecutionTaskExecution(anyLong(), anyLong());
    }

    @Test
    void testGetWorkflowExecutionHidesATestRunOutsideTheDevelopmentEnvironment() {
        when(facade.getWorkflowExecution(7L)).thenReturn(newWorkspaceExecution(null));

        ToolContext productionToolContext = new ToolContext(
            Map.of(
                WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L,
                WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, (long) Environment.PRODUCTION.ordinal()));

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, productionToolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Workflow execution 7 not found");

        ToolContext developmentToolContext = new ToolContext(
            Map.of(
                WorkflowExecutionToolContextKeys.WORKSPACE_ID, 42L,
                WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, (long) Environment.DEVELOPMENT.ordinal()));

        assertThat(workflowExecutionTools.getWorkflowExecution(7L, developmentToolContext)
            .id()).isEqualTo(7L);
    }

    @Test
    void testScopedRunCannotReadARunDeployedInAnotherEnvironment() {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.PRODUCTION);

        Job job = new Job();

        job.setId(7L);
        job.setStatus(Job.Status.COMPLETED);

        Project project = new Project();

        project.setId(OWN_PROJECT_ID);

        when(facade.getWorkflowExecution(7L)).thenReturn(
            new WorkflowExecutionDTO(
                7L, project, projectDeployment, null, new JobDTO(job, Map.of(), List.of()), null, null));

        ToolContext toolContext = new ToolContext(
            Map.of(
                ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID,
                WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, (long) Environment.DEVELOPMENT.ordinal()));

        assertThatThrownBy(() -> workflowExecutionTools.getWorkflowExecution(7L, toolContext))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Workflow execution 7 not found");
    }

    private static WorkflowExecutionDTO newWorkspaceExecution(@Nullable ProjectDeployment projectDeployment) {
        Job job = new Job();

        job.setId(7L);
        job.setStatus(Job.Status.COMPLETED);

        Project project = new Project();

        project.setName("Demo");
        project.setWorkspaceId(42L);

        return new WorkflowExecutionDTO(
            7L, project, projectDeployment, null, new JobDTO(job, Map.of(), List.of()), null, null);
    }

    private static WorkflowExecutionDTO newExecution(long projectId) {
        Job job = new Job();

        job.setId(7L);
        job.setStatus(Job.Status.COMPLETED);

        Project project = new Project();

        project.setId(projectId);
        project.setName("Demo");

        return new WorkflowExecutionDTO(
            7L, project, null, null, new JobDTO(job, Map.of(), List.of()), null, null);
    }

    private static ToolContext scopedToolContext() {
        return new ToolContext(Map.of(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID));
    }
}
