/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.DefaultResourceVisibilityResolver;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.audit.AppAuditPublisherImpl;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizerImpl;
import com.bytechef.ee.automation.app.deployment.ByteChefAppBindingSetsImpl;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacadeImpl;
import com.bytechef.ee.automation.app.facade.ByteChefAppDeployerImpl;
import com.bytechef.ee.automation.app.security.AppConnectionUsabilityImpl;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppProjectVisibilityImpl;
import com.bytechef.ee.automation.app.workflow.AppApiCollectionResolver;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollectionsImpl;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolverImpl;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestConfiguration;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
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
        "com.bytechef.ee.automation.app.promotion", "com.bytechef.ee.automation.app.repository",
        "com.bytechef.ee.automation.app.service",
        "com.bytechef.encryption", "com.bytechef.jackson.config", "com.bytechef.platform.category",
        "com.bytechef.platform.configuration.workflow.diff", "com.bytechef.platform.connection",
        "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(
        type = FilterType.REGEX,
        pattern = "com\\.bytechef\\.automation\\.configuration\\.facade\\.AutomationSearchFacadeImpl"))
@EnableAutoConfiguration
@Import({
    AppApiCollectionResolver.class, AppAuditPublisherImpl.class, AppBindableApiCollectionsImpl.class,
    AppCallableWorkflowResolverImpl.class, AppConnectionUsabilityImpl.class, AppDeploymentFacadeImpl.class,
    AppDeploymentSynchronizerImpl.class, AppInstanceClients.class, AppProjectVisibilityImpl.class,
    AutomationMethodSecurityConfiguration.class, ByteChefAppBindingSetsImpl.class, ByteChefAppDeployerImpl.class,
    WorkspaceConnectionEnvironmentMapper.class
})
@Configuration
public class AppInstancePromotionIntTestConfiguration {

    @Bean
    ApiCollectionService apiCollectionService() {
        return mock(ApiCollectionService.class);
    }

    @Bean
    StubAppDeploymentProvider stubAppDeploymentProvider() {
        return new StubAppDeploymentProvider();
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

    @ComponentScan(
        basePackages = "com.bytechef.ee.automation.app.facade", useDefaultFilters = false,
        includeFilters = @Filter(
            type = FilterType.REGEX,
            pattern = "com\\.bytechef\\.ee\\.automation\\.app\\.facade\\.AppInstance(FacadeImpl|Viewability)"))
    @Configuration
    static class AppInstanceFacadeIntTestConfiguration {
    }

    @Import(PromotionIntTestConfiguration.class)
    static class SharedPromotionIntTestConfiguration {
    }
}
