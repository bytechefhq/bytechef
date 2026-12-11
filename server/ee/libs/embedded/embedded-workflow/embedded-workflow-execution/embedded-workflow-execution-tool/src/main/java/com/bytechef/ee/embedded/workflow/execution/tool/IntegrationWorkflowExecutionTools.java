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
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionDetailInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowExecutionSummary;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTaskExecutionInfo;
import com.bytechef.ee.embedded.workflow.execution.tool.model.IntegrationWorkflowTriggerExecutionInfo;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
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

    @SuppressFBWarnings("EI")
    public IntegrationWorkflowExecutionTools(IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade) {
        this.integrationWorkflowExecutionFacade = integrationWorkflowExecutionFacade;
    }

    @Tool(
        description = "Get the full detail of a single embedded integration workflow execution by id: job status, " +
            "dates, job-level error, the integration, integration instance and connected user it ran for, the " +
            "trigger execution, and every task execution with its input, output, and error. Use this to diagnose " +
            "why a specific embedded run behaved the way it did.")
    public IntegrationWorkflowExecutionDetailInfo getIntegrationWorkflowExecution(
        @ToolParam(description = "The workflow execution id") long workflowExecutionId) {

        try {
            WorkflowExecutionDTO workflowExecution = integrationWorkflowExecutionFacade.getWorkflowExecution(
                workflowExecutionId);

            return toDetailInfo(workflowExecution);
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
            Status status = parseStatus(jobStatus);

            Page<WorkflowExecutionDTO> page = integrationWorkflowExecutionFacade.getWorkflowExecutions(
                getEnvironmentId(toolContext), status, null, null, integrationId, null, connectedUserId, workflowId,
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

    private static IntegrationWorkflowExecutionDetailInfo toDetailInfo(WorkflowExecutionDTO workflowExecution) {
        JobDTO job = workflowExecution.job();
        Workflow workflow = workflowExecution.workflow();
        Integration integration = workflowExecution.integration();
        IntegrationInstance integrationInstance = workflowExecution.integrationInstance();
        IntegrationInstanceConfiguration integrationInstanceConfiguration =
            workflowExecution.integrationInstanceConfiguration();

        List<TaskExecutionDTO> taskExecutions = job.taskExecutions();

        List<IntegrationWorkflowTaskExecutionInfo> taskExecutionInfos = taskExecutions == null ? List.of()
            : taskExecutions.stream()
                .map(IntegrationWorkflowExecutionTools::toTaskExecutionInfo)
                .toList();

        return new IntegrationWorkflowExecutionDetailInfo(
            workflowExecution.id(), job.workflowId(), workflow == null ? null : workflow.getLabel(),
            integration == null ? null : integration.getName(),
            integrationInstanceConfiguration == null ? null : integrationInstanceConfiguration.getIntegrationVersion(),
            integrationInstance == null ? null : integrationInstance.getId(),
            integrationInstance == null ? null : integrationInstance.getConnectedUserId(), statusName(job.status()),
            job.startDate(), job.endDate(), errorMessage(job.error()),
            toTriggerExecutionInfo(workflowExecution.triggerExecution()), taskExecutionInfos);
    }

    private static IntegrationWorkflowTaskExecutionInfo toTaskExecutionInfo(TaskExecutionDTO taskExecution) {
        Enum<?> status = taskExecution.status();

        return new IntegrationWorkflowTaskExecutionInfo(
            taskExecution.title() == null ? taskExecution.type() : taskExecution.title(), taskExecution.type(),
            status == null ? null : status.name(), taskExecution.input(), taskExecution.output(),
            errorMessage(taskExecution.error()));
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

    private static @Nullable Long getEnvironmentId(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        Long environmentId = asLong(context.get(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));

        if (environmentId != null) {
            return environmentId;
        }

        return asLong(context.get(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY));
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
        if (value == null || value.isBlank()) {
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
