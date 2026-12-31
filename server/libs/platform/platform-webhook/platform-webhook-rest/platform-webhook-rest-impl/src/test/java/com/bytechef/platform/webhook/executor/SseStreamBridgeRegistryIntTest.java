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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.TaskCoordinator;
import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.ErrorEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskStartedApplicationEventListener;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.coordinator.task.completion.DefaultTaskCompletionHandler;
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
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.atlas.worker.TaskWorker;
import com.bytechef.atlas.worker.event.TaskExecutionEvent;
import com.bytechef.atlas.worker.message.route.TaskWorkerMessageRoute;
import com.bytechef.atlas.worker.task.handler.DefaultTaskHandlerResolver;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolverChain;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.broker.memory.MemoryMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.coordinator.event.listener.SseStreamApplicationEventListener;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.platform.worker.task.SuspendTaskExecutionPostOutputProcessor;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowLaunchListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowResumeListener;
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcher;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.subflow.event.listener.SubflowJobStatusEventListener;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SseStreamBridgeRegistryIntTest {

    private static final Map<String, Object> APPROVED = Map.of("approved", true);
    private static final String APPROVAL = """
        {"name": "%s", "type": "approval/v1"}""";
    private static final Duration AWAIT_TIMEOUT = Duration.ofSeconds(15);
    private static final Map<String, Object> FORM = Map.of(
        MetadataConstants.QUESTION_RESUME, true, MetadataConstants.APPROVAL_FORM_PARAMETERS,
        Map.of(
            "requestKind", "FORM", "inputs",
            List.of(Map.of("fieldName", "city", "fieldLabel", "City", "fieldType", 6, "required", true))));
    private static final String GATED_STEP = """
        {"name": "%s", "type": "gate/v1"}""";
    private static final Duration QUIET_PERIOD = Duration.ofSeconds(1);
    private static final String SIGNING_SECRET = "0123456789abcdef".repeat(4);
    private static final String SUBFLOW = """
        {"name": "%s", "type": "subflow/v1", "parameters": {"workflowUuid": "%s"}}""";
    private static final Duration WAIT_CHECK_DELAY = Duration.ofMillis(100);

    private final Set<Long> announcedJobIds = ConcurrentHashMap.newKeySet();
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private final Map<String, CountDownLatch> gates = new ConcurrentHashMap<>();
    private final Map<String, Long> jobIds = new ConcurrentHashMap<>();
    private final TaskFileStorage taskFileStorage = new TaskFileStorageImpl(new Base64FileStorageService());
    private final Map<String, String> workflowDefinitions = new ConcurrentHashMap<>();

    private ApprovalTokens approvalTokens;
    private JobFacade jobFacade;
    private JobService jobService;
    private AsyncMessageBroker messageBroker;
    private SuspendedJobResumer suspendedJobResumer;
    private TaskCoordinator taskCoordinator;

    @BeforeEach
    void beforeEach() {
        approvalTokens = new ApprovalTokensImpl(
            Clock.systemUTC(), SIGNING_SECRET, List.of(), Duration.ofHours(1), Duration.ofSeconds(30), false);
        messageBroker = new AsyncMessageBroker(new MockEnvironment());

        startEngine();

        putWorkflow("first", APPROVAL.formatted("firstApproval"), GATED_STEP.formatted("afterFirst"));
        putWorkflow("second", APPROVAL.formatted("secondApproval"));

        openGate("afterFirst");
    }

    @AfterEach
    void afterEach() {
        for (CountDownLatch gate : gates.values()) {
            gate.countDown();
        }
    }

    @Test
    void testTheTurnEndsWhenOnlyTheRequestOfAnotherCalledWorkflowIsLeft() {
        startCaller(SUBFLOW.formatted("callFirst", "first"), SUBFLOW.formatted("callSecond", "second"));

        RecordingBridge firstTurn = resume("first", APPROVED);

        firstTurn.awaitSuspended();

        assertThat(firstTurn.completed).isFalse();
        assertThat(getStatus("second")).isEqualTo(Job.Status.WAITING);

        RecordingBridge secondTurn = resume("second", APPROVED);

        secondTurn.awaitCompleted();

        assertThat(secondTurn.suspended).isFalse();
        assertThat(getStatus("caller")).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testTheTurnGoesOnWhileAnotherBranchStillRuns() {
        startCaller(
            SUBFLOW.formatted("callFirst", "first"), SUBFLOW.formatted("callSecond", "second"),
            GATED_STEP.formatted("slowBranch"));

        RecordingBridge firstTurn = resume("first", APPROVED);

        awaitStatus("first", Job.Status.COMPLETED);

        firstTurn.assertStaysOpen();

        openGate("slowBranch");

        firstTurn.awaitSuspended();

        assertThat(firstTurn.events).contains("output of slowBranch");
    }

    @Test
    void testTheTurnBringsTheAnswerWhenTheOtherRequestIsAnsweredWhileTheFirstResumes() {
        closeGate("afterFirst");

        startCaller(SUBFLOW.formatted("callFirst", "first"), SUBFLOW.formatted("callSecond", "second"));

        RecordingBridge firstTurn = resume("first", APPROVED);

        firstTurn.assertStaysOpen();

        resumeElsewhere("second", APPROVED);

        awaitStatus("second", Job.Status.COMPLETED);

        openGate("afterFirst");

        firstTurn.awaitCompleted();

        assertThat(firstTurn.suspended).isFalse();
    }

    @Test
    void testTheTurnEndsWhenAnAgentStillWaitsForItsOtherCalledWorkflow() {
        startStreamedRun("""
            {"name": "agent", "type": "agent/v1"}""");

        awaitWaitingForPerson("first");
        awaitWaitingForPerson("second");

        RecordingBridge firstTurn = resume("first", APPROVED);

        firstTurn.awaitSuspended();

        RecordingBridge secondTurn = resume("second", APPROVED);

        secondTurn.awaitCompleted();

        assertThat(secondTurn.suspended).isFalse();
    }

    @Test
    void testTheTurnEndsWhenTheCallerWasAnsweredBeforeTheCalledWorkflow() {
        startCallerWithItsOwnApproval();

        RecordingBridge callerTurn = resume("caller", APPROVED);

        callerTurn.awaitSuspended();

        RecordingBridge secondTurn = resume("second", APPROVED);

        secondTurn.awaitCompleted();
    }

    @Test
    void testTheTurnEndsWhenTheCalledWorkflowWasAnsweredBeforeTheCaller() {
        startCallerWithItsOwnApproval();

        RecordingBridge secondTurn = resume("second", APPROVED);

        secondTurn.awaitSuspended();

        RecordingBridge callerTurn = resume("caller", APPROVED);

        callerTurn.awaitCompleted();
    }

    @Test
    void testTheTurnGoesOnWhileTheResumedStepOfTheCallerStillRuns() {
        closeGate("resumed callerApproval");

        startCallerWithItsOwnApproval();

        RecordingBridge callerTurn = resume("caller", APPROVED);

        callerTurn.assertStaysOpen();

        openGate("resumed callerApproval");

        callerTurn.awaitSuspended();
    }

    @Test
    void testTheTurnEndsWhenOnlyTheRequestOfANestedCalledWorkflowIsLeft() {
        putWorkflow("middle", SUBFLOW.formatted("callSecond", "second"));

        startCaller(SUBFLOW.formatted("callFirst", "first"), SUBFLOW.formatted("callMiddle", "middle"));

        RecordingBridge firstTurn = resume("first", APPROVED);

        firstTurn.awaitSuspended();

        RecordingBridge secondTurn = resume("second", APPROVED);

        secondTurn.awaitCompleted();
    }

    @Test
    void testTheTurnEndsWhenOnlyAFormOfACalledWorkflowIsLeft() {
        putWorkflow("second", """
            {"name": "secondForm", "type": "form/v1"}""");

        startCaller(SUBFLOW.formatted("callFirst", "first"), SUBFLOW.formatted("callSecond", "second"));

        RecordingBridge firstTurn = resume("first", APPROVED);

        firstTurn.awaitSuspended();

        RecordingBridge secondTurn = resume("second", Map.of("city", "Zagreb"));

        secondTurn.awaitCompleted();
    }

    private void startCaller(String... parallelTasks) {
        startStreamedRun("""
            {"name": "parallel", "type": "parallel/v1", "parameters": {"tasks": [%s]}}""".formatted(
            String.join(",", parallelTasks)));

        awaitWaitingForPerson("first");
        awaitWaitingForPerson("second");
    }

    private void startCallerWithItsOwnApproval() {
        startStreamedRun("""
            {"name": "parallel", "type": "parallel/v1", "parameters": {"tasks": [%s, %s]}}""".formatted(
            SUBFLOW.formatted("callSecond", "second"), APPROVAL.formatted("callerApproval")));

        awaitWaitingForPerson("caller");
        awaitWaitingForPerson("second");
    }

    private void startStreamedRun(String task) {
        putWorkflow("caller", task);

        jobIds.put(
            "caller", jobFacade.createJob(
                new JobParametersDTO("caller", Map.of(), Map.of(MetadataConstants.STREAMED_EXECUTION, true))));
    }

    private RecordingBridge resume(String workflowId, Map<String, Object> data) {
        RecordingBridge recordingBridge = new RecordingBridge();

        JobResumeOutcome jobResumeOutcome = suspendedJobResumer.resumeStreaming(
            getSignedToken(workflowId), data, null, recordingBridge, registration -> {});

        assertThat(jobResumeOutcome).isEqualTo(JobResumeOutcome.OK);

        return recordingBridge;
    }

    private void resumeElsewhere(String workflowId, Map<String, Object> data) {
        assertThat(suspendedJobResumer.resume(getSignedToken(workflowId), data)).isEqualTo(JobResumeOutcome.OK);
    }

    private String getSignedToken(String workflowId) {
        Job job = jobService.getJob(jobIds.get(workflowId));

        String jobResumeId = MapUtils.getRequiredString(job.getMetadata(), MetadataConstants.JOB_RESUME_ID);

        return approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));
    }

    private Job.Status getStatus(String workflowId) {
        Job job = jobService.getJob(jobIds.get(workflowId));

        return job.getStatus();
    }

    private void awaitStatus(String workflowId, Job.Status status) {
        awaitCondition(
            workflowId + " to be " + status,
            () -> jobIds.containsKey(workflowId) && getStatus(workflowId) == status);
    }

    private void awaitWaitingForPerson(String workflowId) {
        awaitCondition(
            workflowId + " to wait for a person", () -> {
                Long jobId = jobIds.get(workflowId);

                if (jobId == null || !announcedJobIds.contains(jobId)) {
                    return false;
                }

                Job job = jobService.getJob(jobId);

                return JobSuspends.isAwaitingApproval(job) || JobSuspends.isAwaitingQuestion(job);
            });
    }

    private void awaitCondition(String description, BooleanSupplier condition) {
        Instant deadline = Instant.now()
            .plus(AWAIT_TIMEOUT);

        while (!condition.getAsBoolean()) {
            if (Instant.now()
                .isAfter(deadline)) {

                throw new AssertionError("Timed out waiting for " + description + ", errors: " + errors);
            }

            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
        }
    }

    private void closeGate(String name) {
        gates.put(name, new CountDownLatch(1));
    }

    private void openGate(String name) {
        CountDownLatch gate = getGate(name);

        gate.countDown();
    }

    private CountDownLatch getGate(String name) {
        return gates.computeIfAbsent(name, key -> new CountDownLatch(1));
    }

    private void passGate(String name) {
        CountDownLatch gate = getGate(name);

        try {
            assertThat(gate.await(AWAIT_TIMEOUT.toSeconds() * 2, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private void putWorkflow(String workflowId, String... tasks) {
        workflowDefinitions.put(workflowId, """
            {"label": "%s", "tasks": [%s]}""".formatted(workflowId, String.join(",", tasks)));
    }

    private void startEngine() {
        InMemoryTaskExecutionRepository taskExecutionRepository = new NonPersistentHandledFlagTaskExecutionRepository();
        Evaluator evaluator = SpelEvaluator.create();
        TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
        WorkflowService workflowService = mock(WorkflowService.class);

        when(workflowService.getWorkflow(anyString())).thenAnswer(invocation -> {
            String workflowId = invocation.getArgument(0);

            return new Workflow(workflowId, workflowDefinitions.get(workflowId), Workflow.Format.JSON);
        });

        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());
        CounterService counterService = new CounterServiceImpl(new InMemoryCounterRepository());
        ApplicationEventPublisher eventPublisher = this::publishEvent;

        jobService = new JobServiceImpl(
            new InMemoryJobRepository(
                taskExecutionRepository, JsonMapper.builder()
                    .build()));

        TaskExecutionService taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

        jobFacade = new JobFacadeImpl(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("approvalTokens", approvalTokens);

        JobResumeFacade jobResumeFacade = new JobResumeFacadeImpl(
            eventPublisher, beanFactory.getBeanProvider(ApprovalTokens.class), jobFacade, jobService,
            beanFactory.getBeanProvider(MeterRegistry.class), TransactionOperations.withoutTransaction(),
            taskExecutionService, taskStateFacade, mock(TempFileStorage.class));

        beanFactory.addBean("jobResumeFacade", jobResumeFacade);

        SseStreamBridgeRegistry sseStreamBridgeRegistry = new SseStreamBridgeRegistry(
            jobResumeFacade, jobService, messageBroker, taskExecutionService, WAIT_CHECK_DELAY);

        suspendedJobResumer = new SuspendedJobResumer(jobResumeFacade, sseStreamBridgeRegistry);

        ChildJobPrincipalFactory childJobPrincipalFactory = new StartingChildJobPrincipalFactory();
        SubflowResolver subflowResolver = (workflowUuid, triggerName, editorEnvironment) -> new SubflowResolver.Subflow(
            workflowUuid, triggerName);

        TaskHandlerResolverChain taskHandlerResolverChain = new TaskHandlerResolverChain();
        Map<String, TaskHandler<?>> taskHandlers = createTaskHandlers();

        taskHandlerResolverChain.setTaskHandlerResolvers(List.of(new DefaultTaskHandlerResolver(taskHandlers::get)));

        TaskWorker taskWorker = new TaskWorker(
            null, evaluator, eventPublisher, new SimpleAsyncTaskExecutor(), taskHandlerResolverChain, taskFileStorage,
            List.of(new SuspendTaskExecutionPostOutputProcessor(null)));

        TaskDispatcherChain taskDispatcherChain = new TaskDispatcherChain();

        taskDispatcherChain.setTaskDispatcherResolvers(
            List.of(
                new ParallelTaskDispatcher(
                    contextService, counterService, eventPublisher, taskDispatcherChain, taskExecutionService,
                    taskFileStorage),
                new SubflowTaskDispatcher(childJobPrincipalFactory, jobService, subflowResolver),
                new ControlTaskDispatcher(eventPublisher),
                new DefaultTaskDispatcher(
                    eventPublisher,
                    List.of(
                        new SuspendTaskDispatcherPreSendProcessor(
                            eventPublisher, jobService, taskStateFacade, null)))));

        JobExecutor jobExecutor = new JobExecutor(
            contextService, evaluator, eventPublisher, jobService, taskDispatcherChain, taskExecutionService,
            taskFileStorage, workflowService);

        TaskCompletionHandlerChain taskCompletionHandlerChain = new TaskCompletionHandlerChain();

        taskCompletionHandlerChain.setTaskCompletionHandlers(
            List.of(
                new SuspendTaskCompletionHandler(
                    contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage,
                    taskStateFacade),
                new ParallelTaskCompletionHandler(counterService, taskCompletionHandlerChain, taskExecutionService),
                new DefaultTaskCompletionHandler(
                    contextService, jobExecutor, jobService, taskExecutionService, taskFileStorage,
                    workflowService)));

        List<ApplicationEventListener> applicationEventListeners = List.of(
            new AgentSubflowLaunchListener(
                eventPublisher, childJobPrincipalFactory, jobFacade, beanFactory.getBeanProvider(JobResumeFacade.class),
                jobService, 3, taskExecutionService, taskFileStorage, taskStateFacade),
            new AgentSubflowResumeListener(
                eventPublisher, jobFacade, jobService, taskExecutionService, taskFileStorage),
            new SubflowJobStatusEventListener(
                evaluator, eventPublisher, jobService, taskExecutionService, taskFileStorage),
            new TaskStartedApplicationEventListener(taskExecutionService, taskDispatcherChain, jobService),
            new SseStreamApplicationEventListener(jobService, messageBroker, taskExecutionService, taskFileStorage));

        taskCoordinator = new TaskCoordinator(
            applicationEventListeners, List.of(), eventPublisher, jobExecutor, jobService, taskCompletionHandlerChain,
            taskDispatcherChain, taskExecutionService);

        receive(
            TaskWorkerMessageRoute.TASK_EXECUTION_EVENTS,
            event -> taskWorker.onTaskExecutionEvent((TaskExecutionEvent) event));
        receive(
            TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
            event -> taskCoordinator.onApplicationEvent((ApplicationEvent) event));
        receive(
            TaskCoordinatorMessageRoute.ERROR_EVENTS,
            event -> errors.add(String.valueOf(((ErrorEvent) event).getError())));
        receive(
            TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
            event -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) event));
        receive(
            TaskCoordinatorMessageRoute.JOB_START_EVENTS,
            event -> taskCoordinator.onStartJobEvent((StartJobEvent) event));
        receive(
            TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
            event -> taskCoordinator.onTaskExecutionCompleteEvent((TaskExecutionCompleteEvent) event));
        receive(
            SseStreamMessageRoute.SSE_STREAM_EVENTS,
            event -> {
                SseStreamEvent sseStreamEvent = (SseStreamEvent) event;

                sseStreamBridgeRegistry.onSseStreamEvent(sseStreamEvent);

                if ("WAITING".equals(sseStreamEvent.getPayload())) {
                    announcedJobIds.add(sseStreamEvent.getJobId());
                }
            });
    }

    private Map<String, TaskHandler<?>> createTaskHandlers() {
        return Map.of(
            "agent/v1", SseStreamBridgeRegistryIntTest::callWorkflows,
            "approval/v1", taskExecution -> suspendFor(Map.of(MetadataConstants.APPROVAL_RESUME, true), taskExecution),
            "form/v1", taskExecution -> suspendFor(FORM, taskExecution),
            "gate/v1", taskExecution -> {
                passGate(taskExecution.getName());

                String output = "output of " + taskExecution.getName();

                SseStreamEvent sseStreamEvent = new SseStreamEvent(
                    jobIds.get("caller"), SseStreamEvent.EVENT_TYPE_DATA, output);

                publishEvent(sseStreamEvent);

                return output;
            });
    }

    private static Object callWorkflows(TaskExecution taskExecution) {
        Object resumeData = getResumeData(taskExecution);

        if (resumeData != null) {
            return resumeData;
        }

        List<PendingSubflowRequest> pendingSubflowRequests = List.of(
            new PendingSubflowRequest("request-1", "first", "newWorkflowCall", Map.of()),
            new PendingSubflowRequest("request-2", "second", "newWorkflowCall", Map.of()));

        return new ActionContext.Suspend(
            Map.of(
                MetadataConstants.SUBFLOW_RESUME, true, SubflowRequestConstants.PENDING_SUBFLOWS,
                pendingSubflowRequests, ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("request-1", "request-2")),
            null);
    }

    private Object suspendFor(Map<String, Object> suspendParameters, TaskExecution taskExecution) {
        Object resumeData = getResumeData(taskExecution);

        if (resumeData == null) {
            return new ActionContext.Suspend(suspendParameters, null);
        }

        String gateName = "resumed " + taskExecution.getName();

        if (gates.containsKey(gateName)) {
            passGate(gateName);
        }

        return resumeData;
    }

    private static @Nullable Object getResumeData(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        return metadata.get(MetadataConstants.RESUME_DATA);
    }

    private void publishEvent(Object event) {
        if (event instanceof MessageEvent<?> messageEvent) {
            messageEvent.putMetadata(TenantContext.CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(messageEvent.getRoute(), messageEvent);
        }
    }

    private void receive(MessageRoute messageRoute, MemoryMessageBroker.Receiver receiver) {
        messageBroker.receive(messageRoute, message -> {
            String tenantId = (String) ((MessageEvent<?>) message).getMetadata(TenantContext.CURRENT_TENANT_ID);

            TenantContext.runWithTenantId(Objects.requireNonNull(tenantId), () -> receiver.receive(message));
        });
    }

    private final class RecordingBridge implements SseStreamBridge {

        private volatile boolean completed;
        private final List<Object> events = new CopyOnWriteArrayList<>();
        private volatile @Nullable String failure;
        private volatile boolean suspended;

        @Override
        public void onEvent(Object payload) {
            events.add(payload);
        }

        @Override
        public void onComplete() {
            completed = true;
        }

        @Override
        public void onSuspend() {
            suspended = true;
        }

        @Override
        public void onError(Throwable throwable) {
            failure = String.valueOf(throwable);
        }

        private void assertStaysOpen() {
            LockSupport.parkNanos(QUIET_PERIOD.toNanos());

            assertThat(completed).isFalse();
            assertThat(failure).isNull();
            assertThat(suspended).isFalse();
        }

        private void awaitCompleted() {
            awaitCondition("the answer of the turn", () -> completed);
        }

        private void awaitSuspended() {
            awaitCondition("the end of the turn", () -> suspended);
        }
    }

    private final class StartingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            return createJob(jobParametersDTO);
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            return createJob(jobParametersDTO);
        }

        private long createJob(JobParametersDTO jobParametersDTO) {
            long jobId = jobFacade.createJob(jobParametersDTO);

            jobIds.put(jobParametersDTO.getWorkflowId(), jobId);

            return jobId;
        }
    }
}
