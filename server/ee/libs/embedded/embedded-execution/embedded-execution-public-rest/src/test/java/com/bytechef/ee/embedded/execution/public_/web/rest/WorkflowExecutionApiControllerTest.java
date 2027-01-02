/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.execution.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.TaskExecutionModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionBasicModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionRestartProblemModel.ReasonEnum;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionSourceModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionStatusModel;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.ee.embedded.workflow.execution.facade.EmbeddedWorkflowExecutionFacade;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.ErrorResponseException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowExecutionApiControllerTest {

    private static final long API_KEY_ID = 42L;
    private static final Instant END_DATE = Instant.parse("2026-07-18T11:00:00Z");
    private static final String EXTERNAL_USER_ID = "externalUser1";
    private static final Instant START_DATE = Instant.parse("2026-07-18T10:00:00Z");

    private final EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade = mock(
        EmbeddedWorkflowExecutionFacade.class);

    private WorkflowExecutionApiController workflowExecutionApiController;

    @BeforeEach
    void beforeEach() {
        workflowExecutionApiController = new WorkflowExecutionApiController(embeddedWorkflowExecutionFacade);

        setAuthentication(
            new EmbeddedApiKeyAuthenticationToken(
                Environment.STAGING.ordinal(), 5L, new User(EXTERNAL_USER_ID, "", List.of()), true, API_KEY_ID));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testGetWorkflowExecutionsPageMapsToBasicModels() {
        EmbeddedWorkflowExecutionDTO workflowExecutionDTO = EmbeddedWorkflowExecutionDTO.of(
            createIntegrationWorkflowExecutionDTO());

        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), Source.INTEGRATION, Job.Status.COMPLETED, START_DATE,
                END_DATE, 20L, 0))
                    .thenReturn(new PageImpl<>(List.of(workflowExecutionDTO)));

        ResponseEntity<Page> response = workflowExecutionApiController.getWorkflowExecutionsPage(
            EXTERNAL_USER_ID, EnvironmentModel.PRODUCTION, WorkflowExecutionStatusModel.COMPLETED,
            START_DATE.atOffset(ZoneOffset.UTC), END_DATE.atOffset(ZoneOffset.UTC), 20L, 0,
            WorkflowExecutionSourceModel.INTEGRATION);

        Page<?> page = response.getBody();

        assertThat(page).isNotNull();
        assertThat(page.getContent()).hasSize(1);

        WorkflowExecutionBasicModel workflowExecutionBasicModel =
            (WorkflowExecutionBasicModel) page.getContent()
                .getFirst();

        assertThat(workflowExecutionBasicModel.getId()).isEqualTo(1000L);
        assertThat(workflowExecutionBasicModel.getSource()).isEqualTo(WorkflowExecutionSourceModel.INTEGRATION);
        assertThat(workflowExecutionBasicModel.getStatus()).isEqualTo(WorkflowExecutionStatusModel.COMPLETED);

        assertThat(workflowExecutionBasicModel.getIntegration()
            .getId()).isEqualTo(10L);
        assertThat(workflowExecutionBasicModel.getIntegration()
            .getComponentName()).isEqualTo("slack");
        assertThat(workflowExecutionBasicModel.getWorkflow()
            .getLabel()).isEqualTo("My Workflow");
    }

    @Test
    void testGetWorkflowExecutionsPageMapsAutomationRuns() {
        EmbeddedWorkflowExecutionDTO workflowExecutionDTO = EmbeddedWorkflowExecutionDTO.of(
            createAutomationWorkflowExecutionDTO());

        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), Source.AUTOMATION, null, null, null, null, 0))
                    .thenReturn(new PageImpl<>(List.of(workflowExecutionDTO)));

        ResponseEntity<Page> response = workflowExecutionApiController.getWorkflowExecutionsPage(
            EXTERNAL_USER_ID, null, null, null, null, null, 0, WorkflowExecutionSourceModel.AUTOMATION);

        Page<?> page = response.getBody();

        assertThat(page).isNotNull();

        WorkflowExecutionBasicModel workflowExecutionBasicModel =
            (WorkflowExecutionBasicModel) page.getContent()
                .getFirst();

        assertThat(workflowExecutionBasicModel.getId()).isEqualTo(1000L);
        assertThat(workflowExecutionBasicModel.getSource()).isEqualTo(WorkflowExecutionSourceModel.AUTOMATION);
        assertThat(workflowExecutionBasicModel.getIntegration()).isNull();
        assertThat(workflowExecutionBasicModel.getStatus()).isEqualTo(WorkflowExecutionStatusModel.COMPLETED);
        assertThat(workflowExecutionBasicModel.getStartDate()).isEqualTo(START_DATE.atOffset(ZoneOffset.UTC));
        assertThat(workflowExecutionBasicModel.getEndDate()).isEqualTo(END_DATE.atOffset(ZoneOffset.UTC));
        assertThat(workflowExecutionBasicModel.getError()
            .getMessage()).isEqualTo("Job failed");
        assertThat(workflowExecutionBasicModel.getWorkflow()
            .getLabel()).isEqualTo("My Workflow");
    }

    @ParameterizedTest
    @EnumSource(Source.class)
    void testGetWorkflowExecutionMapsFullDetail(Source source) {
        EmbeddedWorkflowExecutionDTO workflowExecutionDTO = source == Source.AUTOMATION
            ? EmbeddedWorkflowExecutionDTO.of(createAutomationWorkflowExecutionDTO())
            : EmbeddedWorkflowExecutionDTO.of(createIntegrationWorkflowExecutionDTO());

        when(
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), 1000L))
                    .thenReturn(workflowExecutionDTO);

        ResponseEntity<WorkflowExecutionModel> response = workflowExecutionApiController.getWorkflowExecution(
            EXTERNAL_USER_ID, 1000L, null);

        WorkflowExecutionModel workflowExecutionModel = response.getBody();

        assertThat(workflowExecutionModel).isNotNull();
        assertThat(workflowExecutionModel.getId()).isEqualTo(1000L);
        assertThat(workflowExecutionModel.getSource()).isEqualTo(WorkflowExecutionSourceModel.valueOf(source.name()));

        if (source == Source.AUTOMATION) {
            assertThat(workflowExecutionModel.getIntegration()).isNull();
        } else {
            assertThat(workflowExecutionModel.getIntegration()
                .getId()).isEqualTo(10L);
        }

        assertThat(workflowExecutionModel.getStatus()).isEqualTo(WorkflowExecutionStatusModel.COMPLETED);
        assertThat(workflowExecutionModel.getStartDate()).isEqualTo(START_DATE.atOffset(ZoneOffset.UTC));
        assertThat(workflowExecutionModel.getEndDate()).isEqualTo(END_DATE.atOffset(ZoneOffset.UTC));
        assertThat(workflowExecutionModel.getError()
            .getMessage()).isEqualTo("Job failed");
        assertThat(workflowExecutionModel.getWorkflow()
            .getLabel()).isEqualTo("My Workflow");
        assertThat(workflowExecutionModel.getInputs()).isEqualTo(Map.of("inputKey", "inputValue"));
        assertThat(workflowExecutionModel.getOutputs()).isEqualTo(Map.of("outputKey", "outputValue"));

        List<TaskExecutionModel> taskExecutionModels = workflowExecutionModel.getTaskExecutions();

        assertThat(taskExecutionModels).hasSize(1);

        TaskExecutionModel taskExecutionModel = taskExecutionModels.getFirst();

        assertThat(taskExecutionModel.getId()).isEqualTo("2000");
        assertThat(taskExecutionModel.getName()).isEqualTo("httpRequest1");
        assertThat(taskExecutionModel.getStatus()).isEqualTo(TaskExecutionModel.StatusEnum.COMPLETED);
        assertThat(taskExecutionModel.getInput()).isEqualTo(Map.of("url", "https://example.com"));
        assertThat(taskExecutionModel.getOutput()).isEqualTo(JsonNullable.of(Map.of("body", "ok")));
    }

    @Test
    void testGetWorkflowExecutionDeniesMismatchedExternalUserId() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> workflowExecutionApiController.getWorkflowExecution("otherUser", 1000L, null));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testGetWorkflowExecutionsPageDeniesMismatchedExternalUserId() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(
                () -> workflowExecutionApiController.getWorkflowExecutionsPage(
                    "otherUser", null, null, null, null, null, 0, WorkflowExecutionSourceModel.INTEGRATION));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @Test
    void testGetWorkflowExecutionDeniesAnAuthenticationWithoutAnEnvironment() {
        setAuthentication(new UsernamePasswordAuthenticationToken(EXTERNAL_USER_ID, "n/a"));

        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> workflowExecutionApiController.getWorkflowExecution(EXTERNAL_USER_ID, 1000L, null));

        verifyNoInteractions(embeddedWorkflowExecutionFacade);
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    void testRestartWorkflowExecutionMapsEveryReason(Reason reason) {
        WorkflowExecutionRestartException workflowExecutionRestartException = new WorkflowExecutionRestartException(
            1000L, reason);

        doThrow(workflowExecutionRestartException)
            .when(embeddedWorkflowExecutionFacade)
            .restartConnectedUserWorkflowExecution(
                EXTERNAL_USER_ID, Environment.STAGING.ordinal(), 1000L, API_KEY_ID);

        ErrorResponseException errorResponseException = catchThrowableOfType(
            ErrorResponseException.class,
            () -> workflowExecutionApiController.restartWorkflowExecution(EXTERNAL_USER_ID, 1000L, null));

        ProblemDetail problemDetail = errorResponseException.getBody();

        assertThat(problemDetail.getTitle()).isNotBlank();
        assertThat(problemDetail.getDetail()).isNotBlank();

        if (reason == Reason.PAYMENT_REQUIRED) {
            assertThat(errorResponseException.getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
            assertThat(problemDetail.getProperties()).isNull();
        } else {
            assertThat(errorResponseException.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(problemDetail.getProperties()).isEqualTo(Map.of("reason", ReasonEnum.valueOf(reason.name())));
        }
    }

    @Test
    void testEverySourceHasACounterpart() {
        assertThat(getNames(WorkflowExecutionSourceModel.values()))
            .containsExactlyInAnyOrderElementsOf(getNames(Source.values()));
    }

    @Test
    void testEveryConflictReasonHasACounterpart() {
        List<String> conflictReasonNames = getNames(Reason.values()).stream()
            .filter(name -> !name.equals(Reason.PAYMENT_REQUIRED.name()))
            .toList();

        assertThat(getNames(ReasonEnum.values())).containsExactlyInAnyOrderElementsOf(conflictReasonNames);
    }

    private static com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO
        createAutomationWorkflowExecutionDTO() {

        return new com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO(
            1000L, null, null, null, createJobDTO(), createWorkflow(), null);
    }

    private static WorkflowExecutionDTO createIntegrationWorkflowExecutionDTO() {
        Integration integration = mock(Integration.class);

        when(integration.getId()).thenReturn(10L);
        when(integration.getComponentName()).thenReturn("slack");

        return new WorkflowExecutionDTO(1000L, integration, null, null, createJobDTO(), createWorkflow(), null);
    }

    private static JobDTO createJobDTO() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn("httpRequest1");

        TaskExecutionDTO taskExecutionDTO = new TaskExecutionDTO(
            null, null, END_DATE, new ExecutionError("Task failed", List.of("line1", "line2")), 0, null, 2000L,
            Map.of("url", "https://example.com"), null, null, null, 0, Map.of("body", "ok"), null, 0, 0, 0, null, 0, 0,
            START_DATE, TaskExecution.Status.COMPLETED, 0, "HTTP Request", "httpClient/v1/get", workflowTask, List.of(),
            List.of(), null, null, List.of(), List.of(), null);

        return new JobDTO(
            null, null, 0, END_DATE, new ExecutionError("Job failed", List.of()), 3000L,
            Map.of("inputKey", "inputValue"), null, null, null, Map.of(),
            Map.of("outputKey", "outputValue"), null, 0, START_DATE, Job.Status.COMPLETED, List.of(taskExecutionDTO), 0,
            List.of(), "workflow1");
    }

    private static Workflow createWorkflow() {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getLabel()).thenReturn("My Workflow");

        return workflow;
    }

    private static List<String> getNames(Enum<?>[] values) {
        return Arrays.stream(values)
            .map(Enum::name)
            .toList();
    }

    private static void setAuthentication(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }
}
