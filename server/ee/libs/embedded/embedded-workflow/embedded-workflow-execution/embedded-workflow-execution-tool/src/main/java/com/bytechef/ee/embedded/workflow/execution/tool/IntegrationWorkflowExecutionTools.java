/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.tool.exception.EmbeddedWorkflowExecutionErrorType;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionDetailInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionSummary;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowSubflowExecutionInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTaskExecutionInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTriggerExecutionInfo;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IntegrationWorkflowExecutionTools {

    private static final Logger log = LoggerFactory.getLogger(IntegrationWorkflowExecutionTools.class);

    private final IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;
    private final TaskExecutionService taskExecutionService;

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowExecutionTools(
        IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade,
        TaskExecutionService taskExecutionService) {

        this.integrationWorkflowExecutionFacade = integrationWorkflowExecutionFacade;
        this.taskExecutionService = taskExecutionService;
    }

    @Tool(
        description = "Get the full detail of a single embedded integration workflow execution by id: job status, " +
            "dates, job-level error, the integration, integration instance and connected user it ran for, the " +
            "trigger execution, and every task execution with its dates, input, output, and error. Tasks nested in loops "
            +
            "(iterations), branches and other flow tasks (children), and subflows (subflow) are included, so the " +
            "deepest failed task is visible. A task with dataUnavailable set to true has input and output that " +
            "could not be loaded, not empty ones. Use this to diagnose why a specific embedded run behaved the " +
            "way it did.")
    public IntegrationWorkflowExecutionDetailInfo getIntegrationWorkflowExecution(
        @ToolParam(description = "The workflow execution id") long workflowExecutionId, ToolContext toolContext) {

        try {
            WorkflowExecutionDTO workflowExecution = integrationWorkflowExecutionFacade.getWorkflowExecution(
                workflowExecutionId);

            checkEnvironment(
                workflowExecution,
                getEnvironmentId(toolContext, EmbeddedWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION));

            return toDetailInfo(workflowExecution);
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception exception) {
            log.error("getIntegrationWorkflowExecution(): Failed for id={}", workflowExecutionId, exception);

            throw ToolUtils.toToolExecutionException(
                "get integration workflow execution", exception,
                EmbeddedWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION);
        }
    }

    @Tool(
        description = "List recent embedded integration workflow executions in the current environment. Use this " +
            "to resolve a run the user describes (\"the failed run yesterday\", \"the last sync for connected user " +
            "42\") to a concrete execution id. Returns a JSON array of {id, workflowLabel, integrationName, " +
            "connectedUserId, status, startDate, endDate}, newest first. Optional filters: jobStatus narrows to a " +
            "single status (any value outside the listed ones is an error, never a silently unfiltered listing); " +
            "integrationId, connectedUserId and workflowId narrow to one integration, connected user, or workflow.")
    public List<IntegrationWorkflowExecutionSummary> listIntegrationWorkflowExecutions(
        @ToolParam(
            required = false,
            description = "Optional job status filter; exactly one of CREATED, STARTED, COMPLETED, FAILED, STOPPED, PAYMENT_REQUIRED") @Nullable String jobStatus,
        @ToolParam(required = false, description = "Optional integration id") @Nullable Long integrationId,
        @ToolParam(required = false, description = "Optional connected user id") @Nullable Long connectedUserId,
        @ToolParam(required = false, description = "Optional integration workflow id") @Nullable String workflowId,
        ToolContext toolContext) {

        try {
            long environmentId = getEnvironmentId(
                toolContext, EmbeddedWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
            Status status = parseStatus(jobStatus);

            Page<WorkflowExecutionDTO> page = integrationWorkflowExecutionFacade.getWorkflowExecutions(
                environmentId, status, null, null, integrationId, null, connectedUserId, workflowId,
                0);

            return page.getContent()
                .stream()
                .map(IntegrationWorkflowExecutionTools::toSummary)
                .toList();
        } catch (ExecutionException executionException) {
            throw executionException;
        } catch (Exception exception) {
            log.error("listIntegrationWorkflowExecutions(): Failed", exception);

            throw ToolUtils.toToolExecutionException(
                "list integration workflow executions", exception,
                EmbeddedWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
        }
    }

    private IntegrationWorkflowExecutionDetailInfo toDetailInfo(WorkflowExecutionDTO workflowExecution) {
        JobDTO job = workflowExecution.job();
        Workflow workflow = workflowExecution.workflow();
        Integration integration = workflowExecution.integration();
        IntegrationInstance integrationInstance = workflowExecution.integrationInstance();
        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            workflowExecution.integrationInstanceConfiguration();

        List<IntegrationWorkflowTaskExecutionInfo> taskExecutionInfos = toTaskExecutionInfos(
            workflowExecution.id(), job.taskExecutions());

        return new IntegrationWorkflowExecutionDetailInfo(
            workflowExecution.id(), job.workflowId(), workflow == null ? null : workflow.getLabel(),
            integration == null ? null : integration.getName(),
            integrationInstanceConfiguration == null ? null : integrationInstanceConfiguration.getIntegrationVersion(),
            integrationInstance == null ? null : integrationInstance.getId(),
            integrationInstance == null ? null : integrationInstance.getConnectedUserId(), statusName(job.status()),
            job.startDate(), job.endDate(), errorMessage(job.error()),
            toTriggerExecutionInfo(workflowExecution.triggerExecution()), taskExecutionInfos);
    }

    private List<IntegrationWorkflowTaskExecutionInfo> toTaskExecutionInfos(
        long workflowExecutionId, @Nullable List<TaskExecutionDTO> taskExecutions) {

        if (taskExecutions == null) {
            return List.of();
        }

        return taskExecutions.stream()
            .map(taskExecution -> toTaskExecutionInfo(workflowExecutionId, taskExecution))
            .toList();
    }

    private IntegrationWorkflowTaskExecutionInfo toTaskExecutionInfo(
        long workflowExecutionId, TaskExecutionDTO taskExecution) {

        TaskExecutionDTO taskExecutionWithData = fetchTaskExecutionWithData(workflowExecutionId, taskExecution);
        boolean dataUnavailable = taskExecutionWithData == null;
        Enum<?> status = taskExecution.status();

        List<IntegrationWorkflowTaskExecutionInfo> children = toTaskExecutionInfos(
            workflowExecutionId, taskExecution.children());

        List<List<TaskExecutionDTO>> iterations = taskExecution.iterations();

        List<List<IntegrationWorkflowTaskExecutionInfo>> iterationInfos = iterations == null ? List.of()
            : iterations.stream()
                .map(iteration -> toTaskExecutionInfos(workflowExecutionId, iteration))
                .toList();

        return new IntegrationWorkflowTaskExecutionInfo(
            taskExecution.title() == null ? taskExecution.type() : taskExecution.title(), taskExecution.type(),
            status == null ? null : status.name(), taskExecution.startDate(), taskExecution.endDate(),
            taskExecution.executionTime(), dataUnavailable ? null : taskExecutionWithData.input(),
            dataUnavailable ? null : taskExecutionWithData.output(), errorMessage(taskExecution.error()), children,
            iterationInfos, toSubflowExecutionInfo(workflowExecutionId, taskExecution.childJob()), dataUnavailable);
    }

    private @Nullable IntegrationWorkflowSubflowExecutionInfo toSubflowExecutionInfo(
        long workflowExecutionId, @Nullable JobDTO childJob) {

        if (childJob == null) {
            return null;
        }

        return new IntegrationWorkflowSubflowExecutionInfo(
            childJob.id(), childJob.workflowId(), statusName(childJob.status()), errorMessage(childJob.error()),
            toTaskExecutionInfos(workflowExecutionId, childJob.taskExecutions()));
    }

    private @Nullable TaskExecutionDTO fetchTaskExecutionWithData(
        long workflowExecutionId, TaskExecutionDTO taskExecution) {

        Long taskExecutionId = taskExecution.id();

        if (taskExecutionId == null) {
            return taskExecution;
        }

        try {
            TaskExecutionDTO taskExecutionWithData =
                integrationWorkflowExecutionFacade.getWorkflowExecutionTaskExecution(
                    workflowExecutionId, taskExecutionId);

            return taskExecutionWithData == null ? taskExecution : taskExecutionWithData;
        } catch (RuntimeException exception) {
            log.warn(
                "getIntegrationWorkflowExecution(): input and output of task execution {} unavailable",
                taskExecutionId, exception);

            return null;
        }
    }

    private static @Nullable IntegrationWorkflowTriggerExecutionInfo toTriggerExecutionInfo(
        @Nullable TriggerExecutionDTO triggerExecution) {

        if (triggerExecution == null) {
            return null;
        }

        Enum<?> status = triggerExecution.status();

        return new IntegrationWorkflowTriggerExecutionInfo(
            triggerExecution.type(), status == null ? null : status.name(), triggerExecution.output(),
            errorMessage(triggerExecution.error()));
    }

    private static IntegrationWorkflowExecutionSummary toSummary(WorkflowExecutionDTO workflowExecution) {
        JobDTO job = workflowExecution.job();
        Workflow workflow = workflowExecution.workflow();
        Integration integration = workflowExecution.integration();
        IntegrationInstance integrationInstance = workflowExecution.integrationInstance();

        return new IntegrationWorkflowExecutionSummary(
            workflowExecution.id(), workflow == null ? null : workflow.getLabel(),
            integration == null ? null : integration.getName(),
            integrationInstance == null ? null : integrationInstance.getConnectedUserId(), statusName(job.status()),
            job.startDate(), job.endDate());
    }

    private static @Nullable String statusName(@Nullable Status status) {
        return status == null ? null : status.name();
    }

    private static @Nullable String errorMessage(@Nullable ExecutionError error) {
        return error == null ? null : error.getMessage();
    }

    private void checkEnvironment(WorkflowExecutionDTO workflowExecution, long environmentId) {
        Environment environment = resolveEnvironment(workflowExecution);

        if (environment == null || environment.ordinal() != environmentId) {
            throw new ExecutionException(
                "Workflow execution " + workflowExecution.id() + " not found in the current environment",
                EmbeddedWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION);
        }
    }

    private @Nullable Environment resolveEnvironment(WorkflowExecutionDTO workflowExecution) {
        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            workflowExecution.integrationInstanceConfiguration();

        if (integrationInstanceConfiguration != null) {
            return integrationInstanceConfiguration.getEnvironment();
        }

        JobDTO job = workflowExecution.job();

        Long parentTaskExecutionId = job.parentTaskExecutionId();

        if (parentTaskExecutionId == null) {
            return null;
        }

        Optional<TaskExecution> parentTaskExecutionOptional = taskExecutionService.fetchTaskExecution(
            parentTaskExecutionId);

        Long parentJobId = parentTaskExecutionOptional.map(TaskExecution::getJobId)
            .orElse(null);

        if (parentJobId == null) {
            return null;
        }

        return resolveEnvironment(integrationWorkflowExecutionFacade.getWorkflowExecution(parentJobId, true));
    }

    private static long getEnvironmentId(
        @Nullable ToolContext toolContext, EmbeddedWorkflowExecutionErrorType errorType) {

        Long environmentId = null;

        if (toolContext != null) {
            Map<String, Object> context = toolContext.getContext();

            environmentId = asLong(context.get(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));

            if (environmentId == null) {
                environmentId = asLong(context.get(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));
            }
        }

        if (environmentId == null) {
            throw new ExecutionException("No environment is selected for embedded workflow executions", errorType);
        }

        return environmentId;
    }

    private static @Nullable Long asLong(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }

        if (value instanceof String string && !string.isBlank()) {
            try {
                return Long.parseLong(string);
            } catch (NumberFormatException numberFormatException) {
                return null;
            }
        }

        return null;
    }

    private static @Nullable Status parseStatus(@Nullable String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }

        try {
            return Status.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ExecutionException(
                "Unknown jobStatus '" + value + "'. Valid values: " + Arrays.stream(Status.values())
                    .map(Status::name)
                    .collect(Collectors.joining(", ")),
                EmbeddedWorkflowExecutionErrorType.LIST_WORKFLOW_EXECUTIONS);
        }
    }
}
