/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.webhook.exception.WebhookErrorType;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TelegramInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.TelegramTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppTypedAnswerHandler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = WebhookTriggerController.class)
@ExtendWith(ObjectMapperSetupExtension.class)
@WebMvcTest(controllers = WebhookTriggerController.class)
class WebhookTriggerControllerIntTest {

    private static final WebhookTriggerFlags ASYNC_EXECUTION_FLAGS =
        new WebhookTriggerFlags(false, false, false, false, false);
    private static final WebhookTriggerFlags ASYNC_EXECUTION_WITH_RESPONSE_FLAGS =
        new WebhookTriggerFlags(false, false, false, false, true);
    private static final WebhookTriggerFlags ASYNC_EXECUTION_WITH_VALIDATION_AND_RESPONSE_FLAGS =
        new WebhookTriggerFlags(false, false, true, false, true);
    private static final WebhookTriggerFlags ASYNC_EXECUTION_WITH_VALIDATION_FLAGS =
        new WebhookTriggerFlags(false, false, true, false, false);
    private static final WebhookTriggerFlags ON_ENABLE_VALIDATION_FLAGS =
        new WebhookTriggerFlags(false, false, true, true, false);
    private static final String BEARER = "Bearer a.b.c";
    private static final String SIGNED_BODY = "{\"entry\":[]}";
    private static final WebhookTriggerFlags SYNC_EXECUTION_FLAGS =
        new WebhookTriggerFlags(false, true, false, false, false);
    private static final WebhookTriggerFlags SYNC_EXECUTION_WITH_VALIDATION_FLAGS =
        new WebhookTriggerFlags(false, true, true, false, false);

    private static final WorkflowNodeType TEAMS_TRIGGER =
        new WorkflowNodeType("microsoftTeamsBot", 1, "newMessage");
    private static final String TELEGRAM_MESSAGE = "{\"message\":{\"text\":\"Graz\"}}";
    private static final String TELEGRAM_PRESS = "{\"callback_query\":{\"data\":\"short-id:a\"}}";
    private static final WorkflowNodeType TELEGRAM_TRIGGER = new WorkflowNodeType("telegram", 1, "newMessage");
    private static final WorkflowNodeType WHATS_APP_TRIGGER =
        new WorkflowNodeType("whatsApp", 1, "messageReceived");

    private final WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger_1");

    @MockitoBean
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler;

    @MockitoBean
    private MicrosoftTeamsBotTypedAnswerHandler microsoftTeamsBotTypedAnswerHandler;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RequestLimiter requestLimiter;

    @MockitoBean
    private SlackTypedAnswerHandler slackTypedAnswerHandler;

    @MockitoBean
    private TelegramInteractivityHandler telegramInteractivityHandler;

    @MockitoBean
    private TelegramTypedAnswerHandler telegramTypedAnswerHandler;

    @MockitoBean
    private TempFileStorage tempFileStorage;

    @Autowired
    private WebhookTriggerController webhookTriggerController;

    @MockitoBean
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    @MockitoBean
    private WhatsAppInteractivityHandler whatsAppInteractivityHandler;

    @MockitoBean
    private WhatsAppTypedAnswerHandler whatsAppTypedAnswerHandler;

    @BeforeEach
    void beforeEach() {
        when(requestLimiter.isLimited(any())).thenReturn(true);
        when(requestLimiter.tryConsume(any())).thenReturn(RateLimitDecision.ALLOWED);
    }

    @Test
    void testExecuteWorkflowRejectsAnInvalidTenantIdWithBadRequest() throws Exception {
        String id = EncodingUtils.base64EncodeToString("x;y:0:1:workflow-uuid:trigger_1");

        mockMvc.perform(post("/webhooks/{id}", id))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testSseStreamWorkflowRejectsAMalformedIdWithBadRequest() throws Exception {
        mockMvc.perform(get("/webhooks/{id}/sse", "a b"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testWhatsAppApprovalReplyResolvesTheApprovalWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.HANDLED);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, never()).validate(any(), any());
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testWhatsAppApprovalReplyWithUnverifiableSignatureIsRejectedWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.UNAUTHORIZED);

        mockMvc.perform(signedPost())
            .andExpect(status().isUnauthorized());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testSignedRequestThatIsNoApprovalReplyRunsWithItsBody() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.IGNORED);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestCaptor.capture());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        assertThat(webhookRequest.body()
            .getRawContent()).isEqualTo(SIGNED_BODY);
    }

    @Test
    void testBatchWithAnApprovalReplyAndAnotherMessageAlsoRuns() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.HANDLED_PARTIALLY);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor).executeAsync(any(), any());
    }

    @Test
    void testVerificationRequestIsAnsweredWhileTheTriggerIsBeingEnabled() throws Exception {
        when(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(any()))
            .thenReturn(Optional.of(ON_ENABLE_VALIDATION_FLAGS));
        when(webhookWorkflowExecutor.validatePendingEnable(any(), any()))
            .thenReturn(new WebhookValidateResponse("42", Map.of("Content-Type", List.of("text/plain")), 200));

        mockMvc.perform(get("/webhooks/{id}", workflowExecutionId.toString()).param("hub.challenge", "42"))
            .andExpect(status().isOk())
            .andExpect(content().string("42"));

        verify(webhookWorkflowExecutor, never()).getWebhookTriggerFlags(any());
        verify(webhookWorkflowExecutor, never()).isWorkflowDisabled(any());
    }

    @Test
    void testSignedRequestToADisabledWorkflowReturnsGone() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.IGNORED);

        mockMvc.perform(signedPost())
            .andExpect(status().isGone());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testSyncTriggerReturnsValidationResponseWhenValidationFails() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(SYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any()))
            .thenReturn(WebhookValidateResponse.badRequest());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isBadRequest());

        verify(webhookWorkflowExecutor, never()).executeSync(any(), any());
    }

    @Test
    void testIgnoredRequestIsAcceptedWithoutRunningTheAsyncWorkflow() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.ignore());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testIgnoredRequestIsAcceptedWithoutRunningTheSyncWorkflow() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.ignore());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, never()).executeSync(any(), any());
    }

    @Test
    void testSyncTriggerExecutesWorkflowWhenValidationSucceeds() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(SYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any()))
            .thenReturn(WebhookValidateResponse.ok());
        when(webhookWorkflowExecutor.executeSync(any(), any()))
            .thenReturn(Map.of("result", "done"));

        String workflowExecutionIdString = workflowExecutionId.toString();

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionIdString))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.result").value("done"));

        verify(webhookWorkflowExecutor).executeSync(
            argThat(executedWorkflowExecutionId -> workflowExecutionIdString.equals(
                executedWorkflowExecutionId.toString())),
            any());
    }

    @Test
    void testDisabledWorkflowReturnsGoneForAsyncTrigger() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isGone())
            .andExpect(jsonPath("$.detail").value("Workflow is disabled."));

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testDisabledWorkflowReturnsGoneForValidatingAsyncTrigger() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isGone());

        verify(webhookWorkflowExecutor, never()).validate(any(), any());
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testDisabledWorkflowReturnsGoneForSyncTrigger() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isGone());

        verify(webhookWorkflowExecutor, never()).executeSync(any(), any());
    }

    @Test
    void testHeadRequestReturnsOkForDisabledAsyncTrigger() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(head("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());
    }

    @Test
    void testSyncTriggerExecutesWorkflowWithValidatedRequest() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.ok());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()));

        ArgumentCaptor<WebhookRequest> webhookRequestArgumentCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).validate(any(), webhookRequestArgumentCaptor.capture());

        WebhookRequest webhookRequestToValidate = webhookRequestArgumentCaptor.getValue();

        assertThat(webhookRequestToValidate.validated()).isFalse();

        verify(webhookWorkflowExecutor).executeSync(any(), webhookRequestArgumentCaptor.capture());

        WebhookRequest executedWebhookRequest = webhookRequestArgumentCaptor.getValue();

        assertThat(executedWebhookRequest.validated()).isTrue();
    }

    @Test
    void testSyncRejectionOfAWorkflowThatPausesSurfacesTheConfigurationError() {
        ConfigurationException configurationException = new ConfigurationException(
            "Workflows that return a synchronous response can't contain steps that pause the run",
            WebhookErrorType.SUSPENDING_TASK_IN_SYNC_EXECUTION);

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.executeSync(any(), any())).thenThrow(configurationException);

        assertThatThrownBy(() -> mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString())))
            .rootCause()
            .isSameAs(configurationException);
    }

    @Test
    void testRefusedTriggerSurfacesTheConfigurationError() {
        ConfigurationException configurationException = new ConfigurationException(
            "Trigger can't be called", WebhookErrorType.TRIGGER_NOT_CALLABLE);

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        doThrow(configurationException).when(webhookWorkflowExecutor)
            .executeAsync(any(), any());

        assertThatThrownBy(() -> mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString())))
            .rootCause()
            .isSameAs(configurationException);
    }

    @Test
    void testRefusedTriggerOnTheStreamingAddressSendsAnErrorEvent() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.stream(any(), any(), any())).thenAnswer(invocation -> {
            SseStreamBridge sseStreamBridge = invocation.getArgument(2);

            sseStreamBridge.onError(
                new ConfigurationException("Trigger can't be called", WebhookErrorType.TRIGGER_NOT_CALLABLE));

            return CompletableFuture.completedFuture(null);
        });

        MvcResult mvcResult = mockMvc.perform(post("/webhooks/{id}/sse", workflowExecutionId.toString()))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getContentAsString()).contains("event:error", "Trigger can't be called");
    }

    @Test
    void testAsyncTriggerWithoutResponseReturnsOkAndRuns() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(""));

        verify(webhookWorkflowExecutor).executeAsync(any(), any());
        verify(webhookWorkflowExecutor, never()).getWebhookResponse(any());
    }

    @Test
    void testAsyncTriggerKeepsTheThirdPartyAuthorizationHeader() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        mockMvc.perform(
            post("/webhooks/{id}", workflowExecutionId.toString())
                .header("Authorization", "Bearer third-party-token")
                .header("Cookie", "session=third-party"))
            .andExpect(status().isOk());

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestCaptor.capture());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        assertThat(webhookRequest.headers())
            .containsEntry("Authorization", List.of("Bearer third-party-token"))
            .containsEntry("Cookie", List.of("session=third-party"));
    }

    @Test
    void testAsyncTriggerRedirectsToExternalHostAndRuns() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any()))
            .thenReturn(WebhookResponse.redirect("https://www.cevisio.com/feedback"));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "https://www.cevisio.com/feedback"));

        verify(webhookWorkflowExecutor).executeAsync(any(), any());
    }

    @Test
    void testAsyncTriggerWithFailingResponseReturnsServerErrorWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        doThrow(new IllegalStateException("broken")).when(webhookWorkflowExecutor)
            .getWebhookResponse(any());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isInternalServerError());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testAsyncTriggerWithUnresolvedRedirectReturnsServerErrorWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any())).thenReturn(WebhookResponse.redirect("${redirectUrl}"));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isInternalServerError());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testAsyncTriggerRejectsLocationHeaderOnJsonResponse() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any()))
            .thenReturn(WebhookResponse.json(Map.of(), Map.of("location", "https://evil.com")));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isInternalServerError())
            .andExpect(header().doesNotExist("location"));

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testAsyncTriggerServesRawHtml() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any()))
            .thenReturn(WebhookResponse.raw("<p>Thanks</p>", Map.of("Content-Type", "text/html"), 200));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/html"))
            .andExpect(content().string("<p>Thanks</p>"))
            .andExpect(header().string("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        verify(webhookWorkflowExecutor).executeAsync(any(), any());
    }

    @Test
    void testValidatingAsyncTriggerReturnsValidationResponseWhenNoResponseConfigured() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_AND_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(
            new WebhookValidateResponse("<Response/>", Map.of("Content-Type", List.of("text/xml")), 200));
        when(webhookWorkflowExecutor.getWebhookResponse(any())).thenReturn(null);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/xml"))
            .andExpect(content().string("<Response/>"));

        ArgumentCaptor<WebhookRequest> webhookRequestArgumentCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestArgumentCaptor.capture());

        WebhookRequest executedWebhookRequest = webhookRequestArgumentCaptor.getValue();

        assertThat(executedWebhookRequest.validated()).isTrue();
    }

    @Test
    void testValidatingAsyncTriggerFailureReturnsValidationResponseWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any()))
            .thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_AND_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.badRequest());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isBadRequest());

        verify(webhookWorkflowExecutor, never()).getWebhookResponse(any());
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testPostToATriggerThatAcceptsNoPostsIs401WithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.unauthorized());

        mockMvc.perform(
            post("/webhooks/{id}", workflowExecutionId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hi\",\"validated\":true}"))
            .andExpect(status().isUnauthorized());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testSyncTriggerStillRejectsExternalRedirect() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.executeSync(any(), any())).thenReturn(
            Map.of(MetadataConstants.WEBHOOK_RESPONSE, WebhookResponse.redirect("https://evil.com")));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isBadRequest());
    }

    @Test
    void testAsyncTriggerWithInvalidStatusCodeReturnsServerErrorWithoutRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any())).thenReturn(WebhookResponse.noData(Map.of(), 0));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isInternalServerError());

        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testAsyncTriggerServesPlainRawWithoutSandbox() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_RESPONSE_FLAGS);
        when(webhookWorkflowExecutor.getWebhookResponse(any()))
            .thenReturn(WebhookResponse.raw("Thanks", Map.of(), 200));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/plain"))
            .andExpect(header().doesNotExist("Content-Security-Policy"));
    }

    @Test
    void testRequestAboveTheLimitIsRefusedWithoutRun() throws Exception {
        limitRequests();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());
        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "60"))
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(429))
            .andExpect(jsonPath("$.detail").value("Request limit reached. Try again in 60 seconds."));

        verify(webhookWorkflowExecutor, times(1)).executeAsync(any(), any());
    }

    @Test
    void testStreamingRequestAboveTheLimitIsRefusedWithoutRun() throws Exception {
        limitRequests();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        mockMvc.perform(post("/webhooks/{id}/sse", workflowExecutionId.toString()))
            .andExpect(status().isOk());
        mockMvc.perform(post("/webhooks/{id}/sse", workflowExecutionId.toString()))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "60"))
            .andExpect(jsonPath("$.status").value(429));

        verify(webhookWorkflowExecutor, times(1)).stream(any(), any(), any());
    }

    @Test
    void testForgedIdsDoNotUseTheLimitOfTheTenant() throws Exception {
        limitRequests();

        WorkflowExecutionId forgedWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "forged-uuid", "trigger_1");

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenAnswer(invocation -> {
            WorkflowExecutionId requestedWorkflowExecutionId = invocation.getArgument(0);

            if ("forged-uuid".equals(requestedWorkflowExecutionId.getWorkflowUuid())) {
                throw new IllegalArgumentException("Workflow does not exist");
            }

            return ASYNC_EXECUTION_FLAGS;
        });

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(
                () -> mockMvc.perform(post("/webhooks/{id}", forgedWorkflowExecutionId.toString())))
                    .hasRootCauseMessage("Workflow does not exist");
            assertThatThrownBy(
                () -> mockMvc.perform(post("/webhooks/{id}/sse", forgedWorkflowExecutionId.toString())))
                    .hasRootCauseMessage("Workflow does not exist");
        }

        verify(requestLimiter, never()).tryConsume(any());

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());
    }

    @Test
    void testTenantsDoNotShareTheLimit() throws Exception {
        limitRequests();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        String firstTenantId = getWorkflowExecutionIdString("tenant1");
        String secondTenantId = getWorkflowExecutionIdString("tenant2");

        mockMvc.perform(post("/webhooks/{id}", firstTenantId))
            .andExpect(status().isOk());
        mockMvc.perform(post("/webhooks/{id}", firstTenantId))
            .andExpect(status().isTooManyRequests());
        mockMvc.perform(post("/webhooks/{id}", secondTenantId))
            .andExpect(status().isOk());
    }

    @Test
    void testRequestsThatStartNoRunAreNotCharged() throws Exception {
        limitRequests();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.HANDLED);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());
        mockMvc.perform(head("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isGone());

        when(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(any()))
            .thenReturn(Optional.of(ASYNC_EXECUTION_FLAGS));

        mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isOk());

        verify(requestLimiter, never()).tryConsume(any());
    }

    @Test
    void testStreamingRequestToADisabledWorkflowIsNotCharged() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);

        mockMvc.perform(post("/webhooks/{id}/sse", workflowExecutionId.toString()))
            .andExpect(status().isOk());

        verify(requestLimiter, never()).tryConsume(any());
        verify(webhookWorkflowExecutor).stream(any(), any(), any());
    }

    @Test
    void testWithoutALimitTheRequestIsHandledAsBefore() throws Exception {
        when(requestLimiter.isLimited(any())).thenReturn(false);
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/webhooks/{id}", workflowExecutionId.toString()))
                .andExpect(status().isOk());
        }

        verify(requestLimiter, never()).tryConsume(any());
        verify(webhookWorkflowExecutor, times(5)).getWebhookTriggerFlags(any());
        verify(webhookWorkflowExecutor, times(5)).executeAsync(any(), any());
    }

    @Test
    void testARefusedSyncRunIsAnsweredWithTooManyRequests() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(SYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.executeSync(any(), any()))
            .thenThrow(RunLimitExceededException.ofConcurrentRuns());

        createMockMvcWithControllerAdvice().perform(post("/webhooks/{id}", workflowExecutionId.toString()))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(
                jsonPath("$.detail")
                    .value("Concurrent workflow run limit reached. Try again when a running workflow finishes."));
    }

    @Test
    void testARefusedStreamingRunIsAnsweredWithTooManyRequests() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.stream(any(), any(), any()))
            .thenThrow(RunLimitExceededException.ofConcurrentRuns());

        createMockMvcWithControllerAdvice()
            .perform(
                post("/webhooks/{id}/sse", workflowExecutionId.toString()).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isTooManyRequests())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private MockMvc createMockMvcWithControllerAdvice() {
        return MockMvcBuilders.standaloneSetup(webhookTriggerController)
            .setControllerAdvice(new GlobalResponseEntityExceptionHandler())
            .build();
    }

    private static String getWorkflowExecutionIdString(String tenantId) {
        return TenantContext.callWithTenantId(
            tenantId,
            () -> WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger_1")
                .toString());
    }

    private void limitRequests() {
        Set<String> usedKeys = ConcurrentHashMap.newKeySet();

        RequestLimiter tenantRequestLimiter = new RequestLimiter(
            tenantId -> new PlanLimits(null, null, null, null, 1, 1, null),
            (key, rateLimitPolicy) -> usedKeys.add(key)
                ? RateLimitDecision.ALLOWED : RateLimitDecision.refused(Duration.ofSeconds(60)),
            new StaticListableBeanFactory().getBeanProvider(MeterRegistry.class));

        when(requestLimiter.isLimited(any()))
            .thenAnswer(invocation -> tenantRequestLimiter.isLimited(invocation.getArgument(0)));
        when(requestLimiter.tryConsume(any()))
            .thenAnswer(invocation -> tenantRequestLimiter.tryConsume(invocation.getArgument(0)));
    }

    @Test
    void testCardAnswerOnTheAgentAddressDoesNotStartTheAgent() throws Exception {
        givenTeamsTrigger(
            new MicrosoftTeamsBotInteractivityHandler.Result(200, Map.of("statusCode", 200, "value", "v"), true));

        mockMvc.perform(teamsPost("/webhooks/{id}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.value").value("v"));

        verify(microsoftTeamsBotInteractivityHandler).handle(SIGNED_BODY, BEARER);

        assertNothingRan();
    }

    @Test
    void testCardAnswerOnTheStreamingAddressDoesNotStartTheAgent() throws Exception {
        givenTeamsTrigger(
            new MicrosoftTeamsBotInteractivityHandler.Result(200, Map.of("statusCode", 200, "value", "v"), true));

        mockMvc.perform(teamsPost("/webhooks/{id}/sse"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.value").value("v"));

        assertNothingRan();
    }

    @Test
    void testRefusedRequestOnTheStreamingAddressKeepsItsStatus() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(403, null, true));

        mockMvc.perform(teamsPost("/webhooks/{id}/sse"))
            .andExpect(status().isForbidden())
            .andExpect(content().string(""));

        assertNothingRan();
    }

    @ParameterizedTest
    @CsvSource({
        "/webhooks/{id}, ANSWERED, 200", "/webhooks/{id}, RETRY, 503", "/webhooks/{id}/sse, ANSWERED, 200",
        "/webhooks/{id}/sse, RETRY, 503"
    })
    void testTypedTeamsAnswerStartsNoRun(String path, TypedAnswerResolver.Result result, int status)
        throws Exception {

        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, false));

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(microsoftTeamsBotTypedAnswerHandler.handle(SIGNED_BODY, BEARER)).thenReturn(result);

        mockMvc.perform(teamsPost(path))
            .andExpect(status().is(status));

        assertNothingRan();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/webhooks/{id}", "/webhooks/{id}/sse"
    })
    void testTeamsCardPressIsNotATypedAnswer(String path) throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, true));

        mockMvc.perform(teamsPost(path))
            .andExpect(status().isOk());

        verifyNoInteractions(microsoftTeamsBotTypedAnswerHandler);
        assertNothingRan();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/webhooks/{id}", "/webhooks/{id}/sse"
    })
    void testTypedTeamsAnswerIsLookedUpInTheTenantOfTheTrigger(String path) throws Exception {
        WorkflowExecutionId tenantWorkflowExecutionId = TenantContext.callWithTenantId(
            "000042", () -> WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1"));
        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, false));

        when(microsoftTeamsBotTypedAnswerHandler.handle(SIGNED_BODY, BEARER)).thenAnswer(invocation -> {
            tenantIdReference.set(TenantContext.getCurrentTenantId());

            return TypedAnswerResolver.Result.ANSWERED;
        });

        mockMvc.perform(teamsPost(path, tenantWorkflowExecutionId))
            .andExpect(status().isOk());

        assertThat(tenantIdReference).hasValue("000042");
    }

    @Test
    void testTeamsMessageGoesToTheTriggerWithoutTheHandlerBeans() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, false));

        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.ok());

        MockMvc mockMvcWithoutHandlers = createMockMvcWithoutHandlers();

        mockMvcWithoutHandlers.perform(teamsPost("/webhooks/{id}"))
            .andExpect(status().isOk());
        mockMvcWithoutHandlers.perform(teamsPost("/webhooks/{id}/sse"))
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor).executeAsync(any(), any());
        verify(webhookWorkflowExecutor).stream(any(), any(), any());
    }

    @Test
    void testMessageOnTheStreamingAddressStartsTheAgent() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, false));

        mockMvc.perform(teamsPost("/webhooks/{id}/sse"))
            .andExpect(status().isOk());

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).stream(any(), webhookRequestCaptor.capture(), any());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        assertThat(webhookRequest.body()
            .getRawContent()).isEqualTo(SIGNED_BODY);
    }

    @Test
    void testMessageOnTheAgentAddressStartsTheAgent() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(200, null, false));

        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.ok());

        mockMvc.perform(teamsPost("/webhooks/{id}"))
            .andExpect(status().isOk());

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).validate(any(), any());
        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestCaptor.capture());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        assertThat(webhookRequest.body()
            .getRawContent()).isEqualTo(SIGNED_BODY);
    }

    @Test
    void testUnsignedMessageOnTheAgentAddressIs401() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(401, null, true));

        mockMvc.perform(teamsPost("/webhooks/{id}"))
            .andExpect(status().isUnauthorized());

        verify(webhookWorkflowExecutor, never()).validate(any(), any());

        assertNothingRan();

        when(webhookWorkflowExecutor.validate(any(), any()))
            .thenReturn(new WebhookValidateResponse(null, null, 401));

        mockMvc.perform(
            post("/webhooks/{id}", workflowExecutionId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(SIGNED_BODY))
            .andExpect(status().isUnauthorized());

        verify(microsoftTeamsBotInteractivityHandler, times(1)).handle(any(), any());
        verify(requestLimiter, times(1)).tryConsume(RequestLimitType.SYNC);
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @Test
    void testBearerRequestOnAnotherTriggerIsUnaffected() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        for (WorkflowNodeType triggerType : List.of(
            new WorkflowNodeType("webhook", 1, "autoRespondWithHTTP200"),
            new WorkflowNodeType("microsoftTeams", 1, "newMessage"),
            new WorkflowNodeType("microsoftTeamsBot", 2, "newMessage"))) {

            when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(triggerType);

            mockMvc.perform(teamsPost("/webhooks/{id}"))
                .andExpect(status().isOk());
            mockMvc.perform(teamsPost("/webhooks/{id}/sse"))
                .andExpect(status().isOk());
        }

        verify(webhookWorkflowExecutor, times(3)).executeAsync(any(), any());
        verify(webhookWorkflowExecutor, times(3)).stream(any(), any(), any());
        verifyNoInteractions(microsoftTeamsBotInteractivityHandler);
    }

    @Test
    void testOnlyAPostWithOneBearerTokenIsLookedAt() throws Exception {
        givenTeamsTrigger(new MicrosoftTeamsBotInteractivityHandler.Result(401, null, true));

        when(webhookWorkflowExecutor.validate(any(), any())).thenReturn(WebhookValidateResponse.badRequest());

        String id = workflowExecutionId.toString();

        mockMvc.perform(get("/webhooks/{id}", id).header("Authorization", BEARER));
        mockMvc.perform(post("/webhooks/{id}", id).header("Authorization", "Basic YTpi"));
        mockMvc.perform(post("/webhooks/{id}", id).header("Authorization", BEARER, BEARER));

        verifyNoInteractions(microsoftTeamsBotInteractivityHandler);
        verify(webhookWorkflowExecutor, never()).getTriggerType(any());
    }

    @Test
    void testTypedSlackAnswerStartsNoRun() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(slackTypedAnswerHandler.handle(SIGNED_BODY, "1700000000", "v0=abc", 0))
            .thenReturn(TypedAnswerResolver.Result.ANSWERED);

        mockMvc.perform(slackPost())
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, never()).validate(any(), any());

        assertNothingRan();
    }

    @Test
    void testTypedSlackAnswerThatCameTooEarlyIsSentAgain() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(slackTypedAnswerHandler.handle(SIGNED_BODY, "1700000000", "v0=abc", 2))
            .thenReturn(TypedAnswerResolver.Result.RETRY);

        mockMvc.perform(slackPost().header("X-Slack-Retry-Num", "2"))
            .andExpect(status().isServiceUnavailable());

        assertNothingRan();
    }

    @Test
    void testTypedSlackAnswerIsLookedUpInTheTenantOfTheTrigger() throws Exception {
        WorkflowExecutionId tenantWorkflowExecutionId = TenantContext.callWithTenantId(
            "000042", () -> WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1"));
        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(slackTypedAnswerHandler.handle(SIGNED_BODY, "1700000000", "v0=abc", 0))
            .thenAnswer(invocation -> {
                tenantIdReference.set(TenantContext.getCurrentTenantId());

                return TypedAnswerResolver.Result.ANSWERED;
            });

        mockMvc.perform(slackPost(tenantWorkflowExecutionId))
            .andExpect(status().isOk());

        assertThat(tenantIdReference).hasValue("000042");
    }

    @Test
    void testSlackMessageThatIsNoAnswerRunsWithItsBody() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(slackTypedAnswerHandler.handle(SIGNED_BODY, "1700000000", "v0=abc", 0))
            .thenReturn(TypedAnswerResolver.Result.PASSED_ON);

        mockMvc.perform(slackPost().header("X-Slack-Retry-Num", "many"))
            .andExpect(status().isOk());

        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestCaptor.capture());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        assertThat(webhookRequest.body()
            .getRawContent()).isEqualTo(SIGNED_BODY);
    }

    @Test
    void testTypedSlackAnswerReachesADisabledWorkflow() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(slackTypedAnswerHandler.handle(SIGNED_BODY, "1700000000", "v0=abc", 0))
            .thenReturn(TypedAnswerResolver.Result.ANSWERED);

        mockMvc.perform(slackPost())
            .andExpect(status().isOk());

        assertNothingRan();
    }

    @Test
    void testSlackMessageGoesToTheTriggerWithoutTheHandlerBean() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        MockMvc mockMvcWithoutHandlers = createMockMvcWithoutHandlers();

        mockMvcWithoutHandlers.perform(slackPost())
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor).executeAsync(any(), any());

        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(TELEGRAM_TRIGGER);

        mockMvcWithoutHandlers.perform(telegramPost(TELEGRAM_PRESS))
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor).executeAsync(any(), any());

        mockMvcWithoutHandlers.perform(telegramPost(TELEGRAM_MESSAGE))
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, times(2)).executeAsync(any(), any());

        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(WHATS_APP_TRIGGER);

        mockMvcWithoutHandlers.perform(signedPost())
            .andExpect(status().isOk());

        verify(webhookWorkflowExecutor, times(3)).executeAsync(any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "ANSWERED, 200", "RETRY, 503"
    })
    void testTypedWhatsAppAnswerStartsNoRun(TypedAnswerResolver.Result result, int status) throws Exception {
        givenWhatsAppTrigger();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(whatsAppTypedAnswerHandler.handle(SIGNED_BODY, "sha256=abc")).thenReturn(result);

        mockMvc.perform(signedPost())
            .andExpect(status().is(status));

        assertNothingRan();
    }

    @Test
    void testWhatsAppMessageThatAnswersNothingRunsWithItsBody() throws Exception {
        givenWhatsAppTrigger();

        when(whatsAppTypedAnswerHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(TypedAnswerResolver.Result.PASSED_ON);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        assertThat(getRunBody()).isEqualTo(SIGNED_BODY);
    }

    @Test
    void testWhatsAppButtonPressIsNotLookedUpAsATypedAnswer() throws Exception {
        givenWhatsAppTrigger();

        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.HANDLED);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        assertNothingRan();

        verifyNoInteractions(whatsAppTypedAnswerHandler);
    }

    @Test
    void testSignedPostOnAnotherTriggerIsNotATypedWhatsAppAnswer() throws Exception {
        givenWhatsAppTrigger();

        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(TEAMS_TRIGGER);

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        assertThat(getRunBody()).isEqualTo(SIGNED_BODY);

        verifyNoInteractions(whatsAppTypedAnswerHandler);
    }

    @Test
    void testTypedWhatsAppAnswerIsLookedUpInTheTenantOfTheTrigger() throws Exception {
        WorkflowExecutionId tenantWorkflowExecutionId = TenantContext.callWithTenantId(
            "000042", () -> WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1"));
        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        givenWhatsAppTrigger();

        when(whatsAppTypedAnswerHandler.handle(SIGNED_BODY, "sha256=abc")).thenAnswer(invocation -> {
            tenantIdReference.set(TenantContext.getCurrentTenantId());

            return TypedAnswerResolver.Result.ANSWERED;
        });

        mockMvc.perform(signedPost(tenantWorkflowExecutionId))
            .andExpect(status().isOk());

        assertThat(tenantIdReference).hasValue("000042");
    }

    @Test
    void testPendingEnableIsAnsweredBeforeATypedWhatsAppAnswer() throws Exception {
        givenWhatsAppTrigger();

        when(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(any()))
            .thenReturn(Optional.of(ON_ENABLE_VALIDATION_FLAGS));
        when(webhookWorkflowExecutor.validatePendingEnable(any(), any()))
            .thenReturn(new WebhookValidateResponse("42", Map.of(), 200));

        mockMvc.perform(signedPost())
            .andExpect(status().isOk());

        verifyNoInteractions(whatsAppInteractivityHandler, whatsAppTypedAnswerHandler);
    }

    @Test
    void testOnlyASignedSlackPostOnTheTriggerAddressIsLookedAt() throws Exception {
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);

        String id = workflowExecutionId.toString();

        mockMvc.perform(
            post("/webhooks/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content(SIGNED_BODY))
            .andExpect(status().isOk());
        mockMvc.perform(get("/webhooks/{id}", id).header("X-Slack-Signature", "v0=abc"))
            .andExpect(status().isOk());
        mockMvc.perform(
            post("/webhooks/{id}/sse", id).contentType(MediaType.APPLICATION_JSON)
                .content(SIGNED_BODY)
                .header("X-Slack-Signature", "v0=abc"))
            .andExpect(status().isOk());

        verifyNoInteractions(slackTypedAnswerHandler);
    }

    private void assertNothingRan() {
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
        verify(webhookWorkflowExecutor, never()).executeSync(any(), any());
        verify(webhookWorkflowExecutor, never()).stream(any(), any(), any());
        verify(requestLimiter, never()).tryConsume(any());
    }

    private void givenTeamsTrigger(MicrosoftTeamsBotInteractivityHandler.Result result) {
        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(TEAMS_TRIGGER);
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_WITH_VALIDATION_FLAGS);
        when(microsoftTeamsBotInteractivityHandler.handle(SIGNED_BODY, BEARER)).thenReturn(result);
        when(microsoftTeamsBotTypedAnswerHandler.handle(SIGNED_BODY, BEARER))
            .thenReturn(TypedAnswerResolver.Result.PASSED_ON);
    }

    private MockMvc createMockMvcWithoutHandlers() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        return MockMvcBuilders
            .standaloneSetup(
                new WebhookTriggerController(
                    applicationProperties, tempFileStorage, webhookWorkflowExecutor, requestLimiter,
                    beanFactory.getBeanProvider(MicrosoftTeamsBotInteractivityHandler.class),
                    beanFactory.getBeanProvider(MicrosoftTeamsBotTypedAnswerHandler.class),
                    beanFactory.getBeanProvider(SlackTypedAnswerHandler.class),
                    beanFactory.getBeanProvider(TelegramInteractivityHandler.class),
                    beanFactory.getBeanProvider(TelegramTypedAnswerHandler.class),
                    beanFactory.getBeanProvider(WhatsAppInteractivityHandler.class),
                    beanFactory.getBeanProvider(WhatsAppTypedAnswerHandler.class)))
            .build();
    }

    private MockHttpServletRequestBuilder teamsPost(String path) {
        return teamsPost(path, workflowExecutionId);
    }

    private static MockHttpServletRequestBuilder teamsPost(String path, WorkflowExecutionId workflowExecutionId) {
        return post(path, workflowExecutionId.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(SIGNED_BODY)
            .header("Authorization", BEARER);
    }

    @ParameterizedTest
    @CsvSource({
        "HANDLED, 200", "IGNORED, 200", "UNAUTHORIZED, 200", "UNAVAILABLE, 503"
    })
    void testTelegramPressOnTheTriggerAddressStartsNoRun(TelegramInteractivityHandler.Result result, int status)
        throws Exception {

        givenTelegramTrigger();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(telegramInteractivityHandler.handleFromTrigger(TELEGRAM_PRESS, "secret")).thenReturn(result);

        mockMvc.perform(telegramPost(TELEGRAM_PRESS))
            .andExpect(status().is(status));

        verify(telegramInteractivityHandler).handleFromTrigger(TELEGRAM_PRESS, "secret");
        verifyNoInteractions(telegramTypedAnswerHandler);
        verify(webhookWorkflowExecutor, never()).executeAsync(any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "ANSWERED, 200", "RETRY, 503"
    })
    void testTypedTelegramAnswerStartsNoRun(TypedAnswerResolver.Result result, int status) throws Exception {
        givenTelegramTrigger();

        when(webhookWorkflowExecutor.isWorkflowDisabled(any())).thenReturn(true);
        when(telegramTypedAnswerHandler.handle(TELEGRAM_MESSAGE, "secret")).thenReturn(result);

        mockMvc.perform(telegramPost(TELEGRAM_MESSAGE))
            .andExpect(status().is(status));

        assertNothingRan();
    }

    @Test
    void testTelegramPostsAreLookedUpInTheTenantOfTheTrigger() throws Exception {
        WorkflowExecutionId tenantWorkflowExecutionId = TenantContext.callWithTenantId(
            "000042", () -> WorkflowExecutionId.of(PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1"));
        AtomicReference<String> answerTenantIdReference = new AtomicReference<>();
        AtomicReference<String> pressTenantIdReference = new AtomicReference<>();

        givenTelegramTrigger();

        when(telegramTypedAnswerHandler.handle(TELEGRAM_MESSAGE, "secret")).thenAnswer(invocation -> {
            answerTenantIdReference.set(TenantContext.getCurrentTenantId());

            return TypedAnswerResolver.Result.ANSWERED;
        });
        when(telegramInteractivityHandler.handleFromTrigger(TELEGRAM_PRESS, "secret")).thenAnswer(invocation -> {
            pressTenantIdReference.set(TenantContext.getCurrentTenantId());

            return TelegramInteractivityHandler.Result.HANDLED;
        });

        mockMvc.perform(telegramPost(TELEGRAM_MESSAGE, tenantWorkflowExecutionId))
            .andExpect(status().isOk());
        mockMvc.perform(telegramPost(TELEGRAM_PRESS, tenantWorkflowExecutionId))
            .andExpect(status().isOk());

        assertThat(answerTenantIdReference).hasValue("000042");
        assertThat(pressTenantIdReference).hasValue("000042");
    }

    @Test
    void testTelegramMessageRunsWithItsBody() throws Exception {
        givenTelegramTrigger();

        when(telegramTypedAnswerHandler.handle(TELEGRAM_MESSAGE, "secret"))
            .thenReturn(TypedAnswerResolver.Result.PASSED_ON);

        mockMvc.perform(telegramPost(TELEGRAM_MESSAGE))
            .andExpect(status().isOk());

        assertThat(getRunBody()).isEqualTo(TELEGRAM_MESSAGE);

        verifyNoInteractions(telegramInteractivityHandler);
    }

    @Test
    void testTelegramPressOnAnotherTriggerRunsWithItsBody() throws Exception {
        givenTelegramTrigger();

        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(TEAMS_TRIGGER);

        mockMvc.perform(telegramPost(TELEGRAM_PRESS))
            .andExpect(status().isOk());

        assertThat(getRunBody()).isEqualTo(TELEGRAM_PRESS);

        verifyNoInteractions(telegramInteractivityHandler, telegramTypedAnswerHandler);
    }

    @Test
    void testOnlyATelegramPostLooksUpTheTriggerType() throws Exception {
        givenTelegramTrigger();

        mockMvc.perform(
            get("/webhooks/{id}", workflowExecutionId.toString())
                .header("X-Telegram-Bot-Api-Secret-Token", "secret"));
        mockMvc.perform(
            post("/webhooks/{id}", workflowExecutionId.toString()).contentType(MediaType.APPLICATION_JSON)
                .content(TELEGRAM_PRESS));

        verify(webhookWorkflowExecutor, never()).getTriggerType(any());
        verifyNoInteractions(telegramInteractivityHandler, telegramTypedAnswerHandler);
    }

    private String getRunBody() {
        ArgumentCaptor<WebhookRequest> webhookRequestCaptor = ArgumentCaptor.forClass(WebhookRequest.class);

        verify(webhookWorkflowExecutor).executeAsync(any(), webhookRequestCaptor.capture());

        WebhookRequest webhookRequest = webhookRequestCaptor.getValue();

        return webhookRequest.body()
            .getRawContent();
    }

    private void givenTelegramTrigger() {
        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(TELEGRAM_TRIGGER);
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
    }

    private MockHttpServletRequestBuilder telegramPost(String body) {
        return telegramPost(body, workflowExecutionId);
    }

    private MockHttpServletRequestBuilder telegramPost(String body, WorkflowExecutionId workflowExecutionId) {
        return post("/webhooks/{id}", workflowExecutionId.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header("X-Telegram-Bot-Api-Secret-Token", "secret");
    }

    private MockHttpServletRequestBuilder slackPost() {
        return slackPost(workflowExecutionId);
    }

    private static MockHttpServletRequestBuilder slackPost(WorkflowExecutionId workflowExecutionId) {
        return post("/webhooks/{id}", workflowExecutionId.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(SIGNED_BODY)
            .header("X-Slack-Request-Timestamp", "1700000000")
            .header("X-Slack-Signature", "v0=abc");
    }

    private void givenWhatsAppTrigger() {
        when(webhookWorkflowExecutor.getTriggerType(any())).thenReturn(WHATS_APP_TRIGGER);
        when(webhookWorkflowExecutor.getWebhookTriggerFlags(any())).thenReturn(ASYNC_EXECUTION_FLAGS);
        when(whatsAppInteractivityHandler.handle(SIGNED_BODY, "sha256=abc"))
            .thenReturn(WhatsAppInteractivityHandler.Result.IGNORED);
    }

    private MockHttpServletRequestBuilder signedPost() {
        return signedPost(workflowExecutionId);
    }

    private static MockHttpServletRequestBuilder signedPost(WorkflowExecutionId workflowExecutionId) {
        return post("/webhooks/{id}", workflowExecutionId.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(SIGNED_BODY)
            .header("X-Hub-Signature-256", "sha256=abc");
    }
}
