/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.config;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorageImpl;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.spel.support.StandardEvaluationContext;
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
        "com.bytechef.ee.platform.ai.agent.eval.facade", "com.bytechef.ee.platform.ai.agent.eval.security",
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
    static WorkspaceWorkflowScopes workspaceWorkflowScopes(
        ObjectProvider<PermissionService> permissionServiceProvider) {

        return new WorkspaceWorkflowScopes(permissionServiceProvider);
    }

    @Bean
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
        WorkspaceWorkflowScopes workspaceWorkflowScopes) {

        return new DefaultMethodSecurityExpressionHandler() {

            @Override
            public EvaluationContext createEvaluationContext(
                Supplier<? extends Authentication> authentication, MethodInvocation methodInvocation) {

                StandardEvaluationContext evaluationContext =
                    (StandardEvaluationContext) super.createEvaluationContext(authentication, methodInvocation);

                evaluationContext.setRootObject(workspaceWorkflowScopes);

                return evaluationContext;
            }
        };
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

    public static class WorkspaceWorkflowScopes {

        private final Set<String> grantedScopes = ConcurrentHashMap.newKeySet();
        private final ObjectProvider<PermissionService> permissionServiceProvider;

        WorkspaceWorkflowScopes(ObjectProvider<PermissionService> permissionServiceProvider) {
            this.permissionServiceProvider = permissionServiceProvider;
        }

        public void grant(long workspaceId, String... scopes) {
            for (String scope : scopes) {
                grantedScopes.add(workspaceId + ":" + scope);
            }
        }

        public void revokeAll() {
            grantedScopes.clear();
        }

        public boolean hasWorkflowScope(String workflowId, String scope) {
            PermissionService permissionService = permissionServiceProvider.getObject();

            OptionalLong workspaceId = permissionService.fetchResourceWorkspaceId(workflowId, "Workflow");

            return workspaceId.isPresent() && grantedScopes.contains(workspaceId.getAsLong() + ":" + scope);
        }

        public boolean hasWorkflowScopeIfProjectWorkflowInEnvironment(
            String workflowId, String scope, Environment environment) {

            return environment == Environment.DEVELOPMENT && hasWorkflowScope(workflowId, scope);
        }

        public boolean hasWorkflowScopeIfProjectWorkflowInEnvironmentId(
            String workflowId, String scope, Long environmentId) {

            return environmentId != null && hasWorkflowScope(workflowId, scope);
        }
    }
}
