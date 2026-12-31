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

package com.bytechef.platform.webhook.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry.Registration;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.OngoingStubbing;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
class SseStreamBridgeRegistryTest {

    private static final long CALLED_JOB_ID = 43L;
    private static final long JOB_ID = 42L;
    private static final String TENANT_A = "000001";
    private static final String TENANT_B = "000002";

    private SseStreamBridge sseStreamBridge;
    private SseStreamBridgeRegistry sseStreamBridgeRegistry;

    @BeforeEach
    void beforeEach() {
        sseStreamBridge = mock(SseStreamBridge.class);
        sseStreamBridgeRegistry = new SseStreamBridgeRegistry();
    }

    @Test
    void testRegisterDeliversEventsAndCompletesOnTerminalStatus() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendData("Hello");
        sendJobStatus("COMPLETED");

        verify(sseStreamBridge).onEvent("Hello");
        verify(sseStreamBridge).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testAnAskUserQuestionEventThatNoBridgeDeliversIsLoggedAsAWarning() {
        Map<String, Object> questionEvent = Map.of(
            AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.ASK_USER_QUESTION, "questions", List.of());

        doThrow(new IllegalStateException("not delivered")).when(sseStreamBridge)
            .onEvent(questionEvent);

        sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        Logger logger = (Logger) LoggerFactory.getLogger(SseStreamBridgeRegistry.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            sendData(questionEvent);
            sendData("chunk");
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(listAppender.list)
            .filteredOn(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .hasSize(1);
    }

    @Test
    void testAnUndeliveredAskUserQuestionEventResumesTheJobWithoutAnAnswer() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

        when(jobResumeFacade.resumeExpiredJob("resume-id")).thenReturn(JobResumeOutcome.OK);

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, null, Duration.ZERO);

        registry.onSseStreamEvent(
            new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA,
                questionEvent("https://host/job/resume/resume-id")));

        verify(jobResumeFacade, timeout(5000)).resumeExpiredJob("resume-id");
    }

    @Test
    void testAnUndeliveredAskUserQuestionEventRetriesUntilTheJobHasSuspended() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

        when(jobResumeFacade.resumeExpiredJob("resume-id")).thenReturn(
            JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK);

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, null, Duration.ZERO);

        registry.onSseStreamEvent(
            new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA,
                questionEvent("https://host/job/resume/resume-id")));

        verify(jobResumeFacade, timeout(5000).times(3)).resumeExpiredJob("resume-id");
        verify(jobResumeFacade, after(200).times(3)).resumeExpiredJob("resume-id");
    }

    @Test
    void testADeliveredAskUserQuestionEventDoesNotResumeTheJob() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, null, Duration.ZERO);

        registry.register(JOB_ID, sseStreamBridge);

        registry.onSseStreamEvent(
            new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA,
                questionEvent("https://host/job/resume/resume-id")));

        verify(jobResumeFacade, after(200).never()).resumeExpiredJob(any());
    }

    @Test
    void testAnUndeliveredAskUserQuestionEventWithoutAResumeUrlDoesNotResumeTheJob() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, null, Duration.ZERO);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, questionEvent(null)));

        verify(jobResumeFacade, after(200).never()).resumeExpiredJob(any());
    }

    @Test
    void testAnAskUserQuestionEventDeliveredByAnotherNodeDoesNotResumeTheJob() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
        List<SseStreamBridgeRegistry> nodeRegistries = new CopyOnWriteArrayList<>();

        MessageBroker messageBroker = (route, message) -> {
            for (SseStreamBridgeRegistry nodeRegistry : nodeRegistries) {
                nodeRegistry.onSseStreamEvent((SseStreamEvent) message);
            }
        };

        SseStreamBridgeRegistry otherNodeRegistry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, messageBroker,
            Duration.ofMillis(100));
        SseStreamBridgeRegistry streamNodeRegistry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, messageBroker,
            Duration.ofMillis(100));

        nodeRegistries.add(otherNodeRegistry);
        nodeRegistries.add(streamNodeRegistry);

        streamNodeRegistry.register(JOB_ID, sseStreamBridge);

        Map<String, Object> questionEvent = questionEvent("https://host/job/resume/resume-id");

        messageBroker.send(
            SseStreamMessageRoute.SSE_STREAM_EVENTS,
            new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, questionEvent));

        verify(sseStreamBridge).onEvent(questionEvent);
        verify(jobResumeFacade, after(500).never()).resumeExpiredJob(any());
    }

    @Test
    void testAnAskUserQuestionEventThatNoNodeDeliversResumesTheJobOnce() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
        List<SseStreamBridgeRegistry> nodeRegistries = new CopyOnWriteArrayList<>();

        when(jobResumeFacade.resumeExpiredJob("resume-id")).thenReturn(JobResumeOutcome.OK, JobResumeOutcome.GONE);

        MessageBroker messageBroker = (route, message) -> {
            for (SseStreamBridgeRegistry nodeRegistry : nodeRegistries) {
                nodeRegistry.onSseStreamEvent((SseStreamEvent) message);
            }
        };

        nodeRegistries.add(
            new SseStreamBridgeRegistry(
                Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, messageBroker,
                Duration.ZERO));
        nodeRegistries.add(
            new SseStreamBridgeRegistry(
                Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, messageBroker,
                Duration.ZERO));

        messageBroker.send(
            SseStreamMessageRoute.SSE_STREAM_EVENTS,
            new SseStreamEvent(
                JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, questionEvent("https://host/job/resume/resume-id")));

        verify(jobResumeFacade, timeout(5000).times(2)).resumeExpiredJob("resume-id");
    }

    @Test
    void testRegisterSignalsASuspendOnWaitingStatus() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendJobStatus("WAITING");

        verify(sseStreamBridge).onSuspend();
        verify(sseStreamBridge, never()).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterStaysOpenWhileTheJobWaitsOnASubflowAndCompletesAfterItResumes() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        SseStreamEvent sseStreamEvent = new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING");

        sseStreamEvent.putMetadata(SseStreamEvent.METADATA_SUSPENDED, true);
        sseStreamEvent.putMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW, true);

        sseStreamBridgeRegistry.onSseStreamEvent(sseStreamEvent);

        verify(sseStreamBridge, never()).onSuspend();
        verify(sseStreamBridge, never()).onComplete();

        assertThat(registration.completion()).isNotDone();

        sendData("answer");
        sendJobStatus("COMPLETED");

        verify(sseStreamBridge).onEvent("answer");
        verify(sseStreamBridge).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterCompletesOnCancelledStatus() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendJobStatus("CANCELLED");

        verify(sseStreamBridge).onComplete();
        verify(sseStreamBridge, never()).onSuspend();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterReportsAnErrorOnPaymentRequiredStatus() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendJobStatus("PAYMENT_REQUIRED");

        verify(sseStreamBridge).onError(any(RuntimeException.class));
        verify(sseStreamBridge, never()).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterCompletesOnStoppedStatus() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendJobStatus("STOPPED");

        verify(sseStreamBridge).onComplete();
        verify(sseStreamBridge, never()).onSuspend();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterForResumeCompletesWhenTheResumedJobIsStopped() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendJobStatus("STOPPED");

        verify(sseStreamBridge).onComplete();
        verify(sseStreamBridge, never()).onSuspend();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterForResumeIgnoresEventsWhilePendingAndActivatesOnWaitingStatus() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendData("stale delta");
        sendEvent(SseStreamEvent.EVENT_TYPE_COMPLETE, null);
        sendEvent(SseStreamEvent.EVENT_TYPE_ERROR, "stale error");
        sendJobStatus("WAITING");

        verifyNoInteractions(sseStreamBridge);

        assertThat(registration.completion()).isNotDone();

        sendData("Hello");

        verify(sseStreamBridge).onEvent("Hello");
        verify(sseStreamBridge, never()).onComplete();
        verify(sseStreamBridge, never()).onError(any());
    }

    @Test
    void testRegisterDoesNotDeliverTaskStartedEvents() {
        sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendEvent(SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L);
        sendData("Hello");

        verify(sseStreamBridge, never()).onEvent(7L);
        verify(sseStreamBridge).onEvent("Hello");
    }

    @Test
    void testRegisterForResumeActivatesOnTaskStartedWithoutDeliveringIt() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendData("stale delta");

        sendEvent(SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L);
        sendData("Hello");

        verify(sseStreamBridge, never()).onEvent(7L);
        verify(sseStreamBridge, never()).onEvent("stale delta");
        verify(sseStreamBridge).onEvent("Hello");

        assertThat(registration.completion()).isNotDone();
    }

    @Test
    void testRegisterForResumeActivatesImmediatelyWhenWaitingWasAlreadySeen() {
        sendJobStatus("WAITING");

        sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendData("Hello");

        verify(sseStreamBridge).onEvent("Hello");
    }

    @Test
    void testRegisterForResumeConsumesTheSeenWaitingStatusOnce() {
        SseStreamBridge laterSseStreamBridge = mock(SseStreamBridge.class);

        sendJobStatus("WAITING");

        sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);
        sseStreamBridgeRegistry.registerForResume(JOB_ID, laterSseStreamBridge);

        sendData("Hello");

        verify(sseStreamBridge).onEvent("Hello");
        verifyNoInteractions(laterSseStreamBridge);
    }

    @Test
    void testRegisterForResumeIgnoresAWaitingStatusSeenBeforeANonStreamingResume() {
        sendJobStatus("WAITING");
        sendEvent(SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L);

        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendData("stale delta");
        sendJobStatus("WAITING");

        verifyNoInteractions(sseStreamBridge);

        assertThat(registration.completion()).isNotDone();

        sendData("Hello");

        verify(sseStreamBridge).onEvent("Hello");
        verify(sseStreamBridge, never()).onComplete();
    }

    @Test
    void testClosingPendingRegistrationStopsLaterEvents() throws Exception {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        registration.close();

        sendJobStatus("WAITING");
        sendEvent(SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L);
        sendData("Hello");
        sendJobStatus("COMPLETED");

        verifyNoInteractions(sseStreamBridge);
    }

    @Test
    void testRegistrationCompletionCannotBeCompletedByAHolder() {
        Registration registration = sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        CompletionStage<Void> completion = registration.completion();

        CompletableFuture<Void> completionFuture = completion.toCompletableFuture();

        completionFuture.complete(null);

        Registration otherRegistration = sseStreamBridgeRegistry.register(JOB_ID, mock(SseStreamBridge.class));

        assertThat(otherRegistration.completion()).isNotDone();
    }

    @Test
    void testRegistrationClosesItsHandleOnlyOnceAndSwallowsFailures() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);

        doThrow(new IllegalStateException("boom")).when(handle)
            .close();

        Registration registration = new Registration(handle, new CompletableFuture<>());

        registration.close();
        registration.close();

        verify(handle, times(1)).close();
    }

    @Test
    void testClosingActiveRegistrationStopsLaterEvents() throws Exception {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendJobStatus("WAITING");
        sendData("Hello");

        registration.close();

        sendData("after close");

        verify(sseStreamBridge).onEvent("Hello");
        verify(sseStreamBridge, never()).onEvent("after close");
    }

    @Test
    void testRegisterForResumeCompletionCompletesOnLaterCompletedStatus() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendJobStatus("WAITING");
        sendData("Hello");

        assertThat(registration.completion()).isNotDone();

        sendJobStatus("COMPLETED");

        verify(sseStreamBridge).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterForResumeCompletionCompletesOnLaterFailedStatus() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendEvent(SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L);
        sendJobStatus("FAILED");

        verify(sseStreamBridge).onError(any(RuntimeException.class));

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterForResumeFailsOnFailedStatusWithoutTaskStarted() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendJobStatus("FAILED");

        verify(sseStreamBridge).onError(any(RuntimeException.class));
        verify(sseStreamBridge, never()).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testRegisterForResumeCompletesOnCompletedStatusWithoutTaskStarted() {
        Registration registration = sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge);

        sendJobStatus("COMPLETED");

        verify(sseStreamBridge).onComplete();
        verify(sseStreamBridge, never()).onError(any());

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testAResumedCalledWorkflowStreamsTheEventsOfItsCaller() {
        SseStreamBridgeRegistry registry = createRegistryOfACalledWorkflow();

        Registration registration = registry.registerForResume(CALLED_JOB_ID, sseStreamBridge);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "leftover"));
        registry.onSseStreamEvent(
            new SseStreamEvent(CALLED_JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING"));
        registry.onSseStreamEvent(
            new SseStreamEvent(CALLED_JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "COMPLETED"));

        assertThat(registration.completion()).isNotDone();

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "answer"));
        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "COMPLETED"));

        verify(sseStreamBridge, never()).onEvent("leftover");
        verify(sseStreamBridge).onEvent("answer");
        verify(sseStreamBridge).onComplete();

        assertThat(registration.completion()).isDone();
    }

    @Test
    void testAResumedCalledWorkflowStreamsAtOnceWhenItsSuspendWasSeen() {
        SseStreamBridgeRegistry registry = createRegistryOfACalledWorkflow();

        for (long jobId : List.of(JOB_ID, CALLED_JOB_ID)) {
            registry.onSseStreamEvent(new SseStreamEvent(jobId, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING"));
        }

        registry.registerForResume(CALLED_JOB_ID, sseStreamBridge);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "next card"));
        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING"));

        verify(sseStreamBridge).onEvent("next card");
        verify(sseStreamBridge).onSuspend();
    }

    @Test
    void testAResumedJobStreamsItsOwnEventsWhenItsLookupFails() {
        JobService jobService = mock(JobService.class);

        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("DB down"));

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(null, jobService, null, null);

        registry.registerForResume(JOB_ID, sseStreamBridge);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L));
        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "answer"));

        verify(sseStreamBridge).onEvent("answer");
    }

    @Test
    void testAResumedRunEndsWhenItOnlyWaitsForPeople() {
        SseStreamBridgeRegistry registry = createRegistryOfAWaitingRun(createWaitingJob());

        Registration registration = registry.registerForResume(JOB_ID, sseStreamBridge);

        verify(sseStreamBridge, timeout(5000)).onSuspend();

        assertThat(registration.completion()
            .toCompletableFuture()).succeedsWithin(Duration.ofSeconds(5));

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L));
        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "later"));

        verify(sseStreamBridge, never()).onEvent(any());
    }

    @Test
    void testAResumedRunGoesOnWhenItOnlyLooksIdleForAMoment() {
        Job runningJob = new Job(JOB_ID);

        runningJob.setStatus(Job.Status.STARTED);

        SseStreamBridgeRegistry registry = createRegistryOfAWaitingRun(
            createWaitingJob(), runningJob, createWaitingJob(), runningJob);

        registry.registerForResume(JOB_ID, sseStreamBridge);

        verify(sseStreamBridge, after(500).never()).onSuspend();
    }

    @Test
    void testAResumedRunIsNotCheckedAnyMoreWhenNobodyIsAwaited() {
        Job runningJob = new Job(JOB_ID);

        runningJob.setStatus(Job.Status.STARTED);

        JobService jobService = mock(JobService.class);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(runningJob));

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            null, jobService, null, mock(TaskExecutionService.class), Duration.ofMillis(50));

        registry.registerForResume(JOB_ID, sseStreamBridge);

        verify(jobService, after(500).times(2)).fetchJob(JOB_ID);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_TASK_STARTED, 7L));
        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "answer"));

        verify(sseStreamBridge).onEvent("answer");
    }

    @Test
    void testAClosedRegistrationIsNotCheckedAnyMore() {
        SseStreamBridgeRegistry registry = createRegistryOfAWaitingRun(createWaitingJob());

        Registration registration = registry.registerForResume(JOB_ID, sseStreamBridge);

        registration.close();

        verify(sseStreamBridge, after(500).never()).onSuspend();
    }

    @Test
    void testFailedStatusForwardsTheFailedTaskErrorMessage() {
        sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        SseStreamEvent sseStreamEvent = new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "FAILED");

        sseStreamEvent.putMetadata(SseStreamEvent.METADATA_ERROR_MESSAGE, "The stored conversation could not be read");

        sseStreamBridgeRegistry.onSseStreamEvent(sseStreamEvent);

        ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());

        assertThat(throwableArgumentCaptor.getValue()).hasMessage("The stored conversation could not be read");
    }

    @Test
    void testFailedStatusWithoutAnErrorMessageReportsThatTheJobFailed() {
        sseStreamBridgeRegistry.register(JOB_ID, sseStreamBridge);

        sendJobStatus("FAILED");

        ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());

        assertThat(throwableArgumentCaptor.getValue()).hasMessage("Job failed");
    }

    @Test
    void testPendingRegistrationActivatesWhenTheResumedJobHasNotStartedInTime() {
        AtomicLong nanos = new AtomicLong();

        SseStreamBridgeRegistry registry =
            new SseStreamBridgeRegistry(Duration.ofMinutes(2), nanos::get, Runnable::run);

        Registration registration = registry.registerForResume(JOB_ID, sseStreamBridge);

        nanos.addAndGet(Duration.ofMinutes(3)
            .toNanos());

        registry.cleanUp();

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "late delta"));

        verify(sseStreamBridge, timeout(5000)).onEvent("late delta");
        verify(sseStreamBridge, never()).onError(any());

        assertThat(registration.completion()).isNotDone();
    }

    @Test
    void testExpiryDoesNotFailOrReactivateAnActivatedRegistration() {
        AtomicLong nanos = new AtomicLong();

        SseStreamBridgeRegistry registry =
            new SseStreamBridgeRegistry(Duration.ofMinutes(2), nanos::get, Runnable::run);

        registry.registerForResume(JOB_ID, sseStreamBridge);

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_TASK_STARTED, "task-1"));

        nanos.addAndGet(Duration.ofMinutes(3)
            .toNanos());

        registry.cleanUp();

        registry.onSseStreamEvent(new SseStreamEvent(JOB_ID, SseStreamEvent.EVENT_TYPE_DATA, "delta"));

        verify(sseStreamBridge, after(200).never()).onError(any());
        verify(sseStreamBridge, times(1)).onEvent("delta");
    }

    @Test
    void testEventsOfTheSameJobIdInAnotherTenantAreNotDelivered() {
        SseStreamBridge tenantBSseStreamBridge = mock(SseStreamBridge.class);

        Registration tenantARegistration = registerInTenant(TENANT_A, sseStreamBridge);

        registerInTenant(TENANT_B, tenantBSseStreamBridge);

        sseStreamBridgeRegistry.onSseStreamEvent(tenantEvent(TENANT_B, SseStreamEvent.EVENT_TYPE_DATA, "card"));
        sseStreamBridgeRegistry
            .onSseStreamEvent(tenantEvent(TENANT_B, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING"));

        verify(tenantBSseStreamBridge).onEvent("card");
        verify(tenantBSseStreamBridge).onSuspend();
        verifyNoInteractions(sseStreamBridge);

        assertThat(tenantARegistration.completion()).isNotDone();

        sseStreamBridgeRegistry.onSseStreamEvent(tenantEvent(TENANT_A, SseStreamEvent.EVENT_TYPE_DATA, "own"));

        verify(sseStreamBridge).onEvent("own");
    }

    @Test
    void testRegisterForResumeIgnoresAWaitingStatusSeenInAnotherTenant() {
        sseStreamBridgeRegistry
            .onSseStreamEvent(tenantEvent(TENANT_B, SseStreamEvent.EVENT_TYPE_JOB_STATUS, "WAITING"));

        TenantContext.runWithTenantId(
            TENANT_A, () -> sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge));

        sseStreamBridgeRegistry.onSseStreamEvent(tenantEvent(TENANT_B, SseStreamEvent.EVENT_TYPE_DATA, "foreign"));
        sseStreamBridgeRegistry.onSseStreamEvent(tenantEvent(TENANT_A, SseStreamEvent.EVENT_TYPE_DATA, "leftover"));

        verifyNoInteractions(sseStreamBridge);
    }

    @Test
    void testAnUndeliveredAskUserQuestionEventResumesTheJobInTheTenantOfTheEvent() {
        JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
        CompletableFuture<String> resumeTenantId = new CompletableFuture<>();

        when(jobResumeFacade.resumeExpiredJob("resume-id")).thenAnswer(invocation -> {
            resumeTenantId.complete(TenantContext.getCurrentTenantId());

            return JobResumeOutcome.OK;
        });

        SseStreamBridgeRegistry registry = new SseStreamBridgeRegistry(
            Duration.ofMinutes(2), System::nanoTime, Runnable::run, jobResumeFacade, null, null, Duration.ZERO);

        registry.onSseStreamEvent(
            tenantEvent(TENANT_B, SseStreamEvent.EVENT_TYPE_DATA, questionEvent("http://localhost/resume/resume-id")));

        assertThat(resumeTenantId).succeedsWithin(Duration.ofSeconds(5))
            .isEqualTo(TENANT_B);
    }

    private static SseStreamBridgeRegistry createRegistryOfACalledWorkflow() {
        Job calledJob = new Job(CALLED_JOB_ID);

        calledJob.setMetadata(Map.of(MetadataConstants.STREAM_JOB_ID, JOB_ID));

        JobService jobService = mock(JobService.class);

        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.of(calledJob));

        return new SseStreamBridgeRegistry(null, jobService, null, null);
    }

    private static SseStreamBridgeRegistry createRegistryOfAWaitingRun(Job... checkedJobs) {
        JobService jobService = mock(JobService.class);
        TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);

        OngoingStubbing<Optional<Job>> ongoingStubbing = when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        for (Job checkedJob : checkedJobs) {
            ongoingStubbing = ongoingStubbing.thenReturn(Optional.of(checkedJob));
        }

        TaskExecution taskExecution = new TaskExecution();

        taskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, "resume-id");
        taskExecution.setStatus(TaskExecution.Status.COMPLETED);

        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(List.of(taskExecution));

        return new SseStreamBridgeRegistry(null, jobService, null, taskExecutionService, Duration.ofMillis(50));
    }

    private static Job createWaitingJob() {
        Job job = new Job(JOB_ID);

        job.setMetadata(
            Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, "resume-id"));
        job.setStatus(Job.Status.WAITING);

        return job;
    }

    private void sendData(Object payload) {
        sendEvent(SseStreamEvent.EVENT_TYPE_DATA, payload);
    }

    private void sendEvent(String eventType, @Nullable Object payload) {
        sseStreamBridgeRegistry.onSseStreamEvent(new SseStreamEvent(JOB_ID, eventType, payload));
    }

    private void sendJobStatus(String status) {
        sendEvent(SseStreamEvent.EVENT_TYPE_JOB_STATUS, status);
    }

    private Registration registerInTenant(String tenantId, SseStreamBridge tenantSseStreamBridge) {
        AtomicReference<Registration> registration = new AtomicReference<>();

        TenantContext.runWithTenantId(
            tenantId, () -> registration.set(sseStreamBridgeRegistry.register(JOB_ID, tenantSseStreamBridge)));

        return registration.get();
    }

    private static SseStreamEvent tenantEvent(String tenantId, String eventType, Object payload) {
        SseStreamEvent sseStreamEvent = new SseStreamEvent(JOB_ID, eventType, payload);

        sseStreamEvent.putMetadata(TenantContext.CURRENT_TENANT_ID, tenantId);

        return sseStreamEvent;
    }

    private static Map<String, Object> questionEvent(@Nullable String resumeUrl) {
        Map<String, Object> questionEvent = new HashMap<>();

        questionEvent.put(AiAgentSseEventType.EVENT_TYPE, AiAgentSseEventType.ASK_USER_QUESTION);
        questionEvent.put("questions", List.of());

        if (resumeUrl != null) {
            questionEvent.put("resumeUrl", resumeUrl);
        }

        return questionEvent;
    }
}
