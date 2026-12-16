/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.config;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorageImpl;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan(
    basePackages = {
        "com.bytechef.ee.automation.ai.agent.eval.security", "com.bytechef.ee.platform.ai.agent.eval.facade",
        "com.bytechef.ee.platform.ai.agent.eval.service"
    },
    excludeFilters = @Filter(type = FilterType.REGEX, pattern = {
        ".*AiAgentEvalRunFacadeImpl", ".*Test\\$.*"
    }))
@EnableAutoConfiguration
@EnableMethodSecurity
@Import(LiquibaseConfiguration.class)
@Configuration
public class AiAgentEvalIntTestConfiguration {

    @Bean
    AiAgentEvalFileStorage aiAgentEvalFileStorage() {
        return new AiAgentEvalFileStorageImpl(new Base64FileStorageService());
    }

    @Bean
    static WorkspacePermissionEvaluator workspacePermissionEvaluator(
        ObjectProvider<PermissionService> permissionServiceProvider,
        ObjectProvider<ResourceOwnershipResolver> resourceOwnershipResolverProvider) {

        return new WorkspacePermissionEvaluator(permissionServiceProvider, resourceOwnershipResolverProvider);
    }

    @Bean
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
        WorkspacePermissionEvaluator workspacePermissionEvaluator) {

        DefaultMethodSecurityExpressionHandler expressionHandler = new DefaultMethodSecurityExpressionHandler();

        expressionHandler.setPermissionEvaluator(workspacePermissionEvaluator);

        return expressionHandler;
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class AiAgentEvalIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .build();

        @Override
        protected List<?> userConverters() {
            return List.of(
                new MapWrapperToStringConverter(OBJECT_MAPPER), new StringToMapWrapperConverter(OBJECT_MAPPER));
        }
    }

    public static class WorkspacePermissionEvaluator implements PermissionEvaluator {

        private final Set<String> grantedScopes = ConcurrentHashMap.newKeySet();
        private final ObjectProvider<PermissionService> permissionServiceProvider;
        private final ObjectProvider<ResourceOwnershipResolver> resourceOwnershipResolverProvider;

        WorkspacePermissionEvaluator(
            ObjectProvider<PermissionService> permissionServiceProvider,
            ObjectProvider<ResourceOwnershipResolver> resourceOwnershipResolverProvider) {

            this.permissionServiceProvider = permissionServiceProvider;
            this.resourceOwnershipResolverProvider = resourceOwnershipResolverProvider;
        }

        public void grant(long workspaceId, String... scopes) {
            for (String scope : scopes) {
                grantedScopes.add(workspaceId + ":" + scope);
            }
        }

        public void revokeAll() {
            grantedScopes.clear();
        }

        @Override
        public boolean hasPermission(Authentication authentication, Object targetDomainObject, Object permission) {
            return false;
        }

        @Override
        public boolean hasPermission(
            Authentication authentication, Serializable targetId, String targetType, Object permission) {

            OptionalLong workspaceId = fetchWorkspaceId(targetId, targetType);

            return workspaceId.isPresent() && grantedScopes.contains(workspaceId.getAsLong() + ":" + permission);
        }

        private OptionalLong fetchWorkspaceId(Serializable targetId, String targetType) {
            Map<String, ResourceOwnershipResolver> resourceOwnershipResolvers = resourceOwnershipResolverProvider
                .stream()
                .collect(Collectors.toMap(ResourceOwnershipResolver::resourceType, Function.identity()));

            ResourceOwnershipResolver resourceOwnershipResolver = resourceOwnershipResolvers.get(targetType);

            if (resourceOwnershipResolver == null) {
                PermissionService permissionService = permissionServiceProvider.getObject();

                return permissionService.fetchResourceWorkspaceId(targetId, targetType);
            }

            ResourceOwnershipResolver.ResourceOwner resourceOwner = resourceOwnershipResolver.resolveOwner(targetId);

            return resourceOwner.workspaceId();
        }
    }
}
