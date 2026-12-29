/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.webhook.public_.web.rest.config.EmbeddedWebhookPublicRestSharedMocks;
import com.bytechef.ee.embedded.webhook.public_.web.rest.config.EmbeddedWebhookPublicRestTestConfiguration;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = EmbeddedWebhookPublicRestTestConfiguration.class)
@TestPropertySource(properties = {
    "bytechef.edition=ee", "spring.mvc.problemdetails.enabled=true"
})
@WebMvcTest(RequestTriggerApiController.class)
@EmbeddedWebhookPublicRestSharedMocks
class RequestTriggerApiControllerIntTest {

    private static final String CONNECTED_USER_JWT = "eyJhbGciOiJSUzI1NiJ9.connected-user.signature";
    private static final String EXTERNAL_USER_WORKFLOW_PATH = "/v1/{externalUserId}/workflows/{workflowUuid}";
    private static final String WORKFLOW_PATH = "/v1/workflows/{workflowUuid}";

    @Autowired
    private ConnectedUserService connectedUserService;

    @Autowired
    private ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade;

    @Autowired
    private IntegrationInstanceService integrationInstanceService;

    @Autowired
    private IntegrationInstanceWorkflowService integrationInstanceWorkflowService;

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    @Autowired
    private WorkflowService workflowService;

    private WebTestClient webTestClient;

    @BeforeEach
    void beforeEach() {
        webTestClient = MockMvcWebTestClient
            .bindTo(mockMvc)
            .build();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(new WebhookTriggerFlags(false, false, false, false, false));
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(anyLong(), any()))
            .thenReturn(Optional.of(instanceWorkflow(true)));
    }

    @Test
    @WithMockUser(username = "user-1")
    void testIntegrationWorkflowResolutionIsUnchangedWhenOneExists() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.EMBEDDED, workflowExecutionId.getType());
        Assertions.assertEquals(2L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals("uuid-1", workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_1", workflowExecutionId.getTriggerName());

        verifyNoInteractions(connectedUserWorkflowReferenceFacade);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testIntegrationWorkflowAnswersWithTheConfiguredImmediateResponse() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(new WebhookTriggerFlags(false, false, false, false, true));
        when(webhookWorkflowExecutor.getWebhookResponse(any()))
            .thenReturn(WebhookResponse.json(Map.of("accepted", true), Map.of(), 202));

        webTestClient
            .post()
            .uri(WORKFLOW_PATH, "uuid-1")
            .exchange()
            .expectStatus()
            .isAccepted()
            .expectBody()
            .jsonPath("$.accepted")
            .isEqualTo(true);

        captureDispatchedWorkflowExecutionId();
    }

    @Test
    @WithMockUser(username = "user-1")
    void testIntegrationWorkflowDispatchesTheEnabledRequestTrigger() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        when(workflowService.getWorkflow("integration-wf-1"))
            .thenReturn(
                new Workflow(
                    "{\"label\":\"Summarize\",\"triggers\":["
                        + "{\"name\":\"t_disabled\",\"type\":\"request/v1\",\"disabled\":true},"
                        + "{\"name\":\"t_enabled\",\"type\":\"request/v1\"}],\"tasks\":[]}",
                    Workflow.Format.JSON));

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals("t_enabled", workflowExecutionId.getTriggerName());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testIntegrationWorkflowWithoutARequestTriggerIsRefusedWithAMessageNamingTheProblem() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        when(workflowService.getWorkflow("integration-wf-1"))
            .thenReturn(
                new Workflow(
                    "{\"label\":\"Summarize\",\"triggers\":[{\"name\":\"newEmail\","
                        + "\"type\":\"googleMail/v1/newEmailPolling\"}],\"tasks\":[]}",
                    Workflow.Format.JSON));

        webTestClient
            .post()
            .uri(WORKFLOW_PATH, "uuid-1")
            .exchange()
            .expectStatus()
            .isBadRequest()
            .expectBody(String.class)
            .value(body -> Assertions.assertTrue(
                body.contains("has no request trigger"), () -> "unexpected body: " + body));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testAutomationBridgeUnsupportedOperationExceptionReturnsNotFoundAndIsLoggedOnceAcrossTwoCalls() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-unsupported"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenThrow(new UnsupportedOperationException());

        expectNotFoundWithoutBody("uuid-unsupported");
        expectNotFoundWithoutBody("uuid-unsupported");

        verify(connectedUserWorkflowReferenceFacade, times(2)).getConnectedUserWorkflows(1L);
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testUnsupportedOperationExceptionPastTheReferenceFacadeIsNotReportedAsNotFound() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-copy"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(copyModeFor(300L, true, false)));
        when(projectWorkflowService.getProjectWorkflow(300L))
            .thenThrow(new UnsupportedOperationException("project workflow lookup failed"));

        Throwable throwable = catchThrowable(() -> mockMvc.perform(post(WORKFLOW_PATH, "uuid-copy")));

        assertThat(throwable).hasCauseInstanceOf(UnsupportedOperationException.class);
        assertThat(throwable.getCause()).hasMessage("project workflow lookup failed");
    }

    @Test
    @WithMockUser(username = "user-1")
    void testUnknownWorkflowFallsThroughToTheAutomationBridge() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-2"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of());

        expectNotFoundWithoutBody("uuid-2");

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testExistingReferenceDispatchesAgainstTheAutomationWithAutomationExecutionId() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-3"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-3", 42L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(anyLong(), eq("uuid-3")))
            .thenReturn(Optional.of("automation-3"));
        when(workflowService.getWorkflow("automation-3"))
            .thenReturn(requestTriggerWorkflow("trigger_3"));

        expectDispatched(WORKFLOW_PATH, "uuid-3");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.AUTOMATION, workflowExecutionId.getType());
        Assertions.assertEquals(42L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals("uuid-3", workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_3", workflowExecutionId.getTriggerName());

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
        verifyNoMoreInteractions(connectedUserWorkflowReferenceFacade);
        verifyNoInteractions(projectDeploymentService);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testReferenceDispatchesAgainstItsPinnedVersionWhenTheLatestPublishDropsTheTrigger() {
        stubConnectedUser("user-1", 1L);

        when(integrationWorkflowService.fetchLastWorkflowId(eq("uuid-30"), any()))
            .thenReturn(Optional.empty());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-30", 44L, true, false)));
        when(projectWorkflowService.getLastPublishedWorkflowId("uuid-30"))
            .thenReturn("automation-30-v2");
        when(workflowService.getWorkflow("automation-30-v2"))
            .thenReturn(new Workflow("{\"label\":\"No Trigger\",\"triggers\":[],\"tasks\":[]}", Workflow.Format.JSON));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(44L, "uuid-30"))
            .thenReturn(Optional.of("automation-30-v1"));
        when(workflowService.getWorkflow("automation-30-v1"))
            .thenReturn(requestTriggerWorkflow("trigger_30"));

        expectDispatched(WORKFLOW_PATH, "uuid-30");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.AUTOMATION, workflowExecutionId.getType());
        Assertions.assertEquals(44L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals("uuid-30", workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_30", workflowExecutionId.getTriggerName());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testReferenceWhoseWorkflowIsMissingFromItsDeploymentReturnsNotFound() {
        stubConnectedUser("user-1", 1L);

        when(integrationWorkflowService.fetchLastWorkflowId(eq("uuid-31"), any()))
            .thenReturn(Optional.empty());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-31", 45L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(45L, "uuid-31"))
            .thenReturn(Optional.empty());

        expectNotFoundWithoutBody("uuid-31");

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testDisabledAndDanglingReferencesReturnByteIdenticalNotFoundResponses() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-5"), any()))
            .thenReturn(List.of());
        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-6"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-5", 42L, false, false), referenceFor("uuid-6", 42L, true, true)));

        EntityExchangeResult<Void> disabledResult = expectNotFoundWithoutBody("uuid-5");
        EntityExchangeResult<Void> danglingResult = expectNotFoundWithoutBody("uuid-6");

        assertIdenticalResponses(disabledResult, danglingResult);

        verifyNoInteractions(webhookWorkflowExecutor);
        verify(projectWorkflowService, never()).fetchProjectWorkflowWorkflowId(anyLong(), anyString());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testEnabledNonDanglingReferenceWithNullProjectDeploymentIdReturnsNotFound() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-8"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-8", null, true, false)));

        expectNotFoundWithoutBody("uuid-8");

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testReferenceWhoseDeploymentWorkflowIsDisabledReturnsTheSameNotFoundAsAUserDisabledReference() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-40"), any()))
            .thenReturn(List.of());
        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-41"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("uuid-40", 46L, true, false), referenceFor("uuid-41", 46L, false, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(46L, "uuid-40"))
            .thenReturn(Optional.of("automation-40"));
        when(workflowService.getWorkflow("automation-40"))
            .thenReturn(requestTriggerWorkflow("trigger_40"));
        when(webhookWorkflowExecutor.isWorkflowDisabled(any()))
            .thenReturn(true);

        EntityExchangeResult<Void> administratorDisabledResult = expectNotFoundWithoutBody("uuid-40");
        EntityExchangeResult<Void> userDisabledResult = expectNotFoundWithoutBody("uuid-41");

        assertIdenticalResponses(administratorDisabledResult, userDisabledResult);

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "login-a")
    void testCrossUserResolutionUsesOnlyTheCallersConnectedUserIdentity() {
        stubConnectedUser("login-a", 10L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("uuid-9"), any()))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(10L))
            .thenReturn(List.of(referenceFor("uuid-9", 42L, true, false)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(anyLong(), eq("uuid-9")))
            .thenReturn(Optional.of("automation-9"));
        when(workflowService.getWorkflow("automation-9"))
            .thenReturn(requestTriggerWorkflow("trigger_9"));

        expectDispatched(WORKFLOW_PATH, "uuid-9");

        verify(connectedUserService).getConnectedUser("login-a", Environment.PRODUCTION);
        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(10L);

        verifyNoMoreInteractions(connectedUserWorkflowReferenceFacade);
        verify(connectedUserService, never()).getConnectedUser(eq("login-b"), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testOwnCopyModeWorkflowUuidDispatchesDirectly() {
        stubConnectedUser("user-1", 1L);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(copyModeFor(200L, true, false)));

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            6L, 2, "copy-wf-1", UUID.fromString("00000000-0000-0000-0000-000000000201"));

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(),
            eq(projectWorkflow.getUuidAsString()), any()))
                .thenReturn(List.of());
        when(projectWorkflowService.getProjectWorkflow(200L))
            .thenReturn(projectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenReturn(Optional.of(projectDeployment(500L)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(500L, projectWorkflow.getUuidAsString()))
            .thenReturn(Optional.of("copy-wf-1"));
        when(workflowService.getWorkflow("copy-wf-1"))
            .thenReturn(requestTriggerWorkflow("trigger_copy"));

        expectDispatched(WORKFLOW_PATH, projectWorkflow.getUuidAsString());

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.AUTOMATION, workflowExecutionId.getType());
        Assertions.assertEquals(500L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals(projectWorkflow.getUuidAsString(), workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_copy", workflowExecutionId.getTriggerName());

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
        verifyNoMoreInteractions(connectedUserWorkflowReferenceFacade);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testOwnCopyWhoseDeploymentWorkflowIsDisabledReturnsNotFound() {
        stubConnectedUser("user-1", 1L);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(copyModeFor(200L, true, false)));

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            6L, 2, "copy-wf-1", UUID.fromString("00000000-0000-0000-0000-000000000201"));

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(),
            eq(projectWorkflow.getUuidAsString()), any()))
                .thenReturn(List.of());
        when(projectWorkflowService.getProjectWorkflow(200L))
            .thenReturn(projectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenReturn(Optional.of(projectDeployment(500L)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(500L, projectWorkflow.getUuidAsString()))
            .thenReturn(Optional.of("copy-wf-1"));
        when(workflowService.getWorkflow("copy-wf-1"))
            .thenReturn(requestTriggerWorkflow("trigger_copy"));
        when(webhookWorkflowExecutor.isWorkflowDisabled(any()))
            .thenReturn(true);

        expectNotFoundWithoutBody(projectWorkflow.getUuidAsString());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testOwnCopyThatWasNeverPublishedReturnsNotFound() {
        stubConnectedUser("user-1", 1L);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(copyModeFor(200L, true, false)));

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            6L, 2, "copy-wf-1", UUID.fromString("00000000-0000-0000-0000-000000000201"));

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(),
            eq(projectWorkflow.getUuidAsString()), any()))
                .thenReturn(List.of());
        when(projectWorkflowService.getProjectWorkflow(200L))
            .thenReturn(projectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(6L, Environment.PRODUCTION))
            .thenReturn(Optional.empty());
        when(projectDeploymentService.getProjectDeploymentId(6L, Environment.PRODUCTION))
            .thenThrow(new NoSuchElementException("No value present"));

        expectNotFoundWithoutBody(projectWorkflow.getUuidAsString());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testOwnCopyResolutionWinsOverAReferenceAndACopyOfTheSameUuid() {
        stubConnectedUser("user-1", 1L);

        ProjectWorkflow ownProjectWorkflow = new ProjectWorkflow(
            10L, 2, "own-wf", UUID.fromString("00000000-0000-0000-0000-000000000401"));
        ProjectWorkflow otherProjectWorkflow = new ProjectWorkflow(
            11L, 2, "other-wf", UUID.fromString("00000000-0000-0000-0000-000000000402"));

        String workflowUuid = ownProjectWorkflow.getUuidAsString();

        ConnectedUserProjectWorkflow otherCopy = copyModeFor(401L, true, false);

        otherCopy.setCopiedFromWorkflowUuid(workflowUuid);

        ConnectedUserProjectWorkflow ownCopy = copyModeFor(400L, true, false);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor(workflowUuid, 42L, true, false), otherCopy, ownCopy));
        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq(workflowUuid), any()))
            .thenReturn(List.of());
        when(projectWorkflowService.getProjectWorkflow(401L))
            .thenReturn(otherProjectWorkflow);
        when(projectWorkflowService.getProjectWorkflow(400L))
            .thenReturn(ownProjectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(10L, Environment.PRODUCTION))
            .thenReturn(Optional.of(projectDeployment(700L)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(700L, workflowUuid))
            .thenReturn(Optional.of("own-wf"));
        when(workflowService.getWorkflow("own-wf"))
            .thenReturn(requestTriggerWorkflow("trigger_own"));

        expectDispatched(WORKFLOW_PATH, workflowUuid);

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(700L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals(workflowUuid, workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_own", workflowExecutionId.getTriggerName());

        verify(projectWorkflowService, never()).fetchProjectWorkflowWorkflowId(eq(42L), anyString());
        verify(projectDeploymentService, never()).getProjectDeploymentId(eq(11L), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testReferenceResolutionWinsOverACopyMadeFromTheSameTemplate() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("template-uuid-5"), any()))
            .thenReturn(List.of());

        ConnectedUserProjectWorkflow copyOfTemplate = copyModeFor(500L, true, false);

        copyOfTemplate.setCopiedFromWorkflowUuid("template-uuid-5");

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(copyOfTemplate, referenceFor("template-uuid-5", 43L, true, false)));
        when(projectWorkflowService.getProjectWorkflow(500L))
            .thenReturn(
                new ProjectWorkflow(12L, 2, "copy-wf-5", UUID.fromString("00000000-0000-0000-0000-000000000501")));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(anyLong(), eq("template-uuid-5")))
            .thenReturn(Optional.of("automation-5"));
        when(workflowService.getWorkflow("automation-5"))
            .thenReturn(requestTriggerWorkflow("trigger_reference"));

        expectDispatched(WORKFLOW_PATH, "template-uuid-5");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(43L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals("template-uuid-5", workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_reference", workflowExecutionId.getTriggerName());

        verifyNoInteractions(projectDeploymentService);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testAutomationUuidOfAnExistingCopyDispatchesThatCopy() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("template-uuid-2"), any()))
            .thenReturn(List.of());

        ConnectedUserProjectWorkflow existingCopy = copyModeFor(301L, true, false);

        existingCopy.setCopiedFromWorkflowUuid("template-uuid-2");

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(existingCopy));

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            8L, 2, "copy-wf-3", UUID.fromString("00000000-0000-0000-0000-000000000302"));

        when(projectWorkflowService.getProjectWorkflow(301L))
            .thenReturn(projectWorkflow);
        when(projectDeploymentService.fetchProjectDeployment(8L, Environment.PRODUCTION))
            .thenReturn(Optional.of(projectDeployment(601L)));
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(601L, projectWorkflow.getUuidAsString()))
            .thenReturn(Optional.of("copy-wf-3"));
        when(workflowService.getWorkflow("copy-wf-3"))
            .thenReturn(requestTriggerWorkflow("trigger_existing"));

        expectDispatched(WORKFLOW_PATH, "template-uuid-2");

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.AUTOMATION, workflowExecutionId.getType());
        Assertions.assertEquals(601L, workflowExecutionId.getJobPrincipalId());
        Assertions.assertEquals(projectWorkflow.getUuidAsString(), workflowExecutionId.getWorkflowUuid());
        Assertions.assertEquals("trigger_existing", workflowExecutionId.getTriggerName());

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
        verifyNoMoreInteractions(connectedUserWorkflowReferenceFacade);
        verify(projectWorkflowService, times(1)).fetchProjectWorkflowWorkflowId(anyLong(), anyString());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testTemplateUuidWithTwoCopiesAnswersConflict() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("template-uuid-6"), any()))
            .thenReturn(List.of());

        ConnectedUserProjectWorkflow firstCopy = copyModeFor(311L, true, false);
        ConnectedUserProjectWorkflow secondCopy = copyModeFor(312L, true, false);

        firstCopy.setCopiedFromWorkflowUuid("template-uuid-6");
        secondCopy.setCopiedFromWorkflowUuid("template-uuid-6");

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(firstCopy, secondCopy));
        when(projectWorkflowService.getProjectWorkflow(311L))
            .thenReturn(
                new ProjectWorkflow(10L, 2, "copy-wf-a", UUID.fromString("00000000-0000-0000-0000-000000000311")));
        when(projectWorkflowService.getProjectWorkflow(312L))
            .thenReturn(
                new ProjectWorkflow(10L, 2, "copy-wf-b", UUID.fromString("00000000-0000-0000-0000-000000000312")));

        webTestClient
            .post()
            .uri(WORKFLOW_PATH, "template-uuid-6")
            .exchange()
            .expectStatus()
            .isEqualTo(409)
            .expectBody()
            .jsonPath("$.detail")
            .value(detail -> Assertions.assertTrue(
                ((String) detail).contains("template-uuid-6") && ((String) detail).contains("own workflow uuid")));

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testUnactivatedAutomationTemplateReturnsTheSameNotFoundAsAnUnknownUuidAndProvisionsNothing() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("template-uuid-3"), any()))
            .thenReturn(List.of());
        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(anyLong(), eq("unknown-uuid-3"), any()))
            .thenReturn(List.of());

        ConnectedUserProjectWorkflow unrelatedCopy = copyModeFor(303L, true, false);

        unrelatedCopy.setCopiedFromWorkflowUuid("other-template-uuid");

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of(referenceFor("other-automation-uuid", 42L, true, false), unrelatedCopy));
        when(projectWorkflowService.getProjectWorkflow(303L))
            .thenReturn(
                new ProjectWorkflow(
                    9L, 2, "copy-wf-unrelated", UUID.fromString("00000000-0000-0000-0000-000000000303")));

        EntityExchangeResult<Void> templateResult = expectNotFoundWithoutBody("template-uuid-3");
        EntityExchangeResult<Void> unknownResult = expectNotFoundWithoutBody("unknown-uuid-3");

        assertIdenticalResponses(templateResult, unknownResult);

        verify(connectedUserWorkflowReferenceFacade, times(2)).getConnectedUserWorkflows(1L);
        verifyNoMoreInteractions(connectedUserWorkflowReferenceFacade);
        verifyNoInteractions(projectDeploymentService, webhookWorkflowExecutor);
        verify(projectWorkflowService, never()).fetchProjectWorkflowWorkflowId(anyLong(), anyString());
        verify(workflowService, never()).getWorkflow(anyString());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testPinnedCustomerDispatchesAgainstItsOwnInstanceVersion() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(7L, true)));
        when(integrationWorkflowService.getWorkflowId(7L, "uuid-1"))
            .thenReturn("integration-wf-v1");
        when(workflowService.getWorkflow("integration-wf-v1"))
            .thenReturn(requestTriggerWorkflow());

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        assertThat(captureDispatchedWorkflowExecutionId().getJobPrincipalId()).isEqualTo(7L);

        verify(integrationWorkflowService, never()).fetchLastWorkflowId(any(), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testSeveralMatchingInstancesPrefersTheEnabledOneWithTheHighestId() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(9L, false), instance(8L, true), instance(3L, true)));
        when(integrationWorkflowService.getWorkflowId(8L, "uuid-1"))
            .thenReturn("integration-wf-8");
        when(workflowService.getWorkflow("integration-wf-8"))
            .thenReturn(requestTriggerWorkflow());

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        assertThat(captureDispatchedWorkflowExecutionId().getJobPrincipalId()).isEqualTo(8L);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testSeveralMatchingInstancesPreferTheOneWhoseWorkflowIsEnabled() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(9L, true), instance(8L, true)));
        when(integrationWorkflowService.getWorkflowId(9L, "uuid-1"))
            .thenReturn("integration-wf-9");
        when(integrationWorkflowService.getWorkflowId(8L, "uuid-1"))
            .thenReturn("integration-wf-8");
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(9L, "integration-wf-9"))
            .thenReturn(Optional.of(instanceWorkflow(false)));
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(8L, "integration-wf-8"))
            .thenReturn(Optional.of(instanceWorkflow(true)));
        when(workflowService.getWorkflow("integration-wf-9"))
            .thenReturn(requestTriggerWorkflow());
        when(workflowService.getWorkflow("integration-wf-8"))
            .thenReturn(requestTriggerWorkflow());

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        assertThat(captureDispatchedWorkflowExecutionId().getJobPrincipalId()).isEqualTo(8L);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testSeveralMatchingInstancesSkipTheOneWhoseConfigurationIsDisabled() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(9L, true), instance(8L, true)));
        when(integrationWorkflowService.getWorkflowId(9L, "uuid-1"))
            .thenReturn("integration-wf-9");
        when(integrationWorkflowService.getWorkflowId(8L, "uuid-1"))
            .thenReturn("integration-wf-8");
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(9L, "integration-wf-9"))
            .thenReturn(Optional.of(instanceWorkflow(true)));
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(8L, "integration-wf-8"))
            .thenReturn(Optional.of(instanceWorkflow(true)));
        when(workflowService.getWorkflow("integration-wf-9"))
            .thenReturn(requestTriggerWorkflow());
        when(workflowService.getWorkflow("integration-wf-8"))
            .thenReturn(requestTriggerWorkflow());
        when(webhookWorkflowExecutor.isWorkflowDisabled(
            argThat(workflowExecutionId -> workflowExecutionId.getJobPrincipalId() == 9L)))
                .thenReturn(true);

        webTestClient.post()
            .uri(WORKFLOW_PATH, "uuid-1")
            .exchange();

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor =
            ArgumentCaptor.forClass(WorkflowExecutionId.class);

        verify(webhookWorkflowExecutor).executeAsync(workflowExecutionIdCaptor.capture(), any(WebhookRequest.class));

        assertThat(workflowExecutionIdCaptor.getValue()
            .getJobPrincipalId()).isEqualTo(8L);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testAnInstanceWhoseWorkflowIsSwitchedOffDoesNotRun() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(2L, "integration-wf-1"))
            .thenReturn(Optional.of(instanceWorkflow(false)));

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testSeveralInstancesWhoseWorkflowsAreAllSwitchedOffDoNotRun() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(9L, true), instance(8L, true)));
        when(integrationWorkflowService.getWorkflowId(9L, "uuid-1"))
            .thenReturn("integration-wf-9");
        when(integrationWorkflowService.getWorkflowId(8L, "uuid-1"))
            .thenReturn("integration-wf-8");
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(9L, "integration-wf-9"))
            .thenReturn(Optional.of(instanceWorkflow(false)));
        when(integrationInstanceWorkflowService.fetchIntegrationInstanceWorkflow(8L, "integration-wf-8"))
            .thenReturn(Optional.empty());
        when(workflowService.getWorkflow("integration-wf-9"))
            .thenReturn(requestTriggerWorkflow());
        when(workflowService.getWorkflow("integration-wf-8"))
            .thenReturn(requestTriggerWorkflow());

        expectDispatched(WORKFLOW_PATH, "uuid-1");

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testNoInstanceForUuidFallsThroughToTheAutomationBridge() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-none", Environment.PRODUCTION))
            .thenReturn(List.of());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of());

        expectNotFoundWithoutBody("uuid-none");

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
        verify(integrationWorkflowService, never()).getWorkflowId(anyLong(), anyString());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testOnlyDisabledMatchingInstancesFallThroughToTheAutomationBridgeWithoutDispatching() {
        stubConnectedUser("user-1", 1L);

        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(9L, false), instance(8L, false)));
        when(integrationWorkflowService.getWorkflowId(anyLong(), eq("uuid-1")))
            .thenReturn("integration-wf-1");
        when(workflowService.getWorkflow("integration-wf-1"))
            .thenReturn(requestTriggerWorkflow());
        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(1L))
            .thenReturn(List.of());

        expectNotFoundWithoutBody("uuid-1");

        verify(connectedUserWorkflowReferenceFacade).getConnectedUserWorkflows(1L);
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    @WithMockUser(username = "ext-1")
    void testExecuteWorkflowForAnExternalUserIdRunsAsThatConnectedUser() {
        stubConnectedUser("ext-1", 1L);
        stubIntegrationWorkflow();

        expectDispatched(EXTERNAL_USER_WORKFLOW_PATH, "ext-1", "uuid-1");

        verify(connectedUserService).getConnectedUser("ext-1", Environment.PRODUCTION);
        verify(integrationInstanceService).getIntegrationInstancesByWorkflowUuid(
            1L, "uuid-1", Environment.PRODUCTION);

        WorkflowExecutionId workflowExecutionId = captureDispatchedWorkflowExecutionId();

        Assertions.assertEquals(PlatformType.EMBEDDED, workflowExecutionId.getType());
        Assertions.assertEquals(2L, workflowExecutionId.getJobPrincipalId());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testAsyncRunDoesNotKeepTheCallersCredentialHeaders() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        postWithCredentialHeaders()
            .expectStatus()
            .isOk();

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(WorkflowExecutionId.class), webhookRequestCaptor.capture());

        assertCredentialHeadersRemoved(webhookRequestCaptor.getValue());
    }

    @Test
    @WithMockUser(username = "user-1")
    void testSyncRunDoesNotKeepTheCallersCredentialHeaders() {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(new WebhookTriggerFlags(false, true, false, false, false));
        when(webhookWorkflowExecutor.executeSync(any(), any()))
            .thenReturn(Map.of("result", "done"));

        postWithCredentialHeaders()
            .expectStatus()
            .isOk();

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeSync(any(WorkflowExecutionId.class), webhookRequestCaptor.capture());

        assertCredentialHeadersRemoved(webhookRequestCaptor.getValue());
    }

    @Test
    @WithMockUser(username = "ext-1")
    void testExecuteWorkflowRefusesAnExternalUserIdOtherThanTheAuthenticatedOne() {
        Throwable throwable = catchThrowable(
            () -> mockMvc.perform(post(EXTERNAL_USER_WORKFLOW_PATH, "ext-2", "uuid-1")));

        assertThat(throwable).hasCauseInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(
            connectedUserService, integrationWorkflowService, connectedUserWorkflowReferenceFacade,
            webhookWorkflowExecutor);
    }

    @Test
    @WithMockUser(username = "user-1")
    void testRepeatedIdempotencyKeyReachesTheExecutorAndGetsTheSameAnswer() {
        assertRepeatedIdempotencyKeyIsForwarded(WORKFLOW_PATH, "uuid-1");
    }

    @Test
    @WithMockUser(username = "user-1")
    void testRepeatedIdempotencyKeyForAnExternalUserIdReachesTheExecutorAndGetsTheSameAnswer() {
        assertRepeatedIdempotencyKeyIsForwarded(EXTERNAL_USER_WORKFLOW_PATH, "user-1", "uuid-1");
    }

    private static void assertIdenticalResponses(
        EntityExchangeResult<Void> firstResult, EntityExchangeResult<Void> secondResult) {

        Assertions.assertEquals(firstResult.getStatus(), secondResult.getStatus());
        Assertions.assertEquals(firstResult.getResponseHeaders(), secondResult.getResponseHeaders());
        Assertions.assertArrayEquals(firstResult.getResponseBodyContent(), secondResult.getResponseBodyContent());
    }

    private static void assertCredentialHeadersRemoved(WebhookRequest webhookRequest) {
        Map<String, List<String>> headers = webhookRequest.headers();

        assertThat(headers.keySet())
            .map(headerName -> headerName.toLowerCase(Locale.ROOT))
            .doesNotContain("authorization", "cookie", "proxy-authorization", "x-api-key", "api-key")
            .contains("x-request-source");
        assertThat(headers.toString()).doesNotContain(CONNECTED_USER_JWT);
    }

    private void assertRepeatedIdempotencyKeyIsForwarded(String path, Object... uriVariables) {
        stubConnectedUser("user-1", 1L);
        stubIntegrationWorkflow();

        EntityExchangeResult<byte[]> firstResult = postWithIdempotencyKey("order-42", path, uriVariables);
        EntityExchangeResult<byte[]> repeatedResult = postWithIdempotencyKey("order-42", path, uriVariables);

        assertThat(repeatedResult.getStatus()).isEqualTo(firstResult.getStatus());
        assertThat(repeatedResult.getResponseBody()).isEqualTo(firstResult.getResponseBody());

        ArgumentCaptor<WebhookRequest> webhookRequestArgumentCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor, times(2)).executeAsync(any(), webhookRequestArgumentCaptor.capture());

        for (WebhookRequest webhookRequest : webhookRequestArgumentCaptor.getAllValues()) {
            Map<String, List<String>> headers = webhookRequest.headers();

            assertThat(headers).containsEntry("Idempotency-Key", List.of("order-42"));
        }
    }

    private EntityExchangeResult<byte[]> postWithIdempotencyKey(
        String idempotencyKey, String path, Object... uriVariables) {

        return webTestClient
            .post()
            .uri(path, uriVariables)
            .header("Idempotency-Key", idempotencyKey)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .returnResult();
    }

    private WebTestClient.ResponseSpec postWithCredentialHeaders() {
        return webTestClient
            .post()
            .uri(WORKFLOW_PATH, "uuid-1")
            .header("Authorization", "Bearer " + CONNECTED_USER_JWT)
            .header("cookie", "SESSION=" + CONNECTED_USER_JWT)
            .header("Proxy-Authorization", "Basic " + CONNECTED_USER_JWT)
            .header("X-Api-Key", CONNECTED_USER_JWT)
            .header("API-KEY", CONNECTED_USER_JWT)
            .header("X-Request-Source", "trovu")
            .exchange();
    }

    private WorkflowExecutionId captureDispatchedWorkflowExecutionId() {
        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor =
            ArgumentCaptor.forClass(WorkflowExecutionId.class);

        verify(webhookWorkflowExecutor).isWorkflowDisabled(workflowExecutionIdCaptor.capture());

        WorkflowExecutionId workflowExecutionId = workflowExecutionIdCaptor.getValue();

        verify(webhookWorkflowExecutor).executeAsync(eq(workflowExecutionId), any(WebhookRequest.class));

        return workflowExecutionId;
    }

    private void expectDispatched(String path, Object... uriVariables) {
        webTestClient
            .post()
            .uri(path, uriVariables)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .isEmpty();
    }

    private EntityExchangeResult<Void> expectNotFoundWithoutBody(String workflowUuid) {
        return webTestClient
            .post()
            .uri(WORKFLOW_PATH, workflowUuid)
            .exchange()
            .expectStatus()
            .isNotFound()
            .expectBody()
            .isEmpty();
    }

    private static ProjectDeployment projectDeployment(long id) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(id);

        return projectDeployment;
    }

    private void stubConnectedUser(String login, long connectedUserId) {
        ConnectedUser connectedUser = new ConnectedUser(
            Map.of(), login + "@example.com", true, login, connectedUserId, login, 0);

        when(connectedUserService.getConnectedUser(eq(login), any()))
            .thenReturn(connectedUser);
    }

    private void stubIntegrationWorkflow() {
        when(integrationInstanceService.getIntegrationInstancesByWorkflowUuid(1L, "uuid-1", Environment.PRODUCTION))
            .thenReturn(List.of(instance(2L, true)));
        when(integrationWorkflowService.getWorkflowId(2L, "uuid-1"))
            .thenReturn("integration-wf-1");
        when(workflowService.getWorkflow("integration-wf-1"))
            .thenReturn(requestTriggerWorkflow());
    }

    private static IntegrationInstance instance(long id, boolean enabled) {
        IntegrationInstance integrationInstance = new IntegrationInstance();

        integrationInstance.setEnabled(enabled);
        integrationInstance.setId(id);

        return integrationInstance;
    }

    private static IntegrationInstanceWorkflow instanceWorkflow(boolean enabled) {
        IntegrationInstanceWorkflow integrationInstanceWorkflow = new IntegrationInstanceWorkflow();

        integrationInstanceWorkflow.setEnabled(enabled);

        return integrationInstanceWorkflow;
    }

    private static Workflow requestTriggerWorkflow() {
        return requestTriggerWorkflow("trigger_1");
    }

    private static ConnectedUserProjectWorkflow copyModeFor(
        Long projectWorkflowId, boolean enabled, boolean dangling) {

        return new ConnectedUserProjectWorkflow(2L, 5L, projectWorkflowId, 1, null, null, enabled, dangling, null, 0);
    }

    private static ConnectedUserProjectWorkflow referenceFor(
        String automationUuid, Long projectDeploymentId, boolean enabled, boolean dangling) {

        return new ConnectedUserProjectWorkflow(
            1L, 5L, null, 1, automationUuid, projectDeploymentId, enabled, dangling, null, 0);
    }

    private static Workflow requestTriggerWorkflow(String triggerName) {
        return new Workflow(
            "{\"label\":\"Automation Workflow\",\"triggers\":[{\"name\":\"" + triggerName
                + "\",\"type\":\"request/v1\"}],"
                + "\"tasks\":[]}",
            Workflow.Format.JSON);
    }
}
