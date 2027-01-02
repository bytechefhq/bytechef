/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.config;

import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.automation.configuration.service.WorkspaceServiceImpl;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.facade.WorkflowFacadeImpl;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.web.expression.PlatformUserSecurity;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.automation.configuration", "com.bytechef.encryption", "com.bytechef.jackson.config",
        "com.bytechef.platform.category", "com.bytechef.platform.configuration.service",
        "com.bytechef.platform.configuration.workflow.diff", "com.bytechef.platform.connection",
        "com.bytechef.platform.tag"
    },
    excludeFilters = @Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class))
@EnableAutoConfiguration
@EnableConfigurationProperties(ApplicationProperties.class)
@EnableMethodSecurity
@Import({
    AuditAspect.class, AuditCaptureAspect.class, AuditEventServiceImpl.class, AuditMapperResolver.class,
    CacheConfiguration.class, EmbeddedOwnerContributorsTestConfiguration.class, LiquibaseConfiguration.class,
    OrganizationTemplateIntTestConfiguration.OrganizationTemplateJdbcConfiguration.class,
    PermissionScopeRegistry.class, PermissionServiceImpl.class, PlatformUserSecurity.class,
    PostgreSQLContainerConfiguration.class,
    WorkspaceScopeCache.class, WorkspaceServiceImpl.class
})
@SpringBootConfiguration
public class OrganizationTemplateIntTestConfiguration {

    public static final String FIRST_TENANT_ID = "acme";
    public static final String SECOND_TENANT_ID = "globex";
    public static final List<String> TENANT_IDS = List.of(FIRST_TENANT_ID, SECOND_TENANT_ID);

    @Bean
    static BeanPostProcessor tenantDataSourceBeanPostProcessor() {
        return new BeanPostProcessor() {

            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource && !(bean instanceof TenantDataSource)) {
                    return new TenantDataSource(dataSource);
                }

                return bean;
            }
        };
    }

    @Bean
    EncryptionKey encryptionKey() {
        return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
    }

    @Bean
    Evaluator evaluator() {
        return SpelEvaluator.create();
    }

    @Bean
    SharedTemplateFileStorage sharedTemplateFileStorage() {
        return mock(SharedTemplateFileStorage.class);
    }

    @Bean
    @DependsOn("liquibase")
    InitializingBean tenantSchemas(DataSource dataSource, ResourceLoader resourceLoader) {
        return () -> {
            for (String tenantId : TENANT_IDS) {
                TenantContext.runWithTenantId(tenantId, () -> createTenantSchema(dataSource, resourceLoader));
            }
        };
    }

    @Bean
    WorkflowFacade workflowFacade(
        ComponentConnectionFacade componentConnectionFacade, ComponentDefinitionService componentDefinitionService,
        WorkflowValidatorFacade workflowValidatorFacade, WorkflowService workflowService) {

        return new WorkflowFacadeImpl(
            componentConnectionFacade, componentDefinitionService, workflowValidatorFacade, workflowService);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @Bean
    WorkflowValidatorFacade workflowValidatorFacade() {
        return mock(WorkflowValidatorFacade.class);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private static void createTenantSchema(DataSource dataSource, ResourceLoader resourceLoader) throws Exception {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        String databaseSchema = TenantContext.getCurrentDatabaseSchema();

        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS " + databaseSchema);

        SpringLiquibase springLiquibase = new SpringLiquibase();

        springLiquibase.setChangeLog("classpath:config/liquibase/master.xml");
        springLiquibase.setContexts("multitenant");
        springLiquibase.setDataSource(dataSource);
        springLiquibase.setDefaultSchema(databaseSchema);
        springLiquibase.setResourceLoader(resourceLoader);

        springLiquibase.afterPropertiesSet();
    }

    private static final class TenantDataSource extends BaseDataSource {

        private TenantDataSource(DataSource dataSource) {
            super(dataSource);
        }
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    static class OrganizationTemplateJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final Encryption encryption;
        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        OrganizationTemplateJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
            this.encryption = encryption;
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                new EncryptedStringToMapWrapperConverter(encryption, objectMapper),
                new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
        }
    }
}
