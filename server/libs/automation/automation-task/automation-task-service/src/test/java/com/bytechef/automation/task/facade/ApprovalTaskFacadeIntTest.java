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

package com.bytechef.automation.task.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.task.config.ApprovalTaskMethodSecurityTestConfiguration;
import com.bytechef.automation.task.config.ApprovalTaskMethodSecurityTestConfiguration.AuthorizationCheck;
import com.bytechef.automation.task.config.AutomationTaskIntTestConfiguration;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTaskDecisionRoute;
import com.bytechef.automation.task.domain.ApprovalTaskStatusException;
import com.bytechef.automation.task.domain.PendingApproval;
import com.bytechef.automation.task.listener.ApprovalTaskCompletionListener;
import com.bytechef.automation.task.listener.ApprovalTaskExpiryListener;
import com.bytechef.automation.task.security.ApprovalTaskJobResolver;
import com.bytechef.automation.task.security.ApprovalTaskRuleApprovalResolver;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacadeImpl;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationTaskIntTestConfiguration.class)
class ApprovalTaskFacadeIntTest {

    private static final String PUBLIC_URL = "https://example.com";

    @Autowired
    private ApprovalTaskService approvalTaskService;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private TaskExecutionService taskExecutionService;

    private final JobPrincipalAccessor embeddedJobPrincipalAccessor = mock(JobPrincipalAccessor.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private ApprovalTaskFacade approvalTaskFacade;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate.update("DELETE FROM approval_task");
        jdbcTemplate.update("DELETE FROM principal_job");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");

        when(embeddedJobPrincipalAccessor.getType()).thenReturn(PlatformType.EMBEDDED);
        when(userService.fetchUserByLogin(anyString())).thenAnswer(
            invocation -> Optional.of(createUser(invocation.getArgument(0), true)));

        approvalTaskFacade = new ApprovalTaskFacadeImpl(
            new ApprovalTaskRuleApprovalResolver(
                approvalTaskService, approvalTokens, jobService, mock(PermissionService.class), taskExecutionService),
            approvalTaskService, approvalTokens,
            new JobPrincipalAccessorRegistry(List.of(embeddedJobPrincipalAccessor)),
            jobResumeFacade, jobService, principalJobService, projectDeploymentService, PUBLIC_URL,
            taskExecutionService, userService, workflowService);
    }

    @Test
    void testSignedResumeTokenResolvesTheDeploymentEnvironment() {
        long jobId = saveJob(Job.Status.WAITING, null);

        deploy(jobId, 7L, Environment.PRODUCTION);

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(
            approvalTask(signedToken(jobId)));

        ApprovalTask storedApprovalTask = approvalTaskService.getApprovalTask(
            Objects.requireNonNull(approvalTask.getId()));

        assertThat(storedApprovalTask.getEnvironment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testRunWithoutDeploymentIsDevelopment() {
        long jobId = saveJob(Job.Status.WAITING, null);

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(approvalTask(jobResumeId(jobId)));

        ApprovalTask storedApprovalTask = approvalTaskService.getApprovalTask(
            Objects.requireNonNull(approvalTask.getId()));

        assertThat(storedApprovalTask.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
    }

    @Test
    void testUnresolvableResumeTokenFailsTheCreate() {
        assertThatThrownBy(() -> approvalTaskFacade.createApprovalTask(approvalTask("forged")))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(approvalTaskService.countApprovalTasks()).isZero();
    }

    @Test
    void testEnvironmentFilterKeepsOnlyRunsOfThatEnvironment() {
        long productionJobId = saveSuspendedJob(true, null);
        long developmentJobId = saveSuspendedJob(true, null);

        deploy(productionJobId, 11L, Environment.PRODUCTION);

        assertThat(approvalTaskFacade.getPendingApprovals(Environment.PRODUCTION.ordinal()))
            .extracting(PendingApproval::jobId)
            .containsExactly(productionJobId);
        assertThat(approvalTaskFacade.getPendingApprovals(Environment.DEVELOPMENT.ordinal()))
            .extracting(PendingApproval::jobId)
            .containsExactly(developmentJobId);
    }

    @Test
    void testOnlyRunsWaitingOnAnApprovalAreListed() {
        long approvalJobId = saveSuspendedJob(true, null);

        saveSuspendedJob(false, null);
        saveJob(Job.Status.STARTED, Map.of(MetadataConstants.APPROVAL_RESUME, true));

        assertThat(approvalTaskFacade.getPendingApprovals(null))
            .extracting(PendingApproval::jobId)
            .containsExactly(approvalJobId);
    }

    @Test
    void testPendingApprovalCarriesItsExpiryAndAFormLinkForItsRun() {
        Instant expiresAt = Instant.now()
            .plus(Duration.ofDays(2))
            .truncatedTo(ChronoUnit.SECONDS);

        long jobId = saveSuspendedJob(true, expiresAt);

        List<PendingApproval> pendingApprovals = approvalTaskFacade.getPendingApprovals(null);

        assertThat(pendingApprovals).hasSize(1);

        PendingApproval pendingApproval = pendingApprovals.getFirst();

        assertThat(pendingApproval.expiresAt()).isEqualTo(expiresAt);
        assertThat(pendingApproval.formUrl()).startsWith(PUBLIC_URL + "/resume/");

        String formUrl = Objects.requireNonNull(pendingApproval.formUrl());

        String token = formUrl.substring((PUBLIC_URL + "/resume/").length());

        assertThat(approvalTokens.resolveJobResumeId(token))
            .map(JobResumeId::getJobId)
            .contains(jobId);
    }

    @Test
    void testPendingApprovalIsLabelledWithItsWorkflow() {
        long jobId = saveSuspendedJob(true, null);

        Workflow workflow = mock(Workflow.class);

        when(workflow.getLabel()).thenReturn("Expense approval");
        when(workflowService.getWorkflow("demo:1234")).thenReturn(workflow);

        assertThat(approvalTaskFacade.getPendingApprovals(null))
            .singleElement()
            .satisfies(pendingApproval -> {
                assertThat(pendingApproval.jobId()).isEqualTo(jobId);
                assertThat(pendingApproval.workflowLabel()).isEqualTo("Expense approval");
            });
    }

    @Test
    void testDecideResumesTheRunAsTheCurrentUser() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        String jobResumeId = Objects.requireNonNull(approvalTask.getJobResumeId());

        when(jobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        authenticate("admin@example.com");

        approvalTaskFacade.decideApprovalTask(getId(approvalTask), true, "Looks fine");
        approvalTaskFacade.decideApprovalTask(getId(approvalTask), false, " ");

        Responder responder = Responder.byteChef("admin@example.com", "admin@example.com");

        verify(jobResumeFacade).resumeJob(
            jobResumeId, Map.of("approved", true, "comment", "Looks fine"), responder);
        verify(jobResumeFacade).resumeJob(jobResumeId, Map.of("approved", false), responder);
    }

    @Test
    void testDecideFailsWhenTheApprovalIsNoLongerPending() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        authenticate("admin@example.com");

        for (JobResumeOutcome jobResumeOutcome : JobResumeOutcome.values()) {
            if (jobResumeOutcome == JobResumeOutcome.OK) {
                continue;
            }

            when(jobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class))).thenReturn(jobResumeOutcome);

            assertThatExceptionOfType(ApprovalTaskStatusException.class)
                .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(getId(approvalTask), true, null));
        }
    }

    @Test
    void testDecideFailsForATaskNoRunWaitsOn() {
        ApprovalTask approvalTask = new ApprovalTask();

        approvalTask.setName("Review");

        ApprovalTask savedApprovalTask = approvalTaskService.create(approvalTask);

        authenticate("admin@example.com");

        assertThatExceptionOfType(ApprovalTaskStatusException.class)
            .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(getId(savedApprovalTask), true, null));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testTheUserWhoStartedTheRunCanOnlyRejectARuleApproval() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        when(jobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        authenticate("Jane@example.com");

        assertThatExceptionOfType(ApprovalTaskStatusException.class)
            .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
            .withMessageContaining("You started this run");

        verifyNoInteractions(jobResumeFacade);

        approvalTaskFacade.decideApprovalTask(getId(approvalTask), false, null);

        verify(jobResumeFacade).resumeJob(
            anyString(), eq(Map.of("approved", false)),
            eq(Responder.byteChef("Jane@example.com", "Jane@example.com")));
    }

    @Test
    void testARuleApprovalIsDecidedAsTheSignedInUser() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        authenticate("Jane@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.RULE_SELF_STARTED);

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.RULE);
        assertThat(getDecisionRoute(saveRuleApprovalTask(null, null))).isEqualTo(ApprovalTaskDecisionRoute.RULE);
    }

    @Test
    void testARunThatHasNotPausedYetIsNotDecided() {
        long jobId = saveJob(Job.Status.STARTED, null);

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(approvalTask(jobResumeId(jobId)));

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.NOT_PAUSED);
        assertThatExceptionOfType(ApprovalTaskStatusException.class)
            .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
            .withMessageContaining("has not paused for this approval yet");

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAnApprovalQueuedBehindAnotherOneIsNotDecidedYet() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        queueSuspend(approvalTask);

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.NOT_PAUSED);
        assertThatExceptionOfType(ApprovalTaskStatusException.class)
            .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
            .withMessageContaining("has not paused for this approval yet");

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testALongDescriptionIsStoredWhole() {
        ApprovalTask approvalTask = approvalTask(jobResumeId(saveJob(Job.Status.WAITING, null)));

        String description = "a".repeat(20_000);

        approvalTask.setDescription(description);

        ApprovalTask createdApprovalTask = approvalTaskFacade.createApprovalTask(approvalTask);

        ApprovalTask storedApprovalTask = approvalTaskService.getApprovalTask(getId(createdApprovalTask));

        assertThat(storedApprovalTask.getDescription()).isEqualTo(description);
    }

    @Test
    void testAnEmbeddedRunResolvesTheEnvironmentOfItsIntegrationInstance() {
        long jobId = saveJob(Job.Status.WAITING, null);

        principalJobService.create(jobId, 9L, PlatformType.EMBEDDED);

        when(embeddedJobPrincipalAccessor.getEnvironmentId(9L)).thenReturn((long) Environment.STAGING.ordinal());

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(approvalTask(jobResumeId(jobId)));

        ApprovalTask storedApprovalTask = approvalTaskService.getApprovalTask(getId(approvalTask));

        assertThat(storedApprovalTask.getEnvironment()).isEqualTo(Environment.STAGING);
    }

    @Test
    void testAnApprovalNoRuleRaisedIsDecidedThroughTheForm() {
        long jobId = saveSuspendedJob(true, Instant.now());

        Job job = jobService.getJob(jobId);

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(
            approvalTask((String) job.getMetadata(MetadataConstants.JOB_RESUME_ID)));

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.FORM);
    }

    @Test
    void testQuestionTaskIsAnsweredOnTheForm() {
        long jobId = saveSuspendedJob(false, Instant.now());

        Job job = jobService.getJob(jobId);

        Map<String, Object> metadata = new HashMap<>(job.getMetadata());

        metadata.put(MetadataConstants.QUESTION_RESUME, true);

        job.setMetadata(metadata);

        jobRepository.save(job);

        ApprovalTask approvalTask = approvalTaskFacade.createApprovalTask(
            approvalTask((String) job.getMetadata(MetadataConstants.JOB_RESUME_ID)));

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.FORM);
    }

    @Test
    void testATaskOfAnEarlierSuspendLeavesItToTheForm() {
        ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

        JobResumeId jobResumeId = JobResumeId.parse(Objects.requireNonNull(approvalTask.getJobResumeId()));

        Job job = jobService.getJob(jobResumeId.getJobId());

        Map<String, Object> metadata = new HashMap<>(job.getMetadata());

        metadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId(jobResumeId.getJobId()));

        job.setMetadata(metadata);

        jobRepository.save(job);

        authenticate("admin@example.com");

        assertThat(getDecisionRoute(approvalTask)).isEqualTo(ApprovalTaskDecisionRoute.FORM);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(String login) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(login, "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    private static User createUser(String email, boolean activated) {
        User user = new User();

        user.setActivated(activated);
        user.setEmail(email);

        return user;
    }

    private static long getId(ApprovalTask approvalTask) {
        return Objects.requireNonNull(approvalTask.getId());
    }

    private ApprovalTaskDecisionRoute getDecisionRoute(ApprovalTask approvalTask) {
        return approvalTaskFacade.getApprovalTaskDecisionRoute(getId(approvalTask));
    }

    private void queueSuspend(ApprovalTask approvalTask) {
        JobResumeId jobResumeId = JobResumeId.parse(Objects.requireNonNull(approvalTask.getJobResumeId()));

        Job job = jobService.getJob(jobResumeId.getJobId());

        Map<String, Object> metadata = new HashMap<>(job.getMetadata());

        metadata.put(
            MetadataConstants.QUEUED_SUSPENDS,
            List.of(
                Map.of(
                    MetadataConstants.JOB_RESUME_ID,
                    Objects.requireNonNull(metadata.get(MetadataConstants.JOB_RESUME_ID)),
                    MetadataConstants.TASK_EXECUTION_RESUME_ID,
                    Objects.requireNonNull(metadata.get(MetadataConstants.TASK_EXECUTION_RESUME_ID)))));
        metadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId(jobResumeId.getJobId()));
        metadata.remove(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        job.setMetadata(metadata);

        jobRepository.save(job);
    }

    private ApprovalTask saveRuleApprovalTask(String triggeredBy, Long ruleWorkspaceId) {
        long jobId = saveJob(Job.Status.WAITING, null);

        String jobResumeId = jobResumeId(jobId);

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true);
        continueParameters.put(ToolSuspendConstants.RULE_IDS, List.of(7));

        if (triggeredBy != null) {
            continueParameters.put(ToolSuspendConstants.RULE_TRIGGERED_BY, triggeredBy);
        }

        if (ruleWorkspaceId != null) {
            continueParameters.put(ToolSuspendConstants.RULE_WORKSPACE_ID, ruleWorkspaceId);
        }

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .taskNumber(1)
            .workflowTask(new WorkflowTask(Map.of("name", "aiAgent1", "type", "aiAgent/v1/chat")))
            .build();

        taskExecution.putMetadata(
            MetadataConstants.SUSPEND, Map.of("continueParameters", continueParameters));

        taskExecution = taskExecutionRepository.save(taskExecution);

        Job job = jobService.getJob(jobId);

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, jobResumeId,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, Objects.requireNonNull(taskExecution.getId())));

        jobRepository.save(job);

        return approvalTaskFacade.createApprovalTask(approvalTask(jobResumeId));
    }

    private void deploy(long jobId, long projectDeploymentId, Environment environment) {
        principalJobService.create(jobId, projectDeploymentId, PlatformType.AUTOMATION);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);

        when(projectDeploymentService.getProjectDeployment(projectDeploymentId)).thenReturn(projectDeployment);
    }

    private long saveJob(Job.Status status, Map<String, Object> metadata) {
        Job job = new Job();

        job.setStatus(status);
        job.setWorkflowId("demo:1234");

        if (metadata != null) {
            job.setMetadata(metadata);
        }

        job = jobRepository.save(job);

        return Objects.requireNonNull(job.getId());
    }

    private long saveSuspendedJob(boolean approvalResume, Instant expiresAt) {
        long jobId = saveJob(Job.Status.WAITING, null);

        Map<String, Object> metadata = new HashMap<>();

        metadata.put(MetadataConstants.APPROVAL_RESUME, approvalResume);
        metadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId(jobId));

        if (expiresAt != null) {
            TaskExecution taskExecution = TaskExecution.builder()
                .jobId(jobId)
                .taskNumber(1)
                .workflowTask(new WorkflowTask(Map.of("name", "approval1", "type", "approval/v1/approve")))
                .build();

            taskExecution.putMetadata(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toString()));

            taskExecution = taskExecutionRepository.save(taskExecution);

            metadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, Objects.requireNonNull(taskExecution.getId()));
        }

        Job job = jobService.getJob(jobId);

        job.setMetadata(metadata);

        jobRepository.save(job);

        return jobId;
    }

    private static ApprovalTask approvalTask(String jobResumeId) {
        ApprovalTask approvalTask = new ApprovalTask();

        approvalTask.setJobResumeId(jobResumeId);
        approvalTask.setName("Approve the order");

        return approvalTask;
    }

    private static String jobResumeId(long jobId) {
        JobResumeId jobResumeId = JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);

        return jobResumeId.toString();
    }

    private String signedToken(long jobId) {
        return approvalTokens.toSignedToken(jobResumeId(jobId), Duration.ofHours(1));
    }

    @Nested
    @Import({
        ApprovalTaskCompletionListener.class, ApprovalTaskExpiryListener.class
    })
    class RunResume {

        @Autowired
        private ApplicationEventPublisher applicationEventPublisher;

        @Autowired
        private ObjectProvider<ApprovalTokens> approvalTokensProvider;

        @Autowired
        private ObjectProvider<MeterRegistry> meterRegistryProvider;

        @Autowired
        private PlatformTransactionManager platformTransactionManager;

        private final JobFacade jobFacade = mock(JobFacade.class);

        private ApprovalTaskFacade resumingApprovalTaskFacade;

        private JobResumeFacade resumingJobResumeFacade;

        @BeforeEach
        void beforeEach() {
            resumingJobResumeFacade = new JobResumeFacadeImpl(
                applicationEventPublisher, approvalTokensProvider, jobFacade, jobService, meterRegistryProvider,
                platformTransactionManager, taskExecutionService, mock(TaskStateFacade.class),
                mock(TempFileStorage.class));

            resumingApprovalTaskFacade = new ApprovalTaskFacadeImpl(
                new ApprovalTaskRuleApprovalResolver(
                    approvalTaskService, approvalTokens, jobService, mock(PermissionService.class),
                    taskExecutionService),
                approvalTaskService, approvalTokens, new JobPrincipalAccessorRegistry(List.of()),
                resumingJobResumeFacade, jobService, principalJobService, projectDeploymentService, PUBLIC_URL,
                taskExecutionService, userService, workflowService);

            authenticate("admin@example.com");
        }

        @Test
        void testDecideCompletesTheTaskAndNamesTheReviewer() {
            ApprovalTask approvalTask = saveSignedRuleApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)));

            ApprovalTask decidedApprovalTask = resumingApprovalTaskFacade.decideApprovalTask(
                getId(approvalTask), true, "Looks fine");

            assertThat(decidedApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.COMPLETED);

            verify(jobFacade).resumeClaimedJob(
                anyLong(), anyLong(),
                eq(Map.of("approved", true, "approvedBy", "admin@example.com", "comment", "Looks fine")));

            assertThatExceptionOfType(ApprovalTaskStatusException.class)
                .isThrownBy(
                    () -> resumingApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
                .withMessageContaining("already decided");
        }

        @Test
        void testAnApprovalWithoutAReviewerLeavesTheTaskOpenForTheDecision() {
            ApprovalTask approvalTask = saveSignedRuleApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)));

            ApprovalTask signedApprovalTask = approvalTaskService.getApprovalTask(getId(approvalTask));

            JobResumeOutcome outcome = resumingJobResumeFacade.resumeJob(
                Objects.requireNonNull(signedApprovalTask.getJobResumeId()), Map.of("approved", true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);

            ApprovalTask openApprovalTask = approvalTaskService.getApprovalTask(getId(approvalTask));

            assertThat(openApprovalTask.getStatus()).isEqualTo(signedApprovalTask.getStatus());

            verifyNoInteractions(jobFacade);

            ApprovalTask decidedApprovalTask = resumingApprovalTaskFacade.decideApprovalTask(
                getId(approvalTask), true, null);

            assertThat(decidedApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.COMPLETED);

            verify(jobFacade).resumeClaimedJob(
                anyLong(), anyLong(), eq(Map.of("approved", true, "approvedBy", "admin@example.com")));
        }

        @Test
        void testDecideAfterTheExpiryFailsTheRunAndExpiresTheTask() {
            ApprovalTask approvalTask = saveSignedRuleApprovalTask(
                Instant.now()
                    .minus(Duration.ofMinutes(1)));

            assertThatExceptionOfType(ApprovalTaskStatusException.class)
                .isThrownBy(
                    () -> resumingApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
                .withMessageContaining("expired");

            ApprovalTask expiredApprovalTask = approvalTaskService.getApprovalTask(getId(approvalTask));

            assertThat(expiredApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.EXPIRED);
            assertThat(jobService.getStaleJobs(Job.Status.FAILED, Instant.now())).hasSize(1);

            verifyNoInteractions(jobFacade);
        }

        @Test
        void testAdminNotOnTheListCannotDecide() {
            ApprovalTask approvalTask = saveSignedApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)),
                Map.of(
                    MetadataConstants.RESPONDENTS,
                    List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana"))));

            for (boolean approved : List.of(true, false)) {
                assertThatExceptionOfType(ApprovalTaskStatusException.class)
                    .isThrownBy(
                        () -> resumingApprovalTaskFacade.decideApprovalTask(getId(approvalTask), approved, null))
                    .withMessage("You can't answer this. Ask the person who set it up for access.");
            }

            assertThat(jobService.getStaleJobs(Job.Status.WAITING, Instant.now())).hasSize(1);
            assertThat(approvalTaskService.getApprovalTask(getId(approvalTask))
                .getStatus())
                    .isEqualTo(ApprovalTask.Status.OPEN);

            verifyNoInteractions(jobFacade);
        }

        @Test
        void testAdminOnTheListDecides() {
            authenticate("admin@localhost.com");

            ApprovalTask approvalTask = saveSignedApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)),
                Map.of(
                    MetadataConstants.RESPONDENTS,
                    List.of(Map.of("place", "BYTECHEF", "id", "admin@localhost.com", "name", "Admin"))));

            ApprovalTask decidedApprovalTask = resumingApprovalTaskFacade.decideApprovalTask(
                getId(approvalTask), true, null);

            assertThat(decidedApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.COMPLETED);

            verify(jobFacade).resumeClaimedJob(
                anyLong(), anyLong(), eq(Map.of("approved", true, "approvedBy", "admin@localhost.com")));
        }

        @Test
        void testTheListIsComparedWithTheEmailOfTheAccount() {
            authenticate("ana");

            when(userService.fetchUserByLogin("ana")).thenReturn(Optional.of(createUser("Ana@example.com", true)));

            ApprovalTask loginApprovalTask = saveListedApprovalTask("ana");

            assertNotAllowed(loginApprovalTask);

            ApprovalTask emailApprovalTask = saveListedApprovalTask("ana@example.com");

            ApprovalTask decidedApprovalTask = resumingApprovalTaskFacade.decideApprovalTask(
                getId(emailApprovalTask), true, null);

            assertThat(decidedApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.COMPLETED);

            verify(jobFacade).resumeClaimedJob(
                anyLong(), anyLong(), eq(Map.of("approved", true, "approvedBy", "ana")));
        }

        @Test
        void testAnAccountThatCannotBeUsedIsNotOnTheList() {
            ApprovalTask approvalTask = saveListedApprovalTask("admin@example.com");

            when(userService.fetchUserByLogin("admin@example.com")).thenReturn(
                Optional.of(createUser("admin@example.com", false)));

            assertNotAllowed(approvalTask);

            when(userService.fetchUserByLogin("admin@example.com")).thenReturn(Optional.empty());

            assertNotAllowed(approvalTask);

            when(userService.fetchUserByLogin("admin@example.com")).thenThrow(new UnsupportedOperationException());

            assertNotAllowed(approvalTask);
        }

        @Test
        void testAnApprovalWithoutAListDoesNotNeedTheEmailOfTheAccount() {
            List<Runnable> accountStubs = List.of(
                () -> when(userService.fetchUserByLogin("admin@example.com")).thenReturn(
                    Optional.of(createUser("admin@example.com", false))),
                () -> when(userService.fetchUserByLogin("admin@example.com")).thenReturn(Optional.empty()),
                () -> when(userService.fetchUserByLogin("admin@example.com")).thenThrow(
                    new UnsupportedOperationException()));

            for (Runnable accountStub : accountStubs) {
                accountStub.run();

                ApprovalTask approvalTask = saveSignedRuleApprovalTask(
                    Instant.now()
                        .plus(Duration.ofHours(1)));

                ApprovalTask decidedApprovalTask = resumingApprovalTaskFacade.decideApprovalTask(
                    getId(approvalTask), true, null);

                assertThat(decidedApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.COMPLETED);
            }

            verify(jobFacade, times(3)).resumeClaimedJob(
                anyLong(), anyLong(), eq(Map.of("approved", true, "approvedBy", "admin@example.com")));
        }

        @Test
        void testSelfApprovalIsStillRefused() {
            authenticate("jane@example.com");

            ApprovalTask approvalTask = saveSignedApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)),
                Map.of(
                    MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true, ToolSuspendConstants.RULE_IDS, List.of(7),
                    ToolSuspendConstants.RULE_TRIGGERED_BY, "jane@example.com", MetadataConstants.RESPONDENTS,
                    List.of(Map.of("place", "BYTECHEF", "id", "jane@example.com", "name", "Jane"))));

            assertThatExceptionOfType(ApprovalTaskStatusException.class)
                .isThrownBy(
                    () -> resumingApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
                .withMessageContaining("You started this run");

            verifyNoInteractions(jobFacade);
        }

        private void assertNotAllowed(ApprovalTask approvalTask) {
            assertThatExceptionOfType(ApprovalTaskStatusException.class)
                .isThrownBy(() -> resumingApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null))
                .withMessage(JobResumeFacade.NOT_ALLOWED_TEXT);

            verifyNoInteractions(jobFacade);
        }

        private ApprovalTask saveListedApprovalTask(String id) {
            return saveSignedApprovalTask(
                Instant.now()
                    .plus(Duration.ofHours(1)),
                Map.of(MetadataConstants.RESPONDENTS, List.of(Map.of("place", "BYTECHEF", "id", id))));
        }

        private ApprovalTask saveSignedRuleApprovalTask(Instant expiresAt) {
            return saveSignedApprovalTask(
                expiresAt,
                Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true, ToolSuspendConstants.RULE_IDS, List.of(7)));
        }

        private ApprovalTask saveSignedApprovalTask(Instant expiresAt, Map<String, Object> continueParameters) {
            ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

            JobResumeId jobResumeId = JobResumeId.parse(Objects.requireNonNull(approvalTask.getJobResumeId()));

            Job job = jobService.getJob(jobResumeId.getJobId());

            Number taskExecutionId = (Number) Objects.requireNonNull(
                job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID));

            TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId.longValue());

            Map<String, Object> suspend = new HashMap<>();

            suspend.put("continueParameters", continueParameters);
            suspend.put("expiresAt", expiresAt.toString());

            taskExecution.putMetadata(MetadataConstants.SUSPEND, suspend);

            taskExecutionRepository.save(taskExecution);

            jdbcTemplate.update(
                "UPDATE approval_task SET job_resume_id = ? WHERE id = ?",
                approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1)), getId(approvalTask));

            return approvalTask;
        }
    }

    @Nested
    @Import({
        ApprovalTaskJobResolver.class, ApprovalTaskMethodSecurityTestConfiguration.class,
        ApprovalTaskFacadeIntTest.MethodSecurityFacadeConfiguration.class
    })
    class MethodSecurity {

        @Autowired
        private JobResumeFacade securedJobResumeFacade;

        @Autowired
        private PermissionService permissionService;

        @Autowired
        private ApprovalTaskFacade securedApprovalTaskFacade;

        @Autowired
        private AuthorizationCheck authorizationCheck;

        @BeforeEach
        void setAuthentication() {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                        "user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        }

        @AfterEach
        void clearAuthentication() {
            SecurityContextHolder.clearContext();

            reset(authorizationCheck, permissionService, securedJobResumeFacade);
        }

        @Test
        void testNonAdminCannotManageApprovalTasks() {
            ApprovalTask approvalTask = approvalTaskService.create(manualApprovalTask("Review"));

            long approvalTaskId = Objects.requireNonNull(approvalTask.getId());

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.createManualApprovalTask(manualApprovalTask("Other")));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.deleteApprovalTask(approvalTaskId));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.getApprovalTask(approvalTaskId));
            assertThat(securedApprovalTaskFacade.getApprovalTasks((Integer) null)).isEmpty();
            assertThat(securedApprovalTaskFacade.getApprovalTasks(List.of(approvalTaskId))).isEmpty();
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.getPendingApprovals(null));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.updateApprovalTask(approvalTask));

            assertThat(approvalTaskService.getApprovalTasks()).singleElement()
                .extracting(ApprovalTask::getName)
                .isEqualTo("Review");
        }

        @Test
        void testOnlyAdminsOfTheRuleWorkspaceDecideARuleApproval() {
            ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", 42L);

            when(securedJobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class)))
                .thenReturn(JobResumeOutcome.OK);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null));

            when(permissionService.hasWorkspaceRole(42L, "ADMIN")).thenReturn(true);

            securedApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null);

            verify(securedJobResumeFacade, times(1)).resumeJob(
                anyString(), anyMap(), eq(Responder.byteChef("user", "user")));
        }

        @Test
        void testOnlyTenantAdminsDecideATenantWideRuleApproval() {
            ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", null);

            when(permissionService.hasWorkspaceRole(anyLong(), anyString())).thenReturn(true);
            when(securedJobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class)))
                .thenReturn(JobResumeOutcome.OK);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null));

            when(authorizationCheck.isTenantAdmin()).thenReturn(true);

            securedApprovalTaskFacade.decideApprovalTask(getId(approvalTask), true, null);

            verify(securedJobResumeFacade, times(1)).resumeJob(
                anyString(), anyMap(), eq(Responder.byteChef("user", "user")));
        }

        @Test
        void testNonAdminCannotReadTheDecisionRoute() {
            ApprovalTask approvalTask = saveRuleApprovalTask("jane@example.com", 42L);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.getApprovalTaskDecisionRoute(getId(approvalTask)));
        }

        @Test
        void testAdminManagesManualApprovalTasks() {
            when(authorizationCheck.isTenantAdmin()).thenReturn(true);

            ApprovalTask manualApprovalTask = manualApprovalTask("Review");

            manualApprovalTask.setEnvironment(Environment.PRODUCTION);

            ApprovalTask approvalTask = securedApprovalTaskFacade.createManualApprovalTask(manualApprovalTask);

            assertThat(approvalTaskService.getApprovalTask(Objects.requireNonNull(approvalTask.getId())))
                .extracting(ApprovalTask::getJobResumeId)
                .isNull();
            assertThat(securedApprovalTaskFacade.getApprovalTasks(Environment.PRODUCTION.ordinal()))
                .extracting(ApprovalTask::getId)
                .containsExactly(approvalTask.getId());
            assertThat(securedApprovalTaskFacade.getApprovalTasks(Environment.DEVELOPMENT.ordinal())).isEmpty();

            when(authorizationCheck.hasPermission(approvalTask.getId(), "ApprovalTask", "DEPLOYMENT_EDIT"))
                .thenReturn(true);

            securedApprovalTaskFacade.deleteApprovalTask(Objects.requireNonNull(approvalTask.getId()));

            assertThat(approvalTaskService.countApprovalTasks()).isZero();
        }

        @Test
        void testOwnerReadsAndUpdatesTheirTaskWithoutAnAdmin() {
            ApprovalTask approvalTask = approvalTaskService.create(manualApprovalTask("Review"));

            long approvalTaskId = Objects.requireNonNull(approvalTask.getId());

            when(authorizationCheck.isResourceOwner(approvalTaskId, "ApprovalTask")).thenReturn(true);

            assertThat(securedApprovalTaskFacade.getApprovalTask(approvalTaskId))
                .extracting(ApprovalTask::getName)
                .isEqualTo("Review");
            assertThat(securedApprovalTaskFacade.getApprovalTasks(List.of(approvalTaskId)))
                .extracting(ApprovalTask::getId)
                .containsExactly(approvalTaskId);

            approvalTask.setName("Reviewed");

            assertThat(securedApprovalTaskFacade.updateApprovalTask(approvalTask))
                .extracting(ApprovalTask::getName)
                .isEqualTo("Reviewed");
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.deleteApprovalTask(approvalTaskId));
        }

        @Test
        void testRunCreatesItsApprovalTaskWithoutAnAdmin() {
            long jobId = saveJob(Job.Status.WAITING, null);

            when(authorizationCheck.hasPermission(jobId, "Job", "DEPLOYMENT_EDIT")).thenReturn(true);

            ApprovalTask approvalTask = securedApprovalTaskFacade.createApprovalTask(approvalTask(jobResumeId(jobId)));

            assertThat(approvalTaskService.getApprovalTask(Objects.requireNonNull(approvalTask.getId())))
                .extracting(ApprovalTask::getEnvironment)
                .isEqualTo(Environment.DEVELOPMENT);
        }

        @Test
        void testRunWithoutDeploymentEditOnItsJobCannotCreateItsApprovalTask() {
            long jobId = saveJob(Job.Status.STOPPED, null);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.createApprovalTask(approvalTask(signedToken(jobId))));

            verify(authorizationCheck).hasPermission(jobId, "Job", "DEPLOYMENT_EDIT");

            assertThat(approvalTaskService.countApprovalTasks()).isZero();
        }

        @Test
        void testUnauthenticatedRunCannotCreateItsApprovalTask() {
            SecurityContextHolder.clearContext();

            long jobId = saveJob(Job.Status.STOPPED, null);

            assertThatThrownBy(() -> securedApprovalTaskFacade.createApprovalTask(approvalTask(jobResumeId(jobId))))
                .isInstanceOfAny(AccessDeniedException.class, AuthenticationCredentialsNotFoundException.class);

            assertThat(approvalTaskService.countApprovalTasks()).isZero();
        }

        private static ApprovalTask manualApprovalTask(String name) {
            ApprovalTask approvalTask = new ApprovalTask();

            approvalTask.setName(name);

            return approvalTask;
        }
    }

    static class MethodSecurityFacadeConfiguration {

        @Bean
        ApprovalTaskRuleApprovalResolver approvalTaskRuleApprovalResolver(
            ApprovalTaskService approvalTaskService, ApprovalTokens approvalTokens, JobService jobService,
            PermissionService permissionService, TaskExecutionService taskExecutionService) {

            return new ApprovalTaskRuleApprovalResolver(
                approvalTaskService, approvalTokens, jobService, permissionService, taskExecutionService);
        }

        @Bean
        JobResumeFacade securedJobResumeFacade() {
            return mock(JobResumeFacade.class);
        }

        @Bean
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }

        @Bean
        ApprovalTaskFacade securedApprovalTaskFacade(
            ApprovalTaskRuleApprovalResolver approvalTaskRuleApprovalResolver,
            ApprovalTaskService approvalTaskService, ApprovalTokens approvalTokens, JobResumeFacade jobResumeFacade,
            JobService jobService, PrincipalJobService principalJobService,
            TaskExecutionService taskExecutionService) {

            UserService userService = mock(UserService.class);

            when(userService.fetchUserByLogin("user")).thenReturn(Optional.of(createUser("user", true)));

            return new ApprovalTaskFacadeImpl(
                approvalTaskRuleApprovalResolver, approvalTaskService, approvalTokens,
                new JobPrincipalAccessorRegistry(List.of()), jobResumeFacade, jobService, principalJobService,
                mock(ProjectDeploymentService.class), PUBLIC_URL, taskExecutionService,
                userService, mock(WorkflowService.class));
        }
    }
}
