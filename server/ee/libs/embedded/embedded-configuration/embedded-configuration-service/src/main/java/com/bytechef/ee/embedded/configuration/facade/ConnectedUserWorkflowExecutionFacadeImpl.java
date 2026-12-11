/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.security.SkipAutomationAuthorization;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionPageDTO;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
@SkipAutomationAuthorization
public class ConnectedUserWorkflowExecutionFacadeImpl implements ConnectedUserWorkflowExecutionFacade {

    private final ConnectedUserProjectService connectedUserProjectService;
    private final ObjectProvider<ProjectWorkflowExecutionFacade> projectWorkflowExecutionFacadeProvider;
    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<TaskExecutionService> taskExecutionServiceProvider;

    @SuppressFBWarnings("EI")
    public ConnectedUserWorkflowExecutionFacadeImpl(
        ConnectedUserProjectService connectedUserProjectService,
        ObjectProvider<ProjectWorkflowExecutionFacade> projectWorkflowExecutionFacadeProvider,
        ProjectWorkflowService projectWorkflowService,
        ObjectProvider<TaskExecutionService> taskExecutionServiceProvider) {

        this.connectedUserProjectService = connectedUserProjectService;
        this.projectWorkflowExecutionFacadeProvider = projectWorkflowExecutionFacadeProvider;
        this.projectWorkflowService = projectWorkflowService;
        this.taskExecutionServiceProvider = taskExecutionServiceProvider;
    }

    @Override
    public ConnectedUserWorkflowExecutionPageDTO getWorkflowExecutions(
        String externalUserId, Environment environment, String workflowUuid, int pageNumber) {

        ConnectedUserProject connectedUserProject = connectedUserProjectService
            .fetchConnectUserProject(externalUserId, environment)
            .orElseThrow(() -> newWorkflowNotFoundException(workflowUuid));

        String workflowId = projectWorkflowService
            .fetchLastProjectWorkflowId(connectedUserProject.getProjectId(), workflowUuid)
            .orElseThrow(() -> newWorkflowNotFoundException(workflowUuid));

        ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade =
            projectWorkflowExecutionFacadeProvider.getIfAvailable();

        if (projectWorkflowExecutionFacade == null) {
            return new ConnectedUserWorkflowExecutionPageDTO(List.of(), 0);
        }

        Page<WorkflowExecutionDTO> workflowExecutionDTOPage = projectWorkflowExecutionFacade.getWorkflowExecutions(
            true, (long) environment.ordinal(), null, null, null, null, null, connectedUserProject.getConnectedUserId(),
            workflowId, null, 0L, pageNumber);

        List<ConnectedUserWorkflowExecutionDTO> workflowExecutionDTOs = new ArrayList<>();

        for (WorkflowExecutionDTO workflowExecutionDTO : workflowExecutionDTOPage.getContent()) {
            workflowExecutionDTOs.add(toConnectedUserWorkflowExecutionDTO(workflowExecutionDTO));
        }

        return new ConnectedUserWorkflowExecutionPageDTO(workflowExecutionDTOs,
            workflowExecutionDTOPage.getTotalPages());
    }

    private static ConfigurationException newWorkflowNotFoundException(String workflowUuid) {
        return new ConfigurationException(
            "Workflow with workflowUuid: %s not exist".formatted(workflowUuid), WorkflowErrorType.WORKFLOW_NOT_FOUND);
    }

    private ConnectedUserWorkflowExecutionDTO toConnectedUserWorkflowExecutionDTO(
        WorkflowExecutionDTO workflowExecutionDTO) {

        JobDTO jobDTO = workflowExecutionDTO.job();

        if (jobDTO != null) {
            Job.Status status = jobDTO.status();

            String error = null;

            if (status == Job.Status.FAILED) {
                TaskExecutionService taskExecutionService = taskExecutionServiceProvider.getObject();

                error = WorkflowExecutionErrorSanitizer.getReason(
                    WorkflowExecutionErrorSanitizer.findError(taskExecutionService, jobDTO.id(), jobDTO.error()));
            }

            return new ConnectedUserWorkflowExecutionDTO(
                workflowExecutionDTO.id(), status.name(), jobDTO.startDate(), jobDTO.endDate(), error);
        }

        TriggerExecutionDTO triggerExecutionDTO = workflowExecutionDTO.triggerExecution();

        if (triggerExecutionDTO == null) {
            return new ConnectedUserWorkflowExecutionDTO(workflowExecutionDTO.id(), "FAILED", null, null, null);
        }

        return new ConnectedUserWorkflowExecutionDTO(
            workflowExecutionDTO.id(), "FAILED", triggerExecutionDTO.startDate(), triggerExecutionDTO.endDate(),
            WorkflowExecutionErrorSanitizer.getReason(triggerExecutionDTO.error()));
    }
}
