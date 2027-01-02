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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.ComponentDsl.trigger;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.PropertiesDataSource;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.DynamicPropertiesProperty;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.OptionsFunction;
import com.bytechef.component.definition.TriggerDefinition.PollFunction;
import com.bytechef.component.definition.TriggerDefinition.PollOutput;
import com.bytechef.component.definition.TriggerDefinition.PropertiesFunction;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookDisableConsumer;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookRequestFunction;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateFunction;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateOnEnableWithConnectionFunction;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateWithConnectionFunction;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
public class TriggerDefinitionServiceTest {

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private ComponentDefinitionRegistry componentDefinitionRegistry;

    @Mock
    private ContextFactory contextFactory;

    @Mock
    private TriggerContext triggerContext;

    @BeforeEach
    void setUpMocks() {
        lenient().when(contextFactory.createTriggerContext(
            Mockito.anyString(), Mockito.anyInt(), Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.any(),
            Mockito.any(), Mockito.any(), Mockito.anyBoolean(), Mockito.any()))
            .thenReturn(triggerContext);
    }

    @Test
    public void testExecutePollingTrigger() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> new PollOutput(
                List.of("Test Record"), Map.of("lastPolledAt", System.currentTimeMillis()), false);

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        TriggerOutput output = triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, null, null, null,
            PlatformType.AUTOMATION, false);

        assertNotNull(output, "TriggerOutput should not be null");
        assertNotNull(output.value(), "Output should not be null");
        assertInstanceOf(List.class, output.value(), "Output should be a List");

        List<?> records = (List<?>) output.value();

        assertTrue(records.contains("Test Record"), "Output should contain the test record");

        assertNotNull(output.state(), "Closure parameters should not be null");
        assertTrue(
            ((Map<?, ?>) output.state()).containsKey("lastPolledAt"), "Closure parameters should contain lastPolledAt");
    }

    @Test
    public void testExecutePollingTriggerWithProviderException() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        ProviderException providerException = new ProviderException("Test provider exception");

        PollFunction mockPollFunction = (inputParameters, connectionParameters, closureParameters, context) -> {
            throw providerException;
        };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        ProviderException thrownException = assertThrows(ProviderException.class, () -> {
            triggerDefinitionService.executeTrigger(
                "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, null, null, null,
                PlatformType.AUTOMATION, false);
        });

        assertSame(
            providerException, thrownException,
            "The thrown exception should be the same instance as the original ProviderException");
    }

    @Test
    public void testExecutePollingTriggerSkipsOnRateLimit() {
        // The provider has hit its per-minute quota: poll() fails with HTTP 429.
        assertPollingTriggerSkipsOnTransientError(new ProviderException(
            429, "Quota exceeded for quota metric 'Expensive Reads'"));
    }

    @Test
    public void testExecutePollingTriggerSkipsOnServiceUnavailable() {
        // The provider is temporarily down: poll() fails with HTTP 503.
        assertPollingTriggerSkipsOnTransientError(new ProviderException(503, "Service Unavailable"));
    }

    @Test
    public void testExecutePollingTriggerSkipsOnRetryAfterHeader() {
        // A Retry-After header marks the error transient even when the status code is not itself retryable (409).
        assertPollingTriggerSkipsOnTransientError(
            ProviderException.getProviderException(409, "Conflict", Map.of("Retry-After", List.of("120"))));
    }

    private void assertPollingTriggerSkipsOnTransientError(ProviderException providerException) {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        // A transient provider failure must skip the cycle (no records, no exception) while preserving the prior
        // closure state so the next scheduled poll resumes from the same cursor.
        PollFunction mockPollFunction = (inputParameters, connectionParameters, closureParameters, context) -> {
            throw providerException;
        };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        Map<String, Object> priorState = Map.of("cursor", "page-1");

        ListAppender<ILoggingEvent> logAppender = attachLogAppender();

        TriggerOutput output;

        try {
            output = triggerDefinitionService.executeTrigger(
                "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), priorState, null, null,
                null,
                PlatformType.AUTOMATION, false);
        } finally {
            detachLogAppender(logAppender);
        }

        assertNotNull(output, "TriggerOutput should not be null");
        assertInstanceOf(List.class, output.value(), "Output should be a List");
        assertTrue(((List<?>) output.value()).isEmpty(), "A skipped poll should yield no records");
        assertEquals(priorState, output.state(), "Closure state must be preserved across a skipped poll cycle");

        boolean warningLogged = logAppender.list.stream()
            .anyMatch(event -> {
                String formattedMessage = event.getFormattedMessage();

                return event.getLevel() == Level.WARN && formattedMessage.contains("testComponent")
                    && formattedMessage.contains("testTrigger");
            });

        assertTrue(warningLogged, "A WARN naming the skipped trigger should be emitted instead of an error");
    }

    @Test
    public void testExecutePollingTriggerSkipsMidPaginationKeepingPartialRecordsAndCursor() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        AtomicInteger pollCount = new AtomicInteger();

        // The first page succeeds and advances the cursor without asking to stop; the second page hits a 429. The
        // records already collected and the cursor advanced by the first page must be retained so the next scheduled
        // poll resumes from there rather than discarding partial progress.
        PollFunction mockPollFunction = (inputParameters, connectionParameters, closureParameters, context) -> {
            if (pollCount.incrementAndGet() == 1) {
                return new PollOutput(List.of("record-page-1"), Map.of("cursor", "page-2"), false);
            }

            throw new ProviderException(429, "Quota exceeded");
        };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        TriggerOutput output = triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), Map.of("cursor", "page-1"),
            null,
            null, null, PlatformType.AUTOMATION, false);

        assertNotNull(output, "TriggerOutput should not be null");
        assertEquals(
            List.of("record-page-1"), output.value(), "Records collected before the transient error must be kept");
        assertEquals(
            Map.of("cursor", "page-2"), output.state(), "Cursor must reflect the last successfully polled page");
        assertEquals(2, pollCount.get(), "The second page should have been attempted before the skip");
    }

    @Test
    public void testExecutePollingTriggerStopsAfterMaxIterations() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        AtomicInteger pollCount = new AtomicInteger();

        // A component that always asks to be polled again (pollImmediately = true), advancing its cursor every
        // call. It stops only after a large, finite number of pages purely so this test cannot hang if the
        // production poll loop is unbounded.
        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> {
                int page = pollCount.incrementAndGet();

                return new PollOutput(List.of("record-" + page), Map.of("cursor", page), page < 5000);
            };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        TriggerOutput output = triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, null, null, null,
            PlatformType.AUTOMATION, false);

        List<?> records = (List<?>) output.value();

        // The production cap is MAX_POLLING_TRIGGER_ITERATIONS=100 in-loop iterations, plus the initial poll that
        // runs before the loop — so a single execution can call pollFunction at most 101 times. The bound is set to
        // exactly that so any off-by-one regression in the iteration cap fails this test.
        assertTrue(
            pollCount.get() <= 101,
            "Polling must stop at MAX_POLLING_TRIGGER_ITERATIONS + 1 calls, but pollFunction was called " +
                pollCount.get() + " times");
        assertTrue(
            records.size() <= 101,
            "Accumulated records must be bounded by the iteration cap, but " + records.size() +
                " records were collected");
    }

    @Test
    public void testExecutePollingTriggerStopsAfterMaxRecords() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        AtomicInteger pollCount = new AtomicInteger();

        // Each poll returns a large batch and asks to be polled again. It stops only after a finite number of
        // pages so the test terminates even if the production poll loop fails to bound accumulation.
        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> {
                int page = pollCount.incrementAndGet();

                List<Object> batch = new ArrayList<>();

                for (int i = 0; i < 500; i++) {
                    batch.add("record-" + page + "-" + i);
                }

                return new PollOutput(batch, Map.of("cursor", page), page < 100);
            };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        TriggerOutput output = triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, null, null, null,
            PlatformType.AUTOMATION, false);

        List<?> records = (List<?>) output.value();

        // The production cap is MAX_POLLING_TRIGGER_RECORDS=10_000. The pollFunction returns 500 records per page,
        // so a correctly-capped run accumulates exactly 10_000; this bound catches any record-cap overshoot.
        assertTrue(
            records.size() <= 10_000,
            "Accumulated records must be bounded by MAX_POLLING_TRIGGER_RECORDS, but " + records.size() +
                " records were collected");
    }

    @Test
    public void testExecutePollingTriggerKeepsPreviousCursorWhenLaterBatchExceedsRemainingCapacity() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        AtomicInteger pollCount = new AtomicInteger();

        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> {
                int page = pollCount.incrementAndGet();

                List<Object> batch = new ArrayList<>();

                for (int i = 0; i < (page == 1 ? 9_999 : 100); i++) {
                    batch.add("record-" + page + "-" + i);
                }

                return new PollOutput(batch, Map.of("cursor", page), false);
            };

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        TriggerOutput output = triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), Map.of("cursor", 0), null,
            null, null, PlatformType.AUTOMATION, false);

        List<?> records = (List<?>) output.value();

        assertEquals(9_999, records.size(), "A batch that does not fit must be dropped as a whole");
        assertEquals(
            Map.of("cursor", 1), output.state(),
            "The cursor must stay at the last batch that was kept so the dropped batch is polled again");
        assertEquals(2, pollCount.get());
    }

    @Test
    public void testExecutePollingTriggerLogsWarningWhenCapTrips() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        // A component that never finishes paginating: it always asks to be polled again. The production poll
        // loop must stop it at a safety cap and log a warning that names the runaway trigger.
        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> new PollOutput(
                List.of("record"), Map.of("cursor", System.nanoTime()), true);

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));
        when(mockTriggerDefinition.getBatch()).thenReturn(false);

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        ListAppender<ILoggingEvent> logAppender = attachLogAppender();

        try {
            triggerDefinitionService.executeTrigger(
                "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, null, null, null,
                PlatformType.AUTOMATION, false);
        } finally {
            detachLogAppender(logAppender);
        }

        boolean warningLogged = logAppender.list.stream()
            .anyMatch(event -> {
                String formattedMessage = event.getFormattedMessage();

                return event.getLevel() == Level.WARN && formattedMessage.contains("testComponent")
                    && formattedMessage.contains("testTrigger");
            });

        assertTrue(
            warningLogged, "A WARN log naming the runaway trigger should be emitted when a polling safety cap trips");
    }

    @Disabled
    @Test
    public void testGetTriggerDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetTriggerDefinitions() {
        // TODO
    }

    private static ListAppender<ILoggingEvent> attachLogAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(TriggerDefinitionServiceImpl.class);

        ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

        logAppender.start();
        logger.addAppender(logAppender);

        return logAppender;
    }

    private static void detachLogAppender(ListAppender<ILoggingEvent> logAppender) {
        Logger logger = (Logger) LoggerFactory.getLogger(TriggerDefinitionServiceImpl.class);

        logger.detachAppender(logAppender);
    }

    @Test
    public void testExecuteTriggerPassesTheTriggerExecutionIdToTheContextFactory() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.POLLING);

        PollFunction mockPollFunction =
            (inputParameters, connectionParameters, closureParameters, context) -> new PollOutput(
                List.of(), Map.of(), false);

        when(mockTriggerDefinition.getPoll()).thenReturn(Optional.of(mockPollFunction));
        when(mockTriggerDefinition.getBatch()).thenReturn(false);
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, 4200L, Collections.emptyMap(), null, null, null, null,
            PlatformType.AUTOMATION, false);

        Mockito.verify(contextFactory)
            .createTriggerContext(
                Mockito.eq("testComponent"), Mockito.eq(1), Mockito.eq("testTrigger"), Mockito.any(), Mockito.any(),
                Mockito.any(), Mockito.any(), Mockito.any(), Mockito.eq(false), Mockito.eq(4200L));
    }

    @Test
    public void testExecuteTriggerValidatesWebhookRequestThatWasNotValidated() {
        AtomicInteger validateCalls = new AtomicInteger();

        TriggerOutput triggerOutput = executeWebhookTrigger(
            validateCalls, WebhookValidateResponse.ok(), createWebhookRequest());

        assertEquals(1, validateCalls.get());
        assertEquals(Map.of("received", true), triggerOutput.value());
    }

    @Test
    public void testExecuteTriggerSkipsValidationForValidatedWebhookRequest() {
        AtomicInteger validateCalls = new AtomicInteger();

        TriggerOutput triggerOutput = executeWebhookTrigger(
            validateCalls, WebhookValidateResponse.ok(), createWebhookRequest().asValidated());

        assertEquals(0, validateCalls.get());
        assertEquals(Map.of("received", true), triggerOutput.value());
    }

    @Test
    public void testExecuteTriggerRejectsWebhookRequestThatFailsValidation() {
        AtomicInteger validateCalls = new AtomicInteger();

        IllegalStateException illegalStateException = assertThrows(
            IllegalStateException.class,
            () -> executeWebhookTrigger(validateCalls, WebhookValidateResponse.badRequest(), createWebhookRequest()));

        assertEquals("Invalid trigger signature.", illegalStateException.getMessage());
    }

    @Test
    public void testExecuteWebhookValidatePassesConnectionParameters() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        AtomicReference<Parameters> connectionParametersReference = new AtomicReference<>();

        WebhookValidateWithConnectionFunction webhookValidateFunction = (
            inputParameters, connectionParameters, headers, parameters, body, method, context) -> {

            connectionParametersReference.set(connectionParameters);

            return WebhookValidateResponse.unauthorized();
        };

        when(mockTriggerDefinition.getWebhookValidate()).thenReturn(Optional.of(webhookValidateFunction));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        WebhookValidateResponse webhookValidateResponse = triggerDefinitionService.executeWebhookValidate(
            "testComponent", 1, "testTrigger", Collections.emptyMap(), createWebhookRequest(),
            createComponentConnection(), 1L, PlatformType.AUTOMATION);

        assertEquals(401, webhookValidateResponse.status());

        Parameters connectionParameters = connectionParametersReference.get();

        assertNotNull(connectionParameters);
        assertEquals("secret", connectionParameters.getRequiredString("authToken"));
    }

    @Test
    public void testExecuteWebhookValidateCallsLegacyFunctionUnchanged() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        AtomicInteger validateCalls = new AtomicInteger();

        WebhookValidateFunction webhookValidateFunction = (
            inputParameters, headers, parameters, body, method, context) -> {

            validateCalls.incrementAndGet();

            return WebhookValidateResponse.ok();
        };

        when(mockTriggerDefinition.getWebhookValidate()).thenReturn(Optional.of(webhookValidateFunction));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        WebhookValidateResponse webhookValidateResponse = triggerDefinitionService.executeWebhookValidate(
            "testComponent", 1, "testTrigger", Collections.emptyMap(), createWebhookRequest(),
            createComponentConnection(), 1L, PlatformType.AUTOMATION);

        assertEquals(200, webhookValidateResponse.status());
        assertEquals(1, validateCalls.get());
    }

    @Test
    public void testExecuteWebhookDisableCreatesTriggerContextWithEnvironment() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        AtomicReference<TriggerContext> triggerContextReference = new AtomicReference<>();

        WebhookDisableConsumer webhookDisableConsumer = (
            inputParameters, connectionParameters, outputParameters, workflowExecutionId, context) -> {

            triggerContextReference.set(context);
        };

        when(mockTriggerDefinition.getWebhookDisable()).thenReturn(Optional.of(webhookDisableConsumer));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 3L, "workflowUuid", "testTrigger");

        when(contextFactory.createTriggerContext(
            "testComponent", 1, "testTrigger", 3L, "workflowUuid", null, 5L, PlatformType.AUTOMATION, false))
                .thenReturn(triggerContext);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        triggerDefinitionService.executeWebhookDisable(
            "testComponent", 1, "testTrigger", Map.of(), workflowExecutionId.toString(), Map.of(), null, 5L);

        assertSame(triggerContext, triggerContextReference.get());
    }

    @Test
    public void testExecuteWebhookValidateOnEnablePassesConnectionParameters() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        AtomicReference<Parameters> connectionParametersReference = new AtomicReference<>();

        WebhookValidateOnEnableWithConnectionFunction webhookValidateFunction = (
            inputParameters, connectionParameters, headers, parameters, body, method, context) -> {

            connectionParametersReference.set(connectionParameters);

            return WebhookValidateResponse.unauthorized();
        };

        when(mockTriggerDefinition.getWebhookValidateOnEnable()).thenReturn(Optional.of(webhookValidateFunction));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        WebhookValidateResponse webhookValidateResponse = triggerDefinitionService.executeWebhookValidateOnEnable(
            "testComponent", 1, "testTrigger", Collections.emptyMap(), createWebhookRequest(),
            createComponentConnection(), 1L, PlatformType.AUTOMATION);

        assertEquals(401, webhookValidateResponse.status());
        assertNotNull(connectionParametersReference.get());
    }

    @Test
    public void testExecuteTriggerRevalidatesWithConnection() {
        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        AtomicReference<Parameters> connectionParametersReference = new AtomicReference<>();

        WebhookValidateWithConnectionFunction webhookValidateFunction = (
            inputParameters, connectionParameters, headers, parameters, body, method, context) -> {

            connectionParametersReference.set(connectionParameters);

            return WebhookValidateResponse.unauthorized();
        };

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);
        when(mockTriggerDefinition.getWebhookValidate()).thenReturn(Optional.of(webhookValidateFunction));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        IllegalStateException illegalStateException = assertThrows(
            IllegalStateException.class,
            () -> triggerDefinitionService.executeTrigger(
                "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null,
                createWebhookRequest(), createComponentConnection(), null, PlatformType.AUTOMATION, false));

        assertEquals("Invalid trigger signature.", illegalStateException.getMessage());

        Parameters connectionParameters = connectionParametersReference.get();

        assertNotNull(connectionParameters);
        assertEquals("secret", connectionParameters.getRequiredString("authToken"));
    }

    private static ComponentConnection createComponentConnection() {
        return new ComponentConnection("testComponent", 1, 1L, Map.of("authToken", "secret"), null);
    }

    private static WebhookRequest createWebhookRequest() {
        return new WebhookRequest(Map.of(), Map.of(), null, WebhookMethod.POST);
    }

    private TriggerOutput executeWebhookTrigger(
        AtomicInteger validateCalls, WebhookValidateResponse webhookValidateResponse, WebhookRequest webhookRequest) {

        TriggerDefinition mockTriggerDefinition = mock(TriggerDefinition.class);

        WebhookValidateFunction webhookValidateFunction = (
            inputParameters, headers, parameters, body, method, context) -> {

            validateCalls.incrementAndGet();

            return webhookValidateResponse;
        };
        WebhookRequestFunction webhookRequestFunction = (
            inputParameters, connectionParameters, headers, parameters, body, method, webhookEnableOutputParameters,
            context) -> Map.of("received", true);

        when(mockTriggerDefinition.getType()).thenReturn(TriggerType.STATIC_WEBHOOK);
        lenient().when(mockTriggerDefinition.getWebhookValidate())
            .thenReturn(Optional.of(webhookValidateFunction));
        lenient().when(mockTriggerDefinition.getWebhookRequest())
            .thenReturn(Optional.of(webhookRequestFunction));
        lenient().when(mockTriggerDefinition.getBatch())
            .thenReturn(false);
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(mockTriggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        return triggerDefinitionService.executeTrigger(
            "testComponent", 1, "testTrigger", null, null, null, Collections.emptyMap(), null, webhookRequest, null,
            null, PlatformType.AUTOMATION, false);
    }

    @Test
    public void testExecuteWebhookResponseReturnsTheFunctionResult() {
        WebhookResponse expectedWebhookResponse = WebhookResponse.redirect("https://example.com/thanks");
        AtomicReference<Parameters> receivedInputParameters = new AtomicReference<>();

        TriggerDefinition triggerDefinition = trigger("testTrigger")
            .type(TriggerType.STATIC_WEBHOOK)
            .webhookResponse((inputParameters, context) -> {
                receivedInputParameters.set(inputParameters);

                return expectedWebhookResponse;
            });

        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(triggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        WebhookResponse webhookResponse = triggerDefinitionService.executeWebhookResponse(
            "testComponent", 1, "testTrigger", Map.of("redirectUrl", "https://example.com/thanks"));

        assertSame(expectedWebhookResponse, webhookResponse);

        Parameters inputParameters = receivedInputParameters.get();

        assertEquals("https://example.com/thanks", inputParameters.getString("redirectUrl"));
    }

    @Test
    public void testExecuteWebhookResponseReturnsNullWithoutFunction() {
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "testTrigger"))
            .thenReturn(trigger("testTrigger").type(TriggerType.STATIC_WEBHOOK));

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        assertNull(triggerDefinitionService.executeWebhookResponse("testComponent", 1, "testTrigger", Map.of()));
    }

    @Test
    public void testGetWebhookTriggerFlagsReportsWebhookResponse() {
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "withResponse"))
            .thenReturn(
                trigger("withResponse")
                    .type(TriggerType.STATIC_WEBHOOK)
                    .webhookResponse((inputParameters, context) -> null));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "withoutResponse"))
            .thenReturn(trigger("withoutResponse").type(TriggerType.STATIC_WEBHOOK));

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        WebhookTriggerFlags withResponseFlags = triggerDefinitionService.getWebhookTriggerFlags(
            "testComponent", 1, "withResponse");
        WebhookTriggerFlags withoutResponseFlags = triggerDefinitionService.getWebhookTriggerFlags(
            "testComponent", 1, "withoutResponse");

        assertTrue(withResponseFlags.webhookResponse());
        assertFalse(withoutResponseFlags.webhookResponse());
    }

    @Test
    public void testExecuteOptionsPassesTheWorkflowIdToTheContext() throws Exception {
        DynamicOptionsProperty<?> dynamicOptionsProperty = mock(
            DynamicOptionsProperty.class, Mockito.withSettings()
                .extraInterfaces(Property.class));
        OptionsDataSource<?> optionsDataSource = mock(OptionsDataSource.class);
        OptionsFunction<String> optionsFunction =
            (inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> List.of();

        doReturn(dynamicOptionsProperty).when(componentDefinitionRegistry)
            .getTriggerProperty(
                Mockito.eq("dataTable"), Mockito.eq(1), Mockito.eq("recordCreated"), Mockito.eq("table"),
                Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        doReturn(Optional.of(optionsDataSource)).when(dynamicOptionsProperty)
            .getOptionsDataSource();
        doReturn(optionsFunction).when(optionsDataSource)
            .getOptions();

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        triggerDefinitionService.executeOptions(
            "dataTable", 1, "recordCreated", "table", Map.of(), List.of(), null, null, "workflow-1");

        Mockito.verify(contextFactory)
            .createTriggerContext("dataTable", 1, "recordCreated", null, null, "workflow-1", null, null, null, true);
    }

    @Test
    public void testExecuteOutputPassesTheWorkflowIdToTheContext() {
        TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

        when(componentDefinitionRegistry.getTriggerDefinition("dataTable", 1, "recordCreated"))
            .thenReturn(triggerDefinition);

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        triggerDefinitionService.executeOutput("dataTable", 1, "recordCreated", Map.of(), null, "workflow-1");

        Mockito.verify(contextFactory)
            .createTriggerContext("dataTable", 1, "recordCreated", null, null, "workflow-1", null, null, null, true);
    }

    @Test
    public void testExecuteDynamicPropertiesPassesTheWorkflowIdToTheContext() throws Exception {
        DynamicPropertiesProperty dynamicPropertiesProperty = mock(DynamicPropertiesProperty.class);
        PropertiesDataSource<?> propertiesDataSource = mock(PropertiesDataSource.class);
        PropertiesFunction propertiesFunction =
            (inputParameters, connectionParameters, lookupDependsOnPaths, context) -> List.of();

        doReturn(dynamicPropertiesProperty).when(componentDefinitionRegistry)
            .getTriggerProperty(
                Mockito.eq("dataTable"), Mockito.eq(1), Mockito.eq("recordCreated"), Mockito.eq("columns"),
                Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        doReturn(propertiesDataSource).when(dynamicPropertiesProperty)
            .getDynamicPropertiesDataSource();
        doReturn(propertiesFunction).when(propertiesDataSource)
            .getProperties();

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        triggerDefinitionService.executeDynamicProperties(
            "dataTable", 1, "recordCreated", Map.of(), "columns", List.of(), null, "workflow-1");

        Mockito.verify(contextFactory)
            .createTriggerContext("dataTable", 1, "recordCreated", null, null, "workflow-1", null, null, null, true);
    }

    @Test
    public void testGetTriggerDefinitionWithWebhookDeliveryId() {
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "identified"))
            .thenReturn(
                trigger("identified")
                    .type(TriggerType.STATIC_WEBHOOK)
                    .webhookDeliveryId(WebhookDeliveryId.header("X-Id")));
        when(componentDefinitionRegistry.getTriggerDefinition("testComponent", 1, "anonymous"))
            .thenReturn(
                trigger("anonymous")
                    .type(TriggerType.STATIC_WEBHOOK));

        TriggerDefinitionServiceImpl triggerDefinitionService = new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, eventPublisher, List.of());

        assertEquals(
            WebhookDeliveryId.header("X-Id"),
            triggerDefinitionService.getTriggerDefinition("testComponent", 1, "identified")
                .getWebhookDeliveryId());
        assertNull(
            triggerDefinitionService.getTriggerDefinition("testComponent", 1, "anonymous")
                .getWebhookDeliveryId());
    }
}
