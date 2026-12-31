/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.tool.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.ee.embedded.ai.mcp.event.McpToolBeforeDeleteEventListener;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationProjectConfigurationFacadeImpl;
import com.bytechef.ee.embedded.ai.mcp.facade.McpAutomationRowFacadeImpl;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceConfigurationFacadeImpl;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacadeImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpAutomationProjectConfigurationServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpAutomationProjectConfigurationWorkflowServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpConnectedUserProjectWorkflowServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolServiceImpl;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.config.EmbeddedOwnerContributorConfiguration;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationDTOAssembler;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceConfigurationFacadeImpl;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceJobCleanup;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowServiceImpl;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserSecurity;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionImpl;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.service.ConnectionServiceImpl;
import com.bytechef.platform.mcp.facade.McpServerAccessFacadeImpl;
import com.bytechef.platform.mcp.service.McpComponentServiceImpl;
import com.bytechef.platform.mcp.service.McpServerServiceImpl;
import com.bytechef.platform.mcp.service.McpToolServiceImpl;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = "com.bytechef.ee.embedded.ai.mcp.facade", useDefaultFilters = false,
    includeFilters = @Filter(
        type = FilterType.REGEX,
        pattern = ".*\\.(EmbeddedMcpReader|EmbeddedMcpServerFacadeImpl|"
            + "McpIntegrationInstanceConfigurationWorkflowFacadeImpl|McpServerMembership)"))
@EnableAutoConfiguration
@EnableMethodSecurity
@Import({
    AutomationProjectConfigurationServiceImpl.class, ConnectedUserProjectConfigurationServiceImpl.class,
    ConnectedUserProjectServiceImpl.class, ConnectedUserProjectWorkflowServiceImpl.class, ConnectedUserSecurity.class,
    ConnectionServiceImpl.class, EmbeddedOwnerContributorConfiguration.class,
    EncryptionImpl.class, IntegrationInstanceConfigurationDTOAssembler.class,
    IntegrationInstanceConfigurationFacadeImpl.class, IntegrationInstanceConfigurationServiceImpl.class,
    IntegrationInstanceConfigurationWorkflowServiceImpl.class, IntegrationInstanceJobCleanup.class,
    IntegrationInstanceServiceImpl.class, IntegrationInstanceWorkflowServiceImpl.class,
    IntegrationServiceImpl.class, IntegrationWorkflowServiceImpl.class,
    JacksonConfiguration.class, LiquibaseConfiguration.class, McpAutomationProjectConfigurationFacadeImpl.class,
    McpAutomationProjectConfigurationServiceImpl.class, McpAutomationProjectConfigurationWorkflowServiceImpl.class,
    McpAutomationRowFacadeImpl.class, McpComponentServiceImpl.class, McpConnectedUserProjectWorkflowServiceImpl.class,
    McpIntegrationComponentServiceImpl.class, McpIntegrationInstanceConfigurationFacadeImpl.class,
    McpIntegrationInstanceConfigurationServiceImpl.class, McpIntegrationInstanceConfigurationWorkflowServiceImpl.class,
    McpIntegrationInstanceRowFacadeImpl.class,
    McpIntegrationInstanceToolServiceImpl.class, McpIntegrationInstanceWorkflowServiceImpl.class,
    McpServerAccessFacadeImpl.class, McpServerServiceImpl.class, McpToolBeforeDeleteEventListener.class,
    McpToolServiceImpl.class, ProjectServiceImpl.class, ProjectWorkflowServiceImpl.class
})
@Configuration
public class EmbeddedMcpToolIntTestConfiguration {

    @Bean
    CacheManager cacheManager() {
        return new ConcurrentMapCacheManager();
    }

    @Bean
    CategoryService categoryService() {
        return mock(CategoryService.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService() {
        return mock(ClusterElementDefinitionService.class);
    }

    @Bean
    ComponentConnectionFacade componentConnectionFacade() {
        return mock(ComponentConnectionFacade.class);
    }

    @Bean
    ComponentDefinitionService componentDefinitionService() {
        return mock(ComponentDefinitionService.class);
    }

    @Bean
    ConnectedUserService connectedUserService() {
        return mock(ConnectedUserService.class);
    }

    @Bean
    ConnectionDefinitionService connectionDefinitionService() {
        ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(connectionDefinitionService.getConnectionDefinition(anyString(), any()))
            .thenReturn(mock(ConnectionDefinition.class));

        return connectionDefinitionService;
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
    EnvironmentService environmentService() {
        return mock(EnvironmentService.class);
    }

    @Bean
    IntegrationInstanceFacade integrationInstanceFacade() {
        return mock(IntegrationInstanceFacade.class);
    }

    @Bean
    JobFacade jobFacade() {
        return mock(JobFacade.class);
    }

    @Bean
    JobService jobService() {
        return mock(JobService.class);
    }

    @Bean
    OAuth2Service oAuth2Service() {
        return mock(OAuth2Service.class);
    }

    @Bean
    PrincipalJobFacade principalJobFacade() {
        return mock(PrincipalJobFacade.class);
    }

    @Bean
    PrincipalJobService principalJobService() {
        return mock(PrincipalJobService.class);
    }

    @Bean
    PermissionService permissionService() {
        return mock(PermissionService.class);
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
    TriggerExecutionService triggerExecutionService() {
        return mock(TriggerExecutionService.class);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class EmbeddedMcpToolIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final Encryption encryption;
        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public EmbeddedMcpToolIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
            this.encryption = encryption;
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                new EncryptedStringToMapWrapperConverter(encryption, objectMapper),
                new MapWrapperToStringConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
        }
    }
}
