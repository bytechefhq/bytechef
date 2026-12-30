/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.handler.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionEndpointService;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApiPlatformHandlerControllerTest {

    private final ApiCollectionEndpointService apiCollectionEndpointService = mock(ApiCollectionEndpointService.class);
    private final ApiCollectionService apiCollectionService = mock(ApiCollectionService.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService =
        mock(ProjectDeploymentWorkflowService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final MockMvc mockMvc = MockMvcBuilders
        .standaloneSetup(
            new ApiPlatformHandlerController(
                apiCollectionService, apiCollectionEndpointService, new ApplicationProperties(),
                projectDeploymentService, projectDeploymentWorkflowService, projectWorkflowService,
                mock(TempFileStorage.class), webhookWorkflowExecutor, workflowService))
        .setControllerAdvice(new GlobalResponseEntityExceptionHandler())
        .build();

    @BeforeEach
    void beforeEach() {
        TenantContext.setCurrentTenantId("public");
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testARefusedRunIsAnsweredWithTooManyRequests() throws Exception {
        ApiCollection apiCollection = mock(ApiCollection.class);

        when(apiCollection.getCollectionVersion()).thenReturn(1);
        when(apiCollection.getContextPath()).thenReturn("orders");
        when(apiCollection.getId()).thenReturn(3L);
        when(apiCollection.getProjectDeploymentId()).thenReturn(5L);
        when(apiCollectionService.getApiCollections(null, Environment.PRODUCTION, null, null))
            .thenReturn(List.of(apiCollection));

        ApiCollectionEndpoint apiCollectionEndpoint = mock(ApiCollectionEndpoint.class);

        when(apiCollectionEndpoint.getHttpMethod()).thenReturn(HttpMethod.GET);
        when(apiCollectionEndpoint.getPath()).thenReturn("list");
        when(apiCollectionEndpoint.getProjectDeploymentWorkflowId()).thenReturn(4L);
        when(apiCollectionEndpointService.getApiEndpoints(3L)).thenReturn(List.of(apiCollectionEndpoint));

        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(projectDeploymentWorkflow.isEnabled()).thenReturn(true);
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn("workflow-id");
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(4L)).thenReturn(projectDeploymentWorkflow);

        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);

        when(projectDeployment.getId()).thenReturn(5L);
        when(projectDeployment.isEnabled()).thenReturn(true);
        when(projectDeploymentService.getProjectDeployment(5L)).thenReturn(projectDeployment);
        when(projectWorkflowService.getProjectWorkflowUuid(5L, "workflow-id")).thenReturn("workflow-uuid");
        when(workflowService.getWorkflow("workflow-id")).thenReturn(
            new Workflow(
                "workflow-id",
                "{\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"apiPlatform/v1/newApiRequest\"}],\"tasks\":[]}",
                Workflow.Format.JSON));
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(new WebhookTriggerFlags(false, true, false, false, false));
        when(webhookWorkflowExecutor.executeSync(any(), any()))
            .thenThrow(RunLimitExceededException.ofConcurrentRuns());

        mockMvc.perform(get("/api/o/v1/orders/list"))
            .andExpect(status().isTooManyRequests())
            .andExpect(
                jsonPath("$.detail")
                    .value("Concurrent workflow run limit reached. Try again when a running workflow finishes."));
    }
}
