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

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.REQUEST_KIND_FORM;
import static com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO.buildHierarchy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.RandomUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.error.ExecutionError;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.ExpressionEvaluationException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ApprovalFormInputs;
import com.bytechef.platform.component.definition.QuestionFormInputs;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCall;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.AwaitedJob;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SuspendingTasks;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution.Status;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.exception.WorkflowTestErrorType;
import com.bytechef.platform.workflow.test.facade.PausedTestRuns.PausedTestRun;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.platform.workflow.test.service.TestJobRegistry;
import com.bytechef.platform.workflow.test.util.TestRunInteractionUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.github.benmanes.caffeine.cache.Ticker;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
public class TestWorkflowExecutorImpl implements TestWorkflowExecutor {

    private static final Logger log = LoggerFactory.getLogger(TestWorkflowExecutorImpl.class);

    private static final String ABORTED_MESSAGE = "Aborted";
    private static final String APPROVED = "approved";

    private static final Duration PAUSED_TEST_RUN_EXPIRE_AFTER_ACCESS = Duration.ofMinutes(10);
    private static final int PAUSED_TEST_RUNS_MAXIMUM_SIZE = 100;

    private static final String PAUSING_STEP_WITHOUT_SAMPLE_OUTPUT_MESSAGE =
        "Steps %s pause the run and have no saved resumed sample output, so a test run would wait until its time " +
            "limit. Save a sample output for them in the workflow editor, or test the workflow there.";

    private static final String TIMED_OUT_MESSAGE = "The test run was stopped after %d minutes.";

    private final Map<String, AtomicBoolean> activeTestRuns = new ConcurrentHashMap<>();
    private final ComponentDefinitionService componentDefinitionService;
    private final ContextService contextService;
    private final EditorTempFileStorage editorTempFileStorage;
    private final Evaluator evaluator;
    private final JobService jobService;
    private final JobSyncExecutor jobSyncExecutor;
    private final PausedTestRuns pausedTestRuns;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final TaskStateFacade taskStateFacade;
    private final TestJobRegistry testJobRegistry;
    private final Executor testRunExecutor;
    private final TransientTestWorkflows transientTestWorkflows;
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public TestWorkflowExecutorImpl(
        ComponentDefinitionService componentDefinitionService, ContextService contextService,
        EditorTempFileStorage editorTempFileStorage, Evaluator evaluator, JobService jobService,
        JobSyncExecutor jobSyncExecutor,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage, TestJobRegistry testJobRegistry,
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        WorkflowTestConfigurationService workflowTestConfigurationService, TaskStateFacade taskStateFacade,
        Executor testRunExecutor, TransientTestWorkflows transientTestWorkflows) {

        this.componentDefinitionService = componentDefinitionService;
        this.contextService = contextService;
        this.editorTempFileStorage = editorTempFileStorage;
        this.evaluator = evaluator;
        this.jobService = jobService;
        this.jobSyncExecutor = jobSyncExecutor;
        this.pausedTestRuns = new PausedTestRuns(
            PAUSED_TEST_RUNS_MAXIMUM_SIZE, PAUSED_TEST_RUN_EXPIRE_AFTER_ACCESS, Scheduler.systemScheduler(),
            Ticker.systemTicker(),
            pausedTestRun -> deletePausedTestRun(
                jobService, jobSyncExecutor, taskStateFacade, transientTestWorkflows, pausedTestRun));
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.taskStateFacade = taskStateFacade;
        this.testJobRegistry = testJobRegistry;
        this.testRunExecutor = testRunExecutor;
        this.transientTestWorkflows = transientTestWorkflows;
        this.workflowService = workflowService;
        this.workflowNodeOutputFacade = workflowNodeOutputFacade;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public void executeAsync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId,
        Consumer<String> afterStartCallback, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback, boolean pausable) {

        WorkflowTestParameters workflowTestParameters = getWorkflowTestParameters(
            workflowId, inputs, triggerName, environmentId);

        JobParametersDTO jobParametersDTO = workflowTestParameters.jobParametersDTO();

        if (pausable) {
            jobParametersDTO = withMetadata(jobParametersDTO, Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));
        }

        startStreamedRun(
            jobParametersDTO, workflowId, environmentId, workflowTestParameters.triggerName(), afterStartCallback,
            sseStreamBridgeFactory, afterFutureCallback, whenCompleteCallback);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#savedWorkflowId, 'WORKFLOW_EDIT', " +
        "#testRunEnvironmentId)")
    public void executeTransientAsync(
        String transientWorkflowId, Map<String, Object> inputs, String savedWorkflowId, long testRunEnvironmentId,
        Consumer<String> afterStartCallback, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        WorkflowTestParameters workflowTestParameters = getWorkflowTestParameters(
            transientWorkflowId, savedWorkflowId, inputs, null, testRunEnvironmentId);

        JobParametersDTO jobParametersDTO = withMetadata(
            withInputs(workflowTestParameters.jobParametersDTO(), inputs),
            Map.of(
                MetadataConstants.PAUSABLE_TEST_RUN, true,
                MetadataConstants.TEST_RUN_WORKFLOW_ID, savedWorkflowId,
                MetadataConstants.TEST_RUN_ENVIRONMENT_ID, testRunEnvironmentId));

        startStreamedRun(
            jobParametersDTO, savedWorkflowId, testRunEnvironmentId, workflowTestParameters.triggerName(),
            afterStartCallback, sseStreamBridgeFactory, afterFutureCallback, whenCompleteCallback);
    }

    private void startStreamedRun(
        JobParametersDTO jobParametersDTO, String savedWorkflowId, long environmentId, @Nullable String triggerName,
        Consumer<String> afterStartCallback, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        String currentTenantId = TenantContext.getCurrentTenantId();

        TestRunOwner testRunOwner = new TestRunOwner(
            currentTenantId, jobParametersDTO.getWorkflowId(), SecurityUtils.fetchCurrentUserLogin()
                .orElse(null));

        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicReference<Long> createdJobIdReference = new AtomicReference<>();
        AtomicReference<JobStream> jobStreamReference = new AtomicReference<>();

        long jobId;

        try {
            jobId = jobSyncExecutor.startJobWithJobCreatedCallback(
                jobParametersDTO,
                createdJobId -> {
                    createdJobIdReference.set(createdJobId);

                    testJobRegistry.register(createdJobId, savedWorkflowId, environmentId);

                    JobStream jobStream = openJobStream(
                        createdJobId, currentTenantId, afterStartCallback, sseStreamBridgeFactory);

                    jobStreamReference.set(jobStream);

                    activeTestRuns.put(jobStream.key(), cancelled);

                    sendStartEvent(jobStream.sseStreamBridge(), getStartPayload(createdJobId, triggerName));
                });
        } catch (RuntimeException | Error throwable) {
            JobStream jobStream = jobStreamReference.get();

            if (jobStream != null) {
                activeTestRuns.remove(jobStream.key(), cancelled);

                closeJobStream(jobStream);
            }

            Long createdJobId = createdJobIdReference.get();

            if (createdJobId != null) {
                deleteFailedJob(createdJobId, throwable);
            }

            throw throwable;
        }

        JobStream jobStream = Objects.requireNonNull(jobStreamReference.get(), "jobStream");

        streamRun(jobId, jobStream, testRunOwner, cancelled, false, afterFutureCallback, whenCompleteCallback);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public TestRunResumeOutcome resumeAsync(
        long jobId, Map<String, Object> resumeData, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        Optional<PausedTestRun> pausedTestRunOptional = pausedTestRuns.peek(jobId);

        if (pausedTestRunOptional.isEmpty()) {
            return TestRunResumeOutcome.GONE;
        }

        PausedTestRun pausedTestRun = pausedTestRunOptional.get();

        String currentUserLogin = SecurityUtils.fetchCurrentUserLogin()
            .orElse(null);

        if (!Objects.equals(pausedTestRun.userLogin(), currentUserLogin)) {
            return TestRunResumeOutcome.FORBIDDEN;
        }

        String key = TenantCacheKeyUtils.getKey(jobId);
        AtomicBoolean cancelled = new AtomicBoolean();

        if (activeTestRuns.putIfAbsent(key, cancelled) != null) {
            return TestRunResumeOutcome.GONE;
        }

        CompletableFuture<WorkflowTestExecutionDTO> future = null;

        try {
            future = resumePausedTestRun(
                pausedTestRun, resolveResumeData(pausedTestRun, resumeData), cancelled, sseStreamBridgeFactory,
                afterFutureCallback,
                whenCompleteCallback);
        } finally {
            if (future == null) {
                activeTestRuns.remove(key, cancelled);
            }

            if (cancelled.get()) {
                if (future != null) {
                    future.cancel(true);
                }

                pausedTestRuns.discard(jobId);
            }
        }

        return future == null ? TestRunResumeOutcome.GONE : TestRunResumeOutcome.RESUMED;
    }

    private Map<String, Object> resolveResumeData(PausedTestRun pausedTestRun, Map<String, Object> resumeData) {
        Optional<Map<?, ?>> interactionOptional = jobService.fetchJob(pausedTestRun.pausedJobId())
            .filter(this::isWaitingForResume)
            .flatMap(this::fetchInteraction);

        if (interactionOptional.isEmpty()) {
            return resumeData;
        }

        Map<?, ?> interaction = interactionOptional.get();

        if (!AiAgentSseEventType.APPROVAL_REQUEST.equals(interaction.get(MetadataConstants.TYPE))) {
            return resumeData;
        }

        boolean form = REQUEST_KIND_FORM.equals(interaction.get(REQUEST_KIND));
        Object inputs = interaction.get(ApprovalFormInputs.INPUTS);
        BiFunction<String, byte[], ?> fileStorer = (name, content) -> editorTempFileStorage.storeFileContent(
            name, new ByteArrayInputStream(content));

        ApprovalFormInputs.Resolution resolution = form
            ? QuestionFormInputs.resolveForm(inputs, resumeData, fileStorer)
            : ApprovalFormInputs.resolve(
                inputs, resumeData, Boolean.TRUE.equals(resumeData.get(APPROVED)), fileStorer);

        if (!resolution.isValid()) {
            throw new ApprovalInputException(resolution.errors());
        }

        if (!form) {
            return resolution.data();
        }

        if (QuestionFormInputs.isDecision(inputs, resumeData)) {
            throw new ApprovalInputException(List.of("Send the form to answer it"));
        }

        Map<String, Object> answeredData = new HashMap<>(resolution.data());

        answeredData.remove(QuestionFormInputs.ANSWERED_BY);
        answeredData.put(QuestionFormInputs.ANSWERED, true);

        return answeredData;
    }

    private @Nullable CompletableFuture<WorkflowTestExecutionDTO> resumePausedTestRun(
        PausedTestRun pausedTestRun, Map<String, Object> resumeData, AtomicBoolean cancelled,
        Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        if (!pausedTestRuns.remove(pausedTestRun)) {
            return null;
        }

        long jobId = pausedTestRun.jobId();
        long pausedJobId = pausedTestRun.pausedJobId();

        Optional<Job> jobOptional = jobService.fetchJob(pausedJobId);

        if (jobOptional.isEmpty() || !isWaitingForResume(jobOptional.get())) {
            deletePausedTestRun(
                jobService, jobSyncExecutor, taskStateFacade, transientTestWorkflows, pausedTestRun);

            return null;
        }

        TestRunOwner testRunOwner = new TestRunOwner(
            pausedTestRun.tenantId(), pausedTestRun.workflowId(), pausedTestRun.userLogin());

        JobStream jobStream = null;

        boolean resumed;

        try {
            jobStream = openJobStream(jobId, testRunOwner.tenantId(), key -> {}, sseStreamBridgeFactory);

            sendStartEvent(
                jobStream.sseStreamBridge(), Map.of("jobId", String.valueOf(jobId), "resumed", true));

            resumed = !cancelled.get() && jobSyncExecutor.resumeJob(pausedJobId, resumeData);
        } catch (RuntimeException runtimeException) {
            if (jobStream != null) {
                closeJobStream(jobStream);
            }

            pausedTestRuns.put(pausedTestRun);

            throw runtimeException;
        }

        if (!resumed) {
            closeJobStream(jobStream);

            if (log.isDebugEnabled()) {
                log.debug("Job {} could not be claimed for a resume", pausedJobId);
            }

            boolean started = jobService.fetchJob(pausedJobId)
                .map(job -> job.getStatus() == Job.Status.STARTED)
                .orElse(false);

            if (!started) {
                deletePausedTestRun(
                    jobService, jobSyncExecutor, taskStateFacade, transientTestWorkflows, pausedTestRun);
            }

            return null;
        }

        return streamRun(jobId, jobStream, testRunOwner, cancelled, true, afterFutureCallback, whenCompleteCallback);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowTestExecutionDTO executeSync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId) {

        WorkflowTestParameters workflowTestParameters = getWorkflowTestParameters(
            workflowId, inputs, triggerName, environmentId);

        return new WorkflowTestExecutionDTO(
            execute(workflowTestParameters.jobParametersDTO(), workflowId, environmentId),
            workflowTestParameters.triggerExecutionDTO());
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowTestRunDTO executeSync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId,
        boolean timeLimited) {

        checkPausingStepsResume(workflowId, environmentId);

        WorkflowTestParameters workflowTestParameters = getWorkflowTestParameters(
            workflowId, inputs, triggerName, environmentId);

        long jobId = jobSyncExecutor.startJob(workflowTestParameters.jobParametersDTO());

        testJobRegistry.register(jobId, workflowId, environmentId);

        if (!timeLimited) {
            JobDTO jobDTO = await(jobId);

            return new WorkflowTestRunDTO(
                jobId, new WorkflowTestExecutionDTO(jobDTO, workflowTestParameters.triggerExecutionDTO()), false,
                workflowTestParameters.triggerDataSource(), workflowTestParameters.triggerOutput(), 0);
        }

        return awaitTimeLimited(jobId, workflowTestParameters);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public void attach(long jobId) {
        // The guard is the whole operation: the events are buffered by the caller, not here.
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'TestJob', 'WORKFLOW_EDIT')")
    public void stop(long jobId) {
        if (!requestStop(jobId)) {
            if (pausedTestRuns.discard(jobId)) {
                return;
            }

            requestStop(jobId);
        }

        stopRun(jobId);
    }

    private JobDTO await(long jobId) {
        AtomicReference<Object> collectedWebhookResponse = new AtomicReference<>();

        return callAndDeleteJob(
            jobId,
            () -> {
                Job job = jobSyncExecutor.awaitJob(
                    jobId, false,
                    taskExecutionCompleteEvent -> collectWebhookResponse(
                        taskExecutionCompleteEvent, collectedWebhookResponse));

                return toJobDTO(job, collectedWebhookResponse.get());
            });
    }

    private RunEnd awaitStreamedRun(long jobId, TestRunOwner testRunOwner) {
        boolean paused = false;

        try {
            RunEnd runEnd = await(jobId, testRunOwner);

            paused = runEnd.pauseEvents() != null;

            return runEnd;
        } finally {
            if (!paused) {
                transientTestWorkflows.remove(testRunOwner.workflowId());
            }
        }
    }

    private RunEnd await(long jobId, TestRunOwner testRunOwner) {
        AtomicReference<Object> collectedWebhookResponse = new AtomicReference<>();

        AwaitedJob awaitedJob = callDeletingJobOnFailure(
            jobId,
            () -> jobSyncExecutor.awaitJobStoppingOnTimeout(
                jobId,
                taskExecutionCompleteEvent -> collectWebhookResponse(
                    taskExecutionCompleteEvent, collectedWebhookResponse),
                null));

        Job job = awaitedJob.job();

        Job pausedJob = isPausedPausableRun(job) ? job : awaitedJob.pausedChildJob();

        if (pausedJob != null) {
            return new RunEnd(null, pause(jobId, pausedJob, testRunOwner));
        }

        JobDTO jobDTO = callAndDeleteJob(
            jobId,
            () -> awaitedJob.timedOut()
                ? toTimedOutJobDTO(jobId, awaitedJob) : toJobDTO(job, collectedWebhookResponse.get()));

        return new RunEnd(jobDTO, null);
    }

    private <T> T callAndDeleteJob(long jobId, Supplier<T> supplier) {
        T result = callDeletingJobOnFailure(jobId, supplier);

        deleteTaskStates(jobService, taskStateFacade, jobId);

        jobSyncExecutor.deleteJob(jobId);

        return result;
    }

    private <T> T callDeletingJobOnFailure(long jobId, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (RuntimeException | Error throwable) {
            deleteFailedJob(jobId, throwable);

            throw throwable;
        }
    }

    private JobDTO toTimedOutJobDTO(long jobId, AwaitedJob awaitedJob) {
        Duration timeLimit = Objects.requireNonNull(awaitedJob.timeLimit(), "timeLimit");

        log.warn("The test run of job {} was stopped after its time limit of {}", jobId, timeLimit);

        Job job = awaitedJob.job();

        job.setError(new ExecutionError(TIMED_OUT_MESSAGE.formatted(timeLimit.toMinutes()), List.of()));
        job.setStatus(Job.Status.FAILED);

        return new JobDTO(job, Map.of(), getJobTaskExecutions(jobId, true));
    }

    private boolean isWaitingForResume(Job pausedJob) {
        if (!SuspendedJobs.isSuspended(pausedJob)) {
            return false;
        }

        Long parentTaskExecutionId = pausedJob.getParentTaskExecutionId();

        while (parentTaskExecutionId != null) {
            TaskExecution parentTaskExecution = taskExecutionService.getTaskExecution(parentTaskExecutionId);

            Optional<Job> parentJobOptional = jobService.fetchJob(
                Validate.notNull(parentTaskExecution.getJobId(), "jobId"));

            if (parentJobOptional.isEmpty() || !SuspendedJobs.canRunTasks(parentJobOptional.get())) {
                return false;
            }

            Job parentJob = parentJobOptional.get();

            parentTaskExecutionId = parentJob.getParentTaskExecutionId();
        }

        return true;
    }

    private List<Map<String, Object>> pause(long jobId, Job pausedJob, TestRunOwner testRunOwner) {
        PausedTestRun pausedTestRun = new PausedTestRun(
            jobId, Validate.notNull(pausedJob.getId(), "id"), testRunOwner.tenantId(), testRunOwner.workflowId(),
            testRunOwner.userLogin(), Instant.now());

        Map<String, Object> interactionEvent;

        try {
            interactionEvent = getInteractionEvent(jobId, pausedJob);
        } catch (RuntimeException runtimeException) {
            deletePausedTestRun(
                jobService, jobSyncExecutor, taskStateFacade, transientTestWorkflows, pausedTestRun);

            throw runtimeException;
        }

        pausedTestRuns.put(pausedTestRun);

        List<Map<String, Object>> pauseEvents = new ArrayList<>();

        if (interactionEvent != null) {
            pauseEvents.add(interactionEvent);
        }

        pauseEvents.add(Map.of("event", "suspended", "payload", Map.of("jobId", String.valueOf(jobId))));

        return pauseEvents;
    }

    private Optional<Map<?, ?>> fetchInteraction(Job pausedJob) {
        Long suspendedTaskExecutionId = SuspendedJobs.getSuspendedTaskExecutionId(pausedJob);

        if (suspendedTaskExecutionId == null) {
            return Optional.empty();
        }

        TaskExecution suspendedTaskExecution = taskExecutionService.getTaskExecution(suspendedTaskExecutionId);

        Map<String, ?> metadata = suspendedTaskExecution.getMetadata();

        Object suspendValue = metadata.get(MetadataConstants.SUSPEND);

        if (suspendValue == null) {
            return Optional.empty();
        }

        return TestRunInteractionUtils.fetchInteraction(ConvertUtils.convertValue(suspendValue, Suspend.class));
    }

    private @Nullable Map<String, Object> getInteractionEvent(long jobId, Job pausedJob) {
        Optional<Map<?, ?>> interactionOptional = fetchInteraction(pausedJob);

        if (interactionOptional.isEmpty()) {
            return null;
        }

        Map<?, ?> interaction = interactionOptional.get();

        Map<String, Object> payload = new HashMap<>();

        interaction.forEach((key, value) -> payload.put(String.valueOf(key), value));

        payload.put("jobId", String.valueOf(jobId));
        payload.put("resumeId", pausedJob.getMetadata(MetadataConstants.JOB_RESUME_ID));

        if (!Objects.equals(pausedJob.getId(), jobId)) {
            Workflow workflow = workflowService.getWorkflow(pausedJob.getWorkflowId());

            String workflowLabel = workflow.getLabel();

            if (workflowLabel != null && !workflowLabel.isBlank()) {
                payload.put("workflowLabel", workflowLabel);
            }
        }

        return Map.of("event", String.valueOf(interaction.get(MetadataConstants.TYPE)), "payload", payload);
    }

    private static boolean isPausedPausableRun(Job job) {
        return JobSuspends.isWaitingOnSuspend(job) && !JobSuspends.isSuspendedForSubflow(job) &&
            Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN));
    }

    private static void sendStartEvent(SseStreamBridge sseStreamBridge, Map<String, ?> startPayload) {
        sseStreamBridge.onEvent(Map.of("event", "start", "payload", startPayload));
    }

    private CompletableFuture<WorkflowTestExecutionDTO> streamRun(
        long jobId, JobStream jobStream, TestRunOwner testRunOwner, AtomicBoolean cancelled, boolean resumed,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        String key = jobStream.key();
        SseStreamBridge sseStreamBridge = jobStream.sseStreamBridge();
        JobProgressPublisher jobProgressPublisher = jobStream.jobProgressPublisher();
        List<AutoCloseable> handles = jobStream.handles();

        AtomicReference<List<Map<String, Object>>> pauseEventsReference = new AtomicReference<>();

        Supplier<WorkflowTestExecutionDTO> runSupplier =
            () -> TenantContext.callWithTenantId(testRunOwner.tenantId(), () -> {
                RunEnd runEnd = awaitStreamedRun(jobId, testRunOwner);

                if (runEnd.pauseEvents() != null) {
                    pauseEventsReference.set(runEnd.pauseEvents());

                    if (cancelled.get()) {
                        pausedTestRuns.discard(jobId);
                    }

                    return null;
                }

                return new WorkflowTestExecutionDTO(Objects.requireNonNull(runEnd.jobDTO(), "jobDTO"), null);
            });

        CompletableFuture<WorkflowTestExecutionDTO> runFuture;

        try {
            runFuture = CompletableFuture.supplyAsync(runSupplier, testRunExecutor);
        } catch (RuntimeException | Error throwable) {
            cancelled.set(true);

            activeTestRuns.remove(key, cancelled);

            closeJobStream(jobStream);

            cleanUpRejectedRun(jobId, testRunOwner, runSupplier, throwable);

            throw throwable;
        }

        CompletableFuture<WorkflowTestExecutionDTO> loggedRunFuture = runFuture.whenComplete((result, throwable) -> {
            if (throwable != null) {
                log.warn("The test run of job {} failed", jobId, throwable);
            }
        });

        CompletableFuture<WorkflowTestExecutionDTO> future = loggedRunFuture.copy();

        try {
            afterFutureCallback.accept(key, future);
        } catch (RuntimeException runtimeException) {
            cancelled.set(true);

            activeTestRuns.remove(key, cancelled);

            closeJobStream(jobStream);

            stopRun(jobId);

            throw runtimeException;
        }

        boolean stoppedDuringResume = resumed && cancelled.get();

        future.whenComplete((result, throwable) -> {
            boolean futureCancelled = throwable instanceof CancellationException;

            if (!futureCancelled) {
                activeTestRuns.remove(key, cancelled);
            }

            try {
                jobProgressPublisher.close();

                List<Map<String, Object>> pauseEvents = pauseEventsReference.get();

                if (throwable != null) {
                    if (futureCancelled) {
                        cancelled.set(true);

                        TenantContext.runWithTenantId(testRunOwner.tenantId(), () -> stop(jobId));
                    }

                    sseStreamBridge.onEvent(Map.of("event", "error", "payload", getRootCauseMessage(throwable)));
                } else if (stoppedDuringResume || (pauseEvents != null && cancelled.get())) {
                    sseStreamBridge.onEvent(Map.of("event", "error", "payload", ABORTED_MESSAGE));
                } else if (pauseEvents != null) {
                    for (Map<String, Object> pauseEvent : pauseEvents) {
                        sseStreamBridge.onEvent(pauseEvent);
                    }
                } else {
                    sseStreamBridge.onEvent(Map.of("event", "result", "payload", result));
                }
            } finally {
                if (futureCancelled) {
                    runFuture.whenComplete(
                        (runResult, runThrowable) -> activeTestRuns.remove(key, cancelled));
                }

                whenCompleteCallback.accept(key);

                unregisterListeners(handles);
            }
        });

        return future;
    }

    private boolean requestStop(long jobId) {
        AtomicBoolean activeCancelled = activeTestRuns.computeIfPresent(
            TenantCacheKeyUtils.getKey(jobId),
            (key, cancelled) -> {
                cancelled.set(true);

                return cancelled;
            });

        return activeCancelled != null;
    }

    private void stopRun(long jobId) {
        if (!pausedTestRuns.discard(jobId)) {
            jobSyncExecutor.stopJob(jobId);
        }
    }

    private void cleanUpRejectedRun(
        long jobId, TestRunOwner testRunOwner, Supplier<WorkflowTestExecutionDTO> runSupplier, Throwable throwable) {

        try {
            stopRun(jobId);
        } catch (RuntimeException | Error stopThrowable) {
            throwable.addSuppressed(stopThrowable);

            deleteUnstoppedRun(jobId, testRunOwner, throwable);

            return;
        }

        try {
            runSupplier.get();
        } catch (RuntimeException | Error runThrowable) {
            throwable.addSuppressed(runThrowable);
        }
    }

    private void deleteUnstoppedRun(long jobId, TestRunOwner testRunOwner, Throwable throwable) {
        TenantContext.runWithTenantId(testRunOwner.tenantId(), () -> {
            try {
                jobSyncExecutor.deleteJob(jobId);
            } catch (RuntimeException | Error deleteThrowable) {
                throwable.addSuppressed(deleteThrowable);
            } finally {
                transientTestWorkflows.remove(testRunOwner.workflowId());
            }
        });
    }

    private void closeJobStream(JobStream jobStream) {
        JobProgressPublisher jobProgressPublisher = jobStream.jobProgressPublisher();

        jobProgressPublisher.close();

        unregisterListeners(jobStream.handles());
    }

    private void deleteFailedJob(long jobId, Throwable throwable) {
        try {
            jobSyncExecutor.deleteJob(jobId);
        } catch (RuntimeException runtimeException) {
            throwable.addSuppressed(runtimeException);
        }
    }

    private static void deletePausedTestRun(
        JobService jobService, JobSyncExecutor jobSyncExecutor, TaskStateFacade taskStateFacade,
        TransientTestWorkflows transientTestWorkflows, PausedTestRun pausedTestRun) {

        long jobId = pausedTestRun.jobId();

        TenantContext.runWithTenantId(pausedTestRun.tenantId(), () -> {
            try {
                Optional<Job> jobOptional = jobService.fetchJob(jobId);

                if (jobOptional.isEmpty()) {
                    return;
                }

                stopPausedJob(jobSyncExecutor, jobId);

                deleteTaskStates(jobService, taskStateFacade, jobId);

                jobSyncExecutor.deleteJob(jobId);
            } catch (RuntimeException runtimeException) {
                log.warn("Failed to delete the paused test run of job {}", jobId, runtimeException);
            } finally {
                transientTestWorkflows.remove(pausedTestRun.workflowId());
            }
        });
    }

    private static void stopPausedJob(JobSyncExecutor jobSyncExecutor, long jobId) {
        try {
            jobSyncExecutor.stopJobNow(jobId);
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to stop the paused test run of job {}", jobId, runtimeException);
        }
    }

    private static void deleteTaskStates(JobService jobService, TaskStateFacade taskStateFacade, long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty()) {
            return;
        }

        for (long childJobId : jobService.getChildJobIds(jobId)) {
            deleteTaskStates(jobService, taskStateFacade, childJobId);
        }

        for (String jobResumeId : getJobResumeIds(jobOptional.get())) {
            taskStateFacade.delete(JobResumeId.parse(jobResumeId));
        }
    }

    private static List<String> getJobResumeIds(Job job) {
        List<String> jobResumeIds = new ArrayList<>();

        if (job.getMetadata(MetadataConstants.JOB_RESUME_ID) instanceof String jobResumeId) {
            jobResumeIds.add(jobResumeId);
        }

        if (job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) instanceof List<?> queuedSuspends) {
            for (Object queuedSuspend : queuedSuspends) {
                if (queuedSuspend instanceof Map<?, ?> queuedSuspendMap &&
                    queuedSuspendMap.get(MetadataConstants.JOB_RESUME_ID) instanceof String jobResumeId) {

                    jobResumeIds.add(jobResumeId);
                }
            }
        }

        return jobResumeIds;
    }

    private static JobParametersDTO withInputs(
        JobParametersDTO jobParametersDTO, Map<String, Object> overridingInputs) {

        return new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), jobParametersDTO.getParentTaskExecutionId(),
            MapUtils.concat(jobParametersDTO.getInputs(), overridingInputs), jobParametersDTO.getLabel(),
            jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(), jobParametersDTO.getMetadata());
    }

    private static JobParametersDTO withMetadata(
        JobParametersDTO jobParametersDTO, Map<String, ?> additionalMetadata) {

        Map<String, Object> metadata = new HashMap<>(jobParametersDTO.getMetadata());

        metadata.putAll(additionalMetadata);

        return new JobParametersDTO(
            jobParametersDTO.getWorkflowId(), jobParametersDTO.getParentTaskExecutionId(), jobParametersDTO.getInputs(),
            jobParametersDTO.getLabel(), jobParametersDTO.getPriority(), jobParametersDTO.getWebhooks(), metadata);
    }

    private WorkflowTestRunDTO awaitTimeLimited(long jobId, WorkflowTestParameters workflowTestParameters) {
        AtomicReference<Object> collectedWebhookResponse = new AtomicReference<>();

        try {
            AwaitedJob awaitedJob = jobSyncExecutor.awaitJobStoppingOnTimeout(
                jobId,
                taskExecutionCompleteEvent -> collectWebhookResponse(
                    taskExecutionCompleteEvent, collectedWebhookResponse),
                null);

            JobDTO jobDTO;

            if (awaitedJob.timedOut()) {
                WorkflowTestExecutionDTO jobProgressSnapshot = getJobProgressSnapshot(jobId);

                jobDTO = jobProgressSnapshot.job();
            } else {
                jobDTO = toJobDTO(awaitedJob.job(), collectedWebhookResponse.get());
            }

            return new WorkflowTestRunDTO(
                jobId, new WorkflowTestExecutionDTO(jobDTO, workflowTestParameters.triggerExecutionDTO()),
                awaitedJob.timedOut(), workflowTestParameters.triggerDataSource(),
                workflowTestParameters.triggerOutput(), getTimeLimitSeconds(awaitedJob));
        } finally {
            jobSyncExecutor.deleteJob(jobId);
        }
    }

    private static long getTimeLimitSeconds(AwaitedJob awaitedJob) {
        Duration timeLimit = awaitedJob.timeLimit();

        return timeLimit == null ? 0 : timeLimit.toSeconds();
    }

    private void checkPausingStepsResume(String workflowId, long environmentId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<String> unresumableSteps = new ArrayList<>();

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            if (SuspendingTasks.isSuspending(workflowTask) &&
                !hasResumedSampleOutput(workflowId, workflowTask.getName(), environmentId)) {

                unresumableSteps.add("'%s' (%s)".formatted(workflowTask.getName(), workflowTask.getType()));
            }
        }

        if (!unresumableSteps.isEmpty()) {
            throw new ConfigurationException(
                PAUSING_STEP_WITHOUT_SAMPLE_OUTPUT_MESSAGE.formatted(String.join(", ", unresumableSteps)),
                WorkflowTestErrorType.PAUSING_STEP_WITHOUT_SAMPLE_OUTPUT);
        }
    }

    @SuppressWarnings("rawtypes")
    private boolean hasResumedSampleOutput(String workflowId, String workflowNodeName, long environmentId) {
        WorkflowNodeOutputDTO workflowNodeOutputDTO;

        try {
            workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
                workflowId, workflowNodeName, environmentId);
        } catch (ExpressionEvaluationException expressionEvaluationException) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Couldn't read the sample output of node {}, treating it as missing", workflowNodeName,
                    expressionEvaluationException);
            }

            return false;
        }

        return workflowNodeOutputDTO != null && workflowNodeOutputDTO.getSampleOutput() instanceof Map map &&
            MapUtils.getBoolean(map, ResumeResponse.RESUMED, false);
    }

    private void storeWebhookResponse(Job job, Object webhookResponse) {
        long id = Validate.notNull(job.getId(), "id");

        job.setOutputs(
            taskFileStorage.storeJobOutputs(id, Map.of(MetadataConstants.WEBHOOK_RESPONSE, webhookResponse)));
    }

    private JobDTO toJobDTO(Job job, @Nullable Object webhookResponse) {
        if (webhookResponse != null) {
            storeWebhookResponse(job, webhookResponse);
        }

        return new JobDTO(job, getOutputs(job), getJobTaskExecutions(Validate.notNull(job.getId(), "id")));
    }

    private List<TaskExecutionDTO> getJobTaskExecutions(long jobId) {
        return getJobTaskExecutions(jobId, false);
    }

    private List<TaskExecutionDTO> getJobTaskExecutions(long jobId, boolean inProgress) {
        List<Long> childJobIds = jobService.getChildJobIds(jobId);
        Map<Long, Job> childJobMap = jobService.getJobs(childJobIds)
            .stream()
            .filter(childJob -> !isCalledByAgent(childJob))
            .collect(Collectors.toMap(Job::getParentTaskExecutionId, Function.identity()));

        List<TaskExecutionDTO> taskExecutionDTOs = CollectionUtils.map(
            taskExecutionService.getJobTaskExecutions(jobId),
            taskExecution -> {
                if (isPaused(taskExecution)) {
                    hidePause(taskExecution, inProgress);
                }

                DefinitionResult definitionResult = getDefinition(taskExecution.getType());
                Object output = taskExecution.getOutput() == null
                    ? null
                    : taskFileStorage.readTaskExecutionOutput(taskExecution.getOutput());

                return new TaskExecutionDTO(
                    taskExecution, definitionResult.title(), definitionResult.icon(),
                    getParameters(taskExecution, inProgress), output,
                    asJobDTO(childJobMap.get(taskExecution.getId()), inProgress));
            });

        return buildHierarchy(taskExecutionDTOs);
    }

    private static void hidePause(TaskExecution taskExecution, boolean inProgress) {
        taskExecution.setOutput(null);

        if (inProgress && taskExecution.getStatus() == TaskExecution.Status.COMPLETED) {
            taskExecution.setEndDate(null);
            taskExecution.setStatus(TaskExecution.Status.STARTED);
        }
    }

    private static boolean isPaused(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        return JobSuspends.isSuspending(taskExecution) && metadata.containsKey(MetadataConstants.SUSPEND);
    }

    private boolean isPausing(long jobId, TaskExecution taskExecution) {
        if (!JobSuspends.isSuspending(taskExecution) || taskExecution.getOutput() == null) {
            return false;
        }

        boolean pausable = jobService.fetchJob(jobId)
            .map(job -> Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)))
            .orElse(false);

        return pausable && TestRunInteractionUtils.isResumable(
            ConvertUtils.convertValue(
                taskFileStorage.readTaskExecutionOutput(taskExecution.getOutput()), Suspend.class));
    }

    private static boolean isCalledByAgent(Job job) {
        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        return agentSubflowLinkOptional.isPresent();
    }

    private Map<String, ?> getParameters(TaskExecution taskExecution, boolean inProgress) {
        long taskExecutionId = Validate.notNull(taskExecution.getId(), "id");
        WorkflowTask workflowTask = taskExecution.getWorkflowTask();

        try {
            Map<String, ?> context = taskFileStorage.readContextValue(
                contextService.peek(taskExecutionId, Context.Classname.TASK_EXECUTION));

            return workflowTask.evaluateParameters(context, evaluator, true);
        } catch (RuntimeException exception) {
            if (!inProgress) {
                throw exception;
            }

            if (log.isTraceEnabled()) {
                log.trace(
                    "Unable to evaluate parameters of running task execution {}: {}", taskExecutionId,
                    exception.getMessage());
            }

            return Map.of();
        }
    }

    private JobDTO asJobDTO(Job job, boolean inProgress) {
        if (job == null) {
            return null;
        }

        if (inProgress) {
            showSuspendedAsStarted(job);
        }

        return new JobDTO(
            job, CollectionUtils.asMap(job.getOutputs(), taskFileStorage::readJobOutputs),
            getJobTaskExecutions(Validate.notNull(job.getId(), "id"), inProgress));
    }

    private WorkflowTestExecutionDTO getJobProgressSnapshot(long jobId) {
        Job job = jobService.getJob(jobId);

        showSuspendedAsStarted(job);

        return new WorkflowTestExecutionDTO(new JobDTO(job, Map.of(), getJobTaskExecutions(jobId, true)), null);
    }

    private static void showSuspendedAsStarted(Job job) {
        if (SuspendedJobs.isSuspended(job)) {
            job.setStatus(Job.Status.STARTED);
        }
    }

    private JobDTO execute(JobParametersDTO jobParametersDTO, String workflowId, long environmentId) {
        long jobId = jobSyncExecutor.startJob(jobParametersDTO);

        testJobRegistry.register(jobId, workflowId, environmentId);

        return await(jobId);
    }

    private DefinitionResult getDefinition(String type) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        if (componentDefinitionService.hasComponentDefinition(
            workflowNodeType.name(), workflowNodeType.version())) {

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            return new DefinitionResult(componentDefinition.getTitle(), componentDefinition.getIcon());
        }

        TaskDispatcherDefinition taskDispatcherDefinition = taskDispatcherDefinitionService.getTaskDispatcherDefinition(
            workflowNodeType.name(), workflowNodeType.version());

        return new DefinitionResult(taskDispatcherDefinition.getTitle(), taskDispatcherDefinition.getIcon());
    }

    private void collectWebhookResponse(
        TaskExecutionCompleteEvent taskExecutionCompleteEvent,
        AtomicReference<Object> collectedWebhookResponse) {

        TaskExecution taskExecution = taskExecutionCompleteEvent.getTaskExecution();

        if (taskExecution == null) {
            return;
        }

        Map<String, ?> metadata = taskExecution.getMetadata();

        if (metadata.containsKey(MetadataConstants.WEBHOOK_RESPONSE)) {
            FileEntry outputFileEntry = taskExecution.getOutput();

            if (outputFileEntry != null) {
                collectedWebhookResponse.set(taskFileStorage.readTaskExecutionOutput(outputFileEntry));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, ?> getOutputs(Job job) {
        Map<String, ?> outputs = null;

        if (job.getOutputs() != null) {
            outputs = taskFileStorage.readJobOutputs(job.getOutputs());

            if (outputs.containsKey(MetadataConstants.WEBHOOK_RESPONSE)) {
                ActionDefinition.WebhookResponse webhookResponse = MapUtils.getRequired(
                    outputs, MetadataConstants.WEBHOOK_RESPONSE, new TypeReference<>() {});

                outputs = (Map<String, ?>) webhookResponse.getBody();
            } else {
                outputs = taskFileStorage.readContextValue(job.getOutputs());
            }
        }

        return outputs;
    }

    private WorkflowTestParameters getWorkflowTestParameters(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId) {

        return getWorkflowTestParameters(workflowId, workflowId, inputs, triggerName, environmentId);
    }

    /**
     * Gets the workflow test parameters including inputs and trigger execution data.
     *
     * <p>
     * <b>Security Note:</b> The PREDICTABLE_RANDOM suppression is a <b>false positive</b>. This method uses
     * {@link com.bytechef.commons.util.RandomUtils#nextLong()} which is backed by {@link java.security.SecureRandom},
     * not {@link java.util.Random}. The static analysis tool incorrectly flags this because it cannot trace through the
     * utility class. The random values generated are used only for generating temporary test execution IDs which have
     * no security implications.
     */
    @SuppressFBWarnings("PREDICTABLE_RANDOM")
    @SuppressWarnings("unchecked")
    private WorkflowTestParameters getWorkflowTestParameters(
        String transientWorkflowId, String savedWorkflowId, Map<String, Object> inputs, @Nullable String triggerName,
        long environmentId) {

        Optional<WorkflowTestConfiguration> workflowTestConfigurationOptional =
            workflowTestConfigurationService.fetchWorkflowTestConfiguration(savedWorkflowId, environmentId);

        Map<String, Map<String, Long>> connectionIdsMap = new HashMap<>();

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationOptional
                .map(WorkflowTestConfiguration::getConnections)
                .orElse(List.of());

        for (WorkflowTestConfigurationConnection connection : workflowTestConfigurationConnections) {
            Map<String, Long> connectionIdMap = connectionIdsMap.computeIfAbsent(
                connection.getWorkflowNodeName(), key -> new HashMap<>());

            connectionIdMap.put(connection.getWorkflowConnectionKey(), connection.getConnectionId());
        }

        Workflow workflow = workflowService.getWorkflow(transientWorkflowId);

        TriggerExecutionDTO triggerExecutionDTO = null;
        TriggerDataSource triggerDataSource = TriggerDataSource.NONE;
        Object triggerOutput = null;
        String testTriggerName = null;

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        if (workflowTriggers.isEmpty()) {
            Map<String, ?> workflowTestConfigurationInputs = workflowTestConfigurationOptional
                .map(WorkflowTestConfiguration::getInputs)
                .orElse(Map.of());

            inputs = MapUtils.concat(inputs, (Map<String, Object>) workflowTestConfigurationInputs);
        } else {
            WorkflowTrigger workflowTrigger = getTestWorkflowTrigger(workflowTriggers, triggerName);

            testTriggerName = workflowTrigger.getName();

            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

            WorkflowNodeOutputDTO workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
                savedWorkflowId, workflowTrigger.getName(), environmentId);

            TriggerExecution triggerExecution = TriggerExecution.builder()
                .id(-RandomUtils.nextLong())
                .startDate(Instant.now())
                .endDate(Instant.now())
                .status(Status.COMPLETED)
                .workflowTrigger(workflowTrigger)
                .build();

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            Map<String, ?> workflowTestConfigurationInputs = workflowTestConfigurationOptional
                .map(WorkflowTestConfiguration::getInputs)
                .orElse(Map.of());

            Object sampleOutput = workflowNodeOutputDTO == null ? null : workflowNodeOutputDTO.getSampleOutput();

            triggerDataSource = getTriggerDataSource(inputs, testTriggerName, sampleOutput);

            if (sampleOutput == null) {
                sampleOutput = Map.of();
            }

            triggerExecutionDTO = new TriggerExecutionDTO(
                triggerExecution, componentDefinition.getTitle(), componentDefinition.getIcon(),
                workflowTestConfigurationInputs, sampleOutput);

            if (inputs.isEmpty()) {
                WorkflowNodeType triggerNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

                TriggerDefinition triggerDefinition = componentDefinition.getTriggers()
                    .stream()
                    .filter(curTriggerDefinition -> Objects.equals(
                        curTriggerDefinition.getName(), triggerNodeType.operation()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Trigger definition not found"));

                if (!triggerDefinition.isBatch() && sampleOutput instanceof List<?> list) {
                    sampleOutput = list.getFirst();
                }

                if (triggerDataSource == TriggerDataSource.SAMPLE_OUTPUT) {
                    triggerOutput = sampleOutput;
                }

                inputs = MapUtils.concat(
                    (Map<String, Object>) workflowTestConfigurationInputs,
                    Map.of(
                        workflowTrigger.getName(), sampleOutput,
                        JobInputConstants.TRIGGER_NAME_INPUT, workflowTrigger.getName()));
            } else {
                if (triggerDataSource == TriggerDataSource.INPUTS) {
                    triggerOutput = inputs.get(testTriggerName);
                }

                String matchedTriggerName = workflowTriggers.stream()
                    .map(WorkflowTrigger::getName)
                    .filter(inputs::containsKey)
                    .findFirst()
                    .orElse(workflowTrigger.getName());

                inputs = MapUtils.concat(
                    inputs, Map.of(JobInputConstants.TRIGGER_NAME_INPUT, matchedTriggerName));
            }
        }

        return new WorkflowTestParameters(
            new JobParametersDTO(
                transientWorkflowId, inputs,
                Map.of(
                    MetadataConstants.CONNECTION_IDS, connectionIdsMap,
                    MetadataConstants.EDITOR_ENVIRONMENT, true)),
            triggerExecutionDTO, testTriggerName, triggerDataSource, triggerOutput);
    }

    private static TriggerDataSource getTriggerDataSource(
        Map<String, Object> inputs, String testTriggerName, @Nullable Object sampleOutput) {

        if (inputs.containsKey(testTriggerName)) {
            return TriggerDataSource.INPUTS;
        }

        if (inputs.isEmpty() && sampleOutput != null) {
            return TriggerDataSource.SAMPLE_OUTPUT;
        }

        return TriggerDataSource.NONE;
    }

    private static String getRootCauseMessage(Throwable throwable) {
        Throwable rootCause = ExceptionUtils.getRootCause(throwable);

        return Objects.toString(rootCause.getMessage(), "An error occurred");
    }

    private static Map<String, String> getStartPayload(long jobId, @Nullable String triggerName) {
        if (triggerName == null) {
            return Map.of("jobId", String.valueOf(jobId));
        }

        return Map.of("jobId", String.valueOf(jobId), "triggerName", triggerName);
    }

    private static WorkflowTrigger getTestWorkflowTrigger(
        List<WorkflowTrigger> workflowTriggers, @Nullable String triggerName) {

        if (triggerName == null || triggerName.isBlank()) {
            return workflowTriggers.stream()
                .filter(WorkflowTrigger::isEnabled)
                .findFirst()
                .orElseGet(workflowTriggers::getFirst);
        }

        return workflowTriggers.stream()
            .filter(workflowTrigger -> Objects.equals(workflowTrigger.getName(), triggerName))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Workflow trigger not found: " + triggerName));
    }

    private JobStream openJobStream(
        long jobId, String tenantId, Consumer<String> afterStartCallback,
        Function<String, SseStreamBridge> sseStreamBridgeFactory) {

        String key = TenantCacheKeyUtils.getKey(jobId);

        afterStartCallback.accept(key);

        SseStreamBridge sseStreamBridge = sseStreamBridgeFactory.apply(key);

        JobProgressPublisher jobProgressPublisher = new JobProgressPublisher(jobId, tenantId, sseStreamBridge);

        return new JobStream(
            key, sseStreamBridge, jobProgressPublisher,
            registerListeners(jobId, sseStreamBridge, jobProgressPublisher));
    }

    private List<AutoCloseable> registerListeners(
        long jobId, SseStreamBridge sseStreamBridge, JobProgressPublisher jobProgressPublisher) {

        List<AutoCloseable> handles = new ArrayList<>();

        handles.add(jobSyncExecutor.addJobStatusListener(
            jobId,
            (event) -> {
                jobProgressPublisher.publishEvent(
                    Map.of(
                        "event", "job_status",
                        "payload",
                        Map.of("jobId", String.valueOf(jobId), "status", String.valueOf(event.getStatus()))));

                jobProgressPublisher.requestSnapshot();
            }));

        handles.add(
            jobSyncExecutor.addTaskStartedListener(
                jobId, (event) -> {
                    jobProgressPublisher.publishEvent(
                        Map.of(
                            "event", "task_started", "payload", getTaskStartedPayload(event.getTaskExecutionId())));

                    jobProgressPublisher.requestSnapshot();
                }));

        handles.add(
            jobSyncExecutor.addTaskExecutionCompleteListener(
                jobId, (event) -> {
                    TaskExecution taskExecution = event.getTaskExecution();

                    if (!isPausing(jobId, taskExecution)) {
                        jobProgressPublisher.publishEvent(
                            Map.of("event", "task_completed", "payload", getTaskLifecyclePayload(taskExecution)));
                    }

                    jobProgressPublisher.requestSnapshot();
                }));

        handles.add(
            jobSyncExecutor.addErrorListener(jobId, (event) -> {
                if (log.isDebugEnabled()) {
                    log.debug("Received error event for job {}: {}", jobId, event);
                }

                if (event instanceof TaskExecutionErrorEvent taskExecutionErrorEvent) {
                    jobProgressPublisher.publishEvent(
                        Map.of(
                            "event", "task_failed",
                            "payload", getTaskLifecyclePayload(taskExecutionErrorEvent.getTaskExecution())));

                    jobProgressPublisher.requestSnapshot();
                }
            }));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        handles.add(
            clusterElementCallRecorder.addListener(
                jobId, (event) -> {
                    jobProgressPublisher.publishEvent(
                        Map.of(
                            "event", getClusterElementEventName(event.type()),
                            "payload", getClusterElementCallPayload(event)));

                    jobProgressPublisher.requestSnapshot();
                }));

        handles.add(jobSyncExecutor.addSseStreamBridge(jobId, sseStreamBridge));

        return handles;
    }

    private static Map<String, Object> getClusterElementCallPayload(ClusterElementCallEvent clusterElementCallEvent) {
        ClusterElementCall clusterElementCall = clusterElementCallEvent.call();

        ClusterElementCall.Status status = clusterElementCall.status();

        Map<String, Object> payload = new HashMap<>();

        payload.put("name", clusterElementCall.workflowNodeName());
        payload.put("taskExecutionId", String.valueOf(clusterElementCallEvent.taskExecutionId()));
        payload.put("status", status.name());
        payload.put("startDate", String.valueOf(clusterElementCall.startDate()));

        if (clusterElementCall.endDate() != null) {
            payload.put("endDate", String.valueOf(clusterElementCall.endDate()));
        }

        if (clusterElementCall.error() != null) {
            payload.put("error", clusterElementCall.error());
        }

        ClusterElementCallRecord clusterElementCallRecord = clusterElementCallEvent.record();

        ClusterElementCallRecord.Status callStatus = clusterElementCallRecord.status();

        payload.put("callId", clusterElementCallRecord.id());
        payload.put("callStatus", callStatus.name());

        putIfNotNull(payload, "parentCallId", clusterElementCallRecord.parentId());
        putIfNotNull(payload, "componentName", clusterElementCallRecord.componentName());
        putIfNotNull(payload, "toolName", clusterElementCallRecord.toolName());

        if (clusterElementCallRecord.startDate() != null) {
            payload.put("callStartDate", String.valueOf(clusterElementCallRecord.startDate()));
        }

        if (clusterElementCallRecord.endDate() != null) {
            payload.put("callEndDate", String.valueOf(clusterElementCallRecord.endDate()));
        }

        putIfNotNull(payload, "callError", clusterElementCallRecord.error());

        if (clusterElementCallRecord.status() == ClusterElementCallRecord.Status.STARTED) {
            putIfNotNull(payload, "input", clusterElementCallRecord.input());
        }

        putIfNotNull(payload, "output", clusterElementCallRecord.output());

        return payload;
    }

    private static void putIfNotNull(Map<String, Object> payload, String key, Object value) {
        if (value != null) {
            payload.put(key, value);
        }
    }

    private static String getClusterElementEventName(ClusterElementCallEvent.Type type) {
        return switch (type) {
            case STARTED -> "cluster_element_started";
            case COMPLETED -> "cluster_element_completed";
            case FAILED -> "cluster_element_failed";
            case BLOCKED -> "cluster_element_blocked";
            case REDACTED -> "cluster_element_redacted";
            case WITHHELD -> "cluster_element_withheld";
            case DENIED -> "cluster_element_denied";
        };
    }

    private Map<String, Object> getTaskStartedPayload(long taskExecutionId) {
        Map<String, Object> payload = new HashMap<>();

        payload.put("taskExecutionId", String.valueOf(taskExecutionId));

        try {
            TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

            payload.put("name", taskExecution.getName());
        } catch (Exception exception) {
            if (log.isTraceEnabled()) {
                log.trace("Failed to resolve task execution {}: {}", taskExecutionId, exception.getMessage());
            }
        }

        return payload;
    }

    private static Map<String, Object> getTaskLifecyclePayload(TaskExecution taskExecution) {
        Map<String, Object> payload = new HashMap<>();

        payload.put("taskExecutionId", String.valueOf(taskExecution.getId()));
        payload.put("name", taskExecution.getName());
        payload.put("status", String.valueOf(taskExecution.getStatus()));

        if (taskExecution.getStartDate() != null) {
            payload.put("startDate", String.valueOf(taskExecution.getStartDate()));
        }

        if (taskExecution.getEndDate() != null) {
            payload.put("endDate", String.valueOf(taskExecution.getEndDate()));
        }

        ExecutionError executionError = taskExecution.getError();

        if (executionError != null) {
            payload.put("error", Objects.toString(executionError.getMessage(), "An error occurred"));
        }

        return payload;
    }

    private void unregisterListeners(List<AutoCloseable> handles) {
        if (handles != null) {
            for (AutoCloseable handle : handles) {
                try {
                    handle.close();
                } catch (Exception exception) {
                    if (log.isTraceEnabled()) {
                        log.trace(exception.getMessage(), exception);
                    }
                }
            }
        }
    }

    private record DefinitionResult(String title, String icon) {
    }

    private record JobStream(
        String key, SseStreamBridge sseStreamBridge, JobProgressPublisher jobProgressPublisher,
        List<AutoCloseable> handles) {
    }

    private final class JobProgressPublisher implements AutoCloseable {

        private static final long SNAPSHOT_INTERVAL_MILLIS = 500;

        private final Executor delayedExecutor = CompletableFuture.delayedExecutor(
            SNAPSHOT_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
        private final long jobId;
        private final Object lock = new Object();
        private final AtomicBoolean pending = new AtomicBoolean();
        private final AtomicBoolean scheduled = new AtomicBoolean();
        private final SseStreamBridge sseStreamBridge;
        private final String tenantId;

        private boolean closed;

        private JobProgressPublisher(long jobId, String tenantId, SseStreamBridge sseStreamBridge) {
            this.jobId = jobId;
            this.sseStreamBridge = sseStreamBridge;
            this.tenantId = tenantId;
        }

        @Override
        public void close() {
            synchronized (lock) {
                closed = true;
            }
        }

        private void publishEvent(Map<String, ?> event) {
            synchronized (lock) {
                if (!closed) {
                    sseStreamBridge.onEvent(event);
                }
            }
        }

        private void requestSnapshot() {
            if (!sseStreamBridge.receivesProgress()) {
                return;
            }

            pending.set(true);

            scheduleSnapshot();
        }

        private void scheduleSnapshot() {
            if (!scheduled.compareAndSet(false, true)) {
                return;
            }

            delayedExecutor.execute(() -> TenantContext.runWithTenantId(tenantId, this::publishPendingSnapshot));
        }

        private void publishPendingSnapshot() {
            try {
                pending.set(false);

                publishSnapshot();
            } finally {
                scheduled.set(false);

                if (pending.get()) {
                    scheduleSnapshot();
                }
            }
        }

        private void publishSnapshot() {
            synchronized (lock) {
                if (closed) {
                    return;
                }
            }

            WorkflowTestExecutionDTO snapshot;

            try {
                snapshot = getJobProgressSnapshot(jobId);
            } catch (RuntimeException exception) {
                if (log.isTraceEnabled()) {
                    log.trace("Unable to build progress snapshot for job {}: {}", jobId, exception.getMessage());
                }

                return;
            }

            synchronized (lock) {
                if (!closed) {
                    sseStreamBridge.onEvent(Map.of("event", "progress", "payload", snapshot));
                }
            }
        }
    }

    private record RunEnd(@Nullable JobDTO jobDTO, @Nullable List<Map<String, Object>> pauseEvents) {
    }

    private record TestRunOwner(String tenantId, String workflowId, @Nullable String userLogin) {
    }

    private record WorkflowTestParameters(
        JobParametersDTO jobParametersDTO, @Nullable TriggerExecutionDTO triggerExecutionDTO,
        @Nullable String triggerName, TriggerDataSource triggerDataSource, @Nullable Object triggerOutput) {
    }
}
