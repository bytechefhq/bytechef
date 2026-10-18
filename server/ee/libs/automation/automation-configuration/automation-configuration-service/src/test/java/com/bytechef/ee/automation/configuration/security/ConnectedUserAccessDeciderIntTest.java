/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.callback.ProjectWorkflowCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacadeImpl;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectFacadeImpl;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacadeImpl;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacadeImpl;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ProjectDeploymentEnvironmentResolver;
import com.bytechef.automation.configuration.security.ProjectDeploymentOwnershipResolver;
import com.bytechef.automation.configuration.security.ProjectOwnershipResolver;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentServiceImpl;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreator;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreatorImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacadeImpl;
import com.bytechef.automation.data.table.web.graphql.DataTableGraphQlController;
import com.bytechef.automation.data.table.web.graphql.DataTableGraphQlController.RemoveTableInput;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.config.EeAutomationConfigurationIntTestConfiguration;
import com.bytechef.ee.automation.configuration.security.scope.ApiKeyPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ApiPlatformPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ConnectionPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DataTablePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DeploymentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ExecutionPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.KnowledgeBasePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.McpPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkflowPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkspacePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolverImpl;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacadeImpl;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectWorkflowManager;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserAccessDeciderImpl;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembershipImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceServiceImpl;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserServiceImpl;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationProvider;
import com.bytechef.ee.embedded.security.web.authentication.EmbeddedApiKeyAuthenticationToken;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.config.ResourceVisibilityConfiguration;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Constructor;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserAccessDeciderIntTest {

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        classes = {
            EeAutomationConfigurationIntTestConfiguration.class,
            Ownership.ConnectedUserOwnershipConfiguration.class
        },
        properties = "spring.liquibase.contexts=configuration,user")
    @ActiveProfiles("testint")
    @Import(PostgreSQLContainerConfiguration.class)
    class Ownership {

        private static final long DATA_TABLE_ID = 4242L;
        private static final String DEFINITION = "{\"tasks\":[]}";

        @Autowired
        private ConnectedUserConnectionService connectedUserConnectionService;

        @Autowired
        private ConnectedUserProjectService connectedUserProjectService;

        @Autowired
        private ConnectionFacade connectionFacade;

        @Autowired
        private DataSource dataSource;

        @Autowired
        private DataTableGraphQlController dataTableGraphQlController;

        @Autowired
        private DataTableService dataTableService;

        @Autowired
        private PermissionService permissionService;

        @Autowired
        private ProjectDeploymentFacade projectDeploymentFacade;

        @Autowired
        private ProjectDeploymentRepository projectDeploymentRepository;

        @Autowired
        private ProjectRepository projectRepository;

        @Autowired
        private ProjectWorkflowFacade projectWorkflowFacade;

        @Autowired
        private ProjectWorkflowRepository projectWorkflowRepository;

        @Autowired
        private WorkflowFacade workflowFacade;

        @Autowired
        private WorkflowService workflowService;

        @Autowired
        private WorkspaceConnectionFacade workspaceConnectionFacade;

        private ConnectedUserFixture alice;
        private ConnectedUserFixture bob;
        private long otherWorkspaceProjectId;

        @BeforeEach
        void seedConnectedUsersAndAWorkspaceMembersProject() {
            String suffix = String.valueOf(UUID.randomUUID());

            long defaultWorkspaceId = insertWorkspace("default-" + suffix);
            long otherWorkspaceId = insertWorkspace("other-" + suffix);

            alice = seedConnectedUser("alice-" + suffix, defaultWorkspaceId);
            bob = seedConnectedUser("bob-" + suffix, defaultWorkspaceId);

            otherWorkspaceProjectId = saveProject("automation-" + suffix, otherWorkspaceId);

            reset(connectionFacade, dataTableService, workflowFacade, workflowService);

            when(workflowFacade.getWorkflow(anyString())).thenReturn(mock(WorkflowDTO.class));
            when(workflowService.getWorkflow(anyString()))
                .thenAnswer(invocation -> new Workflow(invocation.getArgument(0), DEFINITION, Workflow.Format.JSON));

            authenticate(alice);
        }

        @AfterEach
        void clearSecurityContext() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testConnectedUserUpdatesOwnWorkflowAndEnablesOwnDeployment() {
            ProjectWorkflowDTO projectWorkflowDTO =
                projectWorkflowFacade.updateWorkflow(alice.workflowId(), DEFINITION, 0);

            assertThat(projectWorkflowDTO.getProjectWorkflowId()).isEqualTo(alice.projectWorkflowId());

            verify(workflowFacade).update(alice.workflowId(), DEFINITION, 0);

            projectDeploymentFacade.enableProjectDeployment(alice.projectDeploymentId(), true);

            assertThat(isDeploymentEnabled(alice.projectDeploymentId())).isTrue();
        }

        @Test
        void testConnectedUserIsDeniedAnotherConnectedUsersWorkflowAndDeployment() {
            assertThatThrownBy(() -> projectWorkflowFacade.updateWorkflow(bob.workflowId(), DEFINITION, 0))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(bob.projectDeploymentId(), true))
                .isInstanceOf(AccessDeniedException.class);

            verify(workflowFacade, never()).update(anyString(), anyString(), anyInt());

            assertThat(isDeploymentEnabled(bob.projectDeploymentId())).isFalse();
        }

        @Test
        void testConnectedUserIsDeniedCreatingADeploymentOfOwnProjectInAnotherEnvironment() {
            ProjectDeploymentDTO developmentDeployment = new ProjectDeploymentDTO(
                newDeployment(alice.projectId(), Environment.DEVELOPMENT));

            assertThatThrownBy(() -> projectDeploymentFacade.createProjectDeployment(developmentDeployment))
                .isInstanceOf(AccessDeniedException.class);

            assertThat(projectDeploymentRepository.findByProjectIdAndEnvironment(
                alice.projectId(), Environment.DEVELOPMENT.ordinal())).isEmpty();
            assertThat(
                permissionService.hasWorkspaceScopeForProject(
                    alice.projectId(), "DEPLOYMENT_CREATE", Environment.PRODUCTION))
                        .isTrue();
        }

        @Test
        void testConnectedUserIsDeniedAnExistingDeploymentOfOwnProjectInAnotherEnvironment() {
            ProjectDeployment developmentDeployment = projectDeploymentRepository.save(
                newDeployment(alice.projectId(), Environment.DEVELOPMENT));

            long developmentDeploymentId = developmentDeployment.getId();

            assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(developmentDeploymentId, true))
                .isInstanceOf(AccessDeniedException.class);

            ProjectDeploymentDTO projectDeploymentDTO = new ProjectDeploymentDTO(developmentDeployment);

            assertThatThrownBy(() -> projectDeploymentFacade.updateProjectDeployment(projectDeploymentDTO))
                .isInstanceOf(AccessDeniedException.class);

            assertThat(isDeploymentEnabled(developmentDeploymentId)).isFalse();
        }

        @Test
        void testConnectedUserIsDeniedAWorkspaceMembersProject() {
            assertThatThrownBy(() -> projectWorkflowFacade.getProjectWorkflows(otherWorkspaceProjectId))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testConnectedUserIsDeniedDroppingADataTable() {
            RemoveTableInput removeTableInput = new RemoveTableInput(
                (long) Environment.PRODUCTION.ordinal(), DATA_TABLE_ID);

            assertThatThrownBy(() -> dataTableGraphQlController.dropDataTable(removeTableInput))
                .isInstanceOf(AccessDeniedException.class);

            verifyNoInteractions(dataTableService);
        }

        @Test
        void testConnectedUserUsesOwnConnectionButIsDeniedAnotherConnectedUsersConnection() {
            workspaceConnectionFacade.getConnection(alice.connectionId());

            verify(connectionFacade).getConnection(alice.connectionId());

            assertThatThrownBy(() -> workspaceConnectionFacade.getConnection(bob.connectionId()))
                .isInstanceOf(AccessDeniedException.class);

            verify(connectionFacade, never()).getConnection(bob.connectionId());

            assertThat(
                permissionService.canUseConnectionInWorkflow(
                    alice.connectionId(), alice.workflowId(), Environment.PRODUCTION))
                        .isTrue();
            assertThat(
                permissionService.canUseConnectionInWorkflow(
                    bob.connectionId(), alice.workflowId(), Environment.PRODUCTION))
                        .isFalse();
            assertThat(
                permissionService.canUseConnectionInWorkflow(
                    alice.connectionId(), bob.workflowId(), Environment.PRODUCTION))
                        .isFalse();
        }

        @Test
        void testConnectedUserIsStillDeniedUnderSkippedChecks() {
            RemoveTableInput removeTableInput = new RemoveTableInput(
                (long) Environment.PRODUCTION.ordinal(), DATA_TABLE_ID);

            assertThatThrownBy(() -> AutomationAuthorizationContext.callSkippingChecks(() -> {
                projectDeploymentFacade.enableProjectDeployment(bob.projectDeploymentId(), true);

                return null;
            })).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> AutomationAuthorizationContext.callSkippingChecks(
                () -> projectWorkflowFacade.updateWorkflow(bob.workflowId(), DEFINITION, 0)))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> AutomationAuthorizationContext.callSkippingChecks(
                () -> projectWorkflowFacade.getProjectWorkflows(otherWorkspaceProjectId)))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> AutomationAuthorizationContext.callSkippingChecks(
                () -> dataTableGraphQlController.dropDataTable(removeTableInput)))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> AutomationAuthorizationContext.callSkippingChecks(
                () -> workspaceConnectionFacade.getConnection(bob.connectionId())))
                    .isInstanceOf(AccessDeniedException.class);

            assertThat(isDeploymentEnabled(bob.projectDeploymentId())).isFalse();

            verify(workflowFacade, never()).update(anyString(), anyString(), anyInt());
            verify(connectionFacade, never()).getConnection(anyLong());
            verifyNoInteractions(dataTableService);
        }

        private static void authenticate(ConnectedUserFixture connectedUserFixture) {
            User user = new User(connectedUserFixture.externalUserId(), "n/a", List.of());

            SecurityContextHolder.getContext()
                .setAuthentication(
                    new EmbeddedApiKeyAuthenticationToken(
                        Environment.PRODUCTION.ordinal(), connectedUserFixture.connectedUserId(), user, false));
        }

        private long insertConnectedUser(String externalUserId) {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

            Long connectedUserId = jdbcTemplate.queryForObject(
                "INSERT INTO connected_user (external_id, name, enabled, environment, created_date, created_by, "
                    + "last_modified_date, last_modified_by, version) "
                    + "VALUES (?, ?, true, ?, NOW(), 'test', NOW(), 'test', 0) RETURNING id",
                Long.class, externalUserId, externalUserId, Environment.PRODUCTION.ordinal());

            assertThat(connectedUserId).isNotNull();

            return connectedUserId;
        }

        private long insertWorkspace(String name) {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

            Long workspaceId = jdbcTemplate.queryForObject(
                "INSERT INTO workspace (name, created_date, created_by, last_modified_date, last_modified_by, version) "
                    + "VALUES (?, NOW(), 'test', NOW(), 'test', 0) RETURNING id",
                Long.class, name);

            assertThat(workspaceId).isNotNull();

            return workspaceId;
        }

        private boolean isDeploymentEnabled(long projectDeploymentId) {
            ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
                .orElseThrow();

            return projectDeployment.isEnabled();
        }

        private static ProjectDeployment newDeployment(long projectId, Environment environment) {
            ProjectDeployment projectDeployment = new ProjectDeployment();

            projectDeployment.setEnabled(false);
            projectDeployment.setEnvironment(environment);
            projectDeployment.setName("deployment-" + UUID.randomUUID());
            projectDeployment.setProjectId(projectId);
            projectDeployment.setProjectVersion(1);

            return projectDeployment;
        }

        private long saveDeployment(long projectId) {
            ProjectDeployment projectDeployment = projectDeploymentRepository.save(
                newDeployment(projectId, Environment.PRODUCTION));

            return projectDeployment.getId();
        }

        private long saveProject(String name, long workspaceId) {
            Project project = Project.builder()
                .name(name)
                .workspaceId(workspaceId)
                .build();

            project.setUuid(UUID.randomUUID());

            project = projectRepository.save(project);

            return project.getId();
        }

        private ConnectedUserFixture seedConnectedUser(String externalUserId, long workspaceId) {
            long connectedUserId = insertConnectedUser(externalUserId);

            long projectId = saveProject("__EMBEDDED__" + externalUserId, workspaceId);

            connectedUserProjectService.create(connectedUserId, projectId);

            String workflowId = String.valueOf(UUID.randomUUID());

            ProjectWorkflow projectWorkflow = projectWorkflowRepository.save(
                new ProjectWorkflow(projectId, 1, workflowId, UUID.randomUUID()));

            long connectionId = connectedUserId * 1000;

            connectedUserConnectionService.create(connectedUserId, connectionId);

            return new ConnectedUserFixture(
                connectedUserId, connectionId, externalUserId, saveDeployment(projectId), projectId,
                projectWorkflow.getId(), workflowId);
        }

        private record ConnectedUserFixture(
            long connectedUserId, long connectionId, String externalUserId, long projectDeploymentId, long projectId,
            long projectWorkflowId, String workflowId) {
        }

        @TestConfiguration
        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        @Import({
            ApiKeyPermissionScopeProvider.class, ApiPlatformPermissionScopeProvider.class,
            ConnectedUserAccessDeciderImpl.class, ConnectedUserConnectionServiceImpl.class,
            ConnectedUserProjectServiceImpl.class, ConnectionPermissionScopeProvider.class,
            CurrentUserResolverImpl.class,
            CustomRoleScopeResolverImpl.class,
            DataTablePermissionScopeProvider.class, DeploymentPermissionScopeProvider.class,
            ExecutionPermissionScopeProvider.class, IntegrationInstanceServiceImpl.class,
            KnowledgeBasePermissionScopeProvider.class, McpPermissionScopeProvider.class, PermissionScopeRegistry.class,
            PermissionServiceImpl.class, ProjectDeploymentEnvironmentResolver.class,
            ProjectDeploymentOwnershipResolver.class, ProjectDeploymentServiceImpl.class,
            ProjectOwnershipResolver.class,
            ProjectPermissionScopeProvider.class, ProjectServiceImpl.class, ProjectVisibilityPolicy.class,
            ResourceVisibilityConfiguration.class, ProjectWorkflowServiceImpl.class,
            WorkflowPermissionScopeProvider.class, WorkspacePermissionScopeProvider.class,
            WorkspaceScopeCache.class, EmbeddedScopeCacheService.class
        })
        static class ConnectedUserOwnershipConfiguration {

            @Bean
            AutomationProjectFacade automationProjectFacade() {
                return mock(AutomationProjectFacade.class);
            }

            @Bean
            CacheManager cacheManager() {
                return new ConcurrentMapCacheManager();
            }

            @Bean
            ConnectionFacade connectionFacade() {
                return mock(ConnectionFacade.class);
            }

            @Bean
            DataTableGraphQlController dataTableGraphQlController(WorkspaceDataTableFacade workspaceDataTableFacade) {
                EnvironmentService environmentService = mock(EnvironmentService.class);

                when(environmentService.getEnvironment(anyLong()))
                    .thenAnswer(invocation -> Environment.values()[(int) (long) invocation.getArgument(0, Long.class)]);

                return new DataTableGraphQlController(environmentService, workspaceDataTableFacade);
            }

            @Bean
            DataTableService dataTableService() {
                return mock(DataTableService.class);
            }

            @Bean
            WorkspaceDataTableFacade workspaceDataTableFacade(DataTableService dataTableService)
                throws ReflectiveOperationException {

                return instantiate(
                    WorkspaceDataTableFacadeImpl.class, Map.of(DataTableService.class, dataTableService));
            }

            @Bean
            ProjectDeploymentFacade projectDeploymentFacade(
                PermissionService permissionService, ProjectDeploymentService projectDeploymentService)
                throws ReflectiveOperationException {

                return instantiate(
                    ProjectDeploymentFacadeImpl.class,
                    Map.of(
                        PermissionService.class, permissionService,
                        ProjectDeploymentService.class, projectDeploymentService));
            }

            @Bean
            ProjectWorkflowFacade projectWorkflowFacade(
                ProjectDeploymentService projectDeploymentService, ProjectService projectService,
                ProjectWorkflowService projectWorkflowService, WorkflowFacade workflowFacade,
                WorkflowService workflowService)
                throws ReflectiveOperationException {

                return instantiate(
                    ProjectWorkflowFacadeImpl.class,
                    Map.of(
                        ProjectDeploymentService.class, projectDeploymentService, ProjectService.class, projectService,
                        ProjectWorkflowService.class, projectWorkflowService, WorkflowFacade.class, workflowFacade,
                        WorkflowService.class, workflowService));
            }

            @Bean
            ResourceVisibilityResolver resourceVisibilityResolver() {
                return mock(ResourceVisibilityResolver.class);
            }

            @Bean
            UserService userService() {
                return mock(UserService.class);
            }

            @Bean
            WorkflowFacade workflowFacade() {
                return mock(WorkflowFacade.class);
            }

            @Bean
            WorkflowService workflowService() {
                return mock(WorkflowService.class);
            }

            @Bean
            WorkspaceConnectionFacade workspaceConnectionFacade(
                ConnectionFacade connectionFacade, PermissionService permissionService)
                throws ReflectiveOperationException {

                return instantiate(
                    WorkspaceConnectionFacadeImpl.class,
                    Map.of(ConnectionFacade.class, connectionFacade, PermissionService.class, permissionService));
            }

            private static <T> T instantiate(Class<T> type, Map<Class<?>, Object> collaborators)
                throws ReflectiveOperationException {

                Constructor<?>[] constructors = type.getConstructors();

                Constructor<?> constructor = constructors[0];

                Class<?>[] parameterTypes = constructor.getParameterTypes();
                Object[] arguments = new Object[parameterTypes.length];

                for (int index = 0; index < parameterTypes.length; index++) {
                    Class<?> parameterType = parameterTypes[index];

                    arguments[index] = collaborators.containsKey(parameterType)
                        ? collaborators.get(parameterType) : createCollaborator(parameterType);
                }

                return type.cast(constructor.newInstance(arguments));
            }

            private static Object createCollaborator(Class<?> type) {
                if (type == ApplicationProperties.class) {
                    return new ApplicationProperties();
                }

                return type == List.class ? List.of() : mock(type);
            }
        }
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        classes = {
            EeAutomationConfigurationIntTestConfiguration.class,
            BuilderFlow.ConnectedUserBuilderFlowConfiguration.class
        },
        properties = "spring.liquibase.contexts=configuration,user")
    @ActiveProfiles("testint")
    @ExtendWith(ObjectMapperSetupExtension.class)
    @Import(PostgreSQLContainerConfiguration.class)
    class BuilderFlow {

        private static final String DEFINITION = "{\"label\":\"Flow\",\"triggers\":[],\"tasks\":[]}";
        private static final Environment ENVIRONMENT = Environment.PRODUCTION;
        private static final long ENVIRONMENT_ID = ENVIRONMENT.ordinal();

        @Autowired
        private ConnectedUserProjectFacade connectedUserProjectFacade;

        @Autowired
        private ConnectedUserProjectService connectedUserProjectService;

        @Autowired
        private ConnectedUserService connectedUserService;

        @Autowired
        private EmbeddedApiKeyAuthenticationProvider embeddedApiKeyAuthenticationProvider;

        @Autowired
        private PermissionService permissionService;

        @Autowired
        private ProjectDeploymentService projectDeploymentService;

        @Autowired
        private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

        @Autowired
        private ProjectService projectService;

        @Autowired
        private ProjectWorkflowFacade projectWorkflowFacade;

        @Autowired
        private ProjectWorkflowService projectWorkflowService;

        @Autowired
        private WorkflowFacade workflowFacade;

        @Autowired
        private WorkflowService workflowService;

        @BeforeEach
        void stubTheWorkflowStore() {
            reset(workflowFacade, workflowService);

            when(workflowFacade.getWorkflow(anyString())).thenReturn(mock(WorkflowDTO.class));
            when(workflowService.create(anyString(), any(), any()))
                .thenAnswer(
                    invocation -> auditedWorkflow(String.valueOf(UUID.randomUUID()), invocation.getArgument(0)));
            when(workflowService.duplicateWorkflow(anyString()))
                .thenAnswer(invocation -> auditedWorkflow(String.valueOf(UUID.randomUUID()), DEFINITION));
            when(workflowService.duplicateWorkflowPreservingAudit(anyString()))
                .thenAnswer(invocation -> auditedWorkflow(String.valueOf(UUID.randomUUID()), DEFINITION));
            when(workflowService.getWorkflow(anyString()))
                .thenAnswer(invocation -> auditedWorkflow(invocation.getArgument(0), DEFINITION));
        }

        private static Workflow auditedWorkflow(String id, String definition) {
            Workflow workflow = new Workflow(id, definition, Workflow.Format.JSON);

            ReflectionTestUtils.setField(workflow, "createdBy", "system");
            ReflectionTestUtils.setField(workflow, "createdDate", Instant.now());

            return workflow;
        }

        @AfterEach
        void clearSecurityContext() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testBrandNewConnectedUserCreatesPublishesAndEnablesAWorkflow() {
            String externalUserId = "newcomer-" + UUID.randomUUID();

            assertThat(connectedUserService.fetchConnectedUser(externalUserId, ENVIRONMENT_ID)).isEmpty();

            authenticateFirstRequest(externalUserId);

            assertThat(connectedUserProjectService.fetchConnectUserProject(externalUserId, ENVIRONMENT)).isEmpty();

            String workflowUuid =
                connectedUserProjectFacade.createProjectWorkflow(externalUserId, DEFINITION, ENVIRONMENT);

            ConnectedUserProject connectedUserProject = connectedUserProjectService
                .fetchConnectUserProject(externalUserId, ENVIRONMENT)
                .orElseThrow();

            long projectId = connectedUserProject.getProjectId();

            Project project = projectService.getProject(projectId);

            assertThat(project.getWorkspaceId()).isEqualTo(Workspace.DEFAULT_WORKSPACE_ID);

            connectedUserProjectFacade.publishProjectWorkflow(externalUserId, workflowUuid, "first", ENVIRONMENT_ID);

            Optional<ProjectDeployment> projectDeployment = projectDeploymentService.fetchProjectDeployment(
                projectId, ENVIRONMENT);

            assertThat(projectDeployment).isPresent();

            long projectDeploymentId = projectDeployment.get()
                .getId();

            String deployedWorkflowId = projectWorkflowService.fetchProjectWorkflowWorkflowId(
                projectDeploymentId, workflowUuid)
                .orElseThrow();

            connectedUserProjectFacade.enableProjectWorkflow(externalUserId, workflowUuid, false, ENVIRONMENT_ID);

            assertThat(projectDeploymentWorkflowService.isProjectDeploymentWorkflowEnabled(
                projectDeploymentId, deployedWorkflowId)).isFalse();

            connectedUserProjectFacade.enableProjectWorkflow(externalUserId, workflowUuid, true, ENVIRONMENT_ID);

            assertThat(projectDeploymentWorkflowService.isProjectDeploymentWorkflowEnabled(
                projectDeploymentId, deployedWorkflowId)).isTrue();
        }

        @Test
        void testConnectedUserIsDeniedOpeningEditingAndTestingAnotherConnectedUsersWorkflow() {
            String aliceExternalUserId = "alice-" + UUID.randomUUID();

            authenticateFirstRequest(aliceExternalUserId);

            String aliceWorkflowUuid = connectedUserProjectFacade.createProjectWorkflow(
                aliceExternalUserId, DEFINITION, ENVIRONMENT);
            String aliceWorkflowId = projectWorkflowService.getLastWorkflowId(aliceWorkflowUuid);

            assertThat(permissionService.hasWorkflowScope(aliceWorkflowId, "WORKFLOW_VIEW")).isTrue();

            String bobExternalUserId = "bob-" + UUID.randomUUID();

            authenticateFirstRequest(bobExternalUserId);

            connectedUserProjectFacade.createProjectWorkflow(bobExternalUserId, DEFINITION, ENVIRONMENT);

            assertThatThrownBy(() -> projectWorkflowFacade.getProjectWorkflow(aliceWorkflowId))
                .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> projectWorkflowFacade.updateWorkflow(aliceWorkflowId, DEFINITION, 0))
                .isInstanceOf(AccessDeniedException.class);
            assertThat(
                permissionService.hasWorkflowScopeIfProjectWorkflow(aliceWorkflowId, "WORKFLOW_EDIT", ENVIRONMENT))
                    .isFalse();
            assertThatThrownBy(
                () -> connectedUserProjectFacade.publishProjectWorkflow(
                    bobExternalUserId, aliceWorkflowUuid, "hijack", ENVIRONMENT_ID))
                        .isInstanceOf(ConfigurationException.class);

            verify(workflowFacade, never()).update(anyString(), anyString(), anyInt());

            long aliceProjectId = connectedUserProjectService.fetchConnectUserProject(aliceExternalUserId, ENVIRONMENT)
                .map(ConnectedUserProject::getProjectId)
                .orElseThrow();

            assertThat(projectDeploymentService.fetchProjectDeployment(aliceProjectId, ENVIRONMENT)).isEmpty();
        }

        private void authenticateFirstRequest(String externalUserId) {
            SecurityContextHolder.clearContext();

            Authentication authentication = embeddedApiKeyAuthenticationProvider.authenticate(
                new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, externalUserId, null, "public"));

            SecurityContextHolder.getContext()
                .setAuthentication(authentication);
        }

        @TestConfiguration
        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        @Import({
            ApiKeyPermissionScopeProvider.class, ApiPlatformPermissionScopeProvider.class,
            ConnectedUserAccessDeciderImpl.class, ConnectedUserConnectionMembershipImpl.class,
            ConnectedUserConnectionServiceImpl.class, ConnectedUserProjectServiceImpl.class,
            ConnectedUserProjectWorkflowServiceImpl.class, ConnectedUserServiceImpl.class,
            ConnectionPermissionScopeProvider.class, CurrentUserResolverImpl.class, CustomRoleScopeResolverImpl.class,
            DataTablePermissionScopeProvider.class, DeploymentPermissionScopeProvider.class,
            ExecutionPermissionScopeProvider.class, IntegrationInstanceServiceImpl.class,
            KnowledgeBasePermissionScopeProvider.class, McpPermissionScopeProvider.class, PermissionScopeRegistry.class,
            PermissionServiceImpl.class, ProjectDeploymentEnvironmentResolver.class,
            ProjectDeploymentOwnershipResolver.class, ProjectDeploymentServiceImpl.class,
            ProjectDeploymentWorkflowServiceImpl.class, ProjectOwnershipResolver.class,
            ProjectCallback.class, ProjectPermissionScopeProvider.class, ProjectServiceImpl.class,
            ProjectVisibilityPolicy.class,
            ResourceVisibilityConfiguration.class,
            ProjectWorkflowCallback.class, ProjectWorkflowServiceImpl.class, WorkflowPermissionScopeProvider.class,
            WorkspacePermissionScopeProvider.class, WorkspaceScopeCache.class, EmbeddedScopeCacheService.class
        })
        static class ConnectedUserBuilderFlowConfiguration {

            @Bean
            AutomationProjectFacade automationProjectFacade() {
                return mock(AutomationProjectFacade.class);
            }

            @Bean
            CacheManager cacheManager() {
                return new ConcurrentMapCacheManager();
            }

            @Bean
            ConnectedUserProjectFacade connectedUserProjectFacade(
                ConnectedUserProjectService connectedUserProjectService,
                ConnectedUserProjectWorkflowManager connectedUserProjectWorkflowManager,
                ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService,
                ConnectedUserService connectedUserService, EnvironmentService environmentService,
                ProjectDeploymentFacade projectDeploymentFacade, ProjectDeploymentService projectDeploymentService,
                ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectFacade projectFacade,
                ProjectService projectService, ProjectWorkflowFacade projectWorkflowFacade,
                ProjectWorkflowService projectWorkflowService, WorkflowFacade workflowFacade,
                WorkflowService workflowService)
                throws ReflectiveOperationException {

                return instantiate(
                    ConnectedUserProjectFacadeImpl.class,
                    Map.ofEntries(
                        Map.entry(ConnectedUserProjectService.class, connectedUserProjectService),
                        Map.entry(ConnectedUserProjectWorkflowManager.class, connectedUserProjectWorkflowManager),
                        Map.entry(ConnectedUserProjectWorkflowService.class, connectedUserProjectWorkflowService),
                        Map.entry(ConnectedUserService.class, connectedUserService),
                        Map.entry(EnvironmentService.class, environmentService),
                        Map.entry(ProjectDeploymentFacade.class, projectDeploymentFacade),
                        Map.entry(ProjectDeploymentService.class, projectDeploymentService),
                        Map.entry(ProjectDeploymentWorkflowService.class, projectDeploymentWorkflowService),
                        Map.entry(ProjectFacade.class, projectFacade),
                        Map.entry(ProjectService.class, projectService),
                        Map.entry(ProjectWorkflowFacade.class, projectWorkflowFacade),
                        Map.entry(ProjectWorkflowService.class, projectWorkflowService),
                        Map.entry(WorkflowFacade.class, workflowFacade),
                        Map.entry(WorkflowService.class, workflowService)));
            }

            @Bean
            ConnectedUserProjectWorkflowManager connectedUserProjectWorkflowManager(
                ConnectedUserConnectionMembership connectedUserConnectionMembership,
                ConnectedUserProjectService connectedUserProjectService,
                ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService,
                ConnectedUserService connectedUserService, ConnectionService connectionService,
                ProjectService projectService, ProjectWorkflowFacade projectWorkflowFacade,
                ProjectWorkflowService projectWorkflowService, WorkflowService workflowService)
                throws ReflectiveOperationException {

                return instantiate(
                    ConnectedUserProjectWorkflowManager.class,
                    Map.of(
                        ConnectedUserConnectionMembership.class, connectedUserConnectionMembership,
                        ConnectedUserProjectService.class, connectedUserProjectService,
                        ConnectedUserProjectWorkflowService.class, connectedUserProjectWorkflowService,
                        ConnectedUserService.class, connectedUserService, ConnectionService.class, connectionService,
                        ProjectService.class, projectService, ProjectWorkflowFacade.class, projectWorkflowFacade,
                        ProjectWorkflowService.class, projectWorkflowService, WorkflowService.class, workflowService));
            }

            @Bean
            ConnectionService connectionService() {
                return mock(ConnectionService.class);
            }

            @Bean
            EmbeddedApiKeyAuthenticationProvider embeddedApiKeyAuthenticationProvider(
                ConnectedUserService connectedUserService) {

                return new EmbeddedApiKeyAuthenticationProvider(mock(ApiKeyService.class), connectedUserService);
            }

            @Bean
            EnvironmentService environmentService() {
                EnvironmentService environmentService = mock(EnvironmentService.class);

                when(environmentService.getEnvironment(anyLong()))
                    .thenAnswer(invocation -> Environment.values()[(int) (long) invocation.getArgument(0, Long.class)]);

                return environmentService;
            }

            @Bean
            ProjectDeploymentFacade projectDeploymentFacade(
                ApplicationProperties applicationProperties, PermissionService permissionService,
                ProjectDeploymentService projectDeploymentService,
                ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
                ProjectWorkflowService projectWorkflowService, WorkflowService workflowService)
                throws ReflectiveOperationException {

                PrincipalJobService principalJobService = mock(PrincipalJobService.class);

                when(principalJobService.getJobIds(
                    any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
                        .thenReturn(Page.empty());

                return instantiate(
                    ProjectDeploymentFacadeImpl.class,
                    Map.of(
                        ApplicationProperties.class, applicationProperties, PermissionService.class, permissionService,
                        PrincipalJobService.class, principalJobService, ProjectDeploymentService.class,
                        projectDeploymentService,
                        ProjectDeploymentWorkflowService.class, projectDeploymentWorkflowService,
                        ProjectService.class, projectService, ProjectWorkflowService.class, projectWorkflowService,
                        WorkflowService.class, workflowService));
            }

            @Bean
            ProjectFacade projectFacade(
                ApplicationProperties applicationProperties, ProjectDeploymentFacade projectDeploymentFacade,
                ProjectDeploymentService projectDeploymentService, ProjectService projectService,
                ProjectWorkflowFacade projectWorkflowFacade, ProjectWorkflowService projectWorkflowService,
                WorkflowService workflowService)
                throws ReflectiveOperationException {

                return instantiate(
                    ProjectFacadeImpl.class,
                    Map.of(
                        ApplicationProperties.class, applicationProperties,
                        ProjectDeploymentFacade.class, projectDeploymentFacade,
                        ProjectDeploymentService.class, projectDeploymentService, ProjectService.class, projectService,
                        ProjectWorkflowFacade.class, projectWorkflowFacade,
                        ProjectWorkflowService.class, projectWorkflowService, String.class, "EE",
                        WorkflowService.class, workflowService));
            }

            @Bean
            ProjectWorkflowFacade projectWorkflowFacade(
                EnvironmentService environmentService, ProjectDeploymentService projectDeploymentService,
                ProjectDeploymentWorkflowService projectDeploymentWorkflowService, ProjectService projectService,
                ProjectWorkflowService projectWorkflowService, WorkflowFacade workflowFacade,
                WorkflowService workflowService)
                throws ReflectiveOperationException {

                return instantiate(
                    ProjectWorkflowFacadeImpl.class,
                    Map.of(
                        EnvironmentService.class, environmentService,
                        ProjectDeploymentService.class, projectDeploymentService,
                        ProjectDeploymentWorkflowService.class, projectDeploymentWorkflowService,
                        ProjectService.class, projectService,
                        ProjectWorkflowCreator.class,
                        new ProjectWorkflowCreatorImpl(
                            projectService, projectWorkflowService, workflowService,
                            mock(WorkflowValidatorFacade.class)),
                        ProjectWorkflowService.class, projectWorkflowService,
                        WorkflowFacade.class, workflowFacade, WorkflowService.class, workflowService));
            }

            @Bean
            ResourceVisibilityResolver resourceVisibilityResolver() {
                return mock(ResourceVisibilityResolver.class);
            }

            @Bean
            UserService userService() {
                return mock(UserService.class);
            }

            @Bean
            WorkflowFacade workflowFacade() {
                return mock(WorkflowFacade.class);
            }

            @Bean
            WorkflowService workflowService() {
                return mock(WorkflowService.class);
            }

            private static <T> T instantiate(Class<T> type, Map<Class<?>, Object> collaborators)
                throws ReflectiveOperationException {

                Constructor<?>[] constructors = type.getConstructors();

                Constructor<?> constructor = constructors[0];

                Class<?>[] parameterTypes = constructor.getParameterTypes();
                Object[] arguments = new Object[parameterTypes.length];

                for (int index = 0; index < parameterTypes.length; index++) {
                    Class<?> parameterType = parameterTypes[index];

                    arguments[index] = collaborators.containsKey(parameterType)
                        ? collaborators.get(parameterType) : createCollaborator(parameterType);
                }

                return type.cast(constructor.newInstance(arguments));
            }

            private static Object createCollaborator(Class<?> type) {
                if (type == ApplicationProperties.class) {
                    return new ApplicationProperties();
                }

                return type == List.class ? List.of() : mock(type);
            }
        }
    }
}
