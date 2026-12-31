/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

import com.bytechef.automation.configuration.service.DefaultResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolverImpl;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.audit.AppAuditPublisherImpl;
import com.bytechef.ee.automation.app.contributor.AppProjectContentChangeChecker;
import com.bytechef.ee.automation.app.contributor.AppProjectContentContributor;
import com.bytechef.ee.automation.app.deployment.AppDeploymentStatusJob;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizerImpl;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.deployment.AppReleaseStarter;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.file.storage.AppFileStorageImpl;
import com.bytechef.ee.automation.app.listener.AppProjectDeleteEventListener;
import com.bytechef.ee.automation.app.listener.AppProjectDeploymentChangeListener;
import com.bytechef.ee.automation.app.listener.AppProjectDeploymentDeleteEventListener;
import com.bytechef.ee.automation.app.listener.AppProjectPublishPreListener;
import com.bytechef.ee.automation.app.listener.AppProjectVersionDeleteEventListener;
import com.bytechef.ee.automation.app.listener.ByteChefAppAssetFileDeletedListener;
import com.bytechef.ee.automation.app.promotion.AppProjectDeploymentPromotionExtension;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.reach.AppReachResolverImpl;
import com.bytechef.ee.automation.app.security.AppCallRateLimiterImpl;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizerImpl;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolverImpl;
import com.bytechef.ee.automation.configuration.event.ProjectGitSyncEventListenerImpl;
import com.bytechef.ee.automation.configuration.facade.ProjectGitFacadeImpl;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestConfiguration;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.file.storage.FileStorageServiceRegistry;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.List;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.automation.assetfile", "com.bytechef.automation.configuration", "com.bytechef.commons.util",
        "com.bytechef.ee.automation.app.repository", "com.bytechef.ee.automation.app.service",
        "com.bytechef.ee.automation.configuration.promotion", "com.bytechef.ee.automation.promotion.facade",
        "com.bytechef.encryption", "com.bytechef.jackson.config", "com.bytechef.platform.category",
        "com.bytechef.platform.configuration.workflow.diff", "com.bytechef.platform.connection",
        "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(
        type = FilterType.REGEX,
        pattern = "com\\.bytechef\\.automation\\.configuration\\.facade\\.AutomationSearchFacadeImpl"))
@Configuration
@EnableAutoConfiguration
@Import({
    AppAgentResolverImpl.class, AppApiCollectionResolver.class, AppBindableApiCollectionsImpl.class,
    AppLinkedTables.class,
    AppNeedFillings.class, AppNeedsProposals.class, AppPreviews.class,
    AppConfirmedNeedsFacadeImpl.class, AppDeploymentFacadeImpl.class, AppDeploymentStatusJob.class,
    AppDeploymentSynchronizerImpl.class, AppInstanceFacadeImpl.class, AppPreviewFacadeImpl.class,
    AppProjectDeployments.class, AppProjectDeploymentChangeListener.class,
    AppProjectDeploymentPromotionExtension.class,
    AppProjectDeploymentDeleteEventListener.class, AppCallableWorkflowResolverImpl.class,
    AppConnectionUsabilityImpl.class, AppDraftFacadeImpl.class,
    AppCallRateLimiterImpl.class, AppFacadeImpl.class, AppInstanceClients.class, AppInstanceViewability.class,
    AppLiveVersions.class,
    AppMovedLinks.class,
    AppProjectAccess.class,
    AppProjectContentChangeChecker.class, AppProjectContentContributor.class, AppProjectContents.class,
    AppProjectDeleteEventListener.class, AppProjectPublishPreListener.class, AppProjectPublisher.class,
    AppReachResolverImpl.class, AppReleaseQueue.class, AppReleaseStarter.class,
    AppProjectVersionDeleteEventListener.class, AppProjectVisibilityImpl.class, AppPublishReviewFacadeImpl.class,
    AppRemover.class, ByteChefAppAssetFileDeletedListener.class, ByteChefAppBuilderFacadeImpl.class,
    ByteChefAppCallAuthorizerImpl.class,
    ByteChefAppPlanAgents.class, ByteChefAppPlanReviewer.class, ByteChefAppPublishFacadeImpl.class,
    ByteChefAppSourceFacadeImpl.class,
    ByteChefAppWorkflowDeployer.class,
    ProjectGitFacadeImpl.class,
    ProjectGitSyncEventListenerImpl.class
})
public class AppProjectIntTestConfiguration {

    @Bean
    ActionDefinitionService actionDefinitionService() {
        return mock(ActionDefinitionService.class);
    }

    @Bean
    AppAgentAbilitiesReader appAgentAbilitiesReader() {
        return mock(AppAgentAbilitiesReader.class);
    }

    @Bean
    AppAuditPublisher appAuditPublisher(ApplicationEventPublisher applicationEventPublisher) {
        return spy(new AppAuditPublisherImpl(applicationEventPublisher));
    }

    @Bean
    AppFileStorage appFileStorage() {
        return new AppFileStorageImpl(new Base64FileStorageService());
    }

    @Bean
    ApiCollectionService apiCollectionService() {
        return mock(ApiCollectionService.class);
    }

    @Bean("appExecutor")
    SimpleAsyncTaskExecutor appExecutor() {
        return new SimpleAsyncTaskExecutor("app-");
    }

    @Bean
    ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler threadPoolTaskScheduler = new ThreadPoolTaskScheduler();

        threadPoolTaskScheduler.setThreadNamePrefix("app-test-scheduling-");

        return threadPoolTaskScheduler;
    }

    @Bean
    ComponentDefinitionService componentDefinitionService() {
        return mock(ComponentDefinitionService.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return mock(ClusterElementDefinitionService.class);
    }

    @Bean
    FileStorageServiceRegistry fileStorageServiceRegistry() {
        return new FileStorageServiceRegistry(List.of(new Base64FileStorageService()));
    }

    @Bean
    RecordingAppDeploymentProvider recordingAppDeploymentProvider() {
        return new RecordingAppDeploymentProvider();
    }

    @Bean
    ResourceGrantService resourceGrantService() {
        return mock(ResourceGrantService.class);
    }

    @Bean
    ResourceVisibilityResolver resourceVisibilityResolver() {
        return new DefaultResourceVisibilityResolver();
    }

    @Bean
    WorkspaceDataTableFacade workspaceDataTableFacade() {
        return mock(WorkspaceDataTableFacade.class);
    }

    @Import(PromotionIntTestConfiguration.class)
    static class SharedPromotionIntTestConfiguration {
    }
}
