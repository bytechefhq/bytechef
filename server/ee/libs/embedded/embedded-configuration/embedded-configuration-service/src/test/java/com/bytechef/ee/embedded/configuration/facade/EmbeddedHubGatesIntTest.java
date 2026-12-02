/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityExpressionHandler;
import com.bytechef.automation.configuration.security.AutomationPermissionEvaluator;
import com.bytechef.automation.configuration.security.ConnectedUserAccessDecider;
import com.bytechef.automation.configuration.security.EmbeddedResourceResolver;
import com.bytechef.automation.configuration.security.ResourceEnvironmentResolver;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.ee.automation.configuration.domain.EmbeddedUser;
import com.bytechef.ee.automation.configuration.repository.EmbeddedUserRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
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
import com.bytechef.ee.automation.configuration.security.scope.embedded.AppEventPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.embedded.ConnectedUserPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.embedded.EmbeddedPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.embedded.EmbeddedSharedPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.embedded.IntegrationInstanceConfigurationPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.embedded.IntegrationPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolverImpl;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacade;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.OAuth2ParametersFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.facade.WorkflowTestConfigurationFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.expression.MethodSecurityExpressionContributor;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationProjectFacadeIntTestConfiguration.class,
        EmbeddedHubGatesIntTest.RealPermissionConfiguration.class
    },
    properties = {
        "bytechef.edition=EE",
        "bytechef.workflow.repository.jdbc.enabled=true",
        "bytechef.webhook-url=/webhooks/{id}",
        "spring.liquibase.contexts=configuration,user",
        "spring.main.allow-bean-definition-overriding=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    ActionDefinitionFacade.class, ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class,
    ClusterElementDefinitionService.class, TriggerDefinitionFacade.class, ComponentConnectionFacade.class,
    ComponentDefinitionService.class, ConnectedUserService.class, ConnectionDefinitionService.class,
    ConnectionFacade.class, ConnectionLifecycleFacade.class, ConnectionService.class,
    EmbeddedPermissionEvaluator.class, EnvironmentService.class, GitHubProxyClient.class, JobFacade.class,
    JobService.class, McpComponentService.class, McpIntegrationComponentService.class,
    McpIntegrationInstanceConfigurationService.class,
    McpAutomationRowFacade.class, McpIntegrationInstanceConfigurationWorkflowService.class,
    McpIntegrationInstanceRowFacade.class,
    McpIntegrationInstanceToolService.class, McpIntegrationInstanceWorkflowService.class, McpServerService.class,
    McpToolService.class, OAuth2ParametersFacade.class, OAuth2Service.class,
    PrincipalJobFacade.class, PrincipalJobService.class, ProjectDeploymentFacade.class,
    ProjectDeploymentService.class, ProjectDeploymentWorkflowService.class, ProjectFacade.class,
    TaskDispatcherDefinitionService.class, TaskExecutionService.class, TriggerDefinitionService.class,
    TriggerExecutionService.class, TriggerLifecycleFacade.class, UserService.class, WorkflowCacheManager.class,
    WorkflowNodeParameterFacade.class, WorkflowNodeTestOutputService.class, WorkflowTestConfigurationFacade.class,
    WorkflowTestConfigurationService.class, WorkspaceConnectionFacade.class, WorkspaceFacade.class
})
class EmbeddedHubGatesIntTest {

    private static final String EDITOR_IN_DEVELOPMENT = "hub-editor-in-development";
    private static final String EDITOR_IN_PRODUCTION = "hub-editor-in-production";
    private static final String EMBEDDED_ADMIN = "hub-embedded-admin";
    private static final String EMBEDDED_VIEWER = "hub-embedded-viewer";
    private static final String NON_MEMBER = "hub-non-member";
    private static final String TENANT_ADMIN = "hub-tenant-admin";
    private static final Map<String, Long> USER_IDS_BY_LOGIN = Map.of(
        TENANT_ADMIN, 9600L, EMBEDDED_VIEWER, 9601L, EDITOR_IN_PRODUCTION, 9602L, EDITOR_IN_DEVELOPMENT, 9603L,
        EMBEDDED_ADMIN, 9604L, NON_MEMBER, 9605L);

    private final List<Long> createdProjectIds = new ArrayList<>();

    @Autowired
    private AutomationProjectFacade automationProjectFacade;

    @Autowired
    private AutomationProjectService automationProjectService;

    @Autowired
    private EmbeddedUserRepository embeddedUserRepository;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        for (Map.Entry<String, Long> entry : USER_IDS_BY_LOGIN.entrySet()) {
            User user = new User();

            user.setId(entry.getValue());
            user.setLogin(entry.getKey());

            when(userService.fetchUserByLogin(entry.getKey())).thenReturn(Optional.of(user));
            when(userService.getUser(entry.getKey())).thenReturn(user);
            when(userService.getUser(entry.getValue())).thenReturn(user);
        }

        embeddedUserRepository.save(EmbeddedUser.forRole(userId(EMBEDDED_VIEWER), WorkspaceRole.VIEWER));
        embeddedUserRepository.save(
            EmbeddedUser.forRole(userId(EDITOR_IN_PRODUCTION), WorkspaceRole.EDITOR, Environment.PRODUCTION));
        embeddedUserRepository.save(
            EmbeddedUser.forRole(userId(EDITOR_IN_DEVELOPMENT), WorkspaceRole.EDITOR, Environment.DEVELOPMENT));
        embeddedUserRepository.save(EmbeddedUser.forRole(userId(EMBEDDED_ADMIN), WorkspaceRole.ADMIN));

        permissionService.evictAllEmbeddedScopeCache();
    }

    @AfterEach
    void afterEach() {
        authenticate(TENANT_ADMIN, true);

        for (Long projectId : createdProjectIds) {
            if (automationProjectService.fetchAutomationProject(projectId)
                .isPresent()) {

                automationProjectFacade.deleteProject(projectId);
            } else {
                projectService.delete(projectId);
            }
        }

        createdProjectIds.clear();

        SecurityContextHolder.clearContext();

        for (Long userId : USER_IDS_BY_LOGIN.values()) {
            embeddedUserRepository.deleteByUserId(userId);
        }

        permissionService.evictAllEmbeddedScopeCache();
    }

    @Test
    void testAnEditorEditsHubWorkflowsButNotWhoSeesThem() {
        long projectId = createHubProject();
        String workflowUuid = createHubWorkflow(projectId);

        authenticate(EDITOR_IN_PRODUCTION, false);

        assertThatThrownBy(() -> automationProjectFacade.updateProjectWorkflow(workflowUuid, "x", "y"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.createProjectWorkflow(projectId, null, null))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(EDITOR_IN_DEVELOPMENT, false);

        assertThat(automationProjectFacade.getProjects()).isNotEmpty();
        assertThat(automationProjectFacade.getProjectVersions(projectId)).isNotEmpty();

        automationProjectFacade.updateProjectWorkflow(workflowUuid, "edited", "edited description");

        String createdWorkflowUuid = automationProjectFacade.createProjectWorkflow(
            projectId, null, "   ");
        String duplicatedWorkflowUuid = automationProjectFacade.duplicateProjectWorkflow(workflowUuid);

        automationProjectFacade.deleteProjectWorkflow(createdWorkflowUuid);
        automationProjectFacade.deleteProjectWorkflow(duplicatedWorkflowUuid);

        assertThatThrownBy(
            () -> automationProjectFacade.updateProjectWorkflowPermissionExpression(
                workflowUuid, "true"))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.createProjectWorkflow(projectId, null, "true"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> automationProjectFacade.updateProject(
                projectId, "renamed", "description", null, List.of(), null))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.deleteProject(projectId))
            .isInstanceOf(AccessDeniedException.class);

        automationProjectFacade.publishProject(projectId, "release");

        String workflowId = workflowId(workflowUuid);

        authenticate(TENANT_ADMIN, true);

        long workflowProjectId = automationProjectFacade.getProjectWorkflowProjectId(workflowId);

        authenticate(EMBEDDED_VIEWER, false);

        assertThat(automationProjectFacade.getProjectWorkflowProjectId(workflowId)).isEqualTo(workflowProjectId);
        assertThat(automationProjectFacade.getProjects()).isNotEmpty();
        assertThat(automationProjectFacade.getCategories()).isNotNull();
        assertThat(automationProjectFacade.getTags()).isNotNull();

        assertThatThrownBy(() -> automationProjectFacade.publishProject(projectId, "release"))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testCreatingWithAPermissionExpressionNeedsAnAdmin() {
        authenticate(EDITOR_IN_DEVELOPMENT, false);

        long blankProjectId = automationProjectFacade.createProject(
            "hub-" + UUID.randomUUID(), "", null, List.of(), "  ");

        createdProjectIds.add(blankProjectId);

        long nullProjectId = automationProjectFacade.createProject(
            "hub-" + UUID.randomUUID(), "", null, List.of(), null);

        createdProjectIds.add(nullProjectId);

        assertThatThrownBy(
            () -> automationProjectFacade.createProject(
                "hub-" + UUID.randomUUID(), "", null, List.of(), "true"))
                    .isInstanceOf(AccessDeniedException.class);

        authenticate(EMBEDDED_ADMIN, false);

        long guardedProjectId = automationProjectFacade.createProject(
            "hub-" + UUID.randomUUID(), "", null, List.of(), "true");

        createdProjectIds.add(guardedProjectId);

        String guardedWorkflowUuid = automationProjectFacade.createProjectWorkflow(
            guardedProjectId, null, "true");

        assertThat(guardedWorkflowUuid).isNotBlank();
    }

    @Test
    void testDuplicatingAProjectNeedsTheRightToCreate() {
        long projectId = createHubProject();

        createHubWorkflow(projectId);

        authenticate(EMBEDDED_VIEWER, false);

        assertThatThrownBy(() -> automationProjectFacade.duplicateProject(projectId))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(EDITOR_IN_DEVELOPMENT, false);

        long duplicatedProjectId = automationProjectFacade.duplicateProject(projectId);

        createdProjectIds.add(duplicatedProjectId);

        authenticate(TENANT_ADMIN, true);

        assertThat(automationProjectFacade.getProject(duplicatedProjectId)
            .workflowTemplates()).hasSize(1);
    }

    @Test
    void testATenantAdminWithoutARowStillPasses() {
        authenticate(TENANT_ADMIN, true);

        long projectId = automationProjectFacade.createProject(
            "hub-" + UUID.randomUUID(), "", null, List.of(), "true");

        createdProjectIds.add(projectId);

        String workflowUuid = automationProjectFacade.createProjectWorkflow(projectId, null, "true");

        automationProjectFacade.updateProjectWorkflow(workflowUuid, "edited", "description");
        automationProjectFacade.updateProjectWorkflowPermissionExpression(workflowUuid, "true");
        automationProjectFacade.updateProject(
            projectId, "hub-" + UUID.randomUUID(), "description", null, List.of(), "true");

        assertThat(automationProjectFacade.getProjects()).extracting(AutomationProjectDTO::id)
            .contains(projectId);

        String duplicatedWorkflowUuid = automationProjectFacade.duplicateProjectWorkflow(workflowUuid);

        automationProjectFacade.deleteProjectWorkflow(duplicatedWorkflowUuid);
        automationProjectFacade.publishProject(projectId, "release");

        long duplicatedProjectId = automationProjectFacade.duplicateProject(projectId);

        createdProjectIds.add(duplicatedProjectId);

        automationProjectFacade.deleteProjectWorkflow(workflowUuid);
        automationProjectFacade.deleteProject(duplicatedProjectId);

        createdProjectIds.remove(duplicatedProjectId);
    }

    @Test
    void testANonMemberIsDenied() {
        long projectId = createHubProject();
        String workflowUuid = createHubWorkflow(projectId);

        String workflowId = workflowId(workflowUuid);

        authenticate(NON_MEMBER, false);

        assertThatThrownBy(() -> automationProjectFacade.getProjectWorkflowProjectId(workflowId))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.getProjects())
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.getProjectVersions(projectId))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> automationProjectFacade.createProject(
                "hub-" + UUID.randomUUID(), "", null, List.of(), null))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.createProjectWorkflow(projectId, null, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.updateProjectWorkflow(workflowUuid, "x", "y"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.deleteProjectWorkflow(workflowUuid))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> automationProjectFacade.updateProjectWorkflowPermissionExpression(
                workflowUuid, "true"))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> automationProjectFacade.deleteProject(projectId))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(TENANT_ADMIN, true);

        assertThat(automationProjectFacade.getProject(projectId)
            .workflowTemplates()).hasSize(1);
    }

    @Test
    void testANonHubProjectIsDeniedToAnEmbeddedAdmin() {
        authenticate(TENANT_ADMIN, true);

        Project project = new Project();

        project.setName("plain-" + UUID.randomUUID());
        project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);

        project = projectService.create(project);

        long projectId = project.getId();

        createdProjectIds.add(projectId);

        authenticate(EMBEDDED_ADMIN, false);

        assertThatThrownBy(() -> automationProjectFacade.deleteProject(projectId))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(TENANT_ADMIN, true);

        assertThat(projectService.fetchProject(projectId)).isPresent();
    }

    private long createHubProject() {
        authenticate(TENANT_ADMIN, true);

        long projectId = automationProjectFacade.createProject(
            "hub-" + UUID.randomUUID(), "", null, List.of(), null);

        createdProjectIds.add(projectId);

        return projectId;
    }

    private String createHubWorkflow(long projectId) {
        authenticate(TENANT_ADMIN, true);

        return automationProjectFacade.createProjectWorkflow(projectId, null, null);
    }

    private String workflowId(String workflowUuid) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows();

        return projectWorkflows.stream()
            .filter(projectWorkflow -> workflowUuid.equals(projectWorkflow.getUuidAsString()))
            .map(ProjectWorkflow::getWorkflowId)
            .findFirst()
            .orElseThrow();
    }

    private static long userId(String login) {
        return USER_IDS_BY_LOGIN.get(login);
    }

    private static void authenticate(String login, boolean tenantAdmin) {
        String authority = tenantAdmin ? "ROLE_ADMIN" : "ROLE_USER";

        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(login, "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    @TestConfiguration
    @EnableMethodSecurity
    @Import({
        ApiKeyPermissionScopeProvider.class, ApiPlatformPermissionScopeProvider.class,
        AppEventPermissionScopeProvider.class, ConnectedUserPermissionScopeProvider.class,
        ConnectionPermissionScopeProvider.class, CurrentUserResolverImpl.class, CustomRoleScopeResolverImpl.class,
        DataTablePermissionScopeProvider.class, DeploymentPermissionScopeProvider.class,
        EmbeddedPermissionScopeProvider.class, EmbeddedScopeCacheService.class,
        EmbeddedSharedPermissionScopeProvider.class, ExecutionPermissionScopeProvider.class,
        IntegrationInstanceConfigurationPermissionScopeProvider.class, IntegrationPermissionScopeProvider.class,
        KnowledgeBasePermissionScopeProvider.class, McpPermissionScopeProvider.class, PermissionScopeRegistry.class,
        ProjectPermissionScopeProvider.class, WorkflowPermissionScopeProvider.class,
        WorkspacePermissionScopeProvider.class, WorkspaceScopeCache.class
    })
    static class RealPermissionConfiguration {

        @Bean
        AutomationPermissionEvaluator automationPermissionEvaluator(@Lazy PermissionService permissionService) {
            return new AutomationPermissionEvaluator(permissionService);
        }

        @Bean
        static RoleHierarchy roleHierarchy() {
            return RoleHierarchyImpl.withDefaultRolePrefix()
                .role("ADMIN")
                .implies("USER")
                .build();
        }

        @Bean
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            @Lazy PermissionService permissionService, PermissionEvaluator permissionEvaluator,
            RoleHierarchy roleHierarchy) {

            StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

            ObjectProvider<MethodSecurityExpressionContributor> contributorProvider =
                beanFactory.getBeanProvider(MethodSecurityExpressionContributor.class);

            AutomationMethodSecurityExpressionHandler handler =
                new AutomationMethodSecurityExpressionHandler(permissionService, contributorProvider);

            handler.setPermissionEvaluator(permissionEvaluator);
            handler.setRoleHierarchy(roleHierarchy);

            return handler;
        }

        @Bean
        @Primary
        PermissionServiceImpl realPermissionService(
            CurrentUserResolver currentUserResolver, PermissionScopeRegistry permissionScopeRegistry,
            ProjectService projectService,
            WorkspaceScopeCache workspaceScopeCache,
            WorkspaceUserRepository workspaceUserRepository,
            List<ResourceOwnershipResolver> ownershipResolvers,
            List<ResourceEnvironmentResolver> environmentResolvers,
            ObjectProvider<ConnectedUserAccessDecider> connectedUserAccessDeciderProvider,
            EmbeddedScopeCacheService embeddedScopeCacheService, EmbeddedUserRepository embeddedUserRepository,
            ObjectProvider<EmbeddedResourceResolver> embeddedResourceResolverProvider,
            ObjectProvider<ConnectionService> connectionServiceProvider) {

            return new PermissionServiceImpl(
                currentUserResolver, permissionScopeRegistry, projectService, workspaceScopeCache,
                workspaceUserRepository, ownershipResolvers, List.of(),
                (resourceType, workspaceId, candidates) -> candidates.stream()
                    .map(VisibilityRecord::id)
                    .collect(Collectors.toSet()),
                environmentResolvers, connectedUserAccessDeciderProvider, embeddedScopeCacheService,
                embeddedUserRepository, embeddedResourceResolverProvider,
                connectionServiceProvider);
        }
    }
}
