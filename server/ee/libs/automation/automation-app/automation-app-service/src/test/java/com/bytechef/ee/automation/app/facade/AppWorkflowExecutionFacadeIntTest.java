/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.AppTestFixture.confirmWorkflow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppWorkflowDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunStatus;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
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
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class, properties = "bytechef.public-url=https://bc.example")
@Import(PostgreSQLContainerConfiguration.class)
class AppWorkflowExecutionFacadeIntTest {

    @Autowired
    private AppVersionService appVersionService;

    private static final Duration DEFAULT_WAIT = Duration.ofSeconds(30);
    private static final long DEPLOYMENT_ID = 11L;
    private static final String CLOSED_INPUT_SCHEMA =
        "{\"type\": \"object\", \"additionalProperties\": false, \"required\": [\"orderId\"], " +
            "\"properties\": {\"orderId\": {\"type\": \"string\"}}}";
    private static final String INPUT_SCHEMA = "{\"type\": \"object\", \"required\": [\"orderId\"]}";
    private static final long JOB_ID = 99L;
    private static final String LEGACY_WORKFLOW_KEY = "legacy_flow";
    private static final long USER_ID = 41L;
    private static final long OTHER_USER_ID = 42L;
    private static final String PROJECT_UUID = "3c3b6a8e-0000-4000-8000-000000000003";
    private static final String LEGACY_WORKFLOW_UUID = "5d6c1e2f-7a8b-4c9d-9e0f-1a2b3c4d5e6f";
    private static final String OUTPUT_SCHEMA = "{\"type\": \"object\"}";
    private static final String SPOOFING_INPUT_SCHEMA =
        "{\"type\": \"object\", \"additionalProperties\": false, \"properties\": {" +
            "\"orderId\": {\"type\": \"string\"}, \"startedBy\": {\"type\": \"string\"}, " +
            "\"startedFromApp\": {\"type\": \"boolean\"}}}";
    private static final String TENANT_ID = "public";
    private static final String WORKFLOW_ID = "wf-2";
    private static final String WORKFLOW_KEY = "approve_refund";
    private static final String WORKFLOW_UUID = "0b9f0b0e-5f1e-4d0a-8c52-2c3a0a8d8b11";

    @MockitoSpyBean
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    @Autowired
    private AppWorkflowService appWorkflowService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobCompletionAwaiter jobCompletionAwaiter;

    @Autowired
    private JobService jobService;

    @Autowired
    private PrincipalJobFacade principalJobFacade;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private UserService userService;

    @Autowired
    private ExternalInvocationRecorder toolExecutionRecorder;

    @Autowired
    private WorkflowService workflowService;

    private volatile long appIdA;
    private volatile long appIdB;
    private volatile long appInstanceIdA;

    @BeforeEach
    void beforeEach() {
        appIdA = createApp("refunds-a");
        appIdB = createApp("refunds-b");
        appInstanceIdA = appInstanceService.getAppInstances(appIdA)
            .getFirst()
            .getId();

        stubCallableWorkflow();

        Job job = new Job(JOB_ID);

        job.setStatus(Job.Status.STARTED);

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(JOB_ID);
        when(jobCompletionAwaiter.await(anyLong(), any(Duration.class)))
            .thenReturn(CompletableFuture.failedFuture(new TimeoutException()));
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        bindWorkflow(appInstanceIdA, WORKFLOW_KEY, WORKFLOW_UUID);

        authenticateAs(appIdA);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        appRepository.deleteAll();

        Mockito.reset(
            jobCompletionAwaiter, jobService, principalJobFacade, projectDeploymentService,
            projectDeploymentWorkflowService, projectService, projectWorkflowService, taskExecutionService,
            taskFileStorage, toolExecutionRecorder, userService, workflowService);
    }

    @Test
    void testRunIsPollableByTheAppThatStartedIt() {
        AppWorkflowRunDTO started = appWorkflowExecutionFacade.executeWorkflow(
            WORKFLOW_KEY, Map.of("orderId", "o-1"), 1);

        assertThat(started.runId()).isNotBlank();
        assertThat(started).isEqualTo(
            new AppWorkflowRunDTO(started.runId(), WORKFLOW_KEY, AppWorkflowRunStatus.RUNNING, null, null, null));
        assertThat(started.isFinished()).isFalse();

        AppWorkflowRunDTO polled = appWorkflowExecutionFacade.getWorkflowRun(started.runId());

        assertThat(polled.runId()).isEqualTo(started.runId());
        assertThat(polled.workflowKey()).isEqualTo(WORKFLOW_KEY);
        assertThat(polled.status()).isEqualTo(AppWorkflowRunStatus.RUNNING);
    }

    @Test
    void testAnotherAppCannotPollTheRun() {
        AppWorkflowRunDTO started = appWorkflowExecutionFacade.executeWorkflow(
            WORKFLOW_KEY, Map.of("orderId", "o-1"), 1);

        assertThat(countRows("app_workflow_run")).isEqualTo(1L);

        authenticateAs(appIdB);

        assertThatThrownBy(() -> appWorkflowExecutionFacade.getWorkflowRun(started.runId()))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND.getErrorKey());

        authenticateAs(appIdA);

        assertThat(appWorkflowExecutionFacade.getWorkflowRun(started.runId())
            .status()).isEqualTo(AppWorkflowRunStatus.RUNNING);
    }

    @Test
    void testDeletingTheAppRemovesItsRunsAndBindings() {
        appWorkflowExecutionFacade.executeWorkflow(WORKFLOW_KEY, Map.of("orderId", "o-1"), 1);

        assertThat(countRows("app_workflow")).isEqualTo(1L);
        assertThat(countRows("app_workflow_run")).isEqualTo(1L);

        appRepository.deleteById(appIdA);

        assertThat(countRows("app_workflow")).isZero();
        assertThat(countRows("app_workflow_run")).isZero();
    }

    @Test
    void testRunThatFailsAfterTheJobStartedIsRecordedAsError() {
        IllegalStateException brokerDown = new IllegalStateException("broker down");

        when(jobCompletionAwaiter.await(anyLong(), any(Duration.class)))
            .thenReturn(CompletableFuture.failedFuture(brokerDown));

        assertThatThrownBy(() -> appWorkflowExecutionFacade.executeWorkflow(
            WORKFLOW_KEY, Map.of("orderId", "o-1"), 1))
                .isInstanceOf(CompletionException.class)
                .hasCause(brokerDown);

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.appId()).isEqualTo(appIdA);
        assertThat(event.appInstanceId()).isEqualTo(appInstanceIdA);
        assertThat(event.jobId()).isEqualTo(JOB_ID);
        assertThat(event.errorType()).isEqualTo(CompletionException.class.getName());
        assertThat(event.errorMessage()).startsWith("Run %s: ".formatted(fetchRunId()));
    }

    @Test
    void testCompletedRunReturnsTheResultAndCreatesTheJobLikeMcp() {
        AtomicReference<Object> principalInsideCreateJob = new AtomicReference<>();
        AtomicReference<JobParametersDTO> jobParametersDTOReference = new AtomicReference<>();
        FileEntry outputs = mock(FileEntry.class);

        when(principalJobFacade.createJob(any(JobParametersDTO.class), anyLong(), any(PlatformType.class)))
            .thenAnswer(invocation -> {
                Authentication authentication = Objects.requireNonNull(
                    SecurityContextHolder.getContext()
                        .getAuthentication());

                principalInsideCreateJob.set(authentication.getPrincipal());
                jobParametersDTOReference.set(invocation.getArgument(0));

                return JOB_ID;
            });

        Job job = job(Job.Status.COMPLETED);

        job.setOutputs(outputs);

        doReturn(Map.of("approved", true)).when(taskFileStorage)
            .readJobOutputs(outputs);
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT)).thenReturn(CompletableFuture.completedFuture(job));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(
                fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.COMPLETED, Map.of("approved", true), null, null));

        assertThat(principalInsideCreateJob.get()).isInstanceOf(AppPrincipal.class);

        JobParametersDTO jobParametersDTO = jobParametersDTOReference.get();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo(WORKFLOW_ID);
        assertThat(jobParametersDTO.getInputs()).isEqualTo(
            Map.of(
                "region", "eu", "trigger_1", Map.of("orderId", "o-1"), JobInputConstants.TRIGGER_NAME_INPUT,
                "trigger_1"));

        verify(principalJobFacade).createJob(
            any(JobParametersDTO.class), eq(DEPLOYMENT_ID), eq(PlatformType.AUTOMATION));
    }

    @Test
    void testRunStillGoingAfterTheDefaultWaitIsRunning() {
        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.RUNNING, null, null, null));
        assertThat(appWorkflowRunDTO.isFinished()).isFalse();

        verify(jobCompletionAwaiter).await(JOB_ID, DEFAULT_WAIT);
    }

    @Test
    void testRunWaitingOnAnApprovalReportsTheFormUrlAndIsRecordedAsApprovalRequired() {
        Job job = job(Job.Status.WAITING);

        job.setMetadata(
            Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, "resume-1"));

        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT)).thenReturn(CompletableFuture.completedFuture(job));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(
                fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.APPROVAL_REQUIRED, null, null,
                "https://bc.example/resume/resume-1"));
        assertThat(appWorkflowRunDTO.isFinished()).isFalse();
        assertThat(captureRecordedEvent().status()).isEqualTo(ExternalInvocationStatus.APPROVAL_REQUIRED);
    }

    @Test
    void testRunWaitingForATimerIsRunning() {
        Job job = job(Job.Status.WAITING);

        job.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1"));

        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT)).thenReturn(CompletableFuture.completedFuture(job));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.RUNNING, null, null, null));
        assertThat(captureRecordedEvent().status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testRunStoppedWhileItWaitedOnAnApprovalIsCancelled() {
        Job job = job(Job.Status.STOPPED);

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.CANCELLED_JOB_RESUME_ID, "resume-1",
                MetadataConstants.JOB_RESUME_ID, "resume-1"));

        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT)).thenReturn(CompletableFuture.completedFuture(job));

        assertThat(executeWorkflow(null).status()).isEqualTo(AppWorkflowRunStatus.CANCELLED);
    }

    @Test
    void testStoppedRunIsCancelled() {
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.STOPPED)));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.CANCELLED, null, null, null));
        assertThat(appWorkflowRunDTO.isFinished()).isTrue();
    }

    @Test
    void testFailedRunIsDataNotAnExceptionAndIsRecordedAsError() {
        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getStatus()).thenReturn(TaskExecution.Status.FAILED);
        when(taskExecution.getError()).thenReturn(new ExecutionError("Refund service is down", List.of()));
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.of(taskExecution));
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.FAILED)));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(
                fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.FAILED, null, "Refund service is down", null));
        assertThat(appWorkflowRunDTO.isFinished()).isTrue();

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.errorMessage()).isEqualTo("Refund service is down");
    }

    @Test
    void testZeroWaitReadsTheJobWithoutAwaiting() {
        when(jobService.getJob(JOB_ID)).thenReturn(job(Job.Status.CREATED));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(0);

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(fetchRunId(), WORKFLOW_KEY, AppWorkflowRunStatus.RUNNING, null, null, null));

        verifyNoInteractions(jobCompletionAwaiter);
    }

    @Test
    void testWaitOutOfRangeIsRejected() {
        assertConfigurationError(() -> executeWorkflow(-1), AppErrorType.APP_WORKFLOW_INPUT_INVALID);
        assertConfigurationError(() -> executeWorkflow(61), AppErrorType.APP_WORKFLOW_INPUT_INVALID);

        verifyNoInteractions(principalJobFacade);

        assertThat(countRows("app_workflow_run")).isZero();
    }

    @Test
    void testInvalidInputIsRejectedBeforeAnyJob() {
        assertThatThrownBy(() -> appWorkflowExecutionFacade.executeWorkflow(WORKFLOW_KEY, Map.of("amount", 3), null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("orderId");

        assertConfigurationError(
            () -> appWorkflowExecutionFacade.executeWorkflow(WORKFLOW_KEY, Map.of("amount", 3), null),
            AppErrorType.APP_WORKFLOW_INPUT_INVALID);

        verifyNoInteractions(principalJobFacade);

        assertThat(countRows("app_workflow_run")).isZero();
    }

    @Test
    void testUnparseableInputSchemaIsUnavailable() {
        doReturn(new CallableWorkflow(WORKFLOW_ID, "trigger_1", "Approve refund", null, "{not json", null, Map.of()))
            .when(appCallableWorkflowResolver)
            .getCallableWorkflow(eq(1L), eq(Environment.PRODUCTION), any());

        assertConfigurationError(() -> executeWorkflow(null), AppErrorType.APP_WORKFLOW_UNAVAILABLE);
        assertThatThrownBy(() -> executeWorkflow(null)).hasCauseInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testWorkflowOfTheReleasedVersionRunsOnlyWhileItsReleaseRuns() {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceIdA);
        AppWorkflow onlineBinding = appWorkflowService.fetchBinding(appInstanceIdA, WORKFLOW_KEY)
            .orElseThrow();

        WorkflowNeed onlineNeed = JsonUtils.read(onlineBinding.getNeed(), WorkflowNeed.class);
        WorkflowNeed releasedNeed = new WorkflowNeed(onlineNeed.projectUuid(), LEGACY_WORKFLOW_UUID, null, null);

        int projectVersion = Objects.requireNonNull(appInstance.getProjectVersion());

        AppVersion onlineAppVersion = appVersionService.fetchAppVersion(appIdA, projectVersion)
            .orElseThrow();
        AppVersion releasedAppVersion = newAppTestFixture().publish(
            appIdA, new AppNeeds(Map.of(WORKFLOW_KEY, releasedNeed), Map.of(), Map.of(), Map.of()),
            projectVersion + 1);

        appWorkflowService.confirm(appInstanceIdA, WORKFLOW_KEY, releasedNeed, DEPLOYMENT_ID);

        jdbcTemplate.update("UPDATE app_instance SET deployment_connection_id = 99 WHERE id = ?", appInstanceIdA);

        AppDeployment onlineAppDeployment = createAppDeployment(onlineAppVersion, AppDeploymentStatus.READY);

        appInstanceService.updateCurrentAppDeployment(appInstanceIdA, onlineAppDeployment.getId());

        AppDeployment release = createAppDeployment(releasedAppVersion, AppDeploymentStatus.QUEUED);

        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.empty());
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(DEPLOYMENT_ID, LEGACY_WORKFLOW_UUID))
            .thenReturn(Optional.of(WORKFLOW_ID));

        assertConfigurationError(() -> executeWorkflow(null), AppErrorType.APP_WORKFLOW_UNAVAILABLE);

        appDeploymentService.updateStatus(release.getId(), AppDeploymentStatus.BUILDING, null, null);

        assertThat(executeWorkflow(null).workflowKey()).isEqualTo(WORKFLOW_KEY);
        assertThat(appWorkflowExecutionFacade.getWorkflows()).extracting(AppWorkflowDTO::available)
            .containsExactly(true);

        appDeploymentService.updateStatus(release.getId(), AppDeploymentStatus.FAILED, null, null);

        assertConfigurationError(() -> executeWorkflow(null), AppErrorType.APP_WORKFLOW_UNAVAILABLE);
    }

    @Test
    void testUnknownWorkflowKeyIsNotFound() {
        assertConfigurationError(
            () -> appWorkflowExecutionFacade.executeWorkflow("unknown", Map.of("orderId", "o-1"), null),
            AppErrorType.APP_WORKFLOW_NOT_FOUND);

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testUnsafeWorkflowKeyIsNotFoundUnderACleanedName() {
        assertThatThrownBy(
            () -> appWorkflowExecutionFacade.executeWorkflow("un\u0000known", Map.of("orderId", "o-1"), null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage("No workflow is bound to the app under 'un?known'")
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AppErrorType.APP_WORKFLOW_NOT_FOUND.getErrorKey());

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testFailedRunIsRecordedWithoutNulCharacters() {
        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getStatus()).thenReturn(TaskExecution.Status.FAILED);
        when(taskExecution.getError()).thenReturn(new ExecutionError("Order 'o\u00001' is unknown", List.of()));
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.of(taskExecution));
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.FAILED)));

        executeWorkflow(null);

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.errorMessage()).isEqualTo("Order 'o?1' is unknown");
    }

    @Test
    void testUnresolvableBindingIsUnavailable() {
        when(projectDeploymentService.fetchProjectDeployment(DEPLOYMENT_ID)).thenReturn(Optional.empty());

        assertConfigurationError(() -> executeWorkflow(null), AppErrorType.APP_WORKFLOW_UNAVAILABLE);

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testDisabledAppIsRefused() {
        appService.updateStatus(appIdA, AppStatus.SUSPENDED);

        assertConfigurationError(() -> executeWorkflow(null), AppErrorType.APP_DISABLED);
        assertConfigurationError(
            () -> appWorkflowExecutionFacade.getWorkflowRun("run-1"), AppErrorType.APP_DISABLED);
        assertConfigurationError(appWorkflowExecutionFacade::getWorkflows, AppErrorType.APP_DISABLED);

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    void testExecutionIsRecordedWithTheJobAndOutcome() {
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        executeWorkflow(null);

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.source()).isEqualTo(ExternalInvocationSource.APP_WORKFLOW);
        assertThat(event.kind()).isEqualTo(ExternalInvocationKind.WORKFLOW);
        assertThat(event.invocationName()).isEqualTo(WORKFLOW_KEY);
        assertThat(event.operationName()).isEqualTo(WORKFLOW_KEY);
        assertThat(event.type()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(event.appId()).isEqualTo(appIdA);
        assertThat(event.appInstanceId()).isEqualTo(appInstanceIdA);
        assertThat(event.workspaceId()).isEqualTo(1L);
        assertThat(event.environment()).isEqualTo(Environment.PRODUCTION.ordinal());
        assertThat(event.jobId()).isEqualTo(JOB_ID);
        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testGetRunMapsTheCurrentJob() {
        AppWorkflowRunDTO started = executeWorkflow(1);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job(Job.Status.COMPLETED)));

        AppWorkflowRunDTO appWorkflowRunDTO = appWorkflowExecutionFacade.getWorkflowRun(started.runId());

        assertThat(appWorkflowRunDTO).isEqualTo(
            new AppWorkflowRunDTO(started.runId(), WORKFLOW_KEY, AppWorkflowRunStatus.COMPLETED, null, null, null));
        assertThat(appWorkflowRunDTO.isFinished()).isTrue();
    }

    @Test
    void testGetRunOfAPurgedJobIsNotFound() {
        AppWorkflowRunDTO started = executeWorkflow(1);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertConfigurationError(
            () -> appWorkflowExecutionFacade.getWorkflowRun(started.runId()),
            AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND);
    }

    @Test
    void testGetWorkflowsListsAvailabilityAndSchemas() {
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(DEPLOYMENT_ID, LEGACY_WORKFLOW_UUID))
            .thenReturn(Optional.of(WORKFLOW_ID));

        bindWorkflow(appInstanceIdA, LEGACY_WORKFLOW_KEY, LEGACY_WORKFLOW_UUID);

        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(DEPLOYMENT_ID, LEGACY_WORKFLOW_UUID))
            .thenReturn(Optional.empty());
        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.of(workflow(INPUT_SCHEMA, null)));

        List<AppWorkflowDTO> appWorkflowDTOs = appWorkflowExecutionFacade.getWorkflows();

        assertThat(appWorkflowDTOs).hasSize(2);

        AppWorkflowDTO first = appWorkflowDTOs.get(0);

        assertThat(first.workflowKey()).isEqualTo(WORKFLOW_KEY);
        assertThat(first.name()).isEqualTo("Approve refund");
        assertThat(first.description()).isEqualTo("Asks a manager");
        assertThat(first.inputSchema()).containsEntry("type", "object");
        assertThat(first.outputSchema()).isNull();
        assertThat(first.available()).isTrue();

        assertThat(appWorkflowDTOs.get(1))
            .isEqualTo(new AppWorkflowDTO(LEGACY_WORKFLOW_KEY, LEGACY_WORKFLOW_KEY, null, null, null, false));
    }

    @Test
    void testGetWorkflowsMarksAnUnreadableInputSchemaUnavailable() {
        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.of(workflow("true", OUTPUT_SCHEMA)));

        assertThat(appWorkflowExecutionFacade.getWorkflows()).containsExactly(
            new AppWorkflowDTO(WORKFLOW_KEY, "Approve refund", "Asks a manager", null, null, false));
    }

    @Test
    void testCallCheckedAgainstCurrentlyDeployedSchema() {
        long appInstanceId = bindByteChefWorkflow("redeployed");

        authenticateAsUser(appInstanceId, USER_ID);

        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.of(workflow(INPUT_SCHEMA, null)));

        assertConfigurationError(
            () -> executeWorkflow(null), AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED);

        verifyNoInteractions(principalJobFacade);

        assertThat(countRows("app_workflow_run")).isZero();
    }

    @Test
    void testCallerOverwritesBrowserValue() {
        AtomicReference<JobParametersDTO> jobParametersDTOReference = new AtomicReference<>();

        when(principalJobFacade.createJob(any(JobParametersDTO.class), anyLong(), any(PlatformType.class)))
            .thenAnswer(invocation -> {
                jobParametersDTOReference.set(invocation.getArgument(0));

                return JOB_ID;
            });

        long appInstanceId = bindByteChefWorkflow("caller");

        authenticateAsUser(appInstanceId, USER_ID);

        Map<String, Object> browserInput = new HashMap<>();

        browserInput.put("orderId", "o-1");
        browserInput.put("__caller", Map.of("id", 999));

        appWorkflowExecutionFacade.executeWorkflow(WORKFLOW_KEY, browserInput, 1);

        JobParametersDTO jobParametersDTO = jobParametersDTOReference.get();

        assertThat(jobParametersDTO.getInputs()).containsEntry(
            "trigger_1",
            Map.of(
                "orderId", "o-1", "__caller", Map.of("id", USER_ID, "login", "ada", "name", "Ada Lovelace")));
        assertThat(browserInput.get("__caller")).isEqualTo(Map.of("id", 999));
    }

    @Test
    void testRunOfAByteChefInstanceRecordsTheUser() {
        long appInstanceId = bindByteChefWorkflow("records-user");

        authenticateAsUser(appInstanceId, USER_ID);

        executeWorkflow(null);

        assertThat(jdbcTemplate.queryForObject("SELECT user_id FROM app_workflow_run", Long.class))
            .isEqualTo(USER_ID);
    }

    @Test
    void testRunOfASignedInPersonNamesThePerson() {
        long appInstanceId = bindByteChefWorkflow("names-the-person");

        authenticateAsUser(appInstanceId, USER_ID);

        executeWorkflow(null);

        assertThat(captureJobMetadata()).isEqualTo(Map.of("startedFromApp", true, "startedBy", "ada"));
    }

    @Test
    void testRunOfAStandaloneAppWithoutAPersonNamesNobody() {
        executeWorkflow(null);

        assertThat(captureJobMetadata()).isEqualTo(Map.of("startedFromApp", true));
    }

    @Test
    void testCallerCannotSetTheKeysThroughTheInput() {
        long appInstanceId = bindByteChefWorkflow("spoofed-keys");

        when(workflowService.fetchWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(workflow(SPOOFING_INPUT_SCHEMA, OUTPUT_SCHEMA)));

        authenticateAsUser(appInstanceId, USER_ID);

        appWorkflowExecutionFacade.executeWorkflow(
            WORKFLOW_KEY, Map.of("orderId", "o-1", "startedBy", "eve", "startedFromApp", false), null);

        assertThat(captureJobMetadata()).isEqualTo(Map.of("startedFromApp", true, "startedBy", "ada"));
    }

    @Test
    void testOtherUsersRunIs404() {
        long appInstanceId = bindByteChefWorkflow("private-runs");

        authenticateAsUser(appInstanceId, USER_ID);

        AppWorkflowRunDTO started = executeWorkflow(1);

        authenticateAsUser(appInstanceId, OTHER_USER_ID);

        assertConfigurationError(
            () -> appWorkflowExecutionFacade.getWorkflowRun(started.runId()),
            AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND);

        authenticateAsUser(appInstanceId, USER_ID);

        AppWorkflowRunDTO polled = appWorkflowExecutionFacade.getWorkflowRun(started.runId());

        assertThat(polled.status()).isEqualTo(AppWorkflowRunStatus.RUNNING);
    }

    @Test
    void testByteChefInstanceWithoutAUserIsDenied() {
        long appInstanceId = bindByteChefWorkflow("no-user");

        authenticateAsUser(appInstanceId, USER_ID);

        AppWorkflowRunDTO started = executeWorkflow(1);

        authenticateWithoutUser(appInstanceId);

        assertThatThrownBy(() -> executeWorkflow(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appWorkflowExecutionFacade.getWorkflowRun(started.runId()))
            .isInstanceOf(AccessDeniedException.class);

        verify(principalJobFacade, Mockito.times(1)).createJob(any(), anyLong(), any());
    }

    @Test
    void testNoApprovalFormUrl() {
        long appInstanceId = bindByteChefWorkflow("approval");

        authenticateAsUser(appInstanceId, USER_ID);

        Job job = job(Job.Status.WAITING);

        job.setMetadata(
            Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, "resume-1"));

        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT)).thenReturn(CompletableFuture.completedFuture(job));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO.status()).isEqualTo(AppWorkflowRunStatus.APPROVAL_REQUIRED);
        assertThat(appWorkflowRunDTO.approvalFormUrl()).isNull();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        AppWorkflowRunDTO polled = appWorkflowExecutionFacade.getWorkflowRun(appWorkflowRunDTO.runId());

        assertThat(polled.approvalFormUrl()).isNull();
        assertThat(captureRecordedEvent().status()).isEqualTo(ExternalInvocationStatus.APPROVAL_REQUIRED);
    }

    @Test
    void testFailedRunHidesErrorText() {
        long appInstanceId = bindByteChefWorkflow("failing");

        authenticateAsUser(appInstanceId, USER_ID);

        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getStatus()).thenReturn(TaskExecution.Status.FAILED);
        when(taskExecution.getError()).thenReturn(new ExecutionError("Refund service is down", List.of()));
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.of(taskExecution));
        when(jobCompletionAwaiter.await(JOB_ID, DEFAULT_WAIT))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.FAILED)));

        AppWorkflowRunDTO appWorkflowRunDTO = executeWorkflow(null);

        assertThat(appWorkflowRunDTO.status()).isEqualTo(AppWorkflowRunStatus.FAILED);
        assertThat(appWorkflowRunDTO.errorMessage()).isEqualTo("The workflow failed. Run id: " + fetchRunId());

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job(Job.Status.FAILED)));

        AppWorkflowRunDTO polled = appWorkflowExecutionFacade.getWorkflowRun(appWorkflowRunDTO.runId());

        assertThat(polled.errorMessage()).isEqualTo("The workflow failed. Run id: " + fetchRunId());

        ExternalInvocationEvent event = captureRecordedEvent();

        assertThat(event.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(event.errorMessage()).isEqualTo("Refund service is down");
    }

    @Test
    void testKeyBasedRunKeepsNoUserAndItsErrorText() {
        executeWorkflow(1);

        assertThat(jdbcTemplate.queryForObject("SELECT user_id FROM app_workflow_run", Long.class)).isNull();

        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getStatus()).thenReturn(TaskExecution.Status.FAILED);
        when(taskExecution.getError()).thenReturn(new ExecutionError("Refund service is down", List.of()));
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.of(taskExecution));
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job(Job.Status.FAILED)));

        AppWorkflowRunDTO polled = appWorkflowExecutionFacade.getWorkflowRun(fetchRunId());

        assertThat(polled.errorMessage()).isEqualTo("Refund service is down");
    }

    private static void assertConfigurationError(ThrowingCallable callable, AppErrorType errorType) {
        assertThatThrownBy(callable)
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(errorType.getErrorKey());
    }

    private void authenticateAs(long appId) {
        AppInstance appInstance = TenantContext.callWithTenantId(
            TENANT_ID, () -> appInstanceService.getAppInstances(appId)
                .getFirst());

        SecurityContextHolder.getContext()
            .setAuthentication(
                new TestingAuthenticationToken(
                    new AppPrincipal(TENANT_ID, appId, appInstance.getId(), 1L, Environment.PRODUCTION), null));
    }

    private void authenticateAsUser(long appInstanceId, long userId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        String login = userId == USER_ID ? "ada" : "grace";

        User user = new User();

        user.setId(userId);
        user.setLogin(login);
        user.setFirstName(userId == USER_ID ? "Ada" : "Grace");
        user.setLastName(userId == USER_ID ? "Lovelace" : "Hopper");

        when(userService.fetchUser(userId)).thenReturn(Optional.of(user));

        SecurityContextHolder.getContext()
            .setAuthentication(
                new TestingAuthenticationToken(
                    new AppPrincipal(
                        TENANT_ID, appInstance.getAppId(), appInstanceId, 1L, Environment.PRODUCTION,
                        new AppUser(userId, login)),
                    null));
    }

    private void authenticateWithoutUser(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        SecurityContextHolder.getContext()
            .setAuthentication(
                new TestingAuthenticationToken(
                    new AppPrincipal(TENANT_ID, appInstance.getAppId(), appInstanceId, 1L, Environment.PRODUCTION),
                    null));
    }

    private long bindByteChefWorkflow(String name) {
        long appInstanceId = createByteChefAppInstance(name);

        when(workflowService.fetchWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(workflow(CLOSED_INPUT_SCHEMA, OUTPUT_SCHEMA)));

        bindWorkflow(appInstanceId, WORKFLOW_KEY, WORKFLOW_UUID);

        return appInstanceId;
    }

    private void bindWorkflow(long appInstanceId, String workflowKey, String workflowUuid) {
        confirmWorkflow(
            appWorkflowService, appInstanceId, workflowKey,
            new WorkflowNeed(UUID.fromString(PROJECT_UUID), workflowUuid, null, null), DEPLOYMENT_ID);

        newAppTestFixture().nameConfirmedNeeds(appInstanceId);
    }

    private AppDeployment createAppDeployment(AppVersion appVersion, AppDeploymentStatus status) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceIdA);
        appDeployment.setAppVersionId(appVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(status);

        return appDeploymentService.create(appDeployment);
    }

    private AppTestFixture newAppTestFixture() {
        return new AppTestFixture(appInstanceService, appService, appVersionService, jdbcTemplate);
    }

    private long createByteChefAppInstance(String name) {
        long appId = createApp(name, AppHostingTarget.BYTECHEF);

        List<AppInstance> appInstances = appInstanceService.getAppInstances(appId);
        AppInstance appInstance = appInstances.getFirst();

        return Objects.requireNonNull(appInstance.getId());
    }

    private Map<String, ?> captureJobMetadata() {
        ArgumentCaptor<JobParametersDTO> jobParametersDTOCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersDTOCaptor.capture(), anyLong(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOCaptor.getValue();

        return jobParametersDTO.getMetadata();
    }

    private ExternalInvocationEvent captureRecordedEvent() {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(toolExecutionRecorder).record(eventCaptor.capture());

        return eventCaptor.getValue();
    }

    private long countRows(String tableName) {
        return JdbcTestUtils.countRowsInTable(jdbcTemplate, tableName);
    }

    private long createApp(String name) {
        return createApp(name, AppHostingTarget.VERCEL);
    }

    private long createApp(String name, AppHostingTarget hostingTarget) {
        long appId = Objects.requireNonNull(appService.create(newApp(name))
            .getId());

        AppTestFixture appTestFixture = newAppTestFixture();

        appTestFixture.insertAppInstance(appId, Environment.PRODUCTION, hostingTarget);

        return appId;
    }

    private AppWorkflowRunDTO executeWorkflow(@Nullable Integer waitSeconds) {
        return appWorkflowExecutionFacade.executeWorkflow(WORKFLOW_KEY, Map.of("orderId", "o-1"), waitSeconds);
    }

    private String fetchRunId() {
        return jdbcTemplate.queryForObject("SELECT run_id FROM app_workflow_run", String.class);
    }

    private void stubCallableWorkflow() {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(DEPLOYMENT_ID);
        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setProjectId(3L);

        Project project = new Project();

        project.setId(3L);
        project.setUuid(PROJECT_UUID);
        project.setWorkspaceId(1L);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setInputs(Map.of("region", "eu"));
        projectDeploymentWorkflow.setProjectDeploymentId(DEPLOYMENT_ID);
        projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

        when(projectDeploymentService.fetchProjectDeployment(DEPLOYMENT_ID)).thenReturn(Optional.of(projectDeployment));
        lenient().when(projectDeploymentService.getProjectDeployment(DEPLOYMENT_ID))
            .thenReturn(projectDeployment);
        when(projectService.fetchProject(3L)).thenReturn(Optional.of(project));
        lenient().when(projectService.getProject(3L))
            .thenReturn(project);
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.of(WORKFLOW_ID));
        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(DEPLOYMENT_ID, WORKFLOW_ID))
            .thenReturn(Optional.of(projectDeploymentWorkflow));
        when(workflowService.fetchWorkflow(WORKFLOW_ID)).thenReturn(Optional.of(workflow(INPUT_SCHEMA, OUTPUT_SCHEMA)));
    }

    private static Job job(Job.Status status) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);

        return job;
    }

    private static App newApp(String name) {
        App app = new App();

        app.setName(name);
        app.setProjectId(1L);
        app.setOwnerUserId(1L);

        return app;
    }

    private static Workflow workflow(@Nullable String inputSchema, @Nullable String outputSchema) {
        String inputSchemaParameters =
            inputSchema == null ? "{}" : "{\"inputSchema\": \"%s\"}".formatted(escape(inputSchema));

        String responseParameters = outputSchema == null
            ? "{}" : "{\"outputSchema\": \"%s\"}".formatted(escape(outputSchema));

        return new Workflow(
            WORKFLOW_ID,
            """
                {"label": "Approve refund", "description": "Asks a manager", \
                 "triggers": [{"name": "trigger_1", "type": "workflow/v1/newWorkflowCall", \
                               "parameters": %s}], \
                 "tasks": [{"name": "workflow_1", "type": "workflow/v1/responseToWorkflowCall", \
                            "parameters": %s}]}\
                """.formatted(inputSchemaParameters, responseParameters),
            Workflow.Format.JSON);
    }

    private static String escape(String json) {
        return json.replace("\"", "\\\"");
    }
}
