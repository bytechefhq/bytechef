/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflowRun;
import com.bytechef.ee.automation.app.dto.AppWorkflowDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunStatus;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.WorkflowReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppWorkflowSchemas;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.JobExecutionErrors;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Runs the workflows bound to the calling app. The facade is deliberately not transactional: a run is waited for up to
 * the configured limit, and the job is created as the app request, not as a system actor.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class AppWorkflowExecutionFacadeImpl implements AppWorkflowExecutionFacade {

    private static final Logger log = LoggerFactory.getLogger(AppWorkflowExecutionFacadeImpl.class);

    private final AppCallableWorkflowResolver appCallableWorkflowResolver;
    private final ApplicationProperties applicationProperties;
    private final ObjectProvider<ApprovalTokens> approvalTokensObjectProvider;
    private final AppInstanceService appInstanceService;
    private final AppReachResolver appReachResolver;
    private final AppService appService;
    private final AppWorkflowService appWorkflowService;
    private final JobCompletionAwaiter jobCompletionAwaiter;
    private final JobService jobService;
    private final PrincipalJobFacade principalJobFacade;
    private final @Nullable String publicUrl;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final ExternalInvocationRecorder toolExecutionRecorder;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AppWorkflowExecutionFacadeImpl(
        AppCallableWorkflowResolver appCallableWorkflowResolver, ApplicationProperties applicationProperties,
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider, AppInstanceService appInstanceService,
        AppReachResolver appReachResolver, AppService appService, AppWorkflowService appWorkflowService,
        JobCompletionAwaiter jobCompletionAwaiter,
        JobService jobService,
        PrincipalJobFacade principalJobFacade, @Value("${bytechef.public-url:#{null}}") @Nullable String publicUrl,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        ExternalInvocationRecorder toolExecutionRecorder, UserService userService) {

        this.appCallableWorkflowResolver = appCallableWorkflowResolver;
        this.applicationProperties = applicationProperties;
        this.approvalTokensObjectProvider = approvalTokensObjectProvider;
        this.appInstanceService = appInstanceService;
        this.appReachResolver = appReachResolver;
        this.appService = appService;
        this.appWorkflowService = appWorkflowService;
        this.jobCompletionAwaiter = jobCompletionAwaiter;
        this.jobService = jobService;
        this.principalJobFacade = principalJobFacade;
        this.publicUrl = publicUrl;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.toolExecutionRecorder = toolExecutionRecorder;
        this.userService = userService;
    }

    @Override
    public AppWorkflowRunDTO executeWorkflow(
        String workflowKey, Map<String, Object> input, @Nullable Integer waitSeconds) {

        AppPrincipal principal = AppPrincipal.getCurrent();
        AppInstance appInstance =
            AppInstanceAccessChecks.getEnabledAppInstance(principal, appInstanceService, appService);

        String workflowName = AppInvocationTexts.toName(workflowKey);

        AppReach appReach = appReachResolver.getReach(appInstance);

        List<WorkflowReach> workflowReaches = appReach.getWorkflows(workflowName);

        if (workflowReaches.isEmpty()) {
            throw new ConfigurationException(
                "No workflow is bound to the app under '%s'".formatted(workflowName),
                AppErrorType.APP_WORKFLOW_NOT_FOUND);
        }

        ReachedWorkflow reachedWorkflow = getReachedWorkflow(appInstance, workflowReaches);

        CallableWorkflow callableWorkflow = reachedWorkflow.callableWorkflow();
        WorkflowReach workflowReach = reachedWorkflow.workflowReach();

        Long projectDeploymentId = Objects.requireNonNull(workflowReach.projectDeploymentId());

        Duration wait = resolveWait(waitSeconds);

        boolean byteChef = AppInstanceAccessChecks.isByteChef(appInstance);
        Map<String, Object> callInput = new HashMap<>(input);

        if (byteChef) {
            callInput.remove(AppWorkflowSchemas.CALLER_PROPERTY);
        }

        checkInput(workflowKey, projectDeploymentId, callableWorkflow, callInput, byteChef);

        if (byteChef) {
            callInput.put(AppWorkflowSchemas.CALLER_PROPERTY, getCaller(principal));
        }

        Map<String, Object> inputs = new HashMap<>(callableWorkflow.deploymentInputs());

        inputs.put(callableWorkflow.triggerName(), callInput);
        inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, callableWorkflow.triggerName());

        long start = System.nanoTime();

        long jobId = principalJobFacade.createJob(
            new JobParametersDTO(callableWorkflow.workflowId(), inputs, AppRunMetadata.of(principal)),
            projectDeploymentId, PlatformType.AUTOMATION);

        String runId = null;
        AppWorkflowRunDTO appWorkflowRunDTO;

        try {
            AppWorkflowRun appWorkflowRun = appWorkflowService.createRun(
                appInstance.getId(), workflowKey, jobId, byteChef ? principal.userId() : null);

            runId = appWorkflowRun.getRunId();

            appWorkflowRunDTO = toRunDTO(appWorkflowRun, awaitJob(jobId, wait));
        } catch (RuntimeException runtimeException) {
            recordFailure(principal, appInstance, workflowKey, jobId, runId, runtimeException,
                Duration.ofNanos(System.nanoTime() - start));

            throw runtimeException;
        }

        record(
            principal, appInstance, workflowKey, jobId, appWorkflowRunDTO, Duration.ofNanos(System.nanoTime() - start));

        return byteChef ? toViewerDTO(appWorkflowRunDTO) : appWorkflowRunDTO;
    }

    @Override
    public AppWorkflowRunDTO getWorkflowRun(String runId) {
        AppPrincipal principal = AppPrincipal.getCurrent();
        AppInstance appInstance =
            AppInstanceAccessChecks.getEnabledAppInstance(principal, appInstanceService, appService);

        boolean byteChef = AppInstanceAccessChecks.isByteChef(appInstance);

        Optional<AppWorkflowRun> fetchedRun;

        if (byteChef) {
            AppUser user = AppInstanceAccessChecks.requireUser(principal);

            fetchedRun = appWorkflowService.fetchRun(appInstance.getId(), runId, user.id());
        } else {
            fetchedRun = appWorkflowService.fetchRun(appInstance.getId(), runId);
        }

        AppWorkflowRun appWorkflowRun = fetchedRun.orElseThrow(() -> runNotFound(runId));
        Job job = jobService.fetchJob(appWorkflowRun.getJobId())
            .orElseThrow(() -> runNotFound(runId));

        AppWorkflowRunDTO appWorkflowRunDTO = toRunDTO(appWorkflowRun, job);

        return byteChef ? toViewerDTO(appWorkflowRunDTO) : appWorkflowRunDTO;
    }

    @Override
    public List<AppWorkflowDTO> getWorkflows() {
        AppInstance appInstance = AppInstanceAccessChecks.getEnabledAppInstance(
            AppPrincipal.getCurrent(), appInstanceService, appService);

        AppReach appReach = appReachResolver.getReach(appInstance);

        Map<String, AppWorkflowDTO> workflows = new TreeMap<>();

        for (WorkflowReach workflowReach : appReach.getWorkflows()) {
            String workflowKey = workflowReach.key();

            if (workflows.containsKey(workflowKey)) {
                continue;
            }

            AppWorkflowDTO workflow;

            try {
                ReachedWorkflow reachedWorkflow = getReachedWorkflow(
                    appInstance, appReach.getWorkflows(workflowKey));

                workflow = toWorkflowDTO(workflowKey, reachedWorkflow.callableWorkflow());
            } catch (ConfigurationException configurationException) {
                workflow = new AppWorkflowDTO(workflowKey, workflowKey, null, null, null, false);
            }

            workflows.put(workflowKey, workflow);
        }

        return List.copyOf(workflows.values());
    }

    private ReachedWorkflow getReachedWorkflow(AppInstance appInstance, List<WorkflowReach> workflowReaches) {
        @Nullable
        ConfigurationException firstException = null;

        for (WorkflowReach workflowReach : workflowReaches) {
            try {
                CallableWorkflow callableWorkflow = appCallableWorkflowResolver.getCallableWorkflow(
                    appInstance.getWorkspaceId(), appInstance.getEnvironment(), workflowReach);

                return new ReachedWorkflow(workflowReach, callableWorkflow);
            } catch (ConfigurationException configurationException) {
                if (firstException == null) {
                    firstException = configurationException;
                }
            }
        }

        throw Objects.requireNonNull(firstException);
    }

    private Job awaitJob(long jobId, Duration wait) {
        if (wait.isZero()) {
            return jobService.getJob(jobId);
        }

        try {
            return jobCompletionAwaiter.await(jobId, wait)
                .join();
        } catch (CompletionException completionException) {
            if (completionException.getCause() instanceof TimeoutException) {
                return jobService.getJob(jobId);
            }

            throw completionException;
        }
    }

    private void checkInput(
        String workflowKey, Long projectDeploymentId, CallableWorkflow callableWorkflow, Map<String, Object> input,
        boolean closedSchemaRequired) {

        List<String> errors;

        try {
            if (closedSchemaRequired) {
                AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(callableWorkflow.inputSchema()));
            }

            errors = AppWorkflowSchemas.validate(callableWorkflow.inputSchema(), input);
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn(
                "The input schema of workflow '{}' of deployment {} cannot be read", workflowKey,
                projectDeploymentId, illegalArgumentException);

            throw new ConfigurationException(
                "The input schema of workflow '%s' cannot be read".formatted(workflowKey), illegalArgumentException,
                AppErrorType.APP_WORKFLOW_UNAVAILABLE);
        }

        if (!errors.isEmpty()) {
            throw new ConfigurationException(
                "Invalid input for workflow '%s': %s".formatted(workflowKey, String.join("; ", errors)),
                AppErrorType.APP_WORKFLOW_INPUT_INVALID);
        }
    }

    private Map<String, Object> getCaller(AppPrincipal principal) {
        AppUser appUser = AppInstanceAccessChecks.requireUser(principal);

        User user = userService.fetchUser(appUser.id())
            .orElseThrow(() -> new AccessDeniedException("The signed-in user no longer exists"));

        String name = Stream.of(user.getFirstName(), user.getLastName())
            .filter(part -> part != null && !part.isBlank())
            .collect(Collectors.joining(" "));

        return Map.of("id", appUser.id(), "login", appUser.login(), "name", name.isEmpty() ? appUser.login() : name);
    }

    private void record(
        AppPrincipal principal, AppInstance appInstance, String workflowKey, long jobId,
        AppWorkflowRunDTO appWorkflowRunDTO, Duration duration) {

        ExternalInvocationEvent.Builder builder = eventBuilder(principal, appInstance, workflowKey, jobId, duration);

        switch (appWorkflowRunDTO.status()) {
            case FAILED -> builder.status(ExternalInvocationStatus.ERROR)
                .errorMessage(AppInvocationTexts.withoutNul(appWorkflowRunDTO.errorMessage()));
            case APPROVAL_REQUIRED -> builder.status(ExternalInvocationStatus.APPROVAL_REQUIRED);
            default -> builder.status(ExternalInvocationStatus.SUCCESS);
        }

        toolExecutionRecorder.record(builder.build());
    }

    private void recordFailure(
        AppPrincipal principal, AppInstance appInstance, String workflowKey, long jobId, @Nullable String runId,
        RuntimeException runtimeException, Duration duration) {

        String errorMessage = Objects.requireNonNullElse(
            runtimeException.getMessage(), runtimeException.getClass()
                .getSimpleName());

        if (runId != null) {
            errorMessage = "Run %s: %s".formatted(runId, errorMessage);
        }

        ExternalInvocationEvent.Builder builder = eventBuilder(principal, appInstance, workflowKey, jobId, duration)
            .status(ExternalInvocationStatus.ERROR)
            .errorType(runtimeException.getClass()
                .getName())
            .errorMessage(AppInvocationTexts.withoutNul(errorMessage));

        try {
            toolExecutionRecorder.record(builder.build());
        } catch (RuntimeException recordException) {
            runtimeException.addSuppressed(recordException);
        }
    }

    private ExternalInvocationEvent.Builder eventBuilder(
        AppPrincipal principal, AppInstance appInstance, String workflowKey, long jobId, Duration duration) {

        return ExternalInvocationEvent
            .builder(PlatformType.AUTOMATION, ExternalInvocationSource.APP_WORKFLOW, ExternalInvocationKind.WORKFLOW,
                workflowKey)
            .appId(appInstance.getAppId())
            .appInstanceId(appInstance.getId())
            .userId(principal.userId())
            .workspaceId(appInstance.getWorkspaceId())
            .environment(appInstance.getEnvironmentId())
            .jobId(jobId)
            .operationName(workflowKey)
            .durationMs(duration.toMillis());
    }

    private static AppWorkflowRunDTO toViewerDTO(AppWorkflowRunDTO appWorkflowRunDTO) {
        String errorMessage = appWorkflowRunDTO.status() == AppWorkflowRunStatus.FAILED
            ? "The workflow failed. Run id: " + appWorkflowRunDTO.runId() : appWorkflowRunDTO.errorMessage();

        return new AppWorkflowRunDTO(
            appWorkflowRunDTO.runId(), appWorkflowRunDTO.workflowKey(), appWorkflowRunDTO.status(),
            appWorkflowRunDTO.result(), errorMessage, null);
    }

    private Duration resolveWait(@Nullable Integer waitSeconds) {
        ApplicationProperties.App.WorkflowRun workflow = applicationProperties.getApp()
            .getWorkflow();

        if (waitSeconds == null) {
            return workflow.getDefaultWait();
        }

        Duration maxWait = workflow.getMaxWait();

        if (waitSeconds < 0 || waitSeconds > maxWait.toSeconds()) {
            throw new ConfigurationException(
                "waitSeconds must be between 0 and %s".formatted(maxWait.toSeconds()),
                AppErrorType.APP_WORKFLOW_INPUT_INVALID);
        }

        return Duration.ofSeconds(waitSeconds);
    }

    private AppWorkflowRunDTO toRunDTO(AppWorkflowRun appWorkflowRun, Job job) {
        String runId = appWorkflowRun.getRunId();
        String workflowKey = appWorkflowRun.getWorkflowKey();

        return switch (job.getStatus()) {
            case CREATED, STARTED -> new AppWorkflowRunDTO(
                runId, workflowKey, AppWorkflowRunStatus.RUNNING, null, null, null);
            case COMPLETED -> new AppWorkflowRunDTO(
                runId, workflowKey, AppWorkflowRunStatus.COMPLETED,
                WorkflowCallResults.readResult(job, taskExecutionService, taskFileStorage), null, null);
            case FAILED, PAYMENT_REQUIRED -> new AppWorkflowRunDTO(
                runId, workflowKey, AppWorkflowRunStatus.FAILED, null, getErrorMessage(job), null);
            case WAITING -> WorkflowCallResults.isPendingApproval(job)
                ? new AppWorkflowRunDTO(
                    runId, workflowKey, AppWorkflowRunStatus.APPROVAL_REQUIRED, null, null,
                    WorkflowCallResults.fetchApprovalFormUrl(
                        job, publicUrl, approvalTokensObjectProvider.getIfAvailable())
                        .orElse(null))
                : new AppWorkflowRunDTO(runId, workflowKey, AppWorkflowRunStatus.RUNNING, null, null, null);
            case CANCELLED, STOPPED -> new AppWorkflowRunDTO(
                runId, workflowKey, AppWorkflowRunStatus.CANCELLED, null, null, null);
        };
    }

    private String getErrorMessage(Job job) {
        try {
            JobExecutionErrors.checkForError(job, taskExecutionService);
        } catch (ExecutionException executionException) {
            return executionException.getMessage();
        }

        return "The workflow run failed";
    }

    private static AppWorkflowDTO toWorkflowDTO(String workflowKey, CallableWorkflow callableWorkflow) {
        Map<String, Object> inputSchema;

        try {
            inputSchema = AppWorkflowSchemas.parse(callableWorkflow.inputSchema());
        } catch (IllegalArgumentException illegalArgumentException) {
            return new AppWorkflowDTO(
                workflowKey, callableWorkflow.label(), callableWorkflow.description(), null, null, false);
        }

        return new AppWorkflowDTO(
            workflowKey, callableWorkflow.label(), callableWorkflow.description(), inputSchema,
            parseSchemaOrNull(callableWorkflow.outputSchema()), true);
    }

    private static @Nullable Map<String, Object> parseSchemaOrNull(@Nullable String schema) {
        try {
            return AppWorkflowSchemas.parse(schema);
        } catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
    }

    private static ConfigurationException runNotFound(String runId) {
        return new ConfigurationException(
            "No workflow run '%s' of this app".formatted(runId), AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND);
    }

    private record ReachedWorkflow(WorkflowReach workflowReach, CallableWorkflow callableWorkflow) {
    }
}
