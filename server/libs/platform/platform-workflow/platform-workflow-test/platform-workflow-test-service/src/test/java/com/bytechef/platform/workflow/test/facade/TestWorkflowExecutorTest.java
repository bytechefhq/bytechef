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

package com.bytechef.platform.workflow.test.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.AwaitedJob;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.facade.PausedTestRuns.PausedTestRun;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.platform.workflow.test.service.TestJobRegistry;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class TestWorkflowExecutorTest {

    private static final long CLEAN_UP_TIMEOUT_MILLIS = 10_000;
    private static final long ENVIRONMENT_ID = 10L;
    private static final long JOB_ID = 7L;
    private static final JobResumeId JOB_RESUME_ID = JobResumeId.of(JOB_ID);
    private static final long TASK_EXECUTION_ID = 11L;
    private static final Duration TIME_LIMIT = Duration.ofSeconds(300);
    private static final String TRANSIENT_WORKFLOW_DEFINITION =
        "{\"tasks\": [{\"name\": \"agent\", \"type\": \"aiAgent/v1/chat\", \"parameters\": {}}]}";
    private static final FileEntry WEBHOOK_RESPONSE_FILE_ENTRY = new FileEntry(
        "response.json", "json", "application/json", "base64://e30=");
    private static final String WORKFLOW_ID = "workflow1";

    @Mock
    private ComponentDefinitionService componentDefinitionService;

    @Mock
    private ContextService contextService;

    @Mock
    private Evaluator evaluator;

    @Mock
    private JobService jobService;

    @Mock
    private JobSyncExecutor jobSyncExecutor;

    @Mock
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Mock
    private TaskExecutionService taskExecutionService;

    @Mock
    private TaskFileStorage taskFileStorage;

    @Mock
    private TestJobRegistry testJobRegistry;

    @Mock
    private WorkflowNodeOutputFacade workflowNodeOutputFacade;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    private final TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
    private final TransientTestWorkflows transientTestWorkflows = new TransientTestWorkflows();

    private TestWorkflowExecutor testWorkflowExecutor;

    @BeforeEach
    void beforeEach() {
        testWorkflowExecutor = createTestWorkflowExecutor(new SimpleAsyncTaskExecutor("test-run-"));
    }

    @Test
    void testResumeSendsTheStartEventBeforeTheJobIsResumed() {
        putPausedTestRun();

        List<Object> payloads = new ArrayList<>();
        List<Object> payloadsBeforeResume = new ArrayList<>();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenAnswer(invocation -> {
            payloadsBeforeResume.addAll(payloads);

            return false;
        });

        resume(key -> payloads::add);

        assertThat(payloadsBeforeResume).containsExactly(
            Map.of("event", "start", "payload", Map.of("jobId", String.valueOf(JOB_ID), "resumed", true)));
    }

    @Test
    void testFailedResumePutsTheRunBack() {
        PausedTestRun pausedTestRun = putPausedTestRun();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenThrow(new IllegalStateException("Resume failed"));

        assertThatThrownBy(() -> resume(key -> payload -> {}))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Resume failed");

        assertThat(getPausedTestRuns().peek(JOB_ID)).contains(pausedTestRun);
        verify(jobSyncExecutor, never()).deleteJob(anyLong());

        assertNoTestRunIsActive();
    }

    @Test
    void testResumeWhoseStreamCannotBeOpenedPutsTheRunBack() {
        PausedTestRun pausedTestRun = putPausedTestRun();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));

        assertThatThrownBy(() -> resume(key -> {
            throw new IllegalStateException("No stream");
        }))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("No stream");

        assertThat(getPausedTestRuns().peek(JOB_ID)).contains(pausedTestRun);
        verify(jobSyncExecutor, never()).resumeJob(anyLong(), any());

        assertNoTestRunIsActive();
    }

    @Test
    void testUnclaimedResumeDeletesAStillSuspendedJob() {
        putPausedTestRun();

        taskStateFacade.save(JOB_RESUME_ID, "state");

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenReturn(false);

        assertThat(resume(key -> payload -> {})).isEqualTo(TestRunResumeOutcome.GONE);

        assertThat(taskStateFacade.fetchValue(JOB_RESUME_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);

        assertNoTestRunIsActive();
    }

    @Test
    void testUnclaimedResumeDeletesAFailedJob() {
        putPausedTestRun();

        taskStateFacade.save(JOB_RESUME_ID, "state");

        Job failedJob = createSuspendedJob();

        failedJob.setStatus(Job.Status.FAILED);

        when(jobService.fetchJob(JOB_ID)).thenReturn(
            Optional.of(createSuspendedJob()), Optional.of(createSuspendedJob()), Optional.of(failedJob));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenReturn(false);

        assertThat(resume(key -> payload -> {})).isEqualTo(TestRunResumeOutcome.GONE);

        assertThat(taskStateFacade.fetchValue(JOB_RESUME_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testFailureWhileBuildingThePauseDeletesTheRun() {
        putPausedTestRun();

        taskStateFacade.save(JOB_RESUME_ID, "state");

        Job pausedJob = createSuspendedJob();

        pausedJob.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, JOB_RESUME_ID.toString(), MetadataConstants.PAUSABLE_TEST_RUN, true,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(pausedJob));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenReturn(true);
        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(pausedJob, false, TIME_LIMIT));
        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID))
            .thenReturn(TaskExecution.builder()
                .build())
            .thenThrow(new IllegalStateException("The suspended task execution was removed"));

        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference = new AtomicReference<>();

        testWorkflowExecutor.resumeAsync(
            JOB_ID, Map.of("approved", true), key -> payload -> {}, (key, future) -> futureReference.set(future),
            key -> {});

        assertThat(futureReference.get())
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableThat()
            .havingRootCause()
            .withMessage("The suspended task execution was removed");

        assertThat(getPausedTestRuns().peek(JOB_ID)).isEmpty();
        assertThat(taskStateFacade.fetchValue(JOB_RESUME_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testUnclaimedResumeKeepsAJobAnotherPathStarted() {
        putPausedTestRun();

        Job startedJob = createSuspendedJob();

        startedJob.setStatus(Job.Status.STARTED);

        when(jobService.fetchJob(JOB_ID)).thenReturn(
            Optional.of(createSuspendedJob()), Optional.of(createSuspendedJob()), Optional.of(startedJob));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenReturn(false);

        assertThat(resume(key -> payload -> {})).isEqualTo(TestRunResumeOutcome.GONE);

        verify(jobSyncExecutor, never()).deleteJob(anyLong());
    }

    @Test
    void testStopBeforeTheJobIsResumedDeletesTheRun() {
        putPausedTestRun();

        taskStateFacade.save(JOB_RESUME_ID, "state");

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));

        assertThat(resume(key -> payload -> testWorkflowExecutor.stop(JOB_ID))).isEqualTo(TestRunResumeOutcome.GONE);

        assertThat(getPausedTestRuns().peek(JOB_ID)).isEmpty();
        assertThat(taskStateFacade.fetchValue(JOB_RESUME_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
        verify(jobSyncExecutor, never()).resumeJob(anyLong(), any());
    }

    @Test
    void testStopThatFailsStillDeletesTheRun() {
        putPausedTestRun();

        taskStateFacade.save(JOB_RESUME_ID, "state");

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));

        doThrow(new IllegalArgumentException("Job can not be stopped")).when(jobSyncExecutor)
            .stopJobNow(anyLong());

        assertThat(resume(key -> payload -> testWorkflowExecutor.stop(JOB_ID))).isEqualTo(TestRunResumeOutcome.GONE);

        assertThat(getPausedTestRuns().peek(JOB_ID)).isEmpty();
        assertThat(taskStateFacade.fetchValue(JOB_RESUME_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
        verify(jobSyncExecutor, never()).resumeJob(anyLong(), any());
    }

    @Test
    void testStopWhileTheJobIsBeingResumedStopsTheResumedRun() {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        putPausedTestRun(transientWorkflowId);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));

        AtomicBoolean resumed = new AtomicBoolean();
        CountDownLatch stoppedLatch = new CountDownLatch(1);

        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenAnswer(invocation -> {
            testWorkflowExecutor.stop(JOB_ID);

            resumed.set(true);

            return true;
        });
        doAnswer(invocation -> {
            if (resumed.get()) {
                stoppedLatch.countDown();
            }

            return null;
        }).when(jobSyncExecutor)
            .stopJob(JOB_ID);

        Job stoppedJob = createCompletedJob();

        stoppedJob.setStatus(Job.Status.STOPPED);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            assertThat(stoppedLatch.await(CLEAN_UP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isTrue();

            return new AwaitedJob(stoppedJob, false, TIME_LIMIT);
        });

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd();

        assertThat(future).isCancelled();

        assertRunIsCleanedUp(transientWorkflowId);
    }

    @Test
    void testStopWhileTheResumeFailsDeletesTheRun() {
        putPausedTestRun();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenAnswer(invocation -> {
            testWorkflowExecutor.stop(JOB_ID);

            throw new IllegalStateException("Resume failed");
        });

        assertThatThrownBy(() -> resume(key -> payload -> {}))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Resume failed");

        assertThat(getPausedTestRuns().peek(JOB_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testStopOfAResumedRunBeforeItsResumeIdIsConsumedEndsTheRun() {
        String transientWorkflowId = putPausedTransientTestRun();

        CountDownLatch awaitedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            awaitedLatch.countDown();

            awaitLatch(releaseLatch);

            return new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT);
        });

        List<Object> payloads = new CopyOnWriteArrayList<>();

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd(payloads);

        awaitLatch(awaitedLatch);

        testWorkflowExecutor.stop(JOB_ID);

        verify(jobSyncExecutor).stopJob(JOB_ID);

        releaseLatch.countDown();

        assertThat(future).succeedsWithin(Duration.ofSeconds(10));

        assertStoppedRunIsDeleted(payloads, transientWorkflowId);
    }

    @Test
    void testStopOfARunThatWasJustStoredAsPausedSendsNoPause() {
        String transientWorkflowId = putPausedTransientTestRun();

        CountDownLatch resumedLatch = new CountDownLatch(1);
        PausedTestRuns pausedTestRuns = spyPausedTestRuns();

        doAnswer(invocation -> {
            invocation.callRealMethod();

            awaitLatch(resumedLatch);

            testWorkflowExecutor.stop(JOB_ID);

            return null;
        }).when(pausedTestRuns)
            .put(any());

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT));

        List<Object> payloads = new CopyOnWriteArrayList<>();

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd(payloads);

        resumedLatch.countDown();

        assertThat(future).succeedsWithin(Duration.ofSeconds(10));

        assertStoppedRunIsDeleted(payloads, transientWorkflowId);
    }

    @Test
    void testResumeWhileACancelledRunIsBeingStoppedIsGone() {
        String transientWorkflowId = putPausedTransientTestRun();

        CountDownLatch storedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);
        PausedTestRuns pausedTestRuns = spyPausedTestRuns();
        AtomicReference<TestRunResumeOutcome> outcomeReference = new AtomicReference<>();

        doAnswer(invocation -> {
            invocation.callRealMethod();

            storedLatch.countDown();

            awaitLatch(releaseLatch);

            return null;
        }).when(pausedTestRuns)
            .put(any());
        doAnswer(invocation -> {
            outcomeReference.set(resume(key -> payload -> {}));

            return invocation.callRealMethod();
        }).doCallRealMethod()
            .when(pausedTestRuns)
            .discard(JOB_ID);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT));

        List<Object> payloads = new CopyOnWriteArrayList<>();

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd(payloads);

        awaitLatch(storedLatch);

        future.cancel(true);

        releaseLatch.countDown();

        assertThat(outcomeReference.get()).isEqualTo(TestRunResumeOutcome.GONE);

        assertStoppedRunIsDeleted(payloads, transientWorkflowId);
    }

    @Test
    void testResumeOfAPauseStoredByACancelledRunIsGone() {
        String transientWorkflowId = putPausedTransientTestRun();

        CountDownLatch releaseLatch = new CountDownLatch(1);
        PausedTestRuns pausedTestRuns = spyPausedTestRuns();
        CompletableFuture<TestRunResumeOutcome> outcomeFuture = new CompletableFuture<>();

        doAnswer(invocation -> {
            invocation.callRealMethod();

            outcomeFuture.complete(resume(key -> payload -> {}));

            return null;
        }).when(pausedTestRuns)
            .put(any());

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            awaitLatch(releaseLatch);

            return new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT);
        });

        List<Object> payloads = new CopyOnWriteArrayList<>();

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd(payloads);

        future.cancel(true);

        releaseLatch.countDown();

        assertThat(outcomeFuture).succeedsWithin(Duration.ofSeconds(10))
            .isEqualTo(TestRunResumeOutcome.GONE);

        assertStoppedRunIsDeleted(payloads, transientWorkflowId);
    }

    @Test
    void testStopOfARunResumedFromItsSuspendedEventEndsTheRun() {
        String transientWorkflowId = putPausedTransientTestRun();

        CountDownLatch awaitedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT))
            .thenAnswer(invocation -> {
                awaitedLatch.countDown();

                awaitLatch(releaseLatch);

                return new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT);
            });

        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> resumedFutureReference = new AtomicReference<>();
        List<Object> resumedPayloads = new CopyOnWriteArrayList<>();
        CountDownLatch firstStreamEndedLatch = new CountDownLatch(1);

        testWorkflowExecutor.resumeAsync(
            JOB_ID, Map.of("approved", true),
            key -> payload -> {
                if (Objects.equals(((Map<?, ?>) payload).get("event"), "suspended")) {
                    resumedFutureReference.set(resumeToTheEnd(resumedPayloads));
                }
            },
            (key, future) -> {}, key -> firstStreamEndedLatch.countDown());

        awaitLatch(firstStreamEndedLatch);
        awaitLatch(awaitedLatch);

        testWorkflowExecutor.stop(JOB_ID);

        releaseLatch.countDown();

        assertThat(resumedFutureReference.get()).succeedsWithin(Duration.ofSeconds(10));

        assertStoppedRunIsDeleted(resumedPayloads, transientWorkflowId);
    }

    @Test
    void testStopThatMissesAResumeWhichFailsDeletesTheRun() {
        putPausedTestRun();

        CountDownLatch resumingLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenAnswer(invocation -> {
            resumingLatch.countDown();

            awaitLatch(releaseLatch);

            throw new IllegalStateException("Resume failed");
        });

        PausedTestRuns pausedTestRuns = spyPausedTestRuns();

        doAnswer(invocation -> {
            CompletableFuture<TestRunResumeOutcome> resumeFuture = CompletableFuture.supplyAsync(
                () -> resume(key -> payload -> {}), new SimpleAsyncTaskExecutor("resume-"));

            awaitLatch(resumingLatch);

            Object discarded = invocation.callRealMethod();

            releaseLatch.countDown();

            assertThat(resumeFuture)
                .failsWithin(Duration.ofSeconds(10))
                .withThrowableThat()
                .havingRootCause()
                .withMessage("Resume failed");

            return discarded;
        }).doCallRealMethod()
            .when(pausedTestRuns)
            .discard(JOB_ID);

        testWorkflowExecutor.stop(JOB_ID);

        assertThat(pausedTestRuns.peek(JOB_ID)).isEmpty();
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testStopOfARunThatIsNotPausedStopsTheJob() {
        testWorkflowExecutor.stop(JOB_ID);

        verify(jobSyncExecutor).stopJob(JOB_ID);
    }

    @Test
    void testExecuteSyncTimeLimitedStopsOnTimeout() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(
                WORKFLOW_ID,
                """
                    {"tasks": [{"name": "echo", "type": "testComponent/v1/echo", "parameters": {}}]}
                    """,
                Workflow.Format.JSON));

        Job stoppedJob = new Job();

        stoppedJob.setId(JOB_ID);
        stoppedJob.setStatus(Job.Status.STOPPED);
        stoppedJob.setWorkflowId(WORKFLOW_ID);

        TaskExecution completedTaskExecution = TaskExecution.builder()
            .id(1L)
            .jobId(JOB_ID)
            .status(TaskExecution.Status.COMPLETED)
            .workflowTask(new WorkflowTask(Map.of("name", "echo", "type", "testComponent/v1/echo")))
            .build();

        when(jobSyncExecutor.startJob(any())).thenReturn(JOB_ID);
        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(stoppedJob, true, TIME_LIMIT));
        when(jobService.getJob(JOB_ID)).thenReturn(stoppedJob);
        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(List.of(completedTaskExecution));
        when(componentDefinitionService.hasComponentDefinition(anyString(), any())).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition(anyString(), any()))
            .thenReturn(mock(ComponentDefinition.class));

        WorkflowTestRunDTO workflowTestRunDTO = testWorkflowExecutor.executeSync(
            WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(workflowTestRunDTO.jobId()).isEqualTo(JOB_ID);
        assertThat(workflowTestRunDTO.timedOut()).isTrue();
        assertThat(workflowTestRunDTO.timeLimitSeconds()).isEqualTo(300);
        assertThat(workflowTestRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.NONE);

        WorkflowTestExecutionDTO workflowTestExecutionDTO = workflowTestRunDTO.workflowTestExecution();

        JobDTO jobDTO = workflowTestExecutionDTO.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
        assertThat(jobDTO.outputs()).isEmpty();
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> assertThat(taskExecutionDTO.status())
                .isEqualTo(TaskExecution.Status.COMPLETED));

        verify(jobSyncExecutor, never()).awaitJob(anyLong(), anyBoolean(), any());
        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testExecuteSyncTimeLimitedRefusesPausingStepWithoutStartingJob() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(
                WORKFLOW_ID,
                """
                    {"tasks": [{"name": "approve", "type": "approval/v1/requestApproval", "parameters": {}}]}
                    """,
                Workflow.Format.JSON));

        assertThatThrownBy(() -> testWorkflowExecutor.executeSync(WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, true))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'approve' (approval/v1/requestApproval)");

        verifyNoInteractions(jobSyncExecutor);
    }

    @Test
    void testTransientRunReadsConfigurationOfTheRealWorkflow() {
        String transientWorkflowId = "aiAgentTest:00000000-0000-0000-0000-000000000000";

        when(workflowTestConfigurationService.fetchWorkflowTestConfiguration(WORKFLOW_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(
                new WorkflowTestConfiguration(
                    ENVIRONMENT_ID, Map.of("name", "Ada"), WORKFLOW_ID,
                    List.of(new WorkflowTestConfigurationConnection(42L, "connKey", "agent")))));
        when(workflowService.getWorkflow(transientWorkflowId)).thenReturn(
            new Workflow(
                transientWorkflowId,
                """
                    {"tasks": [{"name": "agent", "type": "aiAgent/v1/chat", "parameters": {}}]}
                    """,
                Workflow.Format.JSON));

        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        when(jobSyncExecutor.startJobWithJobCreatedCallback(jobParametersArgumentCaptor.capture(), any()))
            .thenThrow(new IllegalStateException("Start failed"));

        assertThatThrownBy(() -> testWorkflowExecutor.executeTransientAsync(
            transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {},
            key -> payload -> {}, (key, future) -> {}, key -> {}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Start failed");

        JobParametersDTO jobParametersDTO = jobParametersArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo(transientWorkflowId);
        assertThat(jobParametersDTO.getInputs()).isEqualTo(Map.of("name", "Ada"));

        Map<String, Object> metadata = new HashMap<>(jobParametersDTO.getMetadata());

        assertThat(metadata)
            .containsEntry(MetadataConstants.CONNECTION_IDS, Map.of("agent", Map.of("connKey", 42L)))
            .containsEntry(MetadataConstants.PAUSABLE_TEST_RUN, true)
            .containsEntry(MetadataConstants.TEST_RUN_WORKFLOW_ID, WORKFLOW_ID)
            .containsEntry(MetadataConstants.TEST_RUN_ENVIRONMENT_ID, ENVIRONMENT_ID);
    }

    @Test
    void testRegistrationIsRemovedWhenTheRunCannotBeAwaited() {
        String transientWorkflowId = putPausedTransientTestRun();

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenThrow(new IllegalStateException("The job could not be read"));

        assertThat(resumeToTheEnd())
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableThat()
            .havingRootCause()
            .withMessage("The job could not be read");

        verify(jobSyncExecutor).deleteJob(JOB_ID);

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedWhenTheFinishedJobCannotBeDeleted() {
        String transientWorkflowId = putPausedTransientTestRun();

        Job completedJob = createSuspendedJob();

        completedJob.setMetadata(Map.of());
        completedJob.setStatus(Job.Status.COMPLETED);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(completedJob, false, TIME_LIMIT));
        doThrow(new IllegalStateException("The job could not be deleted"))
            .when(jobSyncExecutor)
            .deleteJob(JOB_ID);

        assertThat(resumeToTheEnd())
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableThat()
            .havingRootCause()
            .withMessage("The job could not be deleted");

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();
    }

    @Test
    void testRegistrationIsRemovedWhenThePausedJobCannotBeDeleted() {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        putPausedTestRun(transientWorkflowId);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        doThrow(new IllegalStateException("The job could not be deleted"))
            .when(jobSyncExecutor)
            .deleteJob(JOB_ID);

        testWorkflowExecutor.stop(JOB_ID);

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();
    }

    @Test
    void testRunSendsTheStartEventBeforeTheEventsOfTheJob() {
        List<Object> payloads = new CopyOnWriteArrayList<>();

        mockStartedRun(WORKFLOW_ID, () -> payloads.add(Map.of("event", "job_status")));

        testWorkflowExecutor.executeAsync(
            WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> payloads::add, (key, future) -> {},
            key -> {});

        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(
                () -> assertThat(getEventNames(payloads)).containsExactly("start", "job_status", "result"));

        assertThat(payloads.getFirst())
            .isEqualTo(Map.of("event", "start", "payload", Map.of("jobId", String.valueOf(JOB_ID))));
    }

    @Test
    void testStopRightAfterTheStartEventSendsNoPause() {
        String transientWorkflowId = mockCreatedTransientRun();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(createPausablePausedJob(), false, TIME_LIMIT));

        List<Object> payloads = new CopyOnWriteArrayList<>();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);

        SseStreamBridge stoppingSseStreamBridge = payload -> {
            payloads.add(payload);

            if (payload instanceof Map<?, ?> event && "start".equals(event.get("event"))) {
                testWorkflowExecutor.stop(JOB_ID);
            }
        };

        testWorkflowExecutor.executeTransientAsync(
            transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> stoppingSseStreamBridge,
            (key, future) -> {}, key -> whenCompleteLatch.countDown());

        awaitLatch(whenCompleteLatch);

        assertStoppedRunIsDeleted(payloads, transientWorkflowId);
    }

    @ParameterizedTest
    @MethodSource("getCleanUpFailures")
    void testRunThatFailsToStartIsNotActive(Throwable startFailure) {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        mockWorkflow(transientWorkflowId);

        when(jobSyncExecutor.startJobWithJobCreatedCallback(any(), any())).thenAnswer(invocation -> {
            LongConsumer jobCreatedCallback = invocation.getArgument(1);

            jobCreatedCallback.accept(JOB_ID);

            throw startFailure;
        });

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {}, key -> {}))
                    .isSameAs(startFailure);

        verify(jobSyncExecutor).deleteJob(JOB_ID);

        assertNoTestRunIsActive();
    }

    @Test
    void testRunCancelledBeforeItIsAwaitedIsStillCleanedUp() {
        String transientWorkflowId = mockStartedTransientRun();
        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference = new AtomicReference<>();
        List<Object> payloads = new CopyOnWriteArrayList<>();

        List<Runnable> queuedRuns = new ArrayList<>();

        testWorkflowExecutor = createTestWorkflowExecutor(queuedRuns::add);

        testWorkflowExecutor.executeTransientAsync(
            transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payloads::add,
            (key, future) -> futureReference.set(future), key -> {});

        CompletableFuture<WorkflowTestExecutionDTO> future = futureReference.get();

        future.cancel(true);

        verify(jobSyncExecutor).stopJob(JOB_ID);

        assertThat(queuedRuns).hasSize(1);

        Runnable queuedRun = queuedRuns.getFirst();

        queuedRun.run();

        assertRunIsCleanedUp(transientWorkflowId);

        assertThat(getEventNames(payloads)).containsExactly("start", "error");
    }

    @Test
    void testRejectedRunIsStoppedAndCleanedUp() {
        String transientWorkflowId = mockStartedTransientRun();

        testWorkflowExecutor = createTestWorkflowExecutor(createRejectingExecutor());

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {}, key -> {}))
                    .isInstanceOf(RejectedExecutionException.class)
                    .hasMessage("The executor is closed");

        InOrder inOrder = inOrder(jobSyncExecutor);

        inOrder.verify(jobSyncExecutor)
            .stopJob(JOB_ID);
        inOrder.verify(jobSyncExecutor)
            .deleteJob(JOB_ID);

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();

        assertNoTestRunIsActive();
    }

    @ParameterizedTest
    @MethodSource("getCleanUpFailures")
    void testRejectedRunIsCleanedUpWhenTheStopFails(Throwable stopFailure) {
        String transientWorkflowId = mockCreatedTransientRun();

        doThrow(stopFailure).when(jobSyncExecutor)
            .stopJob(JOB_ID);

        testWorkflowExecutor = createTestWorkflowExecutor(createRejectingExecutor());

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {}, key -> {}))
                    .isInstanceOf(RejectedExecutionException.class)
                    .hasMessage("The executor is closed")
                    .hasSuppressedException(stopFailure);

        verify(jobSyncExecutor).deleteJob(JOB_ID);
        verify(jobSyncExecutor, never()).awaitJobStoppingOnTimeout(anyLong(), any(), any());

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("getCleanUpFailures")
    void testRejectedRunStaysTheErrorWhenTheStopAndTheDeletionFail(Throwable deleteFailure) {
        String transientWorkflowId = mockCreatedTransientRun();
        IllegalStateException stopFailure = new IllegalStateException("The job could not be stopped");

        doThrow(stopFailure).when(jobSyncExecutor)
            .stopJob(JOB_ID);
        doThrow(deleteFailure).when(jobSyncExecutor)
            .deleteJob(JOB_ID);

        testWorkflowExecutor = createTestWorkflowExecutor(createRejectingExecutor());

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {}, key -> {}))
                    .isInstanceOf(RejectedExecutionException.class)
                    .hasMessage("The executor is closed")
                    .hasSuppressedException(stopFailure)
                    .hasSuppressedException(deleteFailure);

        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();
    }

    @Test
    void testRejectedResumeIsStoppedAndCleanedUp() {
        testWorkflowExecutor = createTestWorkflowExecutor(createRejectingExecutor());

        String transientWorkflowId = putPausedTransientTestRun();

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(createCompletedJob(), false, TIME_LIMIT));

        assertThatThrownBy(() -> resume(key -> payload -> {}))
            .isInstanceOf(RejectedExecutionException.class)
            .hasMessage("The executor is closed");

        verify(jobSyncExecutor).stopJob(JOB_ID);
        verify(jobSyncExecutor).deleteJob(JOB_ID);

        assertThat(getPausedTestRuns().peek(JOB_ID)).isEmpty();
        assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty();

        assertNoTestRunIsActive();
    }

    @Test
    void testTransientRunIsRegisteredUnderItsSavedWorkflow() {
        String transientWorkflowId = mockStartedTransientRun();

        testWorkflowExecutor.executeTransientAsync(
            transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
            (key, future) -> {}, key -> {});

        verify(testJobRegistry).register(JOB_ID, WORKFLOW_ID, ENVIRONMENT_ID);

        assertRunIsCleanedUp(transientWorkflowId);
    }

    @Test
    void testRunIsRegisteredBeforeItsStartEventIsSent() {
        String transientWorkflowId = mockStartedTransientRun();
        List<String> steps = new CopyOnWriteArrayList<>();

        doAnswer(invocation -> steps.add("registered"))
            .when(testJobRegistry)
            .register(JOB_ID, WORKFLOW_ID, ENVIRONMENT_ID);

        testWorkflowExecutor.executeTransientAsync(
            transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {},
            key -> payload -> steps.add(String.valueOf(((Map<?, ?>) payload).get("event"))), (key, future) -> {},
            key -> {});

        assertThat(steps).startsWith("registered", "start");

        assertRunIsCleanedUp(transientWorkflowId);
    }

    @Test
    void testRunWhoseFutureCallbackThrowsIsStoppedAndCleanedUp() {
        String transientWorkflowId = mockStartedTransientRun();

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeTransientAsync(
                transientWorkflowId, Map.of(), WORKFLOW_ID, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {
                    throw new IllegalStateException("No registration");
                }, key -> {}))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No registration");

        verify(jobSyncExecutor).stopJob(JOB_ID);

        assertRunIsCleanedUp(transientWorkflowId);
    }

    @Test
    void testSavedWorkflowRunWhoseFutureCallbackThrowsIsStoppedAndCleanedUp() {
        mockStartedRun(WORKFLOW_ID);

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeAsync(
                WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> payload -> {},
                (key, future) -> {
                    throw new IllegalStateException("No registration");
                }, key -> {}))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No registration");

        verify(jobSyncExecutor).stopJob(JOB_ID);
        verify(jobSyncExecutor, timeout(CLEAN_UP_TIMEOUT_MILLIS)).deleteJob(JOB_ID);

        assertNoTestRunIsActive();
    }

    @Test
    void testRunWhoseStreamCannotBeOpenedDeletesTheCreatedJob() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(WORKFLOW_ID, TRANSIENT_WORKFLOW_DEFINITION, Workflow.Format.JSON));
        mockJobCreated();

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeAsync(
                WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> {
                    throw new IllegalStateException("No stream");
                }, (key, future) -> {}, key -> {}))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("No stream");

        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testFailedDeleteOfARunThatCannotBeAwaitedIsSuppressed() {
        putPausedTransientTestRun();

        IllegalStateException deleteException = new IllegalStateException("The job could not be deleted");

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenThrow(new IllegalStateException("The job could not be read"));
        doThrow(deleteException)
            .when(jobSyncExecutor)
            .deleteJob(JOB_ID);

        assertThat(resumeToTheEnd())
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableThat()
            .havingRootCause()
            .withMessage("The job could not be read")
            .satisfies(throwable -> assertThat(throwable.getSuppressed()).containsExactly(deleteException));
    }

    @Test
    void testRunWhoseWebhookResponseCannotBeStoredIsDeleted() {
        putPausedTransientTestRun();
        mockWebhookResponse();

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            completeTaskWithWebhookResponse(invocation.getArgument(1));

            return new AwaitedJob(createCompletedJob(), false, TIME_LIMIT);
        });

        assertThat(resumeToTheEnd())
            .failsWithin(Duration.ofSeconds(10))
            .withThrowableThat()
            .havingRootCause()
            .withMessage("The webhook response could not be stored");

        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testSynchronousRunThatCannotBeAwaitedIsDeleted() {
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(
            new Workflow(WORKFLOW_ID, TRANSIENT_WORKFLOW_DEFINITION, Workflow.Format.JSON));
        when(jobSyncExecutor.startJob(any())).thenReturn(JOB_ID);
        when(jobSyncExecutor.awaitJob(eq(JOB_ID), eq(false), any()))
            .thenThrow(new IllegalStateException("The job could not be read"));

        assertThatThrownBy(() -> testWorkflowExecutor.executeSync(WORKFLOW_ID, Map.of(), null, ENVIRONMENT_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("The job could not be read");

        verify(jobSyncExecutor).deleteJob(JOB_ID);
    }

    @Test
    void testTimedOutRunReportsTheTimeLimit(CapturedOutput capturedOutput) {
        putPausedTransientTestRun();

        Job stoppedJob = createCompletedJob();

        stoppedJob.setStatus(Job.Status.STOPPED);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(stoppedJob, true, TIME_LIMIT));

        assertThat(resumeToTheEnd())
            .succeedsWithin(Duration.ofSeconds(10))
            .satisfies(workflowTestExecutionDTO -> {
                JobDTO jobDTO = workflowTestExecutionDTO.job();

                assertThat(jobDTO.status()).isEqualTo(Job.Status.FAILED);

                ExecutionError executionError = jobDTO.error();

                assertThat(executionError.getMessage()).isEqualTo("The test run was stopped after 5 minutes.");
            });

        verify(jobSyncExecutor).deleteJob(JOB_ID);

        assertThat(capturedOutput.getAll()).containsOnlyOnce("WARN")
            .contains("job " + JOB_ID);
    }

    @Test
    void testRunPausedAtTheTimeLimitStaysPaused() {
        putPausedTransientTestRun();

        Job pausedJob = createSuspendedJob();

        pausedJob.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, JOB_RESUME_ID.toString(), MetadataConstants.PAUSABLE_TEST_RUN, true));

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(pausedJob, true, TIME_LIMIT));

        List<Object> payloads = new CopyOnWriteArrayList<>();

        assertThat(resumeToTheEnd(payloads)).succeedsWithin(Duration.ofSeconds(10));

        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(() -> assertThat(getEventNames(payloads)).containsExactly("start", "suspended"));

        assertThat(getPausedTestRuns().peek(JOB_ID)).isPresent();
        verify(jobSyncExecutor, never()).deleteJob(anyLong());

        assertNoTestRunIsActive();
    }

    @Test
    void testFailedRunSendsTheRootCauseMessageAndIsLogged(CapturedOutput capturedOutput) {
        putPausedTransientTestRun();

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenThrow(new IllegalStateException("Wrapper", new IllegalArgumentException("The real reason")));

        List<Object> payloads = new CopyOnWriteArrayList<>();

        assertThat(resumeToTheEnd(payloads)).failsWithin(Duration.ofSeconds(10));

        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(
                () -> assertThat(payloads).contains(Map.of("event", "error", "payload", "The real reason")));
        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(
                () -> assertThat(capturedOutput.getAll()).contains("WARN")
                    .contains("job " + JOB_ID)
                    .contains("Caused by: java.lang.IllegalArgumentException: The real reason"));

        assertNoTestRunIsActive();
    }

    @Test
    void testFailedRunIsLoggedBeforeItIsReportedAsFinished() {
        putPausedTransientTestRun();

        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            assertThat(releaseLatch.await(CLEAN_UP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isTrue();

            throw new IllegalStateException("The job could not be read");
        });

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd();

        List<Boolean> finishedWhenLogged = new CopyOnWriteArrayList<>();

        AppenderBase<ILoggingEvent> appender = new AppenderBase<>() {

            @Override
            protected void append(ILoggingEvent loggingEvent) {
                finishedWhenLogged.add(future.isDone());
            }
        };

        Logger logger = (Logger) LoggerFactory.getLogger(TestWorkflowExecutorImpl.class);

        appender.start();
        logger.addAppender(appender);

        try {
            releaseLatch.countDown();

            assertThat(future).failsWithin(Duration.ofSeconds(10));

            await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(finishedWhenLogged).containsExactly(false));
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void testFailureOfACancelledRunIsLogged(CapturedOutput capturedOutput) {
        putPausedTransientTestRun();

        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            assertThat(releaseLatch.await(CLEAN_UP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isTrue();

            throw new IllegalStateException("The job could not be read");
        });

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd();

        future.cancel(true);

        releaseLatch.countDown();

        await().atMost(Duration.ofSeconds(10))
            .untilAsserted(
                () -> assertThat(capturedOutput.getAll()).contains("WARN")
                    .contains("job " + JOB_ID)
                    .contains("The job could not be read"));
    }

    @Test
    void testCancelledRunLogsNoWarning(CapturedOutput capturedOutput) {
        putPausedTransientTestRun();

        CountDownLatch releaseLatch = new CountDownLatch(1);

        Job stoppedJob = createCompletedJob();

        stoppedJob.setStatus(Job.Status.STOPPED);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull())).thenAnswer(invocation -> {
            assertThat(releaseLatch.await(CLEAN_UP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isTrue();

            return new AwaitedJob(stoppedJob, false, TIME_LIMIT);
        });

        CompletableFuture<WorkflowTestExecutionDTO> future = resumeToTheEnd();

        future.cancel(true);

        releaseLatch.countDown();

        verify(jobSyncExecutor, timeout(CLEAN_UP_TIMEOUT_MILLIS)).deleteJob(JOB_ID);

        assertThat(capturedOutput.getAll()).doesNotContain("WARN");
    }

    private void assertStoppedRunIsDeleted(List<Object> payloads, String transientWorkflowId) {
        assertRunIsCleanedUp(transientWorkflowId);

        await().atMost(Duration.ofMillis(CLEAN_UP_TIMEOUT_MILLIS))
            .untilAsserted(() -> assertThat(getEventNames(payloads)).containsExactly("start", "error"));

        PausedTestRuns pausedTestRuns = getPausedTestRuns();

        assertThat(pausedTestRuns.peek(JOB_ID)).isEmpty();
    }

    private void assertNoTestRunIsActive() {
        await().atMost(Duration.ofMillis(CLEAN_UP_TIMEOUT_MILLIS))
            .untilAsserted(
                () -> assertThat((Map<?, ?>) ReflectionTestUtils.getField(testWorkflowExecutor, "activeTestRuns"))
                    .isEmpty());
    }

    private void assertRunIsCleanedUp(String transientWorkflowId) {
        verify(jobSyncExecutor, timeout(CLEAN_UP_TIMEOUT_MILLIS)).deleteJob(JOB_ID);

        await().atMost(Duration.ofMillis(CLEAN_UP_TIMEOUT_MILLIS))
            .untilAsserted(() -> assertThat(transientTestWorkflows.fetch(transientWorkflowId)).isEmpty());

        assertNoTestRunIsActive();
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(CLEAN_UP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    @SuppressWarnings("unchecked")
    private void completeTaskWithWebhookResponse(Object taskExecutionCompleteCallback) {
        TaskExecution taskExecution = TaskExecution.builder()
            .id(TASK_EXECUTION_ID)
            .jobId(JOB_ID)
            .workflowTask(new WorkflowTask(Map.of("name", "echo", "type", "testComponent/v1/echo")))
            .build();

        taskExecution.setMetadata(Map.of(MetadataConstants.WEBHOOK_RESPONSE, true));
        taskExecution.setOutput(WEBHOOK_RESPONSE_FILE_ENTRY);

        ((Consumer<TaskExecutionCompleteEvent>) taskExecutionCompleteCallback).accept(
            new TaskExecutionCompleteEvent(taskExecution));
    }

    private Job createCompletedJob() {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setStatus(Job.Status.COMPLETED);

        return job;
    }

    private Job createPausablePausedJob() {
        Job job = createSuspendedJob();

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, JOB_RESUME_ID.toString(), MetadataConstants.PAUSABLE_TEST_RUN, true));

        return job;
    }

    private static Executor createRejectingExecutor() {
        return runnable -> {
            throw new RejectedExecutionException("The executor is closed");
        };
    }

    private static Stream<Throwable> getCleanUpFailures() {
        return Stream.of(new IllegalStateException("The call failed"), new AssertionError("The call failed"));
    }

    private Job createSuspendedJob() {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, JOB_RESUME_ID.toString()));
        job.setStatus(Job.Status.STOPPED);

        return job;
    }

    private TestWorkflowExecutor createTestWorkflowExecutor(Executor testRunExecutor) {
        return new TestWorkflowExecutorImpl(
            componentDefinitionService, contextService, mock(EditorTempFileStorage.class), evaluator, jobService,
            jobSyncExecutor, taskDispatcherDefinitionService, taskExecutionService, taskFileStorage, testJobRegistry,
            workflowService,
            workflowNodeOutputFacade, workflowTestConfigurationService, taskStateFacade, testRunExecutor,
            transientTestWorkflows);
    }

    private PausedTestRuns getPausedTestRuns() {
        return (PausedTestRuns) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "pausedTestRuns"));
    }

    private static List<Object> getEventNames(List<Object> payloads) {
        List<Object> eventNames = new ArrayList<>();

        for (Object payload : payloads) {
            eventNames.add(((Map<?, ?>) payload).get("event"));
        }

        return eventNames;
    }

    private String mockCreatedTransientRun() {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        mockWorkflow(transientWorkflowId);
        mockJobCreated();

        return transientWorkflowId;
    }

    private void mockJobCreated() {
        mockJobCreated(() -> {});
    }

    private void mockJobCreated(Runnable jobStartedCallback) {
        when(jobSyncExecutor.startJobWithJobCreatedCallback(any(), any())).thenAnswer(invocation -> {
            LongConsumer jobCreatedCallback = invocation.getArgument(1);

            jobCreatedCallback.accept(JOB_ID);

            jobStartedCallback.run();

            return JOB_ID;
        });
    }

    private void mockStartedRun(String workflowId) {
        mockStartedRun(workflowId, () -> {});
    }

    private void mockStartedRun(String workflowId, Runnable jobStartedCallback) {
        Job stoppedJob = new Job();

        stoppedJob.setId(JOB_ID);
        stoppedJob.setStatus(Job.Status.STOPPED);

        when(jobSyncExecutor.awaitJobStoppingOnTimeout(eq(JOB_ID), any(), isNull()))
            .thenReturn(new AwaitedJob(stoppedJob, false, TIME_LIMIT));

        mockWorkflow(workflowId);
        mockJobCreated(jobStartedCallback);
    }

    private String mockStartedTransientRun() {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        mockStartedRun(transientWorkflowId);

        return transientWorkflowId;
    }

    private void mockWebhookResponse() {
        when(taskFileStorage.readTaskExecutionOutput(WEBHOOK_RESPONSE_FILE_ENTRY)).thenReturn("response");
        when(taskFileStorage.storeJobOutputs(eq(JOB_ID), any()))
            .thenThrow(new IllegalStateException("The webhook response could not be stored"));
    }

    private void mockWorkflow(String workflowId) {
        when(workflowService.getWorkflow(workflowId)).thenReturn(
            new Workflow(workflowId, TRANSIENT_WORKFLOW_DEFINITION, Workflow.Format.JSON));
    }

    private PausedTestRun putPausedTestRun() {
        return putPausedTestRun(WORKFLOW_ID);
    }

    private PausedTestRun putPausedTestRun(String workflowId) {
        PausedTestRun pausedTestRun = new PausedTestRun(
            JOB_ID, JOB_ID, TenantContext.getCurrentTenantId(), workflowId, null,
            Instant.parse("2026-12-21T10:00:00Z"));

        getPausedTestRuns().put(pausedTestRun);

        return pausedTestRun;
    }

    private String putPausedTransientTestRun() {
        String transientWorkflowId = transientTestWorkflows.register(TRANSIENT_WORKFLOW_DEFINITION);

        putPausedTestRun(transientWorkflowId);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(createSuspendedJob()));
        when(jobSyncExecutor.resumeJob(eq(JOB_ID), any())).thenReturn(true);

        return transientWorkflowId;
    }

    private CompletableFuture<WorkflowTestExecutionDTO> resumeToTheEnd() {
        return resumeToTheEnd(new CopyOnWriteArrayList<>());
    }

    private CompletableFuture<WorkflowTestExecutionDTO> resumeToTheEnd(List<Object> payloads) {
        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference = new AtomicReference<>();

        testWorkflowExecutor.resumeAsync(
            JOB_ID, Map.of("approved", true), key -> payloads::add, (key, future) -> futureReference.set(future),
            key -> {});

        return futureReference.get();
    }

    private TestRunResumeOutcome resume(Function<String, SseStreamBridge> sseStreamBridgeFactory) {
        return testWorkflowExecutor.resumeAsync(
            JOB_ID, Map.of("approved", true), sseStreamBridgeFactory, (key, future) -> {}, key -> {});
    }

    private PausedTestRuns spyPausedTestRuns() {
        PausedTestRuns pausedTestRuns = spy(getPausedTestRuns());

        ReflectionTestUtils.setField(testWorkflowExecutor, "pausedTestRuns", pausedTestRuns);

        return pausedTestRuns;
    }
}
