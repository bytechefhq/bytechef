/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ConnectionEnvironmentResolver;
import com.bytechef.automation.configuration.security.ConnectionOwnershipResolver;
import com.bytechef.automation.configuration.security.ConnectionVisibilityProvider;
import com.bytechef.automation.configuration.security.ProjectOwnershipResolver;
import com.bytechef.automation.configuration.security.ProjectVisibilityProvider;
import com.bytechef.automation.configuration.security.WorkspaceOwnershipResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentStatusJob;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizerImpl;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.deployment.AppReleaseStarter;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.security.AppCallRateLimiterImpl;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClientAccessChecker;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppInstanceEnvironmentResolver;
import com.bytechef.ee.automation.app.security.AppInstanceInvocationLogAccess;
import com.bytechef.ee.automation.app.security.AppInstanceOwnershipResolver;
import com.bytechef.ee.automation.app.security.AppInstanceVisibilityPolicy;
import com.bytechef.ee.automation.app.security.AppInstanceVisibilityProvider;
import com.bytechef.ee.automation.app.security.AppOwnershipResolver;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.security.AppVisibilityProvider;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizerImpl;
import com.bytechef.ee.automation.app.security.ByteChefAppSourceToolChangeGuard;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppFavoriteService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.configuration.repository.EmbeddedUserRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.scope.AppPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ConnectionPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DeploymentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.ResourceVisibilityResolverImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicy;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.test.context.bean.override.mockito.MockReset;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Assembles the app management facades behind the REAL method-security chain: {@link EnableMethodSecurity} with the
 * production {@link AutomationMethodSecurityConfiguration} (expression root and permission evaluator), the EE
 * {@link PermissionServiceImpl}, its {@link WorkspaceScopeCache} and {@link PermissionScopeRegistry} fed by the
 * production scope providers (so {@code APP_MANAGE} is ADMIN and {@code CONNECTION_EDIT} is EDITOR because the
 * providers say so, not because a stub does), the EE {@link ResourceVisibilityResolverImpl}, and the production App,
 * AppInstance and Connection ownership, environment and visibility resolvers.
 *
 * <p>
 * Only the data underneath is stubbed: who the current user is ({@link UserService}), which workspaces they belong to
 * and with which role ({@link WorkspaceUserRepository}, {@link WorkspaceUserService}, {@link WorkspaceFacade}), the
 * grants ({@link ResourceGrantService}), and the app and connection rows the resolvers read
 * ({@link AppInstanceService}, {@link AppService}, {@link ConnectionService}, {@link WorkspaceConnectionRepository}),
 * and the app's binding services and resolvers. Every mock is reset after each test.
 *
 * <p>
 * It lives in {@code automation-app-graphql}'s tests, the one module that can carry both sides: the real permission
 * chain is the EE configuration service ({@code PermissionServiceImpl}, the scope registry and providers) plus the CE
 * configuration service (the expression root and the Connection resolvers), and putting those on
 * {@code automation-app-service}'s test classpath, or the app service on theirs, adds Liquibase changelogs that
 * reference tables the other side's IntTests never create. This module has no Liquibase-backed tests.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableMethodSecurity
@Import({
    AppAgentFacadeImpl.class,
    AppApiCollectionFacadeImpl.class, AppBindableApiCollectionsImpl.class, AppConfirmedNeedsFacadeImpl.class,
    AppCallRateLimiterImpl.class, AppConnectionUsabilityImpl.class, AppPreviewFacadeImpl.class,
    AppDataTableFacadeImpl.class, AppDeploymentFacadeImpl.class, AppDeploymentSynchronizerImpl.class,
    AppDraftFacadeImpl.class, AppLiveVersions.class, AppReleaseQueue.class, AppReleaseStarter.class,
    AppFacadeImpl.class, AppInstanceClientAccessChecker.class,
    AppInstanceEnvironmentResolver.class,
    AppInstanceFacadeImpl.class, AppInstanceInvocationLogAccess.class, AppInstanceOwnershipResolver.class,
    AppInstanceViewability.class,
    AppInstanceVisibilityPolicy.class,
    AppInstanceVisibilityProvider.class, AppOwnershipResolver.class, AppPermissionScopeProvider.class,
    AppPortalFacadeImpl.class, AppProjectAccess.class, AppProjectVisibilityImpl.class, AppRemover.class,
    AppSharingFacadeImpl.class,
    AppVisibilityProvider.class,
    AppWorkflowFacadeImpl.class, ByteChefAppBuilderFacadeImpl.class,
    ByteChefAppCallAuthorizerImpl.class,
    ByteChefAppPreviewReportFacadeImpl.class, ByteChefAppPreviewSelectionFacadeImpl.class,
    ByteChefAppPublishFacadeImpl.class,
    ByteChefAppSourceFacadeImpl.class, ByteChefAppSourceToolChangeGuard.class,
    ConnectionEnvironmentResolver.class, ConnectionOwnershipResolver.class, ConnectionPermissionScopeProvider.class,
    ConnectionVisibilityProvider.class, CurrentUserResolverImpl.class, DeploymentPermissionScopeProvider.class,
    PermissionScopeRegistry.class, PermissionServiceImpl.class, ResourceVisibilityResolverImpl.class,
    ProjectOwnershipResolver.class, ProjectVisibilityProvider.class, WorkspaceOwnershipResolver.class,
    WorkspaceScopeCache.class
})
@ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
public class AppAuthorizationTestConfiguration {

    @Bean
    ActionDefinitionService actionDefinitionService() {
        return resettingMock(ActionDefinitionService.class);
    }

    @Bean
    ApiCollectionService apiCollectionService() {
        return resettingMock(ApiCollectionService.class);
    }

    @Bean
    EnvironmentService environmentService() {
        return mock(EnvironmentService.class, Mockito.CALLS_REAL_METHODS);
    }

    @Bean
    AiAgentService aiAgentService() {
        return resettingMock(AiAgentService.class);
    }

    @Bean
    AppAgentAbilitiesReader appAgentAbilitiesReader() {
        return resettingMock(AppAgentAbilitiesReader.class);
    }

    @Bean
    AppAgentResolver appAgentResolver() {
        return resettingMock(AppAgentResolver.class);
    }

    @Bean
    AppAgentService appAgentService() {
        return resettingMock(AppAgentService.class);
    }

    @Bean
    AppApiCollectionResolver appApiCollectionResolver() {
        return resettingMock(AppApiCollectionResolver.class);
    }

    @Bean
    AppApiCollectionService appApiCollectionService() {
        return resettingMock(AppApiCollectionService.class);
    }

    @Bean
    ApplicationProperties applicationProperties() {
        return new ApplicationProperties();
    }

    @Bean
    AppPreviewMessageService appPreviewMessageService() {
        return new InMemoryAppPreviewMessageService();
    }

    @Bean
    AppAuditPublisher appAuditPublisher() {
        return resettingMock(AppAuditPublisher.class);
    }

    @Bean
    AppBuilderPlanService appBuilderPlanService() {
        return resettingMock(AppBuilderPlanService.class);
    }

    @Bean
    AppCallableWorkflowResolver appCallableWorkflowResolver() {
        return resettingMock(AppCallableWorkflowResolver.class);
    }

    @Bean
    AppDeploymentStatusJob appDeploymentStatusJob() {
        return resettingMock(AppDeploymentStatusJob.class);
    }

    @Bean
    AppInstanceClients appInstanceClients() {
        return resettingMock(AppInstanceClients.class);
    }

    @Bean
    AppMovedLinks appMovedLinks() {
        return resettingMock(AppMovedLinks.class);
    }

    @Bean
    AppNeedFillings appNeedFillings() {
        return resettingMock(AppNeedFillings.class);
    }

    @Bean
    AppNeedsProposals appNeedsProposals() {
        return resettingMock(AppNeedsProposals.class);
    }

    @Bean
    AppPreviews appPreviews() {
        return resettingMock(AppPreviews.class);
    }

    @Bean
    AppConnectionService appConnectionService() {
        return resettingMock(AppConnectionService.class);
    }

    @Bean
    AppDataTableService appDataTableService() {
        return resettingMock(AppDataTableService.class);
    }

    @Bean
    AppDeploymentService appDeploymentService() {
        return resettingMock(AppDeploymentService.class);
    }

    @Bean
    AppFavoriteService appFavoriteService() {
        return resettingMock(AppFavoriteService.class);
    }

    @Bean
    AppFileStorage appFileStorage() {
        return resettingMock(AppFileStorage.class);
    }

    @Bean
    AppInstanceService appInstanceService() {
        return resettingMock(AppInstanceService.class);
    }

    @Bean
    AppInstanceUsageService appInstanceUsageService() {
        return resettingMock(AppInstanceUsageService.class);
    }

    @Bean
    AppService appService() {
        return resettingMock(AppService.class);
    }

    @Bean
    AppVersionService appVersionService() {
        return resettingMock(AppVersionService.class);
    }

    @Bean
    AppWorkflowService appWorkflowService() {
        return resettingMock(AppWorkflowService.class);
    }

    @Bean
    ByteChefAppPlanAgents byteChefAppPlanAgents() {
        return resettingMock(ByteChefAppPlanAgents.class);
    }

    @Bean
    ByteChefAppPlanReviewer byteChefAppPlanReviewer() {
        return resettingMock(ByteChefAppPlanReviewer.class);
    }

    @Bean
    ByteChefAppWorkflowDeployer byteChefAppWorkflowDeployer() {
        return resettingMock(ByteChefAppWorkflowDeployer.class);
    }

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    CallableWorkflowChecker callableWorkflowChecker() {
        return resettingMock(CallableWorkflowChecker.class);
    }

    @Bean
    CategoryService categoryService() {
        return resettingMock(CategoryService.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return resettingMock(ClusterElementDefinitionService.class);
    }

    @Bean
    ComponentDefinitionService componentDefinitionService() {
        return resettingMock(ComponentDefinitionService.class);
    }

    @Bean
    ConnectionService connectionService() {
        return resettingMock(ConnectionService.class);
    }

    @Bean
    CustomRoleScopeResolver customRoleScopeResolver() {
        return resettingMock(CustomRoleScopeResolver.class);
    }

    @Bean
    EmbeddedScopeCacheService embeddedScopeCacheService() {
        return resettingMock(EmbeddedScopeCacheService.class);
    }

    @Bean
    EmbeddedUserRepository embeddedUserRepository() {
        return resettingMock(EmbeddedUserRepository.class);
    }

    @Bean
    PlatformTransactionManager platformTransactionManager() {
        return resettingMock(PlatformTransactionManager.class);
    }

    @Bean
    ProjectDeploymentService projectDeploymentService() {
        return resettingMock(ProjectDeploymentService.class);
    }

    @Bean
    ProjectOwnershipService projectOwnershipService() {
        return resettingMock(ProjectOwnershipService.class);
    }

    @Bean
    ProjectRepository projectRepository() {
        return resettingMock(ProjectRepository.class);
    }

    @Bean
    ProjectService projectService() {
        return resettingMock(ProjectService.class);
    }

    @Bean
    ProjectWorkflowService projectWorkflowService() {
        return resettingMock(ProjectWorkflowService.class);
    }

    @Bean
    ResourceGrantService resourceGrantService() {
        return resettingMock(ResourceGrantService.class);
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry(
        List<ResourceVisibilityPolicy> resourceVisibilityPolicies) {

        return new ResourceVisibilityPolicyRegistry(resourceVisibilityPolicies);
    }

    @Bean
    TagService tagService() {
        return resettingMock(TagService.class);
    }

    @Bean
    UserService userService() {
        return resettingMock(UserService.class);
    }

    @Bean
    WorkflowService workflowService() {
        return resettingMock(WorkflowService.class);
    }

    @Bean
    WorkspaceConnectionFacade workspaceConnectionFacade() {
        return resettingMock(WorkspaceConnectionFacade.class);
    }

    @Bean
    WorkspaceFacade workspaceFacade() {
        return resettingMock(WorkspaceFacade.class);
    }

    @Bean
    WorkspaceConnectionRepository workspaceConnectionRepository() {
        return resettingMock(WorkspaceConnectionRepository.class);
    }

    @Bean
    WorkspaceUserRepository workspaceUserRepository() {
        return resettingMock(WorkspaceUserRepository.class);
    }

    @Bean
    WorkspaceUserService workspaceUserService() {
        return resettingMock(WorkspaceUserService.class);
    }

    private static <T> T resettingMock(Class<T> type) {
        return mock(type, MockReset.withSettings(MockReset.AFTER));
    }
}
