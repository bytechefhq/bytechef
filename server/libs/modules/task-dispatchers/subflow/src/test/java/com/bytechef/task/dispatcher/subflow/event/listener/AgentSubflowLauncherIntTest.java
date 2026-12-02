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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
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
import com.bytechef.atlas.coordinator.event.listener.TaskExecutionErrorEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskStartedApplicationEventListener;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.coordinator.task.completion.DefaultTaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerChain;
import com.bytechef.atlas.coordinator.task.dispatcher.ControlTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.DefaultTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherChain;
import com.bytechef.atlas.execution.domain.Job;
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
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.broker.memory.MemoryMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.AgentSubflowMessages;
import com.bytechef.platform.worker.task.SuspendTaskExecutionPostOutputProcessor;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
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
class AgentSubflowLauncherIntTest {

    private static final String AGENT_WORKFLOW = "agent-subflow-bridge-agent";
    private static final String AGENT_TWO_CALLS_WORKFLOW = "agent-subflow-bridge-agent-two-calls";
    private static final String BEFORE_SUSPEND_TASK = "beforeSuspend";
    private static final String FAILING_SUBFLOW = "agent-subflow-bridge-failing";
    private static final String FAST_SUBFLOW = "agent-subflow-bridge-fast";
    private static final String LOST_REQUEST_SUBFLOW = "agent-subflow-bridge-lost-request";
    private static final Duration JOB_STATUS_TIMEOUT = Duration.ofSeconds(20);
    private static final int MAX_DEPTH = 3;
    private static final String MISSING_SUBFLOW = "agent-subflow-bridge-missing";
    private static final String NESTING_SUBFLOW = "agent-subflow-bridge-nesting";
    private static final String REQUEST_APPROVAL_TASK = "requestApproval";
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
    void testSuspendedSubflowKeepsAgentStoppedUntilTheSubflowResumes() throws InterruptedException {
        Rig rig = new Rig();

        long agentJobId = rig.startAgent(AGENT_WORKFLOW, Map.of("subflow", SUSPENDING_SUBFLOW), Map.of());

        long subflowJobId = rig.awaitLaunchedSubflowJob(0);

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

        assertEquals(Job.Status.STOPPED, rig.jobService.getJob(agentJobId)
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

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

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

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);
        rig.awaitSubflowJobRecorded(agentJobId, subflowJobId);

        String subflowJobResumeId = getJobResumeId(rig, subflowJobId);

        assertTrue(rig.jobResumeFacade.cancelSubflowWait(agentJobId));

        assertSubflowCancelled(rig, agentJobId, subflowJobId, subflowJobResumeId);
    }

    /**
     * The agent is cancelled while its sub-workflow still runs, so the cancel sends the sub-workflow a stop; the
     * sub-workflow suspends before that stop lands, which the coordinator then rejects. The sub-workflow's suspend must
     * still end in a cancel.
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
        assertEquals(AgentSubflowLauncher.tooDeepError(MAX_DEPTH), toolResult.get("error"));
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

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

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

        rig.awaitJobStatus(subflowJobId, Job.Status.STOPPED);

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
        assertEquals(Job.Status.CANCELLED, rig.jobService.getJob(agentJobId)
            .getStatus());
    }

    private static void assertSubflowCancelled(Rig rig, long agentJobId, long subflowJobId, String subflowJobResumeId) {
        Job subflowJob = rig.jobService.getJob(subflowJobId);

        assertEquals(
            Job.Status.CANCELLED, subflowJob.getStatus(),
            "The suspended sub-workflow of a cancelled agent must be cancelled");
        assertNotNull(subflowJob.getEndDate());
        assertEquals(subflowJobResumeId, subflowJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID));
        assertEquals(subflowJobResumeId, subflowJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID));
        assertTrue(
            rig.taskStateFacade.fetchValue(JobResumeId.parse(subflowJobResumeId))
                .isEmpty());
        assertEquals(JobResumeOutcome.GONE, rig.jobResumeFacade.resumeJob(subflowJobResumeId, Map.of()));
        assertEquals(JobResumeOutcome.GONE, rig.jobResumeFacade.resumeExpiredJob(subflowJobResumeId));
        assertEquals(Job.Status.CANCELLED, rig.jobService.getJob(subflowJobId)
            .getStatus());
        assertEquals(Job.Status.CANCELLED, rig.jobService.getJob(agentJobId)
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

        JobSuspends.closeCancelledSubflowWait(agentJob);

        agentJob.setStatus(Job.Status.CANCELLED);

        rig.jobService.update(agentJob);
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
        private final AtomicReference<LongConsumer> afterStopReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeCompletionHandlerReference =
            new AtomicReference<>();
        private final AtomicReference<LongConsumer> beforeStopReference = new AtomicReference<>();
        private final AtomicReference<Consumer<TaskExecution>> beforeTaskHandlerReference = new AtomicReference<>();
        private final AtomicReference<String> firstErrorReference = new AtomicReference<>();
        private final AtomicReference<Long> grandchildJobIdReference = new AtomicReference<>();
        private final JobFacade jobFacade;
        private final JobResumeFacade jobResumeFacade;
        private final JobService jobService;
        private final List<Long> launchedSubflowJobIds = new CopyOnWriteArrayList<>();
        private final AsyncMessageBroker messageBroker;
        private final List<TaskExecutionErrorEvent> publishedTaskErrorEvents = new CopyOnWriteArrayList<>();
        private final TaskCoordinator taskCoordinator;
        private final TaskExecutionService taskExecutionService;
        private final TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();

        private Rig() {
            InMemoryTaskExecutionRepository taskExecutionRepository =
                new NonPersistentHandledFlagTaskExecutionRepository();

            jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, new JsonMapper()));

            taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

            ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());

            messageBroker = new AsyncMessageBroker(environment);

            ApplicationEventPublisher eventPublisher = createEventPublisher(messageBroker, publishedTaskErrorEvents);

            jobFacade = new JobFacadeImpl(
                eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

            StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

            jobResumeFacade = new JobResumeFacadeImpl(
                eventPublisher, beanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
                beanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
                taskExecutionService, taskStateFacade);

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
                new AgentSubflowLauncher(
                    childJobPrincipalFactory, jobFacade, jobResumeFacade, jobService, MAX_DEPTH, taskExecutionService,
                    taskFileStorage, taskStateFacade),
                new AgentSubflowResumeListener(jobFacade, jobService, taskExecutionService, taskFileStorage),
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
                event -> taskCoordinator.onStartJobEvent((StartJobEvent) event));
            receive(
                TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
                event -> {
                    StopJobEvent stopJobEvent = (StopJobEvent) event;

                    runHook(beforeStopReference, stopJobEvent.getJobId());

                    try {
                        taskCoordinator.onStopJobEvent(stopJobEvent);
                    } finally {
                        runHook(afterStopReference, stopJobEvent.getJobId());
                    }
                });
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
                "agentTool/v1", AgentSubflowLauncherIntTest::callSubflowAsAgentTool,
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

        void resumeJob(long jobId, Map<String, ?> data) {
            jobFacade.resumeJob(
                jobId,
                MapUtils.getRequiredLong(
                    jobService.getJob(jobId)
                        .getMetadata(),
                    MetadataConstants.TASK_EXECUTION_RESUME_ID),
                data);
        }

        List<String> getPublishedTaskErrors(long jobId) {
            return publishedTaskErrorEvents.stream()
                .map(TaskExecutionErrorEvent::getTaskExecution)
                .filter(taskExecution -> Objects.equals(jobId, taskExecution.getJobId()))
                .map(taskExecution -> String.valueOf(taskExecution.getError()))
                .toList();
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
