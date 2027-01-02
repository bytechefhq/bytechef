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

package com.bytechef.platform.workflow.task.dispatcher.test.workflow;

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryCounterRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.CounterServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor.JobFactoryFunction;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;
import tools.jackson.databind.ObjectMapper;

public class TaskDispatcherJobTestExecutor {

    private static final Duration RESTART_TIMEOUT = Duration.ofSeconds(30);

    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final TaskExecutor taskExecutor;
    private final TaskFileStorage taskFileStorage;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public TaskDispatcherJobTestExecutor(
        Environment environment, ObjectMapper objectMapper, TaskExecutor taskExecutor, TaskFileStorage taskFileStorage,
        WorkflowService workflowService) {

        this.environment = environment;
        this.objectMapper = objectMapper;
        this.taskExecutor = taskExecutor;
        this.taskFileStorage = taskFileStorage;
        this.workflowService = workflowService;
    }

    public TaskDispatcherJobExecution execute(
        String workflowId, TaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        return execute(
            workflowId, Map.of(), taskCompletionHandlerFactoriesFunction, taskDispatcherResolverFactoriesFunction,
            taskHandlerMapSupplier);
    }

    public TaskDispatcherJobExecution execute(
        String workflowId, EventPublishingTaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        return execute(
            workflowId, Map.of(), taskCompletionHandlerFactoriesFunction, taskDispatcherResolverFactoriesFunction,
            taskHandlerMapSupplier);
    }

    public TaskDispatcherJobExecution execute(
        String workflowId, Map<String, Object> inputs,
        TaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        return execute(
            workflowId, inputs,
            (
                eventPublisher, contextService, counterService,
                taskExecutionService) -> taskCompletionHandlerFactoriesFunction
                    .apply(contextService, counterService, taskExecutionService),
            taskDispatcherResolverFactoriesFunction, taskHandlerMapSupplier);
    }

    public TaskDispatcherJobExecution execute(
        String workflowId, Map<String, Object> inputs,
        EventPublishingTaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        JobTestRun jobTestRun = createJobTestRun(
            taskCompletionHandlerFactoriesFunction, taskDispatcherResolverFactoriesFunction, taskHandlerMapSupplier);

        JobSyncExecutor jobSyncExecutor = jobTestRun.jobSyncExecutor();

        return jobTestRun.toJobExecution(jobSyncExecutor.execute(new JobParametersDTO(workflowId, inputs), true));
    }

    /**
     * Runs the job that the function creates. The function does not have to store it.
     */
    public TaskDispatcherJobExecution execute(
        String workflowId, Map<String, Object> inputs, JobFactoryFunction jobFactoryFunction,
        EventPublishingTaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        JobTestRun jobTestRun = createJobTestRun(
            taskCompletionHandlerFactoriesFunction, taskDispatcherResolverFactoriesFunction, taskHandlerMapSupplier);

        JobRepository jobRepository = jobTestRun.jobRepository();
        JobSyncExecutor jobSyncExecutor = jobTestRun.jobSyncExecutor();

        long jobId = jobSyncExecutor.startJob(
            new JobParametersDTO(workflowId, inputs),
            jobParametersDTO -> jobRepository.save(jobFactoryFunction.apply(jobParametersDTO)));

        return jobTestRun.toJobExecution(jobSyncExecutor.awaitJob(jobId, true));
    }

    /**
     * Runs a job that must fail and restarts it. The result has the task executions of both attempts. Throws when the
     * restarted job does not end in time.
     */
    public TaskDispatcherJobExecution executeAndRestart(
        String workflowId, Map<String, Object> inputs,
        EventPublishingTaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        JobTestRun jobTestRun = createJobTestRun(
            taskCompletionHandlerFactoriesFunction, taskDispatcherResolverFactoriesFunction, taskHandlerMapSupplier);

        JobSyncExecutor jobSyncExecutor = jobTestRun.jobSyncExecutor();

        Job job = jobSyncExecutor.execute(new JobParametersDTO(workflowId, inputs), false);

        if (job.getStatus() != Job.Status.FAILED) {
            throw new IllegalStateException("The first attempt must fail, but the job is " + job.getStatus());
        }

        long jobId = Objects.requireNonNull(job.getId());

        JobService jobService = jobTestRun.jobService();

        jobService.restartToStatusStarted(jobId);

        ApplicationEventPublisher eventPublisher = jobTestRun.eventPublisher();

        eventPublisher.publishEvent(ResumeJobEvent.ofStartedJob(jobId));

        return jobTestRun.toJobExecution(awaitRestartedJob(jobId, jobSyncExecutor));
    }

    private static Job awaitRestartedJob(long jobId, JobSyncExecutor jobSyncExecutor) {
        long deadline = System.nanoTime() + RESTART_TIMEOUT.toNanos();
        Duration remainingTime = RESTART_TIMEOUT;

        // The status event of the first attempt can still arrive here and end the wait too early
        while (remainingTime.toMillis() > 0) {
            Job job = jobSyncExecutor.awaitJob(jobId, false, taskExecutionCompleteEvent -> {}, remainingTime);

            remainingTime = Duration.ofNanos(deadline - System.nanoTime());

            // The executor marks a job that runs out of time as failed, so the status alone does not show it
            if (job.getStatus() != Job.Status.STARTED && remainingTime.toMillis() > 0) {
                return job;
            }
        }

        throw new IllegalStateException(
            "The restarted job " + jobId + " did not end within " + RESTART_TIMEOUT.toSeconds() + " seconds");
    }

    private JobTestRun createJobTestRun(
        EventPublishingTaskCompletionHandlerFactoriesFunction taskCompletionHandlerFactoriesFunction,
        TaskDispatcherResolverFactoriesFunction taskDispatcherResolverFactoriesFunction,
        TaskHandlerMapSupplier taskHandlerMapSupplier) {

        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());
        CounterService counterService = new CounterServiceImpl(new InMemoryCounterRepository());
        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);

        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        JobRepository jobRepository = new InMemoryJobRepository(taskExecutionRepository, objectMapper);

        JobService jobService = new JobServiceImpl(jobRepository);
        TaskExecutionService taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

        ApplicationEventPublisher coordinatorEventPublisher = createEventPublisher(asyncMessageBroker);

        JobSyncExecutor jobSyncExecutor = new JobSyncExecutor(
            contextService, SpelEvaluator.create(), event -> {}, new JobFacadeFactoryImpl(), jobService, -1,
            asyncMessageBroker, List.of(),
            taskCompletionHandlerFactoriesFunction.apply(
                coordinatorEventPublisher, contextService, counterService, taskExecutionService),
            List.of(), List.of(),
            taskDispatcherResolverFactoriesFunction.apply(
                coordinatorEventPublisher, contextService, counterService, taskExecutionService),
            taskExecutionService, taskExecutor, taskHandlerMapSupplier.get()::get, taskFileStorage, -1,
            workflowService);

        return new JobTestRun(
            coordinatorEventPublisher, jobRepository, jobService, jobSyncExecutor, taskExecutionRepository,
            taskExecutionService);
    }

    private static ApplicationEventPublisher createEventPublisher(AsyncMessageBroker messageBroker) {
        return event -> {
            MessageEvent<?> messageEvent = (MessageEvent<?>) event;

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(messageEvent.getRoute(), messageEvent);
        };
    }

    @SuppressFBWarnings("EI")
    public record TaskDispatcherJobExecution(
        Job job, List<TaskExecution> jobTaskExecutions, List<TaskExecution> taskExecutions) {

        public List<ExecutionError> getExecutionErrors() {
            return jobTaskExecutions.stream()
                .map(TaskExecution::getError)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        }

        public TaskExecution getTaskExecution(Long taskExecutionId) {
            return taskExecutions.stream()
                .filter(taskExecution -> Objects.equals(taskExecution.getId(), taskExecutionId))
                .findFirst()
                .orElseThrow();
        }
    }

    @FunctionalInterface
    public interface EventPublishingTaskCompletionHandlerFactoriesFunction {

        List<TaskCompletionHandlerFactory> apply(
            ApplicationEventPublisher eventPublisher, ContextService contextService, CounterService counterService,
            TaskExecutionService taskExecutionService);
    }

    @FunctionalInterface
    public interface TaskCompletionHandlerFactoriesFunction {

        List<TaskCompletionHandlerFactory> apply(
            ContextService contextService, CounterService counterService, TaskExecutionService taskExecutionService);
    }

    @FunctionalInterface
    public interface TaskDispatcherResolverFactoriesFunction {

        List<TaskDispatcherResolverFactory> apply(
            ApplicationEventPublisher eventPublisher, ContextService contextService,
            CounterService counterService, TaskExecutionService taskExecutionService);
    }

    @FunctionalInterface
    public interface TaskHandlerMapSupplier {

        Map<String, TaskHandler<?>> get();
    }

    private record JobTestRun(
        ApplicationEventPublisher eventPublisher, JobRepository jobRepository, JobService jobService,
        JobSyncExecutor jobSyncExecutor, InMemoryTaskExecutionRepository taskExecutionRepository,
        TaskExecutionService taskExecutionService) {

        TaskDispatcherJobExecution toJobExecution(Job job) {
            return new TaskDispatcherJobExecution(
                job, taskExecutionService.getJobTaskExecutions(Objects.requireNonNull(job.getId())),
                taskExecutionRepository.findAll());
        }
    }
}
