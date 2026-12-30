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
import static org.mockito.ArgumentMatchers.argThat;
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
import com.bytechef.atlas.execution.dto.JobParametersDTO;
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
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.listener.ApprovalTaskCompletionListener;
import com.bytechef.automation.task.listener.ApprovalTaskExpiryListener;
import com.bytechef.automation.task.security.ApprovalTaskJobResolver;
import com.bytechef.automation.task.security.ApprovalTaskRuleApprovalResolver;
import com.bytechef.automation.task.service.ApprovalTaskService;
import com.bytechef.component.approval.task.cluster.ApprovalTaskApprovalChannel;
import com.bytechef.component.chat.cluster.ChatApprovalChannel;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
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
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowChildJobLauncher;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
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

        insertUser(21L);
        insertUser(22L);

        when(embeddedJobPrincipalAccessor.getType()).thenReturn(PlatformType.EMBEDDED);
        when(userService.fetchUserByLogin(anyString())).thenAnswer(
            invocation -> Optional.of(createUser(invocation.getArgument(0), true)));

        approvalTaskFacade = new ApprovalTaskFacadeImpl(
            new ApprovalTaskRuleApprovalResolver(
                approvalTaskService, approvalTokens, jobService, mock(PermissionService.class), taskExecutionService),
            approvalTaskService, approvalTokens,
            new JobPrincipalAccessorRegistry(List.of(embeddedJobPrincipalAccessor)),
            jobResumeFacade, jobService, mock(PermissionService.class), principalJobService, projectDeploymentService,
            PUBLIC_URL, taskExecutionService, userService, workflowService);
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

    @Test
    void testEveryListedAccountGetsItsOwnTask() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.STAGING);
        saveAccount(21L, "ana@example.com", true);
        saveAccount(22L, "bob@example.com", true);

        ApprovalTask approvalTask = approvalTask(signedToken(jobId));

        approvalTask.setDescription("It goes to all customers.");
        approvalTask.setDueDate(Instant.parse("2099-01-01T00:00:00Z"));

        assertThat(createRespondentApprovalTasks(approvalTask, "ana@example.com", "bob@example.com"))
            .isEqualTo(RespondentApprovalTasks.CREATED);

        List<ApprovalTask> approvalTasks = approvalTaskService.getApprovalTasks();

        assertThat(approvalTasks)
            .extracting(ApprovalTask::getAssigneeId)
            .containsExactlyInAnyOrder(21L, 22L);
        assertThat(approvalTasks).allSatisfy(createdApprovalTask -> {
            assertThat(createdApprovalTask.getName()).isEqualTo("Approve the order");
            assertThat(createdApprovalTask.getDescription()).isEqualTo("It goes to all customers.");
            assertThat(createdApprovalTask.getDueDate()).isEqualTo(Instant.parse("2099-01-01T00:00:00Z"));
            assertThat(createdApprovalTask.getEnvironment()).isEqualTo(Environment.STAGING);
            assertThat(createdApprovalTask.getJobId()).isEqualTo(jobId);
            assertThat(createdApprovalTask.getJobResumeId()).isEqualTo(approvalTask.getJobResumeId());
            assertThat(createdApprovalTask.getPriority()).isEqualTo(approvalTask.getPriority());
            assertThat(createdApprovalTask.getStatus()).isEqualTo(ApprovalTask.Status.OPEN);
        });
    }

    @Test
    void testAnAccountThatCannotBeUsedGetsNoTask() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);
        saveAccount(22L, "bob@example.com", false);

        assertThat(
            createRespondentApprovalTasks(
                approvalTask(signedToken(jobId)), "bob@example.com", "unknown@example.com"))
                    .isEqualTo(RespondentApprovalTasks.NO_ACCOUNT);
        assertThat(approvalTaskService.countApprovalTasks()).isZero();

        assertThat(
            createRespondentApprovalTasks(
                approvalTask(signedToken(jobId)), "bob@example.com", "unknown@example.com", "ana@example.com"))
                    .isEqualTo(RespondentApprovalTasks.CREATED);
        assertThat(approvalTaskService.getApprovalTasks())
            .extracting(ApprovalTask::getAssigneeId)
            .containsExactly(21L);
    }

    @Test
    void testTheSameRequestGivesAnAccountOneTask() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        String jobResumeId = jobResumeId(jobId);

        String token = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));
        String otherToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(2));

        assertThat(otherToken).isNotEqualTo(token);

        for (String currentToken : List.of(token, token, otherToken)) {
            assertThat(createRespondentApprovalTasks(approvalTask(currentToken), "ana@example.com", "ANA@example.com"))
                .isEqualTo(RespondentApprovalTasks.CREATED);
        }

        assertThat(approvalTaskService.countApprovalTasks()).isEqualTo(1);

        createRespondentApprovalTasks(approvalTask(signedToken(jobId)), "ana@example.com");

        assertThat(approvalTaskService.countApprovalTasks()).isEqualTo(2);
    }

    @Test
    void testATaskWithoutAnAssigneeIsNoDuplicate() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        String token = signedToken(jobId);

        approvalTaskFacade.createApprovalTask(approvalTask(token));

        createRespondentApprovalTasks(approvalTask(token), "ana@example.com");

        assertThat(approvalTaskService.getApprovalTasks())
            .extracting(ApprovalTask::getAssigneeId)
            .containsExactlyInAnyOrder(null, 21L);
    }

    @Test
    void testNobodyIsAskedWhenThePersonChattingIsListed() {
        long jobId = saveJob(Job.Status.STARTED, Map.of("startedBy", "ana"));

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "Ana@example.com", true);
        saveAccount(22L, "bob@example.com", true);

        when(userService.fetchUserByLogin("ana")).thenReturn(Optional.of(createUser("Ana@example.com", true)));

        RespondentApprovalTasks respondentApprovalTasks = approvalTaskFacade.createRespondentApprovalTasks(
            approvalTask(signedToken(jobId)), List.of("bob@example.com", "ana@example.com"), true);

        assertThat(respondentApprovalTasks).isEqualTo(RespondentApprovalTasks.NOT_NEEDED);
        assertThat(approvalTaskService.countApprovalTasks()).isZero();
    }

    @Test
    void testEverybodyIsAskedWhenThePersonIsUnknown() {
        saveAccount(21L, "ana@example.com", true);

        when(userService.fetchUserByLogin("ana")).thenReturn(Optional.of(createUser("ana@example.com", true)));
        when(userService.fetchUserByLogin("inactive")).thenReturn(Optional.of(createUser("ana@example.com", false)));

        List<Map<String, Object>> metadataOfUnknownPeople = List.of(
            Map.of(), Map.of("startedBy", "ana", "restartedBy", "bob"), Map.of("startedBy", "inactive"),
            Map.of("startedBy", 7));

        for (Map<String, Object> metadata : metadataOfUnknownPeople) {
            assertThat(createTasksOfARun(metadata, true)).isEqualTo(RespondentApprovalTasks.CREATED);
        }

        assertThat(createTasksOfARun(Map.of("startedBy", "ana"), false)).isEqualTo(RespondentApprovalTasks.CREATED);
        assertThat(approvalTaskService.countApprovalTasks()).isEqualTo(metadataOfUnknownPeople.size() + 1);
    }

    @Test
    void testAListedPersonNeedsNobodyElseWithoutADeployment() {
        long jobId = saveJob(Job.Status.STARTED, Map.of("startedBy", "ana@example.com"));

        saveAccount(21L, "bob@example.com", true);

        for (Map.Entry<String, RespondentApprovalTasks> entry : Map.of(
            "ana@example.com", RespondentApprovalTasks.NOT_NEEDED, "bob@example.com",
            RespondentApprovalTasks.NOT_SUPPORTED, "carol@example.com", RespondentApprovalTasks.NO_ACCOUNT)
            .entrySet()) {

            assertThat(
                approvalTaskFacade.createRespondentApprovalTasks(
                    approvalTask(signedToken(jobId)), List.of(entry.getKey()), true)).isEqualTo(entry.getValue());
        }
    }

    @Test
    void testALongTitleFitsIntoTheTable() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        ApprovalTask approvalTask = ApprovalTask.ofRequest(
            "\uD83D\uDE00".repeat(200), null, signedToken(jobId), null);

        createRespondentApprovalTasks(approvalTask, "ana@example.com");

        approvalTaskFacade.createApprovalTask(approvalTask);

        assertThat(approvalTaskService.getApprovalTasks())
            .extracting(ApprovalTask::getName)
            .containsExactly("\uD83D\uDE00".repeat(127) + "\u2026", "\uD83D\uDE00".repeat(127) + "\u2026");
    }

    @Test
    void testMissingAccountsAreReportedOnceWithoutTheirEmails(CapturedOutput capturedOutput) {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        createRespondentApprovalTasks(
            approvalTask(signedToken(jobId)), "bob@example.com", "ana@example.com", "carol@example.com");

        String output = capturedOutput.getAll();

        assertThat(output).containsOnlyOnce("who can answer a request of run " + jobId)
            .contains("2 of 3 people")
            .doesNotContain("bob@example.com", "carol@example.com");
    }

    @Test
    void testTheChatAndTheApprovalTaskChannelGiveEachPersonOneTask() throws Exception {
        saveAccount(21L, "ana@example.com", true);
        saveAccount(22L, "bob@example.com", true);

        for (String startedBy : List.of("ana@example.com", "carol@example.com")) {
            jdbcTemplate.update("DELETE FROM approval_task");

            long jobId =
                saveJob(Job.Status.STARTED, Map.of("startedBy", startedBy, MetadataConstants.STREAMED_EXECUTION, true));

            deploy(jobId, 7L, Environment.PRODUCTION);

            performBothChannels(jobId, signedToken(jobId));

            assertThat(approvalTaskService.getApprovalTasks())
                .extracting(ApprovalTask::getAssigneeId)
                .containsExactlyInAnyOrder(21L, 22L);
        }
    }

    @Test
    void testTheOthersAreAskedForAnApprovalInsideACalledWorkflow() {
        long jobId = saveJob(
            Job.Status.STARTED, Map.of("startedBy", "carol@example.com", MetadataConstants.STREAMED_EXECUTION, true));

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        List<Long> childJobIds = new ArrayList<>();
        ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);

        when(childJobPrincipalFactory.createChildJob(anyLong(), any())).thenAnswer(invocation -> {
            JobParametersDTO jobParametersDTO = invocation.getArgument(1);

            long childJobId = saveJob(Job.Status.STARTED, jobParametersDTO.getMetadata());

            deploy(childJobId, 8L, Environment.PRODUCTION);

            childJobIds.add(childJobId);

            return childJobId;
        });

        TaskExecution taskExecution = TaskExecution.builder()
            .id(5L)
            .jobId(jobId)
            .workflowTask(new WorkflowTask(Map.of("name", "subflow1", "type", "subflow/v1")))
            .build();

        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, jobService.getJob(jobId), taskExecution,
            new Subflow("child:1", "newWorkflowCall"), Map.of());

        long childJobId = childJobIds.getFirst();

        String token = signedToken(childJobId);

        assertThat(
            approvalTaskFacade.createRespondentApprovalTasks(approvalTask(token), List.of("carol@example.com"), true))
                .isEqualTo(RespondentApprovalTasks.NOT_NEEDED);
        assertThat(
            approvalTaskFacade.createRespondentApprovalTasks(approvalTask(token), List.of("ana@example.com"), true))
                .isEqualTo(RespondentApprovalTasks.CREATED);
        assertThat(approvalTaskService.getApprovalTasks())
            .extracting(ApprovalTask::getAssigneeId)
            .containsExactly(21L);
    }

    @Test
    void testOnlyAKnownPersonOutsideTheListIsToldWhetherOthersWereAsked() {
        saveAccount(21L, "ana@example.com", true);

        List<Map<String, Object>> metadataOfOtherPeople = List.of(
            Map.of(), Map.of("startedBy", "ana@example.com"),
            Map.of("startedBy", "carol@example.com", "restartedBy", "bob@example.com"));

        for (Map<String, Object> metadata : metadataOfOtherPeople) {
            long otherJobId = saveJob(Job.Status.WAITING, metadata);

            assertThat(
                approvalTaskFacade.fetchRespondentApprovalTasks(signedToken(otherJobId), List.of("ana@example.com")))
                    .isEqualTo(RespondentApprovalTasks.NOT_NEEDED);
        }

        long jobId = saveJob(Job.Status.WAITING, Map.of("startedBy", "carol@example.com"));

        deploy(jobId, 7L, Environment.PRODUCTION);

        String token = signedToken(jobId);

        assertThat(approvalTaskFacade.fetchRespondentApprovalTasks("unknown", List.of("ana@example.com")))
            .isEqualTo(RespondentApprovalTasks.NOT_NEEDED);

        createRespondentApprovalTasks(approvalTask(signedToken(jobId)), "ana@example.com");
        approvalTaskFacade.createApprovalTask(approvalTask(token));

        assertThat(approvalTaskFacade.fetchRespondentApprovalTasks(token, List.of()))
            .isEqualTo(RespondentApprovalTasks.NO_ACCOUNT);
        assertThat(approvalTaskFacade.fetchRespondentApprovalTasks(token, List.of("dave@example.com")))
            .isEqualTo(RespondentApprovalTasks.NO_ACCOUNT);
        assertThat(approvalTaskFacade.fetchRespondentApprovalTasks(token, List.of("ana@example.com")))
            .isEqualTo(RespondentApprovalTasks.NOT_SUPPORTED);

        createRespondentApprovalTasks(approvalTask(token), "ana@example.com");

        assertThat(approvalTaskFacade.fetchRespondentApprovalTasks(token, List.of("ana@example.com")))
            .isEqualTo(RespondentApprovalTasks.CREATED);
    }

    @Test
    void testAnEmbeddedRunGetsNoAssignedTask() {
        saveAccount(21L, "ana@example.com", true);

        long embeddedJobId = saveJob(Job.Status.STARTED, null);

        principalJobService.create(embeddedJobId, 9L, PlatformType.EMBEDDED);

        long jobId = saveJob(Job.Status.STARTED, null);

        for (long currentJobId : List.of(embeddedJobId, jobId)) {
            assertThat(createRespondentApprovalTasks(approvalTask(signedToken(currentJobId)), "ana@example.com"))
                .isEqualTo(RespondentApprovalTasks.NOT_SUPPORTED);
        }

        assertThat(approvalTaskService.countApprovalTasks()).isZero();
    }

    @Test
    void testAnInvalidTokenCreatesNoTasks() {
        saveAccount(21L, "ana@example.com", true);

        assertThatThrownBy(() -> createRespondentApprovalTasks(approvalTask("forged"), "ana@example.com"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid or expired approval token");

        assertThat(approvalTaskService.countApprovalTasks()).isZero();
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

    @Test
    void testATaskFromBeforeTheJobIdWasStoredIsNotCreatedAgain() {
        long jobId = saveJob(Job.Status.STARTED, null);

        deploy(jobId, 7L, Environment.PRODUCTION);
        saveAccount(21L, "ana@example.com", true);

        String token = signedToken(jobId);

        createRespondentApprovalTasks(approvalTask(token), "ana@example.com");

        assertThat(jdbcTemplate.update("UPDATE approval_task SET job_id = NULL")).isEqualTo(1);

        createRespondentApprovalTasks(approvalTask(token), "ana@example.com");

        assertThat(approvalTaskService.getApprovalTasks()).hasSize(1);
    }

    @Test
    void testTheTaskOfARunNamesItsJob() {
        long jobId = saveJob(Job.Status.STARTED, null);

        approvalTaskFacade.createApprovalTask(approvalTask(signedToken(jobId)));

        assertThat(approvalTaskService.getApprovalTasks())
            .extracting(ApprovalTask::getJobId)
            .containsExactly(jobId);
    }

    private void saveAccount(long id, String email, boolean activated) {
        User user = createUser(email, activated);

        user.setId(id);

        when(userService.fetchUserByEmail(argThat(email::equalsIgnoreCase))).thenReturn(Optional.of(user));
    }

    private RespondentApprovalTasks createTasksOfARun(Map<String, Object> metadata, boolean onlyForOthers) {
        long jobId = saveJob(Job.Status.STARTED, metadata);

        deploy(jobId, 7L, Environment.PRODUCTION);

        return approvalTaskFacade.createRespondentApprovalTasks(
            approvalTask(signedToken(jobId)), List.of("ana@example.com"), onlyForOthers);
    }

    private void performBothChannels(long jobId, String token) throws Exception {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(jobId);

        Parameters inputParameters = ParametersFactory.create(
            Map.of(
                "formTitle", "Approve the order", "respondentEmails", List.of("ana@example.com", "bob@example.com"),
                "respondentsRestricted", true, "resumeId", token));

        ClusterElementDefinition<ApprovalChannelFunction> chatClusterElementDefinition = ChatApprovalChannel.of(
            approvalTaskFacade, jobService, mock(MessageBroker.class));
        ClusterElementDefinition<ApprovalChannelFunction> approvalTaskClusterElementDefinition =
            ApprovalTaskApprovalChannel.of(approvalTaskFacade);

        for (ClusterElementDefinition<ApprovalChannelFunction> clusterElementDefinition : List.of(
            chatClusterElementDefinition, approvalTaskClusterElementDefinition)) {

            ApprovalChannelFunction approvalChannelFunction = clusterElementDefinition.getElement();

            approvalChannelFunction.apply(inputParameters, inputParameters, PUBLIC_URL + "/resume/1", context);
        }
    }

    private RespondentApprovalTasks createRespondentApprovalTasks(ApprovalTask approvalTask, String... emails) {
        return approvalTaskFacade.createRespondentApprovalTasks(approvalTask, List.of(emails), false);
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

    private void insertUser(long id) {
        jdbcTemplate.update(
            """
                INSERT INTO "user"
                    (id, login, password_hash, email, activated, uuid, created_by, created_date, last_modified_by,
                     last_modified_date)
                VALUES (?, ?, 'n/a', ?, true, gen_random_uuid(), 'test', now(), 'test', now())
                ON CONFLICT (id) DO NOTHING
                """,
            id, "user-" + id, "user-" + id + "@example.com");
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
                resumingJobResumeFacade, jobService, mock(PermissionService.class), principalJobService,
                projectDeploymentService, PUBLIC_URL, taskExecutionService, userService, workflowService);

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
        void testAnAnswerCompletesTheTaskOfEveryoneAsked() {
            ApprovalTask approvalTask = saveListedApprovalTask("admin@example.com");

            String token = Objects.requireNonNull(
                approvalTaskService.getApprovalTask(getId(approvalTask))
                    .getJobResumeId());

            List<Long> approvalTaskIds = new ArrayList<>(List.of(getId(approvalTask)));

            for (long assigneeId : List.of(21L, 22L)) {
                ApprovalTask assignedApprovalTask = approvalTask(token);

                assignedApprovalTask.setAssigneeId(assigneeId);

                approvalTaskIds.add(getId(approvalTaskService.create(assignedApprovalTask)));
            }

            ApprovalTask otherApprovalTask = approvalTaskService.create(approvalTask(signedToken(saveJob(
                Job.Status.WAITING, null))));

            JobResumeOutcome outcome = resumingJobResumeFacade.resumeRestrictedJob(
                token, Map.of("approved", true), Responder.byteChef("admin@example.com", "admin"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
            assertThat(approvalTaskIds).allSatisfy(
                approvalTaskId -> assertThat(getStatus(approvalTaskId)).isEqualTo(ApprovalTask.Status.COMPLETED));
            assertThat(getStatus(getId(otherApprovalTask))).isEqualTo(ApprovalTask.Status.OPEN);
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

        private ApprovalTask.Status getStatus(long approvalTaskId) {
            ApprovalTask approvalTask = approvalTaskService.getApprovalTask(approvalTaskId);

            return approvalTask.getStatus();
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
        private ApprovalTaskRuleApprovalResolver approvalTaskRuleApprovalResolver;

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
        void testThePageListsOnlyTheTasksOfTheSignedInPerson() {
            ApprovalTask ownApprovalTask = saveAssignedApprovalTask(21L);

            saveAssignedApprovalTask(22L);
            saveAssignedApprovalTask(null);

            when(authorizationCheck.isCurrentUser(21L)).thenReturn(true);

            for (Integer environmentId : Arrays.asList(null, Environment.DEVELOPMENT.ordinal())) {
                assertThat(securedApprovalTaskFacade.getApprovalTasks(environmentId))
                    .extracting(ApprovalTask::getId)
                    .containsExactly(ownApprovalTask.getId());
            }

            when(permissionService.isTenantAdmin()).thenReturn(true);
            when(authorizationCheck.isTenantAdmin()).thenReturn(true);

            assertThat(securedApprovalTaskFacade.getApprovalTasks((Integer) null)).hasSize(3);
        }

        @Test
        void testOnlyTheTasksOfTheSignedInPersonAreRead() {
            ApprovalTask approvalTask = saveAssignedApprovalTask(21L);

            saveAssignedApprovalTask(22L);
            saveAssignedApprovalTask(null);

            when(authorizationCheck.isTenantAdmin()).thenReturn(true);

            for (Integer environmentId : Arrays.asList(null, Environment.DEVELOPMENT.ordinal())) {
                assertThat(securedApprovalTaskFacade.getApprovalTasks(environmentId))
                    .extracting(ApprovalTask::getId)
                    .containsExactly(approvalTask.getId());
            }

            assertThat(securedApprovalTaskFacade.getApprovalTasks(Environment.PRODUCTION.ordinal())).isEmpty();
        }

        @Test
        void testTheTasksReadAreStillFiltered() {
            saveAssignedApprovalTask(21L);

            assertThat(securedApprovalTaskFacade.getApprovalTasks((Integer) null)).isEmpty();

            verify(authorizationCheck).isCurrentUser(21L);
        }

        @Test
        void testTheAssigneeReadsTheTaskAndItsRouteWithoutAnyWorkspaceRole() {
            ApprovalTask approvalTask = saveAssignedApprovalTask(21L);

            when(authorizationCheck.isCurrentUser(21L)).thenReturn(true);

            ApprovalTask readApprovalTask = securedApprovalTaskFacade.getApprovalTask(getId(approvalTask));

            assertThat(readApprovalTask.getId()).isEqualTo(approvalTask.getId());
            assertThat(securedApprovalTaskFacade.getApprovalTaskDecisionRoute(getId(approvalTask)))
                .isEqualTo(ApprovalTaskDecisionRoute.FORM);
        }

        @Test
        void testATaskWithoutAnAssigneeBelongsToNobody() {
            ApprovalTask assignedApprovalTask = saveAssignedApprovalTask(21L);
            ApprovalTask approvalTask = saveAssignedApprovalTask(null);

            long missingApprovalTaskId = getId(approvalTask) + 1000;

            assertThat(approvalTaskRuleApprovalResolver.getAssigneeId(getId(assignedApprovalTask))).isEqualTo(21L);
            assertThat(approvalTaskRuleApprovalResolver.getAssigneeId(getId(approvalTask))).isEqualTo(-1L);
            assertThat(approvalTaskRuleApprovalResolver.getAssigneeId(missingApprovalTaskId)).isEqualTo(-1L);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.getApprovalTask(getId(approvalTask)));

            verify(authorizationCheck).isCurrentUser(-1L);
        }

        @Test
        void testNobodyElseReadsTheTask() {
            ApprovalTask otherApprovalTask = saveAssignedApprovalTask(22L);
            ApprovalTask approvalTask = saveAssignedApprovalTask(null);

            when(authorizationCheck.isCurrentUser(21L)).thenReturn(true);

            long missingApprovalTaskId = getId(approvalTask) + 1000;

            for (long approvalTaskId : List.of(
                getId(otherApprovalTask), getId(approvalTask), missingApprovalTaskId)) {

                assertThatExceptionOfType(AccessDeniedException.class)
                    .isThrownBy(() -> securedApprovalTaskFacade.getApprovalTask(approvalTaskId));
                assertThatExceptionOfType(AccessDeniedException.class)
                    .isThrownBy(() -> securedApprovalTaskFacade.getApprovalTaskDecisionRoute(approvalTaskId));
            }
        }

        @Test
        void testTheAssigneeCannotChangeTheTask() {
            ApprovalTask approvalTask = saveAssignedApprovalTask(21L);

            long approvalTaskId = getId(approvalTask);

            when(authorizationCheck.isCurrentUser(21L)).thenReturn(true);
            when(authorizationCheck.isResourceOwner(approvalTaskId, "ApprovalTask")).thenReturn(true);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.updateApprovalTask(approvalTask));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.deleteApprovalTask(approvalTaskId));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.decideApprovalTask(approvalTaskId, true, null));
            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(() -> securedApprovalTaskFacade.getPendingApprovals(null));

            verifyNoInteractions(securedJobResumeFacade);

            assertThat(approvalTaskService.countApprovalTasks()).isEqualTo(1);
        }

        @Test
        void testAdminManagesManualApprovalTasks() {
            when(permissionService.isTenantAdmin()).thenReturn(true);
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
        void testOwnerReadsTheirTasksByIdWithoutAnAdmin() {
            ApprovalTask approvalTask = saveAssignedApprovalTask(21L);
            ApprovalTask otherApprovalTask = saveAssignedApprovalTask(22L);

            when(authorizationCheck.isResourceOwner(approvalTask.getId(), "ApprovalTask")).thenReturn(true);

            assertThat(
                securedApprovalTaskFacade.getApprovalTasks(List.of(getId(approvalTask), getId(otherApprovalTask))))
                    .extracting(ApprovalTask::getId)
                    .containsExactly(approvalTask.getId());
        }

        @Test
        void testDeploymentEditorUpdatesTheTaskWithoutAnAdmin() {
            ApprovalTask approvalTask = approvalTaskService.create(manualApprovalTask("Review"));

            when(authorizationCheck.hasPermission(approvalTask.getId(), "ApprovalTask", "DEPLOYMENT_EDIT"))
                .thenReturn(true);

            approvalTask.setName("Reviewed");

            assertThat(securedApprovalTaskFacade.updateApprovalTask(approvalTask))
                .extracting(ApprovalTask::getName)
                .isEqualTo("Reviewed");
        }

        @Test
        void testRunWithoutDeploymentEditOnItsJobCannotCreateRespondentApprovalTasks() {
            long jobId = saveJob(Job.Status.STOPPED, null);

            assertThatExceptionOfType(AccessDeniedException.class)
                .isThrownBy(
                    () -> securedApprovalTaskFacade.createRespondentApprovalTasks(
                        approvalTask(signedToken(jobId)), List.of("jane@example.com"), false));

            verify(authorizationCheck).hasPermission(jobId, "Job", "DEPLOYMENT_EDIT");

            assertThat(approvalTaskService.countApprovalTasks()).isZero();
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

        private ApprovalTask saveAssignedApprovalTask(Long assigneeId) {
            ApprovalTask approvalTask = manualApprovalTask("Review");

            approvalTask.setAssigneeId(assigneeId);

            return approvalTaskService.create(approvalTask);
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
            JobService jobService, PermissionService permissionService, PrincipalJobService principalJobService,
            TaskExecutionService taskExecutionService) {

            UserService userService = mock(UserService.class);

            User user = createUser("user", true);

            user.setId(21L);

            when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
            when(userService.fetchUserByLogin("user")).thenReturn(Optional.of(user));

            return new ApprovalTaskFacadeImpl(
                approvalTaskRuleApprovalResolver, approvalTaskService, approvalTokens,
                new JobPrincipalAccessorRegistry(List.of()), jobResumeFacade, jobService, permissionService,
                principalJobService, mock(ProjectDeploymentService.class), PUBLIC_URL, taskExecutionService,
                userService, mock(WorkflowService.class));
        }
    }
}
