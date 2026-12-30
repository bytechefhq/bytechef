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

package com.bytechef.task.dispatcher.subflow.event.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.TaskCoordinator;
import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.ErrorEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.StoppedJobApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskExecutionErrorEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskStartedApplicationEventListener;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.coordinator.task.completion.DefaultTaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerChain;
import com.bytechef.atlas.coordinator.task.dispatcher.ControlTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.DefaultTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.StoppedJobTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherChain;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryCounterRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.repository.memory.NonPersistentHandledFlagTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.CounterServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.TaskWorker;
import com.bytechef.atlas.worker.event.CancelControlTaskEvent;
import com.bytechef.atlas.worker.event.TaskExecutionEvent;
import com.bytechef.atlas.worker.message.route.TaskWorkerMessageRoute;
import com.bytechef.atlas.worker.task.handler.DefaultTaskHandlerResolver;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolverChain;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.broker.memory.MemoryMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.worker.task.SuspendTaskExecutionPostOutputProcessor;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import com.bytechef.task.dispatcher.graph.GraphTaskDispatcher;
import com.bytechef.task.dispatcher.loop.LoopTaskDispatcher;
import com.bytechef.task.dispatcher.on.error.OnErrorTaskDispatcher;
import com.bytechef.task.dispatcher.on.error.completition.OnErrorTaskCompletionHandler;
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcher;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.task.dispatcher.terminate.TerminateTaskDispatcher;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
@TestPropertySource(properties = "spring.liquibase.enabled=false")
class SubflowJobStatusEventListenerIntTest {

    private static final String APPROVAL_DECISION = "the human approved";
    private static final String CALLING_PARENT_WORKFLOW = "subflow-calling-parent";
    private static final String CHILD_WORKFLOW = "subflow-resumable-child";
    private static final String DECISION = "decision";
    private static final String ERROR_HANDLING_PARENT_WORKFLOW = "subflow-error-handling-parent";
    private static final String FAILING_CALLING_PARENT_WORKFLOW = "subflow-failing-calling-parent";
    private static final String FAILING_PARENT_OF_SLOW_CHILD_WORKFLOW = "subflow-failing-parent-of-slow-child";
    private static final String FAILING_PARENT_WORKFLOW = "subflow-failing-parent";
    private static final String FAILURE = "failure";
    private static final Duration CHILD_LAUNCH_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration JOB_STATUS_TIMEOUT = Duration.ofSeconds(20);
    private static final String NESTED_CALLS_PARENT_WORKFLOW = "subflow-nested-calls-parent";
    private static final String PARENT_WORKFLOW = "subflow-parent-of-suspending-child";
    private static final Duration PARENT_MUST_STAY_STARTED_FOR = Duration.ofSeconds(2);
    private static final String RETRYING_PARENT_WORKFLOW = "subflow-retrying-parent";
    private static final String SLOW_PARENT_WORKFLOW = "subflow-parent-of-slow-child";
    private static final String STEP_FAILURE = "The step failed on purpose";
    private static final String SUSPENDING_CHILD_UUID = "suspending-child-uuid";
    private static final String TERMINATING_PARENT_WORKFLOW = "subflow-terminating-parent";

    @Autowired
    private Environment environment;

    @Autowired
    private TaskExecutor taskExecutor;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @Test
    void testSuspendedChildResumesThroughCoordinatorAndParentCompletes() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        Job suspendedChildJob = rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        assertNotNull(suspendedChildJob.getMetadata(MetadataConstants.JOB_RESUME_ID));

        rig.assertParentStaysStarted(parentJobId);

        rig.resumeThroughCoordinator(childJobId, Map.of(DECISION, APPROVAL_DECISION));

        rig.awaitJobStatus(childJobId, Job.Status.COMPLETED);

        rig.awaitJobStatus(parentJobId, Job.Status.COMPLETED);

        Map<String, ?> parentOutputs = rig.awaitJobOutputs(parentJobId);

        assertEquals(APPROVAL_DECISION, parentOutputs.get("childResult"));
    }

    @Test
    void testChildLaunchedWhileTheParentWaitsSuspendsOnItsOwnTask() throws InterruptedException {
        Rig rig = new Rig();

        rig.startParent(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "parent-resume-id", MetadataConstants.TASK_EXECUTION_RESUME_ID, 1L));

        long childJobId = rig.awaitChildLaunched();

        Job suspendedChildJob = rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        assertNotEquals("parent-resume-id", suspendedChildJob.getMetadata(MetadataConstants.JOB_RESUME_ID));
        assertNull(suspendedChildJob.getMetadata(MetadataConstants.QUEUED_SUSPENDS));

        rig.resumeThroughCoordinator(childJobId, Map.of(DECISION, APPROVAL_DECISION));

        rig.awaitJobStatus(childJobId, Job.Status.COMPLETED);
    }

    @Test
    void testSuspendedChildResumesThroughJobFacadeAndParentCompletes() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        Job suspendedChildJob = rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        assertNotNull(suspendedChildJob.getMetadata(MetadataConstants.JOB_RESUME_ID));

        rig.assertParentStaysStarted(parentJobId);

        rig.resumeThroughJobFacade(childJobId, Map.of(DECISION, APPROVAL_DECISION, "approved", true));

        rig.awaitJobStatus(childJobId, Job.Status.COMPLETED);

        rig.awaitJobStatus(parentJobId, Job.Status.COMPLETED);

        Map<String, ?> parentOutputs = rig.awaitJobOutputs(parentJobId);

        assertEquals(APPROVAL_DECISION, parentOutputs.get("childResult"));
    }

    @Test
    void testSuspendedChildStoppedByHandStopsTheParent() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(childJobId, Job.Status.STOPPED));

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
    }

    @Test
    void testCancelledChildStopsTheParent() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(childJobId, Job.Status.CANCELLED));

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
    }

    @Test
    void testFailedChildFailsTheParentWithTheErrorOfTheChild() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.resumeThroughCoordinator(childJobId, Map.of(FAILURE, "the attachments are not a list"));

        rig.awaitJobStatus(childJobId, Job.Status.FAILED);
        rig.awaitJobStatus(parentJobId, Job.Status.FAILED);

        List<String> parentErrorMessages = rig.getFailedTaskErrorMessages(parentJobId);

        assertEquals(
            List.of(
                "Child job %d (workflow '%s') failed: the attachments are not a list".formatted(
                    childJobId, encodeWorkflowId(CHILD_WORKFLOW))),
            parentErrorMessages);
    }

    @Test
    void testStoppedParentStopsAChildThatWaitsForAnApproval() throws InterruptedException {
        assertStoppedParentStopsAWaitingChild(Map.of(MetadataConstants.APPROVAL_RESUME, true), true);
    }

    @Test
    void testStoppedParentStopsAChildThatWaitsForAnAnswer() throws InterruptedException {
        assertStoppedParentStopsAWaitingChild(Map.of(MetadataConstants.QUESTION_RESUME, true), true);
    }

    @Test
    void testStoppedParentStopsAChildThatWaitsForATime() throws InterruptedException {
        assertStoppedParentStopsAWaitingChild(Map.of(), false);
    }

    @Test
    void testStoppedParentStopsARunningChild() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent(SLOW_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        await(rig.slowStepStartedLatch);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);

        await(rig.slowStepInterruptedLatch);

        assertEquals(List.of("slowStep"), rig.getTaskNames(childJobId));
        assertEquals(List.of("callChild"), rig.getTaskNames(parentJobId));
    }

    @Test
    void testStoppedParentStopsChildrenAtAnyDepth() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent(CALLING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();
        long grandchildJobId = rig.awaitChildLaunched(1);

        rig.awaitJobStatus(grandchildJobId, Job.Status.WAITING);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(grandchildJobId, Job.Status.STOPPED);
    }

    @Test
    void testStoppedParentStopsChildrenCalledInsideAParallelALoopAndAGraph() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent(NESTED_CALLS_PARENT_WORKFLOW, Map.of());

        rig.awaitChildLaunched(2);

        for (long childJobId : rig.childJobIds) {
            rig.awaitJobStatus(childJobId, Job.Status.WAITING);
        }

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);

        for (long childJobId : rig.childJobIds) {
            rig.awaitJobStatus(childJobId, Job.Status.STOPPED);
        }

        assertEquals(3, rig.childJobIds.size());
    }

    @Test
    void testChildLaunchedWhileItsParentIsStoppedIsStopped() throws InterruptedException {
        Rig rig = new Rig();

        rig.beforeChildCreatedReference.set(parentJobId -> {
            rig.jobFacade.stopJob(parentJobId);

            rig.awaitStatusEventHandled(parentJobId, Job.Status.STOPPED);
        });

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobEnded(childJobId);

        assertEquals(Job.Status.STOPPED, rig.getJobStatus(parentJobId));
    }

    @Test
    void testStoppedParentLeavesAnEndedChildUnchanged() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch parentStoppedLatch = new CountDownLatch(1);

        rig.beforeTaskCompletedReference.set(taskExecution -> {
            if ("callChild".equals(taskExecution.getName())) {
                await(parentStoppedLatch);
            }
        });

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.resumeThroughCoordinator(childJobId, Map.of(DECISION, APPROVAL_DECISION));

        rig.awaitJobStatus(childJobId, Job.Status.COMPLETED);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitStatusEventHandled(parentJobId, Job.Status.STOPPED);

        parentStoppedLatch.countDown();

        rig.awaitTaskCompletedHandled("callChild");

        assertEquals(Job.Status.COMPLETED, rig.getJobStatus(childJobId));
        assertEquals(Job.Status.STOPPED, rig.getJobStatus(parentJobId));
        assertEquals(List.of("callChild"), rig.getTaskNames(parentJobId));
    }

    @Test
    void testChildThatFailsWhileItsParentIsStoppedDoesNotFailTheParent() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch parentStoppedLatch = new CountDownLatch(1);

        rig.beforeTaskFailedReference.set(taskExecution -> {
            if ("callChild".equals(taskExecution.getName())) {
                await(parentStoppedLatch);
            }
        });

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.resumeThroughCoordinator(childJobId, Map.of(FAILURE, "the child failed"));

        rig.awaitJobStatus(childJobId, Job.Status.FAILED);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitStatusEventHandled(parentJobId, Job.Status.STOPPED);

        parentStoppedLatch.countDown();

        rig.awaitTaskFailedHandled("callChild");

        assertEquals(Job.Status.FAILED, rig.getJobStatus(childJobId));
        assertEquals(Job.Status.STOPPED, rig.getJobStatus(parentJobId));
    }

    @Test
    void testStoppingTheParentTwiceStopsTheChildOnce() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.jobFacade.stopJob(parentJobId);
        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);
        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);

        rig.jobFacade.stopJob(parentJobId);

        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(parentJobId, Job.Status.STOPPED));

        assertEquals(Job.Status.STOPPED, rig.getJobStatus(parentJobId));
        assertEquals(Job.Status.STOPPED, rig.getJobStatus(childJobId));
        assertEquals(1, rig.countStatusEventsHandled(childJobId, Job.Status.STOPPED));
    }

    @Test
    void testRestartedParentCallsANewChildAndIsNotStoppedByTheOldOne() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);

        rig.jobFacade.restartJob(parentJobId);

        long restartedChildJobId = rig.awaitChildLaunched(1);

        rig.awaitJobStatus(restartedChildJobId, Job.Status.WAITING);

        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(childJobId, Job.Status.STOPPED));
        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(childJobId, Job.Status.FAILED));
        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(parentJobId, Job.Status.STOPPED));

        rig.assertParentStaysStarted(parentJobId);

        rig.resumeThroughCoordinator(restartedChildJobId, Map.of(DECISION, APPROVAL_DECISION));

        rig.awaitJobStatus(parentJobId, Job.Status.COMPLETED);

        assertEquals(Job.Status.STOPPED, rig.getJobStatus(childJobId));
    }

    @Test
    void testChildStoppedAloneStopsItsParent() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        assertTrue(rig.jobResumeFacade.cancelSuspendedJob(childJobId));

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
    }

    @Test
    void testTerminateStepStopsTheChildOfItsRun() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent(TERMINATING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);
        rig.awaitJobEnded(childJobId);
    }

    @Test
    void testFailedParentStopsAChildThatWaitsForAnApproval() throws InterruptedException {
        assertFailedParentStopsAWaitingChild(Map.of(MetadataConstants.APPROVAL_RESUME, true), true);
    }

    @Test
    void testFailedParentStopsAChildThatWaitsForAnAnswer() throws InterruptedException {
        assertFailedParentStopsAWaitingChild(Map.of(MetadataConstants.QUESTION_RESUME, true), true);
    }

    @Test
    void testFailedParentStopsAChildThatWaitsForATime() throws InterruptedException {
        assertFailedParentStopsAWaitingChild(Map.of(), false);
    }

    @Test
    void testFailedParentStopsARunningChild() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch failureLatch = rig.holdFailureOf("fail");

        long parentJobId = rig.startParent(FAILING_PARENT_OF_SLOW_CHILD_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        await(rig.slowStepStartedLatch);

        failureLatch.countDown();

        rig.awaitJobStatus(parentJobId, Job.Status.FAILED);
        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);

        await(rig.slowStepInterruptedLatch);

        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);

        assertEquals(Job.Status.FAILED, rig.getJobStatus(parentJobId));
        assertEquals(List.of("slowStep"), rig.getTaskNames(childJobId));
    }

    @Test
    void testFailedParentStopsChildrenAtAnyDepth() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch failureLatch = rig.holdFailureOf("fail");

        long parentJobId = rig.startParent(FAILING_CALLING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();
        long grandchildJobId = rig.awaitChildLaunched(1);

        rig.awaitJobStatus(grandchildJobId, Job.Status.WAITING);

        failureLatch.countDown();

        rig.awaitJobStatus(parentJobId, Job.Status.FAILED);
        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(grandchildJobId, Job.Status.STOPPED);
        rig.awaitStatusEventHandled(grandchildJobId, Job.Status.STOPPED);
        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);

        assertEquals(Job.Status.FAILED, rig.getJobStatus(parentJobId));
    }

    @Test
    void testChildThatFailsItsParentStopsItsSiblings() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startNestedCallsParent();

        long failingChildJobId = rig.childJobIds.getFirst();

        rig.resumeThroughCoordinator(failingChildJobId, Map.of(FAILURE, "the child failed"));

        Job parentJob = rig.awaitJobStatus(parentJobId, Job.Status.FAILED);

        List<String> parentErrorMessages = rig.getFailedTaskErrorMessages(parentJobId);

        for (long siblingJobId : rig.childJobIds.subList(1, 3)) {
            rig.awaitJobStatus(siblingJobId, Job.Status.STOPPED);
            rig.awaitStatusEventHandled(siblingJobId, Job.Status.STOPPED);

            assertEquals(1, rig.countStatusEventsHandled(siblingJobId, Job.Status.STOPPED));
        }

        rig.awaitStatusEventHandled(parentJobId, Job.Status.FAILED);

        Job endedParentJob = rig.jobService.getJob(parentJobId);

        assertEquals(Job.Status.FAILED, endedParentJob.getStatus());
        assertEquals(parentJob.getEndDate(), endedParentJob.getEndDate());
        assertEquals(1, parentErrorMessages.size());
        assertEquals(parentErrorMessages, rig.getFailedTaskErrorMessages(parentJobId));
        assertEquals(1, rig.countStatusEventsHandled(parentJobId, Job.Status.FAILED));
        assertEquals(Job.Status.FAILED, rig.getJobStatus(failingChildJobId));
        assertEquals(3, rig.childJobIds.size());
    }

    @Test
    void testFailureThatTheParentHandlesLeavesItsChildWaiting() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch failureLatch = rig.holdFailureOf("fail");

        long parentJobId = rig.startParent(ERROR_HANDLING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        failureLatch.countDown();

        rig.awaitTaskCompletedHandled("recover");

        assertEquals(Job.Status.WAITING, rig.getJobStatus(childJobId));
        assertEquals(0, rig.countStatusEventsHandled(parentJobId, Job.Status.FAILED));
    }

    @Test
    void testFailureThatIsRetriedLeavesTheChildWaiting() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch failureLatch = rig.holdFailureOf("failOnce");

        long parentJobId = rig.startParent(RETRYING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        failureLatch.countDown();

        rig.awaitTaskCompletedHandled("failOnce");

        assertEquals(Job.Status.WAITING, rig.getJobStatus(childJobId));
        assertEquals(Job.Status.STARTED, rig.getJobStatus(parentJobId));

        rig.resumeThroughCoordinator(childJobId, Map.of(DECISION, APPROVAL_DECISION));

        rig.awaitJobStatus(parentJobId, Job.Status.COMPLETED);
    }

    @Test
    void testChildLaunchedWhileItsParentFailsIsStopped() throws InterruptedException {
        Rig rig = new Rig();

        rig.beforeChildCreatedReference.set(parentJobId -> {
            rig.failJob(parentJobId);

            rig.awaitStatusEventHandled(parentJobId, Job.Status.FAILED);
        });

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobEnded(childJobId);
        rig.awaitStatusEventHandled(childJobId, rig.getJobStatus(childJobId));

        assertEquals(Job.Status.FAILED, rig.getJobStatus(parentJobId));
        assertTrue(
            List.of(Job.Status.CANCELLED, Job.Status.STOPPED)
                .contains(rig.getJobStatus(childJobId)));
    }

    @Test
    void testParentThatFailedWithoutAFailedStepStopsItsChildAndKeepsItsError() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        Job failedParentJob = rig.failJob(parentJobId);

        rig.awaitJobStatus(childJobId, Job.Status.STOPPED);
        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);
        rig.awaitStatusEventHandled(parentJobId, Job.Status.FAILED);

        Job parentJob = rig.jobService.getJob(parentJobId);
        ExecutionError parentError = Objects.requireNonNull(parentJob.getError());

        assertEquals(Job.Status.FAILED, parentJob.getStatus());
        assertEquals(STEP_FAILURE, parentError.getMessage());
        assertEquals(failedParentJob.getEndDate(), parentJob.getEndDate());
        assertEquals(List.of(TaskExecution.Status.CANCELLED), rig.getTaskStatuses(parentJobId));
    }

    @Test
    void testRestartedFailedParentCallsNewChildrenAndIsNotStoppedByTheOldOnes() throws InterruptedException {
        Rig rig = new Rig();

        long parentJobId = rig.startNestedCallsParent();

        List<Long> oldChildJobIds = List.copyOf(rig.childJobIds);

        rig.resumeThroughCoordinator(oldChildJobIds.getFirst(), Map.of(FAILURE, "the child failed"));

        rig.awaitStatusEventHandled(parentJobId, Job.Status.FAILED);

        List<Long> stoppedChildJobIds = oldChildJobIds.subList(1, 3);

        for (long childJobId : stoppedChildJobIds) {
            rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);
        }

        rig.jobFacade.restartJob(parentJobId);

        rig.awaitChildLaunched(5);

        List<Long> newChildJobIds = List.copyOf(rig.childJobIds.subList(3, 6));

        for (long childJobId : newChildJobIds) {
            rig.awaitJobStatus(childJobId, Job.Status.WAITING);
        }

        for (long childJobId : stoppedChildJobIds) {
            rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(childJobId, Job.Status.STOPPED));
        }

        rig.taskCoordinator.onApplicationEvent(new JobStatusApplicationEvent(parentJobId, Job.Status.FAILED));

        rig.assertParentStaysStarted(parentJobId);

        for (long childJobId : newChildJobIds) {
            assertEquals(Job.Status.WAITING, rig.getJobStatus(childJobId));
        }

        for (long childJobId : stoppedChildJobIds) {
            assertEquals(Job.Status.STOPPED, rig.getJobStatus(childJobId));
        }
    }

    private void assertFailedParentStopsAWaitingChild(Map<String, ?> suspendParameters, boolean closesARequest)
        throws InterruptedException {

        Rig rig = new Rig();

        rig.suspendParametersReference.set(suspendParameters);

        CountDownLatch failureLatch = rig.holdFailureOf("fail");

        long parentJobId = rig.startParent(FAILING_PARENT_WORKFLOW, Map.of());
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        long taskExecutionResumeId = rig.getTaskExecutionResumeId(childJobId);

        failureLatch.countDown();

        Job failedParentJob = rig.awaitJobStatus(parentJobId, Job.Status.FAILED);
        Job childJob = rig.awaitJobStatus(childJobId, Job.Status.STOPPED);

        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);

        assertFalse(rig.jobService.tryClaimResume(childJob));

        rig.taskCoordinator.onResumeJobEvent(
            new ResumeJobEvent(childJobId, taskExecutionResumeId, Map.of(DECISION, APPROVAL_DECISION)));

        Job parentJob = rig.jobService.getJob(parentJobId);

        assertEquals(Job.Status.STOPPED, rig.getJobStatus(childJobId));
        assertEquals(List.of("beforeSuspend", "requestApproval"), rig.getTaskNames(childJobId));
        assertEquals(Job.Status.FAILED, parentJob.getStatus());
        assertEquals(failedParentJob.getEndDate(), parentJob.getEndDate());
        assertEquals(List.of(STEP_FAILURE), rig.getFailedTaskErrorMessages(parentJobId));
        assertEquals(
            closesARequest ? List.of(childJobId) : List.of(),
            rig.jobApprovalClosedEvents.stream()
                .map(JobApprovalClosedEvent::jobId)
                .toList());
    }

    private void assertStoppedParentStopsAWaitingChild(Map<String, ?> suspendParameters, boolean closesARequest)
        throws InterruptedException {

        Rig rig = new Rig();

        rig.suspendParametersReference.set(suspendParameters);

        long parentJobId = rig.startParent();
        long childJobId = rig.awaitChildLaunched();

        rig.awaitJobStatus(childJobId, Job.Status.WAITING);

        long taskExecutionResumeId = rig.getTaskExecutionResumeId(childJobId);

        rig.jobFacade.stopJob(parentJobId);

        rig.awaitJobStatus(parentJobId, Job.Status.STOPPED);

        Job childJob = rig.awaitJobStatus(childJobId, Job.Status.STOPPED);

        rig.awaitStatusEventHandled(childJobId, Job.Status.STOPPED);

        assertFalse(rig.jobService.tryClaimResume(childJob));

        rig.taskCoordinator.onResumeJobEvent(
            new ResumeJobEvent(childJobId, taskExecutionResumeId, Map.of(DECISION, APPROVAL_DECISION)));

        assertEquals(Job.Status.STOPPED, rig.getJobStatus(childJobId));
        assertEquals(List.of("beforeSuspend", "requestApproval"), rig.getTaskNames(childJobId));
        assertEquals(List.of("callChild"), rig.getTaskNames(parentJobId));
        assertEquals(
            closesARequest ? List.of(childJobId) : List.of(),
            rig.jobApprovalClosedEvents.stream()
                .map(JobApprovalClosedEvent::jobId)
                .toList());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(JOB_STATUS_TIMEOUT.toSeconds(), TimeUnit.SECONDS));
        } catch (InterruptedException exception) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new IllegalStateException(exception);
        }
    }

    private final class Rig {

        private final AtomicReference<LongConsumer> beforeChildCreatedReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeTaskCompletedReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeTaskFailedReference = new AtomicReference<>();
        private final List<Long> childJobIds = new CopyOnWriteArrayList<>();
        private final AtomicReference<String> firstErrorReference = new AtomicReference<>();
        private final List<String> handledCompletedTaskNames = new CopyOnWriteArrayList<>();
        private final List<String> handledFailedTaskNames = new CopyOnWriteArrayList<>();
        private final List<JobStatusApplicationEvent> handledJobStatusEvents = new CopyOnWriteArrayList<>();
        private final List<JobApprovalClosedEvent> jobApprovalClosedEvents = new CopyOnWriteArrayList<>();
        private final JobFacade jobFacade;
        private final JobResumeFacade jobResumeFacade;
        private final JobService jobService;
        private final AsyncMessageBroker messageBroker;
        private final CountDownLatch slowStepInterruptedLatch = new CountDownLatch(1);
        private final CountDownLatch slowStepStartedLatch = new CountDownLatch(1);
        private final AtomicReference<Map<String, ?>> suspendParametersReference = new AtomicReference<>(Map.of());
        private final TaskCoordinator taskCoordinator;
        private final TaskExecutionService taskExecutionService;

        private Rig() {
            InMemoryTaskExecutionRepository taskExecutionRepository =
                new NonPersistentHandledFlagTaskExecutionRepository();

            jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, new JsonMapper()));

            taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

            ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());

            CounterService counterService = new CounterServiceImpl(new InMemoryCounterRepository());

            messageBroker = new AsyncMessageBroker(environment);

            ApplicationEventPublisher eventPublisher = createEventPublisher(messageBroker, jobApprovalClosedEvents);
            TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();

            jobFacade = new JobFacadeImpl(
                eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

            StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

            jobResumeFacade = new JobResumeFacadeImpl(
                eventPublisher, beanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
                beanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
                taskExecutionService, taskStateFacade, mock(TempFileStorage.class));

            StaticListableBeanFactory jobResumeFacadeBeanFactory = new StaticListableBeanFactory();

            jobResumeFacadeBeanFactory.addBean("jobResumeFacade", jobResumeFacade);

            SubflowJobStatusEventListener subflowJobStatusEventListener = new SubflowJobStatusEventListener(
                SpelEvaluator.create(), eventPublisher, jobService, taskExecutionService, taskFileStorage);

            ChildJobPrincipalFactory childJobPrincipalFactory = new StartingChildJobPrincipalFactory(
                beforeChildCreatedReference, childJobIds, jobFacade);
            SubflowResolver subflowResolver =
                (workflowUuid, triggerName, editorEnvironment) -> new SubflowResolver.Subflow(
                    encodeWorkflowId(SUSPENDING_CHILD_UUID.equals(workflowUuid) ? CHILD_WORKFLOW : workflowUuid),
                    "newWorkflowCall");

            Map<String, TaskHandler<?>> taskHandlerMap = createTaskHandlerMap();

            TaskHandlerResolverChain taskHandlerResolverChain = new TaskHandlerResolverChain();

            taskHandlerResolverChain.setTaskHandlerResolvers(
                List.of(new DefaultTaskHandlerResolver(taskHandlerMap::get)));

            AsyncTaskExecutor asyncTaskExecutor = taskExecutor::execute;

            TaskWorker taskWorker = new TaskWorker(
                null, SpelEvaluator.create(), eventPublisher, asyncTaskExecutor, taskHandlerResolverChain,
                taskFileStorage, List.of(new SuspendTaskExecutionPostOutputProcessor(null)));

            TaskDispatcherChain taskDispatcherChain = new TaskDispatcherChain();

            taskDispatcherChain.setTaskDispatcherResolvers(
                List.of(
                    new StoppedJobTaskDispatcher(jobService, taskExecutionService),
                    new GraphTaskDispatcher(
                        contextService, counterService, SpelEvaluator.create(), eventPublisher, taskDispatcherChain,
                        taskExecutionService, taskFileStorage),
                    new LoopTaskDispatcher(
                        contextService, SpelEvaluator.create(), eventPublisher, taskDispatcherChain,
                        taskExecutionService, taskFileStorage),
                    new OnErrorTaskDispatcher(
                        contextService, SpelEvaluator.create(), eventPublisher, taskDispatcherChain,
                        taskExecutionService, taskFileStorage),
                    new ParallelTaskDispatcher(
                        contextService, counterService, SpelEvaluator.create(), eventPublisher, taskDispatcherChain,
                        taskExecutionService,
                        taskFileStorage),
                    new TerminateTaskDispatcher(eventPublisher, taskExecutionService),
                    new SubflowTaskDispatcher(childJobPrincipalFactory, jobService, subflowResolver),
                    new ControlTaskDispatcher(eventPublisher),
                    new DefaultTaskDispatcher(
                        eventPublisher,
                        List.of(new SuspendTaskDispatcherPreSendProcessor(eventPublisher, jobService, taskStateFacade,
                            null)))));

            JobExecutor jobExecutor = new JobExecutor(
                contextService, SpelEvaluator.create(), eventPublisher, jobService, taskDispatcherChain,
                taskExecutionService, taskFileStorage, workflowService);

            TaskCompletionHandlerChain taskCompletionHandlerChain = new TaskCompletionHandlerChain();

            taskCompletionHandlerChain.setTaskCompletionHandlers(
                List.of(
                    new SuspendTaskCompletionHandler(
                        contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage,
                        taskStateFacade),
                    new OnErrorTaskCompletionHandler(
                        contextService, SpelEvaluator.create(), taskCompletionHandlerChain, taskDispatcherChain,
                        taskExecutionService, taskFileStorage),
                    new ParallelTaskCompletionHandler(
                        counterService, taskCompletionHandlerChain, taskExecutionService),
                    new DefaultTaskCompletionHandler(
                        contextService, jobExecutor, jobService, taskExecutionService, taskFileStorage,
                        workflowService)));

            List<ApplicationEventListener> applicationEventListeners = List.of(
                subflowJobStatusEventListener,
                new StoppedCallerApplicationEventListener(
                    jobFacade, jobResumeFacadeBeanFactory.getBeanProvider(JobResumeFacade.class), jobService,
                    taskExecutionService),
                new StoppedJobApplicationEventListener(
                    jobService, new UnfinishedTaskExecutionCanceller(taskDispatcherChain, taskExecutionService)),
                new TaskStartedApplicationEventListener(taskExecutionService, taskDispatcherChain, jobService));

            taskCoordinator = new TaskCoordinator(
                applicationEventListeners, List.of(), eventPublisher, jobExecutor, jobService,
                taskCompletionHandlerChain, taskDispatcherChain, taskExecutionService);

            TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
                eventPublisher, contextService, jobService, taskDispatcherChain, taskExecutionService,
                taskFileStorage);

            receive(
                TaskWorkerMessageRoute.CONTROL_EVENTS,
                event -> taskWorker.onCancelControlTaskEvent((CancelControlTaskEvent) event));
            receive(
                TaskWorkerMessageRoute.TASK_EXECUTION_EVENTS,
                event -> dispatchToWorker((TaskExecutionEvent) event, taskWorker));
            receive(
                TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
                event -> handleApplicationEvent((ApplicationEvent) event));
            receive(
                TaskCoordinatorMessageRoute.ERROR_EVENTS,
                event -> handleErrorEvent((ErrorEvent) event, taskExecutionErrorEventListener));
            receive(
                TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
                event -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.JOB_START_EVENTS,
                event -> taskCoordinator.onStartJobEvent((StartJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
                event -> taskCoordinator.onStopJobEvent((StopJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
                event -> handleTaskExecutionCompleteEvent((TaskExecutionCompleteEvent) event));
        }

        private Map<String, TaskHandler<?>> createTaskHandlerMap() {
            return Map.of(
                "fail/v1", taskExecution -> {
                    throw new IllegalStateException(STEP_FAILURE);
                },
                "failOnce/v1", taskExecution -> {
                    if (taskExecution.getRetryAttempts() == 0) {
                        throw new IllegalStateException(STEP_FAILURE);
                    }

                    return "the retry passed";
                },
                "slow/v1", taskExecution -> runSlowStep(),
                "suspend/v1", taskExecution -> suspendUntilResumed(taskExecution, suspendParametersReference.get()),
                "var/v1/set", taskExecution -> taskExecution.getParameters()
                    .get("value"));
        }

        long startParent() {
            return startParent(Map.of());
        }

        long startParent(Map<String, ?> metadata) {
            return startParent(PARENT_WORKFLOW, metadata);
        }

        long startParent(String workflowName, Map<String, ?> metadata) {
            return jobFacade.createJob(new JobParametersDTO(encodeWorkflowId(workflowName), Map.of(), metadata));
        }

        long startNestedCallsParent() throws InterruptedException {
            long parentJobId = startParent(NESTED_CALLS_PARENT_WORKFLOW, Map.of());

            awaitChildLaunched(2);

            for (long childJobId : childJobIds) {
                awaitJobStatus(childJobId, Job.Status.WAITING);
            }

            return parentJobId;
        }

        CountDownLatch holdFailureOf(String taskName) {
            CountDownLatch failureLatch = new CountDownLatch(1);

            beforeTaskFailedReference.set(taskExecution -> {
                if (taskName.equals(taskExecution.getName())) {
                    await(failureLatch);
                }
            });

            return failureLatch;
        }

        Job failJob(long jobId) {
            Job job = jobService.getJob(jobId);

            job.setEndDate(Instant.now());
            job.setError(new ExecutionError(STEP_FAILURE, List.of()));
            job.setStatus(Job.Status.FAILED);

            Job failedJob = jobService.update(job);

            JobStatusApplicationEvent jobStatusApplicationEvent = new JobStatusApplicationEvent(
                jobId, Job.Status.FAILED);

            jobStatusApplicationEvent.putMetadata(
                TenantConstants.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(jobStatusApplicationEvent.getRoute(), jobStatusApplicationEvent);

            return failedJob;
        }

        long awaitChildLaunched() throws InterruptedException {
            return awaitChildLaunched(0);
        }

        long awaitChildLaunched(int index) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(CHILD_LAUNCH_TIMEOUT);

            while (childJobIds.size() <= index) {
                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "The subflow dispatcher never launched the child job" + describeFirstError());
                }

                Thread.sleep(10);
            }

            return childJobIds.get(index);
        }

        Job awaitJobStatus(long jobId, Job.Status status) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (true) {
                Job job = jobService.getJob(jobId);

                if (job.getStatus() == status) {
                    return job;
                }

                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "Job %d never reached %s, it is %s%s".formatted(
                            jobId, status, job.getStatus(), describeFirstError()));
                }

                Thread.sleep(10);
            }
        }

        Map<String, ?> awaitJobOutputs(long jobId) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (true) {
                Job job = jobService.getJob(jobId);

                FileEntry outputs = job.getOutputs();

                if (outputs != null) {
                    return taskFileStorage.readJobOutputs(outputs);
                }

                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "Job %d never stored its outputs%s".formatted(jobId, describeFirstError()));
                }

                Thread.sleep(10);
            }
        }

        void assertParentStaysStarted(long parentJobId) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(PARENT_MUST_STAY_STARTED_FOR);

            while (Instant.now()
                .isBefore(deadline)) {

                Job parentJob = jobService.getJob(parentJobId);

                assertEquals(
                    Job.Status.STARTED, parentJob.getStatus(),
                    "The parent must keep running while its child is suspended");

                Thread.sleep(50);
            }
        }

        void resumeThroughCoordinator(long childJobId, Map<String, ?> data) {
            taskCoordinator.onResumeJobEvent(
                new ResumeJobEvent(childJobId, getTaskExecutionResumeId(childJobId), data));
        }

        void resumeThroughJobFacade(long childJobId, Map<String, ?> data) {
            assertTrue(jobService.tryClaimResume(jobService.getJob(childJobId)));

            jobFacade.resumeClaimedJob(childJobId, getTaskExecutionResumeId(childJobId), data);
        }

        List<String> getFailedTaskErrorMessages(long jobId) {
            return taskExecutionService.getJobTaskExecutions(jobId)
                .stream()
                .filter(taskExecution -> taskExecution.getStatus() == TaskExecution.Status.FAILED)
                .map(TaskExecution::getError)
                .filter(Objects::nonNull)
                .map(ExecutionError::getMessage)
                .toList();
        }

        private long getTaskExecutionResumeId(long childJobId) {
            Job childJob = jobService.getJob(childJobId);

            return MapUtils.getRequiredLong(
                childJob.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);
        }

        private String describeFirstError() {
            String firstError = firstErrorReference.get();

            return firstError == null ? "" : "; first error event: " + firstError;
        }

        private void dispatchToWorker(TaskExecutionEvent taskExecutionEvent, TaskWorker taskWorker) {
            TaskExecution taskExecution = taskExecutionEvent.getTaskExecution();

            Job job = jobService.getJob(Objects.requireNonNull(taskExecution.getJobId()));

            if (job.getStatus() != Job.Status.STARTED) {
                return;
            }

            taskWorker.onTaskExecutionEvent(taskExecutionEvent);
        }

        private void handleErrorEvent(
            ErrorEvent errorEvent, TaskExecutionErrorEventListener taskExecutionErrorEventListener) {

            firstErrorReference.compareAndSet(null, String.valueOf(errorEvent.getError()));

            if (!(errorEvent instanceof TaskExecutionErrorEvent taskExecutionErrorEvent)) {
                taskExecutionErrorEventListener.onErrorEvent(errorEvent);

                return;
            }

            TaskExecution taskExecution = taskExecutionErrorEvent.getTaskExecution();

            String taskName = taskExecution.getName();

            Consumer<TaskExecution> beforeTaskFailed = beforeTaskFailedReference.get();

            if (beforeTaskFailed != null) {
                beforeTaskFailed.accept(taskExecution);
            }

            taskExecutionErrorEventListener.onErrorEvent(errorEvent);

            handledFailedTaskNames.add(taskName);
        }

        private void receive(MessageRoute messageRoute, MemoryMessageBroker.Receiver receiver) {
            messageBroker.receive(messageRoute, message -> {
                String tenantId = (String) ((MessageEvent<?>) message).getMetadata(
                    TenantConstants.CURRENT_TENANT_ID);

                TenantContext.runWithTenantId(tenantId, () -> receiver.receive(message));
            });
        }

        void awaitJobEnded(long jobId) {
            awaitCondition(
                "the end of job " + jobId, () -> {
                    Job.Status status = getJobStatus(jobId);

                    return status == Job.Status.CANCELLED || status == Job.Status.STOPPED;
                });
        }

        void awaitStatusEventHandled(long jobId, Job.Status status) {
            awaitCondition(
                status + " event of job " + jobId, () -> countStatusEventsHandled(jobId, status) > 0);
        }

        void awaitTaskCompletedHandled(String taskName) {
            awaitCondition("the completion of " + taskName, () -> handledCompletedTaskNames.contains(taskName));
        }

        void awaitTaskFailedHandled(String taskName) {
            awaitCondition("the failure of " + taskName, () -> handledFailedTaskNames.contains(taskName));
        }

        long countStatusEventsHandled(long jobId, Job.Status status) {
            return handledJobStatusEvents.stream()
                .filter(event -> event.getJobId() == jobId && event.getStatus() == status)
                .count();
        }

        Job.Status getJobStatus(long jobId) {
            Job job = jobService.getJob(jobId);

            return job.getStatus();
        }

        List<String> getTaskNames(long jobId) {
            return taskExecutionService.getJobTaskExecutions(jobId)
                .stream()
                .map(TaskExecution::getName)
                .toList();
        }

        List<TaskExecution.Status> getTaskStatuses(long jobId) {
            return taskExecutionService.getJobTaskExecutions(jobId)
                .stream()
                .map(TaskExecution::getStatus)
                .toList();
        }

        private void awaitCondition(String description, BooleanSupplier condition) {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (!condition.getAsBoolean()) {
                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError("Timed out waiting for " + description + describeFirstError());
                }

                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
            }
        }

        private void handleApplicationEvent(ApplicationEvent applicationEvent) {
            taskCoordinator.onApplicationEvent(applicationEvent);

            if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent) {
                handledJobStatusEvents.add(jobStatusApplicationEvent);
            }
        }

        private void handleTaskExecutionCompleteEvent(TaskExecutionCompleteEvent taskExecutionCompleteEvent) {
            TaskExecution taskExecution = taskExecutionCompleteEvent.getTaskExecution();

            String taskName = taskExecution.getName();

            Consumer<TaskExecution> beforeTaskCompleted = beforeTaskCompletedReference.get();

            if (beforeTaskCompleted != null) {
                beforeTaskCompleted.accept(taskExecution);
            }

            taskCoordinator.onTaskExecutionCompleteEvent(taskExecutionCompleteEvent);

            handledCompletedTaskNames.add(taskName);
        }

        private Object runSlowStep() {
            slowStepStartedLatch.countDown();

            try {
                Thread.sleep(JOB_STATUS_TIMEOUT.toMillis());
            } catch (InterruptedException exception) {
                slowStepInterruptedLatch.countDown();

                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();
            }

            return "slow step done";
        }
    }

    private static Object suspendUntilResumed(TaskExecution taskExecution, Map<String, ?> suspendParameters) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        Object resumeData = metadata.get(MetadataConstants.RESUME_DATA);

        if (resumeData instanceof Map<?, ?> resumeDataMap && resumeDataMap.containsKey(FAILURE)) {
            throw new IllegalStateException(String.valueOf(resumeDataMap.get(FAILURE)));
        }

        if (resumeData != null) {
            return resumeData;
        }

        if (metadata.containsKey(MetadataConstants.SUSPEND)) {
            return Map.of();
        }

        return new ActionContext.Suspend(suspendParameters, null);
    }

    private static ApplicationEventPublisher createEventPublisher(
        AsyncMessageBroker messageBroker, List<JobApprovalClosedEvent> jobApprovalClosedEvents) {

        return event -> {
            if (event instanceof JobApprovalClosedEvent jobApprovalClosedEvent) {
                jobApprovalClosedEvents.add(jobApprovalClosedEvent);
            }

            if (!(event instanceof MessageEvent<?> messageEvent)) {
                return;
            }

            messageEvent.putMetadata(TenantConstants.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(messageEvent.getRoute(), messageEvent);
        };
    }

    private static String encodeWorkflowId(String workflowName) {
        return EncodingUtils.base64EncodeToString(workflowName.getBytes(StandardCharsets.UTF_8));
    }

    private static final class StartingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        private final AtomicReference<LongConsumer> beforeChildCreatedReference;
        private final List<Long> childJobIds;
        private final JobFacade jobFacade;

        private StartingChildJobPrincipalFactory(
            AtomicReference<LongConsumer> beforeChildCreatedReference, List<Long> childJobIds, JobFacade jobFacade) {

            this.beforeChildCreatedReference = beforeChildCreatedReference;
            this.childJobIds = childJobIds;
            this.jobFacade = jobFacade;
        }

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            LongConsumer beforeChildCreated = beforeChildCreatedReference.get();

            if (beforeChildCreated != null) {
                beforeChildCreated.accept(parentJobId);
            }

            long childJobId = jobFacade.createJob(jobParametersDTO);

            childJobIds.add(childJobId);

            return childJobId;
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            throw new UnsupportedOperationException();
        }
    }
}
