/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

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
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreator;
import com.bytechef.automation.configuration.service.ProjectWorkflowCreatorImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacadeImpl;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.callback.IntegrationWorkflowCallback;
import com.bytechef.ee.embedded.configuration.config.EmbeddedOwnerContributorConfiguration;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacadeImpl;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectConfigurationResolver;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacadeImpl;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserReferenceDeploymentManagerTestConfiguration;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserReferenceRolloutManager;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacadeImpl;
import com.bytechef.ee.embedded.configuration.facade.IntegrationFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacade;
import com.bytechef.ee.embedded.configuration.facade.WorkflowComponentResolver;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationCodeWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowServiceImpl;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacadeImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerServiceImpl;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorageImpl;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionImpl;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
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
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableAutoConfiguration(
    excludeName = "org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration")
@EnableConfigurationProperties(ApplicationProperties.class)
@Import({
    AutomationProjectCodeWorkflowFacadeImpl.class, AutomationProjectConfigurationServiceImpl.class,
    AutomationProjectFacadeImpl.class, AutomationProjectServiceImpl.class, CodeWorkflowContainerFacadeImpl.class,
    ConnectedUserReferenceDeploymentManagerTestConfiguration.class, CodeWorkflowContainerServiceImpl.class,
    EmbeddedOwnerContributorConfiguration.class, EncryptionImpl.class, IntegrationCodeWorkflowFacadeImpl.class,
    IntegrationCodeWorkflowServiceImpl.class, IntegrationServiceImpl.class, IntegrationWorkflowCallback.class,
    IntegrationWorkflowServiceImpl.class, LiquibaseConfiguration.class, ProjectCallback.class,
    ProjectCodeWorkflowDraftFacadeImpl.class, ProjectCodeWorkflowServiceImpl.class, ProjectServiceImpl.class,
    ProjectWorkflowCallback.class, ProjectWorkflowServiceImpl.class, WorkflowCallback.class
})
@Configuration
public class EmbeddedConfigurationToolIntTestConfiguration {

    @Bean
    AutomationProjectConfigurationFacade automationProjectConfigurationFacade() {
        return mock(AutomationProjectConfigurationFacade.class);
    }

    @Bean
    AutomationProjectConfigurationResolver automationProjectConfigurationResolver() {
        return mock(AutomationProjectConfigurationResolver.class);
    }

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    CategoryService categoryService() {
        return mock(CategoryService.class);
    }

    @Bean
    CodeWorkflowFileStorage codeWorkflowFileStorage() {
        return new CodeWorkflowFileStorageImpl(new Base64FileStorageService());
    }

    @Bean
    ConnectedUserReferenceRolloutManager connectedUserReferenceRolloutManager() {
        return mock(ConnectedUserReferenceRolloutManager.class);
    }

    @Bean
    ConnectedUserService connectedUserService() {
        return mock(ConnectedUserService.class);
    }

    @Bean
    EmbeddedPermissionEvaluator embeddedPermissionEvaluator() {
        return mock(EmbeddedPermissionEvaluator.class);
    }

    @Bean
    EncryptionKey encryptionKey() {
        return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
    }

    @Bean
    IntegrationFacade integrationFacade() {
        return mock(IntegrationFacade.class);
    }

    @Bean
    IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade() {
        return mock(IntegrationInstanceConfigurationFacade.class);
    }

    @Bean
    IntegrationInstanceConfigurationService integrationInstanceConfigurationService() {
        return mock(IntegrationInstanceConfigurationService.class);
    }

    @Bean
    ProjectCodeWorkflowFacade projectCodeWorkflowFacade() {
        return mock(ProjectCodeWorkflowFacade.class);
    }

    @Bean
    ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade() {
        return mock(ProjectVersionWorkflowChangeFacade.class);
    }

    @Bean
    ProjectWorkflowFacade projectWorkflowFacade() {
        return mock(ProjectWorkflowFacade.class);
    }

    @Bean
    ProjectWorkflowCreator projectWorkflowCreator(
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        WorkflowService workflowService) {

        return new ProjectWorkflowCreatorImpl(
            projectService, projectWorkflowService, workflowService, mock(WorkflowValidatorFacade.class));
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
    WorkflowComponentResolver workflowComponentResolver() {
        return mock(WorkflowComponentResolver.class);
    }

    @Bean
    WorkflowNodeTestOutputService workflowNodeTestOutputService() {
        return mock(WorkflowNodeTestOutputService.class);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @Bean
    WorkflowTestConfigurationService workflowTestConfigurationService() {
        return mock(WorkflowTestConfigurationService.class);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class EmbeddedConfigurationToolIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final Encryption encryption;
        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public EmbeddedConfigurationToolIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
            this.encryption = encryption;
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                new EncryptedStringToMapWrapperConverter(encryption, objectMapper),
                new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper),
                new StringToWorkflowTaskConverter(objectMapper), new WorkflowTaskToStringConverter(objectMapper));
        }
    }
}
