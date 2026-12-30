/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.execution.public_.web.rest;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.ee.embedded.execution.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.ExecutionErrorModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.IntegrationReferenceModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.TaskExecutionModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionBasicModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionRestartProblemModel.ReasonEnum;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionSourceModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowExecutionStatusModel;
import com.bytechef.ee.embedded.execution.public_.web.rest.model.WorkflowReferenceModel;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.ee.embedded.workflow.execution.facade.EmbeddedWorkflowExecutionFacade;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.embedded.execution.public_.web.rest.WorkflowExecutionApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class WorkflowExecutionApiController implements WorkflowExecutionApi {

    private final EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

    @SuppressFBWarnings("EI")
    public WorkflowExecutionApiController(EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade) {
        this.embeddedWorkflowExecutionFacade = embeddedWorkflowExecutionFacade;
    }

    @Override
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    public ResponseEntity<Page> getWorkflowExecutionsPage(
        String externalUserId, @Nullable EnvironmentModel xEnvironment, @Nullable WorkflowExecutionStatusModel status,
        @Nullable OffsetDateTime startDate, @Nullable OffsetDateTime endDate,
        @Nullable Long integrationInstanceConfigurationId, Integer pageNumber, WorkflowExecutionSourceModel source) {

        SecurityUtils.checkCurrentUserLogin(externalUserId);

        AbstractApiKeyAuthenticationToken authenticationToken = getAuthenticationToken();

        Page<EmbeddedWorkflowExecutionDTO> workflowExecutionsPage =
            embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                externalUserId, authenticationToken.getEnvironmentId(), Source.valueOf(source.name()),
                status == null ? null : Job.Status.valueOf(status.name()), toInstant(startDate), toInstant(endDate),
                integrationInstanceConfigurationId, pageNumber == null ? 0 : pageNumber);

        return ResponseEntity.ok(
            workflowExecutionsPage.map(WorkflowExecutionApiController::toWorkflowExecutionBasicModel));
    }

    @Override
    public ResponseEntity<WorkflowExecutionModel> getWorkflowExecution(
        String externalUserId, Long id, @Nullable EnvironmentModel xEnvironment) {

        SecurityUtils.checkCurrentUserLogin(externalUserId);

        AbstractApiKeyAuthenticationToken authenticationToken = getAuthenticationToken();

        return ResponseEntity.ok(
            toWorkflowExecutionModel(
                embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                    externalUserId, authenticationToken.getEnvironmentId(), id)));
    }

    @Override
    public ResponseEntity<Void> restartWorkflowExecution(
        String externalUserId, Long id, @Nullable EnvironmentModel xEnvironment) {

        SecurityUtils.checkCurrentUserLogin(externalUserId);

        AbstractApiKeyAuthenticationToken authenticationToken = getAuthenticationToken();

        long apiKeyId = getApiKeyId(authenticationToken);

        try {
            embeddedWorkflowExecutionFacade.restartConnectedUserWorkflowExecution(
                externalUserId, authenticationToken.getEnvironmentId(), id, apiKeyId);
        } catch (WorkflowExecutionRestartException exception) {
            throw createRestartFailureException(exception);
        }

        return ResponseEntity.accepted()
            .build();
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    private static ErrorResponseException createRestartFailureException(WorkflowExecutionRestartException exception) {
        Reason reason = exception.getReason();

        HttpStatus status = reason == Reason.PAYMENT_REQUIRED ? HttpStatus.PAYMENT_REQUIRED : HttpStatus.CONFLICT;

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, getRestartFailureDetail(reason));

        problemDetail.setTitle("Workflow execution restart failed");

        if (reason != Reason.PAYMENT_REQUIRED) {
            problemDetail.setProperty("reason", ReasonEnum.valueOf(reason.name()));
        }

        return new ErrorResponseException(status, problemDetail, exception);
    }

    /**
     * Only the host backend may restart a run, so a connected user's own token is refused.
     */
    private static long getApiKeyId(AbstractApiKeyAuthenticationToken authenticationToken) {
        Optional<ConnectedUserAuthentication> connectedUserAuthentication = ConnectedUserAuthentications.fetchCurrent();

        boolean apiKeyAuthenticated = connectedUserAuthentication
            .map(ConnectedUserAuthentication::apiKeyAuthenticated)
            .orElse(false);

        Long apiKeyId = authenticationToken.getApiKeyId();

        if (!apiKeyAuthenticated || apiKeyId == null) {
            throw new AccessDeniedException("Access is denied");
        }

        return apiKeyId;
    }

    /**
     * The token carries the environment the caller was authenticated for. The authentication layer reads it from the
     * {@code X-Environment} header, so the header parameters of the endpoints are not read again.
     */
    private static AbstractApiKeyAuthenticationToken getAuthenticationToken() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        if (securityContext.getAuthentication() instanceof AbstractApiKeyAuthenticationToken authenticationToken) {
            return authenticationToken;
        }

        throw new AccessDeniedException("Access is denied");
    }

    private static String getRestartFailureDetail(Reason reason) {
        return switch (reason) {
            case CONNECTION_INVALID ->
                "A connection of the workflow no longer exists or its credentials are invalid. If it is the user's " +
                    "own connection, have the user reconnect. If it is set on the instance configuration or the " +
                    "project deployment, fix it there. Then send the request again.";
            case INSTANCE_DISABLED ->
                "The integration instance, its configuration or the project deployment is disabled.";
            case NOT_FAILED ->
                "Only a failed workflow execution can be restarted, and this one is not failed. It may already have " +
                    "been restarted.";
            case PAYMENT_REQUIRED ->
                "Billing refused the restart. The workflow execution stays failed and can be restarted after payment.";
            case SUBFLOW_EXECUTION ->
                "The workflow execution was started by another workflow execution and cannot be restarted on its own.";
            case WORKFLOW_DISABLED -> "The workflow is disabled.";
            case WORKFLOW_VERSION_UNAVAILABLE ->
                "The workflow version of this workflow execution is no longer deployed.";
        };
    }

    private static WorkflowExecutionBasicModel toWorkflowExecutionBasicModel(
        EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO) {

        WorkflowExecutionView workflowExecution = WorkflowExecutionView.of(embeddedWorkflowExecutionDTO);

        JobDTO job = workflowExecution.job();

        WorkflowExecutionBasicModel workflowExecutionBasicModel = new WorkflowExecutionBasicModel()
            .id(workflowExecution.id())
            .source(toWorkflowExecutionSourceModel(workflowExecution.source()))
            .integration(toIntegrationReferenceModel(workflowExecution.integration()))
            .workflow(toWorkflowReferenceModel(workflowExecution.workflow()));

        if (job != null) {
            workflowExecutionBasicModel
                .status(toWorkflowExecutionStatusModel(job.status()))
                .startDate(toOffsetDateTime(job.startDate()))
                .endDate(toOffsetDateTime(job.endDate()))
                .error(toExecutionErrorModel(job.error()));
        }

        return workflowExecutionBasicModel;
    }

    @SuppressWarnings("unchecked")
    private static WorkflowExecutionModel toWorkflowExecutionModel(
        EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO) {

        WorkflowExecutionView workflowExecution = WorkflowExecutionView.of(embeddedWorkflowExecutionDTO);

        JobDTO job = workflowExecution.job();

        WorkflowExecutionModel workflowExecutionModel = new WorkflowExecutionModel()
            .id(workflowExecution.id())
            .source(toWorkflowExecutionSourceModel(workflowExecution.source()))
            .integration(toIntegrationReferenceModel(workflowExecution.integration()))
            .workflow(toWorkflowReferenceModel(workflowExecution.workflow()));

        if (job != null) {
            workflowExecutionModel
                .status(toWorkflowExecutionStatusModel(job.status()))
                .startDate(toOffsetDateTime(job.startDate()))
                .endDate(toOffsetDateTime(job.endDate()))
                .error(toExecutionErrorModel(job.error()))
                .inputs((Map<String, Object>) job.inputs())
                .outputs((Map<String, Object>) job.outputs());

            List<TaskExecutionDTO> taskExecutionDTOs = job.taskExecutions();

            if (taskExecutionDTOs != null) {
                workflowExecutionModel.taskExecutions(
                    taskExecutionDTOs.stream()
                        .map(WorkflowExecutionApiController::toTaskExecutionModel)
                        .toList());
            }
        }

        return workflowExecutionModel;
    }

    @SuppressWarnings("unchecked")
    private static TaskExecutionModel toTaskExecutionModel(TaskExecutionDTO taskExecutionDTO) {
        TaskExecutionModel taskExecutionModel = new TaskExecutionModel()
            .id(taskExecutionDTO.id() == null ? null : String.valueOf(taskExecutionDTO.id()))
            .title(taskExecutionDTO.title())
            .type(taskExecutionDTO.type())
            .startDate(toOffsetDateTime(taskExecutionDTO.startDate()))
            .endDate(toOffsetDateTime(taskExecutionDTO.endDate()))
            .error(toExecutionErrorModel(taskExecutionDTO.error()))
            .input((Map<String, Object>) taskExecutionDTO.input())
            .output(taskExecutionDTO.output());

        WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

        if (workflowTask != null) {
            taskExecutionModel.name(workflowTask.getName());
        }

        TaskExecution.Status status = taskExecutionDTO.status();

        if (status != null) {
            taskExecutionModel.status(TaskExecutionModel.StatusEnum.valueOf(status.name()));
        }

        return taskExecutionModel;
    }

    private static @Nullable IntegrationReferenceModel toIntegrationReferenceModel(@Nullable Integration integration) {
        if (integration == null) {
            return null;
        }

        return new IntegrationReferenceModel()
            .id(integration.getId())
            .componentName(integration.getComponentName());
    }

    private static @Nullable WorkflowReferenceModel toWorkflowReferenceModel(@Nullable Workflow workflow) {
        if (workflow == null) {
            return null;
        }

        return new WorkflowReferenceModel().label(workflow.getLabel());
    }

    private static @Nullable ExecutionErrorModel toExecutionErrorModel(@Nullable ExecutionError executionError) {
        if (executionError == null) {
            return null;
        }

        return new ExecutionErrorModel()
            .message(executionError.getMessage())
            .stackTrace(executionError.getStackTrace());
    }

    private static WorkflowExecutionSourceModel toWorkflowExecutionSourceModel(Source source) {
        return WorkflowExecutionSourceModel.valueOf(source.name());
    }

    private static @Nullable WorkflowExecutionStatusModel toWorkflowExecutionStatusModel(Job.@Nullable Status status) {
        return status == null ? null : WorkflowExecutionStatusModel.valueOf(status.name());
    }

    private static @Nullable Instant toInstant(@Nullable OffsetDateTime offsetDateTime) {
        return offsetDateTime == null ? null : offsetDateTime.toInstant();
    }

    private static @Nullable OffsetDateTime toOffsetDateTime(@Nullable Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    /**
     * The fields the integration run and the automation run have in common, so both are mapped the same way.
     */
    private record WorkflowExecutionView(
        long id, Source source, @Nullable JobDTO job, @Nullable Workflow workflow, @Nullable Integration integration) {

        static WorkflowExecutionView of(EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO) {
            Source source = embeddedWorkflowExecutionDTO.source();

            return switch (source) {
                case AUTOMATION -> {
                    com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO workflowExecutionDTO =
                        Objects.requireNonNull(embeddedWorkflowExecutionDTO.automationExecution());

                    yield new WorkflowExecutionView(
                        workflowExecutionDTO.id(), source, workflowExecutionDTO.job(), workflowExecutionDTO.workflow(),
                        null);
                }
                case INTEGRATION -> {
                    WorkflowExecutionDTO workflowExecutionDTO = Objects.requireNonNull(
                        embeddedWorkflowExecutionDTO.integrationWorkflowExecution());

                    yield new WorkflowExecutionView(
                        workflowExecutionDTO.id(), source, workflowExecutionDTO.job(), workflowExecutionDTO.workflow(),
                        workflowExecutionDTO.integration());
                }
            };
        }
    }
}
