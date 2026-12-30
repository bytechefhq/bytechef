/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.security.ProjectDeploymentEnvironmentResolver;
import com.bytechef.automation.configuration.security.ProjectDeploymentOwnershipResolver;
import com.bytechef.ee.automation.app.facade.AppAuthorizationTestConfiguration;
import com.bytechef.ee.automation.app.facade.AppPublishReviewFacadeImpl;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkflowPermissionScopeProvider;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.test.config.graphql.GraphQLScalarTypes;
import java.util.List;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.graphql.data.method.annotation.support.AnnotatedControllerConfigurer;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import org.springframework.graphql.execution.DataFetcherExceptionResolver;
import org.springframework.graphql.execution.DefaultBatchLoaderRegistry;
import org.springframework.graphql.execution.DefaultExecutionGraphQlService;
import org.springframework.graphql.execution.GraphQlSource;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.test.context.bean.override.mockito.MockReset;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ComponentScan("com.bytechef.graphql.error")
@Import({
    AppAgentGraphQlController.class, AppApiCollectionGraphQlController.class, AppAuthorizationTestConfiguration.class,
    AppConfirmedNeedsGraphQlController.class, AppDataTableGraphQlController.class,
    AppDeploymentGraphQlController.class, AppDraftGraphQlController.class, AppGraphQlController.class,
    AppInstanceGraphQlController.class, AppPortalGraphQlController.class, AppPreviewGraphQlController.class,
    AppPublishReviewGraphQlController.class,
    AppPublishReviewFacadeImpl.class, AppSharingGraphQlController.class, AppWorkflowGraphQlController.class,
    ByteChefAppBuilderGraphQlController.class,
    ProjectDeploymentEnvironmentResolver.class, ProjectDeploymentOwnershipResolver.class,
    ProjectPermissionScopeProvider.class, WorkflowPermissionScopeProvider.class
})
public class AppGraphQlTestConfiguration {

    @Bean
    BatchLoaderRegistry batchLoaderRegistry() {
        return new DefaultBatchLoaderRegistry();
    }

    @Bean
    ExecutionGraphQlServiceTester executionGraphQlServiceTester(
        ApplicationContext applicationContext, BatchLoaderRegistry batchLoaderRegistry,
        List<DataFetcherExceptionResolver> dataFetcherExceptionResolvers) {

        AnnotatedControllerConfigurer annotatedControllerConfigurer = new AnnotatedControllerConfigurer();

        annotatedControllerConfigurer.setApplicationContext(applicationContext);
        annotatedControllerConfigurer.afterPropertiesSet();

        GraphQlSource graphQlSource = GraphQlSource.schemaResourceBuilder()
            .schemaResources(
                new ClassPathResource("graphql/app.graphqls"), new ClassPathResource("graphql-test/app-test.graphqls"))
            .configureRuntimeWiring(annotatedControllerConfigurer)
            .configureRuntimeWiring(wiringBuilder -> wiringBuilder.scalar(GraphQLScalarTypes.anyScalar())
                .scalar(GraphQLScalarTypes.longScalar())
                .scalar(GraphQLScalarTypes.mapScalar()))
            .exceptionResolvers(dataFetcherExceptionResolvers)
            .build();

        DefaultExecutionGraphQlService executionGraphQlService = new DefaultExecutionGraphQlService(graphQlSource);

        executionGraphQlService.addDataLoaderRegistrar(batchLoaderRegistry);

        return ExecutionGraphQlServiceTester.create(executionGraphQlService);
    }

    @Bean
    EnvironmentService environmentService() {
        return mock(EnvironmentService.class, MockReset.withSettings(MockReset.AFTER));
    }

    @Bean
    ProjectDeploymentRepository projectDeploymentRepository() {
        return mock(ProjectDeploymentRepository.class, MockReset.withSettings(MockReset.AFTER));
    }
}
