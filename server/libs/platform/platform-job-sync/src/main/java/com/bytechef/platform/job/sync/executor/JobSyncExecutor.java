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

package com.bytechef.platform.job.sync.executor;

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.domain.Task;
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
import com.bytechef.atlas.coordinator.event.TaskStartedApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskExecutionErrorEventListener;
import com.bytechef.atlas.coordinator.event.listener.TaskStartedApplicationEventListener;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.atlas.coordinator.task.UnfinishedTaskExecutionCanceller;
import com.bytechef.atlas.coordinator.task.completion.DefaultTaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerChain;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.ControlTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.DefaultTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.StoppedJobTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherChain;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolver;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.TaskWorker;
import com.bytechef.atlas.worker.event.CancelControlTaskEvent;
import com.bytechef.atlas.worker.event.TaskExecutionEvent;
import com.bytechef.atlas.worker.message.route.TaskWorkerMessageRoute;
import com.bytechef.atlas.worker.task.handler.DefaultTaskHandlerResolver;
import com.bytechef.atlas.worker.task.handler.TaskDispatcherAdapterFactory;
import com.bytechef.atlas.worker.task.handler.TaskDispatcherAdapterTaskHandlerResolver;
import com.bytechef.atlas.worker.task.handler.TaskExecutionPostOutputProcessor;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolverChain;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ExecutionException;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.broker.memory.MemoryMessageBroker;
import com.bytechef.message.broker.memory.MemoryMessageBroker.Receiver;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.message.route.MessageRoute;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.worker.task.CallableResponseTaskExecutionPostOutputProcessor;
import com.bytechef.platform.worker.task.ClusterElementCallsTaskExecutionPostOutputProcessor;
import com.bytechef.platform.worker.task.SuspendTaskExecutionPostOutputProcessor;
import com.bytechef.platform.worker.task.WebhookResponseTaskExecutionPostOutputProcessor;
import com.bytechef.platform.workflow.execution.JobExecutionErrors;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.exception.JobErrorType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.stream.Stream;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
public class JobSyncExecutor {

    private static final Logger log = LoggerFactory.getLogger(JobSyncExecutor.class);

    private static final int MAX_FAIL_UNFINISHED_JOB_ATTEMPTS = 3;
    private static final int MAX_STOP_JOB_ATTEMPTS = 3;
    private static final int NO_TIMEOUT = -1;
    private static final Duration STOP_GRACE = Duration.ofSeconds(10);
    private static final Duration SUSPENDED_EVENT_DELIVERY_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration TASK_STARTED_DELIVERY_TIMEOUT = Duration.ofSeconds(10);
    private static final int UNLIMITED_TASK_EXECUTIONS = -1;

    private final ContextService contextService;
    private final ApplicationEventPublisher coordinatorEventPublisher;
    private final Cache<String, CopyOnWriteArrayList<Consumer<ErrorEvent>>> errorListeners = createCache();
    private final Map<String, CountDownLatch> jobCompletionLatches = new ConcurrentHashMap<>();
    private final JobFacade jobFacade;
    private final JobFacadeFactory jobFacadeFactory;
    private final Cache<String, RuntimeException> jobFailures = Caffeine.newBuilder()
        .expireAfterWrite(10, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build();
    private final JobService jobService;
    private final Cache<String, CopyOnWriteArrayList<Consumer<JobStatusApplicationEvent>>> jobStatusListeners =
        createCache();
    private final Cache<String, CopyOnWriteArrayList<Consumer<TaskExecutionCompleteEvent>>> taskExecutionCompleteListeners =
        createCache();
    private final Map<String, Long> pausedChildJobIds = new HashMap<>();
    private final Map<String, PendingTaskStartedEvents> pendingTaskStartedEvents = new ConcurrentHashMap<>();
    private final Map<String, CountDownLatch> jobStopLatches = new ConcurrentHashMap<>();
    private final ReentrantLock stopLock = new ReentrantLock();
    private final Cache<String, Boolean> stopRequests = Caffeine.newBuilder()
        .expireAfterWrite(10, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build();
    private final Cache<String, CountDownLatch> suspendedEventLatches = Caffeine.newBuilder()
        .expireAfterAccess(10, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build();
    private final TaskCoordinator taskCoordinator;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final Cache<String, CopyOnWriteArrayList<Consumer<TaskStartedApplicationEvent>>> taskStartedListeners =
        createCache();
    private final Cache<String, CopyOnWriteArrayList<com.bytechef.platform.job.sync.SseStreamBridge>> sseStreamBridges =
        createCache();
    private final long timeout;
    private final UnfinishedTaskExecutionCanceller unfinishedTaskExecutionCanceller;
    private final WorkflowService workflowService;

    public JobSyncExecutor(
        ContextService contextService, Evaluator evaluator, JobFacadeFactory jobFacadeFactory, JobService jobService,
        int maxTaskExecutions,
        MemoryMessageBroker memoryMessageBroker,
        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors, TaskExecutionService taskExecutionService,
        TaskExecutor taskExecutor, TaskHandlerRegistry taskHandlerRegistry, TaskFileStorage taskFileStorage,
        long timeout, WorkflowService workflowService) {

        this(
            contextService, evaluator, event -> {}, jobFacadeFactory, jobService, maxTaskExecutions,
            memoryMessageBroker, List.of(),
            List.of(), List.of(), taskDispatcherPreSendProcessors, List.of(), taskExecutionService, taskExecutor,
            taskHandlerRegistry, taskFileStorage, timeout, workflowService);
    }

    @SuppressFBWarnings("EI")
    public JobSyncExecutor(
        ContextService contextService, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        JobFacadeFactory jobFacadeFactory, JobService jobService, int maxTaskExecutions,
        MemoryMessageBroker memoryMessageBroker,
        List<ApplicationEventListener> coordinatorApplicationEventListeners,
        List<TaskCompletionHandlerFactory> taskCompletionHandlerFactories,
        List<TaskDispatcherAdapterFactory> taskDispatcherAdapterFactories,
        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors,
        List<TaskDispatcherResolverFactory> taskDispatcherResolverFactories, TaskExecutionService taskExecutionService,
        TaskExecutor taskExecutor, TaskHandlerRegistry taskHandlerRegistry, TaskFileStorage taskFileStorage,
        long timeout, WorkflowService workflowService) {

        this.contextService = contextService;

        this.coordinatorEventPublisher = createCoordinatorEventPublisher(
            createEventPublisher(eventPublisher, memoryMessageBroker));

        this.jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, jobService, taskExecutionService, taskFileStorage,
            workflowService);

        this.jobFacadeFactory = jobFacadeFactory;
        this.jobService = jobService;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.timeout = timeout;
        this.workflowService = workflowService;

        TaskHandlerResolverChain taskHandlerResolverChain = new TaskHandlerResolverChain();

        taskHandlerResolverChain.setTaskHandlerResolvers(
            List.of(
                new TaskDispatcherAdapterTaskHandlerResolver(taskDispatcherAdapterFactories, taskHandlerResolverChain),
                new DefaultTaskHandlerResolver(taskHandlerRegistry)));

        JobSyncAsyncTaskExecutor jobSyncAsyncTaskExecutor = new JobSyncAsyncTaskExecutor(
            coordinatorEventPublisher, taskExecutor, maxTaskExecutions);

        TaskWorker taskWorker = new TaskWorker(
            null, evaluator, coordinatorEventPublisher, jobSyncAsyncTaskExecutor, taskHandlerResolverChain,
            taskFileStorage, createTaskExecutionPostOutputProcessors(sseStreamBridges));

        receive(
            memoryMessageBroker, TaskWorkerMessageRoute.CONTROL_EVENTS, event -> {
                CancelControlTaskEvent cancelControlTaskEvent = (CancelControlTaskEvent) event;

                taskWorker.onCancelControlTaskEvent(cancelControlTaskEvent);
            });
        receive(
            memoryMessageBroker, TaskWorkerMessageRoute.TASK_EXECUTION_EVENTS, event -> handleWorkerTaskExecutionEvent(
                (TaskExecutionEvent) event, maxTaskExecutions, jobSyncAsyncTaskExecutor, taskWorker));

        TaskDispatcherChain taskDispatcherChain = new TaskDispatcherChain();

        taskDispatcherChain.setTaskDispatcherResolvers(
            CollectionUtils.concat(
                Stream.concat(
                    Stream.of(new StoppedJobTaskDispatcher(jobService, taskExecutionService)),
                    getTaskDispatcherResolverStream(taskDispatcherResolverFactories, taskDispatcherChain)),
                Stream.of(
                    new ControlTaskDispatcher(createEventPublisher(eventPublisher, memoryMessageBroker)),
                    new DefaultTaskDispatcher(
                        createEventPublisher(eventPublisher, memoryMessageBroker), taskDispatcherPreSendProcessors))));

        TaskExecutionErrorEventListener taskExecutionErrorEventListener = new TaskExecutionErrorEventListener(
            coordinatorEventPublisher, contextService, jobService, taskDispatcherChain, taskExecutionService,
            taskFileStorage);

        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.ERROR_EVENTS,
            event -> handleCoordinatorErrorEvent((ErrorEvent) event, taskExecutionErrorEventListener));

        JobExecutor jobExecutor = new JobExecutor(
            contextService, evaluator, coordinatorEventPublisher, jobService, taskDispatcherChain, taskExecutionService,
            taskFileStorage, workflowService);

        DefaultTaskCompletionHandler defaultTaskCompletionHandler = new DefaultTaskCompletionHandler(
            contextService, jobExecutor, jobService, taskExecutionService, taskFileStorage, workflowService);

        TaskCompletionHandlerChain taskCompletionHandlerChain = new TaskCompletionHandlerChain();

        taskCompletionHandlerChain.setTaskCompletionHandlers(
            CollectionUtils.concat(
                taskCompletionHandlerFactories.stream()
                    .map(taskCompletionHandlerFactory -> taskCompletionHandlerFactory.createTaskCompletionHandler(
                        taskCompletionHandlerChain, taskDispatcherChain)),
                Stream.of(defaultTaskCompletionHandler)));

        this.taskCoordinator = new TaskCoordinator(
            getCoordinatorApplicationEventListeners(
                coordinatorApplicationEventListeners, taskExecutionService, jobService, taskDispatcherChain),
            List.of(), coordinatorEventPublisher, jobExecutor, jobService, taskCompletionHandlerChain,
            taskDispatcherChain, taskExecutionService);
        this.unfinishedTaskExecutionCanceller = new UnfinishedTaskExecutionCanceller(
            taskDispatcherChain, taskExecutionService);

        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
            event -> handleCoordinatorApplicationEvent(event, jobSyncAsyncTaskExecutor, taskCoordinator));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
            event -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) event));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_START_EVENTS,
            event -> handleCoordinatorJobStartEvent((StartJobEvent) event, taskCoordinator));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
            event -> handleCoordinatorJobStopEvent((StopJobEvent) event));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
            event -> handleCoordinatorTaskExecutionCompleteEvent((TaskExecutionCompleteEvent) event, taskCoordinator));
    }

    public AutoCloseable addErrorListener(long jobId, Consumer<ErrorEvent> listener) {
        errorListeners.get(getKey(jobId), k -> new CopyOnWriteArrayList<>())
            .add(listener);

        return () -> {
            var errorListeners = this.errorListeners.getIfPresent(getKey(jobId));

            if (errorListeners != null) {
                errorListeners.remove(listener);
            }
        };
    }

    public AutoCloseable addJobStatusListener(long jobId, Consumer<JobStatusApplicationEvent> listener) {
        jobStatusListeners.get(getKey(jobId), k -> new CopyOnWriteArrayList<>())
            .add(listener);

        return () -> {
            var jobStatusListeners = this.jobStatusListeners.getIfPresent(getKey(jobId));

            if (jobStatusListeners != null) {
                jobStatusListeners.remove(listener);
            }
        };
    }

    public AutoCloseable addTaskExecutionCompleteListener(long jobId, Consumer<TaskExecutionCompleteEvent> listener) {
        taskExecutionCompleteListeners
            .get(getKey(jobId), k -> new CopyOnWriteArrayList<>())
            .add(listener);

        return () -> {
            var taskExecutionCompleteListeners = this.taskExecutionCompleteListeners.getIfPresent(getKey(jobId));

            if (taskExecutionCompleteListeners != null) {
                taskExecutionCompleteListeners.remove(listener);
            }
        };
    }

    public AutoCloseable addTaskStartedListener(long jobId, Consumer<TaskStartedApplicationEvent> listener) {
        taskStartedListeners.get(getKey(jobId), k -> new CopyOnWriteArrayList<>())
            .add(listener);

        return () -> {
            var taskStartedListeners = this.taskStartedListeners.getIfPresent(getKey(jobId));

            if (taskStartedListeners != null) {
                taskStartedListeners.remove(listener);
            }
        };
    }

    public AutoCloseable addSseStreamBridge(long jobId, com.bytechef.platform.job.sync.SseStreamBridge bridge) {
        String key = getKey(jobId);

        sseStreamBridges.get(key, k -> new CopyOnWriteArrayList<>())
            .add(bridge);

        return () -> {
            var sseStreamBridges = this.sseStreamBridges.getIfPresent(key);

            if (sseStreamBridges != null) {
                sseStreamBridges.remove(bridge);
            }
        };
    }

    public Job awaitJob(long jobId, boolean checkForError) {
        boolean interrupted = waitForJobCompletion(jobId, null);

        return getFinishedJob(jobId, checkForError, interrupted);
    }

    public Job awaitJob(
        long jobId, boolean checkForError, Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback) {

        return awaitJob(jobId, checkForError, taskExecutionCompleteCallback, null);
    }

    public Job awaitJob(
        long jobId, boolean checkForError, Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback,
        @Nullable Duration timeout) {

        AutoCloseable listenerHandle = addTaskExecutionCompleteListener(jobId, taskExecutionCompleteCallback);

        boolean interrupted;

        try {
            interrupted = waitForJobCompletion(jobId, timeout);
        } finally {
            try {
                listenerHandle.close();
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace(exception.getMessage(), exception);
                }
            }
        }

        return getFinishedJob(jobId, checkForError, interrupted);
    }

    public AwaitedJob awaitJobStoppingOnTimeout(
        long jobId, Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback, @Nullable Duration timeout) {

        AutoCloseable listenerHandle = addTaskExecutionCompleteListener(jobId, taskExecutionCompleteCallback);

        long timeLimitMillis = getTimeoutMillis(timeout);

        Job job;
        JobWaitOutcome jobWaitOutcome;
        Job pausedChildJob;

        try {
            long deadline = getDeadline(timeLimitMillis);

            do {
                jobWaitOutcome = waitForJobCompletion(jobId, timeLimitMillis, deadline, true);

                job = getFinishedJob(jobId, false, jobWaitOutcome.interrupted());

                Optional<Job> pausedChildJobOptional = claimPausedChildJob(job);

                pausedChildJob = pausedChildJobOptional.orElse(null);
            } while (pausedChildJob == null && isPausable(job) && !isEnded(job) && !jobWaitOutcome.interrupted() &&
                !jobWaitOutcome.timedOut());
        } finally {
            try {
                listenerHandle.close();
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace(exception.getMessage(), exception);
                }
            }
        }

        return new AwaitedJob(
            job, jobWaitOutcome.timedOut(), timeLimitMillis == NO_TIMEOUT ? null : Duration.ofMillis(timeLimitMillis),
            pausedChildJob);
    }

    public void deleteJob(long jobId) {
        releasePausedChildJob(jobId);
        stopCalledWorkflowsBeforeDelete(jobId);

        try {
            jobService.fetchJob(jobId)
                .ifPresent(this::stopCalledWorkflows);
        } finally {
            jobFacade.deleteJob(jobId);
        }
    }

    public Job execute(JobParametersDTO jobParametersDTO, boolean checkForError) {
        return execute(jobParametersDTO, jobFacade, checkForError);
    }

    public Job execute(
        JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction, boolean checkForError,
        Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback) {

        return execute(jobParametersDTO, jobFactoryFunction, checkForError, taskExecutionCompleteCallback, null);
    }

    public Job execute(
        JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction, boolean checkForError,
        Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback, @Nullable Duration timeout) {

        JobFacade jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, new JobServiceWrapper(jobFactoryFunction),
            taskExecutionService, taskFileStorage, workflowService);

        long jobId = jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));

        return awaitJob(jobId, checkForError, taskExecutionCompleteCallback, timeout);
    }

    public long startJob(JobParametersDTO jobParametersDTO) {
        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));
    }

    public long startJobWithJobCreatedCallback(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback) {
        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO), jobCreatedCallback);
    }

    public long startJob(JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction) {
        JobFacade jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, new JobServiceWrapper(jobFactoryFunction),
            taskExecutionService, taskFileStorage, workflowService);

        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));
    }

    public boolean resumeJob(long jobId, Map<String, ?> data) {
        Job job = jobService.getJob(jobId);

        fetchTestRunRootJobId(jobId).ifPresent(this::releasePausedChildJob);

        if (!jobService.tryClaimResume(job)) {
            return false;
        }

        coordinatorEventPublisher.publishEvent(ResumeJobEvent.ofStartedJob(jobId, null, data));

        return true;
    }

    public void stopJob(long jobId) {
        coordinatorEventPublisher.publishEvent(new StopJobEvent(jobId));
    }

    public void stopJobNow(long jobId) {
        stopUnfinishedJob(jobId);
    }

    private static JobParametersDTO withSyncExecutionMetadata(JobParametersDTO jobParametersDTO) {
        Map<String, Object> metadata = new HashMap<>(jobParametersDTO.getMetadata());

        metadata.put(MetadataConstants.SYNC_EXECUTION, true);

        return new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), jobParametersDTO.getParentTaskExecutionId(), jobParametersDTO.getInputs(),
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(), metadata);
    }

    private ApplicationEventPublisher createCoordinatorEventPublisher(ApplicationEventPublisher eventPublisher) {
        return event -> {
            if (!(event instanceof TaskStartedApplicationEvent taskStartedEvent) ||
                taskStartedEvent.getJobId() == null) {

                eventPublisher.publishEvent(event);

                return;
            }

            String key = getKey(taskStartedEvent.getJobId());

            pendingTaskStartedEvents.compute(key, (pendingKey, pendingEvents) -> {
                PendingTaskStartedEvents currentPendingEvents =
                    pendingEvents == null ? new PendingTaskStartedEvents() : pendingEvents;

                currentPendingEvents.increment();

                return currentPendingEvents;
            });

            try {
                eventPublisher.publishEvent(event);
            } catch (RuntimeException runtimeException) {
                completeTaskStartedEvent(taskStartedEvent);

                throw runtimeException;
            }
        };
    }

    private static ApplicationEventPublisher createEventPublisher(
        ApplicationEventPublisher eventPublisher, MessageBroker messageBroker) {

        return event -> {
            if (!(event instanceof MessageEvent<?> messageEvent)) {
                eventPublisher.publishEvent(event);

                return;
            }

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(messageEvent.getRoute(), messageEvent);
        };
    }

    private Job execute(JobParametersDTO jobParametersDTO, JobFacade jobFacade, boolean checkForError) {
        long jobId = jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));

        boolean interrupted = waitForJobCompletion(jobId, null);

        return getFinishedJob(jobId, checkForError, interrupted);
    }

    private Job getFinishedJob(long jobId, boolean checkForError, boolean interrupted) {
        boolean suspendedEventInterrupted = false;

        try {
            Job job = jobService.getJob(jobId);

            if (isPausedPausableRun(job)) {
                suspendedEventInterrupted = awaitSuspendedEvent(jobId);

                job = jobService.getJob(jobId);
            }

            if (checkForError) {
                checkForError(job);

                if (interrupted && job.getStatus() == Job.Status.STOPPED) {
                    throw new ExecutionException(getInterruptedMessage(jobId), JobErrorType.JOB_NOT_COMPLETED);
                }
            }

            return job;
        } finally {
            if (interrupted || suspendedEventInterrupted) {
                Thread.currentThread()
                    .interrupt();
            }
        }
    }

    private void awaitPendingTaskStartedEvents(long jobId) {
        PendingTaskStartedEvents pendingEvents = pendingTaskStartedEvents.get(getKey(jobId));

        if (pendingEvents == null) {
            return;
        }

        try {
            if (!pendingEvents.awaitDelivered(TASK_STARTED_DELIVERY_TIMEOUT)) {
                log.warn(
                    "Task started events of job {} were not delivered within {}", jobId,
                    TASK_STARTED_DELIVERY_TIMEOUT);
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();
        }
    }

    private void completeTaskStartedEvent(TaskStartedApplicationEvent taskStartedEvent) {
        Long jobId = taskStartedEvent.getJobId();

        if (jobId == null) {
            return;
        }

        pendingTaskStartedEvents.computeIfPresent(
            getKey(jobId), (pendingKey, pendingEvents) -> pendingEvents.decrement() ? null : pendingEvents);
    }

    private void handleCoordinatorApplicationEvent(
        Object event, JobSyncAsyncTaskExecutor jobSyncAsyncTaskExecutor, TaskCoordinator taskCoordinator) {

        if (event instanceof TaskStartedApplicationEvent taskStartedEvent) {
            try {
                handleCoordinatorTaskStartedEvent(taskStartedEvent, taskCoordinator);
            } finally {
                completeTaskStartedEvent(taskStartedEvent);
            }

            return;
        }

        if (isWaitThatCannotEndHere(event)) {
            stopUnfinishedJob(((JobStatusApplicationEvent) event).getJobId());

            return;
        }

        boolean subflowSuspended = isSubflowSuspended(event);

        stopRunOfEndedPausedJob(event);

        if (!isStoppedAndDeleted(event)) {
            taskCoordinator.onApplicationEvent((ApplicationEvent) event);
        }

        if (event instanceof JobStatusApplicationEvent jobStatusEvent &&
            jobStatusEvent.getStatus() == Job.Status.FAILED) {

            stopFailedJob(jobStatusEvent.getJobId());
        }

        if (subflowSuspended) {
            return;
        }

        if (event instanceof JobStatusApplicationEvent jobStatusEvent) {
            long jobId = jobStatusEvent.getJobId();

            Job.Status status = jobStatusEvent.getStatus();

            boolean ended = isTerminal(status) || jobStatusEvent.isSuspended();

            if (ended) {
                awaitPendingTaskStartedEvents(jobId);
            }

            notifyJobStatusListeners(jobId, jobStatusEvent);

            if (ended) {
                jobSyncAsyncTaskExecutor.clearCounter(jobId);

                invalidateListeners(jobId);

                releaseLatches(jobId);

                if (jobStatusEvent.isSuspended()) {
                    releaseTestRunRootJob(jobId);

                    CountDownLatch suspendedEventLatch = getSuspendedEventLatch(jobId);

                    suspendedEventLatch.countDown();
                }
            }
        }
    }

    /**
     * Only a pausable test run is resumed here, and only from a suspend. Any other run that waits would never end.
     */
    private boolean isWaitThatCannotEndHere(Object event) {
        if (!(event instanceof JobStatusApplicationEvent jobStatusEvent) || !jobStatusEvent.isSuspended()) {
            return false;
        }

        return jobService.fetchJob(jobStatusEvent.getJobId())
            .filter(SuspendedJobs::isSuspended)
            .filter(job -> !isPausable(job) || !JobSuspends.isWaitingOnSuspend(job))
            .isPresent();
    }

    private boolean isSubflowSuspended(Object event) {
        if (!(event instanceof JobStatusApplicationEvent jobStatusEvent) || !jobStatusEvent.isSuspended()) {
            return false;
        }

        return jobService.fetchJob(jobStatusEvent.getJobId())
            .filter(job -> isPausable(job) && JobSuspends.isSuspendedForSubflow(job))
            .isPresent();
    }

    private void stopRunOfEndedPausedJob(Object event) {
        if (!(event instanceof JobStatusApplicationEvent jobStatusEvent) ||
            !isTerminal(jobStatusEvent.getStatus())) {

            return;
        }

        long jobId = jobStatusEvent.getJobId();

        Optional<Long> rootJobIdOptional = fetchTestRunRootJobId(jobId);

        if (rootJobIdOptional.isEmpty() || !isCalledByAgent(jobId)) {
            return;
        }

        long rootJobId = rootJobIdOptional.get();

        Long pausedChildJobId = getPausedChildJobId(rootJobId);

        if (pausedChildJobId != null && isSameOrCaller(jobId, pausedChildJobId)) {
            log.info(
                "Stopping test run {}: job {}, which its agent called, ended as {} while an approval or question of it "
                    +
                    "was open",
                rootJobId, jobId, jobStatusEvent.getStatus());

            releasePausedChildJob(rootJobId);

            stopUnfinishedJob(rootJobId);
        }
    }

    private boolean isCalledByAgent(long jobId) {
        return jobService.fetchJob(jobId)
            .flatMap(job -> AgentSubflowLink.fromMetadata(job.getMetadata()))
            .isPresent();
    }

    private boolean isSameOrCaller(long callerJobId, long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        while (jobOptional.isPresent()) {
            Job job = jobOptional.get();

            if (Objects.equals(job.getId(), callerJobId)) {
                return true;
            }

            jobOptional = job.getParentTaskExecutionId() == null ? Optional.empty() : fetchCallerJob(job);
        }

        return false;
    }

    private Optional<Job> claimPausedChildJob(Job job) {
        Optional<Job> pausedChildJobOptional = fetchDeliveredPausedChildJob(job);

        if (pausedChildJobOptional.isEmpty()) {
            return Optional.empty();
        }

        Job pausedChildJob = pausedChildJobOptional.get();

        long pausedChildJobId = Validate.notNull(pausedChildJob.getId(), "id");

        synchronized (pausedChildJobIds) {
            Optional<Job> stillPausedChildJobOptional = jobService.fetchJob(pausedChildJobId)
                .filter(JobSyncExecutor::isPausedPausableRun);

            if (stillPausedChildJobOptional.isPresent()) {
                pausedChildJobIds.put(getKey(Validate.notNull(job.getId(), "id")), pausedChildJobId);
            }

            return stillPausedChildJobOptional;
        }
    }

    private @Nullable Long getPausedChildJobId(long rootJobId) {
        synchronized (pausedChildJobIds) {
            return pausedChildJobIds.get(getKey(rootJobId));
        }
    }

    private void releasePausedChildJob(long rootJobId) {
        synchronized (pausedChildJobIds) {
            pausedChildJobIds.remove(getKey(rootJobId));
        }
    }

    private boolean isStoppedAndDeleted(Object event) {
        if (!(event instanceof JobStatusApplicationEvent jobStatusEvent) ||
            (jobStatusEvent.getStatus() != Job.Status.STOPPED &&
                jobStatusEvent.getStatus() != Job.Status.CANCELLED && !jobStatusEvent.isSuspended())) {

            return false;
        }

        Optional<Job> jobOptional = jobService.fetchJob(jobStatusEvent.getJobId());

        return jobOptional.isEmpty();
    }

    private void releaseLatches(long jobId) {
        releaseLatch(jobCompletionLatches, jobId);
        releaseLatch(jobStopLatches, jobId);
    }

    private static void releaseLatch(Map<String, CountDownLatch> latches, long jobId) {
        CountDownLatch latch = latches.get(getKey(jobId));

        if (latch != null) {
            latch.countDown();
        }
    }

    private Optional<Long> fetchTestRunRootJobId(long jobId) {
        return jobService.fetchJob(jobId)
            .map(job -> job.getMetadata(MetadataConstants.TEST_RUN_ROOT_JOB_ID))
            .filter(Number.class::isInstance)
            .map(rootJobId -> ((Number) rootJobId).longValue());
    }

    private void releaseTestRunRootJob(long jobId) {
        fetchTestRunRootJobId(jobId).ifPresent(rootJobId -> releaseLatch(jobCompletionLatches, rootJobId));
    }

    private void handleCoordinatorTaskStartedEvent(
        TaskStartedApplicationEvent taskStartedEvent, TaskCoordinator taskCoordinator) {

        long taskExecutionId = taskStartedEvent.getTaskExecutionId();

        Optional<Job> jobOptional = jobService.fetchTaskExecutionJob(taskExecutionId);

        if (jobOptional.isEmpty()) {
            if (log.isDebugEnabled()) {
                log.debug("Skipping task started event for deleted task execution: {}", taskExecutionId);
            }

            return;
        }

        Job taskStartedJob = jobOptional.get();

        taskCoordinator.onApplicationEvent(taskStartedEvent);

        notifyTaskStartedListeners(Validate.notNull(taskStartedJob.getId(), "id"), taskStartedEvent);
    }

    private boolean isJobDeleted(TaskExecution taskExecution) {
        Long jobId = taskExecution.getJobId();

        if (jobId == null) {
            return false;
        }

        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            if (log.isDebugEnabled()) {
                log.debug("Dropping task completion for deleted job: {}", jobId);
            }

            return true;
        }

        return false;
    }

    private void handleCoordinatorErrorEvent(
        ErrorEvent event, TaskExecutionErrorEventListener taskExecutionErrorEventListener) {

        try {
            notifyErrorListeners(event);
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(exception.getMessage(), exception);
            }
        }

        try {
            taskExecutionErrorEventListener.onErrorEvent(event);
        } catch (IllegalStateException exception) {
            if (log.isTraceEnabled()) {
                log.trace("Error while handling ERROR_EVENTS in default listener", exception);
            }
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Error while handling ERROR_EVENTS in default listener (ignored in this context)", exception);
            }
        }
    }

    private void handleCoordinatorJobStartEvent(StartJobEvent event, TaskCoordinator taskCoordinator) {
        long jobId = event.getJobId();

        if (isCallerEnded(jobId)) {
            stopCalledJob(jobId);

            return;
        }

        boolean stopRequested = takeStopRequest(jobId);

        if (!stopRequested) {
            taskCoordinator.onStartJobEvent(event);

            stopRequested = takeStopRequest(jobId);
        }

        if (stopRequested) {
            stopUnfinishedJob(jobId);
        }
    }

    private boolean isCallerEnded(long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            return false;
        }

        Job job = jobOptional.get();

        if (job.getParentTaskExecutionId() == null) {
            return false;
        }

        Optional<Job> callerJobOptional = fetchCallerJob(job);

        if (Boolean.TRUE.equals(job.getMetadata(MetadataConstants.EDITOR_ENVIRONMENT))) {
            return callerJobOptional.filter(SuspendedJobs::canRunTasks)
                .isEmpty();
        }

        return callerJobOptional.map(Job::getStatus)
            .filter(status -> status == Job.Status.STOPPED || status == Job.Status.FAILED)
            .isPresent();
    }

    private Optional<Job> fetchCallerJob(Job job) {
        long parentTaskExecutionId = Validate.notNull(job.getParentTaskExecutionId(), "parentTaskExecutionId");

        return taskExecutionService.fetchTaskExecution(parentTaskExecutionId)
            .map(TaskExecution::getJobId)
            .flatMap(jobService::fetchJob);
    }

    private void stopCalledJob(long jobId) {
        stopUnfinishedJob(jobId);

        boolean callerDeleted = jobService.fetchJob(jobId)
            .map(job -> fetchCallerJob(job).isEmpty())
            .orElse(false);

        if (callerDeleted) {
            deleteJob(jobId);
        }
    }

    private void handleCoordinatorJobStopEvent(StopJobEvent event) {
        long jobId = event.getJobId();

        stopRequests.put(getKey(jobId), true);

        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            return;
        }

        Job job = jobOptional.get();

        if (!SuspendedJobs.canRunTasks(job)) {
            if (log.isDebugEnabled()) {
                log.debug("Skipping stop event for job id={} as it is in status {}", jobId, job.getStatus());
            }

            return;
        }

        if (takeStopRequest(jobId)) {
            stopUnfinishedJob(jobId);
        }
    }

    private void stopUnfinishedJob(long jobId) {
        stopLock.lock();

        try {
            for (int attempt = 1;; attempt++) {
                try {
                    stopJobAndCalledWorkflows(jobId);

                    return;
                } catch (IllegalArgumentException | OptimisticLockingFailureException exception) {
                    if (attempt == MAX_STOP_JOB_ATTEMPTS || isStopped(jobId)) {
                        throw exception;
                    }
                }
            }
        } finally {
            stopLock.unlock();
        }
    }

    private void stopJobAndCalledWorkflows(long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            return;
        }

        Job job = jobOptional.get();

        if (SuspendedJobs.isSuspended(job)) {
            stopWaitingJob(jobId);

            return;
        }

        stopCalledWorkflows(job);

        if (isUnfinished(job)) {
            stopJobIfUnfinished(jobId);
            stopCalledWorkflows(job);
        }
    }

    /**
     * Stops the job before the workflows it called, so their end cannot resume it, and tells about it once all stopped.
     */
    private void stopWaitingJob(long jobId) {
        Job job = jobService.setStatusToStopped(jobId);

        try {
            unfinishedTaskExecutionCanceller.cancel(jobId);

            stopCalledWorkflows(job);
        } finally {
            coordinatorEventPublisher.publishEvent(new JobStatusApplicationEvent(jobId, job.getStatus()));
        }
    }

    private boolean isStopped(long jobId) {
        return jobService.fetchJob(jobId)
            .filter(job -> job.getStatus() == Job.Status.STOPPED)
            .isPresent();
    }

    private void stopJobIfUnfinished(long jobId) {
        Optional<Job> unfinishedJobOptional = jobService.fetchJob(jobId)
            .filter(JobSyncExecutor::isUnfinished);

        if (unfinishedJobOptional.isEmpty()) {
            return;
        }

        taskCoordinator.onStopJobEvent(new StopJobEvent(jobId));
    }

    private void stopCalledWorkflows(Job job) {
        for (long childJobId : jobService.getChildJobIds(Validate.notNull(job.getId(), "id"))) {
            boolean created = jobService.fetchJob(childJobId)
                .map(childJob -> childJob.getStatus() == Job.Status.CREATED)
                .orElse(false);

            if (created) {
                stopRequests.put(getKey(childJobId), true);
            }

            stopUnfinishedJob(childJobId);
        }
    }

    private void stopFailedJob(long jobId) {
        try {
            unfinishedTaskExecutionCanceller.cancel(jobId);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to cancel the unfinished steps of failed job {}", jobId, runtimeException);
        }

        stopWorkflowsCalledByFailedJob(jobId);
    }

    private void stopWorkflowsCalledByFailedJob(long jobId) {
        try {
            jobService.fetchJob(jobId)
                .ifPresent(this::stopCalledWorkflows);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to stop the workflows called by failed job {}", jobId, runtimeException);
        }
    }

    private void stopCalledWorkflowsBeforeDelete(long jobId) {
        try {
            jobService.fetchJob(jobId)
                .ifPresent(this::stopCalledWorkflows);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to stop the workflows called by job {} before its deletion", jobId, runtimeException);
        }
    }

    private static boolean isUnfinished(Job job) {
        return job.getStatus() == Job.Status.CREATED || SuspendedJobs.canRunTasks(job);
    }

    private boolean takeStopRequest(long jobId) {
        Map<String, Boolean> stopRequestMap = stopRequests.asMap();

        return stopRequestMap.remove(getKey(jobId)) != null;
    }

    private void handleCoordinatorTaskExecutionCompleteEvent(
        TaskExecutionCompleteEvent event, TaskCoordinator taskCoordinator) {

        notifyTaskExecutionCompleteListeners(event);

        if (isJobDeleted(event.getTaskExecution())) {
            return;
        }

        try {
            taskCoordinator.onTaskExecutionCompleteEvent(event);
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Error while handling TASK_EXECUTION_COMPLETE_EVENTS in coordinator", exception);
            }
        }
    }

    private void handleWorkerTaskExecutionEvent(
        TaskExecutionEvent taskExecutionEvent, int maxTaskExecutions, JobSyncAsyncTaskExecutor jobSyncAsyncTaskExecutor,
        TaskWorker taskWorker) {

        if (maxTaskExecutions != UNLIMITED_TASK_EXECUTIONS) {
            jobSyncAsyncTaskExecutor.incrementAndCheck(taskExecutionEvent);
        }

        TaskExecution taskExecution = taskExecutionEvent.getTaskExecution();

        long jobId = Validate.notNull(taskExecution.getJobId(), "jobId");

        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            if (log.isDebugEnabled()) {
                log.debug("Skipping task scheduling for deleted job: {}", jobId);
            }

            return;
        }

        Job job = jobOptional.get();

        if (!SuspendedJobs.canRunTasks(job)) {
            if (log.isDebugEnabled()) {
                log.debug("Skipping task scheduling for job id={} in status {}", jobId, job.getStatus());
            }

            return;
        }

        taskWorker.onTaskExecutionEvent(taskExecutionEvent);
    }

    private void checkForError(Job job) {
        JobExecutionErrors.checkForError(job, taskExecutionService);
    }

    private static <T> Cache<String, CopyOnWriteArrayList<T>> createCache() {
        return Caffeine.newBuilder()
            .expireAfterAccess(10, TimeUnit.MINUTES)
            .maximumSize(1000)
            .build();
    }

    private List<ApplicationEventListener> getCoordinatorApplicationEventListeners(
        List<ApplicationEventListener> applicationEventListeners, TaskExecutionService taskExecutionService,
        JobService jobService, TaskDispatcher<? super Task> taskDispatcher) {

        return CollectionUtils.concat(
            applicationEventListeners,
            List.of(new TaskStartedApplicationEventListener(taskExecutionService, taskDispatcher, jobService)));
    }

    private static String getKey(long jobId) {
        return TenantCacheKeyUtils.getKey(jobId);
    }

    private static Stream<TaskDispatcherResolver> getTaskDispatcherResolverStream(
        List<TaskDispatcherResolverFactory> taskDispatcherResolverFactories, TaskDispatcherChain taskDispatcherChain) {

        return taskDispatcherResolverFactories.stream()
            .map(taskDispatcherFactory -> taskDispatcherFactory.createTaskDispatcherResolver(taskDispatcherChain));
    }

    private void invalidateListeners(long jobId) {
        String key = getKey(jobId);

        errorListeners.invalidate(key);
        jobStatusListeners.invalidate(key);
        taskExecutionCompleteListeners.invalidate(key);
        taskStartedListeners.invalidate(key);
        sseStreamBridges.invalidate(key);
    }

    private void notifyTaskExecutionCompleteListeners(
        TaskExecutionCompleteEvent event) {
        Long jobId = null;

        try {
            var taskExecution = event.getTaskExecution();

            if (taskExecution != null) {
                jobId = Validate.notNull(taskExecution.getJobId(), "jobId");
            }
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(exception.getMessage(), exception);
            }
        }

        if (jobId == null) {
            return;
        }

        var listeners = taskExecutionCompleteListeners.getIfPresent(getKey(jobId));

        if (listeners == null) {
            return;
        }

        for (var listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception exception) {
                if (log.isDebugEnabled()) {
                    log.debug(exception.getMessage(), exception);
                }
            }
        }
    }

    private void notifyErrorListeners(ErrorEvent event) {
        Long jobId = null;

        try {
            if (event instanceof TaskExecutionErrorEvent taskExecutionErrorEvent) {
                var taskExecution = taskExecutionErrorEvent.getTaskExecution();

                if (taskExecution != null) {
                    jobId = Validate.notNull(taskExecution.getJobId(), "jobId");
                }
            }
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(exception.getMessage(), exception);
            }
        }

        if (jobId == null) {
            return;
        }

        var listeners = errorListeners.getIfPresent(getKey(jobId));

        if (listeners == null) {
            return;
        }

        for (var listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception exception) {
                if (log.isDebugEnabled()) {
                    log.debug(exception.getMessage(), exception);
                }
            }
        }
    }

    private void notifyTaskStartedListeners(long jobId, TaskStartedApplicationEvent event) {
        var listeners = taskStartedListeners.getIfPresent(getKey(jobId));

        if (listeners == null) {
            return;
        }

        for (var listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception exception) {
                if (log.isDebugEnabled()) {
                    log.debug(exception.getMessage(), exception);
                }
            }
        }
    }

    private void notifyJobStatusListeners(long jobId, JobStatusApplicationEvent event) {
        var listeners = jobStatusListeners.getIfPresent(getKey(jobId));

        if (listeners == null) {
            return;
        }

        for (var listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception exception) {
                if (log.isDebugEnabled()) {
                    log.debug(exception.getMessage(), exception);
                }
            }
        }
    }

    private void receive(MemoryMessageBroker messageBroker, MessageRoute messageRoute, Receiver receiver) {
        messageBroker.receive(messageRoute, message -> {
            String tenantId = (String) ((MessageEvent<?>) message).getMetadata(CURRENT_TENANT_ID);

            TenantContext.runWithTenantId(tenantId, () -> {
                try {
                    receiver.receive(message);
                } catch (RuntimeException runtimeException) {
                    releaseFailedJob(message, runtimeException);

                    throw runtimeException;
                }
            });
        });
    }

    private long getTimeoutMillis(@Nullable Duration timeout) {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            return this.timeout == NO_TIMEOUT ? NO_TIMEOUT : TimeUnit.SECONDS.toMillis(this.timeout);
        }

        if (this.timeout == NO_TIMEOUT) {
            return timeout.toMillis();
        }

        return Math.min(timeout.toMillis(), TimeUnit.SECONDS.toMillis(this.timeout));
    }

    private boolean waitForJobCompletion(long jobId, @Nullable Duration timeout) {
        long timeoutMillis = getTimeoutMillis(timeout);

        JobWaitOutcome jobWaitOutcome = waitForJobCompletion(
            jobId, timeoutMillis, getDeadline(timeoutMillis), false);

        return jobWaitOutcome.interrupted();
    }

    private boolean awaitSuspendedEvent(long jobId) {
        CountDownLatch suspendedEventLatch = getSuspendedEventLatch(jobId);

        try {
            if (!suspendedEventLatch.await(SUSPENDED_EVENT_DELIVERY_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn(
                    "The suspended event of job {} was not delivered within {}", jobId,
                    SUSPENDED_EVENT_DELIVERY_TIMEOUT);
            }

            return false;
        } catch (InterruptedException interruptedException) {
            return true;
        } finally {
            suspendedEventLatches.invalidate(getKey(jobId));
        }
    }

    private CountDownLatch getSuspendedEventLatch(long jobId) {
        return suspendedEventLatches.get(getKey(jobId), key -> new CountDownLatch(1));
    }

    private Optional<Job> fetchDeliveredPausedChildJob(Job job) {
        if (isEnded(job)) {
            return Optional.empty();
        }

        Optional<Job> pausedChildJobOptional = fetchPausedChildJob(job);

        if (pausedChildJobOptional.isEmpty()) {
            return Optional.empty();
        }

        Job pausedChildJob = pausedChildJobOptional.get();

        long pausedChildJobId = Validate.notNull(pausedChildJob.getId(), "id");

        if (awaitSuspendedEvent(pausedChildJobId)) {
            Thread.currentThread()
                .interrupt();
        }

        return jobService.fetchJob(pausedChildJobId);
    }

    private Optional<Job> fetchPausedChildJob(Job job) {
        if (!isPausable(job)) {
            return Optional.empty();
        }

        for (long childJobId : jobService.getChildJobIds(Validate.notNull(job.getId(), "id"))) {
            Optional<Job> childJobOptional = jobService.fetchJob(childJobId);

            if (childJobOptional.isEmpty()) {
                continue;
            }

            Job childJob = childJobOptional.get();

            if (isTerminal(childJob)) {
                continue;
            }

            Optional<Job> pausedJobOptional = isPausedPausableRun(childJob)
                ? childJobOptional : fetchPausedChildJob(childJob);

            if (pausedJobOptional.isPresent()) {
                return pausedJobOptional;
            }
        }

        return Optional.empty();
    }

    private static boolean isPausable(Job job) {
        return Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN));
    }

    private static boolean isPausedPausableRun(Job job) {
        return JobSuspends.isWaitingOnSuspend(job) && isPausable(job) && !JobSuspends.isSuspendedForSubflow(job);
    }

    private static boolean isAwaitingSubflow(Job job) {
        return isPausable(job) && JobSuspends.isAwaitingSubflow(job);
    }

    private static boolean isEnded(Job job) {
        return isTerminal(job) || isPausedPausableRun(job);
    }

    private static long getDeadline(long timeoutMillis) {
        return timeoutMillis == NO_TIMEOUT ? 0 : System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
    }

    private JobWaitOutcome waitForJobCompletion(
        long jobId, long timeoutMillis, long deadline, boolean stopOnTimeout) {

        while (true) {
            CountDownLatch latch = jobCompletionLatches.computeIfAbsent(
                getKey(jobId), id -> new CountDownLatch(1));

            Job job = jobService.getJob(jobId);

            if (failJobOnHandlerFailure(jobId) || isEnded(job) || fetchPausedChildJob(job).isPresent()) {
                jobCompletionLatches.remove(getKey(jobId));

                return new JobWaitOutcome(false, false);
            }

            JobWaitOutcome jobWaitOutcome = waitForLatchRelease(
                jobId, latch, timeoutMillis, deadline, stopOnTimeout);

            if (!isPausable(job) || jobWaitOutcome.interrupted() || jobWaitOutcome.timedOut()) {
                return jobWaitOutcome;
            }
        }
    }

    private JobWaitOutcome waitForLatchRelease(
        long jobId, CountDownLatch latch, long timeoutMillis, long deadline, boolean stopOnTimeout) {

        boolean timedOut = false;

        try {
            if (jobFailures.getIfPresent(getKey(jobId)) == null) {
                if (timeoutMillis == NO_TIMEOUT) {
                    latch.await();
                } else if (!latch.await(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                    timedOut = true;

                    if (stopOnTimeout) {
                        stopStartedJob(jobId);

                        failJobOnHandlerFailure(jobId);
                    }

                    failUnfinishedJob(jobId,
                        "Job %d did not finish within %d milliseconds".formatted(jobId, timeoutMillis));

                    if (stopOnTimeout && isCompleted(jobId)) {
                        timedOut = false;
                    }

                    return new JobWaitOutcome(false, timedOut);
                }
            }

            failJobOnHandlerFailure(jobId);

            return new JobWaitOutcome(false, false);
        } catch (InterruptedException interruptedException) {
            stopInterruptedJob(jobId);

            failUnfinishedJob(jobId, getInterruptedMessage(jobId));

            return new JobWaitOutcome(true, timedOut);
        } finally {
            jobCompletionLatches.remove(getKey(jobId));
        }
    }

    private void stopInterruptedJob(long jobId) {
        try {
            stopUnfinishedJob(jobId);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to stop job {} after the wait for it was interrupted", jobId, runtimeException);
        }
    }

    private static String getInterruptedMessage(long jobId) {
        return "Interrupted while waiting for job %d".formatted(jobId);
    }

    private void stopStartedJob(long jobId) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);

        jobStopLatches.put(getKey(jobId), latch);

        try {
            Job job = jobService.getJob(jobId);

            if (job.getStatus() != Job.Status.STARTED && !isAwaitingSubflow(job)) {
                return;
            }

            stopJob(jobId);

            if (!latch.await(STOP_GRACE.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("Job {} did not stop within {} after its time limit passed", jobId, STOP_GRACE);
            }
        } finally {
            jobStopLatches.remove(getKey(jobId), latch);
        }
    }

    private boolean isCompleted(long jobId) {
        Job job = jobService.getJob(jobId);

        return job.getStatus() == Job.Status.COMPLETED;
    }

    private void failUnfinishedJob(long jobId, String errorMessage) {
        if (log.isTraceEnabled()) {
            log.trace(errorMessage);
        }

        for (int attempt = 1;; attempt++) {
            Job job = jobService.getJob(jobId);

            if (isEnded(job)) {
                return;
            }

            job.setError(new ExecutionError(errorMessage, List.of()));
            job.setStatus(Job.Status.FAILED);

            try {
                jobService.update(job);

                break;
            } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
                if (attempt == MAX_FAIL_UNFINISHED_JOB_ATTEMPTS) {
                    throw optimisticLockingFailureException;
                }
            }
        }

        stopFailedJob(jobId);
    }

    private static boolean isTerminal(Job job) {
        return isTerminal(job.getStatus());
    }

    private static boolean isTerminal(Job.Status status) {
        return status == Job.Status.COMPLETED || status == Job.Status.FAILED || status == Job.Status.STOPPED ||
            status == Job.Status.CANCELLED || status == Job.Status.PAYMENT_REQUIRED;
    }

    @FunctionalInterface
    public interface JobFactoryFunction {

        Job apply(JobParametersDTO jobParametersDTO);
    }

    public interface MemoryMessageFactory {

        enum Role {
            COORDINATOR, WORKER;
        }

        MemoryMessageBroker get(Role role);
    }

    static List<TaskExecutionPostOutputProcessor> createTaskExecutionPostOutputProcessors(
        Cache<String, CopyOnWriteArrayList<com.bytechef.platform.job.sync.SseStreamBridge>> sseStreamBridges) {

        return List.of(
            new CallableResponseTaskExecutionPostOutputProcessor(),
            new SseStreamTaskExecutionPostOutputProcessor(sseStreamBridges),
            new WebSocketStreamTaskExecutionPostOutputProcessor(sseStreamBridges),
            new ClusterElementCallsTaskExecutionPostOutputProcessor(ClusterElementCallRecorder.getInstance()),
            new SuspendTaskExecutionPostOutputProcessor(null),
            new WebhookResponseTaskExecutionPostOutputProcessor());
    }

    private void failJob(Job job, String message) {
        job.setError(new ExecutionError(message, List.of()));
        job.setStatus(Job.Status.FAILED);

        jobService.update(job);
    }

    private boolean failJobOnHandlerFailure(long jobId) {
        RuntimeException jobFailure = jobFailures.getIfPresent(getKey(jobId));

        if (jobFailure == null) {
            return false;
        }

        failJob(jobService.getJob(jobId), "Job %d failed: %s".formatted(jobId, getMessage(jobFailure)));

        stopFailedJob(jobId);

        jobFailures.invalidate(getKey(jobId));

        return true;
    }

    private void releaseFailedJob(Object event, RuntimeException runtimeException) {
        Long jobId = fetchJobId(event);

        if (jobId == null) {
            return;
        }

        recordJobFailure(jobId, runtimeException);

        if (event instanceof StartJobEvent || event instanceof ResumeJobEvent) {
            fetchTestRunRootJobId(jobId).ifPresent(rootJobId -> recordJobFailure(rootJobId, runtimeException));
        }
    }

    private void recordJobFailure(long jobId, RuntimeException runtimeException) {
        jobFailures.put(getKey(jobId), runtimeException);

        releaseLatches(jobId);
    }

    private static @Nullable Long fetchJobId(Object event) {
        return switch (event) {
            case JobStatusApplicationEvent jobStatusApplicationEvent -> jobStatusApplicationEvent.getJobId();
            case ResumeJobEvent resumeJobEvent -> resumeJobEvent.getJobId();
            case StartJobEvent startJobEvent -> startJobEvent.getJobId();
            case StopJobEvent stopJobEvent -> stopJobEvent.getJobId();
            case TaskExecutionCompleteEvent taskExecutionCompleteEvent -> getJobId(
                taskExecutionCompleteEvent.getTaskExecution());
            case TaskExecutionErrorEvent taskExecutionErrorEvent -> getJobId(
                taskExecutionErrorEvent.getTaskExecution());
            case TaskExecutionEvent taskExecutionEvent -> getJobId(taskExecutionEvent.getTaskExecution());
            case TaskStartedApplicationEvent taskStartedApplicationEvent -> taskStartedApplicationEvent.getJobId();
            default -> null;
        };
    }

    private static @Nullable Long getJobId(@Nullable TaskExecution taskExecution) {
        return taskExecution == null ? null : taskExecution.getJobId();
    }

    private static String getMessage(RuntimeException runtimeException) {
        String message = runtimeException.getMessage();

        if (message != null) {
            return message;
        }

        Class<? extends RuntimeException> runtimeExceptionClass = runtimeException.getClass();

        return runtimeExceptionClass.getSimpleName();
    }

    private record JobWaitOutcome(boolean interrupted, boolean timedOut) {
    }

    private static final class PendingTaskStartedEvents {

        private int count;

        private synchronized boolean awaitDelivered(Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();

            while (count > 0) {
                long remaining = deadline - System.nanoTime();

                if (remaining <= 0) {
                    return false;
                }

                TimeUnit.NANOSECONDS.timedWait(this, remaining);
            }

            return true;
        }

        private synchronized boolean decrement() {
            count--;

            if (count > 0) {
                return false;
            }

            notifyAll();

            return true;
        }

        private synchronized void increment() {
            count++;
        }
    }
}
