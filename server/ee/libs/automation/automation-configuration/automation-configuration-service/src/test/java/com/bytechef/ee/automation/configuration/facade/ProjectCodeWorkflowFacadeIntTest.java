/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacadeImpl;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.config.EmbeddedOwnerContributorsTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.automation.configuration.repository.ProjectCodeWorkflowRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacade.CodeWorkflowReconciliation;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacadeImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.repository.CodeWorkflowContainerRepository;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerServiceImpl;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorageImpl;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.encryption.Encryption;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.file.storage.service.FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.workflow.definition.WorkflowDefinition;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = ProjectCodeWorkflowFacadeIntTest.Config.class, properties = "bytechef.edition=ee")
@MockitoBean(types = {
    CacheManager.class, CategoryService.class, CodeWorkflowContainerFacade.class, CodeWorkflowContainerService.class,
    CodeWorkflowFileStorage.class,
    ComponentConnectionFacade.class, ComponentDefinitionHelper.class, ComponentDefinitionService.class,
    ConnectionFacade.class,
    ConnectionLifecycleFacade.class, ConnectionService.class, EnvironmentService.class, Evaluator.class,
    JobFacade.class, JobService.class, PreBuiltTemplateService.class, PrincipalJobFacade.class,
    PrincipalJobService.class, ProjectCodeWorkflowService.class, ProjectDeploymentService.class,
    ProjectDeploymentWorkflowService.class, ProjectFacade.class, ProjectOwnershipService.class, ProjectService.class,
    ProjectVisibilityFilter.class, ProjectWorkflowService.class,
    SharedTemplateFileStorage.class, SharedTemplateService.class, TagService.class, TriggerDefinitionService.class,
    TriggerExecutionService.class, TriggerLifecycleFacade.class, WorkflowCacheManager.class, WorkflowFacade.class,
    WorkflowNodeTestOutputService.class, WorkflowService.class, WorkflowTestConfigurationService.class,
    WorkflowValidatorFacade.class, WorkspaceConnectionService.class, WorkspaceService.class
})
class ProjectCodeWorkflowFacadeIntTest {

    private static final long PROJECT_DEPLOYMENT_ID = 11L;
    private static final long PROJECT_DEPLOYMENT_WORKFLOW_ID = 31L;
    private static final long PROJECT_ID = 5L;
    private static final String PROJECT_NAME = "my-code-project";
    private static final long WORKSPACE_ID = 21L;

    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
    private ApplicationProperties applicationProperties;

    @Autowired
    private CodeWorkflowContainerFacade codeWorkflowContainerFacade;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private EnvironmentService environmentService;

    @Autowired
    private CodeWorkflowContainerService codeWorkflowContainerService;

    @Autowired
    private CodeWorkflowFileStorage codeWorkflowFileStorage;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade;

    @Autowired
    private ProjectCodeWorkflowService projectCodeWorkflowService;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        Object[] mockBeans = Stream.of(
            codeWorkflowContainerFacade, codeWorkflowContainerService, codeWorkflowFileStorage,
            componentConnectionFacade, connectionService,
            environmentService,
            permissionService, projectCodeWorkflowService, projectDeploymentService, projectDeploymentWorkflowService,
            projectFacade, projectService, projectWorkflowService, workflowService)
            .filter(bean -> mockingDetails(bean).isMock())
            .toArray();

        reset(mockBeans);

        authenticate(AuthorityConstants.USER);

        grantWorkspaceScope("PROJECT_CREATE", true);
        grantWorkspaceScope("DEPLOYMENT_CREATE", true);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testSaveNeedsProjectCreateAndProjectPublishInTheWorkspace() {
        ThrowingCallable save = () -> projectCodeWorkflowFacade.save(WORKSPACE_ID, new byte[0], Language.JAVA);

        assertDenied(save);

        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "PROJECT_CREATE")).thenReturn(true);

        assertDenied(save);

        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "PROJECT_PUBLISH")).thenReturn(true);

        assertNotDenied(save);

        grantWorkspaceScope("PROJECT_CREATE", false);

        assertDenied(save);
    }

    @Test
    void testSaveWithEnableAlsoRequiresDeploymentCreateInTheWorkspace() {
        ThrowingCallable enableCall = () -> projectCodeWorkflowFacade.save(
            WORKSPACE_ID, new byte[0], Language.JAVA, Environment.STAGING, true);
        ThrowingCallable noEnableCall = () -> projectCodeWorkflowFacade.save(
            WORKSPACE_ID, new byte[0], Language.JAVA, Environment.STAGING, false);

        grantWorkspaceScope("PROJECT_PUBLISH", true);
        grantWorkspaceScope("DEPLOYMENT_CREATE", false);

        assertDenied(enableCall);
        assertNotDenied(noEnableCall);
    }

    @Test
    void testSaveUpdatesTheSameNamedProjectOfTheCallerWorkspace() {
        allowSave();

        Project project = new Project();

        project.setId(5L);
        project.setName("Orders");
        project.setWorkspaceId(WORKSPACE_ID);

        project.publish(null);

        when(projectService.fetchProject("Orders", WORKSPACE_ID)).thenReturn(Optional.of(project));
        when(projectService.update(project)).thenReturn(project);

        allowDeployIntoProject();
        stubPublishedProjectCodeWorkflow(Map.of());

        saveProjectNamed("Orders");

        verify(projectService).update(project);
        verify(projectService, never()).create(any());
        verify(projectCodeWorkflowService).create(any(), eq(project));
    }

    @Test
    void testSaveCreatesAProjectInTheCallerWorkspaceWhenItHasNoProjectOfThatName() {
        allowSave();

        Project createdProject = new Project();

        createdProject.setId(6L);

        when(projectService.fetchProject("Orders", WORKSPACE_ID)).thenReturn(Optional.empty());
        when(projectService.create(any())).thenReturn(createdProject);

        saveProjectNamed("Orders");

        ArgumentCaptor<Project> projectArgumentCaptor = ArgumentCaptor.forClass(Project.class);

        verify(projectService).create(projectArgumentCaptor.capture());
        verify(projectService, never()).update(any());

        Project project = projectArgumentCaptor.getValue();

        assertThat(project.getName()).isEqualTo("Orders");
        assertThat(project.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
    }

    @Test
    void testSaveOfASourceThatFailsToLoadIsAConfigurationException() {
        allowSave();

        String loaderMessage = "SyntaxError: Expected an operand but found export";

        try (MockedStatic<ProjectHandlerLoader> projectHandlerLoader = mockStatic(ProjectHandlerLoader.class)) {
            projectHandlerLoader
                .when(() -> ProjectHandlerLoader.loadProjectHandler(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException(loaderMessage));

            assertThatThrownBy(() -> projectCodeWorkflowFacade.save(WORKSPACE_ID, new byte[0], Language.JAVASCRIPT))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining(loaderMessage)
                .satisfies(thrown -> {
                    ConfigurationException configurationException = (ConfigurationException) thrown;

                    assertThat(configurationException.getErrorKey()).isEqualTo(104);
                });
        }

        verify(projectService, never()).create(any());
        verify(projectService, never()).update(any());
    }

    @Test
    void testSaveRefusesASameNamedProjectTheCallerCannotEditAndPublish() {
        allowSave();

        Project project = sameNamedProject("Orders");

        stubCodeProject(project);

        when(permissionService.hasResourceScope(5L, "Project", "WORKFLOW_EDIT")).thenReturn(false);
        when(permissionService.hasResourceScope(5L, "Project", "PROJECT_PUBLISH")).thenReturn(true);

        assertThatThrownBy(() -> saveProjectNamed("Orders"))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Not allowed to edit and publish");

        verify(projectService, never()).update(any());
        verify(projectService, never()).create(any());
        verify(projectCodeWorkflowService, never()).create(any(), any());
        verify(projectFacade, never()).publishProject(anyLong(), any(), anyBoolean(), any());
    }

    @Test
    void testSaveRefusesASameNamedProjectTheCallerCannotPublish() {
        allowSave();

        Project project = sameNamedProject("Orders");

        stubCodeProject(project);

        when(permissionService.hasResourceScope(5L, "Project", "WORKFLOW_EDIT")).thenReturn(true);
        when(permissionService.hasResourceScope(5L, "Project", "PROJECT_PUBLISH")).thenReturn(false);

        assertThatThrownBy(() -> saveProjectNamed("Orders"))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("Not allowed to edit and publish");

        verify(projectService, never()).update(any());
        verify(projectCodeWorkflowService, never()).create(any(), any());
        verify(projectFacade, never()).publishProject(anyLong(), any(), anyBoolean(), any());
    }

    @Test
    void testSaveRefusesASameNamedProjectThatIsNotACodeProject() {
        allowSave();

        sameNamedProject("Orders");

        when(permissionService.hasResourceScope(eq(5L), eq("Project"), anyString())).thenReturn(true);
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> saveProjectNamed("Orders"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Orders")
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS.getErrorKey());

        verify(projectService, never()).update(any());
        verify(projectService, never()).create(any());
        verify(projectCodeWorkflowService, never()).create(any(), any());
        verify(projectFacade, never()).publishProject(anyLong(), any(), anyBoolean(), any());
    }

    private Project sameNamedProject(String name) {
        Project project = new Project();

        project.setId(5L);
        project.setName(name);
        project.setWorkspaceId(WORKSPACE_ID);

        when(projectService.fetchProject(name, WORKSPACE_ID)).thenReturn(Optional.of(project));
        when(projectService.update(project)).thenReturn(project);

        return project;
    }

    private void stubCodeProject(Project project) {
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(Objects.requireNonNull(project.getId())))
            .thenReturn(Optional.of(mock(ProjectCodeWorkflow.class)));
    }

    private void saveProjectNamed(String name) {
        ProjectDefinition projectDefinition = mock(ProjectDefinition.class);

        when(projectDefinition.getName()).thenReturn(name);

        ProjectHandler projectHandler = mock(ProjectHandler.class);

        when(projectHandler.getDefinition()).thenReturn(projectDefinition);
        when(codeWorkflowContainerFacade.create(any(), any(), any(), any(), any(), any(), any()))
            .thenAnswer(invocation -> reconcile(invocation.getArgument(2), invocation.getArgument(6)));

        try (MockedStatic<ProjectHandlerLoader> projectHandlerLoader = mockStatic(ProjectHandlerLoader.class)) {
            projectHandlerLoader
                .when(() -> ProjectHandlerLoader.loadProjectHandler(any(), any(), any(), any()))
                .thenReturn(projectHandler);

            projectCodeWorkflowFacade.save(WORKSPACE_ID, new byte[0], Language.JAVASCRIPT);
        }
    }

    @Test
    void testSaveWithoutEnableLeavesDeploymentsAlone() {
        allowSave();

        stubPublishOfNewProject();

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, false);

        verify(projectFacade).publishProject(PROJECT_ID, null, false, ProjectPublishOptions.DEFAULT);
        verify(projectDeploymentService, never()).fetchProjectDeployment(anyLong(), any());
        verify(projectDeploymentService, never()).create(any());
    }

    @Test
    void testSaveWithEnableCreatesAnEnabledDeploymentOfThePublishedVersion() {
        allowSave();

        stubPublishOfNewProject();
        stubDeploymentCreation();

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ArgumentCaptor<ProjectDeployment> projectDeploymentArgumentCaptor =
            ArgumentCaptor.forClass(ProjectDeployment.class);

        verify(projectDeploymentService).create(projectDeploymentArgumentCaptor.capture());

        ProjectDeployment projectDeployment = projectDeploymentArgumentCaptor.getValue();

        assertThat(projectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(projectDeployment.getName()).isEqualTo(PROJECT_NAME);
        assertThat(projectDeployment.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(projectDeployment.getProjectVersion()).isEqualTo(1);

        verify(projectDeploymentWorkflowService).updateEnabled(PROJECT_DEPLOYMENT_WORKFLOW_ID, true);
        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testSaveWithEnableLeavesAWorkflowThatNeedsAConnectionDisabled() {
        allowSave();

        stubPublishOfNewProject();
        stubDeploymentCreation();

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1", "{\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"}]}",
                    Workflow.Format.JSON));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(new ComponentConnection("slack", 1, "slack_1", "slack", true)));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        verify(projectDeploymentService).create(any(ProjectDeployment.class));
        verify(projectDeploymentWorkflowService, never()).updateEnabled(PROJECT_DEPLOYMENT_WORKFLOW_ID, true);
        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testSaveWithEnableLeavesAWorkflowThatNeedsARequiredInputDisabled() {
        allowSave();

        stubPublishOfNewProject();
        stubDeploymentCreation();

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1", "{\"inputs\":[{\"name\":\"name\",\"type\":\"STRING\",\"required\":true}],\"tasks\":[]}",
                    Workflow.Format.JSON));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        verify(projectDeploymentService).create(any(ProjectDeployment.class));
        verify(projectDeploymentWorkflowService, never()).updateEnabled(PROJECT_DEPLOYMENT_WORKFLOW_ID, true);
        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testSaveWithEnableMovesTheExistingDeploymentToThePublishedVersion() {
        allowSave();

        stubMoveToVersionTwo();

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ArgumentCaptor<ProjectDeployment> projectDeploymentArgumentCaptor =
            ArgumentCaptor.forClass(ProjectDeployment.class);

        verify(projectDeploymentService).update(projectDeploymentArgumentCaptor.capture());

        assertThat(projectDeploymentArgumentCaptor.getValue()
            .getProjectVersion()).isEqualTo(2);

        verify(projectDeploymentService, never()).create(any());
        verify(projectDeploymentWorkflowService).updateEnabled(22L, true);
        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);

        ArgumentCaptor<ProjectDeploymentWorkflow> projectDeploymentWorkflowArgumentCaptor =
            ArgumentCaptor.forClass(ProjectDeploymentWorkflow.class);

        verify(projectDeploymentWorkflowService).update(projectDeploymentWorkflowArgumentCaptor.capture());

        ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = projectDeploymentWorkflowArgumentCaptor.getValue();

        assertThat(carriedProjectDeploymentWorkflow.getId()).isEqualTo(21L);
        assertThat(carriedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo("wf-1");
        assertThat(carriedProjectDeploymentWorkflow.isEnabled()).isTrue();

        Map<String, ?> carriedInputs = carriedProjectDeploymentWorkflow.getInputs();

        assertThat(carriedInputs.get("channel")).isEqualTo("general");

        verify(projectDeploymentWorkflowService, never()).delete(21L);
    }

    @Test
    void testSaveWithEnableLeavesANewWorkflowThatNeedsAConnectionDisabledWhenMoving() {
        allowSave();

        stubMoveToVersionTwo();

        when(workflowService.getWorkflow("wf-2"))
            .thenReturn(
                new Workflow(
                    "wf-2", "{\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"}]}",
                    Workflow.Format.JSON));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(new ComponentConnection("slack", 1, "slack_1", "slack", true)));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        verify(projectDeploymentWorkflowService, never()).updateEnabled(22L, true);
        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testSaveWithEnableCarriesAWorkflowWhoseNewVersionAddsARequiredInputForwardDisabled() {
        allowSave();

        stubMoveToVersionTwo();

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1", "{\"inputs\":[{\"name\":\"name\",\"type\":\"STRING\",\"required\":true}],\"tasks\":[]}",
                    Workflow.Format.JSON));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = captureCarriedProjectDeploymentWorkflow();

        assertThat(carriedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo("wf-1");
        assertThat(carriedProjectDeploymentWorkflow.isEnabled()).isFalse();

        Map<String, ?> carriedInputs = carriedProjectDeploymentWorkflow.getInputs();

        assertThat(carriedInputs.get("channel")).isEqualTo("general");

        verify(projectDeploymentService).updateEnabled(PROJECT_DEPLOYMENT_ID, true);
    }

    @Test
    void testSaveWithEnableKeepsACarriedWorkflowEnabledWhenItsRequiredInputIsAlreadySet() {
        allowSave();

        stubMoveToVersionTwo();

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1",
                    "{\"inputs\":[{\"name\":\"channel\",\"type\":\"STRING\",\"required\":true}],\"tasks\":[]}",
                    Workflow.Format.JSON));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = captureCarriedProjectDeploymentWorkflow();

        assertThat(carriedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo("wf-1");
        assertThat(carriedProjectDeploymentWorkflow.isEnabled()).isTrue();
    }

    @Test
    void testSaveWithEnableCarriesAWorkflowWhoseNewVersionAddsARequiredConnectionForwardDisabled() {
        allowSave();

        stubMoveToVersionTwo();

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1", "{\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"}]}",
                    Workflow.Format.JSON));
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(new ComponentConnection("slack", 1, "slack_1", "slack", true)));

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = captureCarriedProjectDeploymentWorkflow();

        assertThat(carriedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo("wf-1");
        assertThat(carriedProjectDeploymentWorkflow.isEnabled()).isFalse();
    }

    @Test
    void testSaveWithEnableKeepsACarriedWorkflowEnabledWhenItsRequiredConnectionIsAlreadySet() {
        allowSave();

        stubMoveToVersionTwo(List.of(new ProjectDeploymentWorkflowConnection(41L, "slack", "slack_1")));

        when(workflowService.getWorkflow("wf-1"))
            .thenReturn(
                new Workflow(
                    "wf-1", "{\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"}]}",
                    Workflow.Format.JSON));

        ComponentConnection componentConnection = new ComponentConnection("slack", 1, "slack_1", "slack", true);

        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());
        when(componentConnectionFacade.getComponentConnections(any(WorkflowTask.class)))
            .thenReturn(List.of(componentConnection));
        when(componentConnectionFacade.getComponentConnection("wf-1", "slack_1", "slack"))
            .thenReturn(componentConnection);

        Connection connection = new Connection();

        connection.setComponentName("slack");
        connection.setEnvironmentId(Environment.STAGING.ordinal());
        connection.setId(41L);

        when(connectionService.getConnection(41L)).thenReturn(connection);

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes(), Language.JAVASCRIPT, Environment.STAGING, true);

        ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = captureCarriedProjectDeploymentWorkflow();

        assertThat(carriedProjectDeploymentWorkflow.getWorkflowId()).isEqualTo("wf-1");
        assertThat(carriedProjectDeploymentWorkflow.isEnabled()).isTrue();
    }

    @Test
    void testFirstUploadAddsEveryWorkflowToTheDraftAndPublishesIt() {
        allowSave();

        when(projectService.create(any(Project.class))).thenAnswer(invocation -> newProject());

        stubReconcilingCodeWorkflowContainer();

        projectCodeWorkflowFacade.save(WORKSPACE_ID, projectBytes("my-workflow"), Language.JAVASCRIPT);

        verify(codeWorkflowContainerFacade).create(
            eq(PROJECT_NAME), any(), any(), eq(Language.JAVASCRIPT), any(), eq(PlatformType.AUTOMATION),
            eq(Map.of()));
        verify(projectWorkflowService).addWorkflow(PROJECT_ID, 1, "new-my-workflow");

        InOrder inOrder = inOrder(projectWorkflowService, projectFacade);

        inOrder.verify(projectWorkflowService)
            .addWorkflow(PROJECT_ID, 1, "new-my-workflow");
        inOrder.verify(projectFacade)
            .publishProject(PROJECT_ID, null, false, ProjectPublishOptions.DEFAULT);

        verify(projectService, never()).publishProject(anyLong(), any(), anyBoolean());
    }

    @Test
    void testReUploadKeepsWorkflowIdsByNameDropsRemovedWorkflowsAndAddsNewOnes() {
        allowSave();

        Project project = publishedProject(1);

        when(projectService.fetchProject(PROJECT_NAME, WORKSPACE_ID)).thenReturn(Optional.of(project));
        when(projectService.update(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UUID keptWorkflowUuid = UUID.randomUUID();
        UUID removedWorkflowUuid = UUID.randomUUID();

        allowDeployIntoProject();
        stubPublishedProjectCodeWorkflow(
            Map.of("kept-workflow", "published-kept", "removed-workflow", "published-removed"));

        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 1))
            .thenReturn(
                List.of(
                    new ProjectWorkflow(PROJECT_ID, 1, "published-kept", keptWorkflowUuid),
                    new ProjectWorkflow(PROJECT_ID, 1, "published-removed", removedWorkflowUuid)));
        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 2))
            .thenReturn(
                List.of(
                    new ProjectWorkflow(PROJECT_ID, 2, "draft-kept", keptWorkflowUuid),
                    new ProjectWorkflow(PROJECT_ID, 2, "draft-removed", removedWorkflowUuid)));

        stubReconcilingCodeWorkflowContainer();

        projectCodeWorkflowFacade.save(
            WORKSPACE_ID, projectBytes("kept-workflow", "added-workflow"), Language.JAVASCRIPT);

        verify(codeWorkflowContainerFacade).create(
            eq(PROJECT_NAME), any(), any(), eq(Language.JAVASCRIPT), any(), eq(PlatformType.AUTOMATION),
            eq(Map.of("kept-workflow", "draft-kept", "removed-workflow", "draft-removed")));

        verify(projectWorkflowService, times(1)).addWorkflow(anyLong(), anyInt(), anyString());
        verify(projectWorkflowService).addWorkflow(PROJECT_ID, 2, "new-added-workflow");
        verify(projectWorkflowService, never()).update(any(ProjectWorkflow.class));

        verify(projectWorkflowService, times(1)).delete(anyLong(), anyInt(), anyString());
        verify(projectWorkflowService).delete(PROJECT_ID, 2, "draft-removed");
        verify(workflowService).delete("draft-removed");
        verify(workflowService, never()).delete("draft-kept");

        verify(projectFacade).publishProject(PROJECT_ID, null, false, ProjectPublishOptions.DEFAULT);
        verify(projectService, never()).publishProject(anyLong(), any(), anyBoolean());
    }

    @Test
    void testRestoreCodeWorkflowSourceIsAdminOnly() {
        assertThatThrownBy(() -> projectCodeWorkflowFacade.restoreCodeWorkflowSource(PROJECT_ID, 1))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testRestoreCodeWorkflowSourceDraftsThePublishedVersionsSourceUnderTheCurrentProjectName() {
        authenticate(AuthorityConstants.ADMIN);

        Project project = publishedProject(2);

        when(projectService.getProject(PROJECT_ID)).thenReturn(project);

        stubCodeWorkflowSourceContainer(Language.JAVASCRIPT, projectSource("old-name", "restored_workflow"));
        stubReconcilingCodeWorkflowContainer();

        projectCodeWorkflowFacade.restoreCodeWorkflowSource(PROJECT_ID, 1);

        verify(projectCodeWorkflowService).fetchPublishedProjectCodeWorkflow(PROJECT_ID, 2);
        verify(codeWorkflowContainerFacade).create(
            eq(PROJECT_NAME), any(), argThat(workflowDefinitions -> workflowDefinitions.size() == 1),
            eq(Language.JAVASCRIPT), argThat(bytes -> declaresProjectName(bytes, PROJECT_NAME)),
            eq(PlatformType.AUTOMATION), any());
        verify(projectWorkflowService).addWorkflow(PROJECT_ID, 3, "new-restored_workflow");
    }

    @Test
    void testRenameCodeWorkflowSourceRewritesTheDeclaredNameInTheDraft() {
        authenticate(AuthorityConstants.ADMIN);

        Project project = publishedProject(1);

        when(projectService.getProject(PROJECT_ID)).thenReturn(project);

        stubCodeWorkflowSourceContainer(Language.JAVASCRIPT, projectSource("old-name", "my_workflow"));
        stubReconcilingCodeWorkflowContainer();

        projectCodeWorkflowFacade.renameCodeWorkflowSource(PROJECT_ID);

        verify(codeWorkflowContainerFacade).create(
            eq(PROJECT_NAME), any(), any(), eq(Language.JAVASCRIPT),
            argThat(bytes -> declaresProjectName(bytes, PROJECT_NAME)), eq(PlatformType.AUTOMATION), any());
    }

    @Test
    void testRenameCodeWorkflowSourceRejectsAJavaCodeWorkflow() {
        authenticate(AuthorityConstants.ADMIN);

        when(projectService.getProject(PROJECT_ID)).thenReturn(publishedProject(1));

        stubCodeWorkflowSourceContainer(Language.JAVA, "");

        assertThatThrownBy(() -> projectCodeWorkflowFacade.renameCodeWorkflowSource(PROJECT_ID))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("takes its name from its JAR");

        verify(codeWorkflowContainerFacade, never()).create(
            any(), any(), any(), any(), any(), any(), any());
    }

    private void stubCodeWorkflowSourceContainer(Language language, String source) {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(7L);
        when(projectCodeWorkflow.getProjectVersion()).thenReturn(1);

        FileEntry fileEntry = mock(FileEntry.class);

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(language);
        when(codeWorkflowContainer.getWorkflowNameIds()).thenReturn(Map.of());
        when(codeWorkflowContainer.getWorkflows()).thenReturn(fileEntry);

        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(PROJECT_ID))
            .thenReturn(Optional.of(projectCodeWorkflow));
        when(projectCodeWorkflowService.getProjectCodeWorkflow(PROJECT_ID)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.fetchPublishedProjectCodeWorkflow(PROJECT_ID, 2))
            .thenReturn(Optional.of(projectCodeWorkflow));
        when(codeWorkflowContainerService.getCodeWorkflowContainer(7L)).thenReturn(codeWorkflowContainer);
        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(fileEntry)).thenReturn(source);
    }

    private static String projectSource(String projectName, String workflowName) {
        return "({name: \"" + projectName + "\", version: \"1\", workflows: [{name: \"" + workflowName
            + "\", label: \"" + workflowName + "\", tasks: [{name: \"my_task\", label: \"My Task\", "
            + "perform: function(input, context) { return \"hello\"; }}]}]})";
    }

    private static boolean declaresProjectName(byte[] bytes, String projectName) {
        String source = new String(bytes, StandardCharsets.UTF_8);

        return source.startsWith("({name: \"" + projectName + "\"");
    }

    private ProjectDeploymentWorkflow captureCarriedProjectDeploymentWorkflow() {
        ArgumentCaptor<ProjectDeploymentWorkflow> projectDeploymentWorkflowArgumentCaptor =
            ArgumentCaptor.forClass(ProjectDeploymentWorkflow.class);

        verify(projectDeploymentWorkflowService).update(projectDeploymentWorkflowArgumentCaptor.capture());

        return projectDeploymentWorkflowArgumentCaptor.getValue();
    }

    private ProjectDeployment existingProjectDeployment() {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.STAGING);
        projectDeployment.setId(PROJECT_DEPLOYMENT_ID);
        projectDeployment.setName(PROJECT_NAME);
        projectDeployment.setProjectId(PROJECT_ID);
        projectDeployment.setProjectVersion(1);

        return projectDeployment;
    }

    private static Project newProject() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setName(PROJECT_NAME);

        return project;
    }

    private static byte[] projectBytes() {
        return ("({name: \"" + PROJECT_NAME + "\", version: \"1\", workflows: [{name: \"my-workflow\", "
            + "label: \"My Workflow\", tasks: [{name: \"my-task\", label: \"My Task\", "
            + "perform: function() { return \"hello\"; }}]}]})").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] projectBytes(String... workflowNames) {
        String workflows = Arrays.stream(workflowNames)
            .map(workflowName -> "{name: \"" + workflowName + "\", label: \"" + workflowName + "\", tasks: [{name: "
                + "\"my-task\", label: \"My Task\", perform: function() { return \"hello\"; }}]}")
            .collect(Collectors.joining(", "));

        return ("({name: \"" + PROJECT_NAME + "\", version: \"1\", workflows: [" + workflows + "]})")
            .getBytes(StandardCharsets.UTF_8);
    }

    private static ProjectDeploymentWorkflow projectDeploymentWorkflow(long id, String workflowId, boolean enabled) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(List.of());
        projectDeploymentWorkflow.setEnabled(enabled);
        projectDeploymentWorkflow.setId(id);
        projectDeploymentWorkflow.setInputs(Map.of());
        projectDeploymentWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
        projectDeploymentWorkflow.setWorkflowId(workflowId);

        return projectDeploymentWorkflow;
    }

    private static Project publishedProject(int publishedVersions) {
        Project project = newProject();

        for (int index = 0; index < publishedVersions; index++) {
            project.publish(null);
        }

        return project;
    }

    private void stubCodeWorkflowContainer() {
        stubReconcilingCodeWorkflowContainer();

        when(workflowService.getWorkflow(anyString()))
            .thenAnswer(invocation -> new Workflow(invocation.getArgument(0), "{\"tasks\":[]}", Workflow.Format.JSON));
        when(environmentService.getEnvironment(anyLong())).thenCallRealMethod();
        when(permissionService.hasResourceScope(any(), eq("Project"), eq("PROJECT_PUBLISH"))).thenReturn(true);
    }

    private void allowDeployIntoProject() {
        when(permissionService.hasResourceScope(any(), eq("Project"), eq("WORKFLOW_EDIT"))).thenReturn(true);
        when(permissionService.hasResourceScope(any(), eq("Project"), eq("PROJECT_PUBLISH"))).thenReturn(true);
    }

    private void stubPublishedProjectCodeWorkflow(Map<String, String> publishedWorkflowNameIds) {
        ProjectCodeWorkflow publishedProjectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(publishedProjectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(7L);
        when(publishedProjectCodeWorkflow.getProjectVersion()).thenReturn(1);

        CodeWorkflowContainer publishedCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(publishedCodeWorkflowContainer.getWorkflowNameIds()).thenReturn(publishedWorkflowNameIds);

        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(PROJECT_ID))
            .thenReturn(Optional.of(publishedProjectCodeWorkflow));
        when(projectCodeWorkflowService.fetchPublishedProjectCodeWorkflow(PROJECT_ID, 2))
            .thenReturn(Optional.of(publishedProjectCodeWorkflow));
        when(codeWorkflowContainerService.getCodeWorkflowContainer(7L)).thenReturn(publishedCodeWorkflowContainer);
    }

    private void stubReconcilingCodeWorkflowContainer() {
        when(codeWorkflowContainerFacade.create(
            eq(PROJECT_NAME), any(), any(), eq(Language.JAVASCRIPT), any(), eq(PlatformType.AUTOMATION), any()))
                .thenAnswer(invocation -> reconcile(invocation.getArgument(2), invocation.getArgument(6)));
        when(codeWorkflowContainerFacade.create(
            eq(PROJECT_NAME), any(), any(), eq(Language.JAVASCRIPT), any(), eq(PlatformType.AUTOMATION)))
                .thenAnswer(invocation -> {
                    CodeWorkflowReconciliation reconciliation = reconcile(invocation.getArgument(2), Map.of());

                    return reconciliation.codeWorkflowContainer();
                });
    }

    private static CodeWorkflowReconciliation reconcile(
        List<? extends WorkflowDefinition> workflowDefinitions, Map<String, String> reusableWorkflowNameIds) {

        Set<String> workflowNames = workflowDefinitions.stream()
            .map(WorkflowDefinition::getName)
            .collect(Collectors.toSet());

        Map<String, String> addedWorkflowNameIds = workflowNames.stream()
            .filter(workflowName -> !reusableWorkflowNameIds.containsKey(workflowName))
            .collect(Collectors.toMap(Function.identity(), workflowName -> "new-" + workflowName));

        Map<String, String> removedWorkflowNameIds = reusableWorkflowNameIds.entrySet()
            .stream()
            .filter(entry -> !workflowNames.contains(entry.getKey()))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        Map<String, String> workflowNameIds = workflowNames.stream()
            .collect(Collectors.toMap(Function.identity(),
                workflowName -> reusableWorkflowNameIds.getOrDefault(workflowName, "new-" + workflowName)));

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getWorkflowNameIds()).thenReturn(workflowNameIds);

        return new CodeWorkflowReconciliation(codeWorkflowContainer, addedWorkflowNameIds, removedWorkflowNameIds);
    }

    private void stubDeploymentCreation() {
        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 1))
            .thenReturn(List.of(new ProjectWorkflow(PROJECT_ID, 1, "wf-1", UUID.randomUUID())));
        when(projectDeploymentService.create(any(ProjectDeployment.class)))
            .thenAnswer(invocation -> {
                ProjectDeployment projectDeployment = invocation.getArgument(0);

                projectDeployment.setId(PROJECT_DEPLOYMENT_ID);

                return projectDeployment;
            });
        when(projectDeploymentService.getProjectDeployment(PROJECT_DEPLOYMENT_ID))
            .thenAnswer(invocation -> existingProjectDeployment());
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, "wf-1"))
            .thenReturn(projectDeploymentWorkflow(PROJECT_DEPLOYMENT_WORKFLOW_ID, "wf-1", false));
    }

    private void stubMoveToVersionTwo() {
        stubMoveToVersionTwo(List.of());
    }

    private void stubMoveToVersionTwo(List<ProjectDeploymentWorkflowConnection> carriedConnections) {
        Project project = newProject();

        project.publish(null);

        when(projectService.fetchProject(PROJECT_NAME, WORKSPACE_ID)).thenReturn(Optional.of(project));
        when(projectService.update(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(projectService.getProject(PROJECT_ID)).thenAnswer(invocation -> publishedProject(2));

        stubCodeWorkflowContainer();
        allowDeployIntoProject();
        stubPublishedProjectCodeWorkflow(Map.of());

        UUID carriedWorkflowUuid = UUID.randomUUID();

        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID))
            .thenReturn(
                List.of(
                    new ProjectWorkflow(PROJECT_ID, 1, "wf-old", carriedWorkflowUuid),
                    new ProjectWorkflow(PROJECT_ID, 2, "wf-1", carriedWorkflowUuid),
                    new ProjectWorkflow(PROJECT_ID, 2, "wf-2", UUID.randomUUID())));
        when(projectWorkflowService.getProjectWorkflows(PROJECT_ID, 2))
            .thenReturn(
                List.of(
                    new ProjectWorkflow(PROJECT_ID, 2, "wf-1", carriedWorkflowUuid),
                    new ProjectWorkflow(PROJECT_ID, 2, "wf-2", UUID.randomUUID())));
        when(projectWorkflowService.getProjectWorkflowUuid(PROJECT_DEPLOYMENT_ID, "wf-old"))
            .thenReturn(carriedWorkflowUuid.toString());

        when(projectDeploymentService.fetchProjectDeployment(PROJECT_ID, Environment.STAGING))
            .thenAnswer(invocation -> Optional.of(existingProjectDeployment()));
        when(projectDeploymentService.getProjectDeploymentId(PROJECT_ID, Environment.STAGING))
            .thenReturn(PROJECT_DEPLOYMENT_ID);
        when(projectDeploymentService.getProjectDeployment(PROJECT_DEPLOYMENT_ID))
            .thenAnswer(invocation -> existingProjectDeployment());
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflows(PROJECT_DEPLOYMENT_ID))
            .thenAnswer(invocation -> {
                ProjectDeploymentWorkflow carriedProjectDeploymentWorkflow = projectDeploymentWorkflow(
                    21L, "wf-old", true);

                carriedProjectDeploymentWorkflow.setConnections(carriedConnections);
                carriedProjectDeploymentWorkflow.setInputs(Map.of("channel", "general"));

                return List.of(carriedProjectDeploymentWorkflow);
            });
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, "wf-2"))
            .thenReturn(projectDeploymentWorkflow(22L, "wf-2", false));
    }

    private void stubPublishOfNewProject() {
        when(projectService.create(any(Project.class))).thenAnswer(invocation -> newProject());
        when(projectService.getProject(PROJECT_ID)).thenAnswer(invocation -> publishedProject(1));

        stubCodeWorkflowContainer();
    }

    private void grantWorkspaceScope(String scope, boolean granted) {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", scope)).thenReturn(granted);
    }

    private void allowSave() {
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "PROJECT_CREATE")).thenReturn(true);
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "PROJECT_PUBLISH")).thenReturn(true);
        when(permissionService.hasResourceScope(any(), eq("Project"), eq("DEPLOYMENT_CREATE"))).thenReturn(true);
        when(permissionService.hasResourceScope(any(), eq("ProjectDeployment"), eq("DEPLOYMENT_CREATE")))
            .thenReturn(true);
        when(permissionService.hasResourceScope(any(), eq("ProjectDeployment"), eq("DEPLOYMENT_EDIT")))
            .thenReturn(true);
        when(permissionService.canUseConnectionInWorkflow(anyLong(), anyString(), any())).thenReturn(true);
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

    @Nested
    @NestedTestConfiguration(NestedTestConfiguration.EnclosingConfiguration.OVERRIDE)
    @SpringBootTest(classes = PostgreSQLSourceSaveTest.Config.class, properties = "bytechef.edition=ee")
    @Import(PostgreSQLContainerConfiguration.class)
    @MockitoBean(types = {
        ComponentConnectionFacade.class, ConnectionService.class, EnvironmentService.class, PermissionService.class,
        ProjectDeploymentService.class, ProjectDeploymentWorkflowService.class, ProjectFacade.class,
        ProjectWorkflowService.class, WorkflowService.class
    })
    class PostgreSQLSourceSaveTest {

        @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
        private ApplicationProperties applicationProperties;

        @Autowired
        private ConcurrentSaveProjectCodeWorkflowService concurrentSaveProjectCodeWorkflowService;

        @Autowired
        private WorkspaceRepository workspaceRepository;

        @Test
        void testUpdateSourceRefusesWhenAConcurrentSaveCreatedTheDraftContainerFirst() {
            Project project = createPublishedCodeProject();

            long projectId = project.getId();

            List<ProjectCodeWorkflow> projectCodeWorkflows =
                concurrentSaveProjectCodeWorkflowService.getProjectCodeWorkflows(projectId);

            ProjectCodeWorkflow publishedProjectCodeWorkflow = projectCodeWorkflows.getFirst();

            CodeWorkflowContainer publishedCodeWorkflowContainer =
                codeWorkflowContainerService.getCodeWorkflowContainer(
                    publishedProjectCodeWorkflow.getCodeWorkflowContainerId());

            int version = publishedCodeWorkflowContainer.getVersion();

            concurrentSaveProjectCodeWorkflowService.armConcurrentSave();

            assertThatThrownBy(
                () -> projectCodeWorkflowFacade.updateCodeWorkflowSource(projectId, emptyScript(), version))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "Code workflow project " + projectId + " was modified after version " + version +
                            " was read, so nothing was written. Call getCodeWorkflowSource to read the source " +
                            "again, re-apply your changes to it and retry updateCodeWorkflowSource with the " +
                            "version it returns.")
                    .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                    .isEqualTo(CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT.getErrorKey());

            assertThat(concurrentSaveProjectCodeWorkflowService.getProjectCodeWorkflows(projectId))
                .extracting(ProjectCodeWorkflow::getCodeWorkflowContainerId)
                .containsExactlyInAnyOrder(
                    publishedProjectCodeWorkflow.getCodeWorkflowContainerId(),
                    concurrentSaveProjectCodeWorkflowService.getConcurrentCodeWorkflowContainerId());
        }

        private Project createPublishedCodeProject() {
            Workspace workspace = workspaceRepository.save(new Workspace("Code Workflow Sources"));

            Project project = new Project();

            project.setName(PROJECT_NAME);
            project.setWorkspaceId(workspace.getId());

            project = projectService.create(project);

            CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerFacade.create(
                PROJECT_NAME, "1", List.of(), Language.JAVASCRIPT, emptyScript().getBytes(StandardCharsets.UTF_8),
                PlatformType.AUTOMATION);

            concurrentSaveProjectCodeWorkflowService.create(codeWorkflowContainer, project);

            projectService.publishProject(project.getId(), "first release", false);

            return projectService.getProject(project.getId());
        }

        private static String emptyScript() {
            return "({name: \"" + PROJECT_NAME + "\", version: \"1\", workflows: []})";
        }

        static class ConcurrentSaveProjectCodeWorkflowService extends ProjectCodeWorkflowServiceImpl {

            private final CodeWorkflowContainerService codeWorkflowContainerService;
            private final TransactionTemplate requiresNewTransactionTemplate;
            private volatile boolean concurrentSaveArmed;
            private volatile Long concurrentCodeWorkflowContainerId;

            @SuppressFBWarnings("EI")
            ConcurrentSaveProjectCodeWorkflowService(
                ProjectCodeWorkflowRepository projectCodeWorkflowRepository,
                CodeWorkflowContainerService codeWorkflowContainerService,
                PlatformTransactionManager platformTransactionManager) {

                super(projectCodeWorkflowRepository);

                this.codeWorkflowContainerService = codeWorkflowContainerService;

                TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

                transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

                this.requiresNewTransactionTemplate = transactionTemplate;
            }

            public void armConcurrentSave() {
                concurrentSaveArmed = true;
            }

            @Override
            public ProjectCodeWorkflow create(CodeWorkflowContainer codeWorkflowContainer, Project project) {
                if (concurrentSaveArmed) {
                    concurrentSaveArmed = false;

                    requiresNewTransactionTemplate.executeWithoutResult(status -> commitConcurrentDraft(project));
                }

                return super.create(codeWorkflowContainer, project);
            }

            public Long getConcurrentCodeWorkflowContainerId() {
                return concurrentCodeWorkflowContainerId;
            }

            private void commitConcurrentDraft(Project project) {
                CodeWorkflowContainer concurrentCodeWorkflowContainer = new CodeWorkflowContainer(UUID.randomUUID());

                concurrentCodeWorkflowContainer.setExternalVersion("1");
                concurrentCodeWorkflowContainer.setLanguage(Language.JAVASCRIPT);
                concurrentCodeWorkflowContainer.setName(PROJECT_NAME);
                concurrentCodeWorkflowContainer.setWorkflows(
                    new FileEntry("concurrent.js", "file:///code_workflows/concurrent.js"));

                concurrentCodeWorkflowContainer = codeWorkflowContainerService.create(concurrentCodeWorkflowContainer);

                concurrentCodeWorkflowContainerId = concurrentCodeWorkflowContainer.getId();

                super.create(concurrentCodeWorkflowContainer, project);
            }
        }

        @EnableAutoConfiguration
        @Import({
            EmbeddedOwnerContributorsTestConfiguration.class, LiquibaseConfiguration.class, ProjectCallback.class,
            Config.PostgreSQLSourceSaveJdbcConfiguration.class
        })
        static class Config {

            @Bean
            CodeWorkflowContainerFacade codeWorkflowContainerFacade(
                CodeWorkflowContainerService codeWorkflowContainerService,
                CodeWorkflowFileStorage codeWorkflowFileStorage,
                ObjectProvider<ComponentDefinitionService> componentDefinitionServiceProvider,
                ObjectMapper objectMapper, WorkflowService workflowService) {

                return new CodeWorkflowContainerFacadeImpl(
                    codeWorkflowContainerService, codeWorkflowFileStorage, componentDefinitionServiceProvider,
                    objectMapper, workflowService);
            }

            @Bean
            CodeWorkflowContainerService codeWorkflowContainerService(
                CodeWorkflowContainerRepository codeWorkflowContainerRepository) {

                return new CodeWorkflowContainerServiceImpl(codeWorkflowContainerRepository);
            }

            @Bean
            CodeWorkflowFileStorage codeWorkflowFileStorage(FileStorageService fileStorageService) {
                return new CodeWorkflowFileStorageImpl(fileStorageService);
            }

            @Bean
            Encryption encryption() {
                return mock(Encryption.class);
            }

            @Bean
            FileStorageService fileStorageService() throws IOException {
                return new FilesystemFileStorageService(
                    String.valueOf(Files.createTempDirectory("project-code-workflow-facade-int-test")));
            }

            @Bean
            ConcurrentSaveProjectCodeWorkflowService projectCodeWorkflowService(
                ProjectCodeWorkflowRepository projectCodeWorkflowRepository,
                CodeWorkflowContainerService codeWorkflowContainerService,
                PlatformTransactionManager platformTransactionManager) {

                return new ConcurrentSaveProjectCodeWorkflowService(
                    projectCodeWorkflowRepository, codeWorkflowContainerService, platformTransactionManager);
            }

            @Bean
            ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade(
                CodeWorkflowContainerFacade codeWorkflowContainerFacade,
                CodeWorkflowContainerService codeWorkflowContainerService,
                ProjectCodeWorkflowService projectCodeWorkflowService, ProjectWorkflowService projectWorkflowService,
                WorkflowService workflowService) {

                return new ProjectCodeWorkflowDraftFacadeImpl(
                    codeWorkflowContainerFacade, codeWorkflowContainerService, projectCodeWorkflowService,
                    projectWorkflowService, workflowService, List.of());
            }

            @Bean
            ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade(
                ApplicationProperties applicationProperties,
                CodeWorkflowContainerService codeWorkflowContainerService,
                CodeWorkflowFileStorage codeWorkflowFileStorage, ComponentConnectionFacade componentConnectionFacade,
                PermissionService permissionService, ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade,
                ProjectCodeWorkflowService projectCodeWorkflowService,
                ProjectDeploymentService projectDeploymentService,
                ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectFacade projectFacade,
                ProjectService projectService, ProjectWorkflowService projectWorkflowService,
                WorkflowService workflowService) {

                return new ProjectCodeWorkflowFacadeImpl(
                    applicationProperties, mock(CacheManager.class), projectService, projectWorkflowService,
                    projectFacade, projectCodeWorkflowService, codeWorkflowContainerService, codeWorkflowFileStorage,
                    projectCodeWorkflowDraftFacade, mock(TagService.class), mock(ProjectDeploymentFacade.class),
                    projectDeploymentService, projectDeploymentWorkflowService, componentConnectionFacade,
                    workflowService, mock(ProjectOwnershipService.class), permissionService);
            }

            @Bean
            ProjectService projectService(ApplicationContext applicationContext, ProjectRepository projectRepository) {
                return new ProjectServiceImpl(
                    applicationContext, projectRepository,
                    new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy())));
            }

            @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
            static class PostgreSQLSourceSaveJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

                private final ObjectMapper objectMapper;

                @SuppressFBWarnings("EI2")
                PostgreSQLSourceSaveJdbcConfiguration(ObjectMapper objectMapper) {
                    this.objectMapper = objectMapper;
                }

                @Override
                protected List<?> userConverters() {
                    return List.of(
                        new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                        new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
                }
            }
        }
    }

    @SpringBootConfiguration
    @EnableMethodSecurity(proxyTargetClass = true)
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        ProjectCodeWorkflowDraftFacadeImpl.class, ProjectCodeWorkflowFacadeImpl.class,
        ProjectDeploymentFacadeImpl.class
    })
    static class Config {

        @Bean("permissionService")
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}
