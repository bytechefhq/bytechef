/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.config;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.instance.accessor.ProjectDeploymentJobPrincipalAccessor;
import com.bytechef.automation.configuration.service.ProjectDeploymentServiceImpl;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowServiceImpl;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.service.AppEventServiceImpl;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowServiceImpl;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacadeImpl;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.webhook.executor.CalledWorkflowSuspendDetector;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry;
import com.bytechef.platform.webhook.executor.SuspendedJobResumer;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutorImpl;
import com.bytechef.platform.webhook.executor.WebhookWorkflowSyncExecutor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;

/**
 * Adds the trigger facade and the automation configuration services over their repositories to
 * {@link AppEventDispatchIntTestConfiguration}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@EnableJdbcRepositories(basePackages = "com.bytechef.automation.configuration.repository")
@Import({
    AppEventDispatchIntTestConfiguration.class, AppEventServiceImpl.class, AppEventTriggerFacadeImpl.class,
    ConnectedUserProjectWorkflowServiceImpl.class, ProjectDeploymentJobPrincipalAccessor.class,
    ProjectDeploymentServiceImpl.class, ProjectDeploymentWorkflowServiceImpl.class, ProjectServiceImpl.class,
    ProjectWorkflowServiceImpl.class
})
public class AppEventTriggerIntTestConfiguration {

    /**
     * Reads the real rows. The other methods of the facade are not used here.
     */
    @Bean
    ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade(
        ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService) {

        ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade = mock(
            ConnectedUserWorkflowReferenceFacade.class);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(anyLong())).thenAnswer(
            invocation -> connectedUserProjectWorkflowService.getAllConnectedUserProjectWorkflows(
                invocation.getArgument(0)));

        return connectedUserWorkflowReferenceFacade;
    }

    @Bean
    ProjectOwnershipService projectOwnershipService() {
        return mock(ProjectOwnershipService.class);
    }

    @Bean
    WebhookWorkflowExecutor webhookWorkflowExecutor(
        CacheManager cacheManager, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, PrincipalJobFacade principalJobFacade,
        TaskFileStorage taskFileStorage, WorkflowService workflowService) {

        return new WebhookWorkflowExecutorImpl(
            cacheManager, mock(CalledWorkflowSuspendDetector.class), evaluator, eventPublisher,
            jobPrincipalAccessorRegistry, mock(JobSyncExecutor.class),
            principalJobFacade, mock(SseStreamBridgeRegistry.class), mock(SuspendedJobResumer.class),
            mock(WebhookWorkflowSyncExecutor.class), taskFileStorage, mock(TriggerDefinitionService.class),
            workflowService);
    }
}
