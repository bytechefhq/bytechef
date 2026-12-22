/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.repository.jdbc.callback.WorkflowCallback;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.callback.ProjectWorkflowCallback;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerContributor;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwnerContributor;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacadeImpl;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacadeImpl;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowInfoSupplierImpl;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowServiceImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacadeImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerServiceImpl;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorageImpl;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableAutoConfiguration(
    excludeName = "org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration")
@EnableConfigurationProperties(ApplicationProperties.class)
@EnableMethodSecurity
@Import({
    CodeWorkflowContainerFacadeImpl.class, CodeWorkflowContainerServiceImpl.class, LiquibaseConfiguration.class,
    ProjectCallback.class, ProjectCodeWorkflowDraftFacadeImpl.class, ProjectCodeWorkflowFacadeImpl.class,
    ProjectCodeWorkflowInfoSupplierImpl.class, ProjectCodeWorkflowServiceImpl.class, ProjectServiceImpl.class,
    ProjectWorkflowCallback.class, ProjectWorkflowServiceImpl.class, WorkflowCallback.class
})
@Configuration
public class CodeWorkflowToolIntTestConfiguration {

    private static final String MATCH_NOTHING = "%1$s = 0";

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    CodeWorkflowFileStorage codeWorkflowFileStorage() {
        return new CodeWorkflowFileStorageImpl(new Base64FileStorageService());
    }

    @Bean
    ComponentConnectionFacade componentConnectionFacade() {
        return mock(ComponentConnectionFacade.class);
    }

    @Bean
    ProjectOwnerContributor embeddedAutomationProjectOwnerContributor() {
        return ProjectOwnerContributor.of(ProjectOwner.EMBEDDED_AUTOMATION_PROJECT, MATCH_NOTHING);
    }

    @Bean
    ProjectOwnerContributor embeddedConnectedUserProjectOwnerContributor() {
        return ProjectOwnerContributor.of(ProjectOwner.EMBEDDED_CONNECTED_USER_PROJECT, MATCH_NOTHING);
    }

    @Bean
    ProjectDeploymentOwnerContributor embeddedProjectDeploymentOwnerContributor() {
        return ProjectDeploymentOwnerContributor.of(ProjectDeploymentOwner.EMBEDDED, MATCH_NOTHING);
    }

    @Bean
    ProjectOwnerContributor embeddedTriggerSubscriptionProjectOwnerContributor() {
        return ProjectOwnerContributor.of(ProjectOwner.EMBEDDED_TRIGGER_SUBSCRIPTION, MATCH_NOTHING);
    }

    @Bean
    PermissionService permissionService() {
        return mock(PermissionService.class);
    }

    @Bean
    ProjectDeploymentFacade projectDeploymentFacade() {
        return mock(ProjectDeploymentFacade.class);
    }

    @Bean
    ProjectDeploymentService projectDeploymentService() {
        return mock(ProjectDeploymentService.class);
    }

    @Bean
    ProjectDeploymentWorkflowService projectDeploymentWorkflowService() {
        return mock(ProjectDeploymentWorkflowService.class);
    }

    @Bean
    ProjectFacade projectFacade() {
        return mock(ProjectFacade.class);
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry() {
        return new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy()));
    }

    @Bean
    TagService tagService() {
        return mock(TagService.class);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class CodeWorkflowToolIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public CodeWorkflowToolIntTestJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper),
                new StringToWorkflowTaskConverter(objectMapper), new WorkflowTaskToStringConverter(objectMapper));
        }
    }
}
