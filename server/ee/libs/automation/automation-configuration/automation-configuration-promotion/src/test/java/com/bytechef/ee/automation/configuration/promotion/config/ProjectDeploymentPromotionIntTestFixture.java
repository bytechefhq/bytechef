/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class ProjectDeploymentPromotionIntTestFixture {

    public static final String COMPONENT_NAME = "slack";
    public static final int CONNECTION_VERSION = 1;
    public static final String WORKFLOW_CONNECTION_KEY = "slack";
    public static final String WORKFLOW_NODE_NAME = "slack_1";

    private final Set<Long> hiddenConnectionIds = new HashSet<>();

    @Autowired
    private ProjectDeploymentOwnershipStub projectDeploymentOwnershipStub;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    public long setUp() {
        permissionService.reset();

        hiddenConnectionIds.clear();

        reset(componentConnectionFacade, principalJobService, workspaceConnectionFacade);

        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenAnswer(invocation -> {
                String workflowNodeName = invocation.getArgument(1);
                String workflowConnectionKey = invocation.getArgument(2);

                return new ComponentConnection(
                    workflowConnectionKey, CONNECTION_VERSION, workflowNodeName, workflowConnectionKey, true);
            });

        when(workspaceConnectionFacade.getConnections(anyLong(), anyString(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String componentName = invocation.getArgument(1);
                Integer connectionVersion = invocation.getArgument(2);
                Long environmentId = invocation.getArgument(3);

                List<ConnectionDTO> connectionDTOs = new ArrayList<>();

                for (Connection connection : connectionRepository.findAll()) {
                    if (hiddenConnectionIds.contains(connection.getId()) ||
                        !Objects.equals(connection.getComponentName(), componentName)) {

                        continue;
                    }

                    if (connectionVersion != null && connection.getConnectionVersion() != connectionVersion) {
                        continue;
                    }

                    if (environmentId != null && connection.getEnvironmentId() != environmentId) {
                        continue;
                    }

                    connectionDTOs.add(new ConnectionDTO(true, Map.of(), null, connection, Map.of(), List.of()));
                }

                return connectionDTOs;
            });

        Long workspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(workspaceId, "workspaceId");
    }

    public void tearDown() {
        jdbcTemplate.execute(
            "TRUNCATE TABLE category, connection, project, project_deployment, project_workflow, tag, workflow, " +
                "workspace CASCADE");

        projectDeploymentOwnershipStub.clear();
    }

    public ProjectWorkflow addAgentWorkflow(long projectId, String definition) {
        Project project = projectService.getProject(projectId);

        return projectWorkflowService.addWorkflow(
            projectId, project.getLastProjectVersion(), createStandaloneWorkflow(definition),
            ProjectWorkflowType.AI_AGENT);
    }

    public ProjectWorkflow addWorkflow(long projectId, String label) {
        return projectWorkflowFacade.addWorkflow(projectId, workflowDefinition(label, "[]", "[]"));
    }

    public ProjectWorkflow addWorkflowDefinition(long projectId, String definition) {
        return projectWorkflowFacade.addWorkflow(projectId, definition);
    }

    public void changeProjectVersion(long projectDeploymentId, int projectVersion) {
        jdbcTemplate.update(
            "UPDATE project_deployment SET project_version = ? WHERE id = ?", projectVersion, projectDeploymentId);
    }

    public long createConnection(Environment environment) {
        return createConnection(COMPONENT_NAME, CONNECTION_VERSION, environment, "slack-account");
    }

    public long createConnection(
        String componentName, int connectionVersion, Environment environment, String connectionName) {

        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, componentName, connectionVersion, environment.ordinal(), connectionName,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        return Objects.requireNonNull(connection.getId(), "id");
    }

    public long createProject(long workspaceId, String name) {
        Project project = projectService.create(
            Project.builder()
                .description("test project")
                .name(name)
                .workspaceId(workspaceId)
                .build());

        return Objects.requireNonNull(project.getId(), "id");
    }

    public ProjectDeployment createProjectDeployment(
        long projectId, int projectVersion, Environment environment, String name,
        List<ProjectDeploymentWorkflow> projectDeploymentWorkflows) {

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setName(name);
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(projectVersion);

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            projectDeployment, projectDeploymentWorkflows, List.of());

        return projectDeploymentService.getProjectDeployment(projectDeploymentId);
    }

    public ProjectDeploymentWorkflow createProjectDeploymentWorkflow(
        long projectDeploymentId, String workflowId, boolean enabled, Map<String, ?> inputs,
        List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflow(workflowId, enabled, inputs, connections);

        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);

        return projectDeploymentWorkflowService.create(projectDeploymentWorkflow);
    }

    public String createStandaloneWorkflow(String definition) {
        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return workflow.getId();
    }

    public void deleteWorkflow(String workflowId) {
        projectWorkflowFacade.deleteWorkflow(workflowId);
    }

    public ProjectDeployment getProjectDeployment(long projectDeploymentId) {
        return projectDeploymentService.getProjectDeployment(projectDeploymentId);
    }

    public ProjectDeploymentWorkflow getProjectDeploymentWorkflow(long projectDeploymentId, String workflowId) {
        for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowService
            .getProjectDeploymentWorkflows(projectDeploymentId)) {

            if (Objects.equals(projectDeploymentWorkflow.getWorkflowId(), workflowId)) {
                return projectDeploymentWorkflow;
            }
        }

        throw new IllegalStateException(
            "Workflow id=%s is not deployed in project deployment id=%s".formatted(workflowId, projectDeploymentId));
    }

    public void markOwned(ProjectDeploymentOwner projectDeploymentOwner, long projectDeploymentId) {
        projectDeploymentOwnershipStub.markOwned(projectDeploymentOwner, projectDeploymentId);
    }

    public void hideFromWorkspace(long connectionId) {
        hiddenConnectionIds.add(connectionId);
    }

    public void publish(long projectId, String description) {
        projectFacade.publishProject(projectId, description, false);
    }

    public void updateWorkflowDefinition(String workflowId, String definition) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        workflowService.update(workflowId, definition, workflow.getVersion());
    }

    public String workflowId(long projectId, int projectVersion, String label) {
        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            if (Objects.equals(workflow.getLabel(), label)) {
                return projectWorkflow.getWorkflowId();
            }
        }

        throw new IllegalStateException(
            "Workflow %s not found in version %s of project id=%s".formatted(label, projectVersion, projectId));
    }

    public String workflowIdByUuid(long projectId, int projectVersion, String workflowUuid) {
        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            if (Objects.equals(projectWorkflow.getUuidAsString(), workflowUuid)) {
                return projectWorkflow.getWorkflowId();
            }
        }

        throw new IllegalStateException(
            "Workflow uuid=%s not found in version %s of project id=%s".formatted(
                workflowUuid, projectVersion, projectId));
    }

    public String workflowUuid(String workflowId) {
        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        return projectWorkflow.getUuidAsString();
    }

    public static ProjectDeploymentWorkflow projectDeploymentWorkflow(
        String workflowId, boolean enabled, Map<String, ?> inputs,
        List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(connections);
        projectDeploymentWorkflow.setEnabled(enabled);
        projectDeploymentWorkflow.setInputs(inputs);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    public static String workflowDefinition(String label, String inputs, String tasks) {
        return ("{\"label\": \"%s\", \"description\": \"%s\", \"inputs\": %s, \"triggers\": [{\"name\": " +
            "\"trigger_1\", \"type\": \"workflow/v1/newWorkflowCall\"}], \"tasks\": %s}").formatted(
                label, label, inputs, tasks);
    }
}
