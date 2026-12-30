/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.usage.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.data.jdbc.converter.EncryptedMapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.EncryptedStringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationServiceImpl;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserServiceImpl;
import com.bytechef.ee.tenant.multi.sql.MultiTenantDataSource;
import com.bytechef.encryption.Encryption;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import javax.sql.DataSource;
import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.encryption", "com.bytechef.ee.embedded.ai.usage", "com.bytechef.ee.platform.ai.usage"
    },
    excludeFilters = @Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class))
@EnableAutoConfiguration
@Import({
    ConnectedUserProjectServiceImpl.class, ConnectedUserServiceImpl.class,
    IntegrationInstanceConfigurationServiceImpl.class, IntegrationInstanceServiceImpl.class,
    IntegrationServiceImpl.class, JacksonConfiguration.class, LiquibaseConfiguration.class,
    PostgreSQLContainerConfiguration.class
})
@Configuration
public class EmbeddedAiUsageIntTestConfiguration {

    public static final List<String> TENANT_IDS = List.of("acme", "globex");

    @Bean
    ApplicationProperties applicationProperties() {
        return new ApplicationProperties();
    }

    @Bean
    EncryptionKey encryptionKey() {
        return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
    }

    @Bean
    ModelCatalog modelCatalog() {
        return mock(ModelCatalog.class);
    }

    @Bean
    static BeanPostProcessor multiTenantDataSourceBeanPostProcessor() {
        return new BeanPostProcessor() {

            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource && !(bean instanceof MultiTenantDataSource)) {
                    return new MultiTenantDataSource(dataSource, new TenantAccessGuard(() -> null));
                }

                return bean;
            }
        };
    }

    @Bean
    ProjectOwnershipService projectOwnershipService() {
        return mock(ProjectOwnershipService.class);
    }

    @Bean
    ProjectService projectService() {
        return mock(ProjectService.class);
    }

    @Bean
    ProjectWorkflowService projectWorkflowService() {
        return mock(ProjectWorkflowService.class);
    }

    @Bean
    @DependsOn("liquibase")
    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    InitializingBean tenantSchemas(DataSource dataSource, ResourceLoader resourceLoader) {
        return () -> {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

            for (String tenantId : TENANT_IDS) {
                String databaseSchema = TenantContext.callWithTenantId(
                    tenantId, TenantContext::getCurrentDatabaseSchema);

                jdbcTemplate.execute("CREATE SCHEMA " + databaseSchema);

                TenantContext.callWithTenantId(
                    tenantId, () -> createTables(databaseSchema, dataSource, resourceLoader));
            }
        };
    }

    @Bean
    UserService userService() {
        return mock(UserService.class);
    }

    private static SpringLiquibase createTables(
        String databaseSchema, DataSource dataSource, ResourceLoader resourceLoader) throws LiquibaseException {

        SpringLiquibase springLiquibase = new SpringLiquibase();

        springLiquibase.setChangeLog("classpath:config/liquibase/master.xml");
        springLiquibase.setContexts("multitenant");
        springLiquibase.setDataSource(dataSource);
        springLiquibase.setDefaultSchema(databaseSchema);
        springLiquibase.setResourceLoader(resourceLoader);

        springLiquibase.afterPropertiesSet();

        return springLiquibase;
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class EmbeddedAiUsageIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final Encryption encryption;
        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public EmbeddedAiUsageIntTestJdbcConfiguration(Encryption encryption, ObjectMapper objectMapper) {
            this.encryption = encryption;
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new EncryptedMapWrapperToStringConverter(encryption, objectMapper),
                new EncryptedStringToMapWrapperConverter(encryption, objectMapper),
                new MapWrapperToStringConverter(objectMapper),
                new StringToMapWrapperConverter(objectMapper));
        }
    }
}
