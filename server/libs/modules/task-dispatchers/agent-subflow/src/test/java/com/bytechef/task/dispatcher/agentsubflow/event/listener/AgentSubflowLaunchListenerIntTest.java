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

package com.bytechef.task.dispatcher.agentsubflow.event.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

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
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerChain;
import com.bytechef.atlas.coordinator.task.dispatcher.ControlTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.DefaultTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherChain;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.repository.memory.NonPersistentHandledFlagTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.TaskWorker;
import com.bytechef.atlas.worker.event.TaskExecutionEvent;
import com.bytechef.atlas.worker.message.route.TaskWorkerMessageRoute;
import com.bytechef.atlas.worker.task.handler.DefaultTaskHandlerResolver;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolverChain;
import com.bytechef.commons.util.ConvertUtils;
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
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.AgentSubflowMessages;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.worker.task.SuspendTaskExecutionPostOutputProcessor;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowErrorMessages;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.subflow.event.listener.StoppedCallerApplicationEventListener;
import com.bytechef.task.dispatcher.subflow.event.listener.SubflowJobStatusEventListener;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
@TestPropertySource(properties = "spring.liquibase.enabled=false")
class AgentSubflowLaunchListenerIntTest {

    private static final String AGENT_WORKFLOW = "agent-subflow-bridge-agent";
    private static final String AGENT_TWO_CALLS_WORKFLOW = "agent-subflow-bridge-agent-two-calls";
    private static final String BEFORE_SUSPEND_TASK = "beforeSuspend";
    private static final String DUPLICATE_REQUEST_ID_SUBFLOW = "duplicate-request-id";
    private static final String FAILING_SUBFLOW = "agent-subflow-bridge-failing";
    private static final String FAST_SUBFLOW = "agent-subflow-bridge-fast";
    private static final String LOST_REQUEST_SUBFLOW = "agent-subflow-bridge-lost-request";
    private static final Duration JOB_STATUS_TIMEOUT = Duration.ofSeconds(20);
    private static final int MAX_DEPTH = 3;
    private static final String MISSING_REQUEST_ID_SUBFLOW = "missing-request-id";
    private static final String MISSING_SUBFLOW = "agent-subflow-bridge-missing";
    private static final String NESTING_SUBFLOW = "agent-subflow-bridge-nesting";
    private static final String NESTING_SUSPENDING_SUBFLOW = "agent-subflow-bridge-nesting-suspending";
    private static final String PARALLEL_AGENT_WORKFLOW = "agent-subflow-bridge-parallel-agent";
    private static final String REQUEST_APPROVAL_TASK = "requestApproval";
    private static final String SLOW_SUSPENDING_SUBFLOW = "agent-subflow-bridge-slow-suspending";
    private static final String SUSPENDING_SUBFLOW = "agent-subflow-bridge-suspending";

    @Autowired
    private Environment environment;

    @Autowired
    private TaskExecutor taskExecutor;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @Test
    void testAgentToolSuspendLaunchesSubflowAndResumesAgentWithItsOutput() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", FAST_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("completed", toolResult.get("status"));
        assertEquals(Map.of("result", "done"), toolResult.get("result"));
        assertEquals(1, rig.launchedSubflowJobIds.size());
    }

    @Test
    void testFailedSubflowResumesAgentWithTheFailedTaskErrorMessage() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", FAILING_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("failed", toolResult.get("status"));
        assertTrue(
            ((String) toolResult.get("error")).contains("Sub-workflow task failed on purpose"),
            "Expected the failed task's message in the tool result, got: " + toolResult);
    }

    @Test
    void testSuspendedSubflowKeepsAgentWaitingUntilTheSubflowResumes() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);

        assertEquals(Job.Status.WAITING, rig.jobService.getJob(agentJobId)
            .getStatus(), "The agent must wait while its sub-workflow is suspended");

        rig.resumeJob(subflowJobId, Map.of("decision", "approved"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("completed", toolResult.get("status"));
    }

    @Test
    void testLaunchedSubflowIsRecordedOnTheAgentForItsSuspend() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);

        assertEquals(
            Optional.of(subflowJobId), JobSuspends.fetchSubflowJobId(rig.jobService.getJob(agentJobId)));
    }

    /**
     * The sub-workflow's first task completes, then the stop of the cancelled agent's sub-workflow lands, and only then
     * is the completion handled: the stop must win, so the sub-workflow neither fails nor moves on to its suspend.
     */
    @Test
    void testSubflowLaunchedWhileTheAgentIsCancelledIsStopped() {
        Rig rig = new Rig();

        CountDownLatch firstTaskCompletedLatch = new CountDownLatch(1);
        CountDownLatch subflowStoppedLatch = new CountDownLatch(1);
        CountDownLatch firstTaskCompletionHandledLatch = new CountDownLatch(1);

        rig.beforeCompletionHandlerReference.set(taskExecution -> {
            if (BEFORE_SUSPEND_TASK.equals(taskExecution.getName())) {
                firstTaskCompletedLatch.countDown();

                await(subflowStoppedLatch);
            }
        });
        rig.afterCompletionReference.set(taskExecution -> {
            if (BEFORE_SUSPEND_TASK.equals(taskExecution.getName())) {
                firstTaskCompletionHandledLatch.countDown();
            }
        });
        rig.afterStopReference.set(jobId -> subflowStoppedLatch.countDown());
        rig.afterLaunchReference.set(agentJobId -> {
            await(firstTaskCompletedLatch);

            cancelAgent(rig, agentJobId);
        });

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        await(firstTaskCompletionHandledLatch);

        assertSubflowStopped(rig, agentJobId, rig.launchedSubflowJobIds.getFirst());
    }

    /**
     * The stop of the cancelled agent's sub-workflow lands while the sub-workflow's first task runs: the task is
     * cancelled and its completion dropped.
     */
    @Test
    void testSubflowStoppedWhileItsFirstTaskRunsDropsTheTaskCompletion() {
        Rig rig = new Rig();

        CountDownLatch firstTaskRunningLatch = new CountDownLatch(1);
        CountDownLatch subflowStoppedLatch = new CountDownLatch(1);
        CountDownLatch firstTaskCompletionHandledLatch = new CountDownLatch(1);

        rig.beforeTaskHandlerReference.set(taskExecution -> {
            if (BEFORE_SUSPEND_TASK.equals(taskExecution.getName())) {
                firstTaskRunningLatch.countDown();

                await(subflowStoppedLatch);
            }
        });
        rig.afterCompletionReference.set(taskExecution -> {
            if (BEFORE_SUSPEND_TASK.equals(taskExecution.getName())) {
                firstTaskCompletionHandledLatch.countDown();
            }
        });
        rig.afterStopReference.set(jobId -> subflowStoppedLatch.countDown());
        rig.afterLaunchReference.set(agentJobId -> {
            await(firstTaskRunningLatch);

            cancelAgent(rig, agentJobId);
        });

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        await(firstTaskCompletionHandledLatch);

        assertSubflowStopped(rig, agentJobId, rig.launchedSubflowJobIds.getFirst());
    }

    /**
     * Stopping an agent whose sub-workflow sits on a plain suspend (no approval, no sub-workflow wait) cancels the
     * sub-workflow and spends its resume id, so neither a resume nor its timer can run it later.
     */
    @Test
    void testCancellingTheAgentCancelsItsSubflowSuspendedOnAPlainSuspend() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);
        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);

        String subflowJobResumeId = getJobResumeId(rig, subflowJobId);

        assertTrue(rig.jobResumeFacade.cancelSubflowWait(agentJobId));

        assertSubflowCancelled(rig, agentJobId, subflowJobId, subflowJobResumeId);
        assertTrue(
            rig.taskStateFacade.fetchValue(JobResumeId.parse(subflowJobResumeId))
                .isEmpty());
    }

    /**
     * A stop that reaches the waiting agent as an event, such as the one a parent workflow sends, ends the agent and
     * its sub-workflow like the Stop button does.
     */
    @Test
    void testAStopEventForAWaitingAgentStopsItsSuspendedSubflow() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);
        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);

        String subflowJobResumeId = getJobResumeId(rig, subflowJobId);

        rig.jobFacade.stopJob(agentJobId);

        rig.awaitJobStatus(agentJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

        assertSubflowCancelled(rig, agentJobId, subflowJobId, subflowJobResumeId);
    }

    /**
     * The agent is cancelled while its sub-workflow still runs, so the cancel sends the sub-workflow a stop; the
     * sub-workflow suspends before that stop lands. The stop must then close the wait of the sub-workflow.
     */
    @Test
    void testSubflowThatSuspendsBeforeItsStopLandsIsCancelled() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch suspendTaskRunningLatch = new CountDownLatch(1);
        CountDownLatch agentCancelledLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendedLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendHandledLatch = new CountDownLatch(1);
        CountDownLatch subflowStopHandledLatch = new CountDownLatch(1);

        rig.beforeTaskHandlerReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                suspendTaskRunningLatch.countDown();

                await(agentCancelledLatch);
            }
        });
        rig.afterCompletionReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                subflowSuspendedLatch.countDown();
            }
        });
        rig.beforeStopReference.set(jobId -> await(subflowSuspendedLatch));
        rig.afterStopReference.set(jobId -> subflowStopHandledLatch.countDown());
        rig.afterApplicationEventReference.set(applicationEvent -> {
            if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent &&
                jobStatusApplicationEvent.isSuspended() &&
                rig.launchedSubflowJobIds.contains(jobStatusApplicationEvent.getJobId())) {

                subflowSuspendHandledLatch.countDown();
            }
        });

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        await(suspendTaskRunningLatch);

        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);

        assertTrue(rig.jobResumeFacade.cancelSubflowWait(agentJobId));

        agentCancelledLatch.countDown();

        await(subflowSuspendHandledLatch);
        await(subflowStopHandledLatch);

        assertSubflowCancelled(rig, agentJobId, subflowJobId, getJobResumeId(rig, subflowJobId));
    }

    /**
     * The batch form of {@link #testSubflowThatSuspendsBeforeItsStopLandsIsCancelled}: a child of the agent's batch
     * suspends after the agent's cancel sent it a stop, which the coordinator then rejects. The child's suspend must
     * still end in a cancel.
     */
    @Test
    void testBatchChildThatSuspendsBeforeItsStopLandsIsCancelled() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch suspendTaskRunningLatch = new CountDownLatch(1);
        CountDownLatch agentCancelledLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendedLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendHandledLatch = new CountDownLatch(1);
        CountDownLatch subflowStopHandledLatch = new CountDownLatch(1);

        rig.beforeTaskHandlerReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                suspendTaskRunningLatch.countDown();

                await(agentCancelledLatch);
            }
        });
        rig.afterCompletionReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                subflowSuspendedLatch.countDown();
            }
        });
        rig.beforeStopReference.set(jobId -> await(subflowSuspendedLatch));
        rig.afterStopReference.set(jobId -> subflowStopHandledLatch.countDown());
        rig.afterApplicationEventReference.set(applicationEvent -> {
            if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent &&
                jobStatusApplicationEvent.isSuspended() &&
                rig.launchedSubflowJobIds.contains(jobStatusApplicationEvent.getJobId())) {

                subflowSuspendHandledLatch.countDown();
            }
        });

        long agentJobId = rig.startParallelAgent(List.of(SUSPENDING_SUBFLOW), 10, Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        await(suspendTaskRunningLatch);

        rig.awaitBatchWithChildJobIds(agentJobId, 1);

        assertEquals(
            requestId(0),
            MapUtils.getString(
                rig.jobService.getJob(subflowJobId)
                    .getMetadata(),
                SubflowRequestConstants.AGENT_REQUEST_ID));

        assertTrue(rig.jobResumeFacade.cancelSubflowWait(agentJobId));

        agentCancelledLatch.countDown();

        await(subflowSuspendHandledLatch);
        await(subflowStopHandledLatch);

        assertSubflowCancelled(rig, agentJobId, subflowJobId, getJobResumeId(rig, subflowJobId));
    }

    @Test
    void testBatchChildOfAFailedAgentThatSuspendsBeforeItsStopLandsIsCancelled() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch suspendTaskRunningLatch = new CountDownLatch(1);
        CountDownLatch agentFailedLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendedLatch = new CountDownLatch(1);
        CountDownLatch subflowSuspendHandledLatch = new CountDownLatch(1);
        CountDownLatch subflowStopHandledLatch = new CountDownLatch(1);
        CountDownLatch subflowStopReceivedLatch = new CountDownLatch(1);

        rig.beforeTaskHandlerReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                suspendTaskRunningLatch.countDown();

                await(agentFailedLatch);
            }
        });
        rig.afterCompletionReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                subflowSuspendedLatch.countDown();
            }
        });
        rig.beforeStopReference.set(jobId -> {
            subflowStopReceivedLatch.countDown();

            await(subflowSuspendedLatch);
        });
        rig.afterStopReference.set(jobId -> subflowStopHandledLatch.countDown());
        rig.afterApplicationEventReference.set(applicationEvent -> {
            if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent &&
                jobStatusApplicationEvent.isSuspended() &&
                rig.launchedSubflowJobIds.contains(jobStatusApplicationEvent.getJobId())) {

                subflowSuspendHandledLatch.countDown();
            }
        });

        long agentJobId = rig.startParallelAgent(List.of(SUSPENDING_SUBFLOW), 10, Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        await(suspendTaskRunningLatch);

        rig.awaitBatchWithChildJobIds(agentJobId, 1);

        Job agentJob = rig.jobService.getJob(agentJobId);

        agentJob.setEndDate(Instant.now());
        agentJob.setStatus(Job.Status.FAILED);

        rig.jobService.update(agentJob);

        rig.eventPublisher.publishEvent(new JobStatusApplicationEvent(agentJobId, Job.Status.FAILED));

        await(subflowStopReceivedLatch);

        agentFailedLatch.countDown();

        await(subflowSuspendHandledLatch);
        await(subflowStopHandledLatch);

        assertSubflowCancelled(rig, agentJobId, Job.Status.FAILED, subflowJobId, getJobResumeId(rig, subflowJobId));
    }

    /**
     * The sub-workflow's suspend task completes and its completion is recorded; the stop of the cancelled agent's
     * sub-workflow then lands before the coordinator hands that completion to the suspend handler. The coordinator must
     * drop the completion, so the stopped sub-workflow neither suspends nor fails.
     */
    @Test
    void testSuspendCompletionRecordedJustBeforeTheStopIsDropped() {
        Rig rig = new Rig();

        CountDownLatch subflowStoppedLatch = new CountDownLatch(1);
        CountDownLatch suspendCompletionHandledLatch = new CountDownLatch(1);

        rig.afterCompleteIfNotCancelledReference.set(taskExecutionId -> {
            TaskExecution taskExecution = rig.taskExecutionService.getTaskExecution(taskExecutionId);

            if (!REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                return;
            }

            long subflowJobId = Objects.requireNonNull(taskExecution.getJobId());

            Job subflowJob = rig.jobService.getJob(subflowJobId);

            long agentJobId = MapUtils.getRequiredLong(subflowJob.getMetadata(), SubflowRequestConstants.AGENT_JOB_ID);

            try {
                rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread()
                    .interrupt();

                throw new IllegalStateException(interruptedException);
            }

            assertTrue(rig.jobResumeFacade.cancelSubflowWait(agentJobId));

            await(subflowStoppedLatch);
        });
        rig.afterStopReference.set(jobId -> subflowStoppedLatch.countDown());
        rig.afterCompletionReference.set(taskExecution -> {
            if (REQUEST_APPROVAL_TASK.equals(taskExecution.getName())) {
                suspendCompletionHandledLatch.countDown();
            }
        });

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        await(suspendCompletionHandledLatch);

        assertSubflowStopped(rig, agentJobId, rig.launchedSubflowJobIds.getFirst());
    }

    @Test
    void testAgentBridgesTwoSequentialSubflowCalls() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_TWO_CALLS_WORKFLOW, Map.of(), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> outputs = rig.awaitJobOutputs(agentJobId);

        Map<String, ?> firstToolResult = MapUtils.getRequiredMap(outputs, "firstToolResult");
        Map<String, ?> secondToolResult = MapUtils.getRequiredMap(outputs, "secondToolResult");

        assertEquals("completed", firstToolResult.get("status"));
        assertEquals("completed", secondToolResult.get("status"));
        assertEquals(2, rig.launchedSubflowJobIds.size());
    }

    @Test
    void testCallBeyondTheMaximumDepthResumesAgentWithAnError() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(
            AGENT_WORKFLOW, Map.of("subflow", FAST_SUBFLOW), Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, MAX_DEPTH));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("failed", toolResult.get("status"));
        assertEquals(SubflowErrorMessages.tooDeepError(MAX_DEPTH), toolResult.get("error"));
        assertTrue(rig.launchedSubflowJobIds.isEmpty());
    }

    @Test
    void testCallJustBelowTheMaximumDepthLaunchesTheSubflowOneLevelDeeper() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(
            AGENT_WORKFLOW, Map.of("subflow", FAST_SUBFLOW),
            Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, MAX_DEPTH - 1));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("completed", toolResult.get("status"));

        Map<String, ?> subflowMetadata = rig.jobService.getJob(rig.awaitLaunchedSubflowJob(0))
            .getMetadata();

        assertEquals(MAX_DEPTH, MapUtils.getInteger(subflowMetadata, SubflowRequestConstants.SUBFLOW_DEPTH));
    }

    @Test
    void testRepeatedSuspendEventLaunchesTheSubflowOnce() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);

        rig.taskCoordinator.onApplicationEvent(JobStatusApplicationEvent.suspended(agentJobId));

        assertEquals(List.of(subflowJobId), rig.launchedSubflowJobIds);

        rig.resumeJob(subflowJobId, Map.of("decision", "approved"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        assertEquals(List.of(subflowJobId), rig.launchedSubflowJobIds);
    }

    @Test
    void testSuspendEventRedeliveredAfterTheResumeWasConsumedDoesNotLaunchTheSubflowAgain()
        throws InterruptedException {

        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);

        Job agentJob = rig.jobService.getJob(agentJobId);

        Map<String, Object> agentJobMetadata = new HashMap<>(agentJob.getMetadata());

        agentJobMetadata.put(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, agentJobMetadata.get(MetadataConstants.JOB_RESUME_ID));
        agentJobMetadata.remove(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);

        agentJob.setMetadata(agentJobMetadata);

        rig.jobService.update(agentJob);

        rig.taskCoordinator.onApplicationEvent(JobStatusApplicationEvent.suspended(agentJobId));

        assertEquals(List.of(subflowJobId), rig.launchedSubflowJobIds);
    }

    @Test
    void testLostSubflowRequestResumesAgentWithAnError() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", LOST_REQUEST_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("failed", toolResult.get("status"));
        assertEquals(AgentSubflowMessages.LOST_REQUEST_ERROR, toolResult.get("error"));
        assertTrue(rig.launchedSubflowJobIds.isEmpty());
    }

    @Test
    void testSubflowThatCannotBeStartedResumesAgentWithAnError() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", MISSING_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals("failed", toolResult.get("status"));
        assertTrue(
            ((String) toolResult.get("error")).contains("no principal found"),
            "Expected the launch failure in the tool result, got: " + toolResult);
    }

    @Test
    void testStoppedAgentStopsTheWorkflowThatItsCalledWorkflowCalls() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", NESTING_SUSPENDING_SUBFLOW), Map.of());
        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);
        rig.awaitGrandchildLaunched();

        long grandchildJobId = rig.grandchildJobIdReference.get();

        rig.awaitJobStatus(grandchildJobId, Job.Status.WAITING);

        rig.stopJob(agentJobId);

        rig.awaitJobStatus(agentJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);
        rig.awaitJobStatus(grandchildJobId, Job.Status.STOPPED);
    }

    @Test
    void testGrandchildSubflowDoesNotInheritTheAgentLink() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", NESTING_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Long grandchildJobId = rig.grandchildJobIdReference.get();

        assertNotNull(grandchildJobId);

        Map<String, ?> grandchildMetadata = rig.jobService.getJob(grandchildJobId)
            .getMetadata();

        assertFalse(grandchildMetadata.containsKey(SubflowRequestConstants.AGENT_JOB_ID));
        assertFalse(grandchildMetadata.containsKey(SubflowRequestConstants.AGENT_JOB_RESUME_ID));
        assertFalse(grandchildMetadata.containsKey(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID));
        assertEquals(1, MapUtils.getInteger(grandchildMetadata, SubflowRequestConstants.SUBFLOW_DEPTH));

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals(Map.of("result", "nesting done"), toolResult.get("result"));
    }

    @Test
    void testAWorkflowCalledByAnAgentOfAnAppRunIsMarked() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(
            AGENT_WORKFLOW, Map.of("subflow", FAST_SUBFLOW), Map.of("startedFromApp", true, "startedBy", "ada"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowMetadata = rig.jobService.getJob(rig.awaitLaunchedSubflowJob(0))
            .getMetadata();

        assertEquals(true, subflowMetadata.get("startedFromApp"));
        assertFalse(subflowMetadata.containsKey("startedBy"));
    }

    @Test
    void testWorkflowsCalledInParallelByAnAgentOfAnAppRunAreMarked() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(
            List.of(FAST_SUBFLOW, FAST_SUBFLOW), 10, Map.of("startedFromApp", true, "startedBy", "ada"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        assertEquals(2, rig.launchedSubflowJobIds.size());

        for (long subflowJobId : rig.launchedSubflowJobIds) {
            Map<String, ?> subflowMetadata = rig.jobService.getJob(subflowJobId)
                .getMetadata();

            assertEquals(true, subflowMetadata.get("startedFromApp"));
            assertFalse(subflowMetadata.containsKey("startedBy"));
        }
    }

    @Test
    void testAWorkflowTwoLevelsBelowAnAppRunIsMarked() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(
            AGENT_WORKFLOW, Map.of("subflow", NESTING_SUBFLOW), Map.of("startedFromApp", true, "startedBy", "ada"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Long grandchildJobId = rig.grandchildJobIdReference.get();

        assertNotNull(grandchildJobId);

        Map<String, ?> grandchildMetadata = rig.jobService.getJob(grandchildJobId)
            .getMetadata();

        assertEquals(true, grandchildMetadata.get("startedFromApp"));
    }

    @Test
    void testAWorkflowCalledByAnAgentOfAnotherRunIsNotMarked() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", FAST_SUBFLOW), Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowMetadata = rig.jobService.getJob(rig.awaitLaunchedSubflowJob(0))
            .getMetadata();

        assertFalse(subflowMetadata.containsKey("startedFromApp"));
    }

    @Test
    void testBatchLaunchesOneChildPerRequestWithItsRequestIdAndTheSameDepth() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(
            List.of(FAST_SUBFLOW, FAST_SUBFLOW, FAST_SUBFLOW), 10, Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, 1));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        assertEquals(Set.of(requestId(0), requestId(1), requestId(2)), subflowOutcomes.keySet());

        for (Object subflowOutcome : subflowOutcomes.values()) {
            assertEquals(Map.of("status", "completed", "result", Map.of("result", "done")), subflowOutcome);
        }

        assertEquals(3, rig.launchedSubflowJobIds.size());

        Job agentJob = rig.jobService.getJob(agentJobId);
        Set<String> childRequestIds = new HashSet<>();

        for (long subflowJobId : rig.launchedSubflowJobIds) {
            Map<String, ?> subflowMetadata = rig.jobService.getJob(subflowJobId)
                .getMetadata();

            childRequestIds.add(MapUtils.getString(subflowMetadata, SubflowRequestConstants.AGENT_REQUEST_ID));

            assertEquals(agentJobId, MapUtils.getLong(subflowMetadata, SubflowRequestConstants.AGENT_JOB_ID));
            assertNotNull(MapUtils.getString(subflowMetadata, SubflowRequestConstants.AGENT_JOB_RESUME_ID));
            assertEquals(2, MapUtils.getInteger(subflowMetadata, SubflowRequestConstants.SUBFLOW_DEPTH));
        }

        assertEquals(Set.of(requestId(0), requestId(1), requestId(2)), childRequestIds);
        assertEquals(1, rig.launchedSubflowJobIds.stream()
            .map(subflowJobId -> MapUtils.getString(
                rig.jobService.getJob(subflowJobId)
                    .getMetadata(),
                SubflowRequestConstants.AGENT_JOB_RESUME_ID))
            .distinct()
            .count());
        assertFalse(JobSuspends.fetchSubflowJobId(agentJob)
            .isPresent());
    }

    @Test
    void testBatchRecordsEveryChildJobIdInItsLedger() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(SUSPENDING_SUBFLOW, SUSPENDING_SUBFLOW), 10, Map.of());

        long firstSubflowJobId = rig.awaitLaunchedSubflowJob(0);
        long secondSubflowJobId = rig.awaitLaunchedSubflowJob(1);

        rig.awaitJobStatus(firstSubflowJobId, Job.Status.WAITING);
        rig.awaitJobStatus(secondSubflowJobId, Job.Status.WAITING);

        SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 2);

        assertEquals(Set.of(firstSubflowJobId, secondSubflowJobId), Set.copyOf(subflowBatch.runningChildJobIds()));
        assertEquals(List.of(requestId(0), requestId(1)), List.copyOf(subflowBatch.entries()
            .keySet()));
    }

    @Test
    void testTooDeepBatchLaunchesNothingAndAnswersEveryCallWithTheDepthError() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(
            List.of(FAST_SUBFLOW, FAST_SUBFLOW), 10, Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, MAX_DEPTH));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        Map<String, String> depthFailure = Map.of(
            "status", "failed", "error", SubflowErrorMessages.tooDeepError(MAX_DEPTH));

        assertEquals(Map.of(requestId(0), depthFailure, requestId(1), depthFailure), subflowOutcomes);
        assertTrue(rig.launchedSubflowJobIds.isEmpty());
    }

    @Test
    void testBatchWithARepeatedRequestIdLaunchesNothingAndResumesWithTheLostRequestError()
        throws InterruptedException {

        assertMalformedBatchResumesWithTheLostRequestError(List.of(FAST_SUBFLOW, DUPLICATE_REQUEST_ID_SUBFLOW));
    }

    @Test
    void testBatchWithARequestWithoutARequestIdLaunchesNothingAndResumesWithTheLostRequestError()
        throws InterruptedException {

        assertMalformedBatchResumesWithTheLostRequestError(List.of(FAST_SUBFLOW, MISSING_REQUEST_ID_SUBFLOW));
    }

    @Test
    void testPartialLaunchFailureRecordsTheErrorAndLaunchesTheRest() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(FAST_SUBFLOW, MISSING_SUBFLOW, FAST_SUBFLOW), 10, Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        assertEquals(
            Map.of("status", "completed", "result", Map.of("result", "done")), subflowOutcomes.get(requestId(0)));
        assertEquals(
            Map.of("status", "completed", "result", Map.of("result", "done")), subflowOutcomes.get(requestId(2)));

        Map<String, ?> failedOutcome = MapUtils.getRequiredMap(subflowOutcomes, requestId(1));

        assertEquals("failed", failedOutcome.get("status"));
        assertTrue(
            ((String) failedOutcome.get("error")).contains("no principal found"),
            "Expected the launch failure in the outcome, got: " + failedOutcome);
        assertEquals(2, rig.launchedSubflowJobIds.size());
    }

    @Test
    void testLaunchFailureIsRecordedInTheSameWriteAsTheChildJobIds() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(SUSPENDING_SUBFLOW, MISSING_SUBFLOW), 10, Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);
        rig.awaitBatchWithChildJobIds(agentJobId, 1);

        SubflowBatch childJobIdsWrite = rig.writtenSubflowBatches.stream()
            .filter(subflowBatch -> subflowBatch.entries()
                .get(requestId(0))
                .childJobId() != null)
            .findFirst()
            .orElseThrow();

        SubflowBatch.Entry failedEntry = childJobIdsWrite.entries()
            .get(requestId(1));

        assertEquals(SubflowBatch.State.DONE, failedEntry.state(), "The launch failure must land with the child ids");
        assertTrue(
            Objects.requireNonNull(failedEntry.error())
                .contains("no principal found"),
            "Expected the launch failure in the ledger, got: " + failedEntry);
        assertEquals(1, rig.writtenSubflowBatches.stream()
            .filter(subflowBatch -> subflowBatch.entries()
                .get(requestId(1))
                .state() == SubflowBatch.State.PENDING)
            .count(), "Only the claim may hold the failed request as pending");

        rig.resumeJob(subflowJobId, Map.of("decision", "approved"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        assertEquals("completed", MapUtils.getRequiredMap(subflowOutcomes, requestId(0))
            .get("status"));
        assertEquals("failed", MapUtils.getRequiredMap(subflowOutcomes, requestId(1))
            .get("status"));
    }

    @Test
    void testTotalLaunchFailureResumesTheAgentAtOnce() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(MISSING_SUBFLOW, MISSING_SUBFLOW), 10, Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        assertEquals(Set.of(requestId(0), requestId(1)), subflowOutcomes.keySet());

        for (Object subflowOutcome : subflowOutcomes.values()) {
            Map<?, ?> failedOutcome = (Map<?, ?>) subflowOutcome;

            assertEquals("failed", failedOutcome.get("status"));
            assertTrue(
                ((String) failedOutcome.get("error")).contains("no principal found"),
                "Expected the launch failure in the outcome, got: " + failedOutcome);
        }

        assertTrue(rig.launchedSubflowJobIds.isEmpty());
    }

    @Test
    void testRepeatedSuspendEventLaunchesTheBatchOnce() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(SUSPENDING_SUBFLOW, SUSPENDING_SUBFLOW), 10, Map.of());

        long firstSubflowJobId = rig.awaitLaunchedSubflowJob(0);
        long secondSubflowJobId = rig.awaitLaunchedSubflowJob(1);

        rig.awaitJobStatus(firstSubflowJobId, Job.Status.WAITING);
        rig.awaitJobStatus(secondSubflowJobId, Job.Status.WAITING);

        rig.taskCoordinator.onApplicationEvent(JobStatusApplicationEvent.suspended(agentJobId));

        assertEquals(List.of(firstSubflowJobId, secondSubflowJobId), rig.launchedSubflowJobIds);

        rig.resumeJob(firstSubflowJobId, Map.of("decision", "approved"));
        rig.resumeJob(secondSubflowJobId, Map.of("decision", "approved"));

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        assertEquals(Set.of(requestId(0), requestId(1)), rig.awaitSubflowOutcomes(agentJobId)
            .keySet());
        assertEquals(List.of(firstSubflowJobId, secondSubflowJobId), rig.launchedSubflowJobIds);
    }

    @Test
    void testLegacySingleRequestStillLaunchesAndResumes() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(List.of(FAST_SUBFLOW), 1, Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        Map<String, ?> toolResult = MapUtils.getMap(rig.awaitJobOutputs(agentJobId), "toolResult");

        assertEquals(Map.of("status", "completed", "result", Map.of("result", "done")), toolResult);
        assertEquals(1, rig.launchedSubflowJobIds.size());

        Map<String, ?> subflowMetadata = rig.jobService.getJob(rig.launchedSubflowJobIds.getFirst())
            .getMetadata();

        assertFalse(subflowMetadata.containsKey(SubflowRequestConstants.AGENT_REQUEST_ID));
        assertFalse(rig.jobService.getJob(agentJobId)
            .getMetadata()
            .containsKey(MetadataConstants.SUBFLOW_BATCH));
    }

    @Test
    void testBatchLaunchedWhileTheAgentIsCancelledStopsEveryChild() throws InterruptedException {
        Rig rig = new Rig();

        AtomicBoolean cancelled = new AtomicBoolean();

        rig.afterLaunchReference.set(agentJobId -> {
            if (cancelled.getAndSet(true)) {
                return;
            }

            Job agentJob = rig.jobService.getJob(agentJobId);

            SuspendedJobs.closeCancelledWait(agentJob);

            agentJob.setStatus(Job.Status.STOPPED);

            rig.jobService.update(agentJob);
        });

        // The children stay on their first step until they are stopped, so the stop always finds them running.

        long agentJobId = rig.startParallelAgent(
            List.of(SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            long firstSubflowJobId = rig.awaitLaunchedSubflowJob(0);
            long secondSubflowJobId = rig.awaitLaunchedSubflowJob(1);

            for (long subflowJobId : List.of(firstSubflowJobId, secondSubflowJobId)) {
                Job subflowJob = rig.awaitJobEnded(subflowJobId);

                assertFalse(
                    JobSuspends.isAwaitingSubflow(subflowJob)
                        || subflowJob.getMetadata(MetadataConstants.JOB_RESUME_ID) != null,
                    "The sub-workflow of a cancelled agent must be stopped, not left suspended");
            }
        } finally {
            rig.slowStepLatch.countDown();
        }

        assertEquals(Job.Status.STOPPED, rig.jobService.getJob(agentJobId)
            .getStatus());
    }

    @Test
    void testStoppingTheAgentThroughTheStopPathEndsEveryChildAndNeverResumes() throws InterruptedException {
        Rig rig = new Rig();

        // The slow children stay on their first step until the test releases them, so the stop finds them running.

        long agentJobId = rig.startParallelAgent(
            List.of(FAST_SUBFLOW, SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 2);

            String agentJobResumeId = subflowBatch.jobResumeId();

            rig.stopJob(agentJobId);

            for (long childJobId : subflowBatch.runningChildJobIds()) {
                Job childJob = rig.awaitJobEnded(childJobId);

                assertNotNull(childJob.getEndDate(), "Every running sub-workflow of the batch must be stopped");
            }

            Job agentJob = rig.jobService.getJob(agentJobId);

            assertEquals(Job.Status.STOPPED, agentJob.getStatus());
            assertEquals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));

            rig.slowStepLatch.countDown();

            AgentJobResumer agentJobResumer = rig.createAgentJobResumer();

            List<Long> childJobIds = subflowBatch.runningChildJobIds();

            for (int index = 0; index < childJobIds.size(); index++) {
                assertFalse(
                    agentJobResumer.record(
                        agentJobId, agentJobResumeId, requestId(index + 1), childJobIds.get(index), Job.Status.STOPPED,
                        null),
                    "A cancelled agent must never be resumed by its batch");
            }

            agentJob = rig.jobService.getJob(agentJobId);

            assertEquals(Job.Status.STOPPED, agentJob.getStatus());
            assertEquals(null, agentJob.getOutputs());
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testChildStoppedBeforeItsStartIsHandledNeverRuns() throws InterruptedException {
        Rig rig = new Rig();

        CountDownLatch childStartHandledLatch = new CountDownLatch(1);
        CountDownLatch childStopHandledLatch = new CountDownLatch(1);

        rig.beforeStartReference.set(jobId -> {
            if (rig.isAgentSubflow(jobId)) {
                await(childStopHandledLatch);
            }
        });
        rig.afterStartReference.set(jobId -> {
            if (rig.isAgentSubflow(jobId)) {
                childStartHandledLatch.countDown();
            }
        });
        rig.afterStopReference.set(jobId -> childStopHandledLatch.countDown());

        long agentJobId = rig.startParallelAgent(List.of(SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 1);

            rig.stopJob(agentJobId);

            await(childStartHandledLatch);

            List<Long> childJobIds = subflowBatch.runningChildJobIds();

            long childJobId = childJobIds.getFirst();

            Job childJob = rig.jobService.getJob(childJobId);

            assertEquals(Job.Status.CANCELLED, childJob.getStatus());
            assertNotNull(childJob.getEndDate());
            assertEquals(List.of(), rig.taskExecutionService.getJobTaskExecutions(childJobId));
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testChildWhoseStopLosesToItsStartIsStopped() throws InterruptedException {
        Rig rig = new Rig();

        AtomicBoolean started = new AtomicBoolean();
        CountDownLatch childStopHandledLatch = new CountDownLatch(1);

        rig.beforeStartReference.set(jobId -> {
            if (rig.isAgentSubflow(jobId)) {
                await(childStopHandledLatch);
            }
        });
        rig.beforeSaveReference.set(job -> {
            long jobId = Objects.requireNonNull(job.getId());

            if (job.getStatus() == Job.Status.CANCELLED && rig.isAgentSubflow(jobId) && !started.getAndSet(true)) {
                rig.jobService.setStatusToStarted(jobId);
            }
        });
        rig.afterStopReference.set(jobId -> childStopHandledLatch.countDown());

        long agentJobId = rig.startParallelAgent(List.of(SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 1);

            rig.stopJob(agentJobId);

            await(childStopHandledLatch);

            List<Long> childJobIds = subflowBatch.runningChildJobIds();

            Job childJob = rig.awaitJobEnded(childJobIds.getFirst());

            assertTrue(started.get(), "The start must land while the stop is saved");
            assertEquals(Job.Status.STOPPED, childJob.getStatus());
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testFailedAgentStopsItsRunningChildren() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(
            List.of(SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 2);

            String agentJobResumeId = subflowBatch.jobResumeId();

            // A parallel branch of the agent's workflow fails while the agent waits: the coordinator fails the job and
            // publishes its FAILED status.

            Job agentJob = rig.jobService.getJob(agentJobId);

            agentJob.setEndDate(Instant.now());
            agentJob.setStatus(Job.Status.FAILED);

            rig.jobService.update(agentJob);

            rig.eventPublisher.publishEvent(new JobStatusApplicationEvent(agentJobId, Job.Status.FAILED));

            for (long childJobId : subflowBatch.runningChildJobIds()) {
                rig.awaitJobEnded(childJobId);
            }

            agentJob = rig.jobService.getJob(agentJobId);

            assertEquals(Job.Status.FAILED, agentJob.getStatus());
            assertEquals(agentJobResumeId, agentJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));

            // The consumed resume id makes any later record of the batch a no-op, even one that would close it.

            AgentJobResumer agentJobResumer = rig.createAgentJobResumer();

            List<Long> childJobIds = subflowBatch.runningChildJobIds();

            for (int index = 0; index < childJobIds.size(); index++) {
                assertFalse(
                    agentJobResumer.record(
                        agentJobId, agentJobResumeId, requestId(index), childJobIds.get(index), Job.Status.COMPLETED,
                        null));
            }

            agentJob = rig.jobService.getJob(agentJobId);

            assertEquals(Job.Status.FAILED, agentJob.getStatus());
            assertEquals(null, agentJob.getMetadata(MetadataConstants.CLAIMED_JOB_RESUME_ID));
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testFailedAgentStopsTheWorkflowOfItsSingleCall() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.WAITING);

        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);

        Job agentJob = rig.jobService.getJob(agentJobId);

        agentJob.setEndDate(Instant.now());
        agentJob.setStatus(Job.Status.FAILED);

        rig.jobService.update(agentJob);

        rig.eventPublisher.publishEvent(new JobStatusApplicationEvent(agentJobId, Job.Status.FAILED));

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

        agentJob = rig.jobService.getJob(agentJobId);

        assertEquals(Job.Status.FAILED, agentJob.getStatus());
    }

    @Test
    void testLaunchWriteThatFindsNoBatchStopsTheChildrenAndFailsTheAgent() throws InterruptedException {
        Rig rig = new Rig();

        AtomicBoolean removed = new AtomicBoolean();

        rig.afterLaunchReference.set(agentJobId -> {
            if (removed.getAndSet(true)) {
                return;
            }

            Job agentJob = rig.jobService.getJob(agentJobId);

            Map<String, Object> metadata = new HashMap<>(agentJob.getMetadata());

            metadata.remove(MetadataConstants.SUBFLOW_BATCH);

            agentJob.setMetadata(metadata);

            rig.jobService.update(agentJob);
        });

        long agentJobId = rig.startParallelAgent(
            List.of(SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            rig.awaitLaunchedSubflowJob(1);

            assertAgentFailedAndChildrenStopped(rig, agentJobId, "lost its sub-workflow batch");
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testLaunchWriteThatExhaustsItsRetriesStopsTheChildrenAndFailsTheAgent() throws InterruptedException {
        Rig rig = new Rig();

        // Every write of a waiting agent that would record a child id in its ledger loses to a concurrent writer.

        rig.beforeSaveReference.set(job -> {
            if (job.getStatus() == Job.Status.WAITING && SubflowBatch.fetch(job)
                .map(subflowBatch -> !subflowBatch.runningChildJobIds()
                    .isEmpty())
                .orElse(false)) {

                throw new OptimisticLockingFailureException("Job %d lost the write".formatted(job.getId()));
            }
        });

        long agentJobId = rig.startParallelAgent(
            List.of(SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            rig.awaitLaunchedSubflowJob(1);

            assertAgentFailedAndChildrenStopped(rig, agentJobId, "could not be recorded after");
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testBatchCompletionWithoutATaskExecutionToResumeFailsTheAgentAndStopsItsSiblings()
        throws InterruptedException {

        Rig rig = new Rig();

        AtomicBoolean removed = new AtomicBoolean();

        // The id is removed after the slow child is created and before the fast one is, so the fast child's
        // completion always finds it missing.

        rig.afterLaunchReference.set(agentJobId -> {
            if (removed.getAndSet(true)) {
                return;
            }

            Job agentJob = rig.jobService.getJob(agentJobId);

            Map<String, Object> metadata = new HashMap<>(agentJob.getMetadata());

            metadata.remove(MetadataConstants.TASK_EXECUTION_RESUME_ID);

            agentJob.setMetadata(metadata);

            rig.jobService.update(agentJob);
        });

        long agentJobId = rig.startParallelAgent(List.of(SLOW_SUSPENDING_SUBFLOW, FAST_SUBFLOW), 10, Map.of());

        try {
            rig.awaitLaunchedSubflowJob(1);

            Job agentJob = rig.awaitJobStatus(agentJobId, Job.Status.FAILED);

            assertFailedWith(agentJob, MetadataConstants.TASK_EXECUTION_RESUME_ID);

            rig.awaitJobEnded(rig.launchedSubflowJobIds.get(0));
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testChildEventOnACorruptBatchFailsTheAgentAndStopsItsSiblings() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(
            List.of(SLOW_SUSPENDING_SUBFLOW, SLOW_SUSPENDING_SUBFLOW), 10, Map.of());

        try {
            SubflowBatch subflowBatch = rig.awaitBatchWithChildJobIds(agentJobId, 2);

            List<Long> childJobIds = subflowBatch.runningChildJobIds();

            Job agentJob = rig.jobService.getJob(agentJobId);

            Map<String, Object> metadata = new HashMap<>(agentJob.getMetadata());
            Map<String, Object> storedBatch = new HashMap<>(
                MapUtils.getRequiredMap(metadata, MetadataConstants.SUBFLOW_BATCH, Object.class));
            Map<String, Object> entries = new HashMap<>(
                MapUtils.getRequiredMap(storedBatch, "entries", Object.class));
            String corruptRequestId = entries.keySet()
                .iterator()
                .next();
            Map<String, Object> corruptEntry = new HashMap<>(
                MapUtils.getRequiredMap(entries, corruptRequestId, Object.class));

            corruptEntry.put("state", "BOGUS");
            entries.put(corruptRequestId, corruptEntry);
            storedBatch.put("entries", entries);
            metadata.put(MetadataConstants.SUBFLOW_BATCH, storedBatch);

            agentJob.setMetadata(metadata);

            rig.jobService.update(agentJob);

            // A child event now finds a ledger it cannot read.

            rig.stopJob(childJobIds.get(0));

            agentJob = rig.awaitJobStatus(agentJobId, Job.Status.FAILED);

            assertFailedWith(agentJob, "missing or unreadable");

            for (long childJobId : childJobIds) {
                rig.awaitJobEnded(childJobId);
            }
        } finally {
            rig.slowStepLatch.countDown();
        }
    }

    @Test
    void testLaunchClaimThatLosesToAnUnrelatedWriteIsRetriedAndLaunches() throws InterruptedException {
        Rig rig = new Rig();

        AtomicBoolean interfered = new AtomicBoolean();

        // Just before the launch claim lands, an unrelated writer (a label change) bumps the agent's version.

        rig.beforeSaveReference.set(job -> {
            Object resumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

            if (resumeId == null ||
                !resumeId.equals(job.getMetadata(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID)) ||
                SubflowBatch.fetch(job)
                    .isEmpty()
                ||
                interfered.getAndSet(true)) {

                return;
            }

            Job concurrentCopy = rig.jobService.getJob(Objects.requireNonNull(job.getId()));

            concurrentCopy.setLabel("concurrently updated");

            rig.jobService.update(concurrentCopy);
        });

        long agentJobId = rig.startParallelAgent(List.of(FAST_SUBFLOW, FAST_SUBFLOW), 10, Map.of());

        Map<String, ?> subflowOutcomes = rig.awaitSubflowOutcomes(agentJobId);

        assertTrue(interfered.get(), "The claim must have met the concurrent write");
        assertEquals(2, subflowOutcomes.size());
        assertEquals(2, rig.launchedSubflowJobIds.size());
        assertEquals(Job.Status.COMPLETED, rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED)
            .getStatus());
    }

    private static void assertAgentFailedAndChildrenStopped(Rig rig, long agentJobId, String reason)
        throws InterruptedException {

        Job agentJob = rig.awaitJobStatus(agentJobId, Job.Status.FAILED);

        assertFailedWith(agentJob, reason);

        for (long childJobId : rig.launchedSubflowJobIds) {
            rig.awaitJobEnded(childJobId);
        }
    }

    private static void assertFailedWith(Job agentJob, String reason) {
        ExecutionError executionError = agentJob.getError();

        assertNotNull(executionError, "The failed agent must carry an error");

        String message = Objects.requireNonNull(executionError.getMessage(), "The agent's error has no message");

        assertTrue(
            message.contains("Agent job " + agentJob.getId()) && message.contains(reason),
            "Unexpected error of the failed agent: " + message);
        assertNotNull(agentJob.getEndDate());
    }

    private static void assertSubflowStopped(Rig rig, long agentJobId, long subflowJobId) {
        Job subflowJob = rig.jobService.getJob(subflowJobId);

        assertEquals(Job.Status.STOPPED, subflowJob.getStatus(),
            "The sub-workflow of a cancelled agent must be stopped");
        assertNotNull(subflowJob.getEndDate());
        assertFalse(
            JobSuspends.isAwaitingSubflow(subflowJob)
                || subflowJob.getMetadata(MetadataConstants.JOB_RESUME_ID) != null,
            "The sub-workflow of a cancelled agent must be stopped, not left suspended");
        assertEquals(
            List.of(), rig.getPublishedTaskErrors(subflowJobId),
            "The stopped sub-workflow must not fail on the completion of a task that raced its stop");
        assertEquals(Job.Status.STOPPED, rig.jobService.getJob(agentJobId)
            .getStatus());
    }

    private static void assertSubflowCancelled(Rig rig, long agentJobId, long subflowJobId, String subflowJobResumeId) {
        assertSubflowCancelled(rig, agentJobId, Job.Status.STOPPED, subflowJobId, subflowJobResumeId);
    }

    private static void assertSubflowCancelled(
        Rig rig, long agentJobId, Job.Status agentJobStatus, long subflowJobId, String subflowJobResumeId) {

        Job subflowJob = rig.jobService.getJob(subflowJobId);

        assertEquals(
            Job.Status.STOPPED, subflowJob.getStatus(),
            "The suspended sub-workflow of a " + agentJobStatus + " agent must be cancelled");
        assertNotNull(subflowJob.getEndDate());
        assertEquals(subflowJobResumeId, subflowJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
        assertEquals(subflowJobResumeId, subflowJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID));
        assertEquals(JobResumeOutcome.GONE, rig.jobResumeFacade.resumeJob(subflowJobResumeId, Map.of()));
        assertEquals(JobResumeOutcome.GONE, rig.jobResumeFacade.resumeExpiredJob(subflowJobResumeId));
        assertEquals(Job.Status.STOPPED, rig.jobService.getJob(subflowJobId)
            .getStatus());
        assertEquals(agentJobStatus, rig.jobService.getJob(agentJobId)
            .getStatus());
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            if (!countDownLatch.await(JOB_STATUS_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new AssertionError("Timed out waiting for " + countDownLatch);
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private static String getJobResumeId(Rig rig, long jobId) {
        Job job = rig.jobService.getJob(jobId);

        return (String) Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID));
    }

    private static void cancelAgent(Rig rig, long agentJobId) {
        Job agentJob = rig.jobService.getJob(agentJobId);

        SuspendedJobs.closeCancelledWait(agentJob);

        agentJob.setStatus(Job.Status.STOPPED);

        rig.jobService.update(agentJob);
    }

    private void assertMalformedBatchResumesWithTheLostRequestError(List<String> subflowNames)
        throws InterruptedException {

        Rig rig = new Rig();

        long agentJobId = rig.startParallelAgent(subflowNames, 10, Map.of());

        rig.awaitJobStatus(agentJobId, Job.Status.COMPLETED);

        // A flat failure: the agent answers every pending call of the batch with the lost-request error, since it
        // cannot tell which call the outcome belongs to.
        assertEquals(
            Map.of("status", "failed", "error", AgentSubflowMessages.LOST_REQUEST_ERROR),
            MapUtils.getRequiredMap(rig.awaitJobOutputs(agentJobId), "toolResult"));
        assertTrue(rig.launchedSubflowJobIds.isEmpty());
        assertFalse(
            SubflowBatch.fetch(rig.jobService.getJob(agentJobId))
                .isPresent());
    }

    private static Object callSubflowAsAgentTool(TaskExecution taskExecution) {
        Object resumeData = taskExecution.getMetadata()
            .get(MetadataConstants.RESUME_DATA);

        if (resumeData != null) {
            return resumeData;
        }

        String subflowName = MapUtils.getRequiredString(taskExecution.getParameters(), "subflow");

        if (LOST_REQUEST_SUBFLOW.equals(subflowName)) {
            return new ActionContext.Suspend(Map.of(MetadataConstants.SUBFLOW_RESUME, true), null);
        }

        return new ActionContext.Suspend(
            Map.of(
                MetadataConstants.SUBFLOW_RESUME, true, SubflowRequestConstants.PENDING_SUBFLOW,
                new PendingSubflowRequest(null, encodeWorkflowId(subflowName), "newWorkflowCall", Map.of("amount", 5))),
            null);
    }

    /**
     * Registers one sub-workflow call per name in {@code subflows}, writing the suspend keys the workflow component's
     * sub-workflow tools write for the given {@code maxParallelAgentSubflows}.
     */
    private static Object callSubflowsAsAgentTools(TaskExecution taskExecution) {
        Object resumeData = taskExecution.getMetadata()
            .get(MetadataConstants.RESUME_DATA);

        if (resumeData != null) {
            return resumeData;
        }

        Map<String, ?> parameters = taskExecution.getParameters();

        int maxParallelAgentSubflows = MapUtils.getRequiredInteger(parameters, "maxParallelAgentSubflows");
        String[] subflowNames = MapUtils.getRequiredString(parameters, "subflows")
            .split(",");

        List<PendingSubflowRequest> pendingSubflowRequests = new ArrayList<>();
        List<String> requestIds = new ArrayList<>();

        for (int index = 0; index < subflowNames.length; index++) {
            String subflowName = subflowNames[index];

            // The malformed names write a request that repeats the previous call's request id, or has none, and call
            // the fast sub-workflow.
            String pendingRequestId = switch (subflowName) {
                case DUPLICATE_REQUEST_ID_SUBFLOW -> requestId(index - 1);
                case MISSING_REQUEST_ID_SUBFLOW -> null;
                default -> requestId(index);
            };
            String workflowName = DUPLICATE_REQUEST_ID_SUBFLOW.equals(subflowName) ||
                MISSING_REQUEST_ID_SUBFLOW.equals(subflowName) ? FAST_SUBFLOW : subflowName;

            pendingSubflowRequests.add(
                new PendingSubflowRequest(
                    pendingRequestId, encodeWorkflowId(workflowName), "newWorkflowCall", Map.of("amount", index)));
            requestIds.add(requestId(index));
        }

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
        continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOWS, pendingSubflowRequests);

        if (maxParallelAgentSubflows > 1) {
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, requestIds);
        }

        if (pendingSubflowRequests.size() == 1) {
            continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOW, pendingSubflowRequests.getFirst());
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, requestIds.getFirst());
        }

        return new ActionContext.Suspend(continueParameters, null);
    }

    private static String requestId(int index) {
        return "request-" + index;
    }

    private static Object suspendUntilResumed(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        Object resumeData = metadata.get(MetadataConstants.RESUME_DATA);

        if (resumeData != null) {
            return resumeData;
        }

        if (metadata.containsKey(MetadataConstants.SUSPEND)) {
            return Map.of();
        }

        return new ActionContext.Suspend(Map.of(), null);
    }

    private static ApplicationEventPublisher createEventPublisher(
        AsyncMessageBroker messageBroker, List<TaskExecutionErrorEvent> publishedTaskErrorEvents) {

        return event -> {
            if (event instanceof TaskExecutionErrorEvent taskExecutionErrorEvent) {
                publishedTaskErrorEvents.add(taskExecutionErrorEvent);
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

    private static void runHook(AtomicReference<LongConsumer> hookReference, long jobId) {
        LongConsumer hook = hookReference.get();

        if (hook != null) {
            hook.accept(jobId);
        }
    }

    private static void runHook(AtomicReference<Consumer<TaskExecution>> hookReference, TaskExecution taskExecution) {
        Consumer<TaskExecution> hook = hookReference.get();

        if (hook != null) {
            hook.accept(taskExecution);
        }
    }

    private final class Rig {

        private final AtomicReference<Consumer<ApplicationEvent>> afterApplicationEventReference =
            new AtomicReference<>();
        private final AtomicReference<LongConsumer> afterCompleteIfNotCancelledReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> afterCompletionReference = new AtomicReference<>();
        private final AtomicReference<LongConsumer> afterLaunchReference = new AtomicReference<>();
        private final AtomicReference<LongConsumer> afterStartReference = new AtomicReference<>();
        private final AtomicReference<LongConsumer> afterStopReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeCompletionHandlerReference =
            new AtomicReference<>();
        private final AtomicReference<LongConsumer> beforeStartReference = new AtomicReference<>();
        private final AtomicReference<LongConsumer> beforeStopReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeTaskHandlerReference = new AtomicReference<>();
        private final AtomicReference<Consumer<Job>> beforeSaveReference = new AtomicReference<>();
        private final ApplicationEventPublisher eventPublisher;
        private final AtomicReference<String> firstErrorReference = new AtomicReference<>();
        private final AtomicReference<Long> grandchildJobIdReference = new AtomicReference<>();
        private final JobFacade jobFacade;
        private final JobResumeFacade jobResumeFacade;
        private final JobService jobService;
        private final List<Long> launchedSubflowJobIds = new CopyOnWriteArrayList<>();
        private final AsyncMessageBroker messageBroker;
        private final List<TaskExecutionErrorEvent> publishedTaskErrorEvents = new CopyOnWriteArrayList<>();
        private final CountDownLatch slowStepLatch = new CountDownLatch(1);
        private final List<SubflowBatch> writtenSubflowBatches = new CopyOnWriteArrayList<>();
        private final TaskCoordinator taskCoordinator;
        private final TaskExecutionService taskExecutionService;
        private final TaskStateFacade taskStateFacade = new PersistingTaskStateFacade(new InMemoryTaskStateFacade());

        private Rig() {
            InMemoryTaskExecutionRepository taskExecutionRepository =
                new NonPersistentHandledFlagTaskExecutionRepository();

            jobService = new JobServiceImpl(
                new HookedInMemoryJobRepository(
                    taskExecutionRepository, new JsonMapper(), beforeSaveReference, writtenSubflowBatches));

            taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

            ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());

            messageBroker = new AsyncMessageBroker(environment);

            eventPublisher = createEventPublisher(messageBroker, publishedTaskErrorEvents);

            jobFacade = new JobFacadeImpl(
                eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

            // The real stop path, wired to the rig's services: the transactions are the rig's plain in-memory writes.

            StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

            jobResumeFacade = new JobResumeFacadeImpl(
                eventPublisher, beanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
                beanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
                taskExecutionService, taskStateFacade, mock(TempFileStorage.class));

            StaticListableBeanFactory jobResumeFacadeBeanFactory = new StaticListableBeanFactory();

            jobResumeFacadeBeanFactory.addBean("jobResumeFacade", jobResumeFacade);

            ObjectProvider<JobResumeFacade> jobResumeFacadeProvider = jobResumeFacadeBeanFactory.getBeanProvider(
                JobResumeFacade.class);

            ChildJobPrincipalFactory childJobPrincipalFactory = new RecordingChildJobPrincipalFactory(
                jobFacade, afterLaunchReference, grandchildJobIdReference, launchedSubflowJobIds);
            SubflowResolver subflowResolver =
                (workflowUuid, triggerName, editorEnvironment) -> new SubflowResolver.Subflow(
                    encodeWorkflowId(workflowUuid), "newWorkflowCall");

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
                    new HookTaskCompletionHandler(beforeCompletionHandlerReference),
                    new SuspendTaskCompletionHandler(
                        contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage,
                        taskStateFacade),
                    new DefaultTaskCompletionHandler(
                        contextService, jobExecutor, jobService, taskExecutionService, taskFileStorage,
                        workflowService)));

            List<ApplicationEventListener> applicationEventListeners = List.of(
                new AgentSubflowLaunchListener(
                    eventPublisher, childJobPrincipalFactory, jobFacade, jobResumeFacadeProvider, jobService,
                    MAX_DEPTH, taskExecutionService, taskFileStorage, taskStateFacade),
                new AgentBatchFailureListener(jobFacade, jobResumeFacadeProvider, jobService),
                new StoppedAgentApplicationEventListener(jobFacade, jobResumeFacadeProvider, jobService),
                new StoppedCallerApplicationEventListener(
                    jobFacade, jobResumeFacadeProvider, jobService, taskExecutionService),
                new StoppedJobApplicationEventListener(
                    jobService, new UnfinishedTaskExecutionCanceller(taskDispatcherChain, taskExecutionService)),
                new AgentSubflowResumeListener(
                    eventPublisher, jobFacade, jobService, taskExecutionService, taskFileStorage),
                new SubflowJobStatusEventListener(
                    SpelEvaluator.create(), eventPublisher, jobService, taskExecutionService, taskFileStorage),
                new TaskStartedApplicationEventListener(taskExecutionService, taskDispatcherChain, jobService));

            TaskExecutionService coordinatorTaskExecutionService = createCoordinatorTaskExecutionService();

            taskCoordinator = new TaskCoordinator(
                applicationEventListeners, List.of(), eventPublisher, jobExecutor, jobService,
                taskCompletionHandlerChain, taskDispatcherChain, coordinatorTaskExecutionService);

            TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
                eventPublisher, contextService, jobService, taskDispatcherChain, taskExecutionService,
                taskFileStorage);

            receive(
                TaskWorkerMessageRoute.TASK_EXECUTION_EVENTS,
                event -> dispatchToWorker((TaskExecutionEvent) event, taskWorker));
            receive(
                TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
                event -> {
                    ApplicationEvent applicationEvent = (ApplicationEvent) event;

                    taskCoordinator.onApplicationEvent(applicationEvent);

                    Consumer<ApplicationEvent> afterApplicationEvent = afterApplicationEventReference.get();

                    if (afterApplicationEvent != null) {
                        afterApplicationEvent.accept(applicationEvent);
                    }
                });
            receive(
                TaskCoordinatorMessageRoute.ERROR_EVENTS,
                event -> handleErrorEvent((ErrorEvent) event, taskExecutionErrorEventListener));
            receive(
                TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
                event -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.JOB_START_EVENTS,
                event -> handleStartJobEvent((StartJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
                event -> handleStopJobEvent((StopJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
                event -> {
                    TaskExecutionCompleteEvent taskExecutionCompleteEvent = (TaskExecutionCompleteEvent) event;

                    taskCoordinator.onTaskExecutionCompleteEvent(taskExecutionCompleteEvent);

                    runHook(afterCompletionReference, taskExecutionCompleteEvent.getTaskExecution());
                });
        }

        /**
         * The coordinator's view of the task executions runs a hook right after a completion is recorded, before the
         * coordinator checks for a stop.
         */
        private TaskExecutionService createCoordinatorTaskExecutionService() {
            TaskExecutionService coordinatorTaskExecutionService = spy(taskExecutionService);

            doAnswer(invocation -> {
                Object completed = invocation.callRealMethod();

                runHook(afterCompleteIfNotCancelledReference, invocation.getArgument(0, Long.class));

                return completed;
            }).when(coordinatorTaskExecutionService)
                .completeIfNotCancelled(anyLong());

            return coordinatorTaskExecutionService;
        }

        private Map<String, TaskHandler<?>> createTaskHandlerMap() {
            return Map.of(
                "agentTool/v1", AgentSubflowLaunchListenerIntTest::callSubflowAsAgentTool,
                "parallelAgentTool/v1", AgentSubflowLaunchListenerIntTest::callSubflowsAsAgentTools,
                "slow/v1", taskExecution -> awaitSlowStepRelease(),
                "suspend/v1", taskExecution -> {
                    runHook(beforeTaskHandlerReference, taskExecution);

                    return suspendUntilResumed(taskExecution);
                },
                "var/v1/fail", taskExecution -> {
                    throw new IllegalStateException("Sub-workflow task failed on purpose");
                },
                "var/v1/set", taskExecution -> {
                    runHook(beforeTaskHandlerReference, taskExecution);

                    return taskExecution.getParameters()
                        .get("value");
                });
        }

        long startAgent(String workflowName, Map<String, ?> inputs, Map<String, ?> metadata) {
            return jobFacade.createJob(
                new JobParametersDTO(encodeWorkflowId(workflowName), inputs, metadata));
        }

        long startParallelAgent(List<String> subflowNames, int maxParallelAgentSubflows, Map<String, ?> metadata) {
            return startAgent(
                PARALLEL_AGENT_WORKFLOW,
                Map.of(
                    "subflows", String.join(",", subflowNames), "maxParallelAgentSubflows", maxParallelAgentSubflows),
                metadata);
        }

        Map<String, ?> awaitSubflowOutcomes(long agentJobId) throws InterruptedException {
            Map<String, ?> toolResult = MapUtils.getRequiredMap(awaitJobOutputs(agentJobId), "toolResult");

            return MapUtils.getRequiredMap(toolResult, MetadataConstants.SUBFLOW_OUTCOMES);
        }

        SubflowBatch awaitBatchWithChildJobIds(long agentJobId, int count) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (true) {
                Job agentJob = jobService.getJob(agentJobId);

                Optional<SubflowBatch> subflowBatch = SubflowBatch.fetch(agentJob);

                if (subflowBatch.isPresent() && subflowBatch.get()
                    .runningChildJobIds()
                    .size() == count) {

                    return subflowBatch.get();
                }

                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "Agent job %d never recorded %d child jobs, its metadata is %s%s".formatted(
                            agentJobId, count, agentJob.getMetadata(), describeFirstError()));
                }

                Thread.sleep(10);
            }
        }

        long awaitLaunchedSubflowJob(int index) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (launchedSubflowJobIds.size() <= index) {
                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "The launcher never started sub-workflow #" + index + describeFirstError());
                }

                Thread.sleep(10);
            }

            return launchedSubflowJobIds.get(index);
        }

        void awaitGrandchildLaunched() throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (grandchildJobIdReference.get() == null) {
                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError("The grandchild was never launched" + describeFirstError());
                }

                Thread.sleep(10);
            }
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

        Job awaitJobEnded(long jobId) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (true) {
                Job job = jobService.getJob(jobId);

                if (job.getStatus() == Job.Status.CANCELLED ||
                    (job.getStatus() == Job.Status.STOPPED && job.getEndDate() != null &&
                        job.getMetadata(MetadataConstants.JOB_RESUME_ID) == null)) {

                    return job;
                }

                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "Job %d was never stopped, it is %s with metadata %s%s".formatted(
                            jobId, job.getStatus(), job.getMetadata(), describeFirstError()));
                }

                Thread.sleep(10);
            }
        }

        void awaitSubflowJobRecorded(long agentJobId, long subflowJobId) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (!Optional.of(subflowJobId)
                .equals(JobSuspends.fetchSubflowJobId(jobService.getJob(agentJobId)))) {

                if (Instant.now()
                    .isAfter(deadline)) {

                    throw new AssertionError(
                        "Sub-workflow job %d was never recorded on agent job %d".formatted(subflowJobId, agentJobId));
                }

                Thread.sleep(10);
            }
        }

        Map<String, ?> awaitJobOutputs(long jobId) throws InterruptedException {
            Instant deadline = Instant.now()
                .plus(JOB_STATUS_TIMEOUT);

            while (true) {
                FileEntry outputs = jobService.getJob(jobId)
                    .getOutputs();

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

        AgentJobResumer createAgentJobResumer() {
            return new AgentJobResumer(
                new AgentJobFailer(eventPublisher, jobService), jobFacade, jobService,
                new SubflowOutcomeReader(jobService, taskExecutionService, taskFileStorage));
        }

        boolean isAgentSubflow(long jobId) {
            Job job = jobService.getJob(jobId);

            return AgentSubflowLink.fromMetadata(job.getMetadata())
                .isPresent();
        }

        /**
         * Stops a job as {@code JobApiController.stopJob} does.
         */
        void stopJob(long jobId) {
            if (!jobResumeFacade.cancelApproval(jobId) && !jobResumeFacade.cancelSubflowWait(jobId)) {
                jobFacade.stopJob(jobId);
            }
        }

        void resumeJob(long jobId, Map<String, ?> data) {
            Job job = jobService.getJob(jobId);

            assertTrue(jobService.tryClaimResume(job));

            jobFacade.resumeClaimedJob(
                jobId, MapUtils.getRequiredLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID), data);
        }

        List<String> getPublishedTaskErrors(long jobId) {
            return publishedTaskErrorEvents.stream()
                .map(TaskExecutionErrorEvent::getTaskExecution)
                .filter(taskExecution -> Objects.equals(jobId, taskExecution.getJobId()))
                .map(taskExecution -> String.valueOf(taskExecution.getError()))
                .toList();
        }

        private String awaitSlowStepRelease() {
            try {
                if (!slowStepLatch.await(JOB_STATUS_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                    throw new IllegalStateException("The slow step was never released");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();

                throw new IllegalStateException("Interrupted while the slow step waited", exception);
            }

            return "slow step done";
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

            taskExecutionErrorEventListener.onErrorEvent(errorEvent);
        }

        private void handleStartJobEvent(StartJobEvent startJobEvent) {
            runHook(beforeStartReference, startJobEvent.getJobId());

            try {
                taskCoordinator.onStartJobEvent(startJobEvent);
            } finally {
                runHook(afterStartReference, startJobEvent.getJobId());
            }
        }

        private void handleStopJobEvent(StopJobEvent stopJobEvent) {
            runHook(beforeStopReference, stopJobEvent.getJobId());

            try {
                taskCoordinator.onStopJobEvent(stopJobEvent);
            } finally {
                runHook(afterStopReference, stopJobEvent.getJobId());
            }
        }

        private void receive(MessageRoute messageRoute, MemoryMessageBroker.Receiver receiver) {
            messageBroker.receive(messageRoute, message -> {
                String tenantId = (String) ((MessageEvent<?>) message).getMetadata(
                    TenantConstants.CURRENT_TENANT_ID);

                TenantContext.runWithTenantId(tenantId, () -> receiver.receive(message));
            });
        }
    }

    /**
     * Runs a test hook on every task completion before the real completion handlers, then lets them handle it.
     */
    private static final class HookTaskCompletionHandler implements TaskCompletionHandler {

        private final AtomicReference<Consumer<TaskExecution>> hookReference;

        private HookTaskCompletionHandler(AtomicReference<Consumer<TaskExecution>> hookReference) {
            this.hookReference = hookReference;
        }

        @Override
        public boolean canHandle(TaskExecution taskExecution) {
            runHook(hookReference, taskExecution);

            return false;
        }

        @Override
        public void handle(TaskExecution taskExecution) {
            throw new UnsupportedOperationException();
        }
    }

    /**
     * Stores every value as its JSON form, as the persistent task state does, so a reader gets maps, not the records
     * that were saved.
     */
    private record PersistingTaskStateFacade(TaskStateFacade taskStateFacade) implements TaskStateFacade {

        @Override
        public void delete(JobResumeId jobResumeId) {
            taskStateFacade.delete(jobResumeId);
        }

        @Override
        public <T> Optional<T> fetchValue(JobResumeId jobResumeId) {
            return taskStateFacade.fetchValue(jobResumeId);
        }

        @Override
        public <T> Optional<T> fetchUnlockedValue(JobResumeId jobResumeId) {
            return taskStateFacade.fetchUnlockedValue(jobResumeId);
        }

        @Override
        public void save(JobResumeId jobResumeId, Object value) {
            taskStateFacade.save(
                jobResumeId,
                ConvertUtils.convertValue(ConvertUtils.convertValue(value, Object.class), value.getClass()));
        }
    }

    private static final class HookedInMemoryJobRepository extends InMemoryJobRepository {

        private final AtomicReference<Consumer<Job>> beforeSaveReference;
        private final List<SubflowBatch> writtenSubflowBatches;

        private HookedInMemoryJobRepository(
            InMemoryTaskExecutionRepository inMemoryTaskExecutionRepository, JsonMapper jsonMapper,
            AtomicReference<Consumer<Job>> beforeSaveReference, List<SubflowBatch> writtenSubflowBatches) {

            super(inMemoryTaskExecutionRepository, jsonMapper);

            this.beforeSaveReference = beforeSaveReference;
            this.writtenSubflowBatches = writtenSubflowBatches;
        }

        /**
         * Runs the rig's save hook, which may write the job concurrently or throw, then saves.
         */
        @Override
        public synchronized Job save(Job job) {
            Consumer<Job> beforeSave = beforeSaveReference.get();

            if (beforeSave != null && !job.isNew()) {
                beforeSave.accept(job);
            }

            Job savedJob = super.save(job);

            SubflowBatch.fetch(savedJob)
                .ifPresent(writtenSubflowBatches::add);

            return savedJob;
        }
    }

    private static final class RecordingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        private final AtomicReference<LongConsumer> afterLaunchReference;
        private final AtomicReference<Long> grandchildJobIdReference;
        private final JobFacade jobFacade;
        private final List<Long> launchedSubflowJobIds;

        private RecordingChildJobPrincipalFactory(
            JobFacade jobFacade, AtomicReference<LongConsumer> afterLaunchReference,
            AtomicReference<Long> grandchildJobIdReference, List<Long> launchedSubflowJobIds) {

            this.afterLaunchReference = afterLaunchReference;
            this.grandchildJobIdReference = grandchildJobIdReference;
            this.jobFacade = jobFacade;
            this.launchedSubflowJobIds = launchedSubflowJobIds;
        }

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            long childJobId = jobFacade.createJob(jobParametersDTO);

            grandchildJobIdReference.set(childJobId);

            return childJobId;
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            if (encodeWorkflowId(MISSING_SUBFLOW).equals(jobParametersDTO.getWorkflowId())) {
                throw new IllegalStateException("no principal found for reference job " + referenceJobId);
            }

            long subflowJobId = jobFacade.createJob(jobParametersDTO);

            launchedSubflowJobIds.add(subflowJobId);

            LongConsumer afterLaunch = afterLaunchReference.get();

            if (afterLaunch != null) {
                afterLaunch.accept(referenceJobId);
            }

            return subflowJobId;
        }
    }
}
