/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflowConnection;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver.ConnectedUserJob;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

/**
 * Checks that a failed run of a connected user can run again, before the job is touched. The connection lookup follows
 * the pre-send processors in embedded-workflow-coordinator, so change them together. Unlike them, it checks every
 * enabled task of the workflow, the completed ones included.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkflowExecutionRestartValidator {

    private static final Logger log = LoggerFactory.getLogger(WorkflowExecutionRestartValidator.class);

    private final ConnectedUserProjectService connectedUserProjectService;
    private final ConnectionService connectionService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationInstanceWorkflowService integrationInstanceWorkflowService;
    private final IntegrationService integrationService;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public WorkflowExecutionRestartValidator(
        ConnectedUserProjectService connectedUserProjectService, ConnectionService connectionService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceService integrationInstanceService,
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService, IntegrationService integrationService,
        ProjectDeploymentService projectDeploymentService,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService, WorkflowService workflowService) {

        this.connectedUserProjectService = connectedUserProjectService;
        this.connectionService = connectionService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationInstanceWorkflowService = integrationInstanceWorkflowService;
        this.integrationService = integrationService;
        this.projectDeploymentService = projectDeploymentService;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.workflowService = workflowService;
    }

    /**
     * @throws WorkflowExecutionRestartException with the first reason the run cannot be restarted for
     */
    public void validate(ConnectedUserJob connectedUserJob) {
        Job job = connectedUserJob.job();

        validateJob(job);

        Set<Long> connectionIds;

        if (connectedUserJob.type() == PlatformType.EMBEDDED) {
            connectionIds = validateIntegration(job, connectedUserJob.principalId());
        } else {
            connectionIds = validateAutomation(
                job, connectedUserJob.principalId(), connectedUserJob.connectedUserId());
        }

        validateConnections(job, connectionIds);
    }

    private static WorkflowExecutionRestartException createException(Job job, Reason reason) {
        return new WorkflowExecutionRestartException(Objects.requireNonNull(job.getId(), "id"), reason);
    }

    private Set<Long> getAutomationConnectionIds(
        ProjectDeployment projectDeployment, ProjectDeploymentWorkflow projectDeploymentWorkflow,
        List<WorkflowTask> workflowTasks, long connectedUserId) {

        List<ProjectDeploymentWorkflowConnection> projectDeploymentWorkflowConnections =
            projectDeploymentWorkflow.getConnections();

        Map<String, List<Long>> rowConnectionIdsMap = projectDeploymentWorkflowConnections.stream()
            .collect(
                Collectors.groupingBy(
                    ProjectDeploymentWorkflowConnection::getWorkflowNodeName,
                    Collectors.mapping(ProjectDeploymentWorkflowConnection::getConnectionId, Collectors.toList())));

        // Only a workflow the connected user owns falls back to the user's own integration instances.
        boolean instanceFallback = connectedUserProjectService.containsProjectDeployment(projectDeployment.getId());

        Set<Long> connectionIds = new HashSet<>();
        Set<String> fallbackComponentNames = new HashSet<>();

        for (WorkflowTask workflowTask : workflowTasks) {
            List<Long> rowConnectionIds = rowConnectionIdsMap.get(workflowTask.getName());

            if (rowConnectionIds != null) {
                connectionIds.addAll(rowConnectionIds);
            } else if (instanceFallback) {
                WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

                fallbackComponentNames.add(workflowNodeType.name());
            }
        }

        for (String componentName : fallbackComponentNames) {
            Optional<IntegrationInstance> integrationInstanceOptional =
                integrationInstanceService.fetchIntegrationInstance(
                    connectedUserId, componentName, projectDeployment.getEnvironment());

            integrationInstanceOptional.ifPresent(
                integrationInstance -> connectionIds.add(integrationInstance.getConnectionId()));
        }

        return connectionIds;
    }

    private Set<Long> getIntegrationConnectionIds(
        IntegrationInstance integrationInstance,
        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow,
        List<WorkflowTask> workflowTasks) {

        Integration integration = integrationService.getIntegrationInstanceIntegration(
            Objects.requireNonNull(integrationInstance.getId(), "id"));

        String componentName = integration.getComponentName();

        Set<Long> connectionIds = new HashSet<>();

        for (WorkflowTask workflowTask : workflowTasks) {
            Map<String, Long> connectionIdMap = new HashMap<>();

            for (IntegrationInstanceConfigurationWorkflowConnection connection : integrationInstanceConfigurationWorkflow
                .getConnections()) {

                if (Objects.equals(connection.getWorkflowNodeName(), workflowTask.getName())) {
                    connectionIdMap.put(connection.getWorkflowConnectionKey(), connection.getConnectionId());
                }
            }

            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

            if (Objects.equals(componentName, workflowNodeType.name())) {
                connectionIdMap.put(workflowTask.getName(), integrationInstance.getConnectionId());
            } else {
                for (String workflowConnectionKey : getDeclaredConnectionKeys(workflowTask, componentName)) {
                    connectionIdMap.computeIfAbsent(
                        workflowConnectionKey, key -> integrationInstance.getConnectionId());
                }
            }

            connectionIds.addAll(connectionIdMap.values());
        }

        return connectionIds;
    }

    private static List<String> getDeclaredConnectionKeys(WorkflowTask workflowTask, String componentName) {
        Map<String, Map<String, ?>> declaredConnections = MapUtils.getMap(
            workflowTask.getExtensions(), WorkflowExtConstants.CONNECTIONS, new TypeReference<>() {}, Map.of());

        return declaredConnections.entrySet()
            .stream()
            .filter(entry -> Objects.equals(
                MapUtils.getString(entry.getValue(), WorkflowExtConstants.COMPONENT_NAME), componentName))
            .map(Map.Entry::getKey)
            .toList();
    }

    /**
     * The tasks the job executor can dispatch, nested ones included. It skips the disabled ones.
     */
    private List<WorkflowTask> getEnabledWorkflowTasks(Job job) {
        Optional<Workflow> workflowOptional = workflowService.fetchWorkflow(job.getWorkflowId());

        Workflow workflow = workflowOptional.orElseThrow(
            () -> createException(job, Reason.WORKFLOW_VERSION_UNAVAILABLE));

        Set<String> disabledTaskNames = new HashSet<>(WorkflowTaskUtils.getDisabledTaskNames(workflow.getTasks()));

        return workflow.getTasks(true)
            .stream()
            .filter(workflowTask -> !disabledTaskNames.contains(workflowTask.getName()))
            .toList();
    }

    private Set<Long> validateAutomation(Job job, long projectDeploymentId, long connectedUserId) {
        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        if (!projectDeployment.isEnabled()) {
            throw createException(job, Reason.INSTANCE_DISABLED);
        }

        // Falls back to the row of a later version of the same workflow, as the dispatcher does.
        Optional<ProjectDeploymentWorkflow> projectDeploymentWorkflowOptional =
            projectDeploymentWorkflowService.fetchDeployedProjectDeploymentWorkflow(
                projectDeploymentId, job.getWorkflowId());

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowOptional.orElseThrow(
            () -> createException(job, Reason.WORKFLOW_VERSION_UNAVAILABLE));

        List<WorkflowTask> workflowTasks = getEnabledWorkflowTasks(job);

        if (!projectDeploymentWorkflow.isEnabled()) {
            throw createException(job, Reason.WORKFLOW_DISABLED);
        }

        return getAutomationConnectionIds(
            projectDeployment, projectDeploymentWorkflow, workflowTasks, connectedUserId);
    }

    private void validateConnections(Job job, Set<Long> connectionIds) {
        if (connectionIds.isEmpty()) {
            return;
        }

        List<Connection> connections = connectionService.getConnections(List.copyOf(connectionIds));

        List<Long> invalidConnectionIds = connections.stream()
            .filter(connection -> connection.getCredentialStatus() == CredentialStatus.INVALID)
            .map(Connection::getId)
            .toList();

        Set<Long> missingConnectionIds = new HashSet<>(connectionIds);

        connections.forEach(connection -> missingConnectionIds.remove(connection.getId()));

        if (!invalidConnectionIds.isEmpty() || !missingConnectionIds.isEmpty()) {
            log.info(
                "Workflow execution id={} uses connections that cannot be used: invalid ids={}, missing ids={}",
                job.getId(), invalidConnectionIds, missingConnectionIds);

            throw createException(job, Reason.CONNECTION_INVALID);
        }
    }

    private Set<Long> validateIntegration(Job job, long integrationInstanceId) {
        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
            integrationInstanceId);

        long integrationInstanceConfigurationId = integrationInstance.getIntegrationInstanceConfigurationId();

        if (!integrationInstance.isEnabled() ||
            !integrationInstanceConfigurationService.isIntegrationInstanceConfigurationEnabled(
                integrationInstanceConfigurationId)) {

            throw createException(job, Reason.INSTANCE_DISABLED);
        }

        IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
            integrationInstanceConfigurationWorkflowService
                .getIntegrationInstanceConfigurationWorkflows(integrationInstanceConfigurationId)
                .stream()
                .filter(curIntegrationInstanceConfigurationWorkflow -> Objects.equals(
                    curIntegrationInstanceConfigurationWorkflow.getWorkflowId(), job.getWorkflowId()))
                .findFirst()
                .orElseThrow(() -> createException(job, Reason.WORKFLOW_VERSION_UNAVAILABLE));

        Optional<IntegrationInstanceWorkflow> integrationInstanceWorkflowOptional =
            integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(
                integrationInstanceId, job.getWorkflowId());

        IntegrationInstanceWorkflow integrationInstanceWorkflow = integrationInstanceWorkflowOptional.orElseThrow(
            () -> createException(job, Reason.WORKFLOW_VERSION_UNAVAILABLE));

        List<WorkflowTask> workflowTasks = getEnabledWorkflowTasks(job);

        if (!integrationInstanceConfigurationWorkflow.isEnabled() || !integrationInstanceWorkflow.isEnabled()) {
            throw createException(job, Reason.WORKFLOW_DISABLED);
        }

        return getIntegrationConnectionIds(
            integrationInstance, integrationInstanceConfigurationWorkflow, workflowTasks);
    }

    private static void validateJob(Job job) {
        if (job.getStatus() != Job.Status.FAILED) {
            throw createException(job, Reason.NOT_FAILED);
        }

        if (job.getParentTaskExecutionId() != null) {
            throw createException(job, Reason.SUBFLOW_EXECUTION);
        }

        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        if (agentSubflowLinkOptional.isPresent()) {
            throw createException(job, Reason.SUBFLOW_EXECUTION);
        }
    }
}
