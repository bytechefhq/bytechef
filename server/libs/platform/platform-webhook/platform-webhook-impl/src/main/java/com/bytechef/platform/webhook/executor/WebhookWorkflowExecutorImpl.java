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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.AppEventComponentDefinition;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.webhook.exception.WebhookErrorType;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry.Registration;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent.WebhookParameters;
import com.bytechef.platform.workflow.execution.PendingWebhookEnables;
import com.bytechef.platform.workflow.execution.SuspendingTasks;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongConsumer;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
public class WebhookWorkflowExecutorImpl implements WebhookWorkflowExecutor {

    private static final String DEFAULT_RESPONSE_TYPE = "DEFAULT";
    private static final String RESPONSE_TYPE = "responseType";
    private static final String TIMEOUT = "timeout";

    private static final String SUSPENDING_TASK_MESSAGE =
        "Workflows that return a synchronous response can't contain steps that pause the run, such as approval " +
            "or wait steps. Step '%s' (%s) would pause it. Use a trigger that responds asynchronously, or remove " +
            "the step.";
    private static final String TRIGGER_NOT_CALLABLE_MESSAGE =
        "Trigger '%s' can't be called at its webhook address. Fire its App Event instead.";

    private static final Logger log = LoggerFactory.getLogger(WebhookWorkflowExecutorImpl.class);

    private final Evaluator evaluator;
    private final ApplicationEventPublisher eventPublisher;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final JobSyncExecutor jobSyncExecutor;
    private final PendingWebhookEnables pendingWebhookEnables;
    private final PrincipalJobFacade principalJobFacade;
    private final SseStreamBridgeRegistry sseStreamBridgeRegistry;
    private final @Nullable SuspendedJobResumer suspendedJobResumer;
    private final TaskFileStorage taskFileStorage;
    private final TriggerDefinitionService triggerDefinitionService;
    private final WebhookWorkflowSyncExecutor webhookWorkflowSyncExecutor;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public WebhookWorkflowExecutorImpl(
        CacheManager cacheManager, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        JobSyncExecutor jobSyncExecutor, PrincipalJobFacade principalJobFacade,
        SseStreamBridgeRegistry sseStreamBridgeRegistry, @Nullable SuspendedJobResumer suspendedJobResumer,
        WebhookWorkflowSyncExecutor webhookWorkflowSyncExecutor, TaskFileStorage taskFileStorage,
        TriggerDefinitionService triggerDefinitionService,
        WorkflowService workflowService) {

        this.evaluator = evaluator;
        this.eventPublisher = eventPublisher;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.jobSyncExecutor = jobSyncExecutor;
        this.pendingWebhookEnables = new PendingWebhookEnables(cacheManager);
        this.principalJobFacade = principalJobFacade;
        this.sseStreamBridgeRegistry = sseStreamBridgeRegistry;
        this.suspendedJobResumer = suspendedJobResumer;
        this.taskFileStorage = taskFileStorage;
        this.triggerDefinitionService = triggerDefinitionService;
        this.webhookWorkflowSyncExecutor = webhookWorkflowSyncExecutor;
        this.workflowService = workflowService;
    }

    @Override
    public void executeAsync(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {
        checkTriggerCallable(workflowExecutionId);

        eventPublisher.publishEvent(
            new TriggerWebhookEvent(new WebhookParameters(workflowExecutionId, webhookRequest)));
    }

    @Override
    public CompletableFuture<Void> executeAsync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, SseStreamBridge sseStreamBridge) {

        return executeAsync(workflowExecutionId, webhookRequest, Map.of(), sseStreamBridge);
    }

    public static String suspendingTaskMessage(String taskName, String taskType) {
        return SUSPENDING_TASK_MESSAGE.formatted(taskName, taskType);
    }

    @Override
    public @Nullable Object executeSync(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {
        return executeSync(workflowExecutionId, webhookRequest, Map.of(), jobId -> {});
    }

    @Override
    public @Nullable Object executeSync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, LongConsumer jobIdListener) {

        return executeSync(workflowExecutionId, webhookRequest, Map.of(), jobIdListener);
    }

    @Override
    public @Nullable Object executeSync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata) {

        return executeSync(workflowExecutionId, webhookRequest, metadata, jobId -> {});
    }

    @Override
    public long executeStreamed(
        String workflowId, long jobPrincipalId, PlatformType platformType, Map<String, ?> inputs,
        Map<String, ?> metadata, SseStreamBridge sseStreamBridge, LongConsumer jobCreatedCallback) {

        Map<String, Object> jobMetadata = new HashMap<>(metadata);

        jobMetadata.put(MetadataConstants.STREAMED_EXECUTION, true);

        AtomicReference<@Nullable Registration> registrationReference = new AtomicReference<>();
        boolean started = false;

        try {
            long jobId = principalJobFacade.createJob(
                new JobParametersDTO(workflowId, inputs, jobMetadata), jobPrincipalId, platformType,
                createdJobId -> {
                    registrationReference.set(sseStreamBridgeRegistry.register(createdJobId, sseStreamBridge));

                    jobCreatedCallback.accept(createdJobId);
                });

            started = true;

            Registration registration = Objects.requireNonNull(registrationReference.get(), "registration");

            CompletionStage<Void> completion = registration.completion();

            completion.whenComplete((result, throwable) -> registration.close());

            return jobId;
        } finally {
            Registration registration = registrationReference.get();

            if (!started && registration != null) {
                registration.close();
            }
        }
    }

    private @Nullable Object executeSync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata,
        LongConsumer jobIdListener) {

        checkTriggerCallable(workflowExecutionId);

        Object outputs;

        String workflowId = getWorkflowId(workflowExecutionId);

        findSuspendingTask(workflowId).ifPresent(workflowTask -> {
            throw new ConfigurationException(
                suspendingTaskMessage(workflowTask.getName(), workflowTask.getType()),
                WebhookErrorType.SUSPENDING_TASK_IN_SYNC_EXECUTION);
        });

        TriggerOutput triggerOutput = webhookWorkflowSyncExecutor.execute(workflowExecutionId, webhookRequest);

        Map<String, ?> inputMap = getInputMap(workflowExecutionId);

        Duration timeout = getTimeout(workflowExecutionId, workflowId, inputMap);

        if (!triggerOutput.batch() && triggerOutput.value() instanceof Collection<?> triggerOutputValues) {
            List<Map<String, ?>> outputsList = new ArrayList<>();

            for (Object triggerOutputValue : triggerOutputValues) {
                AtomicReference<@Nullable Object> collectedWebhookResponse = new AtomicReference<>();

                Job job = executeSyncJob(
                    workflowExecutionId, workflowId, inputMap, triggerOutputValue, metadata, collectedWebhookResponse,
                    timeout, jobIdListener);

                Object webhookResponse = collectedWebhookResponse.get();

                if (webhookResponse != null) {
                    long jobId = Validate.notNull(job.getId(), "id");

                    job.setOutputs(
                        taskFileStorage.storeJobOutputs(
                            jobId, Map.of(MetadataConstants.WEBHOOK_RESPONSE, webhookResponse)));
                }

                outputsList.add(taskFileStorage.readJobOutputs(job.getOutputs()));
            }

            outputs = outputsList;
        } else {
            AtomicReference<@Nullable Object> collectedWebhookResponse = new AtomicReference<>();

            Job job = executeSyncJob(
                workflowExecutionId, workflowId, inputMap, triggerOutput.value(), metadata, collectedWebhookResponse,
                timeout,
                jobIdListener);

            Object webhookResponse = collectedWebhookResponse.get();

            if (webhookResponse != null) {
                long jobId = Validate.notNull(job.getId(), "id");

                job.setOutputs(
                    taskFileStorage.storeJobOutputs(
                        jobId, Map.of(MetadataConstants.WEBHOOK_RESPONSE, webhookResponse)));

                outputs = taskFileStorage.readJobOutputs(job.getOutputs());
            } else {
                outputs = job.getOutputs() == null ? null : taskFileStorage.readJobOutputs(job.getOutputs());
            }
        }

        return outputs;
    }

    @Override
    public CompletableFuture<Void> stream(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, SseStreamBridge sseStreamBridge) {

        return stream(workflowExecutionId, webhookRequest, Map.of(), sseStreamBridge);
    }

    @Override
    public CompletableFuture<Void> stream(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata,
        SseStreamBridge sseStreamBridge) {

        if (isWorkflowDisabled(workflowExecutionId)) {
            sseStreamBridge.onError(new IllegalStateException("Workflow is disabled."));

            return CompletableFuture.completedFuture(null);
        }

        try {
            checkTriggerCallable(workflowExecutionId);
        } catch (ConfigurationException configurationException) {
            sseStreamBridge.onError(configurationException);

            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Void> future = executeAsync(
            workflowExecutionId, webhookRequest, metadata, sseStreamBridge);

        future.whenComplete((unused, throwable) -> {
            if (throwable != null) {
                sseStreamBridge.onError(throwable);
            } else {
                sseStreamBridge.onComplete();
            }
        });

        return future;
    }

    @Override
    public JobResumeOutcome resumeStreaming(
        String resumeId, Map<String, Object> data, SseStreamBridge sseStreamBridge) {

        return resumeStreaming(resumeId, data, null, sseStreamBridge);
    }

    @Override
    public JobResumeOutcome resumeStreaming(
        String resumeId, Map<String, Object> data, @Nullable Responder responder, SseStreamBridge sseStreamBridge) {

        if (suspendedJobResumer == null) {
            throw new IllegalStateException("Resuming a suspended job is not available in this server");
        }

        return suspendedJobResumer.resumeStreaming(resumeId, data, responder, sseStreamBridge, registration -> {});
    }

    @Override
    public WebhookTriggerFlags getWebhookTriggerFlags(WorkflowExecutionId workflowExecutionId) {
        WorkflowNodeType workflowNodeType = getTriggerType(workflowExecutionId);

        return triggerDefinitionService.getWebhookTriggerFlags(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());
    }

    @Override
    public WorkflowNodeType getTriggerType(WorkflowExecutionId workflowExecutionId) {
        Workflow workflow = workflowService.getWorkflow(getWorkflowId(workflowExecutionId));

        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(workflowExecutionId.getTriggerName(), workflow);

        return WorkflowNodeType.ofType(workflowTrigger.getType());
    }

    @Override
    public Optional<WebhookTriggerFlags> fetchPendingWebhookTriggerFlags(WorkflowExecutionId workflowExecutionId) {
        return pendingWebhookEnables.fetch(workflowExecutionId)
            .filter(pendingWebhookEnable -> !isTriggerLive(workflowExecutionId))
            .map(pendingWebhookEnable -> triggerDefinitionService.getWebhookTriggerFlags(
                pendingWebhookEnable.componentName(), pendingWebhookEnable.componentVersion(),
                pendingWebhookEnable.triggerName()));
    }

    @Override
    public boolean hasStreamingTask(WorkflowExecutionId workflowExecutionId) {
        Workflow workflow = workflowService.getWorkflow(getWorkflowId(workflowExecutionId));

        return workflow.getTasks(true)
            .stream()
            .map(WorkflowTask::getType)
            .filter(Objects::nonNull)
            .anyMatch(type -> type.toLowerCase()
                .contains("stream"));
    }

    @Override
    public boolean hasSuspendingTask(WorkflowExecutionId workflowExecutionId) {
        Optional<WorkflowTask> suspendingTask = findSuspendingTask(getWorkflowId(workflowExecutionId));

        return suspendingTask.isPresent();
    }

    @Override
    public boolean isWorkflowDisabled(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor =
            jobPrincipalAccessorRegistry.getJobPrincipalAccessor(workflowExecutionId.getType());

        if (!jobPrincipalAccessor.isWorkflowEnabled(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid())) {

            return true;
        }

        Workflow workflow = workflowService.getWorkflow(getWorkflowId(workflowExecutionId));

        Optional<WorkflowTrigger> workflowTriggerOptional = WorkflowTrigger.fetch(
            workflow, workflowExecutionId.getTriggerName());

        return workflowTriggerOptional.map(workflowTrigger -> !workflowTrigger.isEnabled())
            .orElse(false);
    }

    @Override
    public void stopSyncJob(long jobId) {
        jobSyncExecutor.stopJob(jobId);
    }

    private CompletableFuture<Void> executeAsync(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, Map<String, ?> metadata,
        SseStreamBridge sseStreamBridge) {

        checkTriggerCallable(workflowExecutionId);

        TriggerOutput triggerOutput = webhookWorkflowSyncExecutor.execute(workflowExecutionId, webhookRequest);

        String workflowId = getWorkflowId(workflowExecutionId);
        Map<String, ?> inputMap = getInputMap(workflowExecutionId);

        if (!triggerOutput.batch() && triggerOutput.value() instanceof Collection<?>) {
            throw new IllegalStateException("Trigger output value must not be a collection");
        }

        Map<String, Object> inputs = new HashMap<>(inputMap);

        inputs.put(workflowExecutionId.getTriggerName(), triggerOutput.value());
        inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, workflowExecutionId.getTriggerName());

        Map<String, Object> jobMetadata = new HashMap<>(metadata);

        jobMetadata.put(MetadataConstants.STREAMED_EXECUTION, true);

        long jobId = TenantContext.callWithTenantId(
            workflowExecutionId.getTenantId(),
            () -> principalJobFacade.createJob(
                new JobParametersDTO(workflowId, inputs, jobMetadata),
                workflowExecutionId.getJobPrincipalId(),
                workflowExecutionId.getType()));

        Registration registration = sseStreamBridgeRegistry.register(jobId, sseStreamBridge);

        sseStreamBridge.onEvent(Map.of("event", "start", "payload", Map.of("jobId", String.valueOf(jobId))));

        CompletionStage<Void> completion = registration.completion();

        CompletionStage<Void> closedCompletion = completion.whenComplete(
            (result, throwable) -> registration.close());

        return closedCompletion.toCompletableFuture();
    }

    private Job executeSyncJob(
        WorkflowExecutionId workflowExecutionId, String workflowId, Map<String, ?> inputMap, Object triggerOutputValue,
        Map<String, ?> metadata, AtomicReference<@Nullable Object> collectedWebhookResponse,
        @Nullable Duration timeout, LongConsumer jobIdListener) {

        long jobId = jobSyncExecutor.startJob(
            createJobParameters(workflowExecutionId, workflowId, inputMap, triggerOutputValue, metadata),
            jobParameters -> principalJobFacade.createSyncJob(
                jobParameters, workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getType()));

        jobIdListener.accept(jobId);

        return jobSyncExecutor.awaitJob(
            jobId, true,
            taskExecutionCompleteEvent -> collectWebhookResponse(taskExecutionCompleteEvent, collectedWebhookResponse),
            timeout);
    }

    @Override
    public @Nullable WebhookResponse getWebhookResponse(WorkflowExecutionId workflowExecutionId) {
        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(
            workflowExecutionId.getTriggerName(), workflowService.getWorkflow(getWorkflowId(workflowExecutionId)));

        Map<String, ?> rawParameters = workflowTrigger.getParameters();

        Object responseType = rawParameters.get(RESPONSE_TYPE);

        if (responseType == null || Objects.equals(responseType, DEFAULT_RESPONSE_TYPE)) {
            return null;
        }

        Map<String, ?> parameters = workflowTrigger.evaluateParameters(
            getInputMap(workflowExecutionId), evaluator, true);

        return webhookWorkflowSyncExecutor.executeWebhookResponse(
            WorkflowNodeType.ofType(workflowTrigger.getType()), parameters);
    }

    @Override
    public WebhookValidateResponse validate(WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {
        return webhookWorkflowSyncExecutor.validate(workflowExecutionId, webhookRequest);
    }

    @Override
    public WebhookValidateResponse validateOnEnable(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {

        return webhookWorkflowSyncExecutor.validateOnEnable(workflowExecutionId, webhookRequest);
    }

    @Override
    public WebhookValidateResponse validatePendingEnable(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest) {

        return pendingWebhookEnables.fetch(workflowExecutionId)
            .map(pendingWebhookEnable -> webhookWorkflowSyncExecutor.validateOnEnable(
                workflowExecutionId, pendingWebhookEnable, webhookRequest))
            .orElseGet(WebhookValidateResponse::badRequest);
    }

    private void checkTriggerCallable(WorkflowExecutionId workflowExecutionId) {
        WorkflowNodeType triggerType = getTriggerType(workflowExecutionId);

        if (AppEventComponentDefinition.isAppEventTrigger(triggerType)) {
            throw new ConfigurationException(
                TRIGGER_NOT_CALLABLE_MESSAGE.formatted(workflowExecutionId.getTriggerName()),
                WebhookErrorType.TRIGGER_NOT_CALLABLE);
        }
    }

    private void collectWebhookResponse(
        TaskExecutionCompleteEvent taskExecutionCompleteEvent,
        AtomicReference<@Nullable Object> collectedWebhookResponse) {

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
    private static JobParametersDTO createJobParameters(
        WorkflowExecutionId workflowExecutionId, String workflowId, Map<String, ?> inputMap,
        Object triggerOutputValue, Map<String, ?> metadata) {

        Map<String, Object> concat = MapUtils.concat(
            (Map<String, Object>) inputMap,
            Map.of(
                workflowExecutionId.getTriggerName(), triggerOutputValue,
                JobInputConstants.TRIGGER_NAME_INPUT, workflowExecutionId.getTriggerName()));

        return new JobParametersDTO(workflowId, concat, metadata);
    }

    private Map<String, ?> getInputMap(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        return jobPrincipalAccessor.getInputMap(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }

    private @Nullable Duration getTimeout(
        WorkflowExecutionId workflowExecutionId, String workflowId, Map<String, ?> inputMap) {

        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(
            workflowExecutionId.getTriggerName(), workflowService.getWorkflow(workflowId));

        Map<String, ?> parameters = workflowTrigger.evaluateParameters(inputMap, evaluator, true);

        Long timeout = NumberUtils.asLong(parameters.get(TIMEOUT));

        if (timeout == null || timeout <= 0) {
            return null;
        }

        return Duration.ofMillis(timeout);
    }

    private Optional<WorkflowTask> findSuspendingTask(String workflowId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        return workflow.getTasks(true)
            .stream()
            .filter(SuspendingTasks::isSuspending)
            .findFirst();
    }

    private boolean isTriggerLive(WorkflowExecutionId workflowExecutionId) {
        try {
            if (isWorkflowDisabled(workflowExecutionId)) {
                return false;
            }

            Workflow workflow = workflowService.getWorkflow(getWorkflowId(workflowExecutionId));

            Optional<WorkflowTrigger> workflowTrigger = WorkflowTrigger.fetch(
                workflow, workflowExecutionId.getTriggerName());

            return workflowTrigger.isPresent();
        } catch (RuntimeException exception) {
            if (log.isDebugEnabled()) {
                log.debug("Trigger of workflowExecutionId={} is not visible yet", workflowExecutionId, exception);
            }

            return false;
        }
    }

    private String getWorkflowId(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        if (workflowExecutionId.getJobPrincipalId() == -1) {
            return jobPrincipalAccessor.getLastWorkflowId(workflowExecutionId.getWorkflowUuid());
        }

        return jobPrincipalAccessor.getWorkflowId(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }
}
