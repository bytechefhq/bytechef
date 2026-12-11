/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.security.SkipAutomationAuthorization;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import edu.umd.cs.findbugs.annotations.Nullable;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * Owns the transactional persistence of connected-user project workflows. Keeping these writes in a dedicated bean lets
 * {@link ConnectedUserProjectFacadeImpl}'s AI-generation methods run with {@code Propagation.NOT_SUPPORTED} yet still
 * commit the skeleton workflow through a normal Spring proxy hop before generation begins — which removes the facade's
 * self-injection.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
@SkipAutomationAuthorization
class ConnectedUserProjectWorkflowManager {
    private static final String DEFAULT_DEFINITION = """
        {
            "label": "New Workflow",
            "description": "",
            "inputs": [],
            "triggers": [],
            "tasks": []
        }
        """;

    private final ComponentConnectionFacade componentConnectionFacade;
    private final ConnectedUserConnectionMembership connectedUserConnectionMembership;
    private final ConnectedUserProjectService connectUserProjectService;
    private final ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService;
    private final ConnectionService connectionService;
    private final ProjectService projectService;
    private final ProjectWorkflowFacade projectWorkflowFacade;
    private final ProjectWorkflowService projectWorkflowService;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationFacade workflowTestConfigurationFacade;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;
    private final WorkflowValidatorFacade workflowValidatorFacade;

    @SuppressFBWarnings("EI")
    public ConnectedUserProjectWorkflowManager(
        ComponentConnectionFacade componentConnectionFacade,
        ConnectedUserConnectionMembership connectedUserConnectionMembership,
        ConnectedUserProjectService connectUserProjectService,
        ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService,
        ConnectionService connectionService, ProjectService projectService, ProjectWorkflowFacade projectWorkflowFacade,
        ProjectWorkflowService projectWorkflowService, WorkflowService workflowService,
        WorkflowTestConfigurationFacade workflowTestConfigurationFacade,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        WorkflowValidatorFacade workflowValidatorFacade) {
        this.componentConnectionFacade = componentConnectionFacade;
        this.connectedUserConnectionMembership = connectedUserConnectionMembership;
        this.connectUserProjectService = connectUserProjectService;
        this.connectedUserProjectWorkflowService = connectedUserProjectWorkflowService;
        this.connectionService = connectionService;
        this.projectService = projectService;
        this.projectWorkflowFacade = projectWorkflowFacade;
        this.projectWorkflowService = projectWorkflowService;
        this.workflowService = workflowService;
        this.workflowTestConfigurationFacade = workflowTestConfigurationFacade;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.workflowValidatorFacade = workflowValidatorFacade;
    }

    public String createProjectWorkflow(String externalUserId, String definition, Environment environment) {
        return createProjectWorkflow(externalUserId, definition, environment, null);
    }

    public String createProjectWorkflow(
        String externalUserId, String definition, Environment environment, @Nullable String copiedFromWorkflowUuid) {
        ConnectedUserProject connectedUserProject = getOrCreateConnectedUserProject(externalUserId, environment);

        String effectiveDefinition = StringUtils.isEmpty(definition) ? DEFAULT_DEFINITION : definition;

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            connectedUserProject.getProjectId(), effectiveDefinition);

        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setConnectedUserProjectId(connectedUserProject.getId());
        connectedUserProjectWorkflow.setProjectWorkflowId(projectWorkflow.getId());
        connectedUserProjectWorkflow.setCopiedFromWorkflowUuid(copiedFromWorkflowUuid);

        connectedUserProjectWorkflowService.create(connectedUserProjectWorkflow);

        List<Connection> connections = getEntitledConnections(connectedUserProject.getConnectedUserId(), environment);
        Map<String, ?> workflowMap = JsonUtils.readMap(effectiveDefinition);

        checkWorkflowNodeConnections(workflowMap, connections, projectWorkflow, environment.ordinal());

        return projectWorkflow.getUuidAsString();
    }

    public void updateProjectWorkflow(
        String externalUserId, String workflowUuid, String definition, Environment environment) {
        workflowValidatorFacade.validateHasEnabledTrigger(definition);

        ConnectedUserProject connectedUserProject = getOrCreateConnectedUserProject(externalUserId, environment);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getLastProjectWorkflow(
            connectedUserProject.getProjectId(), workflowUuid);

        Workflow oldWorkflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        workflowService.update(projectWorkflow.getWorkflowId(), definition, oldWorkflow.getVersion());
    }

    public void bindWorkflowNodeConnections(String externalUserId, String workflowUuid, Environment environment) {
        ConnectedUserProject connectedUserProject = getOrCreateConnectedUserProject(externalUserId, environment);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getLastProjectWorkflow(
            connectedUserProject.getProjectId(), workflowUuid);

        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        List<Connection> connections = getEntitledConnections(connectedUserProject.getConnectedUserId(), environment);

        checkWorkflowNodeConnections(
            JsonUtils.readMap(workflow.getDefinition()), connections, projectWorkflow, environment.ordinal());
    }

    public Set<Long> getEntitledConnectionIds(long connectedUserId, Environment environment) {
        return connectedUserConnectionMembership.getConnectionIds(connectedUserId, environment);
    }

    public ConnectedUserProject getOrCreateConnectedUserProject(String externalUserId, Environment environment) {
        Optional<ConnectedUserProject> connectedUserProjectOptional = connectUserProjectService
            .fetchConnectUserProject(externalUserId, environment);

        if (connectedUserProjectOptional.isPresent()) {
            return connectedUserProjectOptional.get();
        }

        long connectedUserId = connectUserProjectService.lockConnectedUser(externalUserId, environment);

        return connectUserProjectService
            .fetchConnectUserProject(externalUserId, environment)
            .orElseGet(() -> {
                Project project = new Project();

                project.setName(externalUserId);
                project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);

                project = projectService.create(project);

                return connectUserProjectService.create(connectedUserId, project.getId());
            });
    }

    private List<Connection> getEntitledConnections(long connectedUserId, Environment environment) {
        List<Long> connectionIds = new ArrayList<>(getEntitledConnectionIds(connectedUserId, environment));

        if (connectionIds.isEmpty()) {
            return List.of();
        }

        return connectionService.getConnections(connectionIds)
            .stream()
            .sorted(Comparator.comparingInt(connection -> connectionIds.indexOf(connection.getId())))
            .toList();
    }

    private void checkWorkflowNodeConnection(
        String map, List<Connection> connections, ProjectWorkflow projectWorkflow, String workflowNodeName,
        long environmentId) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(map);

        String componentName = workflowNodeType.name();

        List<Long> componentConnectionIds = connections.stream()
            .filter(connection -> Objects.equals(connection.getComponentName(), componentName))
            .map(Connection::getId)
            .toList();

        String workflowId = projectWorkflow.getWorkflowId();

        Set<String> workflowConnectionKeys = getWorkflowConnectionKeys(workflowId, workflowNodeName, componentName);

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        for (WorkflowTestConfigurationConnection workflowTestConfigurationConnection : workflowTestConfigurationConnections) {

            String workflowConnectionKey = workflowTestConfigurationConnection.getWorkflowConnectionKey();

            if (!workflowConnectionKeys.contains(workflowConnectionKey)) {
                workflowTestConfigurationService.deleteWorkflowTestConfigurationConnection(
                    workflowId, workflowNodeName, workflowConnectionKey, environmentId);
            }
        }

        Optional<Long> boundConnectionIdOptional =
            workflowTestConfigurationService.fetchWorkflowTestConfigurationConnectionId(
                workflowId, workflowNodeName, environmentId);

        if (boundConnectionIdOptional.isPresent() &&
            componentConnectionIds.contains(boundConnectionIdOptional.get())) {

            return;
        }

        if (!componentConnectionIds.isEmpty()) {
            workflowTestConfigurationFacade.saveWorkflowTestConfigurationConnection(
                workflowId, workflowNodeName, componentName, componentConnectionIds.getFirst(), environmentId);
        } else if (boundConnectionIdOptional.isPresent()) {
            workflowTestConfigurationService.deleteWorkflowTestConfigurationConnection(
                workflowId, workflowNodeName, componentName, environmentId);
        }
    }

    private Set<String> getWorkflowConnectionKeys(String workflowId, String workflowNodeName, String componentName) {
        List<ComponentConnection> componentConnections =
            componentConnectionFacade.getWorkflowNodeComponentConnections(workflowId, workflowNodeName);

        Set<String> workflowConnectionKeys = new HashSet<>();

        workflowConnectionKeys.add(componentName);

        for (ComponentConnection componentConnection : componentConnections) {
            workflowConnectionKeys.add(componentConnection.key());
        }

        return workflowConnectionKeys;
    }

    private void checkWorkflowNodeConnections(
        Map<String, ?> workflowMap, List<Connection> connections, ProjectWorkflow projectWorkflow, long environmentId) {
        List<Map<String, ?>> triggers = MapUtils.getList(workflowMap, "triggers", new TypeReference<>() {}, List.of());

        for (Map<String, ?> triggerMap : triggers) {
            checkWorkflowNodeConnection(
                MapUtils.getString(triggerMap, "type"), connections, projectWorkflow,
                MapUtils.getString(triggerMap, "name"), environmentId);
        }

        List<Map<String, ?>> tasks = MapUtils.getList(workflowMap, "tasks", new TypeReference<>() {}, List.of());

        for (Map<String, ?> taskMap : tasks) {
            checkWorkflowNodeConnection(
                MapUtils.getString(taskMap, "type"), connections, projectWorkflow, MapUtils.getString(taskMap, "name"),
                environmentId);
        }
    }
}
