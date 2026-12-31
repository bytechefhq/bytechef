/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.calls;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.config.TestOwnerContributors;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.DeployedConnection;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.MissingInput;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO.RemovedWorkflow;
import com.bytechef.automation.configuration.dto.DeploymentConnectionChoiceDTO;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ChatWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ProjectDeploymentLineage;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.exception.ConnectionErrorType;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.Serializable;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@ProjectIntTestConfigurationSharedMocks
public class ProjectDeploymentFacadeIntTest {

    private static final String ORACLE_TASKS =
        "[{\"name\": \"oracle_1\", \"type\": \"oracle/v1/query\", \"parameters\": {}}]";
    private static final String SCHEDULE_WORKFLOW_DEFINITION = """
        {
            "label": "Schedule Workflow",
            "triggers": [
                {"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}
            ],
            "tasks": []
        }""";
    private static final String UNUSABLE_CONNECTION =
        "(the selected one was deleted, belongs to another environment or is not available to you)";

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private TestOwnerContributors testOwnerContributors;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowRepository workflowRepository;

    @Autowired
    TagRepository tagRepository;

    private Workspace workspace;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobService jobService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private SubflowAiAgentDataSource subflowAiAgentDataSource;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceConnectionService workspaceConnectionService;

    private void renameProjectDeployment(long projectDeploymentId, String name) {
        ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();

        projectDeployment.setName(name);

        projectDeploymentRepository.save(projectDeployment);
    }

    @AfterEach
    public void afterEach() {
        SecurityContextHolder.clearContext();

        workspaceConnectionRepository.deleteAll();
        projectDeploymentWorkflowRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceRepository.deleteAll();

        categoryRepository.deleteAll();
        tagRepository.deleteAll();

        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void beforeEach() {
        authenticateWithAuthority(AuthorityConstants.USER);

        workspace = workspaceRepository.save(new Workspace("test"));

        projectDeploymentFacadeHelper = new ProjectDeploymentFacadeHelper(
            categoryRepository, projectFacade, projectRepository, projectDeploymentFacade, projectWorkflowFacade,
            projectWorkflowRepository);

        // Default stub: no running jobs unless explicitly mocked by a test
        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(mock(ComponentDefinition.class)));

        // Mock trigger definition service to throw for unknown triggers (prevents NPE in getStaticWebhookUrl)
        when(triggerDefinitionService.getTriggerDefinition(anyString(), anyInt(), anyString()))
            .thenThrow(new IllegalArgumentException("Trigger definition not found"));
    }

    @Disabled
    @Test
    public void testCreateProjectDeployment() {
        // TODO
    }

    @Test
    public void testCreateProjectDeploymentWithRequiredIntegerInputs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "BUG - RunDaily - Scheduler",
                    "inputs": [
                        {"name": "destinationFolderName", "label": "Destination folder name", "type": "string"},
                        {"name": "serviceProviderEmail", "label": "Email", "type": "string", "required": true},
                        {"name": "hourToRun", "label": "Hour", "type": "integer", "required": true},
                        {"name": "minutesToRun", "label": "Minute", "type": "integer", "required": true}
                    ],
                    "triggers": [
                        {
                            "label": "Every Work Day",
                            "name": "trigger_1",
                            "type": "schedule/v1/everyDay",
                            "parameters": {
                                "hour": "${hourToRun}",
                                "minute": "${minutesToRun}",
                                "timezone": "Europe/Zagreb",
                                "dayOfWeek": [2, 3, 4, 5, 6]
                            }
                        }
                    ],
                    "tasks": [
                        {
                            "label": "Logger",
                            "name": "logger_1",
                            "type": "logger/v1/info",
                            "parameters": {"text": "Run every day at ${hourToRun}:${minutesToRun}"}
                        }
                    ]
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        Map<String, Object> inputs = Map.of(
            "serviceProviderEmail", "racuni@example.com",
            "hourToRun", 11,
            "minutesToRun", 50);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, inputs, true, null, null, null, null, null, null, null, null, 0,
            publishedProjectWorkflow.getWorkflowId(), publishedProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .projectId(projectDTO.id())
            .name("GH-5404")
            .environment(Environment.DEVELOPMENT)
            .projectVersion(1)
            .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
            .build();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, publishedProjectWorkflow.getWorkflowId(), true);

        ProjectDeploymentDTO createdProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        assertThat(createdProjectDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.enabled()).isTrue();

                Map<String, ?> savedInputs = projectDeploymentWorkflow.inputs();

                assertThat(savedInputs.get("hourToRun")).isEqualTo(11);
                assertThat(savedInputs.get("minutesToRun")).isEqualTo(50);
                assertThat(savedInputs.get("serviceProviderEmail")).isEqualTo("racuni@example.com");
            });
    }

    @Test
    public void testEnableProjectDeploymentWorkflowIgnoresConnectionsOfDisabledTasks() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Disabled tasks",
                    "tasks": [
                        {"name": "logger_1", "type": "logger/v1/info", "parameters": {"text": "enabled"}},
                        {
                            "name": "logger_2",
                            "type": "logger/v1/info",
                            "disabled": true,
                            "parameters": {"text": "disabled"}
                        },
                        {
                            "name": "loop_1",
                            "type": "loop/v1",
                            "disabled": true,
                            "parameters": {
                                "items": [1, 2],
                                "iteratee": [
                                    {
                                        "name": "logger_3",
                                        "type": "logger/v1/info",
                                        "parameters": {"text": "nested in a disabled loop"}
                                    }
                                ]
                            }
                        }
                    ]
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenAnswer(invocation -> {
                WorkflowTask workflowTask = invocation.getArgument(0);

                String workflowTaskName = workflowTask.getName();

                if (workflowTaskName.equals("logger_2") || workflowTaskName.equals("logger_3")) {
                    return List.of(new ComponentConnection("oracle", 1, workflowTaskName, workflowTaskName, true));
                }

                return List.of();
            });

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            publishedProjectWorkflow.getWorkflowId(), publishedProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .projectId(projectDTO.id())
            .name("Disabled tasks")
            .environment(Environment.DEVELOPMENT)
            .projectVersion(1)
            .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
            .build();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, publishedProjectWorkflow.getWorkflowId(), true);

        ProjectDeploymentDTO createdProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        assertThat(createdProjectDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.enabled()).isTrue());
    }

    @Test
    public void testGetProjectDeploymentWorkflowSettingsListsWhatAWorkflowWithoutARowNeeds() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Contacts",
                    "inputs": [{"name": "region", "label": "Region", "type": "string", "required": true}],
                    "triggers": [],
                    "tasks": [
                        {"name": "oracle_1", "type": "oracle/v1/query", "parameters": {}},
                        {"name": "oracle_2", "type": "oracle/v1/query", "disabled": true, "parameters": {}}
                    ]
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenAnswer(invocation -> {
                WorkflowTask workflowTask = invocation.getArgument(0);

                return List.of(new ComponentConnection("oracle", 1, workflowTask.getName(), "oracle", true));
            });

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectDTO.id())
                .name("Without rows")
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .build());

        List<ProjectDeploymentWorkflowSettingsDTO> projectDeploymentWorkflowSettings =
            projectDeploymentFacade.getProjectDeploymentWorkflowSettings(projectDeploymentId);

        assertThat(projectDeploymentWorkflowSettings).containsExactly(
            new ProjectDeploymentWorkflowSettingsDTO(
                publishedProjectWorkflow.getWorkflowId(), "Contacts", false,
                List.of(
                    new ProjectDeploymentWorkflowSettingsDTO.ConnectionSettings(
                        "oracle_1", "oracle", "oracle", 1, true, null)),
                List.of(
                    new ProjectDeploymentWorkflowSettingsDTO.InputSettings(
                        "region", "Region", "string", true, false))));
    }

    @Test
    public void testCreateProjectDeploymentWithoutNameTakesProjectName() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO, "{\"label\": \"Contacts\", \"triggers\": [], \"tasks\": []}");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectDTO.id())
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .build());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        assertThat(projectDeploymentDTO.name()).isEqualTo(projectDTO.name());
    }

    @Disabled
    @Test
    public void testCreateProjectDeploymentJob() {
        // TODO
    }

    @Test
    public void testDeleteProjectDeployment() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDeploymentDTO projectDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), projectDTO);

        ProjectDeploymentDTO projectDeploymentToDelete =
            projectDeploymentFacade.getProjectDeployment(projectDeploymentDTO.id());

        projectDeploymentFacade.deleteProjectDeployment(projectDeploymentToDelete.id());

        List<ProjectDeploymentDTO> workspaceProjectDeployments = projectDeploymentFacade.getWorkspaceProjectDeployments(
            workspace.getId(), (long) Environment.DEVELOPMENT.ordinal(), projectDeploymentToDelete.projectId(), null,
            true);

        assertThat(workspaceProjectDeployments).hasSize(0);
    }

    @Test
    public void testGetWorkspaceProjectDeploymentsHidesDeploymentsOfEmbeddedAutomationProjects() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        ProjectDTO automationProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO plainProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO automationProjectDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), automationProjectDTO);
        ProjectDeploymentDTO plainDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), plainProjectDTO);

        renameProjectDeployment(automationProjectDeploymentDTO.id(), "admin");
        renameProjectDeployment(plainDeploymentDTO.id(), "plain");

        testOwnerContributors.addAutomationProjectId(automationProjectDTO.id());

        List<ProjectDeploymentDTO> workspaceProjectDeployments = projectDeploymentFacade.getWorkspaceProjectDeployments(
            workspace.getId(), null, null, null, false);

        assertThat(workspaceProjectDeployments).extracting(ProjectDeploymentDTO::name)
            .contains("plain")
            .doesNotContain("admin");
    }

    @Test
    public void testGetProjectDeploymentsReturnsOnlyTheNonEmbeddedDeploymentsOfTheEnvironment() {
        authenticate("owner");

        ProjectDTO automationProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO plainProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO productionProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO automationProjectDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), automationProjectDTO);
        ProjectDeploymentDTO plainDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), plainProjectDTO);

        projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), productionProjectDTO);

        ProjectDeploymentDTO productionDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeploymentForEnvironment(
                workspace.getId(), productionProjectDTO, Environment.PRODUCTION);

        renameProjectDeployment(automationProjectDeploymentDTO.id(), "admin");
        renameProjectDeployment(plainDeploymentDTO.id(), "plain");
        renameProjectDeployment(productionDeploymentDTO.id(), "production");

        testOwnerContributors.addAutomationProjectId(automationProjectDTO.id());

        List<ProjectDeployment> projectDeployments = projectDeploymentFacade.getProjectDeployments(
            workspace.getId(), Environment.DEVELOPMENT, null, null);

        assertThat(projectDeployments).extracting(ProjectDeployment::getName)
            .contains("plain")
            .doesNotContain("admin", "production");
    }

    @Test
    public void testGetProjectDeploymentsHidesDeploymentsOfProjectsTheCallerCannotSee() {
        authenticate("owner");

        ProjectDTO privateProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO workspaceProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO privateDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), privateProjectDTO);
        ProjectDeploymentDTO workspaceDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), workspaceProjectDTO);

        renameProjectDeployment(privateDeploymentDTO.id(), "private");
        renameProjectDeployment(workspaceDeploymentDTO.id(), "workspace");

        Project privateProject = projectRepository.findById(privateProjectDTO.id())
            .orElseThrow();

        privateProject.setVisibility(ResourceVisibility.PRIVATE);

        projectRepository.save(privateProject);

        authenticate("viewer");

        List<ProjectDeployment> projectDeployments = projectDeploymentFacade.getProjectDeployments(
            workspace.getId(), Environment.DEVELOPMENT, null, null);

        assertThat(projectDeployments).extracting(ProjectDeployment::getName)
            .contains("workspace")
            .doesNotContain("private");
    }

    private static void authenticate(String login) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    login, "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.USER))));
    }

    private static void authenticateAdmin() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @Test
    public void testDeleteProjectDeploymentRemovesAllPrincipalJobsBeforeAnyJob() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDeploymentDTO projectDeploymentDTO =
            projectDeploymentFacadeHelper.createProjectDeployment(workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();
        long parentJobId = 501L;
        long childJobId = 502L;

        when(principalJobService.getJobIds(deploymentId, PlatformType.AUTOMATION))
            .thenReturn(List.of(parentJobId, childJobId));

        projectDeploymentFacade.deleteProjectDeployment(deploymentId);

        InOrder inOrder = inOrder(principalJobService, jobFacade);

        inOrder.verify(principalJobService)
            .deletePrincipalJobs(parentJobId, PlatformType.AUTOMATION);
        inOrder.verify(principalJobService)
            .deletePrincipalJobs(childJobId, PlatformType.AUTOMATION);
        inOrder.verify(jobFacade, calls(1))
            .deleteJob(anyLong());
        inOrder.verify(jobFacade, calls(1))
            .deleteJob(anyLong());

        verify(jobFacade).deleteJob(parentJobId);
        verify(jobFacade).deleteJob(childJobId);
    }

    @Disabled
    @Test
    public void testGetProjectDeployment() {
        // TODO
    }

    @Test
    public void testGetProjectDeploymentTags() {
        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDeploymentFacadeHelper.createProject(workspace.getId()));
        ProjectDeploymentDTO otherProjectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDeploymentFacadeHelper.createProject(workspace.getId()));

        projectDeploymentFacade.updateProjectDeploymentTags(
            projectDeploymentDTO.id(), List.of(new Tag("deployment-tag-x"), new Tag("deployment-tag-y")));
        projectDeploymentFacade.updateProjectDeploymentTags(
            otherProjectDeploymentDTO.id(), List.of(new Tag("deployment-tag-z")));

        List<Tag> tags = projectDeploymentFacade.getProjectDeploymentTags(workspace.getId(), null);

        assertThat(tags)
            .extracting(Tag::getName)
            .containsExactlyInAnyOrder("deployment-tag-x", "deployment-tag-y", "deployment-tag-z");
    }

    @Test
    public void testGetProjectDeploymentTagsExcludesTagsOfOtherWorkspaces() {
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other"));

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDeploymentFacadeHelper.createProject(workspace.getId()));
        ProjectDeploymentDTO otherProjectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            otherWorkspace.getId(), projectDeploymentFacadeHelper.createProject(otherWorkspace.getId()));

        projectDeploymentFacade.updateProjectDeploymentTags(
            projectDeploymentDTO.id(), List.of(new Tag("workspace-deployment-tag")));
        projectDeploymentFacade.updateProjectDeploymentTags(
            otherProjectDeploymentDTO.id(), List.of(new Tag("other-workspace-deployment-tag")));

        assertThat(projectDeploymentFacade.getProjectDeploymentTags(workspace.getId(), null))
            .extracting(Tag::getName)
            .containsExactly("workspace-deployment-tag");
        assertThat(projectDeploymentFacade.getProjectDeploymentTags(otherWorkspace.getId(), null))
            .extracting(Tag::getName)
            .containsExactly("other-workspace-deployment-tag");
    }

    @Test
    public void testCreateProjectDeploymentRejectsMissingBlankAndNullRequiredInputs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow publishedProjectWorkflow = publishProjectWithInputsWorkflow(
            projectDTO, "{\"name\": \"name\", \"label\": \"Name\", \"type\": \"string\", \"required\": true}");

        Map<String, Object> nullValueInputs = new HashMap<>();

        nullValueInputs.put("name", null);

        List<Map<String, Object>> invalidInputs = List.of(Map.of(), Map.of("name", "   "), nullValueInputs);

        for (Map<String, Object> inputs : invalidInputs) {
            assertThatThrownBy(
                () -> createProjectDeploymentWithInputs(projectDTO, publishedProjectWorkflow, inputs))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Missing required param: name");
        }

        assertThat(projectDeploymentRepository.findAll()).isEmpty();
    }

    @Test
    public void testCreateProjectDeploymentIgnoresAbsentOptionalInputs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow publishedProjectWorkflow = publishProjectWithInputsWorkflow(
            projectDTO, "{\"name\": \"destinationFolderName\", \"label\": \"Folder\", \"type\": \"string\"}");

        long projectDeploymentId = createProjectDeploymentWithInputs(projectDTO, publishedProjectWorkflow, Map.of());

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .hasSize(1);
    }

    @Disabled
    @Test
    public void testSearchProjectDeployments() {
        // TODO
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowEnabledToEnabledShouldDisableAndReEnable() {
        // Given - Create a project with a workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), true);

        String workflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, true);

        // When - Update the same workflow (enabled to enabled transition)
        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, true);

        // Then - Verify the workflow is still enabled
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> {
                assertThat(workflow.enabled()).isTrue();
                assertThat(workflow.workflowId()).isEqualTo(workflowId);
            });
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowDisabledToEnabledShouldOnlyEnable() {
        // Given - Create a project with a workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), true);

        String workflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, false);

        // When - Enable the workflow (disabled to enabled transition)
        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, true);

        // Then - Verify the workflow is enabled
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> {
                assertThat(workflow.enabled()).isTrue();
                assertThat(workflow.workflowId()).isEqualTo(workflowId);
            });
    }

    @Test
    public void testDisablingWorkflowStopsRunningJobs() {
        // Given - Create a project with a workflow and enable deployment + workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String workflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, workflowId, true);

        // And mock PrincipalJobService to return STARTED job IDs for this deployment/workflow
        List<Long> runningJobIds = List.of(101L, 202L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(workflowIds -> workflowIds.contains(workflowId)), eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        // When - Disable the workflow
        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, workflowId, false);

        // Then - verify each running job was stopped
        verify(jobFacade).stopJob(101L);
        verify(jobFacade).stopJob(202L);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowEnabledToDisabledShouldDisable() {
        // Given - Create a project with a workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), true);

        String workflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, true);

        // When - Disable the workflow (enabled to disabled transition)
        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, false);

        // Then - Verify the workflow is disabled
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> {
                assertThat(workflow.enabled()).isFalse();
                assertThat(workflow.workflowId()).isEqualTo(workflowId);
            });
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowProjectDeploymentDisabledShouldNotAffectTriggers() {
        // Given - Create a project with a workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), false);

        String workflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        // When - Enable the workflow while project deployment is disabled
        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), workflowId, true);

        // Then - Verify the workflow is enabled but triggers should not be affected
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.enabled()).isFalse();
        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> {
                assertThat(workflow.enabled()).isTrue();
                assertThat(workflow.workflowId()).isEqualTo(workflowId);
            });
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowInputsReschedulesEnabledTriggers() {
        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, projectDeploymentWorkflow.getWorkflowId(), true);

        reset(triggerLifecycleFacade);

        projectDeploymentWorkflow = projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
            projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setInputs(Map.of("cronExpression", "5/5 16 * * ?"));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

        InOrder inOrder = inOrder(triggerLifecycleFacade);

        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerDisable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "0/5 15 * * ?")), any());
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "5/5 16 * * ?")), any(),
                any(), anyLong());

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .first()
            .satisfies(
                workflow -> assertThat(workflow.getInputs()).isEqualTo(Map.of("cronExpression", "5/5 16 * * ?")));
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowInputsWithProjectDeploymentDisabledShouldNotAffectTriggers() {
        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?");

        reset(triggerLifecycleFacade);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setInputs(Map.of("cronExpression", "5/5 16 * * ?"));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

        verifyNoInteractions(triggerLifecycleFacade);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowWithStaleVersionKeepsEnabledTriggers() {
        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, projectDeploymentWorkflow.getWorkflowId(), true);

        ProjectDeploymentWorkflow staleProjectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        ProjectDeploymentWorkflow currentProjectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        currentProjectDeploymentWorkflow.setInputs(Map.of("cronExpression", "10/5 15 * * ?"));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(currentProjectDeploymentWorkflow);

        reset(triggerLifecycleFacade);

        staleProjectDeploymentWorkflow.setInputs(Map.of("cronExpression", "5/5 16 * * ?"));

        assertThatThrownBy(
            () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(staleProjectDeploymentWorkflow))
                .isInstanceOf(OptimisticLockingFailureException.class);

        verifyNoInteractions(triggerLifecycleFacade);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRestoresPreviousTriggersWhenEnableFails() {
        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, projectDeploymentWorkflow.getWorkflowId(), true);

        reset(triggerLifecycleFacade);

        doThrow(new IllegalStateException("Trigger registration failed"))
            .when(triggerLifecycleFacade)
            .executeTriggerEnable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "5/5 16 * * ?")), any(),
                any(), anyLong());

        ProjectDeploymentWorkflow updatedProjectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        updatedProjectDeploymentWorkflow.setInputs(Map.of("cronExpression", "5/5 16 * * ?"));

        assertThatThrownBy(
            () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(updatedProjectDeploymentWorkflow))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Trigger registration failed");

        InOrder inOrder = inOrder(triggerLifecycleFacade);

        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerDisable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "0/5 15 * * ?")), any());
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "5/5 16 * * ?")), any(),
                any(), anyLong());
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(
                any(), any(), any(),
                argThat(parameters -> Objects.equals(parameters.get("expression"), "0/5 15 * * ?")), any(),
                any(), anyLong());

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .first()
            .satisfies(
                workflow -> assertThat(workflow.getInputs()).isEqualTo(Map.of("cronExpression", "0/5 15 * * ?")));
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowConnectionDisablesTriggersWithPreviousConnection() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        long oldConnectionId = 1001L;
        long newConnectionId = 1002L;

        ComponentConnection componentConnection = new ComponentConnection(
            "schedule", 1, "trigger_1", "connection", false);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(componentConnection));
        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenReturn(componentConnection);

        Connection connection = new Connection();

        connection.setComponentName("schedule");

        when(connectionService.getConnection(anyLong())).thenReturn(connection);

        workspaceConnectionService.create(oldConnectionId, workspace.getId());
        workspaceConnectionService.create(newConnectionId, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment(
            "0/5 15 * * ?",
            List.of(new ProjectDeploymentWorkflowConnection(oldConnectionId, "connection", "trigger_1")));

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, projectDeploymentWorkflow.getWorkflowId(), true);

        reset(triggerLifecycleFacade);

        projectDeploymentWorkflow = projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
            projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setConnections(
            List.of(new ProjectDeploymentWorkflowConnection(newConnectionId, "connection", "trigger_1")));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

        InOrder inOrder = inOrder(triggerLifecycleFacade);

        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerDisable(any(), any(), any(), any(), eq(oldConnectionId));
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(any(), any(), any(), any(), eq(newConnectionId), any(), anyLong());
    }

    @Test
    public void testCreateProjectDeploymentRejectsConnectionFromAnotherEnvironment() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        stubScheduleConnection(Environment.PRODUCTION);

        assertThatThrownBy(() -> createCronInputProjectDeployment(
            "0/5 15 * * ?", List.of(new ProjectDeploymentWorkflowConnection(1001L, "connection", "trigger_1"))))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("does not belong to the deployment environment");
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsConnectionFromAnotherEnvironment() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        stubScheduleConnection(Environment.DEVELOPMENT);

        long projectDeploymentId = createCronInputProjectDeployment(
            "0/5 15 * * ?", List.of(new ProjectDeploymentWorkflowConnection(1001L, "connection", "trigger_1")));

        stubScheduleConnection(Environment.PRODUCTION);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setConnections(
            List.of(new ProjectDeploymentWorkflowConnection(1002L, "connection", "trigger_1")));

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("does not belong to the deployment environment");

        ProjectDeploymentWorkflow savedProjectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        assertThat(savedProjectDeploymentWorkflow.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(1001L);
    }

    @Disabled
    @Test
    public void testCreateProjectDeploymentRejectsAConnectionOfAnotherWorkspace() {
        stubScheduleConnection(1101L, Environment.DEVELOPMENT, foreignWorkspaceId());

        assertThatThrownBy(() -> createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1101L)))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testCreateProjectDeploymentRejectsAConnectionFromAnotherEnvironment() {
        stubScheduleConnection(1102L, Environment.PRODUCTION, workspace.getId());

        assertThatThrownBy(() -> createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1102L)))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testCreateProjectDeploymentLetsATenantAdminUseAConnectionOfAnotherWorkspace() {
        stubScheduleConnection(1103L, Environment.DEVELOPMENT, foreignWorkspaceId());

        authenticateWithAuthority(AuthorityConstants.ADMIN);

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1103L));

        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1103L);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowAcceptsAConnectionOfTheProjectWorkspaceAndEnvironment() {
        stubScheduleConnection(1104L, Environment.DEVELOPMENT, workspace.getId());
        stubScheduleConnection(1105L, Environment.DEVELOPMENT, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1104L));

        updateProjectDeploymentWorkflowConnection(projectDeploymentId, 1105L);

        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1105L);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsAConnectionOfAnotherWorkspace() {
        stubScheduleConnection(1106L, Environment.DEVELOPMENT, workspace.getId());
        stubScheduleConnection(1107L, Environment.DEVELOPMENT, foreignWorkspaceId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1106L));

        assertThatThrownBy(() -> updateProjectDeploymentWorkflowConnection(projectDeploymentId, 1107L))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1106L);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsAConnectionFromAnotherEnvironment() {
        stubScheduleConnection(1108L, Environment.DEVELOPMENT, workspace.getId());
        stubScheduleConnection(1109L, Environment.PRODUCTION, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1108L));

        assertThatThrownBy(() -> updateProjectDeploymentWorkflowConnection(projectDeploymentId, 1109L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowKeepsAnUnchangedConnectionATenantAdminBound() {
        stubScheduleConnection(1110L, Environment.DEVELOPMENT, foreignWorkspaceId());

        authenticateWithAuthority(AuthorityConstants.ADMIN);

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1110L));

        authenticateWithAuthority(AuthorityConstants.USER);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setInputs(Map.of("cronExpression", "0/10 15 * * ?"));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1110L);
    }

    @Test
    public void testCreateProjectDeploymentRejectsAWorkflowOfAnotherProject() {
        long foreignWorkspaceId = foreignWorkspaceId();

        stubScheduleConnection(1111L, Environment.DEVELOPMENT, foreignWorkspaceId);

        ProjectWorkflow projectWorkflow = publishCronInputProjectWorkflow(workspace.getId());
        ProjectWorkflow foreignProjectWorkflow = publishCronInputProjectWorkflow(foreignWorkspaceId);

        assertThatThrownBy(() -> createCronInputProjectDeployment(
            projectWorkflow.getProjectId(), foreignProjectWorkflow, "0/5 15 * * ?", scheduleConnections(1111L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong to project");
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsAWorkflowOfAnotherProject() {
        long foreignWorkspaceId = foreignWorkspaceId();

        stubScheduleConnection(1112L, Environment.DEVELOPMENT, workspace.getId());
        stubScheduleConnection(1113L, Environment.DEVELOPMENT, foreignWorkspaceId);

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1112L));

        ProjectWorkflow foreignProjectWorkflow = publishCronInputProjectWorkflow(foreignWorkspaceId);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        String workflowId = projectDeploymentWorkflow.getWorkflowId();

        projectDeploymentWorkflow.setConnections(scheduleConnections(1113L));
        projectDeploymentWorkflow.setWorkflowId(foreignProjectWorkflow.getWorkflowId());

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(IllegalArgumentException.class);

        ProjectDeploymentWorkflow storedProjectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        assertThat(storedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo(workflowId);
        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1112L);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsARowOfAnotherProjectDeployment() {
        stubScheduleConnection(1114L, Environment.DEVELOPMENT, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1114L));
        long otherProjectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", List.of());

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setProjectDeploymentId(otherProjectDeploymentId);

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testUpdateProjectDeploymentRejectsADeploymentOfAnotherProject() {
        stubScheduleConnection(1115L, Environment.DEVELOPMENT, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1115L));

        ProjectWorkflow otherProjectWorkflow = publishCronInputProjectWorkflow(workspace.getId());

        ProjectDeploymentDTO currentProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentId)
            .projectId(otherProjectWorkflow.getProjectId())
            .name(currentProjectDeployment.name())
            .environment(Environment.DEVELOPMENT)
            .projectVersion(1)
            .projectDeploymentWorkflows(currentProjectDeployment.projectDeploymentWorkflows())
            .version(currentProjectDeployment.version())
            .build();

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(updateDTO))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    public void testUpdateProjectDeploymentRejectsAWorkflowIdOfAnotherProjectVersion() {
        stubScheduleConnection(1115L, Environment.DEVELOPMENT, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1115L));

        ProjectDeploymentDTO currentProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        projectFacade.publishProject(currentProjectDeployment.projectId(), "Published v2 for test", false);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentId)
            .projectId(currentProjectDeployment.projectId())
            .name(currentProjectDeployment.name())
            .environment(Environment.DEVELOPMENT)
            .projectVersion(2)
            .projectDeploymentWorkflows(currentProjectDeployment.projectDeploymentWorkflows())
            .version(currentProjectDeployment.version())
            .build();

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(updateDTO))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not belong to project");

        ProjectDeploymentDTO storedProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        assertThat(storedProjectDeployment.projectVersion()).isEqualTo(currentProjectDeployment.projectVersion());
        assertThat(storedProjectDeployment.projectDeploymentWorkflows()).hasSize(1);
    }

    @Test
    public void testUpdateProjectDeploymentWorkflowRejectsMovingAnAdminBoundConnectionToAnotherSlot() {
        stubScheduleConnection(1116L, Environment.DEVELOPMENT, foreignWorkspaceId());

        authenticateWithAuthority(AuthorityConstants.ADMIN);

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1116L));

        SecurityContextHolder.clearContext();

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setConnections(
            List.of(
                new ProjectDeploymentWorkflowConnection(1116L, "connection", "trigger_1"),
                new ProjectDeploymentWorkflowConnection(1116L, "otherConnection", "trigger_1")));

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(getStoredConnectionIds(projectDeploymentId)).containsExactly(1116L);
    }

    @Test
    public void testDeployProjectTakesTheConnectionsOfTheDraft() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1201L, Environment.DEVELOPMENT);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, "My deployment", "About it");

        assertThat(deployedProject.workflows()).containsExactly(DeployedWorkflow.of("Schedule Workflow", List.of()));

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
            deployedProject.projectDeploymentId());

        assertThat(projectDeployment.name()).isEqualTo("My deployment");
        assertThat(projectDeployment.description()).isEqualTo("About it");
        assertThat(projectDeployment.environment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(projectDeployment.projectVersion()).isEqualTo(1);
        assertThat(projectDeployment.enabled()).isFalse();
        assertThat(projectDeployment.projectDeploymentWorkflows())
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.enabled()).isTrue();
                assertThat(projectDeploymentWorkflow.workflowId()).isEqualTo(projectWorkflow.getWorkflowId());
                assertThat(projectDeploymentWorkflow.connections())
                    .containsExactly(new ProjectDeploymentWorkflowConnection(1201L, "connection", "trigger_1"));
            });
    }

    @Test
    public void testDeployProjectKeepsTheGivenUuid() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1221L, Environment.DEVELOPMENT);
        UUID uuid = UUID.randomUUID();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, null, null, uuid);

        assertThat(getUuid(deployedProject.projectDeploymentId())).isEqualTo(uuid);
    }

    @Test
    public void testResolveProjectDeploymentLineageFindsTheDeploymentInTheTargetEnvironment() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1222L, Environment.DEVELOPMENT);
        long projectId = projectWorkflow.getProjectId();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.DEVELOPMENT, null, null);
        UUID uuid = getUuid(deployedProject.projectDeploymentId());

        assertThat(projectDeploymentFacade.resolveProjectDeploymentLineage(projectId, null, Environment.DEVELOPMENT))
            .isEqualTo(new ProjectDeploymentLineage(uuid, deployedProject.projectDeploymentId()));
        assertThat(projectDeploymentFacade.resolveProjectDeploymentLineage(projectId, null, Environment.STAGING))
            .isEqualTo(new ProjectDeploymentLineage(uuid, null));
    }

    @Test
    public void testResolveProjectDeploymentLineageOfAProjectWithoutDeployments() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1223L, Environment.DEVELOPMENT);

        assertThat(
            projectDeploymentFacade.resolveProjectDeploymentLineage(
                projectWorkflow.getProjectId(), null, Environment.STAGING))
                    .isEqualTo(new ProjectDeploymentLineage(null, null));
    }

    @Test
    public void testResolveProjectDeploymentLineageRejectsDeploymentsThatAreNotLinked() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1224L, Environment.DEVELOPMENT);
        long projectId = projectWorkflow.getProjectId();

        DeployedProject firstDeployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.DEVELOPMENT, "First", null);

        projectDeploymentFacade.deployProject(projectId, 1, Environment.DEVELOPMENT, "Second", null);

        assertThatThrownBy(
            () -> projectDeploymentFacade.resolveProjectDeploymentLineage(projectId, null, Environment.STAGING))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("not linked to each other")
                .hasMessageContaining("\"First\"")
                .hasMessageContaining("\"Second\"");

        long firstProjectDeploymentId = firstDeployedProject.projectDeploymentId();

        assertThat(
            projectDeploymentFacade.resolveProjectDeploymentLineage(
                projectId, firstProjectDeploymentId, Environment.DEVELOPMENT))
                    .isEqualTo(
                        new ProjectDeploymentLineage(
                            getUuid(firstProjectDeploymentId), firstProjectDeploymentId));
    }

    @Test
    public void testResolveProjectDeploymentLineageRejectsADeploymentOfAnotherProject() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1225L, Environment.DEVELOPMENT);
        ProjectWorkflow otherProjectWorkflow = publishScheduleProjectWorkflow(1226L, Environment.DEVELOPMENT);

        DeployedProject otherDeployedProject = projectDeploymentFacade.deployProject(
            otherProjectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, null, null);

        assertThatThrownBy(
            () -> projectDeploymentFacade.resolveProjectDeploymentLineage(
                projectWorkflow.getProjectId(), otherDeployedProject.projectDeploymentId(), Environment.STAGING))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("does not belong to project");
    }

    @Test
    public void testDeployProjectIsNamedAfterTheProjectByDefault() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1205L, Environment.DEVELOPMENT);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, null, null);

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
            deployedProject.projectDeploymentId());
        ProjectDTO project = projectFacade.getProject(projectWorkflow.getProjectId());

        assertThat(projectDeployment.name()).isEqualTo(project.name());
    }

    @Test
    public void testDeployProjectDeploysAnAgentAndEnablesOnlyWhatIsReady() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Daily report",
                    "triggers": [
                        {"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}
                    ],
                    "tasks": []
                }""");

        Workflow agentWorkflow = workflowService.create(
            """
                {
                    "label": "Support agent",
                    "triggers": [
                        {"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}
                    ],
                    "tasks": [
                        {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "parameters": {}}
                    ]
                }""",
            Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectDTO.id(), 1, agentWorkflow.getId(), ProjectWorkflowType.AI_AGENT);

        stubConnection(1210L, "anthropic", Environment.DEVELOPMENT, workspace.getId());

        ComponentConnection modelComponentConnection = new ComponentConnection(
            "anthropic", 1, "aiAgent_1", "anthropic_1", true);
        ComponentConnection toolComponentConnection = new ComponentConnection("slack", 1, "aiAgent_1", "slack_1", true);

        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(modelComponentConnection, toolComponentConnection));
        when(componentConnectionFacade.getComponentConnection(anyString(), eq("aiAgent_1"), eq("anthropic_1")))
            .thenReturn(modelComponentConnection);

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            agentWorkflow.getId(), "aiAgent_1", "anthropic_1", 1210L, true, Environment.DEVELOPMENT.ordinal());

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        assertThat(deployedProject.workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Daily report", List.of()),
            DeployedWorkflow.of(
                "Support agent", List.of("slack connection of aiAgent_1 (none selected for DEVELOPMENT)")));

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
            deployedProject.projectDeploymentId());

        assertThat(projectDeployment.projectDeploymentWorkflows())
            .filteredOn(projectDeploymentWorkflow -> !projectDeploymentWorkflow.enabled())
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.connections())
                .containsExactly(new ProjectDeploymentWorkflowConnection(1210L, "anthropic_1", "aiAgent_1")));

        projectDeploymentFacade.enableProjectDeployment(deployedProject.projectDeploymentId(), true);

        verify(triggerLifecycleFacade, times(1)).executeTriggerEnable(
            any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    public void testApprovalLockComparesWithTheDeployedOrTheNewestPublishedVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        long projectId = projectDTO.id();

        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.STAGING, 1)).isEmpty();

        addAgentWorkflow(projectId);

        projectFacade.publishProject(projectId, "Without a list", false);

        long firstProjectDeploymentId = createAgentDeployment(projectId, 1, Environment.DEVELOPMENT);

        publishAgentWithList(projectId, 2);

        long secondProjectDeploymentId = createAgentDeployment(projectId, 2, Environment.STAGING);

        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.PRODUCTION, 1))
            .contains(
                "An agent in this project limits who can answer its approvals, and version 1 limits less, so a " +
                    "person has to make this change in ByteChef.");
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, secondProjectDeploymentId, 1))
            .isPresent();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, firstProjectDeploymentId, 1))
            .isEmpty();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, firstProjectDeploymentId, 2))
            .isEmpty();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.PRODUCTION, 2))
            .isEmpty();
    }

    @Test
    public void testApprovalLockComparesANewDeploymentWithTheDeploymentsOfItsEnvironment() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        long projectId = projectDTO.id();

        addAgentWorkflow(projectId);
        publishAgentWithList(projectId, 1);

        createAgentDeployment(projectId, 1, Environment.PRODUCTION);

        updateAgentWorkflow(projectId, 2, "{}");

        projectFacade.publishProject(projectId, "The list is gone", false);

        long secondProjectDeploymentId = createAgentDeployment(projectId, 2, Environment.PRODUCTION);
        long developmentProjectDeploymentId = createAgentDeployment(projectId, 2, Environment.DEVELOPMENT);

        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.PRODUCTION, 2))
            .isPresent();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.DEVELOPMENT, 2))
            .isEmpty();
        assertThat(
            projectDeploymentFacade.fetchAgentApprovalLockReason(secondProjectDeploymentId, Environment.PRODUCTION))
                .isPresent();
        assertThat(
            projectDeploymentFacade.fetchAgentApprovalLockReason(
                developmentProjectDeploymentId, Environment.DEVELOPMENT))
                    .isEmpty();
        assertThat(
            projectDeploymentFacade.fetchAgentApprovalLockReason(
                developmentProjectDeploymentId, Environment.PRODUCTION))
                    .isPresent();
    }

    @Test
    public void testApprovalLockFindsAnAgentThatIsMissingFromTheNewestVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        long projectId = projectDTO.id();

        addAgentWorkflow(projectId);

        projectFacade.publishProject(projectId, "Without a list", false);

        publishAgentWithList(projectId, 2);

        createAgentDeployment(projectId, 2, Environment.PRODUCTION);

        projectWorkflowService.delete(projectId, 3, getAgentWorkflowId(projectId, 3));

        projectFacade.publishProject(projectId, "Without the agent", false);

        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.PRODUCTION, 1))
            .isPresent();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, Environment.PRODUCTION, 3))
            .isEmpty();
    }

    @Test
    public void testApprovalLockComparesAVersionChangeOfAnEnabledDeploymentWithItsEnvironment() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        long projectId = projectDTO.id();

        projectFacade.publishProject(projectId, "Before the agent", false);

        addAgentWorkflow(projectId, 2);
        publishAgentWithList(projectId, 2);

        createAgentDeployment(projectId, 2, Environment.PRODUCTION);

        updateAgentWorkflow(projectId, 3, "{}");

        projectFacade.publishProject(projectId, "The list is gone", false);

        long disabledProjectDeploymentId = createAgentDeployment(projectId, 1, Environment.PRODUCTION);
        long enabledProjectDeploymentId = createAgentDeployment(projectId, 1, Environment.PRODUCTION);
        long developmentProjectDeploymentId = createAgentDeployment(projectId, 1, Environment.DEVELOPMENT);
        long loosenedProjectDeploymentId = createAgentDeployment(projectId, 3, Environment.PRODUCTION);

        projectDeploymentFacade.enableProjectDeployment(enabledProjectDeploymentId, true);
        projectDeploymentFacade.enableProjectDeployment(developmentProjectDeploymentId, true);
        projectDeploymentFacade.enableProjectDeployment(loosenedProjectDeploymentId, true);

        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, enabledProjectDeploymentId, 3))
            .isPresent();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, enabledProjectDeploymentId, 2))
            .isEmpty();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, developmentProjectDeploymentId, 3))
            .isEmpty();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, loosenedProjectDeploymentId, 3))
            .isEmpty();
        assertThat(projectDeploymentFacade.fetchAgentApprovalLockReason(projectId, disabledProjectDeploymentId, 3))
            .isEmpty();
        assertThat(
            projectDeploymentFacade.fetchAgentApprovalLockReason(disabledProjectDeploymentId, Environment.PRODUCTION))
                .isEmpty();
    }

    @Test
    public void testUpdateProjectDeploymentDetailsKeepsTheVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        long projectId = projectDTO.id();

        addAgentWorkflow(projectId);

        projectFacade.publishProject(projectId, "First", false);
        projectFacade.publishProject(projectId, "Second", false);

        long projectDeploymentId = createAgentDeployment(projectId, 1, Environment.PRODUCTION);

        projectDeploymentFacade.updateProjectDeploymentDetails(projectDeploymentId, "New name", "New description");

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        assertThat(projectDeploymentDTO.name()).isEqualTo("New name");
        assertThat(projectDeploymentDTO.description()).isEqualTo("New description");
        assertThat(projectDeploymentDTO.projectVersion()).isEqualTo(1);
        assertThat(projectDeploymentDTO.environment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    public void testApprovalLockRejectsADeploymentOfAnotherProject() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1230L, Environment.DEVELOPMENT);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, null, null);

        ProjectDTO otherProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        assertThatThrownBy(
            () -> projectDeploymentFacade.fetchAgentApprovalLockReason(
                otherProjectDTO.id(), deployedProject.projectDeploymentId(), 1))
                    .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testDeployProjectReportsComponentsThatAreNotAvailable() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Support agent",
                    "triggers": [
                        {"label": "New lead", "name": "trigger_1", "type": "acmeCrm/v1/newLead"}
                    ],
                    "tasks": [
                        {
                            "name": "aiAgent_1",
                            "type": "aiAgent/v1/chat",
                            "parameters": {},
                            "clusterElements": {
                                "model": {"name": "openAi_1", "type": "openAi/v1/model", "parameters": {}},
                                "tools": [
                                    {"name": "acmeBilling_1", "type": "acmeBilling/v2/charge", "parameters": {}}
                                ]
                            }
                        },
                        {"name": "loop_1", "type": "loop/v1", "parameters": {"items": [], "iteratee": []}}
                    ]
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        when(componentDefinitionService.fetchComponentDefinition("acmeCrm", 1)).thenReturn(Optional.empty());
        when(componentDefinitionService.fetchComponentDefinition("acmeBilling", 2)).thenReturn(Optional.empty());

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        assertThat(deployedProject.workflows()).containsExactly(
            DeployedWorkflow.of(
                "Support agent",
                List.of(
                    "component acmeCrm of trigger_1 (not available)",
                    "component acmeBilling of acmeBilling_1 (not available)")));
    }

    @Test
    public void testDeployProjectLeavesOutADeletedConnectionOfTheDraft() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1213L, Environment.DEVELOPMENT);

        when(connectionService.fetchConnection(1213L)).thenReturn(Optional.empty());

        assertMissingScheduleConnection(projectWorkflow, Environment.DEVELOPMENT, UNUSABLE_CONNECTION);
    }

    @Test
    public void testDeployProjectLeavesOutAConnectionOfAnotherEnvironment() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1202L, Environment.DEVELOPMENT);

        assertMissingScheduleConnection(projectWorkflow, Environment.STAGING, UNUSABLE_CONNECTION);
    }

    @Test
    public void testDeployProjectLeavesOutAConnectionTheWorkflowCannotUse() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(
            1203L, Environment.DEVELOPMENT, foreignWorkspaceId(), Set.of(Environment.values()));

        assertMissingScheduleConnection(projectWorkflow, Environment.DEVELOPMENT, UNUSABLE_CONNECTION);
    }

    @Test
    public void testDeployProjectLeavesOutAConnectionOfAnotherComponent() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1204L, Environment.DEVELOPMENT);

        Connection connection = connectionService.getConnection(1204L);

        connection.setComponentName("slack");

        assertMissingScheduleConnection(projectWorkflow, Environment.DEVELOPMENT, UNUSABLE_CONNECTION);
    }

    @Test
    public void testDeployProjectReportsTheConnectionOfAWorkflowThatIsNoLongerInTheDraft() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1206L, Environment.DEVELOPMENT);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectWorkflow.getProjectId(), 2)
            .getFirst();

        projectWorkflowRepository.delete(draftProjectWorkflow);

        assertMissingScheduleConnection(
            projectWorkflow, Environment.DEVELOPMENT, "(none selected for DEVELOPMENT)");
    }

    @Test
    public void testDeployProjectReportsAnOptionalConnectionThatIsSelectedOnlyForAnotherEnvironment() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(
            1207L, Environment.DEVELOPMENT, workspace.getId(), Set.of(Environment.DEVELOPMENT));

        stubOptionalScheduleConnection();

        assertMissingScheduleConnection(projectWorkflow, Environment.STAGING, "(none selected for STAGING)");
    }

    @Test
    public void testDeployProjectAcceptsAnOptionalConnectionThatWasNeverSelected() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(
            1208L, Environment.DEVELOPMENT, workspace.getId(), Set.of());

        stubOptionalScheduleConnection();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.STAGING, null, null);

        assertThat(deployedProject.workflows()).containsExactly(DeployedWorkflow.of("Schedule Workflow", List.of()));
    }

    @Test
    public void testDeployProjectSwitchesOffAWorkflowWithRequiredInputs() {
        ProjectWorkflow projectWorkflow = publishCronInputProjectWorkflow(workspace.getId());

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, Environment.DEVELOPMENT, null, null);

        assertThat(deployedProject.workflows())
            .singleElement()
            .satisfies(deployedWorkflow -> {
                assertThat(deployedWorkflow.missing()).containsExactly("input cronExpression");
                assertThat(deployedWorkflow.enabled()).isFalse();
            });
    }

    @Test
    public void testDeployProjectRejectsAVersionWithoutWorkflows() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1209L, Environment.DEVELOPMENT);

        long projectId = projectWorkflow.getProjectId();

        assertThatThrownBy(
            () -> projectDeploymentFacade.deployProject(projectId, 9, Environment.DEVELOPMENT, null, null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage("Project %s has no workflows in version 9".formatted(projectId));
    }

    @Test
    public void testChangeProjectDeploymentVersionAddsTheWorkflowsThatAreNewInTheVersion() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1220L, Environment.DEVELOPMENT);
        long projectId = projectWorkflow.getProjectId();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.DEVELOPMENT, "My deployment", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        String readyWorkflowId = addDraftWorkflow(projectId, "Ready Workflow");

        workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
            readyWorkflowId, "trigger_1", "connection", 1220L, true, Environment.DEVELOPMENT.ordinal());

        addDraftWorkflow(projectId, "Unfinished Workflow");

        projectFacade.publishProject(projectId, "Published v2 for test", false);

        List<AddedWorkflow> addedWorkflows = projectDeploymentFacade.changeProjectDeploymentVersion(
            projectDeploymentId, 2);

        assertThat(addedWorkflows)
            .extracting(AddedWorkflow::workflow, AddedWorkflow::missing)
            .containsExactlyInAnyOrder(
                tuple("Ready Workflow", List.of()),
                tuple(
                    "Unfinished Workflow",
                    List.of("schedule connection of trigger_1 (none selected for DEVELOPMENT)")));

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        assertThat(projectDeployment.name()).isEqualTo("My deployment");
        assertThat(projectDeployment.projectVersion()).isEqualTo(2);

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows = projectDeployment.projectDeploymentWorkflows();
        ProjectDeploymentWorkflowConnection connection = new ProjectDeploymentWorkflowConnection(
            1220L, "connection", "trigger_1");

        assertThat(projectDeploymentWorkflows).hasSize(3);
        assertThat(projectDeploymentWorkflows)
            .filteredOn(ProjectDeploymentWorkflowDTO::enabled)
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.workflowUuid()).isEqualTo(projectWorkflow.getUuidAsString());
                assertThat(projectDeploymentWorkflow.connections()).containsExactly(connection);
            });
        assertThat(projectDeploymentWorkflows)
            .filteredOn(projectDeploymentWorkflow -> !projectDeploymentWorkflow.enabled())
            .extracting(ProjectDeploymentWorkflowDTO::workflowId, ProjectDeploymentWorkflowDTO::connections)
            .containsExactlyInAnyOrder(
                tuple(getAddedWorkflowId(addedWorkflows, "Ready Workflow"), List.of(connection)),
                tuple(getAddedWorkflowId(addedWorkflows, "Unfinished Workflow"), List.of()));
    }

    @Test
    public void testChangeProjectDeploymentVersionLeavesOutAWorkflowTheDeploymentAlreadyLeftOut() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1221L, Environment.DEVELOPMENT);
        long projectId = projectWorkflow.getProjectId();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectId)
                .name("Without workflows")
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .projectDeploymentWorkflows(List.of())
                .build());

        projectFacade.publishProject(projectId, "Published v2 for test", false);

        assertThat(projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2)).isEmpty();
        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)).isEmpty();
    }

    @Test
    public void testChangeProjectDeploymentVersionRejectsAVersionWithoutWorkflows() {
        ProjectWorkflow projectWorkflow = publishScheduleProjectWorkflow(1222L, Environment.DEVELOPMENT);
        long projectId = projectWorkflow.getProjectId();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.DEVELOPMENT, null, null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        assertThatThrownBy(() -> projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 9))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Project %s has no workflows in version 9".formatted(projectId));

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)).hasSize(1);
    }

    @Test
    public void testDeployProjectLeavesOffAWorkflowWhoseCalledWorkflowMissesAConnection() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCallChain(projectDTO);
        stubOracleConnections(true);

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        String missing = "oracle connection of oracle_1 (none selected for DEVELOPMENT)";

        assertThat(deployedProject.workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Called", List.of(missing)),
            DeployedWorkflow.of("Middle", List.of(missing + " in the called workflow Called")),
            DeployedWorkflow.of("Caller", List.of(missing + " in the called workflow Called")));
        assertThat(
            projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(deployedProject.projectDeploymentId()))
                .hasSize(3)
                .noneMatch(ProjectDeploymentWorkflow::isEnabled);
    }

    @Test
    public void testDeployProjectLeavesOffAWorkflowWhoseCalledAgentMissesAConnection() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow agentProjectWorkflow = addCronWorkflow(projectDTO, "Support agent", ORACLE_TASKS);

        addCronWorkflow(projectDTO, "Caller", agentCallTasks("agent-uuid"));
        addCronWorkflow(projectDTO, "Caller of a deleted agent", agentCallTasks("deleted-agent-uuid"));
        stubOracleConnections(true);

        when(subflowAiAgentDataSource.resolveAgent(eq("agent-uuid"), anyString(), eq(true)))
            .thenReturn(new ResolvedAiAgent(agentProjectWorkflow.getUuidAsString(), "support_agent", "Support agent"));
        when(subflowAiAgentDataSource.resolveAgent(eq("deleted-agent-uuid"), anyString(), eq(true)))
            .thenThrow(new IllegalArgumentException("Agent not found for uuid deleted-agent-uuid"));

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        String missing = "oracle connection of oracle_1 (none selected for DEVELOPMENT)";

        assertThat(deployedProject.workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Support agent", List.of(missing)),
            DeployedWorkflow.of("Caller", List.of(missing + " in the called workflow Support agent")),
            DeployedWorkflow.of("Caller of a deleted agent", List.of()));
    }

    @Test
    public void testDeployProjectLeavesOffCallersOfAnotherProjectUntilThatProjectIsDeployed() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCallersOfAnotherProject(projectDTO, addCronWorkflow(calledProjectDTO, "Support agent", "[]"));

        String missing = "the called workflow Support agent (project %s has no enabled DEVELOPMENT deployment of it)"
            .formatted(calledProjectDTO.name());

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        assertThat(deployInDevelopment(projectDTO).workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Agent caller", List.of(missing)),
            DeployedWorkflow.of("Workflow caller", List.of(missing)));
    }

    @Test
    public void testDeployProjectLeavesOffCallersOfAnotherProjectWhileItsDeploymentIsDisabled() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCallersOfAnotherProject(projectDTO, addCronWorkflow(calledProjectDTO, "Support agent", "[]"));

        projectFacade.publishProject(calledProjectDTO.id(), "Published for test", false);
        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        deployInDevelopment(calledProjectDTO);

        assertThat(deployInDevelopment(projectDTO).workflows())
            .hasSize(2)
            .noneMatch(DeployedWorkflow::enabled);
    }

    @Test
    public void testDeployProjectLeavesOffCallersOfAWorkflowAnotherProjectHasNotPublishedYet() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCronWorkflow(calledProjectDTO, "Published", "[]");
        projectFacade.publishProject(calledProjectDTO.id(), "Published for test", false);

        DeployedProject calledDeployedProject = deployInDevelopment(calledProjectDTO);

        projectDeploymentFacade.enableProjectDeployment(calledDeployedProject.projectDeploymentId(), true);

        addCallersOfAnotherProject(projectDTO, addCronWorkflow(calledProjectDTO, "Draft agent", "[]"));
        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        assertThat(deployInDevelopment(projectDTO).workflows())
            .hasSize(2)
            .noneMatch(DeployedWorkflow::enabled);
    }

    @Test
    public void testDeployProjectSwitchesOnCallersOfAnotherProjectWithAnEnabledDeployment() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCallersOfAnotherProject(projectDTO, addCronWorkflow(calledProjectDTO, "Support agent", "[]"));

        projectFacade.publishProject(calledProjectDTO.id(), "Published for test", false);
        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject calledDeployedProject = deployInDevelopment(calledProjectDTO);

        projectDeploymentFacade.enableProjectDeployment(calledDeployedProject.projectDeploymentId(), true);

        assertThat(deployInDevelopment(projectDTO).workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Agent caller", List.of()), DeployedWorkflow.of("Workflow caller", List.of()));
    }

    @Test
    public void testDeployProjectReportsAConnectionACalledWorkflowOfAnotherProjectMisses() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCallersOfAnotherProject(projectDTO, addCronWorkflow(calledProjectDTO, "Support agent", ORACLE_TASKS));
        stubOracleConnections(true);

        projectFacade.publishProject(calledProjectDTO.id(), "Published for test", false);
        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject calledDeployedProject = deployInDevelopment(calledProjectDTO);

        projectDeploymentFacade.enableProjectDeployment(calledDeployedProject.projectDeploymentId(), true);

        String missing =
            "oracle connection of oracle_1 (none set in the deployment) in the called workflow Support agent";

        assertThat(deployInDevelopment(projectDTO).workflows()).containsExactlyInAnyOrder(
            DeployedWorkflow.of("Agent caller", List.of(missing)),
            DeployedWorkflow.of("Workflow caller", List.of(missing)));
    }

    @Test
    public void testSaveProjectDeploymentWorkflowRefusesWhileTheProjectOfACalledAgentIsNotDeployed() {
        ProjectDTO calledProjectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCallersOfAnotherProject(
            projectDTO, addCronWorkflow(calledProjectDTO, "Support agent", "[]"));

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = toProjectDeploymentWorkflow(
            projectDeploymentId, getPublishedWorkflowId(projectDTO, projectWorkflow), List.of(), true);

        assertThatThrownBy(() -> projectDeploymentFacade.saveProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Support agent")
            .hasMessageContaining(calledProjectDTO.name());
    }

    @Test
    public void testChangeProjectDeploymentVersionReportsWhatTheWorkflowsAnAddedWorkflowCallsMiss() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow keptProjectWorkflow = addCronWorkflow(projectDTO, "Kept", ORACLE_TASKS);

        stubOracleConnections(true);

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        ProjectWorkflow addedProjectWorkflow = addCronWorkflow(projectDTO, "Added", ORACLE_TASKS);

        addCronWorkflow(projectDTO, "Caller of kept", subflowTasks(keptProjectWorkflow.getUuidAsString()));
        addCronWorkflow(projectDTO, "Caller of added", subflowTasks(addedProjectWorkflow.getUuidAsString()));

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        List<AddedWorkflow> addedWorkflows = projectDeploymentFacade.changeProjectDeploymentVersion(
            deployedProject.projectDeploymentId(), 2);

        String missing = "oracle connection of oracle_1 (none selected for DEVELOPMENT)";

        assertThat(addedWorkflows)
            .extracting(AddedWorkflow::workflow, AddedWorkflow::missing)
            .containsExactlyInAnyOrder(
                tuple("Added", List.of(missing)),
                tuple("Caller of kept", List.of(
                    "oracle connection of oracle_1 (none set in the deployment) in the called workflow Kept")),
                tuple("Caller of added", List.of(missing + " in the called workflow Added")));
    }

    @Test
    public void testChangeProjectDeploymentVersionReportsACalledWorkflowTheDeploymentLeftOut() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow leftOutProjectWorkflow = addCronWorkflow(projectDTO, "Left out", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        addCronWorkflow(projectDTO, "Caller", subflowTasks(leftOutProjectWorkflow.getUuidAsString()));

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        assertThat(projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2))
            .extracting(AddedWorkflow::workflow, AddedWorkflow::missing)
            .containsExactly(tuple("Caller", List.of("the called workflow Left out (not in the deployment)")));
    }

    @Test
    public void testSaveProjectDeploymentWorkflowRefusesWhileACalledAgentMissesAConnection() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow agentProjectWorkflow = addCronWorkflow(projectDTO, "Support agent", ORACLE_TASKS);
        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Caller", agentCallTasks("agent-uuid"));

        when(subflowAiAgentDataSource.resolveAgent(eq("agent-uuid"), anyString(), eq(true)))
            .thenReturn(new ResolvedAiAgent(agentProjectWorkflow.getUuidAsString(), "support_agent", "Support agent"));

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        stubOracleConnections(true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = toProjectDeploymentWorkflow(
            projectDeploymentId, getPublishedWorkflowId(projectDTO, projectWorkflow), List.of(), true);

        assertThatThrownBy(() -> projectDeploymentFacade.saveProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(getPublishedWorkflowId(projectDTO, agentProjectWorkflow))
            .hasMessageContaining("oracle_1");
    }

    @Test
    public void testEnablingRejectsAVersionThatWasNotChecked() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCronWorkflow(projectDTO, "First", "[]");

        projectFacade.publishProject(projectDTO.id(), "First version", false);
        projectFacade.publishProject(projectDTO.id(), "Second version", false);

        long projectDeploymentId = projectDeploymentFacade
            .deployProject(projectDTO.id(), 1, Environment.DEVELOPMENT, null, null)
            .projectDeploymentId();

        projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2);

        String workflowId = getOnlyProjectDeploymentWorkflow(projectDeploymentId).getWorkflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, false);

        assertThatThrownBy(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, 1))
                .hasMessageContaining("was changed in the meantime. Try again.");
        assertThat(getOnlyProjectDeploymentWorkflow(projectDeploymentId).isEnabled()).isFalse();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, 2);

        assertThat(getOnlyProjectDeploymentWorkflow(projectDeploymentId).isEnabled()).isTrue();
        assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, 1))
            .hasMessageContaining("was changed in the meantime. Try again.");
        assertThat(projectDeploymentFacade.getProjectDeployment(projectDeploymentId)
            .enabled()).isFalse();

        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            any(), any(), any(), any(), any(), any(), anyLong());

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, 2);

        assertThat(projectDeploymentFacade.getProjectDeployment(projectDeploymentId)
            .enabled()).isTrue();
        verify(triggerLifecycleFacade).executeTriggerEnable(any(), any(), any(), any(), any(), any(), anyLong());
    }

    private ProjectDeploymentWorkflow getOnlyProjectDeploymentWorkflow(long projectDeploymentId) {
        return projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();
    }

    @Test
    public void testEnableProjectDeploymentDisablesWhatItEnabledWhenALaterWorkflowFails() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCronWorkflow(projectDTO, "First", "[]");
        addCronWorkflow(projectDTO, "Second", "[]");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        List<String> enabledWorkflowIds = failSecondTriggerEnable();

        assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Trigger registration failed");

        assertThat(enabledWorkflowIds).hasSize(1);

        verify(triggerLifecycleFacade, times(1)).executeTriggerDisable(
            eq(enabledWorkflowIds.getFirst()), any(), any(), any(), any());
        verify(triggerLifecycleFacade, times(1)).executeTriggerDisable(any(), any(), any(), any(), any());
    }

    @Test
    public void testEnableProjectDeploymentDisablesTheFirstTriggerWhenTheSecondOneFails() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Two triggers",
                    "triggers": [
                        {"name": "trigger_1", "type": "schedule/v1/cron", "parameters": {"expression": "0 9 * * *"}},
                        {"name": "trigger_2", "type": "schedule/v1/cron", "parameters": {"expression": "0 8 * * *"}}
                    ],
                    "tasks": []
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        failSecondTriggerEnable();

        assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Trigger registration failed");

        verify(triggerLifecycleFacade, times(1)).executeTriggerDisable(
            any(), argThat(workflowExecutionId -> Objects.equals(workflowExecutionId.getTriggerName(), "trigger_1")),
            any(), any(), any());
        verify(triggerLifecycleFacade, times(1)).executeTriggerDisable(any(), any(), any(), any(), any());
    }

    @Test
    public void testEnableProjectDeploymentKeepsRunningTriggersWhenEnablingItAgainFails() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        addCronWorkflow(projectDTO, "First", "[]");
        addCronWorkflow(projectDTO, "Second", "[]");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        failSecondTriggerEnable();

        assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true))
            .isInstanceOf(IllegalStateException.class);

        verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
    }

    private List<String> failSecondTriggerEnable() {
        List<String> enabledWorkflowIds = new ArrayList<>();

        reset(triggerLifecycleFacade);

        doAnswer(invocation -> {
            if (!enabledWorkflowIds.isEmpty()) {
                throw new IllegalStateException("Trigger registration failed");
            }

            enabledWorkflowIds.add(invocation.getArgument(0));

            return null;
        })
            .when(triggerLifecycleFacade)
            .executeTriggerEnable(any(), any(), any(), any(), any(), any(), anyLong());

        return enabledWorkflowIds;
    }

    private void addCallChain(ProjectDTO projectDTO) {
        ProjectWorkflow calledProjectWorkflow = addCronWorkflow(projectDTO, "Called", ORACLE_TASKS);
        ProjectWorkflow middleProjectWorkflow = addCronWorkflow(
            projectDTO, "Middle", subflowTasks(calledProjectWorkflow.getUuidAsString()));

        addCronWorkflow(projectDTO, "Caller", subflowTasks(middleProjectWorkflow.getUuidAsString()));
    }

    private ProjectWorkflow addCallersOfAnotherProject(ProjectDTO projectDTO, ProjectWorkflow calledProjectWorkflow) {
        String calledWorkflowUuid = calledProjectWorkflow.getUuidAsString();

        when(subflowAiAgentDataSource.resolveAgent(eq("agent-uuid"), anyString(), eq(true)))
            .thenReturn(new ResolvedAiAgent(calledWorkflowUuid, "support_agent", "Support agent"));

        addCronWorkflow(projectDTO, "Workflow caller", subflowTasks(calledWorkflowUuid));

        return addCronWorkflow(projectDTO, "Agent caller", agentCallTasks("agent-uuid"));
    }

    private void addAgentWorkflow(long projectId) {
        addAgentWorkflow(projectId, 1);
    }

    private void addAgentWorkflow(long projectId, int projectVersion) {
        Workflow workflow = workflowService.create(
            agentDefinition("{}"), Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, projectVersion, workflow.getId(), ProjectWorkflowType.AI_AGENT);
    }

    private long createAgentDeployment(long projectId, int projectVersion, Environment environment) {
        return projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectId)
                .name("Version " + projectVersion + " " + environment)
                .environment(environment)
                .projectVersion(projectVersion)
                .projectDeploymentWorkflows(List.of())
                .build());
    }

    private String getAgentWorkflowId(long projectId, int projectVersion) {
        return projectWorkflowService.getProjectWorkflows(projectId, projectVersion)
            .stream()
            .filter(projectWorkflow -> projectWorkflow.getType() == ProjectWorkflowType.AI_AGENT)
            .map(ProjectWorkflow::getWorkflowId)
            .findFirst()
            .orElseThrow();
    }

    private void publishAgentWithList(long projectId, int projectVersion) {
        updateAgentWorkflow(
            projectId, projectVersion, "{\"respondents\": [{\"place\": \"BYTECHEF\", \"id\": \"ana@example.com\"}]}");

        projectFacade.publishProject(projectId, "With a list", false);
    }

    private void updateAgentWorkflow(long projectId, int projectVersion, String parameters) {
        updateWorkflowDefinition(getAgentWorkflowId(projectId, projectVersion), agentDefinition(parameters));
    }

    private static String agentDefinition(String parameters) {
        return """
            {
                "label": "Support agent",
                "triggers": [
                    {"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}
                ],
                "tasks": [
                    {
                        "name": "aiAgent_1", "type": "aiAgent/v1/chat", "parameters": {},
                        "clusterElements": {
                            "tools": [
                                {"name": "approval_1", "type": "approval/v1/requestApproval", "parameters": PARAMETERS}
                            ]
                        }
                    }
                ]
            }""".replace("PARAMETERS", parameters);
    }

    private void updateWorkflowDefinition(String workflowId, String definition) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        workflowService.update(workflowId, definition, workflow.getVersion());
    }

    private DeployedProject deployInDevelopment(ProjectDTO projectDTO) {
        return projectDeploymentFacade.deployProject(projectDTO.id(), 1, Environment.DEVELOPMENT, null, null);
    }

    private static String agentCallTasks(String agentUuid) {
        return "[{\"name\": \"callAiAgent_1\", \"type\": \"callAiAgent/v1\", \"parameters\": {\"agentUuid\": \"" +
            agentUuid + "\", \"message\": \"Hi\"}}]";
    }

    private String addDraftWorkflow(long projectId, String label) {
        ProjectWorkflowDTO projectWorkflowDTO = projectDeploymentFacadeHelper.addTestWorkflow(
            projectFacade.getProject(projectId), SCHEDULE_WORKFLOW_DEFINITION.replace("Schedule Workflow", label));

        return projectWorkflowDTO.getId();
    }

    private static String getAddedWorkflowId(List<AddedWorkflow> addedWorkflows, String label) {
        return addedWorkflows.stream()
            .filter(addedWorkflow -> label.equals(addedWorkflow.workflow()))
            .map(AddedWorkflow::workflowId)
            .findFirst()
            .orElseThrow();
    }

    @Test
    public void testEnableProjectDeploymentWorkflowCountsOnlyRequiredConnections() {
        long projectDeploymentId = createTwoConnectionsProjectDeployment(
            List.of(
                new ProjectDeploymentWorkflowConnection(1211L, "connection", "trigger_1"),
                new ProjectDeploymentWorkflowConnection(1212L, "httpClient_1", "trigger_1")));

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, getDeployedWorkflowId(projectDeploymentId), true);

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        assertThat(projectDeployment.projectDeploymentWorkflows())
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.enabled()).isTrue());
    }

    @Test
    public void testEnableProjectDeploymentWorkflowNamesTheMissingConnectionWhenOnlyAnOptionalOneIsSet() {
        long projectDeploymentId = createTwoConnectionsProjectDeployment(
            List.of(new ProjectDeploymentWorkflowConnection(1212L, "httpClient_1", "trigger_1")));

        String workflowId = getDeployedWorkflowId(projectDeploymentId);

        assertThatThrownBy(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("missing: trigger_1/connection (schedule)");
    }

    private long createTwoConnectionsProjectDeployment(List<ProjectDeploymentWorkflowConnection> connections) {
        ComponentConnection requiredComponentConnection = new ComponentConnection(
            "schedule", 1, "trigger_1", "connection", true);
        ComponentConnection optionalComponentConnection = new ComponentConnection(
            "httpClient", 1, "trigger_1", "httpClient_1", false);

        stubConnection(1211L, "schedule", Environment.DEVELOPMENT, workspace.getId());
        stubConnection(1212L, "httpClient", Environment.DEVELOPMENT, workspace.getId());

        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(requiredComponentConnection, optionalComponentConnection));
        when(componentConnectionFacade.getComponentConnection(anyString(), eq("trigger_1"), eq("connection")))
            .thenReturn(requiredComponentConnection);
        when(componentConnectionFacade.getComponentConnection(anyString(), eq("trigger_1"), eq("httpClient_1")))
            .thenReturn(optionalComponentConnection);

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO, SCHEDULE_WORKFLOW_DEFINITION);

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        ProjectWorkflow projectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        return projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectDTO.id())
                .name("Two connections")
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .projectDeploymentWorkflows(
                    List.of(
                        new ProjectDeploymentWorkflowDTO(
                            connections, null, null, Map.of(), false, null, null, null, null, null, null, null, null, 0,
                            projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString())))
                .build());
    }

    private String getDeployedWorkflowId(long projectDeploymentId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        return projectDeploymentWorkflow.getWorkflowId();
    }

    private void assertMissingScheduleConnection(
        ProjectWorkflow projectWorkflow, Environment environment, String reason) {

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectWorkflow.getProjectId(), 1, environment, null, null);

        assertThat(deployedProject.workflows()).containsExactly(
            DeployedWorkflow.of("Schedule Workflow", List.of("schedule connection of trigger_1 " + reason)));

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
            deployedProject.projectDeploymentId());

        assertThat(projectDeployment.projectDeploymentWorkflows())
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.enabled()).isFalse();
                assertThat(projectDeploymentWorkflow.connections()).isEmpty();
            });
    }

    private void stubOptionalScheduleConnection() {
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(new ComponentConnection("schedule", 1, "trigger_1", "connection", false)));
    }

    private UUID getUuid(long projectDeploymentId) {
        ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();

        return projectDeployment.getUuid();
    }

    private ProjectWorkflow publishScheduleProjectWorkflow(long connectionId, Environment connectionEnvironment) {
        return publishScheduleProjectWorkflow(
            connectionId, connectionEnvironment, workspace.getId(), Set.of(Environment.values()));
    }

    private ProjectWorkflow publishScheduleProjectWorkflow(
        long connectionId, Environment connectionEnvironment, long connectionWorkspaceId,
        Set<Environment> selectedEnvironments) {

        stubScheduleConnection(connectionId, connectionEnvironment, connectionWorkspaceId);

        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(new ComponentConnection("schedule", 1, "trigger_1", "connection", true)));

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO, SCHEDULE_WORKFLOW_DEFINITION);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        for (Environment environment : selectedEnvironments) {
            workflowTestConfigurationService.saveWorkflowTestConfigurationConnection(
                draftProjectWorkflow.getWorkflowId(), "trigger_1", "connection", connectionId, true,
                environment.ordinal());
        }

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();
    }

    @Test
    public void testUpdateProjectDeploymentRejectsTheDraftProjectVersion() {
        stubScheduleConnection(1117L, Environment.DEVELOPMENT, workspace.getId());

        long projectDeploymentId = createCronInputProjectDeployment("0/5 15 * * ?", scheduleConnections(1117L));

        ProjectDeploymentDTO existingProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        ProjectDeploymentDTO updateDTO = toToolProjectDeploymentDTO(
            existingProjectDeployment, existingProjectDeployment.name(), 2,
            existingProjectDeployment.projectDeploymentWorkflows());

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(updateDTO))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("cannot be in DRAFT");

        assertThat(projectDeploymentFacade.getProjectDeployment(projectDeploymentId)
            .projectVersion()).isEqualTo(1);
    }

    @Test
    public void testRollbackToolPayloadKeepsTheDeploymentWorkflowsOnTheTargetVersion() {
        stubScheduleConnection(1118L, Environment.DEVELOPMENT, workspace.getId());

        ProjectWorkflow v1ProjectWorkflow = publishCronInputProjectWorkflow(workspace.getId());
        long projectId = v1ProjectWorkflow.getProjectId();

        projectFacade.publishProject(projectId, "Published v2 for test", false);

        ProjectWorkflow v2ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectId, 2)
            .getFirst();

        long projectDeploymentId = createCronInputProjectDeployment(
            projectId, 2, v2ProjectWorkflow, "0/5 15 * * ?", scheduleConnections(1118L));

        ProjectDeploymentDTO existingProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        projectDeploymentFacade.updateProjectDeployment(
            toToolProjectDeploymentDTO(
                existingProjectDeployment, existingProjectDeployment.name(), 1,
                toTargetVersionWorkflows(projectId, 1, existingProjectDeployment.projectDeploymentWorkflows())));

        assertThat(projectDeploymentFacade.getProjectDeployment(projectDeploymentId)
            .projectVersion()).isEqualTo(1);
        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.getWorkflowId()).isEqualTo(v1ProjectWorkflow.getWorkflowId());
                assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
                assertThat(projectDeploymentWorkflow.getConnections())
                    .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                    .containsExactly(1118L);
                assertThat(projectDeploymentWorkflow.getInputs())
                    .isEqualTo(Map.of("cronExpression", "0/5 15 * * ?"));
            });
    }

    @Test
    public void testUpdateToolPayloadKeepsTheDeploymentWorkflows() {
        stubScheduleConnection(1119L, Environment.DEVELOPMENT, workspace.getId());

        ProjectWorkflow v1ProjectWorkflow = publishCronInputProjectWorkflow(workspace.getId());
        long projectId = v1ProjectWorkflow.getProjectId();

        projectFacade.publishProject(projectId, "Published v2 for test", false);

        ProjectWorkflow v2ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectId, 2)
            .getFirst();

        long projectDeploymentId = createCronInputProjectDeployment(
            projectId, 2, v2ProjectWorkflow, "0/5 15 * * ?", scheduleConnections(1119L));

        ProjectDeploymentDTO existingProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        projectDeploymentFacade.updateProjectDeployment(
            toToolProjectDeploymentDTO(
                existingProjectDeployment, "Renamed Deployment", 2,
                existingProjectDeployment.projectDeploymentWorkflows()));

        ProjectDeploymentDTO updatedProjectDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        assertThat(updatedProjectDeployment.name()).isEqualTo("Renamed Deployment");
        assertThat(updatedProjectDeployment.projectVersion()).isEqualTo(2);
        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .singleElement()
            .satisfies(projectDeploymentWorkflow -> {
                assertThat(projectDeploymentWorkflow.getWorkflowId()).isEqualTo(v2ProjectWorkflow.getWorkflowId());
                assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
                assertThat(projectDeploymentWorkflow.getConnections())
                    .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
                    .containsExactly(1119L);
            });
    }

    private static ProjectDeploymentDTO toToolProjectDeploymentDTO(
        ProjectDeploymentDTO existing, String name, int projectVersion,
        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows) {

        return ProjectDeploymentDTO.builder()
            .createdBy(existing.createdBy())
            .createdDate(existing.createdDate())
            .description(existing.description())
            .enabled(existing.enabled())
            .environment(existing.environment())
            .id(existing.id())
            .name(name)
            .lastModifiedBy(existing.lastModifiedBy())
            .lastModifiedDate(existing.lastModifiedDate())
            .project(existing.project())
            .projectId(existing.projectId())
            .projectVersion(projectVersion)
            .projectDeploymentWorkflows(projectDeploymentWorkflows)
            .tags(existing.tags())
            .version(existing.version())
            .build();
    }

    private List<ProjectDeploymentWorkflowDTO> toTargetVersionWorkflows(
        long projectId, int projectVersion, List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflows) {

        List<ProjectWorkflow> targetProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectId, projectVersion);

        List<ProjectDeploymentWorkflowDTO> targetVersionWorkflows = new ArrayList<>();

        for (ProjectDeploymentWorkflowDTO projectDeploymentWorkflow : projectDeploymentWorkflows) {
            for (ProjectWorkflow projectWorkflow : targetProjectWorkflows) {
                if (Objects.equals(projectWorkflow.getUuidAsString(), projectDeploymentWorkflow.workflowUuid())) {
                    targetVersionWorkflows.add(
                        new ProjectDeploymentWorkflowDTO(
                            projectDeploymentWorkflow.connections(), null, null, projectDeploymentWorkflow.inputs(),
                            projectDeploymentWorkflow.enabled(), projectDeploymentWorkflow.id(), null, null, null,
                            null, null, projectDeploymentWorkflow.projectDeploymentId(), null,
                            projectDeploymentWorkflow.version(), projectWorkflow.getWorkflowId(),
                            projectDeploymentWorkflow.workflowUuid()));
                }
            }
        }

        return targetVersionWorkflows;
    }

    private static void authenticateWithAuthority(String authority) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    "user@localhost.com", null, List.of(new SimpleGrantedAuthority(authority))));
    }

    private long foreignWorkspaceId() {
        Workspace foreignWorkspace = workspaceRepository.save(new Workspace("foreign"));

        return foreignWorkspace.getId();
    }

    private List<Long> getStoredConnectionIds(long projectDeploymentId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        return projectDeploymentWorkflow.getConnections()
            .stream()
            .map(ProjectDeploymentWorkflowConnection::getConnectionId)
            .toList();
    }

    private static List<ProjectDeploymentWorkflowConnection> scheduleConnections(long connectionId) {
        return List.of(new ProjectDeploymentWorkflowConnection(connectionId, "connection", "trigger_1"));
    }

    private void stubScheduleConnection(long connectionId, Environment environment, long workspaceId) {
        ComponentConnection componentConnection = new ComponentConnection(
            "schedule", 1, "trigger_1", "connection", false);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(componentConnection));
        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenReturn(componentConnection);

        stubConnection(connectionId, "schedule", environment, workspaceId);
    }

    private void stubConnection(long connectionId, String componentName, Environment environment, long workspaceId) {
        Connection connection = new Connection();

        connection.setComponentName(componentName);
        connection.setEnvironmentId(environment.ordinal());
        connection.setId(connectionId);
        connection.setType(PlatformType.AUTOMATION);
        connection.setVisibility(ResourceVisibility.WORKSPACE);

        when(connectionService.fetchConnection(connectionId)).thenReturn(Optional.of(connection));
        when(connectionService.getConnection(connectionId)).thenReturn(connection);

        workspaceConnectionService.create(connectionId, workspaceId);
    }

    private void updateProjectDeploymentVersion(
        ProjectDeploymentDTO projectDeploymentDTO, ProjectDTO projectDTO, int projectVersion,
        ProjectWorkflow projectWorkflow) {

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentDTO.id())
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(projectVersion)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);
    }

    private void updateProjectDeploymentWorkflowConnection(long projectDeploymentId, long connectionId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        projectDeploymentWorkflow.setConnections(scheduleConnections(connectionId));

        projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);
    }

    @Test
    public void testSaveProjectDeploymentWorkflowCreatesTheMissingRowAndLeavesTheOtherWorkflowsAlone() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Contacts", "[]");
        ProjectWorkflow otherProjectWorkflow = addCronWorkflow(projectDTO, "Orders", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);
        String otherWorkflowId = getPublishedWorkflowId(projectDTO, otherProjectWorkflow);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(projectDeploymentId, otherWorkflowId, List.of(), true));
        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(projectDeploymentId, workflowId, List.of(), true));

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .hasSize(2)
            .allMatch(ProjectDeploymentWorkflow::isEnabled);

        verify(triggerLifecycleFacade).executeTriggerEnable(
            eq(workflowId), any(), any(), any(), any(), any(), anyLong());
        verify(triggerLifecycleFacade).executeTriggerEnable(
            eq(otherWorkflowId), any(), any(), any(), any(), any(), anyLong());
        verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
    }

    @Test
    public void testSaveProjectDeploymentWorkflowStopsTheRunningJobsWhenItSwitchesTheWorkflowOff() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Contacts", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(projectDeploymentId, workflowId, List.of(), true));

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(projectDeploymentId)),
                eq(PlatformType.AUTOMATION), argThat(workflowIds -> workflowIds.contains(workflowId)), eq(false),
                eq(0)))
                    .thenReturn(new PageImpl<>(List.of(101L), PageRequest.of(0, 20), 1));

        ProjectDeploymentWorkflow projectDeploymentWorkflow = getProjectDeploymentWorkflow(
            projectDeploymentId, workflowId);

        projectDeploymentWorkflow.setEnabled(false);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(projectDeploymentWorkflow);

        assertThat(getProjectDeploymentWorkflow(projectDeploymentId, workflowId).isEnabled()).isFalse();

        verify(triggerLifecycleFacade).executeTriggerDisable(eq(workflowId), any(), any(), any(), any());
        verify(jobFacade).stopJob(101L);
    }

    @Test
    public void testSaveProjectDeploymentWorkflowRefusesAConnectionOfAnotherEnvironmentWhileTheWorkflowIsOff() {
        authenticateWithAuthority(AuthorityConstants.ADMIN);

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Contacts", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        stubScheduleConnection(Environment.PRODUCTION);

        assertThatThrownBy(
            () -> projectDeploymentFacade.saveProjectDeploymentWorkflow(
                toProjectDeploymentWorkflow(projectDeploymentId, workflowId, scheduleConnections(1201L), false)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("environment");

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)).isEmpty();
    }

    @Test
    public void testSaveProjectDeploymentWorkflowDropsTheConnectionsOfRemovedSteps() {
        authenticateWithAuthority(AuthorityConstants.ADMIN);

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Contacts", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        stubScheduleConnection(Environment.DEVELOPMENT);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(
                projectDeploymentId, workflowId,
                List.of(
                    new ProjectDeploymentWorkflowConnection(1202L, "connection", "trigger_1"),
                    new ProjectDeploymentWorkflowConnection(1203L, "slack", "removed_1")),
                true));

        ProjectDeploymentWorkflow projectDeploymentWorkflow = getProjectDeploymentWorkflow(
            projectDeploymentId, workflowId);

        assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
        assertThat(projectDeploymentWorkflow.getConnections())
            .extracting(ProjectDeploymentWorkflowConnection::getConnectionId)
            .containsExactly(1202L);
    }

    @Test
    public void testSaveProjectDeploymentWorkflowRefusesAWorkflowOfAnotherVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(projectDTO, "Contacts", "[]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String draftWorkflowId = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 2)
            .stream()
            .filter(curProjectWorkflow -> Objects.equals(curProjectWorkflow.getUuid(), projectWorkflow.getUuid()))
            .map(ProjectWorkflow::getWorkflowId)
            .findFirst()
            .orElseThrow();

        assertThatThrownBy(
            () -> projectDeploymentFacade.saveProjectDeploymentWorkflow(
                toProjectDeploymentWorkflow(projectDeploymentId, draftWorkflowId, List.of(), true)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(draftWorkflowId);
    }

    @Test
    public void testSaveProjectDeploymentWorkflowAddsTheWorkflowsTheEnabledWorkflowCalls() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow calledProjectWorkflow = addCronWorkflow(projectDTO, "Called", "[]");
        ProjectWorkflow projectWorkflow = addCronWorkflow(
            projectDTO, "Caller", subflowTasks(calledProjectWorkflow.getUuidAsString()));

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String calledWorkflowId = getPublishedWorkflowId(projectDTO, calledProjectWorkflow);
        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(projectDeploymentId, workflowId, List.of(), true));

        assertThat(getProjectDeploymentWorkflow(projectDeploymentId, workflowId).isEnabled()).isTrue();
        assertThat(getProjectDeploymentWorkflow(projectDeploymentId, calledWorkflowId).isEnabled()).isFalse();

        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            eq(calledWorkflowId), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    public void testSaveProjectDeploymentWorkflowRefusesWhileACalledWorkflowMissesAConnection() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow calledProjectWorkflow = addCronWorkflow(
            projectDTO, "Called", "[{\"name\": \"oracle_1\", \"type\": \"oracle/v1/query\", \"parameters\": {}}]");
        ProjectWorkflow projectWorkflow = addCronWorkflow(
            projectDTO, "Caller", subflowTasks(calledProjectWorkflow.getUuidAsString()));

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String calledWorkflowId = getPublishedWorkflowId(projectDTO, calledProjectWorkflow);
        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        stubOracleConnections(true);

        assertThatThrownBy(
            () -> projectDeploymentFacade.saveProjectDeploymentWorkflow(
                toProjectDeploymentWorkflow(projectDeploymentId, workflowId, List.of(), true)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining(calledWorkflowId)
                    .hasMessageContaining("oracle_1");

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)).isEmpty();
    }

    @Test
    public void testEnableProjectDeploymentWorkflowIgnoresAnOptionalConnectionOfAStepWithARequiredOne() {
        authenticateWithAuthority(AuthorityConstants.ADMIN);

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflow projectWorkflow = addCronWorkflow(
            projectDTO, "Agent", "[{\"name\": \"oracle_1\", \"type\": \"oracle/v1/query\", \"parameters\": {}}]");

        long projectDeploymentId = createEnabledProjectDeployment(projectDTO);

        String workflowId = getPublishedWorkflowId(projectDTO, projectWorkflow);

        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(
                List.of(
                    new ComponentConnection("oracle", 1, "oracle_1", "required", true),
                    new ComponentConnection("oracle", 1, "oracle_1", "optional", false)));
        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenReturn(new ComponentConnection("oracle", 1, "oracle_1", "required", true));

        Connection connection = new Connection();

        connection.setComponentName("oracle");
        connection.setEnvironmentId(Environment.DEVELOPMENT.ordinal());

        when(connectionService.getConnection(anyLong())).thenReturn(connection);

        projectDeploymentFacade.saveProjectDeploymentWorkflow(
            toProjectDeploymentWorkflow(
                projectDeploymentId, workflowId,
                List.of(
                    new ProjectDeploymentWorkflowConnection(1204L, "required", "oracle_1"),
                    new ProjectDeploymentWorkflowConnection(1205L, "optional", "oracle_1")),
                false));

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);

        assertThat(getProjectDeploymentWorkflow(projectDeploymentId, workflowId).isEnabled()).isTrue();
    }

    private ProjectWorkflow addCronWorkflow(ProjectDTO projectDTO, String label, String tasks) {
        String definition = """
            {
                "label": "$label",
                "triggers": [
                    {
                        "name": "trigger_1",
                        "type": "schedule/v1/cron",
                        "parameters": {"expression": "0 9 * * *", "timezone": "UTC"}
                    }
                ],
                "tasks": $tasks
            }""";

        return projectWorkflowFacade.addWorkflow(
            projectDTO.id(), definition.replace("$label", label)
                .replace("$tasks", tasks));
    }

    private long createEnabledProjectDeployment(ProjectDTO projectDTO) {
        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectDTO.id())
                .name("Saved row by row")
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .build());

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        return projectDeploymentId;
    }

    private ProjectDeploymentWorkflow getProjectDeploymentWorkflow(long projectDeploymentId, String workflowId) {
        return projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentId, workflowId);
    }

    private String getPublishedWorkflowId(ProjectDTO projectDTO, ProjectWorkflow projectWorkflow) {
        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .stream()
            .filter(curProjectWorkflow -> Objects.equals(curProjectWorkflow.getUuid(), projectWorkflow.getUuid()))
            .map(ProjectWorkflow::getWorkflowId)
            .findFirst()
            .orElseThrow();
    }

    private void stubOracleConnections(boolean required) {
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenAnswer(invocation -> {
                WorkflowTask workflowTask = invocation.getArgument(0);

                return Objects.equals(workflowTask.getName(), "oracle_1")
                    ? List.of(new ComponentConnection("oracle", 1, "oracle_1", "oracle", required))
                    : List.of();
            });
    }

    private static String subflowTasks(String workflowUuid) {
        return "[{\"name\": \"subflow_1\", \"type\": \"subflow/v1\", \"parameters\": {\"workflowUuid\": \"" +
            workflowUuid + "\"}}]";
    }

    private static ProjectDeploymentWorkflow toProjectDeploymentWorkflow(
        long projectDeploymentId, String workflowId, List<ProjectDeploymentWorkflowConnection> connections,
        boolean enabled) {

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(connections);
        projectDeploymentWorkflow.setEnabled(enabled);
        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    @Test
    public void testUpdateProjectDeploymentTags() {
        // TODO
    }

    @Test
    public void testWorkflowLastExecutionDateFiltersJobsByDeploymentId() {
        // Given - Create a project with a workflow and deploy it
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        // And mock job execution - simulate a job that ran in this deployment
        long jobIdForThisDeployment = 12345L;
        Instant executionTime = Instant.parse("2024-06-15T10:30:00Z");

        Job mockJob = new Job();

        mockJob.setEndDate(executionTime);

        when(principalJobService.fetchLastWorkflowJobId(eq(deploymentId), anyList(), eq(PlatformType.AUTOMATION)))
            .thenReturn(Optional.of(jobIdForThisDeployment));
        when(jobService.getJob(jobIdForThisDeployment))
            .thenReturn(mockJob);

        // When - Get the project deployment (which fetches workflow execution dates)
        ProjectDeploymentDTO result = projectDeploymentFacade.getProjectDeployment(deploymentId);

        // Then - Verify that fetchLastWorkflowJobId was called with THIS deployment's ID
        // This ensures execution dates are filtered by deployment, not fetched globally
        verify(principalJobService, atLeastOnce()).fetchLastWorkflowJobId(
            eq(deploymentId), anyList(), eq(PlatformType.AUTOMATION));

        // And the workflow should have the execution date from the mocked job
        assertThat(result.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> assertThat(workflow.lastExecutionDate()).isEqualTo(executionTime));
    }

    @Test
    public void testLastExecutionStartDateOfRunningJob() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();
        long runningJobId = 777L;
        Instant startTime = Instant.parse("2026-11-25T10:50:00Z");

        Job runningJob = new Job();

        runningJob.setStartDate(startTime);
        runningJob.setStatus(Job.Status.STARTED);

        when(principalJobService.fetchLastJobId(deploymentId, PlatformType.AUTOMATION))
            .thenReturn(Optional.of(runningJobId));
        when(principalJobService.fetchLastWorkflowJobId(eq(deploymentId), anyList(), eq(PlatformType.AUTOMATION)))
            .thenReturn(Optional.of(runningJobId));
        when(jobService.getJob(runningJobId))
            .thenReturn(runningJob);

        ProjectDeploymentDTO result = projectDeploymentFacade.getProjectDeployment(deploymentId);

        assertRunningExecution(result, startTime);

        verify(jobService, times(2)).getJob(runningJobId);

        authenticateAdmin();

        List<ProjectDeploymentDTO> workspaceProjectDeployments = projectDeploymentFacade.getWorkspaceProjectDeployments(
            workspace.getId(), null, projectDTO.id(), null, true);

        assertThat(workspaceProjectDeployments).hasSize(1);

        assertRunningExecution(workspaceProjectDeployments.getFirst(), startTime);

        verify(jobService, times(4)).getJob(runningJobId);
    }

    @Test
    public void testLastExecutionDatesOfFinishedJob() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();
        long finishedJobId = 778L;
        Instant startTime = Instant.parse("2026-11-25T10:50:00Z");
        Instant endTime = Instant.parse("2026-11-25T10:55:00Z");

        Job finishedJob = new Job();

        finishedJob.setEndDate(endTime);
        finishedJob.setStartDate(startTime);
        finishedJob.setStatus(Job.Status.COMPLETED);

        when(principalJobService.fetchLastJobId(deploymentId, PlatformType.AUTOMATION))
            .thenReturn(Optional.of(finishedJobId));
        when(principalJobService.fetchLastWorkflowJobId(eq(deploymentId), anyList(), eq(PlatformType.AUTOMATION)))
            .thenReturn(Optional.of(finishedJobId));
        when(jobService.getJob(finishedJobId))
            .thenReturn(finishedJob);

        authenticateAdmin();

        List<ProjectDeploymentDTO> workspaceProjectDeployments = projectDeploymentFacade.getWorkspaceProjectDeployments(
            workspace.getId(), null, projectDTO.id(), null, true);

        assertThat(workspaceProjectDeployments)
            .singleElement()
            .satisfies(projectDeployment -> {
                assertThat(projectDeployment.lastExecutionDate()).isEqualTo(endTime);
                assertThat(projectDeployment.lastExecutionStartDate()).isEqualTo(startTime);
                assertThat(projectDeployment.projectDeploymentWorkflows())
                    .singleElement()
                    .satisfies(workflow -> {
                        assertThat(workflow.lastExecutionDate()).isEqualTo(endTime);
                        assertThat(workflow.lastExecutionStartDate()).isEqualTo(startTime);
                        assertThat(workflow.lastExecutionStatus()).isEqualTo(Job.Status.COMPLETED);
                    });
            });
    }

    private static void assertRunningExecution(ProjectDeploymentDTO projectDeploymentDTO, Instant startTime) {
        assertThat(projectDeploymentDTO.lastExecutionDate()).isNull();
        assertThat(projectDeploymentDTO.lastExecutionStartDate()).isEqualTo(startTime);
        assertThat(projectDeploymentDTO.projectDeploymentWorkflows())
            .singleElement()
            .satisfies(workflow -> {
                assertThat(workflow.lastExecutionDate()).isNull();
                assertThat(workflow.lastExecutionStartDate()).isEqualTo(startTime);
                assertThat(workflow.lastExecutionStatus()).isEqualTo(Job.Status.STARTED);
            });
    }

    @Test
    public void testWorkflowLastExecutionDateIsolatedBetweenDeployments() {
        // Given - Create a project with a workflow
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        // And create TWO deployments (simulating different environments)
        ProjectDeploymentDTO deployment1 = projectDeploymentFacadeHelper.createProjectDeployment(
            workspace.getId(), projectDTO);

        ProjectDeploymentDTO deployment2 = projectDeploymentFacadeHelper.createProjectDeploymentForEnvironment(
            workspace.getId(), projectDTO, Environment.STAGING);

        long deployment1Id = deployment1.id();
        long deployment2Id = deployment2.id();

        // And mock different job executions for each deployment
        long jobIdForDeployment1 = 1001L;
        long jobIdForDeployment2 = 2002L;
        Instant executionTime1 = Instant.parse("2024-06-01T10:00:00Z");
        Instant executionTime2 = Instant.parse("2024-06-15T15:00:00Z");

        Job mockJob1 = new Job();

        mockJob1.setEndDate(executionTime1);

        Job mockJob2 = new Job();

        mockJob2.setEndDate(executionTime2);

        // Reset mocks to clear default stub
        reset(principalJobService);

        when(principalJobService.fetchLastWorkflowJobId(eq(deployment1Id), anyList(), eq(PlatformType.AUTOMATION)))
            .thenReturn(Optional.of(jobIdForDeployment1));
        when(principalJobService.fetchLastWorkflowJobId(eq(deployment2Id), anyList(), eq(PlatformType.AUTOMATION)))
            .thenReturn(Optional.of(jobIdForDeployment2));

        when(jobService.getJob(jobIdForDeployment1))
            .thenReturn(mockJob1);
        when(jobService.getJob(jobIdForDeployment2))
            .thenReturn(mockJob2);

        // Re-stub getJobIds for other tests
        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        // When - Get each deployment
        ProjectDeploymentDTO result1 = projectDeploymentFacade.getProjectDeployment(deployment1Id);
        ProjectDeploymentDTO result2 = projectDeploymentFacade.getProjectDeployment(deployment2Id);

        // Then - Each deployment should have its OWN execution date, not mixed up
        assertThat(result1.projectDeploymentWorkflows())
            .first()
            .satisfies(workflow -> assertThat(workflow.lastExecutionDate()).isEqualTo(executionTime1));

        assertThat(result2.projectDeploymentWorkflows())
            .first()
            .satisfies(workflow -> assertThat(workflow.lastExecutionDate()).isEqualTo(executionTime2));

        // Verify the correct deployment IDs were used in the queries
        verify(principalJobService, atLeastOnce()).fetchLastWorkflowJobId(
            eq(deployment1Id), anyList(), eq(PlatformType.AUTOMATION));
        verify(principalJobService, atLeastOnce()).fetchLastWorkflowJobId(
            eq(deployment2Id), anyList(), eq(PlatformType.AUTOMATION));
    }

    @Test
    public void testUpdateProjectVersionWithWorkflowDisabledShouldDisableTriggers() {
        // Given - Create a project with a trigger-enabled workflow and publish v1
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), v1WorkflowId, true);

        // And publish v2
        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        // And get the v2 workflow ID and the workflow UUID
        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        String v2WorkflowId = v2ProjectWorkflow.getWorkflowId();
        String workflowUuid = v2ProjectWorkflow.getUuidAsString();

        // When - Reset mock to clear calls from the enable step, then update to v2 with workflow disabled
        reset(triggerLifecycleFacade);

        ProjectDeploymentWorkflowDTO disabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), false, null, null, null, null, null, null, null, null, 0, v2WorkflowId,
            workflowUuid);

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentDTO.id())
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(disabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);

        // Then - Verify the deployment workflow is now disabled
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> assertThat(workflow.enabled()).isFalse());

        // And verify that trigger disable was called for the previously-enabled workflow
        verify(triggerLifecycleFacade, atLeastOnce()).executeTriggerDisable(any(), any(), any(), any(), any());
    }

    @Test
    public void testUpdateProjectVersionWithWorkflowStillEnabledShouldReenableTriggers() {
        // Given - Create a project with a trigger-enabled workflow and publish v1
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentDTO.id(), true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentDTO.id(), v1WorkflowId, true);

        // And publish v2
        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        // And get the v2 workflow ID and the workflow UUID
        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        String v2WorkflowId = v2ProjectWorkflow.getWorkflowId();
        String workflowUuid = v2ProjectWorkflow.getUuidAsString();

        // When - Reset mock to clear calls from the enable step, then update to v2 with workflow still enabled
        reset(triggerLifecycleFacade);

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0, v2WorkflowId,
            workflowUuid);

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentDTO.id())
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);

        // Then - Verify the workflow is still enabled with the new v2 workflow ID
        ProjectDeploymentDTO updatedDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        assertThat(updatedDeployment.projectDeploymentWorkflows())
            .hasSize(1)
            .first()
            .satisfies(workflow -> {
                assertThat(workflow.enabled()).isTrue();
                assertThat(workflow.workflowId()).isEqualTo(v2WorkflowId);
            });

        // And verify that old triggers were disabled and new triggers were enabled
        verify(triggerLifecycleFacade, atLeastOnce()).executeTriggerDisable(any(), any(), any(), any(), any());
        verify(triggerLifecycleFacade, atLeastOnce()).executeTriggerEnable(
            any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    public void testUpdateProjectVersionWithWorkflowStillEnabledKeepsRunningJobs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        List<Long> runningJobIds = List.of(101L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                eq(List.of(v1WorkflowId)), eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            v2ProjectWorkflow.getWorkflowId(), v2ProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(deploymentId);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(deploymentId)
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);

        verify(jobFacade, never()).stopJob(anyLong());

        ProjectDeploymentWorkflow runningJobProjectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(deploymentId, v1WorkflowId);

        assertThat(runningJobProjectDeploymentWorkflow.getWorkflowId()).isEqualTo(v2ProjectWorkflow.getWorkflowId());
    }

    @Test
    public void testUpdateProjectVersionStopsRunningJobsWhenTheNewVersionRemovesAConnectedStep() {
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenAnswer(invocation -> {
                WorkflowTrigger workflowTrigger = invocation.getArgument(0);

                return List.of(
                    new ComponentConnection("schedule", 1, workflowTrigger.getName(), "connection", false));
            });

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2)
            .getFirst();

        Workflow draftWorkflow = workflowRepository.findById(draftProjectWorkflow.getWorkflowId())
            .orElseThrow();

        projectWorkflowFacade.updateWorkflow(
            draftWorkflow.getId(),
            "{\"label\": \"Test Workflow\", \"description\": \"Test Description\", " +
                "\"triggers\": [{\"label\": \"Schedule\", \"name\": \"trigger_2\", " +
                "\"type\": \"schedule/v1/schedule\"}], \"tasks\": []}",
            draftWorkflow.getVersion());

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        ProjectWorkflow v2ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2)
            .getFirst();

        List<Long> runningJobIds = List.of(101L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(workflowIds -> workflowIds.contains(v1WorkflowId)), eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        updateProjectDeploymentVersion(projectDeploymentDTO, projectDTO, 2, v2ProjectWorkflow);

        verify(jobFacade).stopJob(101L);
    }

    @Test
    public void testUpdateProjectVersionToAnEarlierVersionStopsRunningJobs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        ProjectWorkflow v1ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();
        ProjectWorkflow v2ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2)
            .getFirst();

        updateProjectDeploymentVersion(projectDeploymentDTO, projectDTO, 2, v2ProjectWorkflow);

        verify(jobFacade, never()).stopJob(anyLong());

        List<Long> runningJobIds = List.of(202L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(workflowIds -> workflowIds.contains(v2ProjectWorkflow.getWorkflowId())), eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        updateProjectDeploymentVersion(projectDeploymentDTO, projectDTO, 1, v1ProjectWorkflow);

        verify(jobFacade).stopJob(202L);
    }

    @Test
    public void testUpdateProjectVersionRestoresTheOldTriggersWhenTheNewOnesFail() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        String v2WorkflowId = v2ProjectWorkflow.getWorkflowId();

        reset(triggerLifecycleFacade);

        doThrow(new IllegalStateException("Trigger registration failed"))
            .when(triggerLifecycleFacade)
            .executeTriggerEnable(eq(v2WorkflowId), any(), any(), any(), any(), any(), anyLong());

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            v2WorkflowId, v2ProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(deploymentId);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(deploymentId)
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(updateDTO))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Trigger registration failed");

        InOrder inOrder = inOrder(triggerLifecycleFacade);

        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerDisable(eq(v1WorkflowId), any(), any(), any(), any());
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(eq(v2WorkflowId), any(), any(), any(), any(), any(), anyLong());
        inOrder.verify(triggerLifecycleFacade)
            .executeTriggerEnable(eq(v1WorkflowId), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    public void testDisablingWorkflowAfterAVersionChangeStopsJobsOfTheEarlierVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        String v2WorkflowId = v2ProjectWorkflow.getWorkflowId();

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            v2WorkflowId, v2ProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(deploymentId);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(deploymentId)
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);

        List<Long> runningJobIds = List.of(101L, 202L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(workflowIds -> workflowIds.containsAll(List.of(v1WorkflowId, v2WorkflowId))), eq(false),
                eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v2WorkflowId, false);

        verify(jobFacade).stopJob(101L);
        verify(jobFacade).stopJob(202L);
    }

    @Test
    public void testUpdateProjectVersionWithWorkflowDisabledStopsRunningJobs() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspace.getId(), projectDTO);

        long deploymentId = projectDeploymentDTO.id();

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        String v1WorkflowId = projectDeploymentDTO.projectDeploymentWorkflows()
            .getFirst()
            .workflowId();

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deploymentId, v1WorkflowId, true);

        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        List<ProjectWorkflow> v2ProjectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2);

        ProjectWorkflow v2ProjectWorkflow = v2ProjectWorkflows.getFirst();

        List<Long> runningJobIds = List.of(101L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(
                    workflowIds -> workflowIds.containsAll(List.of(v1WorkflowId, v2ProjectWorkflow.getWorkflowId()))),
                eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        ProjectDeploymentWorkflowDTO disabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), false, null, null, null, null, null, null, null, null, 0,
            v2ProjectWorkflow.getWorkflowId(), v2ProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(deploymentId);

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(deploymentId)
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(2)
            .projectDeploymentWorkflows(List.of(disabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);

        verify(jobFacade).stopJob(101L);
    }

    @Test
    public void testEnableSkipsDisabledTrigger() {
        long projectDeploymentId = createTwoTriggerProjectDeployment(true);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        verify(triggerLifecycleFacade).executeTriggerEnable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_2")), any(), any(),
            any(), any(), anyLong());
        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_1")), any(), any(),
            any(), any(), anyLong());
    }

    @Test
    public void testDisableSkipsDisabledTrigger() {
        long projectDeploymentId = createTwoTriggerProjectDeployment(true);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        reset(triggerLifecycleFacade);

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, false);

        verify(triggerLifecycleFacade).executeTriggerDisable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_2")), any(), any(),
            any());
        verify(triggerLifecycleFacade, never()).executeTriggerDisable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_1")), any(), any(),
            any());
    }

    @Test
    public void testUpdateDeploymentDisablesTriggerTurnedOffInNewVersion() {
        long projectDeploymentId = createTwoTriggerProjectDeployment(false);

        ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectWorkflow projectWorkflowV1 = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDeployment.getProjectId(), 1)
            .getFirst();

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDeployment.getProjectId(), 2)
            .getFirst();

        Workflow draftWorkflow = workflowRepository.findById(draftProjectWorkflow.getWorkflowId())
            .orElseThrow();

        projectWorkflowFacade.updateWorkflow(
            draftWorkflow.getId(), twoTriggerDefinition(true), draftWorkflow.getVersion());

        projectFacade.publishProject(projectDeployment.getProjectId(), "Published v2 for test", false);

        ProjectWorkflow projectWorkflowV2 = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDeployment.getProjectId(), 2)
            .getFirst();

        reset(triggerLifecycleFacade);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            projectWorkflowV2.getWorkflowId(), projectWorkflowV2.getUuidAsString());

        ProjectDeploymentDTO currentProjectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentId);

        projectDeploymentFacade.updateProjectDeployment(
            ProjectDeploymentDTO.builder()
                .id(projectDeploymentId)
                .projectId(projectDeployment.getProjectId())
                .name(currentProjectDeploymentDTO.name())
                .enabled(true)
                .environment(currentProjectDeploymentDTO.environment())
                .projectVersion(2)
                .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
                .version(currentProjectDeploymentDTO.version())
                .build());

        assertThat(projectWorkflowV1.getWorkflowId()).isNotEqualTo(projectWorkflowV2.getWorkflowId());

        verify(triggerLifecycleFacade, times(1)).executeTriggerDisable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_1")), any(), any(),
            any());
        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_1")), any(), any(),
            any(), any(), anyLong());
        verify(triggerLifecycleFacade, times(1)).executeTriggerEnable(
            any(), argThat(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_2")), any(), any(),
            any(), any(), anyLong());
    }

    @Test
    public void testEnableStillRequiresDisabledTriggerConnection() {
        ComponentConnection componentConnection = new ComponentConnection(
            "schedule", 1, "trigger_1", "connection", true);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenAnswer(invocation -> {
                WorkflowTrigger workflowTrigger = invocation.getArgument(0);

                return Objects.equals(workflowTrigger.getName(), "trigger_1")
                    ? List.of(componentConnection) : List.of();
            });

        long projectDeploymentId = createTwoTriggerProjectDeployment(true);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();

        assertThatThrownBy(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                projectDeploymentId, projectDeploymentWorkflow.getWorkflowId(), true))
                    .isInstanceOf(ConfigurationException.class);

        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    public void testGetStaticWebhookUrlSkipsDisabledTrigger() {
        mockStaticWebhookTriggerDefinition();

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "Two Webhook Workflow",
                    "triggers": [
                        {"label": "Webhook 1", "name": "trigger_1", "type": "webhook/v1/webhook", "disabled": true},
                        {"label": "Webhook 2", "name": "trigger_2", "type": "webhook/v1/webhook"}
                    ],
                    "tasks": []
                }""");

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO =
            projectDeploymentDTO.projectDeploymentWorkflows()
                .getFirst();

        String staticWebhookUrl = projectDeploymentWorkflowDTO.staticWebhookUrl();

        assertThat(staticWebhookUrl).isNotNull();
        assertThat(WorkflowExecutionId.parse(staticWebhookUrl.substring(staticWebhookUrl.lastIndexOf('/') + 1)))
            .matches(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_2"));
    }

    @Test
    public void testGetStaticWebhookUrlNullWhenOnlyWebhookDisabled() {
        mockStaticWebhookTriggerDefinition();

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "Webhook And Schedule Workflow",
                    "triggers": [
                        {"label": "Webhook", "name": "trigger_1", "type": "webhook/v1/webhook", "disabled": true},
                        {"label": "Schedule", "name": "trigger_2", "type": "schedule/v1/schedule"}
                    ],
                    "tasks": []
                }""");

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO =
            projectDeploymentDTO.projectDeploymentWorkflows()
                .getFirst();

        assertThat(projectDeploymentWorkflowDTO.staticWebhookUrl()).isNull();
    }

    @Test
    public void testGetStaticWebhookUrlNullWhenOnlyTriggerIsAnAppEvent() {
        mockStaticWebhookTriggerDefinition("appEvent", "newEvent");

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "App Event Workflow",
                    "triggers": [
                        {"label": "App Event", "name": "trigger_1", "type": "appEvent/v1/newEvent"}
                    ],
                    "tasks": []
                }""");

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO =
            projectDeploymentDTO.projectDeploymentWorkflows()
                .getFirst();

        assertThat(projectDeploymentWorkflowDTO.staticWebhookUrl()).isNull();
    }

    @Test
    public void testGetStaticWebhookUrlSkipsAppEventTrigger() {
        mockStaticWebhookTriggerDefinition();
        mockStaticWebhookTriggerDefinition("appEvent", "newEvent");

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "App Event And Webhook Workflow",
                    "triggers": [
                        {"label": "App Event", "name": "trigger_1", "type": "appEvent/v1/newEvent"},
                        {"label": "Webhook", "name": "trigger_2", "type": "webhook/v1/webhook"}
                    ],
                    "tasks": []
                }""");

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO =
            projectDeploymentDTO.projectDeploymentWorkflows()
                .getFirst();

        String staticWebhookUrl = projectDeploymentWorkflowDTO.staticWebhookUrl();

        assertThat(staticWebhookUrl).isNotNull();
        assertThat(WorkflowExecutionId.parse(staticWebhookUrl.substring(staticWebhookUrl.lastIndexOf('/') + 1)))
            .matches(workflowExecutionId -> hasTriggerName(workflowExecutionId, "trigger_2"));
    }

    @Test
    public void testGetWorkspaceChatWorkflowsUsesTheEnabledHostedChatTrigger() {
        mockChatTriggerDefinition();

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "Chat Workflow",
                    "triggers": [
                        {"name": "trigger_1", "type": "chat/v1/newChatRequest", "disabled": true},
                        {"name": "trigger_2", "type": "webhook/v1/autoRespondingWithHTTP200"},
                        {"name": "trigger_3", "type": "chat/v1/newChatRequest", "parameters": {"mode": 1}}
                    ],
                    "tasks": []
                }""");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();

        ProjectWorkflow projectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDeployment.getProjectId(), 1)
            .getFirst();

        List<ChatWorkflow> chatWorkflows = projectDeploymentFacade.getWorkspaceChatWorkflows(workspace.getId(), null);

        assertThat(chatWorkflows)
            .extracting(ChatWorkflow::workflowExecutionId)
            .containsExactly(
                WorkflowExecutionId.of(
                    PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(), "trigger_3")
                    .toString());
    }

    @Test
    public void testGetWorkspaceChatWorkflowsLeavesOutAWorkflowWithOnlyADisabledChatTrigger() {
        mockChatTriggerDefinition();

        long projectDeploymentId = createProjectDeploymentWithDefinition(
            """
                {
                    "label": "Chat Workflow",
                    "triggers": [
                        {"name": "trigger_1", "type": "chat/v1/newChatRequest", "disabled": true},
                        {"name": "trigger_2", "type": "webhook/v1/autoRespondingWithHTTP200"}
                    ],
                    "tasks": []
                }""");

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertThat(projectDeploymentFacade.getWorkspaceChatWorkflows(workspace.getId(), null)).isEmpty();
    }

    private static boolean hasTriggerName(WorkflowExecutionId workflowExecutionId, String triggerName) {
        return workflowExecutionId != null && Objects.equals(workflowExecutionId.getTriggerName(), triggerName);
    }

    private static String twoTriggerDefinition(boolean firstTriggerDisabled) {
        return """
            {
                "label": "Two Trigger Workflow",
                "triggers": [
                    {
                        "label": "Schedule",
                        "name": "trigger_1",
                        "type": "schedule/v1/schedule",
                        "disabled": DISABLED
                    },
                    {
                        "label": "Webhook",
                        "name": "trigger_2",
                        "type": "webhook/v1/webhook"
                    }
                ],
                "tasks": []
            }""".replace("DISABLED", String.valueOf(firstTriggerDisabled));
    }

    private long createTwoTriggerProjectDeployment(boolean firstTriggerDisabled) {
        return createProjectDeploymentWithDefinition(twoTriggerDefinition(firstTriggerDisabled));
    }

    private void mockChatTriggerDefinition() {
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinition.getName()).thenReturn("newChatRequest");
        when(triggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);

        doReturn(triggerDefinition).when(triggerDefinitionService)
            .getTriggerDefinition("chat", 1, "newChatRequest");
    }

    private void mockStaticWebhookTriggerDefinition() {
        mockStaticWebhookTriggerDefinition("webhook", "webhook");
    }

    private void mockStaticWebhookTriggerDefinition(String componentName, String triggerName) {
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(triggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);

        doReturn(triggerDefinition).when(triggerDefinitionService)
            .getTriggerDefinition(componentName, 1, triggerName);
    }

    private long createProjectDeploymentWithDefinition(String definition) {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO, definition);

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            publishedProjectWorkflow.getWorkflowId(), publishedProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .projectId(projectDTO.id())
            .name("Two Trigger Deployment")
            .environment(Environment.DEVELOPMENT)
            .projectVersion(1)
            .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
            .build();

        return projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);
    }

    private long createProjectDeploymentWithInputs(
        ProjectDTO projectDTO, ProjectWorkflow publishedProjectWorkflow, Map<String, ?> inputs) {

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, inputs, true, null, null, null, null, null, null, null, null, 0,
            publishedProjectWorkflow.getWorkflowId(), publishedProjectWorkflow.getUuidAsString());

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .projectId(projectDTO.id())
            .name("Inputs Deployment")
            .environment(Environment.DEVELOPMENT)
            .projectVersion(1)
            .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
            .build();

        return projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);
    }

    private ProjectWorkflow publishProjectWithInputsWorkflow(ProjectDTO projectDTO, String inputDefinition) {
        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            "{\"label\": \"Inputs Workflow\", \"inputs\": [" + inputDefinition + "], \"tasks\": []}");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();
    }

    private void stubScheduleConnection(Environment environment) {
        ComponentConnection componentConnection = new ComponentConnection(
            "schedule", 1, "trigger_1", "connection", false);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTrigger.class)))
            .thenReturn(List.of(componentConnection));
        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenReturn(componentConnection);

        Connection connection = new Connection();

        connection.setComponentName("schedule");
        connection.setEnvironmentId(environment.ordinal());

        when(connectionService.getConnection(anyLong())).thenReturn(connection);
    }

    private long createCronInputProjectDeployment(String cronExpression) {
        return createCronInputProjectDeployment(cronExpression, List.of());
    }

    private long createCronInputProjectDeployment(
        String cronExpression, List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectWorkflow publishedProjectWorkflow = publishCronInputProjectWorkflow(workspace.getId());

        return createCronInputProjectDeployment(
            publishedProjectWorkflow.getProjectId(), publishedProjectWorkflow, cronExpression, connections);
    }

    private long createCronInputProjectDeployment(
        long projectId, ProjectWorkflow projectWorkflow, String cronExpression,
        List<ProjectDeploymentWorkflowConnection> connections) {

        return createCronInputProjectDeployment(projectId, 1, projectWorkflow, cronExpression, connections);
    }

    private long createCronInputProjectDeployment(
        long projectId, int projectVersion, ProjectWorkflow projectWorkflow, String cronExpression,
        List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectDeploymentWorkflowDTO projectDeploymentWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            connections, null, null, Map.of("cronExpression", cronExpression), true, null, null, null, null, null, null,
            null, null, 0, projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString());

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .projectId(projectId)
            .name("Cron Input Deployment")
            .environment(Environment.DEVELOPMENT)
            .projectVersion(projectVersion)
            .projectDeploymentWorkflows(List.of(projectDeploymentWorkflowDTO))
            .build();

        return projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO);
    }

    private ProjectWorkflow publishCronInputProjectWorkflow(long workspaceId) {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspaceId);

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            """
                {
                    "label": "Cron Input Workflow",
                    "inputs": [
                        {"name": "cronExpression", "label": "Cron expression", "type": "string", "required": true}
                    ],
                    "triggers": [
                        {
                            "label": "Cron",
                            "name": "trigger_1",
                            "type": "schedule/v1/cron",
                            "parameters": {
                                "expression": "${cronExpression}",
                                "timezone": "Europe/Zagreb"
                            }
                        }
                    ],
                    "tasks": []
                }""");

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 1)
            .getFirst();
    }

    @Nested
    @ContextConfiguration(classes = PreAuthorizeEnforcement.MethodSecurityConfiguration.class)
    class PreAuthorizeEnforcement {

        private static final long PROJECT_DEPLOYMENT_ID = 21L;
        private static final long PROJECT_DEPLOYMENT_WORKFLOW_ID = 31L;
        private static final long PROJECT_ID = 11L;
        private static final String WORKFLOW_ID = "workflow-41";
        private static final long WORKSPACE_ID = 31L;

        @MockitoBean
        private PermissionService permissionService;

        @BeforeEach
        void beforeEach() {
            reset(permissionService);

            authenticate(AuthorityConstants.USER);
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testEveryProjectKeyedOverloadChecksDeploymentCreate() {
            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setProjectId(PROJECT_ID);

            ProjectDeployment existingProjectDeployment = new ProjectDeployment();

            existingProjectDeployment.setId(PROJECT_DEPLOYMENT_ID);
            existingProjectDeployment.setProjectId(PROJECT_ID);

            assertRequiresScope(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE",
                () -> projectDeploymentFacade.createProjectDeployment(projectDeployment, WORKFLOW_ID, List.of()));
            assertRequiresScope(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE",
                () -> projectDeploymentFacade.createProjectDeployment(projectDeployment, List.of(), List.of()));
            assertRequiresScope(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE",
                () -> projectDeploymentFacade.updateProjectDeployment(PROJECT_ID, 1, "uuid", List.of(), null));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_CREATE",
                () -> projectDeploymentFacade.updateProjectDeployment(existingProjectDeployment, List.of(), List.of()));

            assertRequiresScope(
                PROJECT_ID, "Project", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                    PROJECT_ID, WORKFLOW_ID, true, Environment.DEVELOPMENT));

            assertThat(countOverloads(ProjectDeploymentFacadeImpl.class, "createProjectDeployment")).isEqualTo(3);
            assertThat(countOverloads(ProjectDeploymentFacadeImpl.class, "enableProjectDeploymentWorkflow"))
                .isEqualTo(3);
            assertThat(countOverloads(ProjectDeploymentFacadeImpl.class, "updateProjectDeployment")).isEqualTo(3);
            assertThat(countOverloads(ProjectDeploymentFacadeImpl.class, "deployProject")).isEqualTo(3);
        }

        @Test
        void testChangingADeploymentByItsIdChecksItsDeploymentScope() {
            ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            projectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
            projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_DELETE",
                () -> projectDeploymentFacade.deleteProjectDeployment(PROJECT_DEPLOYMENT_ID));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.enableProjectDeployment(PROJECT_DEPLOYMENT_ID, true));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.enableProjectDeployment(PROJECT_DEPLOYMENT_ID, 1));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, 1));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_CREATE",
                () -> projectDeploymentFacade.changeProjectDeploymentVersion(PROJECT_DEPLOYMENT_ID, 2));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.saveProjectDeploymentWorkflow(projectDeploymentWorkflow));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                    PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, true));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.updateProjectDeploymentTags(PROJECT_DEPLOYMENT_ID, List.of()));

            ProjectDeploymentWorkflow storedProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            storedProjectDeploymentWorkflow.setId(PROJECT_DEPLOYMENT_WORKFLOW_ID);
            storedProjectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
            storedProjectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

            assertRequiresScope(
                PROJECT_DEPLOYMENT_WORKFLOW_ID, "ProjectDeploymentWorkflow", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(storedProjectDeploymentWorkflow));
        }

        @Test
        void testReadingDeploymentsChecksDeploymentView() {
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_VIEW",
                () -> projectDeploymentFacade.getProjectDeployment(PROJECT_DEPLOYMENT_ID));

            ThrowingCallable call = () -> projectDeploymentFacade.getWorkspaceProjectDeployments(
                WORKSPACE_ID, (long) Environment.PRODUCTION.ordinal(), null, null, false);

            when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "DEPLOYMENT_VIEW", Environment.DEVELOPMENT))
                .thenReturn(true);

            assertDenied(call);

            when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "DEPLOYMENT_VIEW", Environment.PRODUCTION))
                .thenReturn(true);

            assertNotDenied(call);

            reset(permissionService);
        }

        @Test
        void testDeployingAProjectVersionChecksDeploymentCreateInTheTargetEnvironment() {
            assertRequiresDeploymentCreateInProduction(
                () -> projectDeploymentFacade.deployProject(PROJECT_ID, 1, Environment.PRODUCTION, null, null));
            assertRequiresDeploymentCreateInProduction(
                () -> projectDeploymentFacade.deployProject(
                    PROJECT_ID, 1, Environment.PRODUCTION, null, null, UUID.randomUUID()));
            assertRequiresScope(
                PROJECT_ID, "Project", "DEPLOYMENT_PUSH",
                () -> projectDeploymentFacade.resolveProjectDeploymentLineage(
                    PROJECT_ID, null, Environment.PRODUCTION));
        }

        @Test
        void testReadingTheApprovalLockChecksWorkflowView() {
            assertRequiresScope(
                PROJECT_ID, "Project", "WORKFLOW_VIEW",
                () -> projectDeploymentFacade.fetchAgentApprovalLockReason(PROJECT_ID, Environment.PRODUCTION, 1));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "WORKFLOW_VIEW",
                () -> projectDeploymentFacade.fetchAgentApprovalLockReason(PROJECT_ID, PROJECT_DEPLOYMENT_ID, 1));
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "WORKFLOW_VIEW",
                () -> projectDeploymentFacade.fetchAgentApprovalLockReason(
                    PROJECT_DEPLOYMENT_ID, Environment.PRODUCTION));
        }

        @Test
        void testUpdatingTheDetailsChecksDeploymentEdit() {
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.updateProjectDeploymentDetails(PROJECT_DEPLOYMENT_ID, "Name", null));
        }

        @Test
        void testRunningADeploymentWorkflowChecksDeploymentEdit() {
            assertRequiresScope(
                PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT",
                () -> projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID));
        }

        private void assertRequiresDeploymentCreateInProduction(ThrowingCallable call) {
            reset(permissionService);

            when(permissionService.hasResourceScopeInEnvironment(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE", Environment.DEVELOPMENT)).thenReturn(true);

            assertDenied(call);

            when(permissionService.hasResourceScopeInEnvironment(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE", Environment.PRODUCTION)).thenReturn(true);

            assertNotDenied(call);

            reset(permissionService);
        }

        private void
            assertRequiresScope(Serializable targetId, String targetType, String scope, ThrowingCallable call) {
            reset(permissionService);

            assertDenied(call);

            when(permissionService.hasResourceScope(targetId, targetType, scope)).thenReturn(true);

            assertNotDenied(call);

            reset(permissionService);
        }

        private static void assertDenied(ThrowingCallable call) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }

        private static void assertNotDenied(ThrowingCallable call) {
            Throwable throwable = catchThrowable(call);

            assertThat(throwable)
                .as("Expected the gate to let the call through, but it was denied: %s", throwable)
                .satisfiesAnyOf(
                    actual -> assertThat(actual).isNull(),
                    actual -> assertThat(actual).isNotInstanceOf(AccessDeniedException.class));
        }

        private static void authenticate(String authority) {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "user", "n/a", List.of(new SimpleGrantedAuthority(authority))));
        }

        private static long countOverloads(Class<?> clazz, String methodName) {
            Method[] methods = clazz.getDeclaredMethods();

            return Arrays.stream(methods)
                .filter(method -> !method.isSynthetic())
                .filter(method -> methodName.equals(method.getName()))
                .count();
        }

        @EnableMethodSecurity
        static class MethodSecurityConfiguration {
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        classes = {
            ProjectIntTestConfiguration.class, MethodSecurityEnforcement.Config.class
        },
        properties = {
            "bytechef.workflow.repository.jdbc.enabled=true"
        })
    @Import(PostgreSQLContainerConfiguration.class)
    @ProjectIntTestConfigurationSharedMocks
    class MethodSecurityEnforcement {

        private static final String BODY_REACHED = "body reached";
        private static final long PROJECT_DEPLOYMENT_ID = 11L;
        private static final long PROJECT_DEPLOYMENT_WORKFLOW_ID = 77L;
        private static final long PROJECT_ID = 42L;
        private static final String WORKFLOW_ID = "workflow-1";
        private static final long WORKSPACE_ID = 5L;

        @Autowired
        private ConnectionService connectionService;

        @MockitoBean
        private PermissionService permissionService;

        @Autowired
        private PrincipalJobFacade principalJobFacade;

        @MockitoBean
        private ProjectDeploymentService projectDeploymentService;

        @MockitoBean
        private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

        @MockitoBean
        private WorkflowConnectionAccessResolver workflowConnectionAccessResolver;

        @BeforeEach
        void authenticateAsNonAdmin() {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "viewer", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            // Re-established each test because the mocks are shared through the cached Spring context. Every guard
            // denies by default, and every collaborator the guarded bodies touch first throws, so reaching a body is
            // visible.
            reset(permissionService, projectDeploymentService, projectDeploymentWorkflowService);

            when(permissionService.isTenantAdmin()).thenReturn(false);
            when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(false);

            when(projectDeploymentService.getProjectDeployment(anyLong()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentService.update(anyLong(), any()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(anyLong(), anyString()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(anyLong()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(anyLong()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentService.getProjectDeploymentId(anyLong(), any()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentWorkflowService.update(any(ProjectDeploymentWorkflow.class)))
                .thenThrow(new IllegalStateException(BODY_REACHED));
            when(projectDeploymentService.getProjectDeployments(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException(BODY_REACHED));
        }

        @AfterEach
        void clearSecurityContext() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testDeleteProjectDeploymentIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(() -> projectDeploymentFacade.deleteProjectDeployment(PROJECT_DEPLOYMENT_ID))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testDeleteProjectDeploymentIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_DELETE");

            assertThatThrownBy(() -> projectDeploymentFacade.deleteProjectDeployment(PROJECT_DEPLOYMENT_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
        }

        @Test
        void testDeployProjectIsDeniedWithoutTheDeploymentCreateScopeInDevelopment() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.deployProject(PROJECT_ID, null, List.of(), List.of(), Map.of()))
                    .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasResourceScopeInEnvironment(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE", Environment.DEVELOPMENT);
        }

        @Test
        void testDeployProjectIsDeniedWithoutTheDeploymentEditScopeOnTheNamedDeployment() {
            when(permissionService.hasResourceScopeInEnvironment(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE", Environment.DEVELOPMENT)).thenReturn(true);

            assertThatThrownBy(
                () -> projectDeploymentFacade.deployProject(
                    PROJECT_ID, PROJECT_DEPLOYMENT_ID, List.of(), List.of(), Map.of()))
                        .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testDeployProjectIsAllowedWithBothScopes() {
            when(permissionService.hasResourceScopeInEnvironment(
                PROJECT_ID, "Project", "DEPLOYMENT_CREATE", Environment.DEVELOPMENT)).thenReturn(true);

            grant("DEPLOYMENT_EDIT");

            Throwable throwable = catchThrowable(
                () -> projectDeploymentFacade.deployProject(
                    PROJECT_ID, PROJECT_DEPLOYMENT_ID, List.of(), List.of(), Map.of()));

            assertThat(throwable).isNotInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCreateProjectDeploymentWorkflowJobIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testCreateProjectDeploymentWorkflowJobIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(BODY_REACHED);
        }

        @Test
        void testCreateProjectDeploymentWorkflowJobRefusesAnInactiveConnection() {
            grant("DEPLOYMENT_EDIT");
            stubDeploymentWorkflowWithConnection(9L);

            doThrow(new ConfigurationException("blocked", ConnectionErrorType.CONNECTION_NOT_ACTIVE))
                .when(connectionService)
                .validateConnectionsActive(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, List.of(9L));

            assertThatThrownBy(
                () -> projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
                    .isInstanceOf(ConfigurationException.class);

            verify(principalJobFacade, never()).createJob(
                any(JobParametersDTO.class), anyLong(), any(PlatformType.class));
        }

        @Test
        void testCreateProjectDeploymentWorkflowJobRunsWhenEveryConnectionIsActive() {
            grant("DEPLOYMENT_EDIT");
            stubDeploymentWorkflowWithConnection(9L);

            doNothing().when(connectionService)
                .validateConnectionsActive(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, List.of(9L));
            when(principalJobFacade.createJob(
                any(JobParametersDTO.class), eq(PROJECT_DEPLOYMENT_ID), eq(PlatformType.AUTOMATION)))
                    .thenReturn(11L);

            assertThat(projectDeploymentFacade.createProjectDeploymentWorkflowJob(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
                .isEqualTo(11L);

            verify(connectionService).validateConnectionsActive(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, List.of(9L));
        }

        @Test
        void testUpdateProjectDeploymentTagsIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentTags(PROJECT_DEPLOYMENT_ID, List.<Tag>of()))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateProjectDeploymentTagsIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentTags(PROJECT_DEPLOYMENT_ID, List.<Tag>of()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(BODY_REACHED);
        }

        @Test
        void testUpdateProjectDeploymentWorkflowIsDeniedWithoutTheDeploymentWorkflowScope() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow()))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateProjectDeploymentWorkflowIsAllowedWithTheDeploymentWorkflowScope() {
            grant(PROJECT_DEPLOYMENT_WORKFLOW_ID, "ProjectDeploymentWorkflow", "DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(BODY_REACHED);
        }

        /**
         * The scope held on the deployment id the caller put in the path must not authorize a row belonging to a
         * different deployment. This is the enforcement half of the same claim {@code ProjectDeploymentFacadeTest}
         * makes about the expression.
         */
        @Test
        void testUpdateProjectDeploymentWorkflowIsDeniedWhenOnlyTheSuppliedDeploymentIdIsHeld() {
            grant(PROJECT_DEPLOYMENT_ID, "ProjectDeployment", "DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow()))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateProjectDeploymentWorkflowRefusesAConnectionTheWorkflowMayNotUse() {
            grant(PROJECT_DEPLOYMENT_WORKFLOW_ID, "ProjectDeploymentWorkflow", "DEPLOYMENT_EDIT");

            ProjectDeploymentWorkflow storedProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            storedProjectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
            storedProjectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnvironment(Environment.PRODUCTION);
            projectDeployment.setProjectId(PROJECT_ID);

            ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflow();

            projectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(9L, "connection", "node_1")));

            grantProjectWorkflowConnectionAccess();

            doReturn(storedProjectDeploymentWorkflow).when(projectDeploymentWorkflowService)
                .getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_WORKFLOW_ID);
            doReturn(projectDeployment).when(projectDeploymentService)
                .getProjectDeployment(PROJECT_DEPLOYMENT_ID);

            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
                    .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).canUseConnectionInWorkflow(9L, WORKFLOW_ID, Environment.PRODUCTION);
            verify(projectDeploymentWorkflowService, never()).update(any(ProjectDeploymentWorkflow.class));
        }

        @Test
        void testUpdateProjectDeploymentWorkflowRejectsANewConnectionTheCallerCannotSee() {
            grant(PROJECT_DEPLOYMENT_WORKFLOW_ID, "ProjectDeploymentWorkflow", "DEPLOYMENT_EDIT");
            allowConnectionUsageInWorkflow();

            doReturn(storedProjectDeploymentWorkflow(10L)).when(projectDeploymentWorkflowService)
                .getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_WORKFLOW_ID);

            ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflow();

            projectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(42L, "connection", "node_1")));

            assertThatThrownBy(
                () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
                    .isInstanceOf(AccessDeniedException.class);

            verify(permissionService).hasResourceScope(42L, "Connection", "CONNECTION_VIEW");
            verify(projectDeploymentWorkflowService, never()).update(any(ProjectDeploymentWorkflow.class));
        }

        @Test
        void testUpdateProjectDeploymentWorkflowDoesNotRecheckAnAlreadyAttachedConnection() {
            grant(PROJECT_DEPLOYMENT_WORKFLOW_ID, "ProjectDeploymentWorkflow", "DEPLOYMENT_EDIT");
            allowConnectionUsageInWorkflow();

            doReturn(storedProjectDeploymentWorkflow(10L)).when(projectDeploymentWorkflowService)
                .getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_WORKFLOW_ID);

            ProjectDeploymentWorkflow projectDeploymentWorkflow = projectDeploymentWorkflow();

            projectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(10L, "connection", "node_1")));

            doReturn(projectDeploymentWorkflow).when(projectDeploymentWorkflowService)
                .update(projectDeploymentWorkflow);

            projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow);

            verify(permissionService, never()).hasResourceScope(eq(10L), eq("Connection"), anyString());
            verify(projectDeploymentWorkflowService).update(projectDeploymentWorkflow);
        }

        @Test
        void testEnableProjectDeploymentIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(PROJECT_DEPLOYMENT_ID, true))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testEnableProjectDeploymentIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_EDIT");

            assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(PROJECT_DEPLOYMENT_ID, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
        }

        @Test
        void testEnableProjectDeploymentWorkflowIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, true))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testEnableProjectDeploymentWorkflowIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage(BODY_REACHED);
        }

        @Test
        void testEnableProjectDeploymentWorkflowByEnvironmentIsDeniedWithoutTheProjectScope() {
            assertThatThrownBy(
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                    PROJECT_ID, WORKFLOW_ID, true, Environment.PRODUCTION))
                        .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testEnableProjectDeploymentWorkflowByEnvironmentIsAllowedWithTheProjectScope() {
            grant(PROJECT_ID, "Project", "DEPLOYMENT_EDIT");

            assertThatThrownBy(
                () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                    PROJECT_ID, WORKFLOW_ID, true, Environment.PRODUCTION))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage(BODY_REACHED);
        }

        @Test
        void testUpdateProjectDeploymentIsDeniedWithoutTheDeploymentScope() {
            assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(projectDeploymentDTO()))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testUpdateProjectDeploymentIsAllowedWithTheDeploymentScope() {
            grant("DEPLOYMENT_CREATE");

            assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(projectDeploymentDTO()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BODY_REACHED);
        }

        private void stubDeploymentWorkflowWithConnection(long connectionId) {
            ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            projectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(connectionId, "connection", "node_1")));

            doReturn(projectDeploymentWorkflow).when(projectDeploymentWorkflowService)
                .getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID);
            doReturn(new ProjectDeployment()).when(projectDeploymentService)
                .getProjectDeployment(PROJECT_DEPLOYMENT_ID);
        }

        private void allowConnectionUsageInWorkflow() {
            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnvironment(Environment.PRODUCTION);
            projectDeployment.setProjectId(PROJECT_ID);

            doReturn(projectDeployment).when(projectDeploymentService)
                .getProjectDeployment(PROJECT_DEPLOYMENT_ID);

            grantProjectWorkflowConnectionAccess();

            when(permissionService.canUseConnectionInWorkflow(anyLong(), eq(WORKFLOW_ID), eq(Environment.PRODUCTION)))
                .thenReturn(true);
        }

        private void grantProjectWorkflowConnectionAccess() {
            when(workflowConnectionAccessResolver.resolveConnectionAccess(eq(WORKFLOW_ID), anyLong(), anyLong()))
                .thenReturn(ConnectionAccess.GRANTED);
        }

        private static ProjectDeploymentWorkflow storedProjectDeploymentWorkflow(long connectionId) {
            ProjectDeploymentWorkflow storedProjectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            storedProjectDeploymentWorkflow.setConnections(
                List.of(new ProjectDeploymentWorkflowConnection(connectionId, "connection", "node_1")));
            storedProjectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
            storedProjectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

            return storedProjectDeploymentWorkflow;
        }

        private void grant(String scope) {
            grant(PROJECT_DEPLOYMENT_ID, "ProjectDeployment", scope);
        }

        private void grant(long id, String resourceType, String scope) {
            when(permissionService.hasResourceScope(id, resourceType, scope)).thenReturn(true);
        }

        // The row id and the deployment id differ deliberately: the REST path supplies them independently, so a guard
        // keyed on the wrong one cannot be caught by a fixture that gives them the same value.
        private static ProjectDeploymentWorkflow projectDeploymentWorkflow() {
            ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            projectDeploymentWorkflow.setId(PROJECT_DEPLOYMENT_WORKFLOW_ID);
            projectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
            projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

            return projectDeploymentWorkflow;
        }

        private static ProjectDeploymentDTO projectDeploymentDTO() {
            return new ProjectDeploymentDTO(
                null, null, null, true, Environment.PRODUCTION, PROJECT_DEPLOYMENT_ID, "deployment", null, null, null,
                null,
                null,
                PROJECT_ID, 1, List.of(), List.of(), 0);
        }

        @EnableMethodSecurity
        static class Config {
        }
    }

    /**
     * The deploy rules of the Apps agent loop against real project, version and deployment rows. Connection candidates
     * come from a mocked {@link WorkspaceConnectionFacade}: what it returns stands for what the caller can see, so a
     * PRIVATE connection of someone else is simply absent from its answer. Method security is not active in this
     * context; the guard is pinned by {@code ProjectDeploymentFacadeAuthorizationTest}.
     */
    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @SpringBootTest(
        classes = ProjectIntTestConfiguration.class,
        properties = {
            "bytechef.workflow.repository.jdbc.enabled=true"
        })
    @Import(PostgreSQLContainerConfiguration.class)
    @ProjectIntTestConfigurationSharedMocks
    class DeployProject {

        private static final String SLACK = "slack";
        private static final String SLACK_NODE = "sendMessage_1";
        private static final ComponentConnection SLACK_SLOT =
            new ComponentConnection(SLACK, 1, SLACK_NODE, SLACK, true);
        private static final String WORKFLOW_A = """
            {"label": "Sync A", "triggers": [], "tasks": []}""";
        private static final String WORKFLOW_B = """
            {"label": "Sync B", "triggers": [], "tasks": []}""";
        private static final String WORKFLOW_WITH_TRIGGER = """
            {"label": "Sync A",
             "triggers": [{"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}],
             "tasks": []}""";
        private static final String WORKFLOW_B_WITH_TRIGGER = """
            {"label": "Sync B",
             "triggers": [{"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}],
             "tasks": []}""";
        private static final String WORKFLOW_WITH_INPUT = """
            {"label": "Sync A",
             "inputs": [{"name": "region", "label": "Region", "type": "string", "required": true}],
             "triggers": [], "tasks": []}""";

        @Autowired
        private ComponentConnectionFacade componentConnectionFacade;

        @MockitoBean
        private ConnectionDefinitionService connectionDefinitionService;

        @Autowired
        private ConnectionService connectionService;

        @MockitoBean
        private PermissionService permissionService;

        @Autowired
        private ProjectService projectService;

        @Autowired
        private ProjectWorkflowService projectWorkflowService;

        @Autowired
        private PlatformTransactionManager transactionManager;

        @MockitoBean
        private WorkspaceConnectionFacade workspaceConnectionFacade;

        @Autowired
        private WorkflowService workflowService;

        @BeforeEach
        void beforeEachDeployProject() {
            ConnectionDefinition connectionDefinition = mock(ConnectionDefinition.class);

            when(connectionDefinition.getVersion()).thenReturn(1);
            when(connectionDefinitionService.getConnectionDefinition(SLACK, 1)).thenReturn(connectionDefinition);
            when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
                .thenReturn(List.of(SLACK_SLOT));
            when(componentConnectionFacade.getComponentConnection(anyString(), eq(SLACK_NODE), eq(SLACK)))
                .thenReturn(SLACK_SLOT);
            when(connectionService.getConnection(anyLong()))
                .thenAnswer(invocation -> connection(invocation.getArgument(0)));
            when(permissionService.hasResourceScope(any(), eq("Connection"), eq("CONNECTION_VIEW"))).thenReturn(true);
            when(permissionService.canUseConnectionInWorkflow(anyLong(), anyString(), any())).thenReturn(true);

            stubCandidates(connectionDTO(101L, "Slack A"));
        }

        @Test
        public void testCreatesTheDeploymentWithARowForEveryWorkflowAndPicksTheOnlyCandidate() {
            long projectId = createPublishedProject(WORKFLOW_A, WORKFLOW_B);
            String workflowAUuid = uuidOf(projectId, "Sync A");
            String workflowBUuid = uuidOf(projectId, "Sync B");

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowAUuid), List.of(), Map.of());

            assertThat(result.written()).isTrue();

            long projectDeploymentId = Objects.requireNonNull(result.projectDeploymentId());

            ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
                .orElseThrow();

            assertThat(projectDeployment.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
            assertThat(projectDeployment.isEnabled()).isFalse();
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .extracting(ProjectDeploymentWorkflow::isEnabled, ProjectDeploymentWorkflow::getConnectionsCount)
                .containsExactlyInAnyOrder(tuple(true, 1), tuple(false, 1));
            assertThat(result.workflows())
                .extracting(
                    DeployProjectResultDTO.DeployedWorkflow::workflowUuid,
                    DeployProjectResultDTO.DeployedWorkflow::enabled)
                .containsExactlyInAnyOrder(tuple(workflowAUuid, true), tuple(workflowBUuid, false));
            assertThat(result.workflows())
                .allSatisfy(deployedWorkflow -> {
                    assertThat(deployedWorkflow.draftWorkflowId()).isNotEqualTo(deployedWorkflow.workflowId());
                    assertThat(deployedWorkflow.connections())
                        .extracting(DeployedConnection::connectionId, DeployedConnection::connectionName)
                        .containsExactly(tuple(101L, "Slack A"));
                });
        }

        @Test
        public void testRedeployAfterPublishUpdatesTheSameDeploymentSoItsBindingsStayValid() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            updateDraft(workflowUuid, """
                {"label": "Sync A", "description": "changed", "triggers": [], "tasks": []}""");

            projectFacade.publishProject(projectId, "Second", false);

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, List.of(), List.of(), Map.of());

            String publishedWorkflowId = publishedWorkflowId(projectId, workflowUuid);

            assertThat(result.projectDeploymentId()).isEqualTo(projectDeploymentId);
            assertThat(result.removedWorkflows()).isEmpty();
            assertThat(projectWorkflowService.fetchProjectWorkflowWorkflowId(projectDeploymentId, workflowUuid))
                .contains(publishedWorkflowId);
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .singleElement()
                .satisfies(projectDeploymentWorkflow -> {
                    assertThat(projectDeploymentWorkflow.getWorkflowId()).isEqualTo(publishedWorkflowId);
                    assertThat(projectDeploymentWorkflow.isEnabled()).isTrue();
                });
        }

        @Test
        public void testSubsetOfEnabledWorkflowsKeepsEveryOtherRowAndItsEnabledState() {
            long projectId = createPublishedProject(WORKFLOW_A, WORKFLOW_B);
            String workflowAUuid = uuidOf(projectId, "Sync A");
            String workflowBUuid = uuidOf(projectId, "Sync B");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowAUuid, workflowBUuid));

            deploy(projectId, projectDeploymentId, List.of(workflowAUuid));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .extracting(ProjectDeploymentWorkflow::isEnabled)
                .containsExactly(true, true);
        }

        @Test
        public void testExplicitConnectionWithoutConnectionUseIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            stubCandidates(connectionDTO(101L, "Slack A"), connectionDTO(102L, "Slack B"));

            when(permissionService.hasResourceScope(eq(102L), eq("Connection"), eq("CONNECTION_VIEW")))
                .thenReturn(false);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, 102L)), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("Connection 102 cannot be used");

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testPrivateConnectionInvisibleToTheCallerIsNeitherACandidateNorAccepted() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, 103L)), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("Connection 103 cannot be used");

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of());

            assertThat(result.workflows()
                .getFirst()
                .connections())
                    .extracting(DeployedConnection::connectionId)
                    .containsExactly(101L);
        }

        @Test
        public void testDeploymentOfProductionIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            long productionDeploymentId = saveDeployment(projectId, "Orders", Environment.PRODUCTION);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, productionDeploymentId, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("is not a DEVELOPMENT deployment of project");
        }

        @Test
        public void testDeploymentOfAnotherProjectIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            long otherProjectId = createPublishedProject(WORKFLOW_B);
            long otherDeploymentId = saveDeployment(otherProjectId, "Other", Environment.DEVELOPMENT);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, otherDeploymentId, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("is not a DEVELOPMENT deployment of project");
        }

        @Test
        public void testCreateWhenTheProjectAlreadyHasADevelopmentDeploymentIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);

            saveDeployment(projectId, "Orders", Environment.DEVELOPMENT);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("pass its projectDeploymentId");
        }

        @Test
        public void testSystemDeploymentOfTheProjectIsIgnored() {
            long projectId = createPublishedProject(WORKFLOW_A);
            long mcpServerDeploymentId = saveDeployment(projectId, "orders", Environment.DEVELOPMENT);

            testOwnerContributors.addDeploymentId(ProjectDeploymentOwner.MCP_SERVER, mcpServerDeploymentId);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, mcpServerDeploymentId, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class);

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(), List.of(), Map.of());

            assertThat(result.projectDeploymentId()).isNotEqualTo(mcpServerDeploymentId);
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(mcpServerDeploymentId))
                .isEmpty();
        }

        @Test
        public void testRemovedWorkflowsAreReported() {
            long projectId = createPublishedProject(WORKFLOW_A, WORKFLOW_B);
            String workflowAUuid = uuidOf(projectId, "Sync A");
            String workflowBUuid = uuidOf(projectId, "Sync B");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowAUuid, workflowBUuid));

            projectWorkflowFacade.deleteWorkflow(projectWorkflowService.getLastWorkflowId(workflowBUuid));
            projectFacade.publishProject(projectId, "Without B", false);

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, List.of(), List.of(), Map.of());

            assertThat(result.removedWorkflows()).containsExactly(new RemovedWorkflow(workflowBUuid, "Sync B"));
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .hasSize(1);
        }

        @Test
        public void testAmbiguousRequiredSlotOfAnEnabledWorkflowWritesNothing() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            stubCandidates(connectionDTO(101L, "Slack A"), connectionDTO(102L, "Slack B"));

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of());

            assertThat(result.written()).isFalse();
            assertThat(result.projectDeploymentId()).isNull();
            assertThat(result.unresolvedConnections())
                .singleElement()
                .satisfies(unresolvedConnection -> {
                    assertThat(unresolvedConnection.workflowUuid()).isEqualTo(workflowUuid);
                    assertThat(unresolvedConnection.workflowNodeName()).isEqualTo(SLACK_NODE);
                    assertThat(unresolvedConnection.required()).isTrue();
                    assertThat(unresolvedConnection.candidates())
                        .extracting(DeployProjectResultDTO.Candidate::id)
                        .containsExactly(101L, 102L);
                });
            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testDisabledWorkflowWithAnAmbiguousSlotDoesNotBlock() {
            long projectId = createPublishedProject(WORKFLOW_A);

            stubCandidates(connectionDTO(101L, "Slack A"), connectionDTO(102L, "Slack B"));

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(), List.of(), Map.of());

            assertThat(result.written()).isTrue();
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                Objects.requireNonNull(result.projectDeploymentId())))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> {
                        assertThat(projectDeploymentWorkflow.isEnabled()).isFalse();
                        assertThat(projectDeploymentWorkflow.getConnectionsCount()).isZero();
                    });
        }

        @Test
        public void testMissingRequiredInputWritesNothingAndAGivenOneIsStored() {
            long projectId = createPublishedProject(WORKFLOW_WITH_INPUT);
            String workflowUuid = uuidOf(projectId, "Sync A");

            DeployProjectResultDTO missing = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of());

            assertThat(missing.written()).isFalse();
            assertThat(missing.missingInputs()).containsExactly(new MissingInput(workflowUuid, "region"));
            assertThat(projectDeploymentRepository.count()).isZero();

            DeployProjectResultDTO written = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of(workflowUuid, Map.of("region", "eu")));

            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(
                Objects.requireNonNull(written.projectDeploymentId())))
                    .singleElement()
                    .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.getInputs())
                        .extractingByKey("region")
                        .isEqualTo("eu"));
        }

        @Test
        public void testNeverPublishedProjectIsRefused() {
            ProjectDTO projectDTO =
                projectDeploymentFacadeHelper.createProject(Objects.requireNonNull(workspace.getId()));

            projectDeploymentFacadeHelper.addTestWorkflow(projectDTO, WORKFLOW_A);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                Objects.requireNonNull(projectDTO.id()), null, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("call publishProject first");
        }

        @Test
        public void testChangedDefinitionIsAnUnpublishedChange() {
            long projectId = createPublishedProject(WORKFLOW_A);

            updateDraft(uuidOf(projectId, "Sync A"), """
                {"label": "Sync A", "description": "changed", "triggers": [], "tasks": []}""");

            assertUnpublishedChanges(projectId);
        }

        @Test
        public void testAddedWorkflowIsAnUnpublishedChange() {
            long projectId = createPublishedProject(WORKFLOW_A);

            projectWorkflowFacade.addWorkflow(projectId, WORKFLOW_B);

            assertUnpublishedChanges(projectId);
        }

        @Test
        public void testRemovedWorkflowIsAnUnpublishedChange() {
            long projectId = createPublishedProject(WORKFLOW_A, WORKFLOW_B);

            projectWorkflowFacade.deleteWorkflow(projectWorkflowService.getLastWorkflowId(uuidOf(projectId, "Sync B")));

            assertUnpublishedChanges(projectId);
        }

        @Test
        public void testRedeployOfTheSameVersionUpdatesRowsInPlace() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            stubCandidates(connectionDTO(101L, "Slack A"), connectionDTO(102L, "Slack B"));

            deploy(projectId, projectDeploymentId, List.of());

            assertThat(connectionIdsOf(projectDeploymentId)).containsExactly(101L);

            projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, List.of(),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, 102L)), Map.of());

            assertThat(connectionIdsOf(projectDeploymentId)).containsExactly(102L);
        }

        @Test
        public void testUnknownWorkflowUuidIsRefusedNamingTheVersionsUuids() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");
            String publishedWorkflowId = publishedWorkflowId(projectId, workflowUuid);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(publishedWorkflowId), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining(workflowUuid);

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testConnectionForAnUnknownSlotIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, "missing_1", SLACK, 101L)), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has no connection slot missing_1/slack");

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testConnectionChoiceWithANullSlotFieldIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, null, SLACK, 101L)), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has no connection slot null/slack");

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testNullWorkflowUuidIsRefusedNamingTheVersionsUuids() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, Arrays.asList(workflowUuid, null), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("[null]")
                    .hasMessageContaining(workflowUuid);

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testSystemProjectIsRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);

            testOwnerContributors.addAutomationProjectId(projectId);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(), List.of(), Map.of()))
                    .isInstanceOf(NoSuchElementException.class);

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testRedeployOfAnEnabledDeploymentLeavesItDisabledWithItsRowsIntact() {
            long projectId = createPublishedProject(WORKFLOW_WITH_TRIGGER);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, List.of(), List.of(), Map.of());

            assertThat(result.written()).isTrue();
            assertThat(result.projectDeploymentId()).isEqualTo(projectDeploymentId);
            assertThat(projectDeploymentRepository.findById(projectDeploymentId)
                .orElseThrow()
                .isEnabled()).isFalse();
            assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
                .singleElement()
                .satisfies(projectDeploymentWorkflow -> assertThat(projectDeploymentWorkflow.isEnabled()).isTrue());
            assertThat(connectionIdsOf(projectDeploymentId)).containsExactly(101L);

            verify(triggerLifecycleFacade).executeTriggerDisable(any(), any(), any(), any(), any());
        }

        @Test
        public void testFailedRedeployWriteLeavesTheEnabledDeploymentArmed() {
            long projectId = createPublishedProject(WORKFLOW_WITH_TRIGGER);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            Connection productionConnection = connection(101L);

            productionConnection.setEnvironmentId(Environment.PRODUCTION.ordinal());

            doReturn(productionConnection).when(connectionService)
                .getConnection(101L);

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class);

            assertThat(projectDeploymentRepository.findById(projectDeploymentId)
                .orElseThrow()
                .isEnabled()).isTrue();
            assertThat(connectionIdsOf(projectDeploymentId)).containsExactly(101L);

            verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
        }

        @Test
        public void testRedeployDisarmsTheOldTriggersOnlyAfterTheTransactionCommitsAndArmsNothing() {
            long projectId = createPublishedProject(WORKFLOW_WITH_TRIGGER);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            String oldWorkflowId = publishedWorkflowId(projectId, workflowUuid);

            updateDraft(workflowUuid, """
                {"label": "Sync A", "description": "changed",
                 "triggers": [{"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}],
                 "tasks": []}""");

            projectFacade.publishProject(projectId, "Second", false);

            clearInvocations(triggerLifecycleFacade);

            TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

            transactionTemplate.executeWithoutResult(transactionStatus -> {
                projectDeploymentFacade.deployProject(projectId, projectDeploymentId, List.of(), List.of(), Map.of());

                verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
            });

            verify(triggerLifecycleFacade).executeTriggerDisable(eq(oldWorkflowId), any(), any(), any(), any());
            verify(triggerLifecycleFacade, never()).executeTriggerEnable(
                any(), any(), any(), any(), any(), any(), anyLong());
        }

        @Test
        public void testRolledBackRedeployLeavesTheEnabledDeploymentArmed() {
            long projectId = createPublishedProject(WORKFLOW_WITH_TRIGGER);
            String workflowUuid = uuidOf(projectId, "Sync A");

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            clearInvocations(triggerLifecycleFacade);

            TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

            transactionTemplate.executeWithoutResult(transactionStatus -> {
                projectDeploymentFacade.deployProject(projectId, projectDeploymentId, List.of(), List.of(), Map.of());

                transactionStatus.setRollbackOnly();
            });

            assertThat(projectDeploymentRepository.findById(projectDeploymentId)
                .orElseThrow()
                .isEnabled()).isTrue();

            verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
        }

        @Test
        public void testSeveralConnectionChoicesForOneSlotAreRefused() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            stubCandidates(connectionDTO(101L, "Slack A"), connectionDTO(102L, "Slack B"));

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(
                    new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, 101L),
                    new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, 102L)),
                Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has several connection choices for slot sendMessage_1/slack");

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        @Test
        public void testAiProviderConnectionIsNeverACandidate() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");
            long aiProviderConnectionId = -1L;

            stubCandidates(connectionDTO(aiProviderConnectionId, "OpenAI"), connectionDTO(101L, "Slack A"));

            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid),
                List.of(new DeploymentConnectionChoiceDTO(workflowUuid, SLACK_NODE, SLACK, aiProviderConnectionId)),
                Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("Connection %d cannot be used".formatted(aiProviderConnectionId));

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of());

            assertThat(connectionIdsOf(Objects.requireNonNull(result.projectDeploymentId()))).containsExactly(101L);
        }

        @Test
        public void testConnectionWithInvalidCredentialsIsNeverACandidate() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            ConnectionDTO invalidConnectionDTO = ConnectionDTO.builder(connectionDTO(102L, "Slack B"))
                .credentialStatus(CredentialStatus.INVALID)
                .build();

            stubCandidates(invalidConnectionDTO, connectionDTO(101L, "Slack A"));

            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, null, List.of(workflowUuid), List.of(), Map.of());

            assertThat(connectionIdsOf(Objects.requireNonNull(result.projectDeploymentId()))).containsExactly(101L);
        }

        @Test
        public void testOptionalSlotGetsItsOnlyCandidateAndIsSkippedWithoutOne() {
            long projectId = createPublishedProject(WORKFLOW_A);
            String workflowUuid = uuidOf(projectId, "Sync A");

            when(componentConnectionFacade.getWorkflowComponentConnections(anyString()))
                .thenReturn(List.of(new ComponentConnection(SLACK, 1, SLACK_NODE, SLACK, false)));

            stubCandidates();

            long projectDeploymentId = deploy(projectId, null, List.of(workflowUuid));

            assertThat(connectionIdsOf(projectDeploymentId)).isEmpty();

            stubCandidates(connectionDTO(101L, "Slack A"));

            deploy(projectId, projectDeploymentId, List.of(workflowUuid));

            assertThat(connectionIdsOf(projectDeploymentId)).containsExactly(101L);
        }

        private void assertUnpublishedChanges(long projectId) {
            assertThatThrownBy(() -> projectDeploymentFacade.deployProject(
                projectId, null, List.of(), List.of(), Map.of()))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has unpublished changes; call publishProject first");

            assertThat(projectDeploymentRepository.count()).isZero();
        }

        private List<Long> connectionIdsOf(long projectDeploymentId) {
            return projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)
                .stream()
                .flatMap(projectDeploymentWorkflow -> projectDeploymentWorkflow.getConnections()
                    .stream())
                .map(ProjectDeploymentWorkflowConnection::getConnectionId)
                .toList();
        }

        private long createPublishedProject(String... workflowDefinitions) {
            ProjectDTO projectDTO =
                projectDeploymentFacadeHelper.createProject(Objects.requireNonNull(workspace.getId()));

            for (String workflowDefinition : workflowDefinitions) {
                projectDeploymentFacadeHelper.addTestWorkflow(projectDTO, workflowDefinition);
            }

            long projectId = Objects.requireNonNull(projectDTO.id());

            projectFacade.publishProject(projectId, "Published for test", false);

            return projectId;
        }

        private long deploy(long projectId, Long projectDeploymentId, List<String> enabledWorkflowUuids) {
            DeployProjectResultDTO result = projectDeploymentFacade.deployProject(
                projectId, projectDeploymentId, enabledWorkflowUuids, List.of(), Map.of());

            assertThat(result.written()).isTrue();

            return Objects.requireNonNull(result.projectDeploymentId());
        }

        private List<ProjectWorkflow> publishedProjectWorkflows(long projectId) {
            Project project = projectService.getProject(projectId);

            ProjectVersion projectVersion = Objects.requireNonNull(project.getLastPublishedProjectVersion());

            return projectWorkflowService.getProjectWorkflows(projectId, projectVersion.getVersion());
        }

        private String publishedWorkflowId(long projectId, String workflowUuid) {
            return publishedProjectWorkflows(projectId).stream()
                .filter(projectWorkflow -> Objects.equals(projectWorkflow.getUuidAsString(), workflowUuid))
                .map(ProjectWorkflow::getWorkflowId)
                .findFirst()
                .orElseThrow();
        }

        private long saveDeployment(long projectId, String name, Environment environment) {
            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnabled(false);
            projectDeployment.setEnvironment(environment);
            projectDeployment.setName(name);
            projectDeployment.setProjectId(projectId);
            projectDeployment.setProjectVersion(
                Objects.requireNonNull(projectService.getProject(projectId)
                    .getLastPublishedProjectVersion())
                    .getVersion());

            ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

            return Objects.requireNonNull(savedProjectDeployment.getId());
        }

        private void stubCandidates(ConnectionDTO... connectionDTOs) {
            when(
                workspaceConnectionFacade.getConnections(
                    eq(Objects.requireNonNull(workspace.getId())), eq(SLACK), eq(1), eq(0L), isNull()))
                        .thenReturn(List.of(connectionDTOs));
        }

        private void updateDraft(String workflowUuid, String definition) {
            String draftWorkflowId = projectWorkflowService.getLastWorkflowId(workflowUuid);

            ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(draftWorkflowId);

            projectWorkflowFacade.updateWorkflow(draftWorkflowId, definition, projectWorkflowDTO.getVersion());
        }

        private String uuidOf(long projectId, String label) {
            return publishedProjectWorkflows(projectId).stream()
                .filter(projectWorkflow -> Objects.equals(
                    workflowService.getWorkflow(projectWorkflow.getWorkflowId())
                        .getLabel(),
                    label))
                .map(ProjectWorkflow::getUuidAsString)
                .findFirst()
                .orElseThrow();
        }

        private static Connection connection(long id) {
            Connection connection = new Connection();

            connection.setComponentName(SLACK);
            connection.setEnvironmentId(Environment.DEVELOPMENT.ordinal());
            connection.setId(id);
            connection.setName("Slack " + id);

            return connection;
        }

        private static ConnectionDTO connectionDTO(long id, String name) {
            return ConnectionDTO.builder()
                .componentName(SLACK)
                .connectionVersion(1)
                .credentialStatus(CredentialStatus.VALID)
                .environmentId(Environment.DEVELOPMENT.ordinal())
                .id(id)
                .name(name)
                .status(ConnectionStatus.ACTIVE)
                .visibility(ResourceVisibility.WORKSPACE)
                .build();
        }
    }
}
