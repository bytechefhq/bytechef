/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.config;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.callback.ProjectWorkflowCallback;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditMapper;
import com.bytechef.ee.automation.configuration.facade.PermissionFacadeImpl;
import com.bytechef.ee.automation.configuration.security.scope.A2aPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ApiKeyPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ConnectionPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.DeploymentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ExecutionPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.McpPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkflowPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.encryption.Encryption;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.service.UserServiceImpl;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Shared context for the workspace permission IntTests: the real permission, scope-cache and audit-mapper beans over
 * the real repositories, the production cache configuration (Caffeine with the tenant key generator) and the Postgres
 * Testcontainer migrated by the real Liquibase changelog.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@EnableAutoConfiguration
@EnableMethodSecurity
@Import({
    A2aPermissionScopeProvider.class, ApiKeyPermissionScopeProvider.class, CacheConfiguration.class,
    ConnectionPermissionScopeProvider.class, CurrentUserResolverImpl.class, DeploymentPermissionScopeProvider.class,
    EmbeddedOwnerContributorsTestConfiguration.class, EmbeddedScopeCacheService.class,
    ExecutionPermissionScopeProvider.class, LiquibaseConfiguration.class, McpPermissionScopeProvider.class,
    PermissionFacadeImpl.class, PermissionScopeRegistry.class, PermissionServiceImpl.class,
    PostgreSQLContainerConfiguration.class,
    ProjectCallback.class, ProjectPermissionScopeProvider.class, ProjectServiceImpl.class,
    ProjectWorkflowCallback.class,
    WorkflowPermissionScopeProvider.class,
    WorkspacePermissionIntTestConfiguration.WorkspacePermissionJdbcConfiguration.class,
    WorkspaceScopeCache.class, WorkspaceUserAuditMapper.class
})
@SpringBootConfiguration
public class WorkspacePermissionIntTestConfiguration {

    public static final long CUSTOM_ROLE_ID = 900L;
    public static final String CUSTOM_ROLE_SCOPE = "PROJECT_SETTINGS";

    @Bean
    ApplicationProperties applicationProperties() {
        return new ApplicationProperties();
    }

    @Bean
    Encryption encryption() {
        return mock(Encryption.class);
    }

    @Bean
    CustomRoleScopeResolver customRoleScopeResolver() {
        return customRoleId -> customRoleId == CUSTOM_ROLE_ID ? Optional.of(Set.of(CUSTOM_ROLE_SCOPE))
            : Optional.empty();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry() {
        return new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy()));
    }

    @Bean
    ResourceVisibilityResolver resourceVisibilityResolver() {
        return mock(ResourceVisibilityResolver.class);
    }

    @Bean
    UserService userService(
        ApplicationEventPublisher applicationEventPublisher, AuthorityRepository authorityRepository,
        CacheManager cacheManager, PasswordEncoder passwordEncoder,
        PersistentTokenRepository persistentTokenRepository, PlatformTransactionManager transactionManager,
        UserRepository userRepository) {

        return new UserServiceImpl(
            applicationEventPublisher, new ApplicationProperties(), authorityRepository, cacheManager, passwordEncoder,
            persistentTokenRepository, transactionManager, mock(TenantService.class), userRepository);
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    static class WorkspacePermissionJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        WorkspacePermissionJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new MapWrapperToStringConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
        }
    }
}
