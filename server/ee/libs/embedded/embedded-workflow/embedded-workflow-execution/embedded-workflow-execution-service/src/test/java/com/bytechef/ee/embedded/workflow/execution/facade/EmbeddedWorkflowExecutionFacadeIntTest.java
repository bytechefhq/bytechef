/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.automation.configuration.service.ConnectedUserWorkflowCopyResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacadeImpl;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver;
import com.bytechef.ee.embedded.workflow.execution.config.EmbeddedWorkflowExecutionIntTestConfiguration;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.EmbeddedWorkflowExecutionDTO.Source;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionRowDTO.Kind;
import com.bytechef.platform.workflow.execution.dto.WorkflowExecutionScopeDTO;
import com.bytechef.platform.workflow.execution.repository.WorkflowExecutionRowRepositoryImpl;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowService;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowServiceImpl;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedWorkflowExecutionFacadeIntTest {

    private static Long getId(EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO) {
        if (embeddedWorkflowExecutionDTO.source() == Source.AUTOMATION) {
            return Objects.requireNonNull(embeddedWorkflowExecutionDTO.automationExecution())
                .id();
        }

        return Objects.requireNonNull(embeddedWorkflowExecutionDTO.integrationWorkflowExecution())
            .id();
    }

    /**
     * Runs both execution facades with method security on, for a caller who is not a tenant admin. Every collaborator
     * of the two facades is mocked.
     */
    @Nested
    @SpringBootTest(classes = MethodSecurityIntTest.Config.class, properties = "bytechef.edition=ee")
    @MockitoBean(types = {
        ComponentDefinitionService.class, ConnectedUserWorkflowCopyResolver.class, ContextService.class,
        Evaluator.class, IntegrationWorkflowFacade.class, ProjectFacade.class, ProjectOwnershipService.class,
        TaskDispatcherDefinitionService.class, TaskExecutionService.class, TaskFileStorage.class,
        TriggerExecutionService.class, TriggerFileStorage.class
    })
    class MethodSecurityIntTest {

        private static final long CONNECTED_USER_ID = 7L;
        private static final long ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
        private static final String EXTERNAL_USER_ID = "user-1";
        private static final long JOB_ID = 1L;
        private static final long PRINCIPAL_ID = 500L;
        private static final String WORKFLOW_ID = "workflow-1";

        @MockitoBean
        private ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;

        @MockitoBean
        private ConnectedUserService connectedUserService;

        @Autowired
        private EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

        @MockitoBean
        private EnvironmentService environmentService;

        @MockitoBean
        private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

        @MockitoBean
        private IntegrationInstanceService integrationInstanceService;

        @MockitoBean
        private IntegrationService integrationService;

        @Autowired
        private IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;

        @MockitoBean
        private IntegrationWorkflowService integrationWorkflowService;

        @MockitoBean
        private JobService jobService;

        @Autowired
        private PermissionService permissionService;

        @MockitoBean
        private PrincipalJobService principalJobService;

        @MockitoBean
        private ProjectDeploymentService projectDeploymentService;

        @MockitoBean
        private ProjectService projectService;

        @MockitoBean
        private ProjectWorkflowService projectWorkflowService;

        @MockitoBean
        private WorkflowExecutionRowService workflowExecutionRowService;

        @MockitoBean
        private WorkflowService workflowService;

        @BeforeEach
        void beforeEach() {
            reset(permissionService);

            when(permissionService.isTenantAdmin()).thenReturn(false);

            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        EXTERNAL_USER_ID, "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

            ConnectedUser connectedUser = mock(ConnectedUser.class);

            when(connectedUser.getId()).thenReturn(CONNECTED_USER_ID);
            when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
                .thenReturn(Optional.of(connectedUser));
            when(environmentService.getEnvironment(ENVIRONMENT_ID)).thenReturn(Environment.DEVELOPMENT);

            Job job = new Job();

            job.setId(JOB_ID);
            job.setStatus(Job.Status.COMPLETED);
            job.setWorkflowId(WORKFLOW_ID);

            when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
            when(jobService.getJob(JOB_ID)).thenReturn(job);
            when(jobService.getJobs(List.of(JOB_ID))).thenReturn(List.of(job));

            Workflow workflow = mock(Workflow.class);

            when(workflow.getId()).thenReturn(WORKFLOW_ID);
            when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);
            when(workflowService.getWorkflows(List.of(WORKFLOW_ID))).thenReturn(List.of(workflow));
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testTheAdminReadOfTheIntegrationFacadeIsDenied() {
            assertThatThrownBy(() -> integrationWorkflowExecutionFacade.getWorkflowExecution(JOB_ID))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testConnectedUserReadsAnIntegrationRun() {
            stubIntegrationRun();

            EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecution(EXTERNAL_USER_ID, ENVIRONMENT_ID, JOB_ID);

            assertThat(embeddedWorkflowExecutionDTO.source()).isEqualTo(Source.INTEGRATION);
            assertThat(getId(embeddedWorkflowExecutionDTO)).isEqualTo(JOB_ID);
        }

        @Test
        void testConnectedUserReadsAnAutomationRun() {
            stubAutomationRun();

            EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecution(EXTERNAL_USER_ID, ENVIRONMENT_ID, JOB_ID);

            assertThat(embeddedWorkflowExecutionDTO.source()).isEqualTo(Source.AUTOMATION);
            assertThat(getId(embeddedWorkflowExecutionDTO)).isEqualTo(JOB_ID);
        }

        @Test
        void testConnectedUserListsIntegrationRuns() {
            stubIntegrationRun();

            assertThat(getWorkflowExecutions(Source.INTEGRATION))
                .extracting(EmbeddedWorkflowExecutionDTO::source, EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(tuple(Source.INTEGRATION, JOB_ID));
        }

        @Test
        void testConnectedUserListsAutomationRuns() {
            stubAutomationRun();

            assertThat(getWorkflowExecutions(Source.AUTOMATION))
                .extracting(EmbeddedWorkflowExecutionDTO::source, EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(tuple(Source.AUTOMATION, JOB_ID));
        }

        private List<EmbeddedWorkflowExecutionDTO> getWorkflowExecutions(Source source) {
            Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecutions(
                    EXTERNAL_USER_ID, ENVIRONMENT_ID, source, null, null, null, null, 0);

            return page.getContent();
        }

        private void stubAutomationRun() {
            Project project = new Project();

            project.setId(1L);

            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnvironment(Environment.DEVELOPMENT);
            projectDeployment.setId(PRINCIPAL_ID);
            projectDeployment.setProjectId(1L);
            projectDeployment.setProjectVersion(1);

            when(connectedUserProjectDeploymentResolver.getConnectedUserIds(anyCollection()))
                .thenReturn(Map.of(PRINCIPAL_ID, CONNECTED_USER_ID));
            when(connectedUserProjectDeploymentResolver.getProjectDeploymentIds(CONNECTED_USER_ID))
                .thenReturn(List.of(PRINCIPAL_ID));
            when(principalJobService.fetchJobPrincipalId(JOB_ID, PlatformType.AUTOMATION))
                .thenReturn(Optional.of(PRINCIPAL_ID));
            when(projectDeploymentService.fetchProjectDeployment(PRINCIPAL_ID))
                .thenReturn(Optional.of(projectDeployment));
            when(projectDeploymentService.getProjectDeployment(PRINCIPAL_ID)).thenReturn(projectDeployment);
            when(projectDeploymentService.getProjectDeployments(List.of(PRINCIPAL_ID)))
                .thenReturn(List.of(projectDeployment));
            when(projectService.getProjects()).thenReturn(List.of(project));
            when(projectService.getWorkflowProject(WORKFLOW_ID)).thenReturn(project);
            when(projectWorkflowService.getProjectWorkflows(List.of(1L)))
                .thenReturn(List.of(new ProjectWorkflow(1L, 1, WORKFLOW_ID, UUID.randomUUID())));
            when(
                workflowExecutionRowService.getWorkflowExecutionRows(
                    any(), any(), any(), anyList(), anyBoolean(), anyInt()))
                        .thenReturn(new PageImpl<>(List.of(new WorkflowExecutionRowDTO(Kind.JOB, JOB_ID))));
        }

        private void stubIntegrationRun() {
            Integration integration = new Integration();

            integration.setId(1L);

            IntegrationInstance integrationInstance = new IntegrationInstance();

            integrationInstance.setConnectedUserId(CONNECTED_USER_ID);
            integrationInstance.setId(PRINCIPAL_ID);
            integrationInstance.setIntegrationInstanceConfigurationId(2L);

            IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

            integrationInstanceConfiguration.setId(2L);
            integrationInstanceConfiguration.setIntegrationId(1L);

            IntegrationWorkflow integrationWorkflow = new IntegrationWorkflow(1L, 1, WORKFLOW_ID, UUID.randomUUID());

            when(integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(2L))
                .thenReturn(integrationInstanceConfiguration);
            when(integrationInstanceService.getConnectedUserIntegrationInstances(
                CONNECTED_USER_ID, Environment.DEVELOPMENT))
                    .thenReturn(List.of(integrationInstance));
            when(integrationInstanceService.getIntegrationInstance(PRINCIPAL_ID)).thenReturn(integrationInstance);
            when(integrationInstanceService.getIntegrationInstances(List.of(PRINCIPAL_ID)))
                .thenReturn(List.of(integrationInstance));
            when(integrationService.getIntegrations()).thenReturn(List.of(integration));
            when(integrationService.getWorkflowIntegration(WORKFLOW_ID)).thenReturn(integration);
            when(integrationWorkflowService.getIntegrationWorkflows()).thenReturn(List.of(integrationWorkflow));
            when(integrationWorkflowService.getIntegrationWorkflows(List.of(1L)))
                .thenReturn(List.of(integrationWorkflow));
            when(principalJobService.fetchJobPrincipalId(JOB_ID, PlatformType.EMBEDDED))
                .thenReturn(Optional.of(PRINCIPAL_ID));
            when(principalJobService.getJobPrincipalId(JOB_ID, PlatformType.EMBEDDED)).thenReturn(PRINCIPAL_ID);
            when(
                principalJobService.getJobIds(
                    any(), any(), any(), anyList(), any(), anyList(), anyBoolean(), anyInt()))
                        .thenReturn(new PageImpl<>(List.of(JOB_ID)));
        }

        @SpringBootConfiguration
        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        @Import({
            ConnectedUserJobResolver.class, EmbeddedWorkflowExecutionFacadeImpl.class,
            IntegrationWorkflowExecutionFacadeImpl.class, ProjectWorkflowExecutionFacadeImpl.class
        })
        static class Config {

            @Bean("permissionService")
            PermissionService permissionService() {
                return mock(PermissionService.class);
            }
        }
    }

    /**
     * Runs the facade over the real embedded, job and principal job services backed by PostgreSQL. The automation
     * execution facade and the automation deployment lookups stay mocked.
     */
    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @SpringBootTest(
        classes = {
            ConnectedUserJobResolver.class, EmbeddedWorkflowExecutionIntTestConfiguration.class,
            EmbeddedWorkflowExecutionFacadeImpl.class, IntegrationWorkflowExecutionFacadeImpl.class,
            WorkflowExecutionRowRepositoryImpl.class, WorkflowExecutionRowServiceImpl.class
        },
        properties = {
            "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
            "spring.liquibase.contexts=configuration,execution,user"
        })
    @Import(PostgreSQLContainerConfiguration.class)
    class PersistenceIntTest {

        private static final long AUTOMATION_PROJECT_DEPLOYMENT_ID = 500L;
        private static final Instant NOW = Instant.parse("2026-03-10T12:00:00Z");

        @MockitoBean
        private ComponentDefinitionService componentDefinitionService;

        @MockitoBean
        private ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver;

        @Autowired
        private ConnectedUserService connectedUserService;

        @Autowired
        private EmbeddedWorkflowExecutionFacade embeddedWorkflowExecutionFacade;

        @Autowired
        private IntegrationInstanceConfigurationService integrationInstanceConfigurationService;

        @Autowired
        private IntegrationInstanceService integrationInstanceService;

        @Autowired
        private IntegrationService integrationService;

        @MockitoSpyBean
        private IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade;

        @MockitoBean
        private IntegrationWorkflowFacade integrationWorkflowFacade;

        @Autowired
        private IntegrationWorkflowRepository integrationWorkflowRepository;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private JobService jobService;

        @Autowired
        private PrincipalJobService principalJobService;

        @MockitoBean
        private ProjectDeploymentService projectDeploymentService;

        @MockitoBean
        private ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade;

        @MockitoBean
        private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

        @MockitoSpyBean
        private TaskExecutionService taskExecutionService;

        @Autowired
        private TriggerExecutionService triggerExecutionService;

        @Autowired
        private WorkflowService workflowService;

        @BeforeEach
        void beforeEach() {
            ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

            when(componentDefinition.getTitle()).thenReturn("Title");
            when(componentDefinitionService.hasComponentDefinition(anyString(), any())).thenReturn(true);
            when(componentDefinitionService.getComponentDefinition(anyString(), any())).thenReturn(componentDefinition);
            when(projectWorkflowExecutionFacade.getWorkflowExecutions(anyList())).thenAnswer(invocation -> {
                List<WorkflowExecutionRowDTO> workflowExecutionRowDTOs = invocation.getArgument(0);

                return workflowExecutionRowDTOs.stream()
                    .map(PersistenceIntTest::createAutomationExecutionDTO)
                    .toList();
            });
        }

        @AfterEach
        void afterEach() {
            jdbcTemplate.update("DELETE FROM principal_job");
            jdbcTemplate.update("UPDATE job SET parent_task_execution_id = NULL");
            jdbcTemplate.update("DELETE FROM task_execution");
            jdbcTemplate.update("DELETE FROM job");
            jdbcTemplate.update("DELETE FROM trigger_execution");
            jdbcTemplate.update("DELETE FROM integration_instance");
            jdbcTemplate.update("DELETE FROM integration_instance_configuration");
            jdbcTemplate.update("DELETE FROM integration_workflow");
            jdbcTemplate.update("DELETE FROM integration_version");
            jdbcTemplate.update("DELETE FROM integration");
            jdbcTemplate.update("DELETE FROM connected_user");
            jdbcTemplate.update("DELETE FROM workflow");
        }

        @Test
        void testGetWorkflowExecutionsPagesIntegrationAndAutomationRunsTogetherNewestFirst() {
            IntegrationInstance integrationInstance = createIntegrationInstance();
            String integrationWorkflowId = getIntegrationWorkflowId(integrationInstance);
            String automationId = createWorkflowId();

            Job newestIntegrationJob = createJob(
                integrationWorkflowId, NOW.minus(1, ChronoUnit.HOURS), integrationInstance.getId(),
                PlatformType.EMBEDDED);
            Job automationJob = createJob(
                automationId, NOW.minus(2, ChronoUnit.HOURS), AUTOMATION_PROJECT_DEPLOYMENT_ID,
                PlatformType.AUTOMATION);
            Job oldestIntegrationJob = createJob(
                integrationWorkflowId, NOW.minus(3, ChronoUnit.HOURS), integrationInstance.getId(),
                PlatformType.EMBEDDED);

            stubAutomationScope(automationId);

            Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade.getWorkflowExecutions(
                (long) Environment.DEVELOPMENT.ordinal(), null, null, null, null, 1L, 0);

            assertThat(page.getContent())
                .extracting(EmbeddedWorkflowExecutionDTO::source, EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(
                    tuple(Source.INTEGRATION, newestIntegrationJob.getId()),
                    tuple(Source.AUTOMATION, automationJob.getId()),
                    tuple(Source.INTEGRATION, oldestIntegrationJob.getId()));
            assertThat(page.getTotalElements()).isEqualTo(3);

            verify(projectWorkflowExecutionFacade).getWorkflowExecutions(
                List.of(new WorkflowExecutionRowDTO(Kind.JOB, Objects.requireNonNull(automationJob.getId()))));
        }

        @Test
        void testGetWorkflowExecutionsReturnsOnlyIntegrationRunsWithoutAnAutomationScope() {
            IntegrationInstance integrationInstance = createIntegrationInstance();

            Job integrationJob = createJob(
                getIntegrationWorkflowId(integrationInstance), NOW, integrationInstance.getId(), PlatformType.EMBEDDED);

            createJob(createWorkflowId(), NOW, AUTOMATION_PROJECT_DEPLOYMENT_ID, PlatformType.AUTOMATION);

            Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade.getWorkflowExecutions(
                (long) Environment.DEVELOPMENT.ordinal(), null, null, null, null, 1L, 0);

            assertThat(page.getContent())
                .extracting(EmbeddedWorkflowExecutionDTO::source, EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(tuple(Source.INTEGRATION, integrationJob.getId()));
        }

        @Test
        void testGetWorkflowExecutionsReturnsAnEmptyPageWithoutAnyScope() {
            createJob(createWorkflowId(), NOW, AUTOMATION_PROJECT_DEPLOYMENT_ID, PlatformType.AUTOMATION);

            Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade.getWorkflowExecutions(
                (long) Environment.DEVELOPMENT.ordinal(), null, null, null, null, 1L, 0);

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        void testGetWorkflowExecutionsPassesTheConnectedUserToBothScopes() {
            IntegrationInstance integrationInstance = createIntegrationInstance();
            IntegrationInstance otherIntegrationInstance = createIntegrationInstance();

            Job integrationJob = createJob(
                getIntegrationWorkflowId(integrationInstance), NOW, integrationInstance.getId(), PlatformType.EMBEDDED);

            createJob(
                getIntegrationWorkflowId(otherIntegrationInstance), NOW, otherIntegrationInstance.getId(),
                PlatformType.EMBEDDED);

            Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade.getWorkflowExecutions(
                (long) Environment.DEVELOPMENT.ordinal(), null, null, null, integrationInstance.getConnectedUserId(),
                1L,
                0);

            assertThat(page.getContent())
                .extracting(EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(integrationJob.getId());

            verify(projectWorkflowExecutionFacade).getEmbeddedWorkflowExecutionScope(
                (long) Environment.DEVELOPMENT.ordinal(), null, integrationInstance.getConnectedUserId(), 1L);
        }

        @Test
        void testGetConnectedUserWorkflowExecutionReturnsAnIntegrationRun() {
            IntegrationInstance integrationInstance = createIntegrationInstance("user-1");

            Job job = createIntegrationJob(integrationInstance);

            EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecution("user-1", Environment.DEVELOPMENT.ordinal(), getJobId(job));

            assertThat(embeddedWorkflowExecutionDTO.source()).isEqualTo(Source.INTEGRATION);
            assertThat(getId(embeddedWorkflowExecutionDTO)).isEqualTo(job.getId());
        }

        @Test
        void testGetConnectedUserWorkflowExecutionReturnsAnAutomationRun() {
            long connectedUserId = createConnectedUser("user-1", Environment.DEVELOPMENT);

            Job job = createAutomationJob();

            stubProjectDeployment(connectedUserId, Environment.DEVELOPMENT);
            stubAutomationExecution(job);

            EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecution("user-1", Environment.DEVELOPMENT.ordinal(), getJobId(job));

            assertThat(embeddedWorkflowExecutionDTO.source()).isEqualTo(Source.AUTOMATION);
            assertThat(getId(embeddedWorkflowExecutionDTO)).isEqualTo(job.getId());
        }

        @Test
        void testGetConnectedUserWorkflowExecutionReturnsASubflowOfAnAutomationRun() {
            long connectedUserId = createConnectedUser("user-1", Environment.DEVELOPMENT);

            Job subflowJob = createJob(createTaskExecution(createAutomationJob()).getId());

            stubProjectDeployment(connectedUserId, Environment.DEVELOPMENT);
            stubAutomationExecution(subflowJob);

            EmbeddedWorkflowExecutionDTO embeddedWorkflowExecutionDTO = embeddedWorkflowExecutionFacade
                .getConnectedUserWorkflowExecution("user-1", Environment.DEVELOPMENT.ordinal(), getJobId(subflowJob));

            assertThat(getId(embeddedWorkflowExecutionDTO)).isEqualTo(subflowJob.getId());
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAnotherUsersIntegrationRun() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            Job job = createIntegrationJob(createIntegrationInstance("user-2"));

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(job), "belongs to another connected user");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAnotherUsersAutomationRun() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            long otherConnectedUserId = createConnectedUser("user-2", Environment.DEVELOPMENT);

            stubProjectDeployment(otherConnectedUserId, Environment.DEVELOPMENT);

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(createAutomationJob()),
                "does not belong to the connected user");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForTheSameExternalUserIdInAnotherEnvironment() {
            IntegrationInstance integrationInstance = createIntegrationInstance("user-1");

            createConnectedUser("user-1", Environment.PRODUCTION);

            Job integrationJob = createIntegrationJob(integrationInstance);
            Job automationJob = createAutomationJob();

            stubProjectDeployment(integrationInstance.getConnectedUserId(), Environment.DEVELOPMENT);

            assertDenied(
                "user-1", Environment.PRODUCTION, getJobId(integrationJob), "belongs to another connected user");
            assertDenied(
                "user-1", Environment.PRODUCTION, getJobId(automationJob), "belongs to another environment");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForADeploymentInAnotherEnvironment() {
            long connectedUserId = createConnectedUser("user-1", Environment.DEVELOPMENT);

            stubProjectDeployment(connectedUserId, Environment.PRODUCTION);

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(createAutomationJob()),
                "belongs to another environment");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAnUnknownId() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            assertDenied("user-1", Environment.DEVELOPMENT, Long.MAX_VALUE, "it does not exist");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAnUnknownConnectedUser() {
            Job job = createIntegrationJob(createIntegrationInstance("user-1"));

            assertDenied("user-2", Environment.DEVELOPMENT, getJobId(job),
                "the connected user does not exist in the environment");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAJobWithoutAPrincipal() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(createJob(null)),
                "it has no integration instance or project deployment");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForADeploymentWithoutAConnectedUser() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            stubProjectDeployment(null, Environment.DEVELOPMENT);

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(createAutomationJob()),
                "does not belong to the connected user");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForADeletedDeployment() {
            long connectedUserId = createConnectedUser("user-1", Environment.DEVELOPMENT);

            when(connectedUserProjectDeploymentResolver.getConnectedUserIds(anyCollection()))
                .thenReturn(Map.of(AUTOMATION_PROJECT_DEPLOYMENT_ID, connectedUserId));

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(createAutomationJob()), "does not exist");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForADeletedInstance() {
            IntegrationInstance integrationInstance = createIntegrationInstance("user-1");

            Job job = createIntegrationJob(integrationInstance);

            integrationInstanceService.delete(Objects.requireNonNull(integrationInstance.getId()));

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(job), "does not exist");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForAMissingParentJob() {
            IntegrationInstance integrationInstance = createIntegrationInstance("user-1");

            Job job = createIntegrationJob(integrationInstance);

            TaskExecution taskExecution = createTaskExecution(createJob(null));

            job.setParentTaskExecutionId(taskExecution.getId());

            jobService.update(job);

            doReturn(Optional.empty()).when(taskExecutionService)
                .fetchTaskExecution(Objects.requireNonNull(taskExecution.getId()));

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(job), "its chain of parent executions is broken");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionIsDeniedForACyclicParentChain() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            Job job = createJob(null);

            job.setParentTaskExecutionId(createTaskExecution(job).getId());

            jobService.update(job);

            assertDenied("user-1", Environment.DEVELOPMENT, getJobId(job), "its chain of parent executions is cyclic");
        }

        @Test
        void testGetConnectedUserWorkflowExecutionsOfAutomationReturnsNoTriggerRows() {
            long connectedUserId = createConnectedUser("user-1", Environment.DEVELOPMENT);

            String workflowId = createWorkflowId();

            Job job = createJob(
                workflowId, NOW, AUTOMATION_PROJECT_DEPLOYMENT_ID, PlatformType.AUTOMATION, Job.Status.FAILED);

            String workflowExecutionId = createFailedTriggerExecution();

            when(
                projectWorkflowExecutionFacade.getEmbeddedWorkflowExecutionScope(
                    (long) Environment.DEVELOPMENT.ordinal(), Job.Status.FAILED, connectedUserId, 0L))
                        .thenReturn(
                            new WorkflowExecutionScopeDTO(
                                PlatformType.AUTOMATION, List.of(AUTOMATION_PROJECT_DEPLOYMENT_ID), List.of(workflowId),
                                List.of(workflowExecutionId)));

            Page<EmbeddedWorkflowExecutionDTO> page =
                embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    "user-1", Environment.DEVELOPMENT.ordinal(), Source.AUTOMATION, Job.Status.FAILED, null, null, null,
                    0);

            assertThat(page.getContent())
                .extracting(EmbeddedWorkflowExecutionDTO::source, EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .containsExactly(tuple(Source.AUTOMATION, job.getId()));
            assertThat(page.getTotalElements()).isEqualTo(1);

            verify(projectWorkflowExecutionFacade).getWorkflowExecutions(
                List.of(new WorkflowExecutionRowDTO(Kind.JOB, getJobId(job))));
        }

        @Test
        void testGetConnectedUserWorkflowExecutionsOfAutomationReturnsAnEmptyPageForAConfiguration() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            createAutomationJob();

            Page<EmbeddedWorkflowExecutionDTO> page =
                embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    "user-1", Environment.DEVELOPMENT.ordinal(), Source.AUTOMATION, null, null, null, 1L, 0);

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();

            verifyNoInteractions(projectWorkflowExecutionFacade);
        }

        @Test
        void testGetConnectedUserWorkflowExecutionsOfAutomationReturnsAnEmptyPageWithoutAScope() {
            createConnectedUser("user-1", Environment.DEVELOPMENT);

            createAutomationJob();

            Page<EmbeddedWorkflowExecutionDTO> page =
                embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    "user-1", Environment.DEVELOPMENT.ordinal(), Source.AUTOMATION, null, null, null, null, 0);

            assertThat(page.getContent()).isEmpty();
            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        void testGetConnectedUserWorkflowExecutionsOfIntegrationMatchesTheExistingList() {
            IntegrationInstance integrationInstance = createIntegrationInstance("user-1");
            IntegrationInstance otherConfigurationIntegrationInstance = createIntegrationInstance("user-1");

            Job job = createIntegrationJob(integrationInstance);
            Job otherConfigurationJob = createIntegrationJob(otherConfigurationIntegrationInstance);

            createIntegrationJob(createIntegrationInstance("user-2"));

            assertThat(getIntegrationExecutionIds(null)).containsExactlyInAnyOrder(
                job.getId(), otherConfigurationJob.getId());
            assertThat(getIntegrationExecutionIds(integrationInstance.getIntegrationInstanceConfigurationId()))
                .containsExactly(job.getId());
        }

        @Test
        void testGetConnectedUserWorkflowExecutionsReturnsAnEmptyPageForAnUnknownConnectedUser() {
            createIntegrationJob(createIntegrationInstance("user-1"));

            stubAutomationScope(Objects.requireNonNull(createAutomationJob().getWorkflowId()));

            for (Source source : Source.values()) {
                Page<EmbeddedWorkflowExecutionDTO> page = embeddedWorkflowExecutionFacade
                    .getConnectedUserWorkflowExecutions(
                        "user-2", Environment.DEVELOPMENT.ordinal(), source, null, null, null, null, 0);

                assertThat(page.getContent()).isEmpty();
                assertThat(page.getTotalElements()).isZero();
            }
        }

        private void assertDenied(String externalUserId, Environment environment, long id, String cause) {
            assertThatThrownBy(
                () -> embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecution(
                    externalUserId, environment.ordinal(), id))
                        .isExactlyInstanceOf(AccessDeniedException.class)
                        .hasMessageStartingWith("Workflow execution id=%s is refused: ".formatted(id))
                        .hasMessageEndingWith(cause);

            verifyNoInteractions(integrationWorkflowExecutionFacade, projectWorkflowExecutionFacade);
        }

        private List<Long> getIntegrationExecutionIds(Long integrationInstanceConfigurationId) {
            Page<WorkflowExecutionDTO> existingPage =
                integrationWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    "user-1", Environment.DEVELOPMENT.ordinal(), null, null, null, integrationInstanceConfigurationId,
                    0);

            Page<EmbeddedWorkflowExecutionDTO> page =
                embeddedWorkflowExecutionFacade.getConnectedUserWorkflowExecutions(
                    "user-1", Environment.DEVELOPMENT.ordinal(), Source.INTEGRATION, null, null, null,
                    integrationInstanceConfigurationId, 0);

            List<Long> workflowExecutionIds = page.getContent()
                .stream()
                .map(EmbeddedWorkflowExecutionFacadeIntTest::getId)
                .toList();

            assertThat(page.getContent())
                .extracting(EmbeddedWorkflowExecutionDTO::source)
                .containsOnly(Source.INTEGRATION);
            assertThat(workflowExecutionIds).isEqualTo(
                existingPage.getContent()
                    .stream()
                    .map(WorkflowExecutionDTO::id)
                    .toList());
            assertThat(page.getTotalElements()).isEqualTo(existingPage.getTotalElements());
            assertThat(page.getPageable()).isEqualTo(existingPage.getPageable());

            return workflowExecutionIds;
        }

        private static com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO
            createAutomationExecutionDTO(WorkflowExecutionRowDTO workflowExecutionRowDTO) {

            com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO workflowExecutionDTO = mock(
                com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO.class);

            when(workflowExecutionDTO.id()).thenReturn(workflowExecutionRowDTO.id());
            when(workflowExecutionDTO.job()).thenReturn(mock(JobDTO.class));

            return workflowExecutionDTO;
        }

        private static long getJobId(Job job) {
            return Objects.requireNonNull(job.getId());
        }

        private Job createAutomationJob() {
            return createJob(createWorkflowId(), NOW, AUTOMATION_PROJECT_DEPLOYMENT_ID, PlatformType.AUTOMATION);
        }

        private long createConnectedUser(String externalUserId, Environment environment) {
            ConnectedUser connectedUser = connectedUserService.fetchConnectedUser(externalUserId, environment)
                .orElseGet(() -> connectedUserService.createConnectedUser(externalUserId, environment));

            return Objects.requireNonNull(connectedUser.getId());
        }

        private String createFailedTriggerExecution() {
            WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
                PlatformType.AUTOMATION, AUTOMATION_PROJECT_DEPLOYMENT_ID, UUID.randomUUID()
                    .toString(),
                "trigger_1");

            triggerExecutionService.create(
                TriggerExecution.builder()
                    .startDate(NOW)
                    .status(TriggerExecution.Status.FAILED)
                    .workflowExecutionId(workflowExecutionId)
                    .workflowTrigger(new WorkflowTrigger(Map.of("name", "trigger_1", "type", "webhook/v1/newEvent")))
                    .build());

            return workflowExecutionId.toString();
        }

        private IntegrationInstance createIntegrationInstance() {
            return createIntegrationInstance("user-" + UUID.randomUUID());
        }

        private IntegrationInstance createIntegrationInstance(String externalUserId) {
            Integration integration = new Integration();

            integration.setComponentName("slack");
            integration.setName("Slack " + UUID.randomUUID());

            integration = integrationService.create(integration);

            String workflowId = createWorkflowId();

            integrationWorkflowRepository.save(
                new IntegrationWorkflow(Objects.requireNonNull(integration.getId()), 1, workflowId, UUID.randomUUID()));

            List<IntegrationWorkflowDTO> integrationWorkflowDTOs = new ArrayList<>(
                integrationWorkflowFacade.getIntegrationWorkflows());

            IntegrationWorkflowDTO integrationWorkflowDTO = mock(IntegrationWorkflowDTO.class);

            when(integrationWorkflowDTO.getId()).thenReturn(workflowId);

            integrationWorkflowDTOs.add(integrationWorkflowDTO);

            when(integrationWorkflowFacade.getIntegrationWorkflows()).thenReturn(integrationWorkflowDTOs);

            IntegrationInstanceConfiguration integrationInstanceConfiguration = new IntegrationInstanceConfiguration();

            integrationInstanceConfiguration.setConnectionParameters(Map.of());
            integrationInstanceConfiguration.setEnvironment(Environment.DEVELOPMENT);
            integrationInstanceConfiguration.setIntegrationId(integration.getId());
            integrationInstanceConfiguration.setIntegrationVersion(1);
            integrationInstanceConfiguration.setName("Configuration " + UUID.randomUUID());

            integrationInstanceConfiguration = integrationInstanceConfigurationService.create(
                integrationInstanceConfiguration);

            return integrationInstanceService.create(
                createConnectedUser(externalUserId, Environment.DEVELOPMENT), 1L,
                Objects.requireNonNull(integrationInstanceConfiguration.getId()));
        }

        private Job createIntegrationJob(IntegrationInstance integrationInstance) {
            return createJob(
                getIntegrationWorkflowId(integrationInstance), NOW, Objects.requireNonNull(integrationInstance.getId()),
                PlatformType.EMBEDDED);
        }

        private Job createJob(@Nullable Long parentTaskExecutionId) {
            Job job = new Job();

            job.setParentTaskExecutionId(parentTaskExecutionId);
            job.setStatus(Job.Status.COMPLETED);
            job.setWorkflowId(createWorkflowId());

            return jobService.update(job);
        }

        private Job createJob(String workflowId, Instant startDate, long principalId, PlatformType platformType) {
            return createJob(workflowId, startDate, principalId, platformType, Job.Status.COMPLETED);
        }

        private Job createJob(
            String workflowId, Instant startDate, long principalId, PlatformType platformType, Job.Status status) {

            Job job = new Job();

            job.setStartDate(startDate);
            job.setStatus(status);
            job.setWorkflowId(workflowId);

            job = jobService.update(job);

            principalJobService.create(Objects.requireNonNull(job.getId()), principalId, platformType);

            return job;
        }

        private TaskExecution createTaskExecution(Job job) {
            return taskExecutionService.create(
                TaskExecution.builder()
                    .jobId(job.getId())
                    .status(TaskExecution.Status.COMPLETED)
                    .taskNumber(0)
                    .workflowTask(new WorkflowTask(Map.of("name", "subflow_1", "type", "subflow/v1")))
                    .build());
        }

        private String createWorkflowId() {
            Workflow workflow = workflowService.create(
                "{\"label\": \"Workflow\", \"tasks\": []}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

            return Objects.requireNonNull(workflow.getId());
        }

        private String getIntegrationWorkflowId(IntegrationInstance integrationInstance) {
            IntegrationInstanceConfiguration integrationInstanceConfiguration =
                integrationInstanceConfigurationService.getIntegrationInstanceConfiguration(
                    integrationInstance.getIntegrationInstanceConfigurationId());

            return integrationWorkflowRepository
                .findAllByIntegrationId(integrationInstanceConfiguration.getIntegrationId())
                .getFirst()
                .getWorkflowId();
        }

        private void stubAutomationExecution(Job job) {
            com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO workflowExecutionDTO =
                createAutomationExecutionDTO(new WorkflowExecutionRowDTO(Kind.JOB, getJobId(job)));

            when(projectWorkflowExecutionFacade.getWorkflowExecution(getJobId(job), false))
                .thenReturn(workflowExecutionDTO);
        }

        private void stubAutomationScope(String automationId) {
            when(projectWorkflowExecutionFacade.getEmbeddedWorkflowExecutionScope(any(), any(), any(), anyLong()))
                .thenReturn(
                    new WorkflowExecutionScopeDTO(
                        PlatformType.AUTOMATION, List.of(AUTOMATION_PROJECT_DEPLOYMENT_ID), List.of(automationId),
                        List.of()));
        }

        private void stubProjectDeployment(@Nullable Long connectedUserId, Environment environment) {
            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnvironment(environment);
            projectDeployment.setId(AUTOMATION_PROJECT_DEPLOYMENT_ID);

            when(projectDeploymentService.fetchProjectDeployment(AUTOMATION_PROJECT_DEPLOYMENT_ID))
                .thenReturn(Optional.of(projectDeployment));
            when(connectedUserProjectDeploymentResolver.getConnectedUserIds(List.of(AUTOMATION_PROJECT_DEPLOYMENT_ID)))
                .thenReturn(
                    connectedUserId == null ? Map.of() : Map.of(AUTOMATION_PROJECT_DEPLOYMENT_ID, connectedUserId));
        }
    }
}
