/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.EmbeddedWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.platform.workflow.execution.dto.FocusPathElementDTO;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(GlobalResponseEntityExceptionHandler.class)
@WebMvcTest(value = WorkflowExecutionApiController.class)
class WorkflowExecutionApiControllerIntTest {

    @MockitoBean
    private EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

    @MockitoBean
    private IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetAnyWorkflowExecutionsPagePassesTheFiltersToTheFacade() throws Exception {
        when(embeddedWorkflowExecutionFacade.getWorkflowExecutions(any(), any(), any(), any(), any(), anyLong(),
            anyInt()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(
            get("/internal/workflow-executions/any")
                .queryParam("workspaceId", "1")
                .queryParam("environmentId", "2")
                .queryParam("jobStatus", "FAILED")
                .queryParam("jobStartDate", "2026-03-10T00:00:00Z")
                .queryParam("connectedUserId", "7")
                .queryParam("pageNumber", "3")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk());

        verify(embeddedWorkflowExecutionFacade).getWorkflowExecutions(
            2L, Job.Status.FAILED, Instant.parse("2026-03-10T00:00:00Z"), null, 7L, 1L, 3);
    }

    @Test
    void testGetAnyWorkflowExecutionsPageReturnsTheSourceOfEachExecution() throws Exception {
        Job automationJob = new Job(5L);

        automationJob.setStatus(Job.Status.COMPLETED);

        Job integrationJob = new Job(6L);

        integrationJob.setStatus(Job.Status.FAILED);

        List<EmbeddedWorkflowExecutionDTO> embeddedWorkflowExecutionDTOs = List.of(
            EmbeddedWorkflowExecutionDTO.of(
                new com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO(
                    5L, null, null, 2, new JobDTO(automationJob), null, null)),
            EmbeddedWorkflowExecutionDTO.of(
                new WorkflowExecutionDTO(6L, null, null, null, new JobDTO(integrationJob), null, null)));

        when(embeddedWorkflowExecutionFacade.getWorkflowExecutions(any(), any(), any(), any(), any(), anyLong(),
            anyInt()))
                .thenReturn(new PageImpl<>(embeddedWorkflowExecutionDTOs, PageRequest.of(0, 20), 2));

        mockMvc.perform(
            get("/internal/workflow-executions/any")
                .queryParam("workspaceId", "1")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].source").value("AUTOMATION"))
            .andExpect(jsonPath("$.content[0].automationExecution.id").value(5))
            .andExpect(jsonPath("$.content[0].automationExecution.projectVersion").value(2))
            .andExpect(jsonPath("$.content[0].integrationWorkflowExecution").doesNotExist())
            .andExpect(jsonPath("$.content[1].source").value("INTEGRATION"))
            .andExpect(jsonPath("$.content[1].integrationWorkflowExecution.id").value(6))
            .andExpect(jsonPath("$.content[1].integrationWorkflowExecution.job.status").value("FAILED"))
            .andExpect(jsonPath("$.content[1].automationExecution").doesNotExist());
    }

    @Test
    void testGetAnyWorkflowExecutionsPageRequiresTheWorkspace() throws Exception {
        mockMvc.perform(
            get("/internal/workflow-executions/any")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isBadRequest());

        verify(embeddedWorkflowExecutionFacade, never())
            .getWorkflowExecutions(any(), any(), any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void testGetWorkflowExecutionPassesLazyFlag() throws Exception {
        mockMvc.perform(
            get("/internal/workflow-executions/5")
                .queryParam("lazy", "true")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk());

        verify(integrationWorkflowExecutionFacade).getWorkflowExecution(5L, true);
    }

    @Test
    void testGetWorkflowExecutionIsNotLazyByDefault() throws Exception {
        mockMvc.perform(
            get("/internal/workflow-executions/5")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk());

        verify(integrationWorkflowExecutionFacade).getWorkflowExecution(5L, false);
    }

    @Test
    void testGetWorkflowExecutionLazySerializesFocusPathAndTaskExecutionCount() throws Exception {
        Job job = new Job(5L);

        job.setStatus(Job.Status.FAILED);

        JobDTO jobDTO = new JobDTO(job, Map.of(), List.of(createTaskExecutionDTO(1L, 2, null, "stepKey")));

        List<FocusPathElementDTO> focusPath = List.of(
            new FocusPathElementDTO(1L, null, null), new FocusPathElementDTO(7L, 3, null));

        when(integrationWorkflowExecutionFacade.getWorkflowExecution(5L, true))
            .thenReturn(new WorkflowExecutionDTO(5L, null, null, null, jobDTO, null, null, focusPath, 120L));

        mockMvc.perform(
            get("/internal/workflow-executions/5")
                .queryParam("lazy", "true")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.taskExecutionCount").value(120))
            .andExpect(jsonPath("$.focusPath.length()").value(2))
            .andExpect(jsonPath("$.focusPath[0].taskExecutionId").value("1"))
            .andExpect(jsonPath("$.focusPath[1].taskExecutionId").value("7"))
            .andExpect(jsonPath("$.focusPath[1].iterationIndex").value(3))
            .andExpect(jsonPath("$.job.taskExecutions[0].id").value(1))
            .andExpect(jsonPath("$.job.taskExecutions[0].childCount").value(2))
            .andExpect(jsonPath("$.job.taskExecutions[0].idempotencyKey").value("stepKey"));
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenUsesDefaults() throws Exception {
        when(integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50))
            .thenReturn(new TaskExecutionChildrenPageDTO(List.of(), List.of(), 0, 50, 0, 120L, 3));

        mockMvc.perform(
            get("/internal/workflow-executions/5/task-executions/9/children")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(120))
            .andExpect(jsonPath("$.totalPages").value(3));

        verify(integrationWorkflowExecutionFacade).getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50);
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenRejectsOutOfRangePaging() throws Exception {
        List<Map<String, String>> invalidQueryParams = List.of(
            Map.of("pageNumber", "-1"), Map.of("pageSize", "0"), Map.of("pageSize", "201"));

        for (Map<String, String> invalidQueryParam : invalidQueryParams) {
            Map.Entry<String, String> entry = invalidQueryParam.entrySet()
                .iterator()
                .next();

            mockMvc.perform(
                get("/internal/workflow-executions/5/task-executions/9/children")
                    .queryParam(entry.getKey(), entry.getValue())
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }

        verify(integrationWorkflowExecutionFacade, never())
            .getWorkflowExecutionTaskExecutionChildren(anyLong(), anyLong(), anyInt(), anyInt());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenReportsMissingTaskExecutionAsNotFound() throws Exception {
        when(integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50))
            .thenThrow(new NoSuchElementException("Task execution 9 not found"));

        mockMvc.perform(
            get("/internal/workflow-executions/5/task-executions/9/children")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNotFound());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenRejectsTaskExecutionOfAnotherWorkflowExecution()
        throws Exception {

        when(integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50))
            .thenThrow(
                new IllegalArgumentException("Task execution 9 does not belong to workflow execution 5"));

        mockMvc.perform(
            get("/internal/workflow-executions/5/task-executions/9/children")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isBadRequest());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenSerializesPlainPage() throws Exception {
        Job childJob = new Job(50L);

        childJob.setParentTaskExecutionId(12L);
        childJob.setStatus(Job.Status.COMPLETED);

        List<TaskExecutionDTO> children = List.of(
            createTaskExecutionDTO(11L, 3, null), createTaskExecutionDTO(12L, 0, JobDTO.shallow(childJob)));

        when(integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50))
            .thenReturn(new TaskExecutionChildrenPageDTO(children, List.of(), 0, 50, 2, 2L, 1));

        mockMvc.perform(
            get("/internal/workflow-executions/5/task-executions/9/children")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.children.length()").value(2))
            .andExpect(jsonPath("$.children[0].id").value(11))
            .andExpect(jsonPath("$.children[0].childCount").value(3))
            .andExpect(jsonPath("$.children[1].id").value(12))
            .andExpect(jsonPath("$.children[1].childJob.id").value(50))
            .andExpect(jsonPath("$.children[1].childJob.status").value("COMPLETED"))
            .andExpect(jsonPath("$.iterations").isArray())
            .andExpect(jsonPath("$.iterations").isEmpty());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenSerializesLoopPage() throws Exception {
        List<List<TaskExecutionDTO>> iterations = List.of(
            List.of(createTaskExecutionDTO(21L, 0, null), createTaskExecutionDTO(22L, 4, null)),
            List.of(createTaskExecutionDTO(23L, 0, null)));

        when(integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecutionChildren(5L, 9L, 0, 50))
            .thenReturn(new TaskExecutionChildrenPageDTO(List.of(), iterations, 0, 50, 2, 2L, 1));

        mockMvc.perform(
            get("/internal/workflow-executions/5/task-executions/9/children")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.children").isEmpty())
            .andExpect(jsonPath("$.iterations.length()").value(2))
            .andExpect(jsonPath("$.iterations[0][0].id").value(21))
            .andExpect(jsonPath("$.iterations[0][1].id").value(22))
            .andExpect(jsonPath("$.iterations[0][1].childCount").value(4))
            .andExpect(jsonPath("$.iterations[1][0].id").value(23));
    }

    private static TaskExecutionDTO createTaskExecutionDTO(long id, int childCount, @Nullable JobDTO childJob) {
        return createTaskExecutionDTO(id, childCount, childJob, null);
    }

    private static TaskExecutionDTO createTaskExecutionDTO(
        long id, int childCount, @Nullable JobDTO childJob, @Nullable String idempotencyKey) {

        return new TaskExecutionDTO(
            null, null, null, null, 0, null, id, null, 5L, null, null, 0, null, 9L, 0, 0, 0, null, 0, 0, null,
            TaskExecution.Status.COMPLETED, 0, "Title", "myComponent/v1/myAction", null, List.of(), List.of(),
            childJob, childCount, List.of(), List.of(), idempotencyKey);
    }

    @Configuration
    @ComponentScan(basePackages = {
        "com.bytechef.ee.embedded.configuration.web.rest.adapter",
        "com.bytechef.ee.embedded.workflow.execution.web.rest.adapter",
        "com.bytechef.ee.embedded.workflow.execution.web.rest.mapper",
        "com.bytechef.platform.configuration.web.rest.adapter",
        "com.bytechef.platform.workflow.execution.web.rest.adapter",
        "com.bytechef.platform.workflow.execution.web.rest.mapper",
        "com.bytechef.web.rest.mapper"
    })
    static class WorkflowExecutionApiControllerIntTestConfiguration {

        @Bean
        WorkflowExecutionApiController workflowExecutionApiController(
            ConversionService conversionService, EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade,
            IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade) {

            return new WorkflowExecutionApiController(
                conversionService, embeddedWorkflowExecutionFacade, integrationWorkflowExecutionFacade);
        }
    }
}
