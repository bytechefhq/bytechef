/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.automation.configuration.service.DefaultResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.agent.AppAgentResolverImpl;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.listener.AppProjectDeleteEventListener;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.security.AppCallRateLimiterImpl;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizerImpl;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolverImpl;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestConfiguration;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.automation.configuration", "com.bytechef.commons.util",
        "com.bytechef.ee.automation.app.repository",
        "com.bytechef.ee.automation.app.service", "com.bytechef.encryption", "com.bytechef.jackson.config",
        "com.bytechef.platform.category", "com.bytechef.platform.configuration.workflow.diff",
        "com.bytechef.platform.connection", "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(
        type = FilterType.REGEX,
        pattern = "com\\.bytechef\\.automation\\.configuration\\.facade\\.AutomationSearchFacadeImpl"))
@Configuration
@EnableAutoConfiguration
@Import({
    AppAgentResolverImpl.class, AppApiCollectionResolver.class, AppBindableApiCollectionsImpl.class,
    AppLinkedTables.class,
    AppLiveVersions.class, AppNeedFillings.class,
    AppPreviews.class,
    AppCallRateLimiterImpl.class, AppCallableWorkflowResolverImpl.class, AppConnectionUsabilityImpl.class,
    AppFacadeImpl.class,
    AppInstanceClients.class, AppInstanceViewability.class,
    AppProjectAccess.class, AppProjectDeleteEventListener.class, AppProjectVisibilityImpl.class,
    AppRemover.class, ByteChefAppCallAuthorizerImpl.class
})
public class AppFacadeIntTestConfiguration {

    @Bean
    ActionDefinitionService actionDefinitionService() {
        return mock(ActionDefinitionService.class);
    }

    @Bean
    ApiCollectionService apiCollectionService() {
        return mock(ApiCollectionService.class);
    }

    @Bean
    AppAuditPublisher appAuditPublisher() {
        return mock(AppAuditPublisher.class);
    }

    @Bean
    AppCallableWorkflowResolver appCallableWorkflowResolver() {
        return mock(AppCallableWorkflowResolver.class);
    }

    @Bean
    AppFileStorage appFileStorage() {
        return mock(AppFileStorage.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return mock(ClusterElementDefinitionService.class);
    }

    @Bean
    ProjectDeleteEventListener laterProjectDeleteEventListener() {
        return mock(ProjectDeleteEventListener.class);
    }

    @Bean
    ResourceGrantService resourceGrantService() {
        return mock(ResourceGrantService.class);
    }

    @Bean
    ResourceVisibilityResolver resourceVisibilityResolver() {
        return new DefaultResourceVisibilityResolver();
    }

    @Import(PromotionIntTestConfiguration.class)
    static class SharedPromotionIntTestConfiguration {
    }
}
