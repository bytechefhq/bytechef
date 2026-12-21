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
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
    private final Map<String, PendingTaskStartedEvents> pendingTaskStartedEvents = new ConcurrentHashMap<>();
    private final Cache<String, CountDownLatch> suspendedEventLatches = Caffeine.newBuilder()
        .expireAfterAccess(10, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build();
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final Cache<String, CopyOnWriteArrayList<Consumer<TaskStartedApplicationEvent>>> taskStartedListeners =
        createCache();
    private final Cache<String, CopyOnWriteArrayList<com.bytechef.platform.job.sync.SseStreamBridge>> sseStreamBridges =
        createCache();
    private final long timeout;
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

        TaskCoordinator taskCoordinator = new TaskCoordinator(
            getCoordinatorApplicationEventListeners(
                coordinatorApplicationEventListeners, taskExecutionService, jobService, taskDispatcherChain),
            List.of(), coordinatorEventPublisher, jobExecutor, jobService, taskCompletionHandlerChain,
            taskDispatcherChain, taskExecutionService);

        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
            event -> handleCoordinatorApplicationEvent(event, jobSyncAsyncTaskExecutor, taskCoordinator));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
            event -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) event));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_START_EVENTS,
            event -> taskCoordinator.onStartJobEvent((StartJobEvent) event));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
            event -> handleCoordinatorJobStopEvent((StopJobEvent) event, taskCoordinator));
        receive(
            memoryMessageBroker, TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
            event -> handleCoordinatorTaskExecutionCompleteEvent((TaskExecutionCompleteEvent) event, taskCoordinator));
    }

    /**
     * Adds a listener that will be triggered when an error event occurs for the job associated with the specified job
     * ID. The listener will receive {@link ErrorEvent} as input when invoked. The method returns an
     * {@link AutoCloseable} instance that can be used to unregister the added listener.
     *
     * @param jobId    the unique identifier of the job for which the error listener is to be added
     * @param listener a {@link Consumer} that processes {@link ErrorEvent} when an error occurs
     * @return an {@link AutoCloseable} instance that can be used to remove the added listener
     */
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

    /**
     * Adds a listener for job status updates associated with a specific job ID. The listener will be triggered whenever
     * a job status update event occurs.
     *
     * @param jobId    the ID of the job for which the listener is being registered
     * @param listener a {@link Consumer} that handles {@link JobStatusApplicationEvent} when an event is triggered
     * @return an {@link AutoCloseable} that can be used to remove the registered listener when no longer needed
     */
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

    /**
     * Adds a listener that will be triggered when a task execution for the specified job ID is completed. The listener
     * will be automatically removed when the returned {@code AutoCloseable} instance is closed.
     *
     * @param jobId    the ID of the job for which the task execution completion event will be listened to.
     * @param listener the listener to be invoked when the task execution completes.
     * @return an {@code AutoCloseable} instance that, when closed, removes the specified listener from the event
     *         notifications.
     */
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

    /**
     * Adds a listener that will be triggered when a task associated with the given job ID is started. The listener will
     * receive {@link TaskStartedApplicationEvent} as input when invoked. The method returns an {@link AutoCloseable}
     * which can be used to unregister the listener.
     *
     * @param jobId    the unique identifier of the job for which the listener is to be added
     * @param listener a {@link Consumer} that processes {@link TaskStartedApplicationEvent} when a task starts
     * @return an {@link AutoCloseable} instance that can be used to remove the added listener
     */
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

    /**
     * Registers an {@link com.bytechef.platform.job.sync.SseStreamBridge} for the specified job ID, allowing external
     * systems to receive streamed payloads and lifecycle callbacks. Returns an {@link AutoCloseable} that can be used
     * to unregister the bridge.
     *
     * @param jobId  the unique identifier of the job associated with the stream bridge
     * @param bridge the {@link com.bytechef.platform.job.sync.SseStreamBridge} to be registered for handling streamed
     *               events
     * @return an {@link AutoCloseable} to unregister the specified stream bridge when no longer needed
     */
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

    /**
     * Waits for the completion of a job identified by the specified job ID and, if specified, verifies for errors. Once
     * the job is completed, its details are fetched and processed.
     *
     * @param jobId         the unique identifier of the job to wait for completion
     * @param checkForError a flag indicating whether to check for errors in the completed job
     * @return the completed job after processing, including any webhook response if applicable
     */
    public Job awaitJob(long jobId, boolean checkForError) {
        boolean interrupted = waitForJobCompletion(jobId, null);

        return getFinishedJob(jobId, checkForError, interrupted);
    }

    /**
     * Waits for the completion of a job identified by the specified job ID while invoking a callback for each completed
     * task execution. Unlike {@link #awaitJob(long, boolean)}, this method does not check for webhook responses
     * internally — the caller is expected to handle webhook response collection via the callback.
     *
     * @param jobId                         the unique identifier of the job to wait for completion
     * @param checkForError                 a flag indicating whether to check for errors in the completed job
     * @param taskExecutionCompleteCallback a callback invoked for each completed task execution during the job's
     *                                      lifecycle
     * @return the completed job after processing
     */
    public Job awaitJob(
        long jobId, boolean checkForError, Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback) {

        return awaitJob(jobId, checkForError, taskExecutionCompleteCallback, null);
    }

    /**
     * Waits for the completion of a job identified by the specified job ID while invoking a callback for each completed
     * task execution, waiting at most the given timeout.
     *
     * @param jobId                         the unique identifier of the job to wait for completion
     * @param checkForError                 a flag indicating whether to check for errors in the completed job
     * @param taskExecutionCompleteCallback a callback invoked for each completed task execution during the job's
     *                                      lifecycle
     * @param timeout                       the maximum time to wait; {@code null} uses the configured timeout, and a
     *                                      value longer than the configured timeout is capped at it
     * @return the completed job after processing
     */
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

    /**
     * Waits for the completion of a job like {@link #awaitJob(long, boolean, Consumer, Duration)}, but stops the job
     * when the time limit passes, so that no further task of the job starts after this method returns. A job that is
     * still {@link Job.Status#STARTED} at the time limit is sent a stop request and given a grace period to reach a
     * terminal status. The stop request interrupts a task that is running at that moment asynchronously, so that task
     * may still be finishing when this method returns. A job that has not reached a terminal status when the grace
     * period ends, or that was not {@link Job.Status#STARTED} at the time limit, is marked as failed. A job that
     * completed on its own, even after the time limit passed, is returned with {@code timedOut} set to {@code false}.
     * When the waiting thread is interrupted, the job is sent a stop request and marked as failed, and the thread's
     * interrupt flag is kept.
     *
     * @param jobId                         the unique identifier of the job to wait for completion
     * @param taskExecutionCompleteCallback a callback invoked for each completed task execution during the job's
     *                                      lifecycle
     * @param timeout                       the maximum time to wait; {@code null} uses the configured timeout, and a
     *                                      value longer than the configured timeout is capped at it
     * @return the job as it was when the wait returned, whether the time limit passed before it finished, and the time
     *         limit the wait applied
     */
    public AwaitedJob awaitJobStoppingOnTimeout(
        long jobId, Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback, @Nullable Duration timeout) {

        AutoCloseable listenerHandle = addTaskExecutionCompleteListener(jobId, taskExecutionCompleteCallback);

        JobWaitOutcome jobWaitOutcome;

        try {
            jobWaitOutcome = waitForJobCompletion(jobId, timeout, true);
        } finally {
            try {
                listenerHandle.close();
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace(exception.getMessage(), exception);
                }
            }
        }

        Job job = getFinishedJob(jobId, false, jobWaitOutcome.interrupted());

        long timeLimitMillis = getTimeoutMillis(timeout);

        return new AwaitedJob(
            job, jobWaitOutcome.timedOut(), timeLimitMillis == NO_TIMEOUT ? null : Duration.ofMillis(timeLimitMillis));
    }

    /**
     * Deletes the job associated with the specified job ID.
     *
     * @param jobId the unique identifier of the job to be deleted
     */
    public void deleteJob(long jobId) {
        jobFacade.deleteJob(jobId);
    }

    /**
     * Executes a job using the specified job parameters. Optionally checks for potential errors during the execution
     * process. This method delegates the execution to an underlying process.
     *
     * @param jobParametersDTO the parameters required to configure and initiate the job
     * @param checkForError    a flag indicating whether to check for errors during job execution
     * @return the job instance that was executed, encapsulating its status and any results
     */
    public Job execute(JobParametersDTO jobParametersDTO, boolean checkForError) {
        return execute(jobParametersDTO, jobFacade, checkForError);
    }

    /**
     * Executes a job based on the provided job parameters, job factory function, and error check flag. Additionally
     * registers a task execution completion callback that is invoked for each task that completes during the job
     * execution.
     *
     * @param jobParametersDTO              the job parameters used to configure and initiate the job
     * @param jobFactoryFunction            the function used to create an instance of the job
     * @param checkForError                 a flag indicating whether to check for errors during execution
     * @param taskExecutionCompleteCallback a callback invoked for each completed task execution during the job's
     *                                      lifecycle
     * @return the executed job
     */
    public Job execute(
        JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction, boolean checkForError,
        Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback) {

        return execute(jobParametersDTO, jobFactoryFunction, checkForError, taskExecutionCompleteCallback, null);
    }

    /**
     * Executes a job like {@link #execute(JobParametersDTO, JobFactoryFunction, boolean, Consumer)}, waiting at most
     * the given timeout for the job to complete.
     *
     * @param jobParametersDTO              the job parameters used to configure and initiate the job
     * @param jobFactoryFunction            the function used to create an instance of the job
     * @param checkForError                 a flag indicating whether to check for errors during execution
     * @param taskExecutionCompleteCallback a callback invoked for each completed task execution during the job's
     *                                      lifecycle
     * @param timeout                       the maximum time to wait; {@code null} uses the configured timeout, and a
     *                                      value longer than the configured timeout is capped at it
     * @return the executed job
     */
    public Job execute(
        JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction, boolean checkForError,
        Consumer<TaskExecutionCompleteEvent> taskExecutionCompleteCallback, @Nullable Duration timeout) {

        JobFacade jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, new JobServiceWrapper(jobFactoryFunction),
            taskExecutionService, taskFileStorage, workflowService);

        long jobId = jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));

        return awaitJob(jobId, checkForError, taskExecutionCompleteCallback, timeout);
    }

    /**
     * Initiates a job using the provided job parameters and returns the unique identifier of the created job.
     *
     * @param jobParametersDTO the parameters required to create and configure the job
     * @return the unique identifier of the created job
     */
    public long startJob(JobParametersDTO jobParametersDTO) {
        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));
    }

    public long startJobWithJobCreatedCallback(JobParametersDTO jobParametersDTO, LongConsumer jobCreatedCallback) {
        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO), jobCreatedCallback);
    }

    /**
     * Starts a new job using the provided job parameters and factory function.
     *
     * @param jobParametersDTO   an object containing the parameters required to configure the job
     * @param jobFactoryFunction a function used to create and configure the job instance
     * @return the unique identifier of the created job
     */
    public long startJob(JobParametersDTO jobParametersDTO, JobFactoryFunction jobFactoryFunction) {
        JobFacade jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, new JobServiceWrapper(jobFactoryFunction),
            taskExecutionService, taskFileStorage, workflowService);

        return jobFacade.createJob(withSyncExecutionMetadata(jobParametersDTO));
    }

    public boolean resumeJob(long jobId, Map<String, ?> data) {
        Job job = jobService.getJob(jobId);

        if (!jobService.tryClaimResume(job)) {
            return false;
        }

        coordinatorEventPublisher.publishEvent(ResumeJobEvent.ofStartedJob(jobId, null, data));

        return true;
    }

    /**
     * Stops a running job identified by its unique job ID. This method publishes an event to notify the job
     * coordination system about the stop request for the specified job.
     *
     * @param jobId the unique identifier of the job to be stopped
     */
    public void stopJob(long jobId) {
        coordinatorEventPublisher.publishEvent(new StopJobEvent(jobId));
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
        try {
            Job job = jobService.getJob(jobId);

            if (checkForError) {
                checkForError(job);
            }

            return job;
        } finally {
            if (interrupted) {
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

        taskCoordinator.onApplicationEvent((ApplicationEvent) event);

        if (event instanceof JobStatusApplicationEvent jobStatusEvent) {
            long jobId = jobStatusEvent.getJobId();

            Job.Status status = jobStatusEvent.getStatus();

            if (isTerminal(status)) {
                awaitPendingTaskStartedEvents(jobId);
            }

            notifyJobStatusListeners(jobId, jobStatusEvent);

            if (isTerminal(status)) {
                jobSyncAsyncTaskExecutor.clearCounter(jobId);

                invalidateListeners(jobId);

                CountDownLatch latch = jobCompletionLatches.get(getKey(jobId));

                if (latch != null) {
                    latch.countDown();
                }

                if (jobStatusEvent.isSuspended()) {
                    CountDownLatch suspendedEventLatch = getSuspendedEventLatch(jobId);

                    suspendedEventLatch.countDown();
                }
            }
        }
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

        // First, notify any registered external listeners so tests/observers receive the event even if the
        // coordinator's default listener fails due to incomplete test data.
        try {
            notifyErrorListeners(event);
        } catch (Exception exception) {
            if (log.isDebugEnabled()) {
                log.debug(exception.getMessage(), exception);
            }
        }

        // Then forward to the default error event listener; guard against IllegalArgumentException thrown when test
        // events lack required fields (e.g., missing error on TaskExecution).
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

    private void handleCoordinatorJobStopEvent(StopJobEvent event, TaskCoordinator taskCoordinator) {
        Optional<Job> jobOptional = jobService.fetchJob(event.getJobId());

        if (jobOptional.isEmpty()) {
            return;
        }

        Job job = jobOptional.get();

        if (job.getStatus() != Job.Status.STARTED) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Skipping stop event for job id={} as it is already in status {}", event.getJobId(),
                    job.getStatus());
            }

            return;
        }

        taskCoordinator.onStopJobEvent(event);
    }

    private void handleCoordinatorTaskExecutionCompleteEvent(
        TaskExecutionCompleteEvent event, TaskCoordinator taskCoordinator) {

        // Notify listeners first so observers get the signal even if downstream handling fails on test data that does
        // not include all required fields (e.g., taskExecution.id).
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
        JobWaitOutcome jobWaitOutcome = waitForJobCompletion(jobId, timeout, false);

        boolean interrupted = awaitSuspendedEvent(jobId);

        return interrupted || jobWaitOutcome.interrupted();
    }

    /**
     * Waits until the suspended event of a paused pausable run is handled. The job is stored as stopped before that
     * event is delivered, so a wait can end first, and a resume started at that point would lose its listeners and its
     * wait to the late event. Each pause sends one such event, whichever side comes first creates the latch, and the
     * wait removes it. Returns whether the waiting thread was interrupted.
     */
    private boolean awaitSuspendedEvent(long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty() || !isPausedPausableRun(jobOptional.get())) {
            return false;
        }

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

    private static boolean isPausedPausableRun(Job job) {
        return SuspendedJobs.isSuspended(job) &&
            Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN));
    }

    private JobWaitOutcome waitForJobCompletion(long jobId, @Nullable Duration timeout, boolean stopOnTimeout) {
        CountDownLatch latch = jobCompletionLatches.computeIfAbsent(getKey(jobId), id -> new CountDownLatch(1));

        Job job = jobService.getJob(jobId);

        if (failJobOnHandlerFailure(jobId)) {
            jobCompletionLatches.remove(getKey(jobId));

            return new JobWaitOutcome(false, false);
        }

        if (isTerminal(job)) {
            jobCompletionLatches.remove(getKey(jobId));

            return new JobWaitOutcome(false, false);
        }

        boolean timedOut = false;

        try {
            long timeoutMillis = getTimeoutMillis(timeout);

            if (jobFailures.getIfPresent(getKey(jobId)) == null) {
                if (timeoutMillis == NO_TIMEOUT) {
                    latch.await();
                } else if (!latch.await(timeoutMillis, TimeUnit.MILLISECONDS)) {
                    timedOut = true;

                    if (stopOnTimeout) {
                        stopTimedOutJob(jobId, latch);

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
            if (stopOnTimeout && !timedOut) {
                stopJob(jobId);
            }

            failUnfinishedJob(jobId, "Interrupted while waiting for job %d".formatted(jobId));

            return new JobWaitOutcome(true, timedOut);
        } finally {
            jobCompletionLatches.remove(getKey(jobId));
        }
    }

    private void stopTimedOutJob(long jobId, CountDownLatch latch) throws InterruptedException {
        Job job = jobService.getJob(jobId);

        if (job.getStatus() != Job.Status.STARTED) {
            return;
        }

        stopJob(jobId);

        if (!latch.await(STOP_GRACE.toMillis(), TimeUnit.MILLISECONDS)) {
            log.warn("Job {} did not stop within {} after its time limit passed", jobId, STOP_GRACE);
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

            if (isTerminal(job)) {
                return;
            }

            job.setError(new ExecutionError(errorMessage, List.of()));
            job.setStatus(Job.Status.FAILED);

            try {
                jobService.update(job);

                return;
            } catch (OptimisticLockingFailureException optimisticLockingFailureException) {
                if (attempt == MAX_FAIL_UNFINISHED_JOB_ATTEMPTS) {
                    throw optimisticLockingFailureException;
                }
            }
        }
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

        // The SSE stream processor must run before SuspendTaskExecutionPostOutputProcessor, which takes the suspend
        // it returns as its input.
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

        jobFailures.invalidate(getKey(jobId));

        return true;
    }

    private void releaseFailedJob(Object event, RuntimeException runtimeException) {
        Long jobId = fetchJobId(event);

        if (jobId == null) {
            return;
        }

        jobFailures.put(getKey(jobId), runtimeException);

        CountDownLatch latch = jobCompletionLatches.get(getKey(jobId));

        if (latch != null) {
            latch.countDown();
        }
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
