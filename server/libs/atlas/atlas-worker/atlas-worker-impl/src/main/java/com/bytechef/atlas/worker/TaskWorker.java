/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.atlas.worker;

import com.bytechef.atlas.configuration.domain.CancelControlTask;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.event.TaskStartedApplicationEvent;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.domain.TaskExecution.Status;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.event.CancelControlTaskEvent;
import com.bytechef.atlas.worker.event.TaskExecutionEvent;
import com.bytechef.atlas.worker.task.handler.TaskExecutionPostOutputProcessor;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolver;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.message.event.MessageEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.AsyncTaskExecutor;

/**
 * The class responsible for executing tasks spawned by the {@link com.bytechef.atlas.coordinator.TaskCoordinator}.
 *
 * <p>
 * Worker threads typically execute on a different process than the
 * {@link com.bytechef.atlas.coordinator.TaskCoordinator} process and most likely on a seperate node altogether.
 *
 * <p>
 * Communication between the two is decoupled through the {@link MessageBroker} interface via
 * {@link ApplicationEventPublisher}.
 *
 * @author Arik Cohen
 * @since Jun 12, 2016
 */
public class TaskWorker {

    private static final Logger log = LoggerFactory.getLogger(TaskWorker.class);

    public static final long DEFAULT_TIME_OUT = 24 * 60 * 60 * 1000; // 24 hours

    private final @Nullable Long defaultTimeout;
    private final Evaluator evaluator;
    private final ApplicationEventPublisher eventPublisher;
    private final AsyncTaskExecutor taskExecutor;
    private final TaskHandlerResolver taskHandlerResolver;
    private final @Nullable TaskHeartbeatPublisher taskHeartbeatPublisher;
    private final Map<Long, TaskExecutionFuture<?>> taskExecutionFutureMap = new ConcurrentHashMap<>();
    private final TaskFileStorage taskFileStorage;
    private final List<TaskExecutionPostOutputProcessor> taskExecutionPostOutputProcessors;

    @SuppressFBWarnings("EI")
    public TaskWorker(
        @Nullable Long defaultTimeout, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        AsyncTaskExecutor taskExecutor, TaskHandlerResolver taskHandlerResolver,
        TaskFileStorage taskFileStorage, List<TaskExecutionPostOutputProcessor> taskExecutionPostOutputProcessors) {

        this(
            defaultTimeout, evaluator, eventPublisher, taskExecutor, taskHandlerResolver, taskFileStorage,
            taskExecutionPostOutputProcessors, null);
    }

    /**
     * @param taskHeartbeatPublisher reports the running tasks to the coordinator, null when the tasks of this worker
     *                               run in the process that waits for them
     */
    @SuppressFBWarnings("EI")
    public TaskWorker(
        @Nullable Long defaultTimeout, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        AsyncTaskExecutor taskExecutor, TaskHandlerResolver taskHandlerResolver,
        TaskFileStorage taskFileStorage, List<TaskExecutionPostOutputProcessor> taskExecutionPostOutputProcessors,
        @Nullable TaskHeartbeatPublisher taskHeartbeatPublisher) {

        this.defaultTimeout = defaultTimeout;
        this.evaluator = evaluator;
        this.eventPublisher = eventPublisher;
        this.taskExecutor = taskExecutor;
        this.taskHeartbeatPublisher = taskHeartbeatPublisher;
        this.taskHandlerResolver = taskHandlerResolver;
        this.taskFileStorage = taskFileStorage;
        this.taskExecutionPostOutputProcessors = taskExecutionPostOutputProcessors;
    }

    /**
     * Handle the execution of a {@link TaskExecution}. Implementors are expected to execute the task asynchronously.
     *
     * @param taskExecutionEvent The task event which contains task to execute.
     */
    public void onTaskExecutionEvent(TaskExecutionEvent taskExecutionEvent) {
        if (log.isTraceEnabled()) {
            log.trace("onTaskExecutionEvent: taskExecutionEvent={}", taskExecutionEvent);
        }

        TaskExecution taskExecution = taskExecutionEvent.getTaskExecution();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean started = new AtomicBoolean();

        FutureTask<?> future = new FutureTask<>(() -> {
            started.set(true);

            try {
                TaskStartedApplicationEvent taskStartedApplicationEvent = new TaskStartedApplicationEvent(
                    Validate.notNull(taskExecution.getJobId(), "id"), Validate.notNull(taskExecution.getId(), "id"),
                    taskHeartbeatPublisher != null);

                if (taskExecution.getStartDate() == null) {
                    taskExecution.setStartDate(taskStartedApplicationEvent.getCreateDate());
                }

                eventPublisher.publishEvent(taskStartedApplicationEvent);

                TaskExecution completedTaskExecution = executeMonitoredTask(taskExecution);

                eventPublisher.publishEvent(new TaskExecutionCompleteEvent(completedTaskExecution));
            } catch (InterruptedException e) {
                if (log.isTraceEnabled()) {
                    log.trace(e.getMessage(), e);
                }
            } catch (Exception e) {
                TaskExecutionFuture<?> taskExecutionFuture = taskExecutionFutureMap.get(taskExecution.getId());

                if (taskExecutionFuture == null || !taskExecutionFuture.isCancelled()) {
                    handleException(taskExecution, e);
                }
            } finally {
                latch.countDown();
            }
        }, null);

        taskExecutionFutureMap.put(taskExecution.getId(), new TaskExecutionFuture<>(taskExecution, future));

        try {
            taskExecutor.execute(future);
        } catch (RuntimeException exception) {
            taskExecutionFutureMap.remove(taskExecution.getId());

            throw exception;
        }

        try {
            future.get(calculateTimeout(taskExecution), TimeUnit.MILLISECONDS);
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            future.cancel(true);

            handleException(taskExecution, e);
        } catch (CancellationException e) {
            log.debug("Cancelled task: {}", taskExecution.getId());
        } finally {
            if (started.get() || !future.isCancelled()) {
                try {
                    latch.await();
                } catch (InterruptedException e) {
                    handleException(taskExecution, e);
                }
            }

            if (future.isCancelled()) {
                notifyTaskExecutionCancelled(taskExecution);
            }

            taskExecutionFutureMap.remove(taskExecution.getId());
        }
    }

    /**
     * Handle cancel control tasks to stop an ongoing task or to adjust something on a worker outside the context of a
     * job.
     */
    public void onCancelControlTaskEvent(MessageEvent<?> event) {
        if (event instanceof CancelControlTaskEvent cancelControlTaskEvent) {
            CancelControlTask cancelControlTask = cancelControlTaskEvent.getControlTask();

            log.debug("onCancelControlTaskEvent: cancelControlTask={}", cancelControlTask);

            Long jobId = cancelControlTask.getJobId();

            for (TaskExecutionFuture<?> taskExecutionFuture : taskExecutionFutureMap.values()) {
                if (Objects.equals(taskExecutionFuture.taskExecution.getJobId(), jobId)) {
                    log.info(
                        "Cancelling task jobId={}->taskExecutionId={}", jobId,
                        taskExecutionFuture.taskExecution.getId());

                    taskExecutionFuture.cancel(true);
                }
            }
        }
    }

    Map<Long, TaskExecutionFuture<?>> getTaskExecutions() {
        return Collections.unmodifiableMap(taskExecutionFutureMap);
    }

    private TaskExecution executeMonitoredTask(TaskExecution taskExecution) throws Exception {
        if (taskHeartbeatPublisher == null) {
            return doExecuteTask(taskExecution);
        }

        taskHeartbeatPublisher.onTaskStarted(taskExecution);

        try {
            return doExecuteTask(taskExecution);
        } catch (InterruptedException interruptedException) {
            taskHeartbeatPublisher.onTaskInterrupted(taskExecution);

            throw interruptedException;
        } finally {
            taskHeartbeatPublisher.onTaskFinished(taskExecution);
        }
    }

    private TaskExecution doExecuteTask(TaskExecution taskExecution) throws Exception {
        Map<String, Object> context = new HashMap<>();

        try {
            long startTime = System.currentTimeMillis();

            // pre tasks
            executeSubTasks(Validate.notNull(taskExecution.getJobId(), "id"), taskExecution.getPre(), context);

            resolvePreTaskOutputs(taskExecution, context);

            TaskHandler<?> taskHandler = taskHandlerResolver.resolve(taskExecution);

            Object output = taskHandler.handle(taskExecution.clone());

            if (output != null) {
                for (TaskExecutionPostOutputProcessor taskExecutionPostOutputProcessor : taskExecutionPostOutputProcessors) {
                    output = taskExecutionPostOutputProcessor.process(taskExecution, output);
                }
            }

            notifyTaskExecutionFinished(taskExecution);

            if (output == null) {
                taskExecution.setOutput(null);
            } else {
                taskExecution.setOutput(
                    taskFileStorage.storeTaskExecutionOutput(
                        Objects.requireNonNull(taskExecution.getJobId()),
                        Objects.requireNonNull(taskExecution.getId()), output));
            }

            taskExecution.setEndDate(Instant.now());
            taskExecution.setExecutionTime(System.currentTimeMillis() - startTime);
            taskExecution.setProgress(100);
            taskExecution.setStatus(Status.COMPLETED);

            // post tasks
            executeSubTasks(taskExecution.getJobId(), taskExecution.getPost(), context);

            return taskExecution;
        } finally {
            executeFinalizeTasks(taskExecution, context);
        }
    }

    private Object doExecuteSubTask(TaskExecution taskExecution) throws Exception {
        Map<String, Object> context = new HashMap<>();

        try {
            long startTime = System.currentTimeMillis();

            // pre tasks
            executeSubTasks(Validate.notNull(taskExecution.getJobId(), "id"), taskExecution.getPre(), context);

            resolvePreTaskOutputs(taskExecution, context);

            TaskHandler<?> taskHandler = taskHandlerResolver.resolve(taskExecution);

            Object output = taskHandler.handle(taskExecution.clone());

            taskExecution.setEndDate(Instant.now());
            taskExecution.setExecutionTime(System.currentTimeMillis() - startTime);
            taskExecution.setProgress(100);
            taskExecution.setStatus(Status.COMPLETED);

            // post tasks
            executeSubTasks(taskExecution.getJobId(), taskExecution.getPost(), context);

            return output;
        } finally {
            executeFinalizeTasks(taskExecution, context);
        }
    }

    private void resolvePreTaskOutputs(TaskExecution taskExecution, Map<String, Object> context) {
        if (context.isEmpty()) {
            return;
        }

        taskExecution.evaluate(context, evaluator);
    }

    private void executeFinalizeTasks(TaskExecution taskExecution, Map<String, Object> context) throws Exception {
        boolean interrupted = Thread.interrupted();

        try {
            executeSubTasks(Validate.notNull(taskExecution.getJobId(), "id"), taskExecution.getFinalize(), context);
        } finally {
            if (interrupted) {
                Thread thread = Thread.currentThread();

                thread.interrupt();
            }
        }
    }

    private void executeSubTasks(
        long jobId, List<WorkflowTask> subWorkflowTasks, Map<String, Object> context) throws Exception {

        for (WorkflowTask subWorkflowTask : subWorkflowTasks) {
            TaskExecution subTaskExecution = TaskExecution.builder()
                .jobId(jobId)
                .workflowTask(subWorkflowTask)
                .build();

            subTaskExecution.evaluate(context, evaluator);

            Object output = doExecuteSubTask(subTaskExecution);

            if (subTaskExecution.getName() != null && output != null) {
                context.put(subTaskExecution.getName(), output);
            }
        }
    }

    private void handleException(TaskExecution taskExecution, Exception exception) {
        while (exception.getCause() != null && exception.getCause() instanceof Exception cause) {
            exception = cause;
        }

        log.error(exception.getMessage(), exception);

        taskExecution.setError(
            new ExecutionError(exception.getMessage(), Arrays.asList(ExceptionUtils.getStackFrames(exception))));
        taskExecution.setEndDate(Instant.now());
        taskExecution.setStatus(Status.FAILED);

        notifyTaskExecutionFinished(taskExecution);

        eventPublisher.publishEvent(new TaskExecutionErrorEvent(taskExecution));
    }

    private void notifyTaskExecutionCancelled(TaskExecution taskExecution) {
        for (TaskExecutionPostOutputProcessor taskExecutionPostOutputProcessor : taskExecutionPostOutputProcessors) {
            try {
                taskExecutionPostOutputProcessor.onTaskExecutionCancelled(taskExecution);
            } catch (RuntimeException exception) {
                log.error(exception.getMessage(), exception);
            }
        }
    }

    private void notifyTaskExecutionFinished(TaskExecution taskExecution) {
        for (TaskExecutionPostOutputProcessor taskExecutionPostOutputProcessor : taskExecutionPostOutputProcessors) {
            try {
                taskExecutionPostOutputProcessor.onTaskExecutionFinished(taskExecution);
            } catch (RuntimeException exception) {
                log.error(exception.getMessage(), exception);
            }
        }
    }

    long calculateTimeout(TaskExecution taskExecution) {
        if (taskExecution.getTimeout() != null) {
            Duration duration = Duration.parse("PT" + taskExecution.getTimeout());

            return duration.toMillis();
        }

        if (defaultTimeout != null) {
            return defaultTimeout;
        }

        return DEFAULT_TIME_OUT;
    }

    private static final class TaskExecutionFuture<T> implements Future<T> {

        private final Future<T> future;
        private final TaskExecution taskExecution;

        TaskExecutionFuture(TaskExecution taskExecution, Future<T> future) {
            this.taskExecution = Validate.notNull(taskExecution, "taskExecution");
            this.future = Validate.notNull(future, "future");
        }

        @Override
        public boolean cancel(boolean aMayInterruptIfRunning) {
            return future.cancel(aMayInterruptIfRunning);
        }

        @Override
        public boolean isCancelled() {
            return future.isCancelled();
        }

        @Override
        public boolean isDone() {
            return future.isDone();
        }

        @Override
        public T get() throws InterruptedException, ExecutionException {
            return future.get();
        }

        @Override
        public T get(long timeout, TimeUnit timeUnit)
            throws InterruptedException, ExecutionException, TimeoutException {

            return future.get(timeout, timeUnit);
        }
    }
}
