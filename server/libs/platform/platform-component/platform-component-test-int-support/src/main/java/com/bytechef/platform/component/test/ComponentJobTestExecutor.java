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

package com.bytechef.platform.component.test;

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public class ComponentJobTestExecutor {

    private static final Duration RESTART_TIMEOUT = Duration.ofSeconds(30);

    private final Environment environment;
    private final Evaluator evaluator;
    private final ObjectMapper objectMapper;
    private final TaskExecutor taskExecutor;
    private final Map<String, TaskHandler<?>> taskHandlerMap;
    private final TaskFileStorageImpl taskFileStorage;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ComponentJobTestExecutor(
        Environment environment, Evaluator evaluator, ObjectMapper objectMapper, TaskExecutor taskExecutor,
        Map<String, TaskHandler<?>> taskHandlerMap, WorkflowService workflowService) {

        this.environment = environment;
        this.objectMapper = objectMapper;
        this.taskExecutor = taskExecutor;
        this.evaluator = evaluator;
        this.taskHandlerMap = taskHandlerMap;
        this.taskFileStorage = new TaskFileStorageImpl(new Base64FileStorageService());
        this.workflowService = workflowService;
    }

    public Job execute(String workflowId, Map<String, Object> inputs) {
        return execute(workflowId, inputs, Map.of());
    }

    public Job execute(String workflowId, Map<String, Object> inputs, Map<String, TaskHandler<?>> taskHandlerMap) {
        JobTestRun jobTestRun = createJobTestRun(taskHandlerMap);

        JobSyncExecutor jobSyncExecutor = jobTestRun.jobSyncExecutor();

        return jobSyncExecutor.execute(new JobParametersDTO(workflowId, inputs), true);
    }

    /**
     * Runs a job that must fail and restarts it. Throws when the restarted job does not end in time.
     */
    public Job executeAndRestart(String workflowId, Map<String, Object> inputs) {
        JobTestRun jobTestRun = createJobTestRun(Map.of());

        JobSyncExecutor jobSyncExecutor = jobTestRun.jobSyncExecutor();

        Job job = jobSyncExecutor.execute(new JobParametersDTO(workflowId, inputs), false);

        if (job.getStatus() != Job.Status.FAILED) {
            throw new IllegalStateException("The first attempt must fail, but the job is " + job.getStatus());
        }

        long jobId = Objects.requireNonNull(job.getId());

        JobService jobService = jobTestRun.jobService();

        jobService.restartToStatusStarted(jobId);

        sendResumeJobEvent(jobId, jobTestRun.asyncMessageBroker());

        return awaitRestartedJob(jobId, jobSyncExecutor);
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

    private JobTestRun createJobTestRun(Map<String, TaskHandler<?>> taskHandlerMap) {
        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);
        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());

        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        JobService jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, objectMapper));
        TaskExecutionService taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

        JobSyncExecutor jobSyncExecutor = new JobSyncExecutor(
            contextService, evaluator, new JobFacadeFactoryImpl(), jobService, -1, asyncMessageBroker,
            getTaskDispatcherPreSendProcessors(), taskExecutionService, taskExecutor,
            MapUtils.concat(this.taskHandlerMap, taskHandlerMap)::get, taskFileStorage, -1, workflowService);

        return new JobTestRun(asyncMessageBroker, jobService, jobSyncExecutor);
    }

    private static List<TaskDispatcherPreSendProcessor> getTaskDispatcherPreSendProcessors() {
        return List.of(new TaskDispatcherPreSendProcessorImpl());
    }

    private static void sendResumeJobEvent(long jobId, AsyncMessageBroker asyncMessageBroker) {
        MessageEvent<?> messageEvent = ResumeJobEvent.ofStartedJob(jobId);

        messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

        asyncMessageBroker.send(messageEvent.getRoute(), messageEvent);
    }

    private record JobTestRun(
        AsyncMessageBroker asyncMessageBroker, JobService jobService, JobSyncExecutor jobSyncExecutor) {
    }

    private static class TaskDispatcherPreSendProcessorImpl implements TaskDispatcherPreSendProcessor {

        @Override
        public TaskExecution process(TaskExecution taskExecution) {
            taskExecution.putMetadata(MetadataConstants.TYPE, PlatformType.AUTOMATION);

            return taskExecution;
        }

        @Override
        public boolean canProcess(TaskExecution taskExecution) {
            return true;
        }
    }
}
