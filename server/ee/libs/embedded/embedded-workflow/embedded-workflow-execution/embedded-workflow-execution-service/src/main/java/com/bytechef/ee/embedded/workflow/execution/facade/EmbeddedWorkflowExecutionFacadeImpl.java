/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver.ConnectedUserJob;
import com.bytechef.ee.embedded.workflow.execution.WorkflowExecutionRestartValidator;
import com.bytechef.ee.embedded.workflow.execution.audit.WorkflowExecutionAuditEvents;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.domain.PrincipalJob;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO.Kind;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class EmbeddedWorkflowExecutionFacadeImpl implements EmbeddedWorkflowExecutionFacade {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedWorkflowExecutionFacadeImpl.class);

    private final ConnectedUserJobResolver connectedUserJobResolver;
    private final ConnectedUserService connectedUserService;
    private final IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;
    private final JobResumeFacade jobResumeFacade;
    private final PrincipalJobService principalJobService;
    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade;
    private final WorkflowExecutionRestartValidator workflowExecutionRestartValidator;
    private final WorkflowExecutionRowService workflowExecutionRowService;

    @SuppressFBWarnings("EI")
    public EmbeddedWorkflowExecutionFacadeImpl(
        ConnectedUserJobResolver connectedUserJobResolver, ConnectedUserService connectedUserService,
        IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade, JobResumeFacade jobResumeFacade,
        PrincipalJobService principalJobService, ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade,
        WorkflowExecutionRestartValidator workflowExecutionRestartValidator,
        WorkflowExecutionRowService workflowExecutionRowService) {

        this.connectedUserJobResolver = connectedUserJobResolver;
        this.connectedUserService = connectedUserService;
        this.integrationWorkflowExecutionFacade = integrationWorkflowExecutionFacade;
        this.jobResumeFacade = jobResumeFacade;
        this.principalJobService = principalJobService;
        this.projectWorkflowExecutionFacade = projectWorkflowExecutionFacade;
        this.workflowExecutionRestartValidator = workflowExecutionRestartValidator;
        this.workflowExecutionRowService = workflowExecutionRowService;
    }

    @Override
    @Transactional(readOnly = true)
    public EmbeddedWorkflowExecutionDTO getConnectedUserWorkflowExecution(
        String externalUserId, long environmentId, long id) {

        ConnectedUserJob connectedUserJob = connectedUserJobResolver.resolve(externalUserId, environmentId, id);

        if (connectedUserJob.type() == PlatformType.EMBEDDED) {
            return EmbeddedWorkflowExecutionDTO.of(
                integrationWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                    externalUserId, environmentId, id));
        }

        return EmbeddedWorkflowExecutionDTO.of(
            SecurityUtils.runAsSystem(() -> projectWorkflowExecutionFacade.getWorkflowExecution(id, false)));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmbeddedWorkflowExecutionDTO> getConnectedUserWorkflowExecutions(
        String externalUserId, long environmentId, Source source, @Nullable Status jobStatus,
        @Nullable Instant jobStartDate, @Nullable Instant jobEndDate, @Nullable Long integrationInstanceConfigurationId,
        int pageNumber) {

        if (source == Source.INTEGRATION) {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage =
                integrationWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    externalUserId, environmentId, jobStatus, jobStartDate, jobEndDate,
                    integrationInstanceConfigurationId, pageNumber);

            return workflowExecutionDTOPage.map(EmbeddedWorkflowExecutionDTO::of);
        }

        if (integrationInstanceConfigurationId != null) {
            return Page.empty();
        }

        return getConnectedUserAutomationWorkflowExecutions(
            externalUserId, environmentId, jobStatus, jobStartDate, jobEndDate, pageNumber);
    }

    @Override
    @PreAuthorize("#connectedUserId != null ? "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')) : "
        + "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and "
        + "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId))")
    @Transactional(readOnly = true)
    public Page<EmbeddedWorkflowExecutionDTO> getWorkflowExecutions(
        @Nullable Long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, @Nullable Long connectedUserId, long workspaceId, int pageNumber) {

        List<WorkflowExecutionScopeDTO> workflowExecutionScopeDTOs = Stream.of(
            integrationWorkflowExecutionFacade.getWorkflowExecutionScope(environmentId, connectedUserId),
            projectWorkflowExecutionFacade.getEmbeddedWorkflowExecutionScope(
                environmentId, jobStatus, connectedUserId, workspaceId))
            .filter(Objects::nonNull)
            .toList();

        if (workflowExecutionScopeDTOs.isEmpty()) {
            return Page.empty();
        }

        Page<WorkflowExecutionRowDTO> rowsPage = workflowExecutionRowService.getWorkflowExecutionRows(
            jobStatus, jobStartDate, jobEndDate, workflowExecutionScopeDTOs, true, pageNumber);

        List<WorkflowExecutionRowDTO> rows = rowsPage.getContent();

        if (rows.isEmpty()) {
            return new PageImpl<>(List.of(), rowsPage.getPageable(), rowsPage.getTotalElements());
        }

        Set<Long> integrationJobIds = getIntegrationJobIds(rows);

        Map<WorkflowExecutionRowDTO, EmbeddedWorkflowExecutionDTO> embeddedWorkflowExecutionDTOMap = new HashMap<>();

        for (WorkflowExecutionDTO workflowExecutionDTO : integrationWorkflowExecutionFacade.getWorkflowExecutions(
            List.copyOf(integrationJobIds))) {

            embeddedWorkflowExecutionDTOMap.put(
                new WorkflowExecutionRowDTO(Kind.JOB, workflowExecutionDTO.id()),
                EmbeddedWorkflowExecutionDTO.of(workflowExecutionDTO));
        }

        List<WorkflowExecutionRowDTO> automationRows = rows.stream()
            .filter(row -> !isIntegrationRow(row, integrationJobIds))
            .toList();

        for (com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO workflowExecutionDTO : projectWorkflowExecutionFacade
            .getWorkflowExecutions(automationRows)) {

            Kind kind = workflowExecutionDTO.job() == null ? Kind.TRIGGER_EXECUTION : Kind.JOB;

            embeddedWorkflowExecutionDTOMap.put(
                new WorkflowExecutionRowDTO(kind, workflowExecutionDTO.id()),
                EmbeddedWorkflowExecutionDTO.of(workflowExecutionDTO));
        }

        List<EmbeddedWorkflowExecutionDTO> embeddedWorkflowExecutionDTOs = rows.stream()
            .map(embeddedWorkflowExecutionDTOMap::get)
            .filter(Objects::nonNull)
            .toList();

        return new PageImpl<>(embeddedWorkflowExecutionDTOs, rowsPage.getPageable(), rowsPage.getTotalElements());
    }

    // Not transactional: restartFailedJob refuses a surrounding transaction, since each of its attempts needs its own.
    @Override
    @Audited(event = WorkflowExecutionAuditEvents.WORKFLOW_EXECUTION_RESTARTED, data = {
        @AuditData(key = "workflowExecutionId", value = "#id"),
        @AuditData(key = "externalUserId", value = "#externalUserId"),
        @AuditData(key = "environmentId", value = "#environmentId"),
        @AuditData(key = "apiKeyId", value = "#apiKeyId")
    }, platform = PlatformType.EMBEDDED, strict = false)
    @SuppressFBWarnings(
        value = "CRLF_INJECTION_LOGS",
        justification = "externalUserId is sanitized with StringUtils.sanitize, the other values are numbers and an enum")
    public void restartConnectedUserWorkflowExecution(
        String externalUserId, long environmentId, long id, long apiKeyId) {

        ConnectedUserJob connectedUserJob = connectedUserJobResolver.resolve(externalUserId, environmentId, id);

        try {
            restartFailedJob(connectedUserJob, id);
        } catch (WorkflowExecutionRestartException exception) {
            log.info(
                "Refused to restart workflow execution id={} of connected user id={}, externalUserId={}, environmentId={}: {}",
                id, connectedUserJob.connectedUserId(), StringUtils.sanitize(externalUserId), environmentId,
                exception.getReason());

            throw exception;
        }
    }

    private Page<EmbeddedWorkflowExecutionDTO> getConnectedUserAutomationWorkflowExecutions(
        String externalUserId, long environmentId, @Nullable Status jobStatus, @Nullable Instant jobStartDate,
        @Nullable Instant jobEndDate, int pageNumber) {

        Optional<ConnectedUser> connectedUserOptional = connectedUserService.fetchConnectedUser(
            externalUserId, environmentId);

        if (connectedUserOptional.isEmpty()) {
            return Page.empty();
        }

        ConnectedUser connectedUser = connectedUserOptional.get();

        // A null id would select the runs of every connected user.
        long connectedUserId = Validate.notNull(connectedUser.getId(), "id");

        WorkflowExecutionScopeDTO workflowExecutionScopeDTO =
            projectWorkflowExecutionFacade.getEmbeddedWorkflowExecutionScope(
                environmentId, jobStatus, connectedUserId, 0L);

        if (workflowExecutionScopeDTO == null) {
            return Page.empty();
        }

        // A trigger execution that started no job has an id from another id space, which could match a different run.
        WorkflowExecutionScopeDTO jobWorkflowExecutionScopeDTO = new WorkflowExecutionScopeDTO(
            workflowExecutionScopeDTO.type(), workflowExecutionScopeDTO.principalIds(),
            workflowExecutionScopeDTO.workflowIds(), List.of());

        Page<WorkflowExecutionRowDTO> rowsPage = workflowExecutionRowService.getWorkflowExecutionRows(
            jobStatus, jobStartDate, jobEndDate, List.of(jobWorkflowExecutionScopeDTO), true, pageNumber);

        List<com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO> workflowExecutionDTOs =
            SecurityUtils.runAsSystem(
                () -> projectWorkflowExecutionFacade.getWorkflowExecutions(rowsPage.getContent()));

        List<EmbeddedWorkflowExecutionDTO> embeddedWorkflowExecutionDTOs = workflowExecutionDTOs.stream()
            .map(EmbeddedWorkflowExecutionDTO::of)
            .toList();

        return new PageImpl<>(embeddedWorkflowExecutionDTOs, rowsPage.getPageable(), rowsPage.getTotalElements());
    }

    private Set<Long> getIntegrationJobIds(List<WorkflowExecutionRowDTO> rows) {
        List<Long> jobIds = rows.stream()
            .filter(row -> row.kind() == Kind.JOB)
            .map(WorkflowExecutionRowDTO::id)
            .toList();

        if (jobIds.isEmpty()) {
            return Set.of();
        }

        return principalJobService.getPrincipalJobs(jobIds, PlatformType.EMBEDDED)
            .stream()
            .map(PrincipalJob::getJobId)
            .collect(Collectors.toSet());
    }

    private static WorkflowExecutionRestartException.Reason getRestartReason(
        JobRestartRejectedException.Reason reason) {

        return switch (reason) {
            case NOT_FAILED -> WorkflowExecutionRestartException.Reason.NOT_FAILED;
            case PAYMENT_REQUIRED -> WorkflowExecutionRestartException.Reason.PAYMENT_REQUIRED;
            case SUBFLOW -> WorkflowExecutionRestartException.Reason.SUBFLOW_EXECUTION;
        };
    }

    private static boolean isIntegrationRow(WorkflowExecutionRowDTO row, Set<Long> integrationJobIds) {
        return row.kind() == Kind.JOB && integrationJobIds.contains(row.id());
    }

    private void restartFailedJob(ConnectedUserJob connectedUserJob, long id) {
        workflowExecutionRestartValidator.validate(connectedUserJob);

        Job job = connectedUserJob.job();

        try {
            SecurityUtils.runAsSystem(() -> {
                jobResumeFacade.restartFailedJob(id, job.getStartDate());

                return null;
            });
        } catch (JobRestartRejectedException exception) {
            throw new WorkflowExecutionRestartException(id, getRestartReason(exception.getReason()), exception);
        }
    }
}
