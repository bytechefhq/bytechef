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

package com.bytechef.platform.workflow.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.ExpressionEvaluationException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerExecutionErrorEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerListenerEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerPollEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent;
import com.bytechef.platform.workflow.coordinator.trigger.completion.TriggerCompletionHandler;
import com.bytechef.platform.workflow.coordinator.trigger.dispatcher.TriggerDispatcher;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TriggerCoordinatorTest {

    @Mock
    private Evaluator evaluator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private JobPrincipalAccessor jobPrincipalAccessor;

    @Mock
    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;

    @Mock
    private TriggerCompletionHandler triggerCompletionHandler;

    @Mock
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @Mock
    private TriggerDispatcher triggerDispatcher;

    @Mock
    private TriggerExecutionService triggerExecutionService;

    @Mock
    private TriggerFileStorage triggerFileStorage;

    @Mock
    private TriggerScheduler triggerScheduler;

    @Mock
    private TriggerStateFacade triggerStateFacade;

    @Mock
    private WebhookRequest webhookRequest;

    @Mock
    private WorkflowService workflowService;

    private TriggerCoordinator triggerCoordinator;

    @BeforeEach
    void setUp() {
        triggerCoordinator = new TriggerCoordinator(
            List.of(), List.of(), evaluator, eventPublisher, jobPrincipalAccessorRegistry,
            triggerCompletionHandler, triggerDeliveryFacade, triggerDispatcher, triggerExecutionService,
            triggerFileStorage, triggerScheduler, triggerStateFacade, workflowService);
    }

    @Test
    void testOnTriggerPollEventCancelsOrphanedTriggerOnIllegalArgumentException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenThrow(new IllegalArgumentException("ProjectWorkflow not found"));

        triggerCoordinator.onTriggerPollEvent(new TriggerPollEvent(workflowExecutionId));

        verify(triggerScheduler).cancelPollingTrigger(workflowExecutionId.toString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerPollEventCancelsOrphanedTriggerOnConfigurationException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenReturn("workflow-id");
        when(workflowService.getWorkflow("workflow-id"))
            .thenThrow(new ConfigurationException("Workflow not found", WorkflowErrorType.WORKFLOW_NOT_FOUND));

        triggerCoordinator.onTriggerPollEvent(new TriggerPollEvent(workflowExecutionId));

        verify(triggerScheduler).cancelPollingTrigger(workflowExecutionId.toString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerListenerEventCancelsOrphanedTriggerOnIllegalArgumentException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenThrow(new IllegalArgumentException("ProjectWorkflow not found"));

        TriggerListenerEvent triggerListenerEvent = new TriggerListenerEvent(
            new TriggerListenerEvent.ListenerParameters(workflowExecutionId, Instant.now(), "output"));

        triggerCoordinator.onTriggerListenerEvent(triggerListenerEvent);

        verify(triggerScheduler).cancelScheduleTrigger(workflowExecutionId.toString());
        verifyNoInteractions(triggerExecutionService);
    }

    @Test
    void testOnTriggerListenerEventCancelsOrphanedTriggerOnConfigurationException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenReturn("workflow-id");
        when(workflowService.getWorkflow("workflow-id"))
            .thenThrow(new ConfigurationException("Workflow not found", WorkflowErrorType.WORKFLOW_NOT_FOUND));

        TriggerListenerEvent triggerListenerEvent = new TriggerListenerEvent(
            new TriggerListenerEvent.ListenerParameters(workflowExecutionId, Instant.now(), "output"));

        triggerCoordinator.onTriggerListenerEvent(triggerListenerEvent);

        verify(triggerScheduler).cancelScheduleTrigger(workflowExecutionId.toString());
        verifyNoInteractions(triggerExecutionService);
    }

    @Test
    void testOnTriggerListenerEventSkipsDisabledWorkflowWithoutCancellingTrigger() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWorkflowTrigger(1L, "schedule/v1/interval");

        when(jobPrincipalAccessor.isWorkflowEnabled(1L, "workflow-uuid"))
            .thenReturn(false);

        triggerCoordinator.onTriggerListenerEvent(
            new TriggerListenerEvent(
                new TriggerListenerEvent.ListenerParameters(workflowExecutionId, Instant.now(), "output")));

        verify(triggerScheduler, never()).cancelScheduleTrigger(anyString());
        verifyNoInteractions(triggerExecutionService, triggerCompletionHandler, triggerFileStorage);
    }

    @Test
    void testOnTriggerListenerEventRunsEnabledWorkflow() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWorkflowTrigger(1L, "schedule/v1/interval");

        when(jobPrincipalAccessor.isWorkflowEnabled(1L, "workflow-uuid"))
            .thenReturn(true);
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });

        triggerCoordinator.onTriggerListenerEvent(
            new TriggerListenerEvent(
                new TriggerListenerEvent.ListenerParameters(workflowExecutionId, Instant.now(), "output")));

        verify(triggerCompletionHandler).handle(any(TriggerExecution.class));
        verify(triggerScheduler, never()).cancelScheduleTrigger(anyString());
    }

    @Test
    void testOnTriggerPollEventSkipsDisabledWorkflowWithoutCancellingTrigger() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWorkflowTrigger(1L, "gmail/v1/newEmailPolling");

        when(jobPrincipalAccessor.isWorkflowEnabled(1L, "workflow-uuid"))
            .thenReturn(false);

        triggerCoordinator.onTriggerPollEvent(new TriggerPollEvent(workflowExecutionId));

        verify(triggerScheduler, never()).cancelPollingTrigger(anyString());
        verifyNoInteractions(triggerDispatcher, triggerExecutionService);
    }

    @Test
    void testOnTriggerPollEventDispatchesEnabledWorkflow() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWorkflowTrigger(1L, "gmail/v1/newEmailPolling");

        when(jobPrincipalAccessor.isWorkflowEnabled(1L, "workflow-uuid"))
            .thenReturn(true);
        when(jobPrincipalAccessor.getInputMap(1L, "workflow-uuid"))
            .thenReturn(Map.of());
        when(evaluator.evaluate(anyMap(), anyMap()))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });

        triggerCoordinator.onTriggerPollEvent(new TriggerPollEvent(workflowExecutionId));

        verify(triggerDispatcher).dispatch(any(TriggerExecution.class));
        verify(triggerScheduler, never()).cancelPollingTrigger(anyString());
    }

    @Test
    void testOnTriggerPollEventRecordsFailedTriggerExecutionWithoutCancellingTriggerWhenEvaluationFails() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWorkflowTrigger(1L, "gmail/v1/newEmailPolling");

        when(jobPrincipalAccessor.isWorkflowEnabled(1L, "workflow-uuid"))
            .thenReturn(true);
        when(jobPrincipalAccessor.getInputMap(1L, "workflow-uuid"))
            .thenReturn(Map.of());
        when(evaluator.evaluate(anyMap(), anyMap()))
            .thenThrow(new ExpressionEvaluationException("config('app.x') is not allowed"));
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });

        triggerCoordinator.onTriggerPollEvent(new TriggerPollEvent(workflowExecutionId));

        ArgumentCaptor<TriggerExecutionErrorEvent> eventArgumentCaptor = ArgumentCaptor.forClass(
            TriggerExecutionErrorEvent.class);

        verify(eventPublisher).publishEvent(eventArgumentCaptor.capture());

        TriggerExecutionErrorEvent triggerExecutionErrorEvent = eventArgumentCaptor.getValue();

        TriggerExecution triggerExecution = triggerExecutionErrorEvent.getTriggerExecution();
        ExecutionError executionError = triggerExecutionErrorEvent.getError();

        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.FAILED);
        assertThat(executionError.getMessage()).isEqualTo("config('app.x') is not allowed");

        verify(triggerScheduler, never()).cancelPollingTrigger(anyString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerWebhookEventCancelsOrphanedTriggerOnIllegalArgumentException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenThrow(new IllegalArgumentException("ProjectWorkflow not found"));

        TriggerWebhookEvent triggerWebhookEvent = new TriggerWebhookEvent(
            new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, null));

        triggerCoordinator.onTriggerWebhookEvent(triggerWebhookEvent);

        verify(triggerScheduler).cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerWebhookEventCancelsOrphanedTriggerOnConfigurationException() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(1L, "workflow-uuid"))
            .thenReturn("workflow-id");
        when(workflowService.getWorkflow("workflow-id"))
            .thenThrow(new ConfigurationException("Workflow not found", WorkflowErrorType.WORKFLOW_NOT_FOUND));

        TriggerWebhookEvent triggerWebhookEvent = new TriggerWebhookEvent(
            new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, null));

        triggerCoordinator.onTriggerWebhookEvent(triggerWebhookEvent);

        verify(triggerScheduler).cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerWebhookEventRecordsFailedTriggerExecutionWhenStartFails() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWebhookWorkflowTrigger();

        when(jobPrincipalAccessor.getInputMap(1L, "workflow-uuid"))
            .thenThrow(new IllegalArgumentException("Invalid expression"));
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, null)));

        ArgumentCaptor<Object> eventArgumentCaptor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(eventArgumentCaptor.capture());

        TriggerExecutionErrorEvent triggerExecutionErrorEvent =
            (TriggerExecutionErrorEvent) eventArgumentCaptor.getValue();

        TriggerExecution triggerExecution = triggerExecutionErrorEvent.getTriggerExecution();
        ExecutionError executionError = triggerExecutionErrorEvent.getError();

        assertThat(triggerExecution.getId()).isEqualTo(10L);
        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.FAILED);
        assertThat(executionError).isNotNull();
        assertThat(executionError.getMessage()).isEqualTo("Invalid expression");

        verify(triggerScheduler, never()).cancelDynamicWebhookTriggerRefresh(anyString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerWebhookEventRecordsFailedTriggerExecutionWhenStateLookupFails() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWebhookWorkflowTrigger();

        when(jobPrincipalAccessor.getInputMap(1L, "workflow-uuid"))
            .thenReturn(Map.of());
        when(evaluator.evaluate(anyMap(), anyMap()))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });
        when(triggerStateFacade.fetchValue(workflowExecutionId))
            .thenThrow(new IllegalStateException("Data Storage unavailable"));

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, null)));

        ArgumentCaptor<Object> eventArgumentCaptor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(eventArgumentCaptor.capture());

        TriggerExecutionErrorEvent triggerExecutionErrorEvent =
            (TriggerExecutionErrorEvent) eventArgumentCaptor.getValue();

        TriggerExecution triggerExecution = triggerExecutionErrorEvent.getTriggerExecution();

        assertThat(triggerExecution.getId()).isEqualTo(10L);
        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.FAILED);

        verify(triggerExecutionService, times(1)).create(any(TriggerExecution.class));
        verify(triggerScheduler, never()).cancelDynamicWebhookTriggerRefresh(anyString());
        verifyNoInteractions(triggerDispatcher);
    }

    @Test
    void testOnTriggerWebhookEventPutsTheDeliveryIdIntoTheTriggerExecutionMetadata() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubSuccessfulWebhookDispatch();

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, "delivery-1")));

        TriggerExecution triggerExecution = captureDispatchedTriggerExecution();

        Map<String, ?> metadata = triggerExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.WEBHOOK_DELIVERY_ID)).isEqualTo("delivery-1");
        assertThat(metadata.get(WebhookRequest.WEBHOOK_REQUEST)).isSameAs(webhookRequest);
    }

    @Test
    void testOnTriggerWebhookEventGivesAnEventWithoutDeliveryIdARandomOne() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubSuccessfulWebhookDispatch();

        TriggerWebhookEvent triggerWebhookEvent = new TriggerWebhookEvent(
            new TriggerWebhookEvent.WebhookParameters(
                workflowExecutionId, new WebhookRequest(Map.of(), Map.of(), null, WebhookMethod.POST), null));

        Map<String, Object> message = new HashMap<>(JsonUtils.readMap(JsonUtils.write(triggerWebhookEvent)));

        Map<?, ?> originalWebhookParameters = (Map<?, ?>) message.get("webhookParameters");
        Map<Object, Object> webhookParameters = new HashMap<>(originalWebhookParameters);

        webhookParameters.remove("webhookDeliveryId");
        message.put("webhookParameters", webhookParameters);
        message.remove("webhookDeliveryId");

        String legacyMessage = JsonUtils.write(message);

        assertThat(legacyMessage).doesNotContain("webhookDeliveryId");

        triggerCoordinator.onTriggerWebhookEvent(JsonUtils.read(legacyMessage, TriggerWebhookEvent.class));

        TriggerExecution triggerExecution = captureDispatchedTriggerExecution();

        String deliveryId = (String) triggerExecution.getMetadata()
            .get(MetadataConstants.WEBHOOK_DELIVERY_ID);

        assertThat(UUID.fromString(deliveryId)).isNotNull();

        verifyNoInteractions(triggerDeliveryFacade);
    }

    @Test
    void testOnTriggerWebhookEventSkipsADeliveryWhoseRunsExist() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubWebhookWorkflowTrigger();

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, "delivery-1"))
            .thenReturn(OptionalLong.of(10L));

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, "delivery-1")));

        verifyNoInteractions(eventPublisher, triggerDispatcher, triggerExecutionService);
    }

    @Test
    void testOnTriggerWebhookEventDispatchesARepeatOfAFailedRun() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubSuccessfulWebhookDispatch();

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, "delivery-1"))
            .thenReturn(OptionalLong.of(10L));
        when(triggerDeliveryFacade.hasFailedJobs(workflowExecutionId, "delivery-1")).thenReturn(true);

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, "delivery-1")));

        TriggerExecution triggerExecution = captureDispatchedTriggerExecution();

        Map<String, ?> metadata = triggerExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.WEBHOOK_DELIVERY_ID)).isEqualTo("delivery-1");
    }

    @Test
    void testOnTriggerWebhookEventDispatchesWhenTheDeliveryLookupFails() {
        TenantContext.setCurrentTenantId("test-tenant");

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        stubSuccessfulWebhookDispatch();

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, "delivery-1"))
            .thenThrow(new IllegalStateException("Database unavailable"));

        triggerCoordinator.onTriggerWebhookEvent(
            new TriggerWebhookEvent(
                new TriggerWebhookEvent.WebhookParameters(workflowExecutionId, webhookRequest, "delivery-1")));

        TriggerExecution triggerExecution = captureDispatchedTriggerExecution();

        Map<String, ?> metadata = triggerExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.WEBHOOK_DELIVERY_ID)).isEqualTo("delivery-1");

        verifyNoInteractions(eventPublisher);
    }

    private TriggerExecution captureDispatchedTriggerExecution() {
        ArgumentCaptor<TriggerExecution> triggerExecutionArgumentCaptor = ArgumentCaptor.forClass(
            TriggerExecution.class);

        verify(triggerDispatcher).dispatch(triggerExecutionArgumentCaptor.capture());

        return triggerExecutionArgumentCaptor.getValue();
    }

    private void stubSuccessfulWebhookDispatch() {
        stubWebhookWorkflowTrigger();

        when(jobPrincipalAccessor.getInputMap(1L, "workflow-uuid"))
            .thenReturn(Map.of());
        when(evaluator.evaluate(anyMap(), anyMap()))
            .thenAnswer(invocation -> invocation.getArgument(0));
        when(triggerExecutionService.create(any(TriggerExecution.class)))
            .thenAnswer(invocation -> {
                TriggerExecution triggerExecution = invocation.getArgument(0);

                triggerExecution.setId(10L);

                return triggerExecution;
            });
    }

    private void stubWebhookWorkflowTrigger() {
        stubWorkflowTrigger(1L, "webhook/v1/autoRespondWithHTTP200");
    }

    private void stubWorkflowTrigger(long jobPrincipalId, String triggerType) {
        Workflow workflow = mock(Workflow.class);
        WorkflowTrigger workflowTrigger = new WorkflowTrigger(Map.of("name", "trigger1", "type", triggerType));

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getWorkflowId(jobPrincipalId, "workflow-uuid"))
            .thenReturn("workflow-id");
        when(workflowService.getWorkflow("workflow-id"))
            .thenReturn(workflow);
        when(workflow.getExtensions(WorkflowExtConstants.TRIGGERS, WorkflowTrigger.class, List.of()))
            .thenReturn(List.of(workflowTrigger));
    }
}
