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

package com.bytechef.platform.workflow.coordinator.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.error.ExecutionError;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerExecutionErrorEvent;
import com.bytechef.platform.workflow.coordinator.trigger.error.TriggerErrorHandler;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.TriggerDeliveryFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TriggerExecutionErrorEventListenerTest {

    private static final Logger log = (Logger) LoggerFactory.getLogger(TriggerExecutionErrorEventListener.class);

    private static final String DELIVERY_ID = "delivery-1";
    private static final long FAILED_JOB_ID = 5L;
    private static final long TRIGGER_EXECUTION_ID = 10L;

    private ListAppender<ILoggingEvent> logAppender;

    @Mock
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @Mock
    private TriggerErrorHandler triggerErrorHandler;

    private TriggerExecutionErrorEventListener triggerExecutionErrorEventListener;

    @Mock
    private TriggerExecutionService triggerExecutionService;

    private WorkflowExecutionId workflowExecutionId;

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenantId("test-tenant");

        workflowExecutionId = WorkflowExecutionId.of(PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger1");

        triggerExecutionErrorEventListener = new TriggerExecutionErrorEventListener(
            triggerDeliveryFacade, triggerErrorHandler, triggerExecutionService);

        logAppender = new ListAppender<>();

        logAppender.start();

        log.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        log.detachAppender(logAppender);

        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testOnErrorEventKeepsTheRunsThatTheTriggerExecutionCreated() {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.of(TRIGGER_EXECUTION_ID));

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        verifyNoInteractions(triggerErrorHandler, triggerExecutionService);
        verifyNoMoreInteractions(triggerDeliveryFacade);

        assertThat(getLogLevels()).containsExactly(Level.WARN);
        assertThat(getLogMessages()).allMatch(message -> message.contains("The runs were created"));
        assertThat(getLogMessages()).noneMatch(message -> message.contains(DELIVERY_ID));
    }

    @Test
    void testOnErrorEventCreatesNoFailedRunWhenAnotherTriggerExecutionCreatedTheRuns() {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.of(9L));
        when(triggerDeliveryFacade.failTriggerExecution(triggerExecution, DELIVERY_ID)).thenReturn(true);

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        InOrder inOrder = inOrder(triggerDeliveryFacade);

        inOrder.verify(triggerDeliveryFacade)
            .fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID);
        inOrder.verify(triggerDeliveryFacade)
            .failTriggerExecution(triggerExecution, DELIVERY_ID);

        verifyNoInteractions(triggerErrorHandler, triggerExecutionService);

        assertThat(triggerExecution.getJobIds()).isEmpty();
        assertThat(getLogLevels()).noneMatch(level -> level.isGreaterOrEqual(Level.WARN));
    }

    @Test
    void testOnErrorEventReportsFailedRunsThatARepeatDoesNotRestart() {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.of(9L));
        when(triggerDeliveryFacade.hasFailedJobs(workflowExecutionId, DELIVERY_ID)).thenReturn(true);

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        verify(triggerDeliveryFacade).failTriggerExecution(triggerExecution, DELIVERY_ID);

        assertThat(getLogLevels()).containsExactly(Level.WARN);
        assertThat(getLogMessages()).noneMatch(message -> message.contains(DELIVERY_ID));
    }

    @Test
    void testOnErrorEventFailsTheTriggerExecutionWhenTheRunLookupFails() {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.of(9L));
        when(triggerDeliveryFacade.hasFailedJobs(workflowExecutionId, DELIVERY_ID))
            .thenThrow(new IllegalStateException("Database unavailable"));

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        verify(triggerDeliveryFacade).failTriggerExecution(triggerExecution, DELIVERY_ID);

        assertThat(getLogLevels()).containsExactly(Level.WARN);
    }

    @Test
    void testOnErrorEventCreatesAFailedRunWhenTheDeliveryHasNoRuns() {
        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.empty());

        assertFailedRunIsLinkedThroughTheDelivery(true);

        assertThat(getLogLevels()).containsExactly(Level.ERROR);
    }

    @Test
    void testOnErrorEventCreatesAFailedRunWhenTheDeliveryLookupFails() {
        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenThrow(new IllegalStateException("Database unavailable"));

        assertFailedRunIsLinkedThroughTheDelivery(true);

        assertThat(getLogLevels()).containsExactly(Level.WARN, Level.ERROR);
        assertThat(getLogMessages()).noneMatch(message -> message.contains(DELIVERY_ID));
    }

    @Test
    void testOnErrorEventReportsRunsThatWereCreatedInTheMeantime() {
        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.empty());

        assertFailedRunIsLinkedThroughTheDelivery(false);

        assertThat(getLogLevels()).containsExactly(Level.ERROR, Level.WARN);
        assertThat(getLogMessages()).noneMatch(message -> message.contains(DELIVERY_ID));
    }

    @Test
    void testOnErrorEventStoresTheErrorWhenTheFailedRunCannotBeCreated() {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        when(triggerDeliveryFacade.fetchTriggerExecutionId(workflowExecutionId, DELIVERY_ID))
            .thenReturn(OptionalLong.empty());
        when(triggerDeliveryFacade.failTriggerExecution(triggerExecution, DELIVERY_ID)).thenReturn(true);
        doThrow(new IllegalStateException("Workflow not found"))
            .when(triggerErrorHandler)
            .handleError(triggerExecution);

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        inOrder(triggerDeliveryFacade).verify(triggerDeliveryFacade)
            .failTriggerExecution(triggerExecution, DELIVERY_ID);

        verifyNoInteractions(triggerExecutionService);
    }

    @Test
    void testOnErrorEventWithoutDeliveryIdCreatesAFailedRunAndUpdatesTheTriggerExecution() {
        TriggerExecution triggerExecution = createTriggerExecution(Map.of());

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        InOrder inOrder = inOrder(triggerErrorHandler, triggerExecutionService);

        inOrder.verify(triggerErrorHandler)
            .handleError(triggerExecution);
        inOrder.verify(triggerExecutionService)
            .update(triggerExecution);

        verifyNoInteractions(triggerDeliveryFacade);

        assertThat(getLogLevels()).containsExactly(Level.ERROR);
    }

    private void assertFailedRunIsLinkedThroughTheDelivery(boolean updated) {
        TriggerExecution triggerExecution = createTriggerExecution(
            Map.of(MetadataConstants.WEBHOOK_DELIVERY_ID, DELIVERY_ID));

        doAnswer(invocation -> {
            triggerExecution.addJobId(FAILED_JOB_ID);

            return null;
        })
            .when(triggerErrorHandler)
            .handleError(triggerExecution);

        when(triggerDeliveryFacade.failTriggerExecution(triggerExecution, DELIVERY_ID))
            .thenAnswer(invocation -> {
                assertThat(triggerExecution.getJobIds()).containsExactly(FAILED_JOB_ID);

                return updated;
            });

        triggerExecutionErrorEventListener.onErrorEvent(new TriggerExecutionErrorEvent(triggerExecution));

        inOrder(triggerDeliveryFacade).verify(triggerDeliveryFacade)
            .failTriggerExecution(triggerExecution, DELIVERY_ID);

        verifyNoInteractions(triggerExecutionService);
    }

    private TriggerExecution createTriggerExecution(Map<String, Object> metadata) {
        return TriggerExecution.builder()
            .error(new ExecutionError("Deadline exceeded", List.of()))
            .id(TRIGGER_EXECUTION_ID)
            .metadata(metadata)
            .status(TriggerExecution.Status.FAILED)
            .workflowExecutionId(workflowExecutionId)
            .workflowTrigger(new WorkflowTrigger(Map.of("name", "trigger1", "type", "webhook/v1/webhook")))
            .build();
    }

    private List<Level> getLogLevels() {
        return logAppender.list.stream()
            .map(ILoggingEvent::getLevel)
            .filter(level -> level.isGreaterOrEqual(Level.INFO))
            .toList();
    }

    private List<String> getLogMessages() {
        return logAppender.list.stream()
            .map(ILoggingEvent::getFormattedMessage)
            .toList();
    }
}
