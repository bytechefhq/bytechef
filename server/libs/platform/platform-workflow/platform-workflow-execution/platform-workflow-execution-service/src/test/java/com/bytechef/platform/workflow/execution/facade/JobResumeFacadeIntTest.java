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

package com.bytechef.platform.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.ApprovalId;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.config.PlatformWorkflowExecutionIntTestConfiguration;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException.Reason;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.tenant.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.InputStream;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.AdditionalAnswers;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Import({
    JobFacadeImpl.class, JobResumeFacadeImpl.class, JobResumeFacadeIntTest.JobServiceTestConfiguration.class,
    TaskExecutionServiceImpl.class
})
@RecordApplicationEvents
@SpringBootTest(
    classes = PlatformWorkflowExecutionIntTestConfiguration.class)
class JobResumeFacadeIntTest {

    private static final Responder ANA = Responder.slack("U1", "@ana", Set.of(10L));
    private static final Responder BOB = Responder.slack("U2", "@bob", Set.of(10L));
    private static final Responder TEAMS_ANA = Responder.microsoftTeamsBot("aad-1", "Ana", Set.of(10L));
    private static final Responder JANE = Responder.slack("U3", "@jane", Set.of(10L));
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    static final String SIGNING_SECRET = createSigningSecret();

    private static final int FAILED_JOB_CURRENT_TASK = 2;
    private static final String FAILED_JOB_ERROR_MESSAGE = "The step failed";
    private static final long MISSING_JOB_ID = 999_999L;
    private static final long MISSING_TASK_EXECUTION_ID = 999_999L;
    private static final String TENANT_ID = "000001";

    @DynamicPropertySource
    static void signingSecretProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("bytechef.approval.signed-token.clock-skew", () -> "PT60S");
        dynamicPropertyRegistry.add("bytechef.approval.signed-token.default-ttl", () -> "P30D");
        dynamicPropertyRegistry.add("bytechef.approval.signed-token.secret", () -> SIGNING_SECRET);
    }

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private ApprovalTokens approvalTokens;

    @MockitoBean
    private ContextService contextService;

    @Autowired
    private DeliveredResumeJobEventRecorder deliveredResumeJobEventRecorder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobResumeFacade jobResumeFacade;

    @MockitoSpyBean
    private JobService jobService;

    private SimpleMeterRegistry meterRegistry;

    private JobResumeFacade meteredJobResumeFacade;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @MockitoSpyBean
    private TaskExecutionService taskExecutionService;

    @MockitoBean
    private TaskFileStorage taskFileStorage;

    @Autowired
    private TaskStateFacade taskStateFacade;

    @MockitoBean
    private TempFileStorage tempFileStorage;

    @MockitoBean
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        deliveredResumeJobEventRecorder.clear();

        meterRegistry = new SimpleMeterRegistry();

        meteredJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(approvalTokens), new TransactionTemplate(platformTransactionManager));
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM task_state");
        jdbcTemplate.update("UPDATE job SET parent_task_execution_id = NULL");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");
    }

    @Test
    void testRestartJobRecordsWhoRestartedIt() {
        long jobId = saveJob(Job.Status.FAILED, false, null);

        jobResumeFacade.restartJob(jobId, "jane@example.com");

        Job restartedJob = jobService.getJob(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(restartedJob.getMetadata(MetadataConstants.RESTARTED_BY)).isEqualTo("jane@example.com");
    }

    @Test
    void testRestartJobWithoutAUserForgetsTheEarlierOne() {
        long jobId = saveJob(Job.Status.FAILED, false, null);

        putJobMetadata(jobId, Map.of(MetadataConstants.RESTARTED_BY, "jane@example.com"));

        jobResumeFacade.restartJob(jobId, null);

        Job restartedJob = jobService.getJob(jobId);

        assertThat(restartedJob.getMetadata(MetadataConstants.RESTARTED_BY)).isNull();
    }

    @Test
    void testRestartJobKeepsTheMarksOfAnAppRun() {
        long jobId = saveJob(Job.Status.FAILED, false, null);

        putJobMetadata(jobId, Map.of("startedFromApp", true, "startedBy", "ada"));

        jobResumeFacade.restartJob(jobId, "bob");

        Map<String, Object> metadata = new HashMap<>(getJobMetadata(jobId));

        assertThat(metadata)
            .containsEntry("startedFromApp", true)
            .containsEntry("startedBy", "ada")
            .containsEntry(MetadataConstants.RESTARTED_BY, "bob");
    }

    @Test
    void testRestartJobLeavesARunningJobAlone() {
        long jobId = saveJob(Job.Status.STARTED, false, null);

        assertThatThrownBy(() -> jobResumeFacade.restartJob(jobId, "jane@example.com"))
            .isInstanceOf(IllegalArgumentException.class);

        Job runningJob = jobService.getJob(jobId);

        assertThat(runningJob.getMetadata(MetadataConstants.RESTARTED_BY)).isNull();
    }

    @Test
    void testRestartJobAfterAnExpiredApprovalForgetsTheOldApproval() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String expiredJobResumeId = getStoredJobResumeId(jobId);

        assertThat(jobResumeFacade.resumeExpiredJob(expiredJobResumeId)).isEqualTo(JobResumeOutcome.JOB_FAILED);

        jobResumeFacade.restartJob(jobId, "jane@example.com");

        Job restartedJob = jobService.getJob(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(restartedJob.getError()).isNull();
        assertThat(restartedJob.getMetadata(MetadataConstants.JOB_RESUME_ID)).isNull();
        assertThat(restartedJob.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID)).isNull();

        String expiredToken = approvalTokens.toSignedToken(expiredJobResumeId, Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeJob(expiredToken, Map.of("approved", true))).isEqualTo(JobResumeOutcome.GONE);
    }

    @Test
    void testATimerDoesNotResumeAStoppedJobWhateverItsMetadata() {
        long jobId = saveStoppedJobWithAnOpenSuspend();

        assertThat(jobResumeFacade.resumeExpiredJob(getStoredJobResumeId(jobId))).isEqualTo(JobResumeOutcome.GONE);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);

        assertNothingResumed();
    }

    @Test
    void testAnApprovalDoesNotResumeAStoppedJobWhateverItsMetadata() {
        long jobId = saveStoppedJobWithAnOpenSuspend();

        putJobMetadata(jobId, Map.of(MetadataConstants.APPROVAL_RESUME, true));

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true))).isEqualTo(JobResumeOutcome.GONE);

        ApprovalId approvalId = ApprovalId.of(jobId, true);

        String approvalLinkToken = approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeApproval(approvalLinkToken)).isEqualTo(JobResumeOutcome.GONE);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);

        assertNothingResumed();
    }

    @Test
    void testRestartFailedJobStartsItAgain() {
        long jobId = saveFailedJob();

        putJobMetadata(jobId, Map.of(MetadataConstants.RESTARTED_BY, "jane@example.com", "foo", "bar"));

        Instant failedStartDate = getStoredStartDate(jobId);

        jobResumeFacade.restartFailedJob(jobId, failedStartDate);

        Job restartedJob = jobService.getJob(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(restartedJob.getCurrentTask()).isEqualTo(FAILED_JOB_CURRENT_TASK);
        assertThat(restartedJob.getError()).isNull();
        assertThat(restartedJob.getMetadata(MetadataConstants.RESTARTED_BY)).isNull();
        assertThat(restartedJob.getMetadata("foo")).isEqualTo("bar");
        assertThat(restartedJob.getStartDate()).isAfter(failedStartDate);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).containsExactly(jobId);
    }

    @Test
    void testRestartFailedJobStartsAJobThatFailedBeforeItGotAStartDate() {
        long jobId = saveJob(Job.Status.FAILED, false, null);

        jobResumeFacade.restartFailedJob(jobId, null);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, mode = EnumSource.Mode.EXCLUDE, names = "FAILED")
    void testRestartFailedJobRejectsEveryOtherStatus(Job.Status status) {
        long jobId = saveJob(status, false, null);

        int version = getJobVersion(jobId);

        assertRestartRejected(jobId, getStoredStartDate(jobId), Reason.NOT_FAILED);

        assertThat(getJobStatus(jobId)).isEqualTo(status);
        assertThat(getJobVersion(jobId)).isEqualTo(version);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testRestartFailedJobRejectsASubflowJob() {
        long jobId = saveFailedJob();

        long parentJobId = saveJob(Job.Status.WAITING, false, null);

        long parentTaskExecutionId = saveTaskExecution(parentJobId, Map.of(), Map.of(), Map.of());

        updateStoredJob(jobId, job -> job.setParentTaskExecutionId(parentTaskExecutionId));

        assertRestartRejected(jobId, getStoredStartDate(jobId), Reason.SUBFLOW);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testRestartFailedJobRejectsAnOutdatedStartDate() {
        long jobId = saveFailedJob();

        Instant failedStartDate = getStoredStartDate(jobId);

        assertRestartRejected(jobId, failedStartDate.minusSeconds(1), Reason.NOT_FAILED);
        assertRestartRejected(jobId, null, Reason.NOT_FAILED);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    /**
     * The barrier holds each request at its first save until both have read the job as failed, so neither can be
     * rejected by its first status check.
     */
    @Test
    void testRestartFailedJobStartsOnlyOnceForTwoSimultaneousRequests() throws Exception {
        long jobId = saveFailedJob();

        Instant failedStartDate = getStoredStartDate(jobId);

        CyclicBarrier bothReadBarrier = new CyclicBarrier(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger updateCount = new AtomicInteger();

        doAnswer(invocation -> {
            if (updateCount.incrementAndGet() <= 2) {
                bothReadBarrier.await(30, TimeUnit.SECONDS);
            }

            return invocation.callRealMethod();
        }).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), jobId)));

        Callable<Optional<Reason>> restartCallable = () -> {
            assertThat(startLatch.await(30, TimeUnit.SECONDS)).isTrue();

            try {
                jobResumeFacade.restartFailedJob(jobId, failedStartDate);

                return Optional.empty();
            } catch (JobRestartRejectedException exception) {
                return Optional.of(exception.getReason());
            }
        };

        List<Optional<Reason>> rejectedReasons = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Optional<Reason>> firstFuture = executorService.submit(restartCallable);
            Future<Optional<Reason>> secondFuture = executorService.submit(restartCallable);

            startLatch.countDown();

            rejectedReasons.add(firstFuture.get(60, TimeUnit.SECONDS));
            rejectedReasons.add(secondFuture.get(60, TimeUnit.SECONDS));
        }

        assertThat(rejectedReasons).containsExactlyInAnyOrder(Optional.empty(), Optional.of(Reason.NOT_FAILED));
        assertThat(updateCount).hasValue(2);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).containsExactly(jobId);
    }

    @Test
    void testRestartFailedJobDoesNotResumeAJobAnotherRequestRestartedAndSuspended() {
        long jobId = saveFailedJob();

        Instant failedStartDate = getStoredStartDate(jobId);

        AtomicInteger updateCount = changeJobBeforeItsFirstUpdate(jobId, job -> job.setStatus(Job.Status.STOPPED));

        assertRestartRejected(jobId, failedStartDate, Reason.NOT_FAILED);

        assertThat(updateCount).hasValue(1);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testRestartFailedJobDoesNotRestartALaterAttemptThatFailedAgain() {
        long jobId = saveFailedJob();

        Instant failedStartDate = getStoredStartDate(jobId);

        AtomicInteger updateCount = runBeforeTheFirstJobUpdate(jobId, () -> restartAndFailAgain(jobId));

        assertRestartRejected(jobId, failedStartDate, Reason.NOT_FAILED);

        assertThat(updateCount).hasValue(1);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
        assertThat(getStoredStartDate(jobId)).isAfter(failedStartDate);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testRestartFailedJobRetriesAfterAnUnrelatedConcurrentWrite() {
        long jobId = saveFailedJob();

        AtomicInteger updateCount = changeJobBeforeItsFirstUpdate(
            jobId, job -> job.setMetadata(Map.of("foo", "bar")));

        jobResumeFacade.restartFailedJob(jobId, getStoredStartDate(jobId));

        assertThat(updateCount).hasValue(2);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
        assertThat(getJobMetadata(jobId).get("foo")).isEqualTo("bar");
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).containsExactly(jobId);
    }

    @Test
    void testRestartFailedJobRetriesWhenTheCommitFails() {
        long jobId = saveFailedJob();

        AtomicInteger updateCount = runBeforeTheFirstJobUpdate(
            jobId, () -> TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void beforeCommit(boolean readOnly) {
                    throw new OptimisticLockingFailureException("The job changed");
                }
            }));

        jobResumeFacade.restartFailedJob(jobId, getStoredStartDate(jobId));

        assertThat(updateCount).hasValue(2);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);

        // Both attempts published the event, but the first one was rolled back.
        assertThat(getResumeJobEvents()).hasSize(2);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).containsExactly(jobId);
    }

    @Test
    void testRestartFailedJobThrowsTheLastFailureWhenTheJobKeepsChanging() {
        long jobId = saveFailedJob();

        OptimisticLockingFailureException optimisticLockingFailureException =
            new OptimisticLockingFailureException("The job changed");

        doThrow(optimisticLockingFailureException).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), jobId)));

        Instant failedStartDate = getStoredStartDate(jobId);

        assertThatThrownBy(() -> jobResumeFacade.restartFailedJob(jobId, failedStartDate))
            .isSameAs(optimisticLockingFailureException);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testRestartFailedJobRefusesToRunInsideATransaction() {
        long jobId = saveFailedJob();

        Instant failedStartDate = getStoredStartDate(jobId);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(
            () -> transactionTemplate.executeWithoutResult(
                transactionStatus -> jobResumeFacade.restartFailedJob(jobId, failedStartDate)))
                    .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
    }

    @Test
    void testRestartFailedJobLeavesTheJobFailedWhenPaymentIsRequired() {
        long jobId = saveFailedJob();

        putJobMetadata(jobId, Map.of(MetadataConstants.RESTARTED_BY, "jane@example.com"));

        int version = getJobVersion(jobId);
        Instant failedStartDate = getStoredStartDate(jobId);

        List<Long> refusedJobIds = new ArrayList<>();

        JobService refusingJobService = new JobServiceImpl(jobRepository, List.of(job -> {
            refusedJobIds.add(job.getId());

            return false;
        }));

        JobFacade refusingJobFacade = new JobFacadeImpl(
            applicationEventPublisher, contextService, refusingJobService, taskExecutionService, taskFileStorage,
            workflowService);

        JobResumeFacade refusingJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(approvalTokens), refusingJobFacade, refusingJobService,
            new TransactionTemplate(platformTransactionManager));

        assertRestartRejected(refusingJobResumeFacade, jobId, failedStartDate, Reason.PAYMENT_REQUIRED);

        assertThat(refusedJobIds).containsExactly(jobId);

        Job failedJob = jobService.getJob(jobId);

        assertThat(failedJob.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(failedJob.getError()
            .getMessage()).isEqualTo(FAILED_JOB_ERROR_MESSAGE);
        assertThat(failedJob.getMetadata(MetadataConstants.RESTARTED_BY)).isEqualTo("jane@example.com");
        assertThat(failedJob.getStartDate()).isEqualTo(failedStartDate);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        // The event was published, so only the rollback kept it from being delivered.
        assertThat(getResumeJobEvents()).hasSize(1);
        assertThat(deliveredResumeJobEventRecorder.getJobIds()).isEmpty();
    }

    @Test
    void testResumeJobReturnsOkForSignedToken() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        Map<String, Object> data = Map.of("foo", "bar");

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken, data);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, data);
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
    }

    @Test
    void testResumeJobReturnsInvalidIdForTamperedSignedToken() {
        String tamperedToken = tamperSignature(
            approvalTokens.toSignedToken(JobResumeId.of(MISSING_JOB_ID)
                .toString(), Duration.ofHours(1)));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(tamperedToken, Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsInvalidIdForUnsignedTokenWhenSigningRequired() {
        JobResumeFacade requiredJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(createApprovalTokens(true)), new TransactionTemplate(platformTransactionManager));

        JobResumeOutcome outcome = requiredJobResumeFacade.resumeJob(
            JobResumeId.of(MISSING_JOB_ID)
                .toString(),
            Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobAcceptsTheStoredUnsignedIdWhenSigningRequired() {
        JobResumeFacade requiredJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(createApprovalTokens(true)), new TransactionTemplate(platformTransactionManager));

        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = requiredJobResumeFacade.resumeExpiredJob(getStoredJobResumeId(jobId));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
    }

    @Test
    void testResumeJobAcceptsRawTokenWhenApprovalTokensAbsent() {
        JobResumeFacade unsignedJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(null), new TransactionTemplate(platformTransactionManager));

        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = unsignedJobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
    }

    @Test
    void testResumeJobOpensItsTransactionUnderTheTenantOfTheResumeId() {
        long jobId = saveJob(Job.Status.COMPLETED, false, null);

        JobResumeId jobResumeId = TenantContext.callWithTenantId(TENANT_ID, () -> JobResumeId.of(jobId));

        List<String> transactionTenantIds = new ArrayList<>();

        JobResumeFacade tenantRecordingJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(approvalTokens), tenantRecordingTransactionOperations(transactionTenantIds));

        tenantRecordingJobResumeFacade.resumeJob(jobResumeId.toString(), Map.of());

        assertThat(transactionTenantIds).containsExactly(TENANT_ID);
    }

    @Test
    void testResumeExpiredJobOpensItsTransactionUnderTheTenantOfTheResumeId() {
        long jobId = saveJob(Job.Status.COMPLETED, false, null);

        JobResumeId jobResumeId = TenantContext.callWithTenantId(TENANT_ID, () -> JobResumeId.of(jobId));

        List<String> transactionTenantIds = new ArrayList<>();

        JobResumeFacade tenantRecordingJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(approvalTokens), tenantRecordingTransactionOperations(transactionTenantIds));

        tenantRecordingJobResumeFacade.resumeExpiredJob(jobResumeId.toString());

        assertThat(transactionTenantIds).containsExactly(TENANT_ID);
    }

    @Test
    void testResumeJobReturnsInvalidIdForUnparseableToken() {
        JobResumeOutcome outcome = jobResumeFacade.resumeJob("not-a-token", Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsGoneWhenJobNotStopped() {
        long jobId = saveJob(Job.Status.COMPLETED, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsNotYetSuspendedWhileJobIsStillRunning() {
        long jobId = saveJob(Job.Status.STARTED, false, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            JobResumeId.of(jobId)
                .toString(),
            Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingReturnsNotYetSuspendedWhileJobIsStillRunning() {
        long jobId = saveJob(Job.Status.STARTED, false, true);

        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            JobResumeId.of(jobId)
                .toString(),
            Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_YET_SUSPENDED);
        assertThat(consumedJobIds).isEmpty();

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsInvalidIdWhenStoredMetadataMissing() {
        long jobId = saveJob(Job.Status.WAITING, false, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            JobResumeId.of(jobId)
                .toString(),
            Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsInvalidIdWhenUuidMismatch() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            JobResumeId.of(jobId)
                .toString(),
            Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsInvalidIdWhenTenantMismatch() {
        long jobId = saveJob(Job.Status.WAITING, false, null);

        String currentTenantId = TenantContext.getCurrentTenantId();
        UUID sharedUuid = UUID.randomUUID();

        String suppliedToken = encodeToken(currentTenantId, jobId, sharedUuid);

        updateJobMetadata(
            jobId,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, encodeToken(currentTenantId + "-other", jobId, sharedUuid),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, MISSING_TASK_EXECUTION_ID));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(suppliedToken, Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsOkWhenTokenMatches() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);
        Map<String, Object> data = Map.of("foo", "bar");

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(jobResumeId, data);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
        assertThat(getConsumedJobResumeId(jobId)).isEqualTo(jobResumeId);

        assertResumedWithTaskExecution(jobId, data);
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(jobResumeId));
    }

    @Test
    void testResumeJobRejectsAJobWaitingOnASubflowItLaunched() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        Map<String, Object> metadata = new HashMap<>(getJobMetadata(jobId));

        metadata.put(MetadataConstants.SUBFLOW_RESUME, true);

        updateJobMetadata(jobId, metadata);

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            jobResumeId, Map.of("status", "completed", "result", "forged"));

        assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_YET_SUSPENDED);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsGoneForAnAlreadyConsumedResumeIdWhileTheJobRuns() {
        long jobId = saveJob(Job.Status.STARTED, false, null);

        String jobResumeId = JobResumeId.of(jobId)
            .toString();

        updateJobMetadata(jobId, Map.of(MetadataConstants.CONSUMED_JOB_RESUME_ID, jobResumeId));

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(jobResumeId, Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsGoneForAnAlreadyConsumedResumeIdAfterTheJobSuspendedAgain() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String consumedJobResumeId = JobResumeId.of(jobId)
            .toString();

        Map<String, Object> metadata = new HashMap<>(getJobMetadata(jobId));

        metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, consumedJobResumeId);

        updateJobMetadata(jobId, metadata);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(consumedJobResumeId, Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsJobFailedWhenTheJobFailed() {
        long jobId = saveJob(Job.Status.FAILED, true, null);

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.JOB_FAILED);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeJobIgnoresTheStreamingResumeFlag() {
        long jobId = saveJob(Job.Status.WAITING, true, false);

        Map<String, Object> data = Map.of("foo", "bar");

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), data);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, data);
    }

    @Test
    void testResumeJobStreamingCallsJobIdConsumerBeforeResumingTheJob() {
        long jobId = saveJob(Job.Status.WAITING, true, true);

        String jobResumeId = getStoredJobResumeId(jobId);
        List<String> consumedJobResumeIdsSeenByConsumer = new ArrayList<>();
        List<Long> resumeJobEventCountsSeenByConsumer = new ArrayList<>();
        List<Long> consumedJobIds = new ArrayList<>();
        Map<String, Object> data = Map.of("foo", "bar");

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            jobResumeId, data, consumedJobId -> {
                consumedJobIds.add(consumedJobId);
                consumedJobResumeIdsSeenByConsumer.add(getConsumedJobResumeId(consumedJobId));
                resumeJobEventCountsSeenByConsumer.add(applicationEvents.stream(ResumeJobEvent.class)
                    .count());
            });

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
        assertThat(consumedJobIds).containsExactly(jobId);
        assertThat(consumedJobResumeIdsSeenByConsumer).containsExactly(jobResumeId);
        assertThat(resumeJobEventCountsSeenByConsumer).containsExactly(0L);

        assertResumedWithTaskExecution(jobId, data);
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(jobResumeId));
    }

    @Test
    void testResumeJobStreamingDoesNotCallJobIdConsumerForAnInvalidId() {
        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming("not-a-token", Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(consumedJobIds).isEmpty();

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingDoesNotCallJobIdConsumerForATokenMismatch() {
        long jobId = saveJob(Job.Status.WAITING, true, true);

        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            JobResumeId.of(jobId)
                .toString(),
            Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(consumedJobIds).isEmpty();

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingDoesNotCallJobIdConsumerWhenJobIsGone() {
        long jobId = saveJob(Job.Status.COMPLETED, true, true);

        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            getStoredJobResumeId(jobId), Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(consumedJobIds).isEmpty();

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingReturnsStreamingNotAllowedWithoutStreamingResumeMetadata() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            getStoredJobResumeId(jobId), Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.STREAMING_NOT_ALLOWED);
        assertThat(consumedJobIds).isEmpty();
        assertThat(getConsumedJobResumeId(jobId)).isNull();

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingReturnsStreamingNotAllowedWhenStreamingResumeIsFalse() {
        long jobId = saveJob(Job.Status.WAITING, true, false);

        List<Long> consumedJobIds = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            getStoredJobResumeId(jobId), Map.of(), consumedJobIds::add);

        assertThat(outcome).isEqualTo(JobResumeOutcome.STREAMING_NOT_ALLOWED);
        assertThat(consumedJobIds).isEmpty();
        assertThat(getConsumedJobResumeId(jobId)).isNull();

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobAcceptsTheSignedTokenOfTheResumeUrl() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        String signedToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeExpiredJob(signedToken)).isEqualTo(JobResumeOutcome.OK);
        assertThat(getConsumedJobResumeId(jobId)).isEqualTo(jobResumeId);

        assertResumedWithTaskExecution(jobId, null);
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(jobResumeId));
    }

    @Test
    void testResumeExpiredJobResumesAJobStillWaitingOnTheSuspendAndConsumesTheResumeId() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(jobResumeId);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
        assertThat(getConsumedJobResumeId(jobId)).isEqualTo(jobResumeId);

        assertResumedWithTaskExecution(jobId, null);
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(jobResumeId));
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
    }

    @Test
    void testResumeExpiredJobRestartsTheJobWhenNoSuspendedTaskExecutionIsStored() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        updateJobMetadata(jobId, Map.of(MetadataConstants.JOB_RESUME_ID, jobResumeId));

        assertThat(jobResumeFacade.resumeExpiredJob(jobResumeId)).isEqualTo(JobResumeOutcome.OK);

        List<ResumeJobEvent> resumeJobEvents = getResumeJobEvents();

        assertThat(resumeJobEvents).hasSize(1);
        assertThat(resumeJobEvents.getFirst()
            .isStarted()).isTrue();
        assertThat(resumeJobEvents.getFirst()
            .getJobId()).isEqualTo(jobId);
        assertThat(resumeJobEvents.getFirst()
            .getTaskExecutionId()).isNull();
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
    }

    @Test
    void testResumeExpiredJobReturnsNotYetSuspendedWhileTheJobIsStillRunning() {
        long jobId = saveJob(Job.Status.STARTED, false, null);

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(
            JobResumeId.of(jobId)
                .toString());

        assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_YET_SUSPENDED);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobDoesNotRestartAFailedJob() {
        long jobId = saveJob(Job.Status.FAILED, true, null);

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(getStoredJobResumeId(jobId));

        assertThat(outcome).isEqualTo(JobResumeOutcome.JOB_FAILED);
        assertThat(getJobVersion(jobId)).isEqualTo(version);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobReturnsInvalidIdForAStoppedJobWithoutAStoredResumeId() {
        long jobId = saveJob(Job.Status.WAITING, false, null);

        int version = getJobVersion(jobId);

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(
            JobResumeId.of(jobId)
                .toString());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobDoesNotResumeAJobSuspendedAgainOnANewResumeId() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(
            JobResumeId.of(jobId)
                .toString());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobDoesNotResumeAnAlreadyAnsweredSuspend() {
        long jobId = saveJob(Job.Status.STARTED, false, null);

        String jobResumeId = JobResumeId.of(jobId)
            .toString();

        updateJobMetadata(jobId, Map.of(MetadataConstants.CONSUMED_JOB_RESUME_ID, jobResumeId));

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(jobResumeId);

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsGoneForAnAnswerAfterTheSuspendExpired() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        jobResumeFacade.resumeExpiredJob(jobResumeId);

        Job job = jobService.getJob(jobId);

        job.setStatus(Job.Status.STARTED);

        jobService.update(job);

        applicationEvents.clear();

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(jobResumeId, Map.of("answer", "late"));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testResumeExpiredJobReturnsInvalidIdForAnUnparseableId() {
        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob("not-a-token");

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobRejectsAnUnsignedIdForAnApprovalWhenSigningIsNotRequired() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(getConsumedJobResumeId(jobId)).isNull();

        assertNothingResumed();
    }

    @Test
    void testResumeJobResolvesAnApprovalWithASignedToken() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken, Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
    }

    @Test
    void testResumeJobKeepsTheMarksOfAnAppRun() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        putJobMetadata(jobId, Map.of("startedFromApp", true, "startedBy", "ada"));

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken, Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        Map<String, Object> metadata = new HashMap<>(getJobMetadata(jobId));

        assertThat(metadata)
            .containsEntry("startedFromApp", true)
            .containsEntry("startedBy", "ada");
    }

    @Test
    void testResumeJobRejectsAnApprovalWithoutAnApprovedDecision() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("comment", "looks fine")))
            .isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", "true")))
            .isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(jobResumeFacade.resumeJob(signedToken, null))
            .isEqualTo(JobResumeOutcome.INVALID_ID);
        assertThat(getConsumedJobResumeId(jobId)).isNull();

        assertNothingResumed();
    }

    @Test
    void testResumeJobRejectsAnApprovalWhenApprovalTokensAbsent() {
        JobResumeFacade unsignedJobResumeFacade = createJobResumeFacade(
            approvalTokensProvider(null), new TransactionTemplate(platformTransactionManager));

        long jobId = saveApprovalJob(Map.of(), Map.of());

        JobResumeOutcome outcome = unsignedJobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of());

        assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

        assertNothingResumed();
    }

    @Test
    void testResumeJobStreamingResumesAnApprovalOfAStreamedChatRun() {
        long jobId = saveJob(Job.Status.WAITING, true, false);

        putJobMetadata(
            jobId, Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.STREAMED_EXECUTION, true));

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        List<Long> consumedJobIds = new ArrayList<>();
        List<Long> resumeJobEventCountsSeenByConsumer = new ArrayList<>();

        JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
            signedToken, Map.of("approved", true), consumedJobId -> {
                consumedJobIds.add(consumedJobId);
                resumeJobEventCountsSeenByConsumer.add(applicationEvents.stream(ResumeJobEvent.class)
                    .count());
            });

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
        assertThat(consumedJobIds).containsExactly(jobId);
        assertThat(resumeJobEventCountsSeenByConsumer).containsExactly(0L);

        assertResumedWithTaskExecution(jobId, Map.of("approved", true));
    }

    @Test
    void testResumeExpiredJobFailsAnExpiredApprovalInsteadOfResumingIt() {
        long jobId = saveApprovalJob(
            Map.of(), Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", "2026-10-17T08:31:52Z")));

        String jobResumeId = getStoredJobResumeId(jobId);

        taskStateFacade.save(JobResumeId.parse(jobResumeId), new Suspend(Map.of(), null));

        JobResumeOutcome outcome = meteredJobResumeFacade.resumeExpiredJob(jobResumeId);

        assertThat(outcome).isEqualTo(JobResumeOutcome.JOB_FAILED);

        Job job = jobService.getJob(jobId);

        ExecutionError executionError = Validate.notNull(job.getError(), "error");

        assertThat(job.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(job.getEndDate()).isNotNull();
        assertThat(executionError.getMessage()).isEqualTo(
            "The pending approval expired at 2026-10-17T08:31:52Z without being resolved");
        assertThat(job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(job.getMetadata(MetadataConstants.EXPIRED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(getStoredTaskExecutionStatus(jobId)).isEqualTo(TaskExecution.Status.FAILED);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(jobResumeId))).isEmpty();
        assertThat(getJobApprovalClosedEvents()).containsExactly(JobApprovalClosedEvent.of(jobService.getJob(jobId)));
        assertThat(getJobStatusApplicationEventStatuses()).containsExactly(Job.Status.FAILED);

        assertNothingResumed();

        verify(jobService, never()).tryClaimResume(any());

        assertThat(meterRegistry.counter("bytechef_approval_expired", "source", "timer")
            .count()).isEqualTo(1.0);
    }

    @Test
    void testIsHumanResponseResumeIdTellsAnApprovalFromAWait() {
        long approvalJobId = saveApprovalJob(Map.of(), Map.of());
        long waitJobId = saveJob(Job.Status.WAITING, true, null);

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(approvalJobId), Duration.ofHours(1));

        assertThat(jobResumeFacade.isHumanResponseResumeId(signedToken)).isTrue();
        assertThat(jobResumeFacade.isHumanResponseResumeId(getStoredJobResumeId(waitJobId))).isFalse();
        assertThat(jobResumeFacade.isHumanResponseResumeId(
            JobResumeId.of(MISSING_JOB_ID)
                .toString())).isFalse();
        assertThat(jobResumeFacade.isHumanResponseResumeId("not-a-token")).isFalse();
    }

    @Test
    void testCancelApprovalCancelsAJobWaitingOnAnApprovalAndMakesItsLinksGone() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String jobResumeId = getStoredJobResumeId(jobId);

        taskStateFacade.save(JobResumeId.parse(jobResumeId), new Suspend(Map.of(), null));

        assertThat(jobResumeFacade.cancelApproval(jobId)).isTrue();

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(job.getEndDate()).isNotNull();
        assertThat(job.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(jobResumeId))).isEmpty();
        assertThat(getJobApprovalClosedEvents()).containsExactly(JobApprovalClosedEvent.of(jobService.getJob(jobId)));
        assertThat(getJobStatusApplicationEventStatuses()).containsExactly(Job.Status.STOPPED);

        String signedToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testCancelApprovalLeavesAJobThatDoesNotWaitOnAnApproval() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        int version = getJobVersion(jobId);

        assertThat(jobResumeFacade.cancelApproval(jobId)).isFalse();
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);
        assertThat(getJobVersion(jobId)).isEqualTo(version);
        assertThat(getJobApprovalClosedEvents()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitCancelsAJobWaitingOnASubflowAndStopsTheRunningSubflow() {
        long subflowJobId = saveJob(Job.Status.STARTED, false, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        String jobResumeId = getStoredJobResumeId(jobId);

        taskStateFacade.save(JobResumeId.parse(jobResumeId), new Suspend(Map.of(), null));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(job.getEndDate()).isNotNull();
        assertThat(job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(job.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(jobResumeId))).isEmpty();
        assertThat(getJobStatusApplicationEventStatuses()).containsExactly(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactly(subflowJobId);

        assertNothingResumed();
    }

    @Test
    void testCancelSubflowWaitCascadesToASubflowThatWaitsOnItsOwnSubflow() {
        long grandchildJobId = saveJob(Job.Status.STARTED, false, null);
        long subflowJobId = saveSubflowWaitJob(grandchildJobId);
        long jobId = saveSubflowWaitJob(subflowJobId);

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatus(subflowJobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactly(grandchildJobId);

        assertNothingResumed();
    }

    @Test
    void testCancelSubflowWaitCancelsASubflowThatWaitsOnAnApproval() {
        long subflowJobId = saveApprovalJob(Map.of(), Map.of());
        long jobId = saveSubflowWaitJob(subflowJobId);

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(subflowJobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobApprovalClosedEvents())
            .containsExactly(JobApprovalClosedEvent.of(jobService.getJob(subflowJobId)));
        assertThat(getStopJobEventJobIds()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitCancelsASubflowOnAPlainSuspend() {
        long subflowJobId = saveJob(Job.Status.WAITING, true, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        String subflowJobResumeId = getStoredJobResumeId(subflowJobId);

        taskStateFacade.save(JobResumeId.parse(subflowJobResumeId), new Suspend(Map.of(), null));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        Job subflowJob = jobService.getJob(subflowJobId);

        assertThat(subflowJob.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(subflowJob.getEndDate()).isNotNull();
        assertThat(subflowJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID)).isEqualTo(subflowJobResumeId);
        assertThat(subflowJob.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)).isEqualTo(subflowJobResumeId);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(subflowJobResumeId))).isEmpty();
        assertThat(getStopJobEventJobIds()).isEmpty();
        assertThat(getJobApprovalClosedEvents()).isEmpty();
        assertThat(jobResumeFacade.resumeExpiredJob(subflowJobResumeId)).isEqualTo(JobResumeOutcome.GONE);
        assertThat(jobResumeFacade.resumeJob(subflowJobResumeId, Map.of())).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    /**
     * The sub-workflow's own resume (its timer or a webhook) spends its resume id and claims it between the cancel's
     * read and its save: the cancel's versioned save loses, so the now running sub-workflow must be sent a stop
     * instead.
     */
    @Test
    void testCancelSubflowWaitStopsASubflowResumedWhileItsSuspendIsCancelled() throws InterruptedException {
        long subflowJobId = saveJob(Job.Status.WAITING, true, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        String subflowJobResumeId = getStoredJobResumeId(subflowJobId);

        AtomicBoolean resumed = new AtomicBoolean();
        AtomicReference<JobResumeOutcome> resumeOutcomeReference = new AtomicReference<>();

        doAnswer(invocation -> {
            if (resumed.compareAndSet(false, true)) {
                Thread resumeThread = Thread.ofPlatform()
                    .start(() -> resumeOutcomeReference.set(jobResumeFacade.resumeJob(subflowJobResumeId, Map.of())));

                resumeThread.join();
            }

            return invocation.callRealMethod();
        }).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), subflowJobId) &&
                job.getStatus() == Job.Status.STOPPED));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(resumeOutcomeReference.get()).isEqualTo(JobResumeOutcome.OK);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatus(subflowJobId)).isEqualTo(Job.Status.STARTED);
        assertThat(getStopJobEventJobIds()).containsExactly(subflowJobId);
    }

    @Test
    void testCancelSubflowWaitLogsTheAttemptsAndTheLastFailureWhenItGivesUp() {
        long subflowJobId = saveJob(Job.Status.WAITING, true, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        OptimisticLockingFailureException optimisticLockingFailureException =
            new OptimisticLockingFailureException("The sub-workflow job changed");

        doThrow(optimisticLockingFailureException).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), subflowJobId) &&
                job.getStatus() == Job.Status.STOPPED));

        ListAppender<ILoggingEvent> listAppender = attachJobResumeFacadeLogAppender();

        try {
            assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();
        } finally {
            detachJobResumeFacadeLogAppender(listAppender);
        }

        ILoggingEvent gaveUpLoggingEvent = findLoggingEvent(listAppender, "gave up");

        assertThat(gaveUpLoggingEvent.getLevel()).isEqualTo(Level.WARN);
        assertThat(gaveUpLoggingEvent.getFormattedMessage())
            .contains("after " + VersionedWriteRetries.MAX_ATTEMPTS + " attempts");

        IThrowableProxy throwableProxy = gaveUpLoggingEvent.getThrowableProxy();

        assertThat(throwableProxy.getClassName()).isEqualTo(OptimisticLockingFailureException.class.getName());
        assertThat(throwableProxy.getMessage()).isEqualTo("The sub-workflow job changed");
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatus(subflowJobId)).isEqualTo(Job.Status.WAITING);
    }

    @Test
    void testCancelSubflowWaitStopsRetryingWithoutAGaveUpWarningWhenInterrupted() {
        long subflowJobId = saveJob(Job.Status.WAITING, true, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        doAnswer(invocation -> {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            throw new OptimisticLockingFailureException("The sub-workflow job changed");
        }).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), subflowJobId) &&
                job.getStatus() == Job.Status.STOPPED));

        ListAppender<ILoggingEvent> listAppender = attachJobResumeFacadeLogAppender();

        boolean cancelled;
        boolean interrupted;

        try {
            cancelled = jobResumeFacade.cancelSubflowWait(jobId);
        } finally {
            interrupted = Thread.interrupted();

            detachJobResumeFacadeLogAppender(listAppender);
        }

        assertThat(cancelled).isTrue();
        assertThat(interrupted).isTrue();
        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(message -> message.contains("gave up"))
            .anyMatch(message -> message.contains("Interrupted"));
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
    }

    @Test
    void testCancelSuspendedJobCancelsAJobOnAPlainSuspend() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        String jobResumeId = getStoredJobResumeId(jobId);

        taskStateFacade.save(JobResumeId.parse(jobResumeId), new Suspend(Map.of(), null));

        assertThat(jobResumeFacade.cancelSuspendedJob(jobId)).isTrue();

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(job.getEndDate()).isNotNull();
        assertThat(job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(job.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(jobResumeId))).isEmpty();
        assertThat(getJobApprovalClosedEvents()).isEmpty();
        assertThat(getJobStatusApplicationEventStatuses()).containsExactly(Job.Status.STOPPED);
        assertThat(jobResumeFacade.resumeJob(jobResumeId, Map.of())).isEqualTo(JobResumeOutcome.GONE);

        assertNothingResumed();
    }

    @Test
    void testCancelSuspendedJobLeavesAJobThatIsNotSuspended() {
        long runningJobId = saveJob(Job.Status.STARTED, true, null);
        long stoppedJobId = saveJob(Job.Status.STOPPED, false, null);

        assertThat(jobResumeFacade.cancelSuspendedJob(runningJobId)).isFalse();
        assertThat(jobResumeFacade.cancelSuspendedJob(stoppedJobId)).isFalse();
        assertThat(getJobStatus(runningJobId)).isEqualTo(Job.Status.STARTED);
        assertThat(getJobStatus(stoppedJobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatusApplicationEventStatuses()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitLeavesASubflowThatAlreadyEnded() {
        long subflowJobId = saveJob(Job.Status.COMPLETED, false, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(subflowJobId)).isEqualTo(Job.Status.COMPLETED);
        assertThat(getStopJobEventJobIds()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitIgnoresASubflowRecordedForAnEarlierSuspend() {
        long subflowJobId = saveJob(Job.Status.STARTED, false, null);
        long jobId = saveSubflowWaitJob(null);

        putJobMetadata(
            jobId,
            Map.of(MetadataConstants.SUBFLOW_JOB, Map.of("jobResumeId", "earlier-suspend", "jobId", subflowJobId)));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitLeavesAJobThatDoesNotWaitOnASubflow() {
        long approvalJobId = saveApprovalJob(Map.of(), Map.of());
        long runningJobId = saveJob(Job.Status.STARTED, true, null);

        int approvalJobVersion = getJobVersion(approvalJobId);

        assertThat(jobResumeFacade.cancelSubflowWait(approvalJobId)).isFalse();
        assertThat(jobResumeFacade.cancelSubflowWait(runningJobId)).isFalse();
        assertThat(getJobStatus(approvalJobId)).isEqualTo(Job.Status.WAITING);
        assertThat(getJobVersion(approvalJobId)).isEqualTo(approvalJobVersion);
        assertThat(getJobStatus(runningJobId)).isEqualTo(Job.Status.STARTED);
        assertThat(getJobStatusApplicationEventStatuses()).isEmpty();
    }

    @Test
    void testCancelSubflowWaitStopsEveryRunningChildOfABatch() {
        long doneChildJobId = saveJob(Job.Status.COMPLETED, false, null);
        long firstChildJobId = saveJob(Job.Status.STARTED, false, null);
        long secondChildJobId = saveJob(Job.Status.STARTED, false, null);

        long jobId = saveSubflowBatchWaitJob(doneChildJobId, List.of(firstChildJobId, secondChildJobId));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactlyInAnyOrder(firstChildJobId, secondChildJobId);
        assertThat(getJobStatus(doneChildJobId)).isEqualTo(Job.Status.COMPLETED);

        assertNothingResumed();
    }

    @Test
    void testCancelSubflowWaitCascadesThroughAChildAgentWithItsOwnBatch() {
        long firstGrandchildJobId = saveJob(Job.Status.STARTED, false, null);
        long secondGrandchildJobId = saveJob(Job.Status.STARTED, false, null);

        long childAgentJobId = saveSubflowBatchWaitJob(
            null, List.of(firstGrandchildJobId, secondGrandchildJobId));
        long siblingJobId = saveJob(Job.Status.STARTED, false, null);

        long jobId = saveSubflowBatchWaitJob(null, List.of(childAgentJobId, siblingJobId));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatus(childAgentJobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactlyInAnyOrder(
            firstGrandchildJobId, secondGrandchildJobId, siblingJobId);

        assertNothingResumed();
    }

    @Test
    void testCancelSubflowWaitWithACorruptBatchEntryFallsBackToTheSingleChild() {
        long subflowJobId = saveJob(Job.Status.STARTED, false, null);
        long jobId = saveSubflowWaitJob(subflowJobId);

        putJobMetadata(
            jobId,
            Map.of(
                MetadataConstants.SUBFLOW_BATCH, Map.of(
                    "jobResumeId", getStoredJobResumeId(jobId),
                    "entries", Map.of("request-0", Map.of("state", "BOGUS", "childJobId", 999L)))));

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactly(subflowJobId);

        assertNothingResumed();
    }

    @Test
    void testOneChildFailingToStopDoesNotKeepTheOthersRunning() {
        long failingChildJobId = saveJob(Job.Status.STARTED, false, null);
        long runningChildJobId = saveJob(Job.Status.STARTED, false, null);

        long jobId = saveSubflowBatchWaitJob(null, List.of(failingChildJobId, runningChildJobId));

        doThrow(new IllegalStateException("Cannot read the child job"))
            .when(jobService)
            .getJob(failingChildJobId);

        assertThat(jobResumeFacade.cancelSubflowWait(jobId)).isTrue();

        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
        assertThat(getStopJobEventJobIds()).containsExactly(runningChildJobId);
    }

    @Test
    void testResumeExpiredJobReturnsGoneWhenTheResumeClaimIsLost() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        doReturn(false).when(jobService)
            .tryClaimResume(any());

        JobResumeOutcome outcome = jobResumeFacade.resumeExpiredJob(getStoredJobResumeId(jobId));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);
        assertThat(getJobApprovalClosedEvents()).isEmpty();
        assertThat(getJobStatusApplicationEventStatuses()).isEmpty();

        assertNothingResumed();
    }

    @Test
    void testResumeJobReturnsGoneWhenTheClaimIsLostToAConcurrentResolutionOrExpiry() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        doReturn(false).when(jobService)
            .tryClaimResume(any());

        JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(
            getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

        assertNothingResumed();

        assertThat(meterRegistry.find("bytechef_approval_resolution")
            .counter()).isNull();
    }

    @Test
    void testResumeJobCountsApprovalResolution() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        Map<String, Object> data = Map.of("approved", false, "comment", "not now");

        JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(getStoredJobResumeId(jobId), data);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, data);

        assertThat(meterRegistry.counter("bytechef_approval_resolution", "approved", "false")
            .count()).isEqualTo(1.0);
    }

    @Test
    void testResumeJobWithNullDataDoesNotThrow() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), null);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of());
    }

    @Test
    void testResumeJobStampsVerifiedApprovedBy() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            getStoredJobResumeId(jobId), Map.of("approved", true), JANE);

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of("approved", true, "approvedBy", "@jane"));
    }

    @Test
    void testResumeJobStripsSpoofedApprovedByWhenNoVerifiedIdentity() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String signedToken = approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            signedToken, Map.of("approved", true, "approvedBy", "@attacker"));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of("approved", true));
    }

    @Test
    void testResumeJobKeepsTheApprovedByFieldOfAPlainWaitCallback() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(
            getStoredJobResumeId(jobId), Map.of("approvedBy", "Jane", "order", 42));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of("approvedBy", "Jane", "order", 42));
    }

    @Test
    void testResumeJobReturnsGoneWhenSuspendExpired() {
        Instant expiresAt = Instant.now()
            .minusSeconds(60);

        long jobId = saveJob(
            Job.Status.WAITING, true, null, Map.of(),
            Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())));

        JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(
            getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

        assertNothingResumed();

        assertThat(meterRegistry.counter("bytechef_approval_expired", "source", "resume")
            .count()).isEqualTo(1.0);
    }

    @Test
    void testResumeJobFailsTheRunAtOnceWhenItsApprovalExpired() {
        long jobId = saveApprovalJob(
            Map.of(), Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", "2026-10-17T11:00:00Z")));

        String jobResumeId = getStoredJobResumeId(jobId);

        taskStateFacade.save(JobResumeId.parse(jobResumeId), new Suspend(Map.of(), null));

        String signedToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken, Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

        Job job = jobService.getJob(jobId);

        ExecutionError executionError = Validate.notNull(job.getError(), "error");

        assertThat(job.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(executionError.getMessage()).isEqualTo(
            "The pending approval expired at 2026-10-17T11:00:00Z without being resolved");
        assertThat(job.getMetadata(MetadataConstants.EXPIRED_JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(getStoredTaskExecutionStatus(jobId)).isEqualTo(TaskExecution.Status.FAILED);
        assertThat(taskStateFacade.fetchUnlockedValue(JobResumeId.parse(jobResumeId))).isEmpty();
        assertThat(getJobApprovalClosedEvents()).containsExactly(JobApprovalClosedEvent.of(jobService.getJob(jobId)));
        assertThat(getJobStatusApplicationEventStatuses()).containsExactly(Job.Status.FAILED);

        assertNothingResumed();

        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.GONE);
    }

    @Test
    void testResumeJobReturnsGoneForAnApprovalTheSweepExpired() {
        long jobId = saveApprovalJob(Map.of(), Map.of());

        String jobResumeId = getStoredJobResumeId(jobId);

        putJobMetadata(jobId, Map.of(MetadataConstants.EXPIRED_JOB_RESUME_ID, jobResumeId));

        Job job = jobService.getJob(jobId);

        job.setStatus(Job.Status.FAILED);

        jobService.update(job);

        int version = getJobVersion(jobId);

        String signedToken = approvalTokens.toSignedToken(jobResumeId, Duration.ofHours(1));

        assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobVersion(jobId)).isEqualTo(version);

        assertNothingResumed();
    }

    @Test
    void testResumeJobProceedsWhenSuspendNotExpired() {
        Instant expiresAt = Instant.now()
            .plusSeconds(3600);

        long jobId = saveJob(
            Job.Status.WAITING, true, null, Map.of(),
            Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

        assertResumedWithTaskExecution(jobId, Map.of("approved", true));
    }

    @Test
    void testResumeJobFailsClosedWhenTheSuspendedTaskExecutionIsMissing() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        putJobMetadata(jobId, Map.of(MetadataConstants.TASK_EXECUTION_RESUME_ID, MISSING_TASK_EXECUTION_ID));

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);
        assertThat(getConsumedJobResumeId(jobId)).isNull();

        assertNothingResumed();

        verify(jobService, never()).tryClaimResume(any());
    }

    @Test
    void testResumeJobFailsClosedWhenTheSuspendExpiryIsUnreadable() {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        long taskExecutionId = Validate.notNull(getStoredTaskExecutionId(jobId), "taskExecutionId");

        TaskExecution unreadableTaskExecution = mock(TaskExecution.class);

        when(unreadableTaskExecution.getMetadata()).thenThrow(new IllegalStateException("corrupt metadata"));

        doReturn(Optional.of(unreadableTaskExecution)).when(taskExecutionService)
            .fetchTaskExecution(taskExecutionId);

        JobResumeOutcome outcome = jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of("approved", true));

        assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

        assertNothingResumed();
    }

    @Nested
    class ResumeApproval {

        @Test
        void testResumeApprovalRejectsAnUnsignedToken() {
            String unsignedToken = ApprovalId.of(TENANT_ID, MISSING_JOB_ID, true)
                .toString();

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(unsignedToken);

            assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

            verify(jobService, never()).getJob(anyLong());

            assertNothingResumed();
        }

        @Test
        void testResumeApprovalRejectsATamperedToken() {
            String tamperedToken = tamperSignature(signedApprovalToken(MISSING_JOB_ID, true));

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(tamperedToken);

            assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

            verify(jobService, never()).getJob(anyLong());

            assertNothingResumed();
        }

        @Test
        void testResumeApprovalRejectsAnUnsignedTokenWhenApprovalTokensAbsent() {
            JobResumeFacade unsignedJobResumeFacade = createJobResumeFacade(
                approvalTokensProvider(null), new TransactionTemplate(platformTransactionManager));

            String unsignedToken = ApprovalId.of(TENANT_ID, MISSING_JOB_ID, true)
                .toString();

            JobResumeOutcome outcome = unsignedJobResumeFacade.resumeApproval(unsignedToken);

            assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

            verify(jobService, never()).getJob(anyLong());
        }

        @Test
        void testResumeApprovalResolvesASuspendedApprovalForASignedToken() {
            long jobId = saveApprovalJob(Map.of(), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(getStoredJobResumeId(jobId)));
        }

        private String signedApprovalToken(long jobId, boolean approved) {
            ApprovalId approvalId = ApprovalId.of(jobId, approved);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }
    }

    @Nested
    class ReviewerRequired {

        @Test
        void testResumeJobKeepsAnApprovalWithoutAReviewerOpen() {
            long jobId = saveReviewerRequiredJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true, "approvedBy", "@attacker")))
                .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true),
                Responder.slack("U3", " ", Set.of(10L))))
                    .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);

            assertStillOpen(jobId);

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken, Map.of("approved", true), JANE);

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true, "approvedBy", "@jane"));
        }

        @Test
        void testResumeJobStreamingKeepsAnApprovalWithoutAReviewerOpen() {
            long jobId = saveReviewerRequiredJob();

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMING_RESUME, true));

            List<Long> streamedJobIds = new ArrayList<>();

            JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
                signedToken(jobId), Map.of("approved", true), streamedJobIds::add);

            assertThat(outcome).isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
            assertThat(streamedJobIds).isEmpty();

            assertStillOpen(jobId);
        }

        @Test
        void testResumeJobStreamingByAPersonKeepsAnApprovalOfARuleOpen() {
            Responder admin = Responder.byteChef("admin@localhost.com", "admin");
            long listedJobId = saveSuspendedApprovalJob(
                Map.of(
                    MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true, MetadataConstants.RESPONDENT_CONNECTION_IDS,
                    List.of(10L), MetadataConstants.RESPONDENTS,
                    List.of(Map.of("place", "BYTECHEF", "id", "admin@localhost.com"))));

            for (long jobId : List.of(saveReviewerRequiredJob(), listedJobId)) {
                putJobMetadata(jobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

                List<Long> streamedJobIds = new ArrayList<>();

                assertThat(
                    jobResumeFacade.resumeJobStreaming(
                        signedToken(jobId), Map.of("approved", true, "approvedBy", "admin"), admin,
                        streamedJobIds::add))
                            .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
                assertThat(streamedJobIds).isEmpty();

                assertStillOpen(jobId);

                assertThat(
                    jobResumeFacade.resumeJobStreaming(
                        signedToken(jobId), Map.of("approved", false), admin, streamedJobIds::add))
                            .isEqualTo(JobResumeOutcome.OK);
                assertThat(streamedJobIds).containsExactly(jobId);

                assertResumedWithTaskExecution(jobId, Map.of("approved", false, "approvedBy", "admin"));

                applicationEvents.clear();
            }
        }

        @Test
        void testResumeApprovalKeepsAnApprovalLinkWithoutAReviewerOpen() {
            long jobId = saveReviewerRequiredJob();

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);

            assertStillOpen(jobId);
        }

        @Test
        void testResumeJobDiscardsWithoutAReviewer() {
            long jobId = saveReviewerRequiredJob();

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", false));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", false));
        }

        @Test
        void testResumeApprovalDiscardsThroughALinkWithoutAReviewer() {
            long jobId = saveReviewerRequiredJob();

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(signedApprovalToken(jobId, false));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", false));
        }

        @Test
        void testResumeJobApprovesAnOrdinaryApprovalWithoutAReviewer() {
            long jobId = saveSuspendedApprovalJob(Map.of("formTitle", "Approve"));

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        @Test
        void testResumeApprovalApprovesAnOrdinaryApprovalThroughALink() {
            long jobId = saveSuspendedApprovalJob(Map.of("formTitle", "Approve"));

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        @Test
        void testResumeApprovalKeepsTheDiscardLinkOfARefusedApproveLinkUsable() {
            long jobId = saveReviewerRequiredJob();

            String pairUuid = UUID.randomUUID()
                .toString();
            Long taskExecutionId = getStoredTaskExecutionId(jobId);

            String approveToken = signedPairToken(jobId, pairUuid, true, taskExecutionId);

            assertThat(jobResumeFacade.resumeApproval(approveToken)).isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
            assertThat(getJobMetadata(jobId)).doesNotContainKey(MetadataConstants.CONSUMED_APPROVAL_IDS);

            assertStillOpen(jobId);

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(
                signedPairToken(jobId, pairUuid, false, taskExecutionId));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", false));
        }

        @Test
        void testResumeJobFailsAnExpiredApprovalInsteadOfKeepingItOpen() {
            long jobId = saveSuspendedApprovalJob(
                Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true), Instant.now()
                    .minusSeconds(60));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.GONE);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
            assertThat(getJobApprovalClosedEvents())
                .containsExactly(JobApprovalClosedEvent.of(jobService.getJob(jobId)));

            assertNothingResumed();
        }

        @Test
        void testResumeApprovalFailsAnExpiredApprovalInsteadOfKeepingItOpen() {
            long jobId = saveSuspendedApprovalJob(
                Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true), Instant.now()
                    .minusSeconds(60));

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                .isEqualTo(JobResumeOutcome.GONE);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);

            assertNothingResumed();
        }

        private void assertStillOpen(long jobId) {
            assertThat(getConsumedJobResumeId(jobId)).isNull();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

            assertNothingResumed();
        }

        private long saveReviewerRequiredJob() {
            return saveSuspendedApprovalJob(Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true));
        }

        private long saveSuspendedApprovalJob(Map<String, ?> continueParameters) {
            return saveSuspendedApprovalJob(continueParameters, Instant.now()
                .plus(Duration.ofHours(1)));
        }

        private long saveSuspendedApprovalJob(Map<String, ?> continueParameters, Instant expiresAt) {
            return saveApprovalJob(
                Map.of(), Map.of(MetadataConstants.SUSPEND, new Suspend(continueParameters, expiresAt)));
        }

        private String signedPairToken(long jobId, String pairUuid, boolean approved, Long taskExecutionId) {
            ApprovalId approvalId = ApprovalId.of(TENANT_ID, jobId, pairUuid, approved, taskExecutionId);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }

        private String signedApprovalToken(long jobId, boolean approved) {
            ApprovalId approvalId = ApprovalId.of(jobId, approved);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }

        private String signedToken(long jobId) {
            return approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        }
    }

    @Nested
    class ApprovalInputs {

        private static final List<Map<String, Object>> FILE_INPUTS = List.of(
            Map.of("fieldName", "invoice", "fieldLabel", "Invoice", "fieldType", 4, "required", true));

        private static final List<Map<String, Object>> INPUTS = List.of(
            Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true),
            Map.of("fieldName", "amount", "fieldLabel", "Amount", "fieldType", 9, "required", true),
            Map.of("fieldName", "note", "fieldType", 5),
            Map.of(
                "fieldName", "priority", "fieldType", 7,
                "fieldOptions",
                List.of(Map.of("label", "Low", "value", "low"), Map.of("label", "High", "value", "high"))));

        @Test
        void testResumeJobRejectsAnApprovalMissingRequiredInputsAndLeavesTheRunSuspended() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            String signedToken = signedToken(jobId);

            int version = getJobVersion(jobId);

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
                .isInstanceOf(ApprovalInputException.class)
                .hasMessage("The approval form is incomplete: 'Reason' is required; 'Amount' is required.");

            assertThat(getConsumedJobResumeId(jobId)).isNull();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);
            assertThat(getJobVersion(jobId)).isEqualTo(version);

            assertNothingResumed();

            verify(jobService, never()).tryClaimResume(any());
        }

        @Test
        void testResumeJobRejectsAnApprovalWithBlankOrMistypedInputs() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            String signedToken = signedToken(jobId);

            assertThatThrownBy(
                () -> jobResumeFacade.resumeJob(
                    signedToken,
                    Map.of("approved", true, "reason", "  ", "amount", "seven", "priority", "urgent")))
                        .isInstanceOfSatisfying(
                            ApprovalInputException.class,
                            approvalInputException -> assertThat(approvalInputException.getErrors())
                                .containsExactly(
                                    "'Reason' is required", "'Amount' must be a number",
                                    "'priority' must be one of low, high"));

            assertNothingResumed();
        }

        @Test
        void testResumeJobCoercesTypedInputsAndAddsTheAbsentOnes() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("approved", true, "reason", "budget ok", "amount", "7"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            Map<String, Object> expectedData = new HashMap<>();

            expectedData.put("approved", true);
            expectedData.put("reason", "budget ok");
            expectedData.put("amount", 7L);
            expectedData.put("note", "");
            expectedData.put("priority", "");

            assertResumedWithTaskExecution(jobId, expectedData);
        }

        @Test
        void testResumeJobLetsADiscardOmitRequiredInputs() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("approved", false, "comment", "no budget"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            Map<String, Object> expectedData = new HashMap<>();

            expectedData.put("approved", false);
            expectedData.put("comment", "no budget");
            expectedData.put("reason", "");
            expectedData.put("amount", null);
            expectedData.put("note", "");
            expectedData.put("priority", "");

            assertResumedWithTaskExecution(jobId, expectedData);
        }

        @Test
        void testResumeJobStoresAnUploadedFile() {
            FileEntry fileEntry = new FileEntry("invoice.pdf", "file://invoice");

            when(tempFileStorage.storeFileContent(eq("invoice.pdf"), any(InputStream.class))).thenReturn(fileEntry);

            long jobId = saveApprovalJob(Map.of("inputs", FILE_INPUTS), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId),
                Map.of("approved", true, "invoice", Map.of("name", "invoice.pdf", "content", "aGVsbG8=")));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true, "invoice", fileEntry));
        }

        @Test
        void testResumeJobRejectsAReferenceToAStoredFile() {
            long jobId = saveApprovalJob(Map.of("inputs", FILE_INPUTS), Map.of());

            String signedToken = signedToken(jobId);

            Map<String, Object> data = Map.of(
                "approved", true, "invoice", Map.of("name", "invoice.pdf", "url", "file://invoice"));

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, data))
                .isInstanceOf(ApprovalInputException.class)
                .hasMessage("The approval form is incomplete: 'Invoice' must be a file.");

            assertNothingResumed();

            verifyNoInteractions(tempFileStorage);
        }

        @Test
        void testResumeJobReadsTheInputsOfAnApprovalToolFromItsSuspend() {
            long jobId = saveApprovalJob(Map.of(), Map.of());

            Map<String, Object> continueParameters = Map.of(
                MetadataConstants.APPROVAL_FORM_PARAMETERS,
                Map.of("inputs", List.of(Map.of("fieldName", "reason", "fieldType", 6, "required", true))));

            taskStateFacade.save(
                JobResumeId.parse(getStoredJobResumeId(jobId)), new Suspend(continueParameters, null));

            String signedToken = signedToken(jobId);

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
                .isInstanceOf(ApprovalInputException.class)
                .hasMessage("The approval form is incomplete: 'reason' is required.");

            assertNothingResumed();
        }

        @Test
        void testResumeJobDoesNotCheckTheInputsParameterOfAPlainWait() {
            long jobId = saveJob(Job.Status.WAITING, true, null, Map.of("inputs", INPUTS), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                getStoredJobResumeId(jobId), Map.of("approved", true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        private String signedToken(long jobId) {
            return approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        }
    }

    @Nested
    class Question {

        private static final List<Map<String, Object>> INPUTS = List.of(
            Map.of(
                "fieldName", "question_0", "fieldLabel", "Which plan?", "fieldType", 11, "required", false,
                "fieldOptions",
                List.of(
                    Map.of("label", "Basic", "value", "option_0"), Map.of("label", "Pro", "value", "option_1"))),
            Map.of(
                "fieldName", "question_0_other", "fieldLabel", "Other", "fieldType", 6, "required", false));

        @Test
        void testAnswerResumesTheRun() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken, Map.of("question_0", "option_1", "approved", true, "comment", "undeclared"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("question_0", "option_1", "question_0_other", ""));
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
        }

        @Test
        void testAnsweredByComesOnlyFromTheCaller() {
            Map<String, Object> data = Map.of(
                "question_0", "option_0", "answeredBy", "@attacker", "approvedBy", "@attacker");

            long anonymousJobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeJob(signedToken(anonymousJobId), data)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                anonymousJobId, Map.of("question_0", "option_0", "question_0_other", ""));

            applicationEvents.clear();

            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), data, ANA)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "option_0", "question_0_other", "", "answeredBy", "@ana"));
        }

        @Test
        void testUnsignedTokenIsRefused() {
            long jobId = saveQuestionJob();

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                getStoredJobResumeId(jobId), Map.of("question_0", "option_0"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testApprovedAloneIsRefused() {
            long jobId = saveQuestionJob();

            assertAnswerRequired(jobId, Map.of("approved", true));
            assertAnswerRequired(jobId, Map.of("approved", false));
            assertAnswerRequired(jobId, null);
        }

        @Test
        void testBlankAnswerIsRefused() {
            long jobId = saveQuestionJob();

            assertAnswerRequired(jobId, Map.of("question_0", "", "question_0_other", "  "));
        }

        @Test
        void testRefusedAnswerDoesNotLogTheQuestion() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            ListAppender<ILoggingEvent> listAppender = attachJobResumeFacadeLogAppender();

            try {
                assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, Map.of("question_0", "option_9")))
                    .isInstanceOfSatisfying(
                        ApprovalInputException.class,
                        approvalInputException -> assertThat(approvalInputException.getErrors())
                            .singleElement()
                            .asString()
                            .contains("Which plan?"));
            } finally {
                detachJobResumeFacadeLogAppender(listAppender);
            }

            ILoggingEvent loggingEvent = findLoggingEvent(listAppender, "Rejected an answer to the question of job");

            assertThat(loggingEvent.getFormattedMessage())
                .isEqualTo("Rejected an answer to the question of job " + jobId + ": 1 invalid inputs");
            assertThat(listAppender.list)
                .noneMatch(event -> event.getFormattedMessage()
                    .contains("Which plan?"));
        }

        @Test
        void testApprovalBesideAnOutdatedQuestionMarkerCanBeApproved() {
            long jobId = saveApprovalJob(Map.of(), Map.of());

            putJobMetadata(jobId, Map.of(MetadataConstants.QUESTION_RESUME, true));

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("approved", true), ANA);

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true, "approvedBy", "@ana"));
        }

        @Test
        void testExpiredApprovalBesideAnOutdatedQuestionMarkerFailsTheRun() {
            Instant expiresAt = Instant.now()
                .minusSeconds(60);

            long jobId = saveApprovalJob(
                Map.of(), Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())));

            putJobMetadata(jobId, Map.of(MetadataConstants.QUESTION_RESUME, true));

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.FAILED);
        }

        @Test
        void testQueuedQuestionIsAnswerableOnceItIsPromoted() {
            long jobId = saveApprovalJob(Map.of(), Map.of());

            JobResumeId questionJobResumeId = JobResumeId.of(jobId);

            String questionToken = approvalTokens.toSignedToken(questionJobResumeId.toString(), Duration.ofHours(1));

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.QUEUED_SUSPENDS, List.of(
                        Map.of(
                            MetadataConstants.JOB_RESUME_ID, questionJobResumeId.toString(),
                            MetadataConstants.TASK_EXECUTION_RESUME_ID, getStoredTaskExecutionId(jobId)))));

            assertThat(jobResumeFacade.resumeJob(questionToken, Map.of("question_0", "option_1")))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.OK);

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, false, MetadataConstants.QUESTION_RESUME, true,
                    MetadataConstants.JOB_RESUME_ID, questionJobResumeId.toString(),
                    MetadataConstants.QUEUED_SUSPENDS, List.of()));
            setJobWaiting(jobId);
            saveQuestionSuspend(jobId, null);

            applicationEvents.clear();

            assertThat(jobResumeFacade.resumeJob(questionToken, Map.of("question_0", "option_1")))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("question_0", "option_1", "question_0_other", ""));
        }

        @Test
        void testApprovalLinkDoesNotAnswerAQuestion() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, false)))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testApprovalLinkResolvesAWaitForApprovalStepAfterAnAnsweredQuestion() {
            long jobId = saveJob(Job.Status.WAITING, false, null);

            putJobMetadata(
                jobId, Map.of(MetadataConstants.QUESTION_RESUME, true, SuspendedJobs.WAIT_FOR_APPROVAL, true));

            TaskExecution taskExecution = taskExecutionService.create(
                TaskExecution.builder()
                    .jobId(jobId)
                    .status(TaskExecution.Status.STARTED)
                    .workflowTask(new WorkflowTask(Map.of("name", "approval_1", "type", "waitForApproval/v1")))
                    .build());

            JobResumeOutcome outcome = jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
            assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class))
                .singleElement()
                .satisfies(taskExecutionCompleteEvent -> {
                    TaskExecution completedTaskExecution = taskExecutionCompleteEvent.getTaskExecution();

                    assertThat(completedTaskExecution.getId()).isEqualTo(taskExecution.getId());
                });
        }

        @Test
        void testStreamingResumeIsRefused() {
            long jobId = saveQuestionJob();

            List<Long> streamedJobIds = new ArrayList<>();

            JobResumeOutcome outcome = jobResumeFacade.resumeJobStreaming(
                signedToken(jobId), Map.of("question_0", "option_0"), streamedJobIds::add);

            assertThat(outcome).isEqualTo(JobResumeOutcome.STREAMING_NOT_ALLOWED);
            assertThat(streamedJobIds).isEmpty();

            assertStillOpen(jobId);
        }

        @Test
        void testSecondAnswerIsGone() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("question_0", "option_0")))
                .isEqualTo(JobResumeOutcome.OK);
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("question_0", "option_1")))
                .isEqualTo(JobResumeOutcome.GONE);

            assertResumedWithTaskExecution(jobId, Map.of("question_0", "option_0", "question_0_other", ""));
        }

        @Test
        void testFirstLinkDoesNotAnswerASecondQuestion() {
            long jobId = saveQuestionJob();

            String firstSignedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(firstSignedToken, Map.of("question_0", "option_0")))
                .isEqualTo(JobResumeOutcome.OK);

            String secondJobResumeId = JobResumeId.of(jobId)
                .toString();

            putJobMetadata(jobId, Map.of(MetadataConstants.JOB_RESUME_ID, secondJobResumeId));
            setJobWaiting(jobId);
            saveQuestionSuspend(jobId, null);

            applicationEvents.clear();

            assertThat(jobResumeFacade.resumeJob(firstSignedToken, Map.of("question_0", "option_1")))
                .isEqualTo(JobResumeOutcome.GONE);
            assertThat(getConsumedJobResumeId(jobId)).isNotEqualTo(secondJobResumeId);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

            assertNothingResumed();

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("question_0", "option_1")))
                .isEqualTo(JobResumeOutcome.OK);
        }

        @Test
        void testLateAnswerIsGoneAndDoesNotFailTheRun() {
            long jobId = saveQuestionJob(Instant.now()
                .minusSeconds(60));

            JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("question_0", "option_0"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.GONE);

            assertStillOpen(jobId);

            assertThat(getJobApprovalClosedEvents()).isEmpty();
            assertThat(meterRegistry.find("bytechef_approval_expired")
                .counter()).isNull();
        }

        @Test
        void testExpiryContinuesTheRun() {
            long jobId = saveQuestionJob(Instant.now()
                .minusSeconds(60));

            String jobResumeId = getStoredJobResumeId(jobId);

            JobResumeOutcome outcome = meteredJobResumeFacade.resumeExpiredJob(jobResumeId);

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, null);
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(jobResumeId));
            assertThat(meterRegistry.find("bytechef_approval_expired")
                .counter()).isNull();
        }

        @Test
        void testAnswerDoesNotCountAsAnApproval() {
            long jobId = saveQuestionJob();

            JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("question_0", "option_0", "approved", true));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
            assertThat(meterRegistry.find("bytechef_approval_resolution")
                .counter()).isNull();
        }

        @Test
        void testStoppingTheRunClosesTheQuestion() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.cancelSuspendedJob(jobId)).isTrue();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);
            assertThat(getJobApprovalClosedEvents())
                .containsExactly(JobApprovalClosedEvent.of(jobService.getJob(jobId)));
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("question_0", "option_0")))
                .isEqualTo(JobResumeOutcome.GONE);

            assertNothingResumed();
        }

        @Test
        void testIsHumanResponseResumeIdCoversAQuestion() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.isHumanResponseResumeId(signedToken(jobId))).isTrue();
        }

        @Test
        void testAnAnswerDoesNotResolveAnApproval() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("question_0", "option_0"), ANA);

            assertThat(outcome).isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testChoicesAreReadFromTheStoredForm() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "option_1", "question_0_other", "", "answeredBy", "@ana"));
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
        }

        @Test
        void testTeamsAnswerOnAnotherWaitIsRefused() {
            for (long jobId : List.of(saveApprovalJob(Map.of(), Map.of()), saveJob(Job.Status.WAITING, true, null))) {
                assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("question_0", "option_0"), TEAMS_ANA))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);

                assertStillOpen(jobId);
            }
        }

        @Test
        void testOtherTextOfATeamsAnswerReplacesTheChoice() {
            long jobId = saveQuestionJob();

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken(jobId), Map.of("question_0", "option_1", "question_0_other", "Both", "extra", "x"),
                    TEAMS_ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "", "question_0_other", "Both", "answeredBy", "Ana"));
        }

        @Test
        void testUnknownChoiceIndexIsDropped() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            for (Map<Integer, List<Integer>> choices : List.<Map<Integer, List<Integer>>>of(
                Map.of(7, List.of(0)), Map.of(0, List.of(9)), Map.of(0, List.of(-1)), Map.of())) {

                assertThatThrownBy(() -> jobResumeFacade.resumeJobWithChoices(signedToken, choices, ANA))
                    .isInstanceOfSatisfying(
                        ApprovalInputException.class,
                        approvalInputException -> assertThat(approvalInputException.getErrors())
                            .containsExactly("Answer at least one question"));
            }

            assertStillOpen(jobId);
        }

        @Test
        void testChoicesOnAnApprovalAreRefused() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken(jobId), Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken(jobId), Map.of(), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testChoicesOnAnApprovalWithAnApprovedFieldAreRefused() {
            long jobId = saveApprovalJob(
                Map.of(
                    "inputs", List.of(
                        Map.of(
                            "fieldName", "approved", "fieldType", 11, "fieldOptions",
                            List.of(Map.of("label", "Yes", "value", true)))),
                    "requestKind", "FORM"),
                Map.of());

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken(jobId), Map.of(0, List.of(0)), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testChoicesDoNotResumeAPlainWait() {
            long jobId = saveJob(Job.Status.WAITING, true, false);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken(jobId), Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testChoicesWithAnUnsignedTokenAreRefused() {
            long jobId = saveQuestionJob();

            assertThat(
                jobResumeFacade.resumeJobWithChoices(getStoredJobResumeId(jobId), Map.of(0, List.of(1)), ANA))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testSecondChoiceIsGone() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.OK);
            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(0)), BOB))
                .isEqualTo(JobResumeOutcome.GONE);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "option_1", "question_0_other", "", "answeredBy", "@ana"));
        }

        @Test
        void testTypedTextWinsOverAChoice() {
            long jobId = saveQuestionJob();

            assertThat(
                jobResumeFacade.resumeJobWithAnswers(
                    signedToken(jobId), Map.of(0, List.of(0)), Map.of(0, "Both"), ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "", "question_0_other", "Both", "answeredBy", "@ana"));
        }

        @Test
        void testTypedTextAloneAnswersAQuestion() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeJobWithAnswers(signedToken(jobId), Map.of(), Map.of(0, "Both"), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "", "question_0_other", "Both", "answeredBy", "@ana"));
        }

        @Test
        void testBlankTextKeepsTheChoice() {
            long jobId = saveQuestionJob();

            assertThat(
                jobResumeFacade.resumeJobWithAnswers(
                    signedToken(jobId), Map.of(0, List.of(1)), Map.of(0, "  "), ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId, Map.of("question_0", "option_1", "question_0_other", "", "answeredBy", "@ana"));
        }

        @Test
        void testTextForAnUnknownQuestionIsDropped() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThatThrownBy(
                () -> jobResumeFacade.resumeJobWithAnswers(signedToken, Map.of(), Map.of(7, "Both"), ANA))
                    .isInstanceOfSatisfying(
                        ApprovalInputException.class,
                        approvalInputException -> assertThat(approvalInputException.getErrors())
                            .containsExactly("Answer at least one question"));

            assertStillOpen(jobId);
        }

        @Test
        void testAnswersOnAnApprovalAreRefused() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithAnswers(signedToken, Map.of(), Map.of(0, "Both"), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertNoTextFields(JobResumeOutcome.INVALID_ID, signedToken);

            assertStillOpen(jobId);
        }

        @Test
        void testTextFieldsOfAQuestionAreRead() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken(jobId), ANA))
                .isEqualTo(
                    new QuestionTextFields(JobResumeOutcome.OK, List.of(new QuestionTextField(0, "Which plan?"))));
        }

        @Test
        void testTextFieldsAreNotReadWithAnUnsignedToken() {
            long jobId = saveQuestionJob();

            assertNoTextFields(JobResumeOutcome.INVALID_ID, getStoredJobResumeId(jobId));
        }

        @Test
        void testTextFieldsAreNotReadAfterTheAnswer() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertNoTextFields(JobResumeOutcome.GONE, signedToken);

            removeStoredJobResumeId(jobId);

            assertNoTextFields(JobResumeOutcome.GONE, signedToken);
        }

        @Test
        void testTextFieldsOfAnEarlierSuspendAreNotRead() {
            long jobId = saveQuestionJob();

            String answeredToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(answeredToken, Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.JOB_RESUME_ID, JobResumeId.of(jobId)
                        .toString(),
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.QUESTION_RESUME, false));
            setJobWaiting(jobId);

            String approvalToken = signedToken(jobId);

            assertNoTextFields(JobResumeOutcome.INVALID_ID, answeredToken);
            assertNoTextFields(JobResumeOutcome.INVALID_ID, approvalToken);

            assertThat(jobResumeFacade.resumeJob(approvalToken, Map.of("approved", true), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.JOB_RESUME_ID, JobResumeId.of(jobId)
                        .toString(),
                    MetadataConstants.APPROVAL_RESUME, false, MetadataConstants.QUESTION_RESUME, true));
            setJobWaiting(jobId);
            saveQuestionSuspend(jobId, null);

            assertNoTextFields(JobResumeOutcome.INVALID_ID, approvalToken);
            assertNoTextFields(
                JobResumeOutcome.INVALID_ID,
                approvalTokens.toSignedToken(
                    JobResumeId.of(jobId)
                        .toString(),
                    Duration.ofHours(1)));

            assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken(jobId), ANA))
                .isEqualTo(
                    new QuestionTextFields(JobResumeOutcome.OK, List.of(new QuestionTextField(0, "Which plan?"))));
        }

        @Test
        void testTextFieldsOfAFailedRunAreNotRead() {
            long jobId = saveQuestionJob();

            Job job = jobService.getJob(jobId);

            job.setStatus(Job.Status.FAILED);

            jobService.update(job);

            assertNoTextFields(JobResumeOutcome.JOB_FAILED, signedToken(jobId));
        }

        @Test
        void testTypedTextIsAddedToMultipleChoices() {
            long jobId = saveQuestionJob();

            List<Map<String, Object>> inputs = List.of(
                Map.of(
                    "fieldName", "question_0", "fieldLabel", "Which plans?", "fieldType", 7, "multipleChoice", true,
                    "required", false, "fieldOptions",
                    List.of(
                        Map.of("label", "Basic", "value", "option_0"), Map.of("label", "Pro", "value", "option_1"))),
                INPUTS.get(1));

            saveQuestionSuspend(
                jobId, Instant.now()
                    .plus(Duration.ofHours(1)),
                inputs);

            assertThat(
                jobResumeFacade.resumeJobWithAnswers(
                    signedToken(jobId), Map.of(0, List.of(0, 1)), Map.of(0, "Team"), ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(
                jobId,
                Map.of(
                    "question_0", List.of("option_0", "option_1"), "question_0_other", "Team", "answeredBy",
                    "@ana"));
        }

        @Test
        void testTextFieldsAreNotReadAfterTheExpiry() {
            long jobId = saveQuestionJob(Instant.now()
                .minusSeconds(60));

            assertNoTextFields(JobResumeOutcome.GONE, signedToken(jobId));

            assertStillOpen(jobId);
        }

        @Test
        void testReplyResumesASingleQuestion() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            assertThat(meteredJobResumeFacade.resumeJobWithReply(signedToken, "Both", ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("reply", "Both", "answeredBy", "@ana"));
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
            assertThat(meterRegistry.find("bytechef_approval_resolution")
                .counter()).isNull();

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken, "Basic", BOB))
                .isEqualTo(JobResumeOutcome.GONE);
        }

        @Test
        void testReplyOfATeamsPersonIsKept() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken(jobId), "Both", TEAMS_ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("reply", "Both", "answeredBy", "Ana"));
        }

        @Test
        void testReplyDoesNotResolveAnApproval() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS), Map.of());

            for (String reply : List.of("yes", "approved", "true", " ")) {
                assertThat(jobResumeFacade.resumeJobWithReply(signedToken(jobId), reply, ANA))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);
            }

            assertStillOpen(jobId);
        }

        @Test
        void testReplyDoesNotResumeAPlainWait() {
            long jobId = saveJob(Job.Status.WAITING, true, false);

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken(jobId), "Both", ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testReplyToAQuestionOfADeletedJobIsGone() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            jobFacade.deleteJob(jobId);

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken, "Both", ANA)).isEqualTo(JobResumeOutcome.GONE);
        }

        @Test
        void testReplyWithAnUnsignedTokenIsRefused() {
            long jobId = saveQuestionJob();

            assertThat(jobResumeFacade.resumeJobWithReply(getStoredJobResumeId(jobId), "Both", ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testBlankReplyIsRefusedAndTheQuestionStaysOpen() {
            long jobId = saveQuestionJob();

            String signedToken = signedToken(jobId);

            for (String reply : List.of("", " \n ")) {
                assertThatThrownBy(() -> jobResumeFacade.resumeJobWithReply(signedToken, reply, ANA))
                    .isInstanceOfSatisfying(
                        ApprovalInputException.class,
                        approvalInputException -> assertThat(approvalInputException.getErrors())
                            .containsExactly("Answer at least one question"));
            }

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken, "Both", ANA)).isEqualTo(JobResumeOutcome.OK);
        }

        @Test
        void testReplyToAQuestionThatCannotBeAnsweredNowKeepsTheOutcomesApart() {
            Instant now = Instant.now();

            long expiredJobId = saveQuestionJob(now.minusSeconds(60));

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken(expiredJobId), "Both", ANA))
                .isEqualTo(JobResumeOutcome.GONE);

            assertStillOpen(expiredJobId);

            Map<Job.Status, JobResumeOutcome> outcomes = Map.of(
                Job.Status.STARTED, JobResumeOutcome.NOT_YET_SUSPENDED, Job.Status.FAILED, JobResumeOutcome.JOB_FAILED,
                Job.Status.CANCELLED, JobResumeOutcome.GONE, Job.Status.STOPPED, JobResumeOutcome.GONE);

            for (Map.Entry<Job.Status, JobResumeOutcome> entry : outcomes.entrySet()) {
                long jobId = saveQuestionJob();

                Job job = jobService.getJob(jobId);

                job.setStatus(entry.getKey());

                jobService.update(job);

                assertThat(jobResumeFacade.resumeJobWithReply(signedToken(jobId), "Both", ANA))
                    .isEqualTo(entry.getValue());
            }

            assertNothingResumed();
        }

        @Test
        void testReplyToAQueuedQuestionIsRefusedAndTheApprovalStaysOpen() {
            long jobId = saveApprovalJob(Map.of(), Map.of());

            JobResumeId questionJobResumeId = JobResumeId.of(jobId);

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.QUEUED_SUSPENDS, List.of(
                        Map.of(
                            MetadataConstants.JOB_RESUME_ID, questionJobResumeId.toString(),
                            MetadataConstants.TASK_EXECUTION_RESUME_ID, getStoredTaskExecutionId(jobId)))));

            String questionToken = approvalTokens.toSignedToken(questionJobResumeId.toString(), Duration.ofHours(1));

            assertThat(jobResumeFacade.resumeJobWithReply(questionToken, "Both", ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testSubmittedReplyKeyIsDroppedByTheFormRoute() {
            long jobId = saveQuestionJob();

            assertAnswerRequired(jobId, Map.of("reply", "forged"));

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMING_RESUME, true));

            String signedToken = signedToken(jobId);

            assertThatThrownBy(
                () -> jobResumeFacade.resumeJobStreaming(signedToken, Map.of("reply", "forged"), resumedJobId -> {}))
                    .isInstanceOf(ApprovalInputException.class);

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("question_0", "option_1", "reply", "forged")))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("question_0", "option_1", "question_0_other", ""));
        }

        private void assertNoTextFields(JobResumeOutcome outcome, String token) {
            assertThat(jobResumeFacade.fetchQuestionTextFields(token, ANA))
                .isEqualTo(new QuestionTextFields(outcome, List.of()));
        }

        private void removeStoredJobResumeId(long jobId) {
            Map<String, Object> jobMetadata = new HashMap<>(getJobMetadata(jobId));

            jobMetadata.remove(MetadataConstants.JOB_RESUME_ID);

            updateJobMetadata(jobId, jobMetadata);
        }

        private void assertAnswerRequired(long jobId, Map<String, Object> data) {
            String signedToken = signedToken(jobId);

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, data))
                .isInstanceOfSatisfying(
                    ApprovalInputException.class,
                    approvalInputException -> assertThat(approvalInputException.getErrors())
                        .containsExactly("Answer at least one question"));

            assertStillOpen(jobId);
        }

        private void assertStillOpen(long jobId) {
            assertThat(getConsumedJobResumeId(jobId)).isNull();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

            assertNothingResumed();
        }

        private long saveQuestionJob() {
            return saveQuestionJob(Instant.now()
                .plus(Duration.ofHours(1)));
        }

        private long saveQuestionJob(Instant expiresAt) {
            long jobId = saveJob(
                Job.Status.WAITING, true, false, Map.of(),
                Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())));

            putJobMetadata(
                jobId, Map.of(MetadataConstants.APPROVAL_RESUME, false, MetadataConstants.QUESTION_RESUME, true));
            saveQuestionSuspend(jobId, expiresAt);

            return jobId;
        }

        private void saveQuestionSuspend(long jobId, Instant expiresAt) {
            saveQuestionSuspend(jobId, expiresAt, INPUTS);
        }

        private void saveQuestionSuspend(long jobId, Instant expiresAt, List<Map<String, Object>> inputs) {
            Map<String, Object> continueParameters = Map.of(
                MetadataConstants.QUESTION_RESUME, true, MetadataConstants.APPROVAL_FORM_PARAMETERS,
                Map.of("inputs", inputs, "requestKind", "QUESTION"));

            taskStateFacade.save(
                JobResumeId.parse(getStoredJobResumeId(jobId)), new Suspend(continueParameters, expiresAt));
        }

        private void setJobWaiting(long jobId) {
            Job job = jobService.getJob(jobId);

            job.setStatus(Job.Status.WAITING);

            jobService.update(job);
        }

        private String signedApprovalToken(long jobId, boolean approved) {
            ApprovalId approvalId = ApprovalId.of(jobId, approved);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }

        private String signedToken(long jobId) {
            return approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        }
    }

    @Nested
    class Form {

        private static final List<Map<String, Object>> FILE_INPUTS = List.of(
            Map.of("fieldName", "contract", "fieldLabel", "Contract", "fieldType", 4, "required", true));

        private static final List<Map<String, Object>> INPUTS = List.of(
            Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true),
            Map.of("fieldName", "note", "fieldLabel", "Note", "fieldType", 5, "required", false));

        private static final List<Map<String, Object>> CHOICE_INPUTS = List.of(
            Map.of("fieldName", "note", "fieldLabel", "Note", "fieldType", 5, "required", false),
            Map.of(
                "fieldName", "size", "fieldLabel", "Size", "fieldType", 11, "required", true, "fieldOptions",
                List.of(Map.of("label", "Small", "value", "small"), Map.of("label", "Large", "value", "large"))),
            Map.of(
                "fieldName", "extras", "fieldLabel", "Extras", "fieldType", 7, "multipleChoice", true, "required",
                false, "fieldOptions",
                List.of(Map.of("label", "Bag", "value", "bag"), Map.of("label", "Box", "value", "box"))));

        private static final List<Map<String, Object>> OPTIONAL_INPUTS = List.of(
            Map.of("fieldName", "note", "fieldLabel", "Note", "fieldType", 5, "required", false),
            Map.of("fieldName", "comment", "fieldLabel", "Comment", "fieldType", 5, "required", false));

        @Test
        void testAnswerResumesTheRun() {
            long jobId = saveFormJob(INPUTS);

            String signedToken = signedToken(jobId);

            JobResumeOutcome outcome = meteredJobResumeFacade.resumeJob(
                signedToken, Map.of("reason", "ok", "approved", true, "undeclared", "x"));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("reason", "ok", "note", ""));
            assertThat(getJobResumedEvents()).containsExactly(new JobResumedEvent(signedToken));
            assertThat(meterRegistry.find("bytechef_approval_resolution")
                .counter()).isNull();
        }

        @Test
        void testMissingRequiredFieldIsRefused() {
            long jobId = saveFormJob(INPUTS);

            assertReasonRequired(jobId, Map.of("note", "no reason given"));
            assertReasonRequired(jobId, Map.of("reason", "  "));
            assertReasonRequired(jobId, null);
        }

        @Test
        void testAnsweredByComesOnlyFromTheCaller() {
            Map<String, Object> data = Map.of(
                "reason", "ok", "answeredBy", "@attacker", "approvedBy", "@attacker");

            long anonymousJobId = saveFormJob(INPUTS);

            assertThat(jobResumeFacade.resumeJob(signedToken(anonymousJobId), data)).isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(anonymousJobId, Map.of("reason", "ok", "note", ""));

            applicationEvents.clear();

            long jobId = saveFormJob(INPUTS);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), data, ANA)).isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("reason", "ok", "note", "", "answeredBy", "@ana"));
        }

        @Test
        void testUnsignedTokenIsRefused() {
            long jobId = saveFormJob(INPUTS);

            assertThat(jobResumeFacade.resumeJob(getStoredJobResumeId(jobId), Map.of("reason", "ok")))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testApprovalLinkDoesNotAnswerAForm() {
            long jobId = saveFormJob(OPTIONAL_INPUTS);

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, false)))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testApprovedAloneIsRefused() {
            long jobId = saveFormJob(INPUTS);

            assertReasonRequired(jobId, Map.of("approved", true));
            assertReasonRequired(jobId, Map.of("approved", false));
        }

        @Test
        void testDecisionDoesNotAnswerAFormWithoutRequiredFields() {
            long jobId = saveFormJob(OPTIONAL_INPUTS);

            String signedToken = signedToken(jobId);

            Map<String, Object> nullNoteDecision = new HashMap<>();

            nullNoteDecision.put("approved", true);
            nullNoteDecision.put("note", null);

            for (Map<String, Object> decision : List.<Map<String, Object>>of(
                Map.of("approved", true), Map.of("approved", false), Map.of("approved", false, "note", ""),
                nullNoteDecision, Map.of("approved", false, "comment", "Not now"))) {

                assertThat(jobResumeFacade.resumeJob(signedToken, decision, ANA))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);
            }

            assertStillOpen(jobId);
        }

        @Test
        void testFormStoresAnUploadedFile() {
            FileEntry fileEntry = new FileEntry("contract.txt", "file://contract");

            when(tempFileStorage.storeFileContent(eq("contract.txt"), any(InputStream.class))).thenReturn(fileEntry);

            long jobId = saveFormJob(FILE_INPUTS);

            JobResumeOutcome outcome = jobResumeFacade.resumeJob(
                signedToken(jobId), Map.of("contract", Map.of("name", "contract.txt", "content", "aGVsbG8=")));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("answered", true, "contract", fileEntry));
        }

        @Test
        void testFormRejectsAReferenceToAStoredFile() {
            long jobId = saveFormJob(FILE_INPUTS);

            String signedToken = signedToken(jobId);

            Map<String, Object> data = Map.of("contract", Map.of("name", "contract.txt", "url", "file://contract"));

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, data))
                .isInstanceOf(ApprovalInputException.class);

            assertNothingResumed();

            verifyNoInteractions(tempFileStorage);
        }

        @Test
        void testFormWithoutRequiredFieldsMayBeSentEmpty() {
            long jobId = saveFormJob(OPTIONAL_INPUTS);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of())).isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("note", "", "comment", ""));
        }

        @Test
        void testEmptyAnswerToAFormOfOptionalFieldsIsMarkedAnswered() {
            long jobId = saveFormJob(
                List.of(Map.of("fieldName", "amount", "fieldLabel", "Amount", "fieldType", 9, "required", false)));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of())).isEqualTo(JobResumeOutcome.OK);

            Map<String, Object> resumeData = new HashMap<>();

            resumeData.put("amount", null);

            assertFormAnswered(jobId, resumeData);
        }

        @Test
        void testSubmittedAnsweredValueIsNotKept() {
            long jobId = saveFormJob(OPTIONAL_INPUTS);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("answered", false)))
                .isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("note", "", "comment", ""));
        }

        @Test
        void testAnAnswerDoesNotResolveAnApproval() {
            long jobId = saveApprovalJob(Map.of("inputs", INPUTS, "requestKind", "FORM"), Map.of());

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("reason", "ok"), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @Test
        void testMissingStoredFormIsRefused() {
            long jobId = saveFormJob(INPUTS);

            jdbcTemplate.update("DELETE FROM task_state");

            String signedToken = signedToken(jobId);

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, Map.of("reason", "ok")))
                .isInstanceOfSatisfying(
                    ApprovalInputException.class,
                    approvalInputException -> assertThat(approvalInputException.getErrors())
                        .containsExactly("Answer at least one question"));

            assertStillOpen(jobId);
        }

        @Test
        void testFormWithACustomHtmlFieldCanBeAnswered() {
            long jobId = saveFormJob(
                List.of(
                    Map.of("fieldType", 12, "fieldLabel", "Info"),
                    Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true)));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("reason", "ok"), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("reason", "ok", "answeredBy", "@ana"));
        }

        @Test
        void testSecondAnswerToAFormIsGone() {
            long jobId = saveFormJob(INPUTS);

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("reason", "first")))
                .isEqualTo(JobResumeOutcome.OK);
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("reason", "second")))
                .isEqualTo(JobResumeOutcome.GONE);

            assertFormAnswered(jobId, Map.of("reason", "first", "note", ""));
        }

        @Test
        void testLateAnswerToAFormIsGoneAndDoesNotFailTheRun() {
            long jobId = saveFormJob(
                INPUTS, Instant.now()
                    .minusSeconds(60));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("reason", "ok")))
                .isEqualTo(JobResumeOutcome.GONE);

            assertStillOpen(jobId);
            assertThat(getJobApprovalClosedEvents()).isEmpty();
        }

        @Test
        void testExpiryContinuesTheRun() {
            long jobId = saveFormJob(
                INPUTS, Instant.now()
                    .minusSeconds(60));

            JobResumeOutcome outcome = meteredJobResumeFacade.resumeExpiredJob(getStoredJobResumeId(jobId));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
            assertThat(getJobStatus(jobId)).isNotEqualTo(Job.Status.FAILED);

            assertResumedWithTaskExecution(jobId, null);
            assertThat(meterRegistry.find("bytechef_approval_expired")
                .counter()).isNull();
        }

        @Test
        void testChoiceIndexOfAFormIsThePositionOfTheField() {
            long jobId = saveFormJob(CHOICE_INPUTS);

            assertThat(
                jobResumeFacade.resumeJobWithChoices(
                    signedToken(jobId), Map.of(0, List.of(0), 1, List.of(0), 2, List.of(0, 1)), ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(
                jobId,
                Map.of("note", "", "size", "small", "extras", List.of("bag", "box"), "answeredBy", "@ana"));
        }

        @Test
        void testMultipleChoiceIsSplitOnlyForATeamsAnswer() {
            long jobId = saveFormJob(CHOICE_INPUTS);

            String signedToken = signedToken(jobId);
            Map<String, Object> data = Map.of("note", "a,b", "size", "small", "extras", "bag,box");

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, data, ANA))
                .isInstanceOf(ApprovalInputException.class);
            assertThat(jobResumeFacade.resumeJob(signedToken, data, TEAMS_ANA)).isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(
                jobId,
                Map.of("note", "a,b", "size", "small", "extras", List.of("bag", "box"), "answeredBy", "Ana"));
        }

        @Test
        void testMissingRequiredChoiceOfAFormIsRefused() {
            long jobId = saveFormJob(CHOICE_INPUTS);

            String signedToken = signedToken(jobId);

            assertThatThrownBy(
                () -> jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(2, List.of(0)), ANA))
                    .isInstanceOfSatisfying(
                        ApprovalInputException.class,
                        approvalInputException -> assertThat(approvalInputException.getErrors())
                            .containsExactly("'Size' is required"));

            assertStillOpen(jobId);
        }

        @Test
        void testFormWithoutRequiredFieldsMayBeSentWithoutChoices() {
            long jobId = saveFormJob(OPTIONAL_INPUTS);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken(jobId), Map.of(), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(jobId, Map.of("note", "", "comment", "", "answeredBy", "@ana"));
        }

        @Test
        void testTextOfAFormGoesOnlyToTheTextFieldAtThatPosition() {
            long jobId = saveFormJob(CHOICE_INPUTS);

            assertThat(
                jobResumeFacade.resumeJobWithAnswers(
                    signedToken(jobId), Map.of(1, List.of(1)), Map.of(0, "Fragile", 1, "huge", 2, "crate"), ANA))
                        .isEqualTo(JobResumeOutcome.OK);

            assertFormAnswered(
                jobId, Map.of("note", "Fragile", "size", "large", "extras", List.of(), "answeredBy", "@ana"));
        }

        @Test
        void testTextFieldsOfAFormAreRead() {
            long jobId = saveFormJob(CHOICE_INPUTS);

            assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken(jobId), ANA))
                .isEqualTo(new QuestionTextFields(JobResumeOutcome.OK, List.of(new QuestionTextField(0, "Note"))));
        }

        @Test
        void testReplyDoesNotAnswerAForm() {
            for (List<Map<String, Object>> inputs : List.of(INPUTS, OPTIONAL_INPUTS, Question.INPUTS)) {
                long jobId = saveFormJob(inputs);

                for (String reply : List.of("ok", " ")) {
                    assertThat(jobResumeFacade.resumeJobWithReply(signedToken(jobId), reply, ANA))
                        .isEqualTo(JobResumeOutcome.INVALID_ID);
                }

                assertStillOpen(jobId);
            }
        }

        private void assertFormAnswered(long jobId, Map<String, ?> data) {
            Map<String, Object> resumeData = new HashMap<>(data);

            resumeData.put("answered", true);

            assertResumedWithTaskExecution(jobId, resumeData);
        }

        private void assertReasonRequired(long jobId, Map<String, Object> data) {
            String signedToken = signedToken(jobId);

            assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, data))
                .isInstanceOfSatisfying(
                    ApprovalInputException.class,
                    approvalInputException -> assertThat(approvalInputException.getErrors())
                        .containsExactly("'Reason' is required"));

            assertStillOpen(jobId);
        }

        private void assertStillOpen(long jobId) {
            assertThat(getConsumedJobResumeId(jobId)).isNull();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

            assertNothingResumed();
        }

        private long saveFormJob(List<Map<String, Object>> inputs) {
            return saveFormJob(
                inputs, Instant.now()
                    .plus(Duration.ofHours(1)));
        }

        private long saveFormJob(List<Map<String, Object>> inputs, Instant expiresAt) {
            long jobId = saveJob(
                Job.Status.WAITING, true, false, Map.of(),
                Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())));

            putJobMetadata(
                jobId, Map.of(MetadataConstants.APPROVAL_RESUME, false, MetadataConstants.QUESTION_RESUME, true));

            Map<String, Object> continueParameters = Map.of(
                MetadataConstants.QUESTION_RESUME, true, MetadataConstants.APPROVAL_FORM_PARAMETERS,
                Map.of("inputs", inputs, "requestKind", "FORM"));

            taskStateFacade.save(
                JobResumeId.parse(getStoredJobResumeId(jobId)), new Suspend(continueParameters, expiresAt));

            return jobId;
        }

        private String signedApprovalToken(long jobId, boolean approved) {
            ApprovalId approvalId = ApprovalId.of(jobId, approved);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }

        private String signedToken(long jobId) {
            return approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        }
    }

    @Nested
    class Respondents {

        private static final Map<String, Object> ANA_ENTRY = Map.of("place", "SLACK", "id", "U1", "name", "Ana");
        private static final Map<String, Object> BOB_ENTRY = Map.of("place", "SLACK", "id", "U2", "name", "Bob");
        private static final Map<String, Object> ADMIN_ENTRY = Map.of("place", "BYTECHEF", "id", "admin@localhost.com");

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testListedPersonIsAccepted(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, ANA)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData("@ana"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testOtherPersonIsRefusedAndTheRequestStaysOpen(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            Map<String, ?> jobMetadata = getJobMetadata(jobId);
            int jobVersion = getJobVersion(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, BOB))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);

            assertThat(getJobMetadata(jobId)).isEqualTo(jobMetadata);
            assertThat(getJobVersion(jobId)).isEqualTo(jobVersion);
            assertThat(taskStateFacade.fetchValue(JobResumeId.parse(getStoredJobResumeId(jobId)))).isPresent();

            verify(jobService, never()).tryClaimResume(any());

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, ANA)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData("@ana"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSamePersonOtherPlaceIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            for (Responder responder : List.of(
                Responder.telegram("U1", "@ana", Set.of(10L)), Responder.discord("U1", "@ana"),
                Responder.whatsApp("U1", "@ana", Set.of(10L)),
                Responder.microsoftTeamsBot("U1", "@ana", Set.of(10L)), Responder.byteChef("U1", "@ana"),
                new Responder("", "U1", "@ana", Set.of(10L)),
                new Responder("UNKNOWN", "U1", "@ana", Set.of(10L)))) {

                assertRefused(jobId, kind.data, responder);
            }
        }

        @ParameterizedTest
        @EnumSource(names = {
            "MICROSOFT_TEAMS_BOT", "SLACK", "TELEGRAM", "WHATSAPP"
        })
        void testListedPersonThroughAConnectionTheRequestWasNotSentWithIsRefused(Place place) {
            for (Kind kind : Kind.values()) {
                long jobId = saveRestrictedJob(kind, List.of(Map.of("place", place.name(), "id", "385911234567")));

                Map<String, ?> jobMetadata = getJobMetadata(jobId);
                int jobVersion = getJobVersion(jobId);

                assertRefused(jobId, kind.data, new Responder(place.name(), "385911234567", "@ana", Set.of(66L)));
                assertRefused(jobId, kind.data, new Responder(place.name(), "385911234567", "@ana", Set.of()));
                assertRefused(jobId, kind.data, new Responder(place.name(), "385911234567", "@ana", null));

                assertThat(getJobMetadata(jobId)).isEqualTo(jobMetadata);
                assertThat(getJobVersion(jobId)).isEqualTo(jobVersion);

                assertThat(
                    jobResumeFacade.resumeJob(
                        signedToken(jobId), kind.data,
                        new Responder(place.name(), "385911234567", "@ana", Set.of(10L))))
                            .isEqualTo(JobResumeOutcome.OK);

                assertResumedWithTaskExecution(jobId, kind.resumeData("@ana"));

                applicationEvents.clear();
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testOneSharedConnectionIsEnough(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken(jobId), kind.data, Responder.slack("U1", "@ana", Set.of(10L, 11L, 12L))))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData("@ana"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testMissingOrUnreadableConnectionIdsAllowNobody(Kind kind) {
            for (Object connectionIds : List.of(List.of(), "10", 10L, List.of("10"), Map.of("id", 10L))) {
                Map<String, Object> continueParameters = withRespondents(Map.of(), List.of(ANA_ENTRY));

                continueParameters.put(MetadataConstants.RESPONDENT_CONNECTION_IDS, connectionIds);

                assertRefused(saveKindJob(kind, continueParameters, expiresInAnHour()), kind.data, ANA);
            }

            Map<String, Object> continueParameters = withRespondents(Map.of(), List.of(ANA_ENTRY));

            continueParameters.remove(MetadataConstants.RESPONDENT_CONNECTION_IDS);

            assertRefused(saveKindJob(kind, continueParameters, expiresInAnHour()), kind.data, ANA);
        }

        @ParameterizedTest
        @EnumSource(names = {
            "BYTECHEF", "DISCORD"
        })
        void testPlacesWithoutASecretOnTheConnectionNeedNoConnection(Place place) {
            for (Kind kind : Kind.values()) {
                Map<String, Object> continueParameters = withRespondents(
                    Map.of(), List.of(Map.of("place", place.name(), "id", "42")));

                continueParameters.remove(MetadataConstants.RESPONDENT_CONNECTION_IDS);

                long jobId = saveKindJob(kind, continueParameters, expiresInAnHour());

                assertThat(
                    jobResumeFacade.resumeJob(
                        signedToken(jobId), kind.data, new Responder(place.name(), "42", "@ana", Set.of())))
                            .isEqualTo(JobResumeOutcome.OK);

                assertResumedWithTaskExecution(jobId, kind.resumeData("@ana"));

                applicationEvents.clear();
            }
        }

        @Test
        void testRefusedIndexedAnswersDoNotReadTheLockedSuspend() {
            TaskStateFacade observedTaskStateFacade = mock(
                TaskStateFacade.class, AdditionalAnswers.delegatesTo(taskStateFacade));

            JobResumeFacade observedJobResumeFacade = createJobResumeFacade(
                approvalTokensProvider(approvalTokens), new TransactionTemplate(platformTransactionManager),
                observedTaskStateFacade);

            for (Kind kind : List.of(Kind.QUESTION, Kind.FORM)) {
                String signedToken = signedToken(saveRestrictedJob(kind, List.of(ANA_ENTRY)));

                assertThat(observedJobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), BOB))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
                assertThat(
                    observedJobResumeFacade.resumeJobWithAnswers(signedToken, Map.of(), Map.of(0, "Both"), BOB))
                        .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }

            verify(observedTaskStateFacade, never()).fetchValue(any());
        }

        @Test
        void testResponseWithoutAnyReadableSuspendIsLogged() {
            long jobId = saveJobWithoutAList(Kind.APPROVAL);

            putTaskMetadata(jobId, Map.of());

            taskStateFacade.delete(JobResumeId.parse(getStoredJobResumeId(jobId)));

            ListAppender<ILoggingEvent> listAppender = attachJobResumeFacadeLogAppender();

            try {
                assertThat(
                    jobResumeFacade.resumeJob(
                        signedToken(jobId), Map.of("approved", true, "comment", "the secret reason"), ANA))
                            .isEqualTo(JobResumeOutcome.OK);

                ILoggingEvent loggingEvent = findLoggingEvent(listAppender, "could not be checked");

                assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
                assertThat(loggingEvent.getArgumentArray()).containsExactly(jobId);
            } finally {
                detachJobResumeFacadeLogAppender(listAppender);
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testListThatOnlyTheTaskParametersHoldAllowsNobody(Kind kind) {
            long restrictedJobId = saveJobWithoutASuspend(
                kind, Map.of("respondents", List.of(Map.of("place", "BYTECHEF", "id", "admin@localhost.com"))));
            long openJobId = saveJobWithoutASuspend(kind, Map.of("formTitle", "Approve"));

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken(restrictedJobId), kind.data,
                    Responder.byteChef("admin@localhost.com", "admin@localhost.com")))
                        .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(getJobStatus(restrictedJobId)).isEqualTo(Job.Status.WAITING);

            assertThat(
                jobResumeFacade.checkResponder(
                    signedToken(openJobId), Responder.byteChef("admin@localhost.com", "admin@localhost.com")))
                        .isEqualTo(JobResumeOutcome.OK);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testListThatOnlyAClusterElementHoldsAllowsNobody(Kind kind) {
            long jobId = saveJob(
                Job.Status.WAITING, true, false, Map.of(), Map.of(),
                Map.of(
                    "clusterElements",
                    Map.of(
                        "tools",
                        List.of(
                            Map.of(
                                "name", "askUserQuestion_1", "type", "aiAgentUtils/v1/askUserQuestion", "parameters",
                                Map.of(
                                    "respondents",
                                    List.of(Map.of("place", "BYTECHEF", "id", "admin@localhost.com"))))))));

            putJobMetadata(jobId, kind.jobMetadata());

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken(jobId), kind.data, Responder.byteChef("admin@localhost.com", "admin@localhost.com")))
                        .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testDisplayNameDoesNotIdentifyAPerson(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            assertRefused(jobId, kind.data, Responder.slack("U2", "U1", Set.of(10L)));
            assertRefused(jobId, kind.data, Responder.slack("U2", "Ana", Set.of(10L)));
            assertRefused(jobId, kind.data, Responder.slack("", "@ana", Set.of(10L)));
            assertRefused(jobId, kind.data, Responder.slack(" ", "@ana", Set.of(10L)));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testUnnamedCallerIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(
                jobResumeFacade.resumeJob(signedToken(jobId), kind.data, Responder.slack("", "@ana", Set.of(10L))))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, Responder.slack("", "U1", Set.of(10L))))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);
        }

        @Test
        void testOneClickApprovalLinkIsRefused() {
            long jobId = saveRestrictedJob(Kind.APPROVAL, List.of(ANA_ENTRY));

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, false)))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(getJobMetadata(jobId)).doesNotContainKey(MetadataConstants.CONSUMED_APPROVAL_IDS);

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testButtonTokenUsedAsALinkIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            String resolvedToken = approvalTokens.toShortToken(signedToken(jobId))
                .flatMap(approvalTokens::parseShortToken)
                .orElseThrow();

            assertThat(jobResumeFacade.resumeJob(resolvedToken, kind.data)).isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStreamingResumeIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

            List<Long> streamedJobIds = new ArrayList<>();

            assertThat(jobResumeFacade.resumeJobStreaming(signedToken(jobId), kind.data, streamedJobIds::add))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(streamedJobIds).isEmpty();

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStreamingResumeByAListedPersonResumes(Kind kind) {
            long jobId = saveStreamedRestrictedJob(kind);

            List<Long> streamedJobIds = new ArrayList<>();

            assertThat(
                jobResumeFacade.resumeJobStreaming(
                    signedToken(jobId), kind.data, Responder.byteChef("Admin@localhost.com", "admin"),
                    streamedJobIds::add))
                        .isEqualTo(JobResumeOutcome.OK);
            assertThat(streamedJobIds).containsExactly(jobId);

            assertResumedWithTaskExecution(jobId, kind.resumeData("admin"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStreamingResumeByAnotherPersonKeepsTheRequestOpen(Kind kind) {
            long jobId = saveStreamedRestrictedJob(kind);

            List<Long> streamedJobIds = new ArrayList<>();

            for (Responder responder : List.of(
                Responder.byteChef("user@localhost.com", "user"), Responder.byteChef("", "admin"))) {

                assertThat(
                    jobResumeFacade.resumeJobStreaming(
                        signedToken(jobId), kind.data, responder, streamedJobIds::add))
                            .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }

            assertThat(streamedJobIds).isEmpty();

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStreamingResumeByAPersonOfAnotherTenantIsRefused(Kind kind) {
            long jobId = saveStreamedRestrictedJob(kind);

            String signedToken = signedToken(jobId);

            List<Long> streamedJobIds = new ArrayList<>();

            JobResumeOutcome outcome = TenantContext.callWithTenantId(
                TENANT_ID, () -> jobResumeFacade.resumeJobStreaming(
                    signedToken, kind.data, Responder.byteChef("admin@localhost.com", "admin"), streamedJobIds::add));

            assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(streamedJobIds).isEmpty();

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStreamingResumeByAPersonOfAnotherTenantOnARequestWithoutAListRecordsNobody(Kind kind) {
            long jobId = saveJobWithoutAList(kind);

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

            String signedToken = signedToken(jobId);

            JobResumeOutcome outcome = TenantContext.callWithTenantId(
                TENANT_ID, () -> jobResumeFacade.resumeJobStreaming(
                    signedToken, kind.data, Responder.byteChef("admin@localhost.com", "admin"),
                    streamedJobId -> {}));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData(null));
        }

        @Test
        void testStreamingResumeOfAnApprovalWithAnUnreadableSuspendRecordsNobody() {
            long jobId = saveJobWithoutAList(Kind.APPROVAL);

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));
            putTaskMetadata(jobId, Map.of());

            assertThat(
                jobResumeFacade.resumeJobStreaming(
                    signedToken(jobId), Map.of("approved", true), Responder.byteChef("admin@localhost.com", "admin"),
                    streamedJobId -> {}))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testNoListBehavesAsBefore(Kind kind) {
            long unnamedJobId = saveJobWithoutAList(kind);

            assertThat(jobResumeFacade.resumeJob(signedToken(unnamedJobId), kind.data)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(unnamedJobId, kind.resumeData(null));

            applicationEvents.clear();

            long namedJobId = saveJobWithoutAList(kind);

            assertThat(jobResumeFacade.resumeJob(signedToken(namedJobId), kind.data, ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(namedJobId, kind.resumeData("@ana"));

            applicationEvents.clear();

            long identifiedJobId = saveJobWithoutAList(kind);

            assertThat(jobResumeFacade.resumeJob(signedToken(identifiedJobId), kind.data, BOB))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(identifiedJobId, kind.resumeData("@bob"));

            applicationEvents.clear();

            long jobIdWithoutConnections = saveJobWithoutAList(kind);

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken(jobIdWithoutConnections), kind.data, Responder.slack("U2", "@bob", Set.of())))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobIdWithoutConnections, kind.resumeData("@bob"));

            applicationEvents.clear();

            long streamedJobId = saveJobWithoutAList(kind);

            putJobMetadata(streamedJobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

            assertThat(jobResumeFacade.resumeJobStreaming(signedToken(streamedJobId), kind.data, jobId -> {}))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(streamedJobId, kind.resumeData(null));

            applicationEvents.clear();

            long namedStreamedJobId = saveJobWithoutAList(kind);

            putJobMetadata(namedStreamedJobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

            assertThat(
                jobResumeFacade.resumeJobStreaming(
                    signedToken(namedStreamedJobId), kind.data, Responder.byteChef("login@localhost.com", "login"),
                    jobId -> {}))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(namedStreamedJobId, kind.resumeData("login"));
        }

        @Test
        void testNoListAllowsTheOneClickApprovalLink() {
            long jobId = saveJobWithoutAList(Kind.APPROVAL);

            assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true))).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testNoListWithAMissingTaskIsGoneAsBefore(Kind kind) {
            long jobId = saveJobWithoutAList(kind);

            jdbcTemplate.update("DELETE FROM task_execution");

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, ANA)).isEqualTo(JobResumeOutcome.GONE);

            assertStillOpen(jobId);
        }

        @Test
        void testNoListWithATaskWithoutAStoredSuspendBehavesAsBefore() {
            long jobId = saveJobWithoutAList(Kind.APPROVAL);

            putTaskMetadata(jobId, Map.of());

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true));
        }

        @Test
        void testNoListWithoutASuspendedTaskIdBehavesAsBefore() {
            long jobId = saveJobWithoutAList(Kind.APPROVAL);

            removeStoredTaskExecutionId(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.OK);
        }

        @Test
        void testExpiryIsNotBlockedByTheList() {
            for (Kind kind : List.of(Kind.QUESTION, Kind.FORM)) {
                long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

                assertThat(jobResumeFacade.resumeExpiredJob(signedToken(jobId))).isEqualTo(JobResumeOutcome.OK);

                assertResumedWithTaskExecution(jobId, null);

                applicationEvents.clear();
            }

            long approvalJobId = saveRestrictedJob(Kind.APPROVAL, List.of(ANA_ENTRY));

            assertThat(jobResumeFacade.resumeExpiredJob(signedToken(approvalJobId)))
                .isEqualTo(JobResumeOutcome.JOB_FAILED);
            assertThat(getJobStatus(approvalJobId)).isEqualTo(Job.Status.FAILED);

            assertNothingResumed();
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testStopIsNotBlockedByTheList(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            assertThat(jobResumeFacade.cancelSuspendedJob(jobId)).isTrue();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STOPPED);

            assertNothingResumed();
        }

        @Test
        void testListAndRuleReviewerBothApply() {
            Map<String, Object> rule = Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true);

            long jobId = saveKindJob(
                Kind.APPROVAL, withRespondents(rule, List.of(ADMIN_ENTRY)), expiresInAnHour());

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true)))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.resumeJob(signedToken, Map.of("approved", true),
                Responder.byteChef("", "admin@localhost.com")))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken, Map.of("approved", true), Responder.byteChef("user@localhost.com", "user")))
                        .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken, Map.of("approved", true), Responder.byteChef("admin@localhost.com", null)))
                        .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);

            assertStillOpen(jobId);

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken, Map.of("approved", true),
                    Responder.byteChef("Admin@localhost.com", "admin@localhost.com")))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true, "approvedBy", "admin@localhost.com"));
        }

        @Test
        void testListDoesNotTurnAnApprovalIntoAQuestion() {
            long jobId = saveRestrictedJob(Kind.APPROVAL, List.of(ANA_ENTRY));

            String signedToken = signedToken(jobId);

            for (Responder responder : List.of(ANA, BOB)) {
                assertThat(jobResumeFacade.resumeJob(signedToken, Kind.QUESTION.data, responder))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);
                assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), responder))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);
                assertThat(
                    jobResumeFacade.resumeJobWithAnswers(signedToken, Map.of(), Map.of(0, "Both"), responder))
                        .isEqualTo(JobResumeOutcome.INVALID_ID);
                assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken, responder))
                    .isEqualTo(new QuestionTextFields(JobResumeOutcome.INVALID_ID, List.of()));
            }

            assertStillOpen(jobId);
        }

        @Test
        void testListDoesNotTurnAQuestionIntoAnApproval() {
            for (Kind kind : List.of(Kind.QUESTION, Kind.FORM)) {
                long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

                String signedToken = signedToken(jobId);

                assertThatThrownBy(() -> jobResumeFacade.resumeJob(signedToken, Map.of("approved", true), ANA))
                    .isInstanceOf(ApprovalInputException.class);
                assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);

                assertRefused(jobId, Map.of("approved", true), BOB);
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testMissingTaskIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            jdbcTemplate.update("DELETE FROM task_execution");

            assertRefused(jobId, kind.data, ANA);
            assertRefused(jobId, kind.data, BOB);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            if (kind == Kind.APPROVAL) {
                assertThat(jobResumeFacade.resumeApproval(signedApprovalToken(jobId, true)))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            } else {
                assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken(jobId), ANA))
                    .isEqualTo(new QuestionTextFields(JobResumeOutcome.NOT_ALLOWED, List.of()));
            }

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testTaskWithoutAReadableSuspendIsRefused(Kind kind) {
            for (Map<String, Object> taskMetadata : List.<Map<String, Object>>of(
                Map.of(), Map.of(MetadataConstants.SUSPEND, "corrupt"), Map.of(MetadataConstants.SUSPEND, Map.of()))) {

                long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

                putTaskMetadata(jobId, taskMetadata);

                assertRefused(jobId, kind.data, ANA);
            }

            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            removeStoredTaskExecutionId(jobId);

            assertRefused(jobId, kind.data, ANA);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testEmptyOrUnreadableListAllowsNobody(Kind kind) {
            List<Object> lists = new ArrayList<>(
                List.of(
                    List.of(), "U1", Map.of("place", "SLACK", "id", "U1"), List.of(Map.of()), List.of("U1"),
                    List.of(Map.of("place", "PAGER", "id", "U1")),
                    List.of(ANA_ENTRY, Map.of("place", "SLACK", "id", ""))));

            lists.add(null);

            for (Object list : lists) {
                long jobId = saveRestrictedJob(kind, list);

                assertRefused(jobId, kind.data, ANA);

                assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSecondSuspendOfTheStepUsesItsOwnList(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            String firstSignedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJob(firstSignedToken, kind.data, ANA)).isEqualTo(JobResumeOutcome.OK);

            applicationEvents.clear();

            suspendAgain(jobId, kind, kind.continueParameters(withRespondents(Map.of(), List.of(BOB_ENTRY))));

            assertThat(jobResumeFacade.resumeJob(firstSignedToken, kind.data, BOB)).isEqualTo(JobResumeOutcome.GONE);
            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, ANA))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertNothingResumed();

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, BOB)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData("@bob"));

            applicationEvents.clear();

            suspendAgain(jobId, kind, kind.continueParameters(Map.of()));

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data)).isEqualTo(JobResumeOutcome.OK);
        }

        @Test
        void testParallelBranchUsesTheListOfItsOwnSuspend() {
            long jobId = saveRestrictedJob(Kind.QUESTION, List.of(ANA_ENTRY));

            String activeToken = signedToken(jobId);

            JobResumeId queuedJobResumeId = JobResumeId.of(jobId);

            String queuedToken = approvalTokens.toSignedToken(queuedJobResumeId.toString(), Duration.ofHours(1));

            Suspend queuedSuspend = new Suspend(
                Kind.QUESTION.continueParameters(withRespondents(Map.of(), List.of(BOB_ENTRY))), expiresInAnHour());

            long queuedTaskExecutionId = saveTaskExecution(
                jobId, Map.of(), Map.of(MetadataConstants.SUSPEND, queuedSuspend), Map.of());

            taskStateFacade.save(queuedJobResumeId, queuedSuspend);

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.QUEUED_SUSPENDS,
                    List.of(
                        Map.of(
                            MetadataConstants.JOB_RESUME_ID, queuedJobResumeId.toString(),
                            MetadataConstants.TASK_EXECUTION_RESUME_ID, queuedTaskExecutionId))));

            assertThat(jobResumeFacade.resumeJob(activeToken, Kind.QUESTION.data, BOB))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.resumeJob(queuedToken, Kind.QUESTION.data, ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.resumeJob(queuedToken, Kind.QUESTION.data, BOB))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJob(activeToken, Kind.QUESTION.data, ANA)).isEqualTo(JobResumeOutcome.OK);

            applicationEvents.clear();

            putJobMetadata(
                jobId,
                Map.of(
                    MetadataConstants.JOB_RESUME_ID, queuedJobResumeId.toString(),
                    MetadataConstants.TASK_EXECUTION_RESUME_ID, queuedTaskExecutionId,
                    MetadataConstants.QUEUED_SUSPENDS, List.of()));
            setJobWaiting(jobId);

            assertThat(jobResumeFacade.resumeJob(queuedToken, Kind.QUESTION.data, ANA))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertNothingResumed();

            assertThat(jobResumeFacade.resumeJob(queuedToken, Kind.QUESTION.data, BOB)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Kind.QUESTION.resumeData("@bob"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSuspendInsideASubflowUsesTheListOfTheSubflowRun(Kind kind) {
            long subflowJobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));
            long parentJobId = saveSubflowWaitJob(subflowJobId);

            assertRefused(subflowJobId, kind.data, BOB);

            assertThat(jobResumeFacade.resumeJob(signedToken(subflowJobId), kind.data, ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(subflowJobId, kind.resumeData("@ana"));
            assertThat(getJobStatus(parentJobId)).isEqualTo(Job.Status.WAITING);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testExpiredRequestIsGoneForEveryone(Kind kind) {
            for (Responder responder : List.of(ANA, BOB)) {
                long jobId = saveKindJob(
                    kind, withRespondents(Map.of(), List.of(ANA_ENTRY)), Instant.now()
                        .minusSeconds(60));

                assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data, responder))
                    .isEqualTo(JobResumeOutcome.GONE);
            }

            assertNothingResumed();
        }

        @Test
        void testIndexedAnswersOfAnotherPersonAreRefused() {
            long jobId = saveRestrictedJob(Kind.QUESTION, List.of(ANA_ENTRY));

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), BOB))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.resumeJobWithAnswers(signedToken, Map.of(), Map.of(0, "Both"), BOB))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJobWithChoices(signedToken, Map.of(0, List.of(1)), ANA))
                .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Kind.QUESTION.resumeData("@ana"));
        }

        @Test
        void testReplyFromAPersonNotListedIsNotAllowed() {
            long jobId = saveRestrictedJob(Kind.QUESTION, List.of(ANA_ENTRY));

            String signedToken = signedToken(jobId);

            for (Responder responder : List.of(
                BOB, Responder.discord("U1", "@ana"), Responder.slack("U1", "@ana", Set.of(66L)))) {

                assertThat(jobResumeFacade.resumeJobWithReply(signedToken, "Both", responder))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJobWithReply(signedToken, "Both", ANA)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("reply", "Both", "answeredBy", "@ana"));
        }

        @Test
        void testSubmittedReplyKeyOfASignedInPersonIsDropped() {
            long jobId = saveRestrictedJob(Kind.QUESTION, List.of(ADMIN_ENTRY));

            String signedToken = signedToken(jobId);
            Responder responder = Responder.byteChef("admin@localhost.com", "admin");

            assertThatThrownBy(
                () -> jobResumeFacade.resumeRestrictedJob(signedToken, Map.of("reply", "forged"), responder))
                    .isInstanceOf(ApprovalInputException.class);

            assertStillOpen(jobId);

            assertThat(
                jobResumeFacade.resumeRestrictedJob(
                    signedToken, Map.of("question_0", "option_1", "reply", "forged"), responder))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Kind.QUESTION.resumeData("admin"));
        }

        @Test
        void testTextFieldsAreReadOnlyByAListedPerson() {
            for (Kind kind : List.of(Kind.QUESTION, Kind.FORM)) {
                long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

                String signedToken = signedToken(jobId);

                assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken, BOB))
                    .isEqualTo(new QuestionTextFields(JobResumeOutcome.NOT_ALLOWED, List.of()));
                assertThat(jobResumeFacade.fetchQuestionTextFields(signedToken, Responder.discord("U1", "@ana")))
                    .isEqualTo(new QuestionTextFields(JobResumeOutcome.NOT_ALLOWED, List.of()));
                assertThat(
                    jobResumeFacade.fetchQuestionTextFields(
                        signedToken, Responder.slack("U1", "@ana", Set.of(66L))))
                            .isEqualTo(new QuestionTextFields(JobResumeOutcome.NOT_ALLOWED, List.of()));

                QuestionTextFields questionTextFields = jobResumeFacade.fetchQuestionTextFields(signedToken, ANA);

                assertThat(questionTextFields.outcome()).isEqualTo(JobResumeOutcome.OK);
                assertThat(questionTextFields.textFields()).hasSize(1);
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testCheckTellsWhoMayAnswerAndChangesNothing(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            String signedToken = signedToken(jobId);
            Map<String, ?> jobMetadata = getJobMetadata(jobId);
            int jobVersion = getJobVersion(jobId);

            assertThat(jobResumeFacade.checkResponder(signedToken, ANA)).isEqualTo(JobResumeOutcome.OK);

            for (Responder responder : List.of(
                BOB, Responder.discord("U1", "@ana"), Responder.slack("", "@ana", Set.of(10L)),
                Responder.slack("U1", "@ana", Set.of(66L)))) {

                assertThat(jobResumeFacade.checkResponder(signedToken, responder))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }

            assertStillOpen(jobId);

            assertThat(getJobMetadata(jobId)).isEqualTo(jobMetadata);
            assertThat(getJobVersion(jobId)).isEqualTo(jobVersion);

            verify(jobService, never()).tryClaimResume(any());

            assertThat(jobResumeFacade.resumeJob(signedToken, kind.data, ANA)).isEqualTo(JobResumeOutcome.OK);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testCheckWithoutAListAllowsEverybody(Kind kind) {
            long jobId = saveJobWithoutAList(kind);

            for (Responder responder : List.of(ANA, BOB, Responder.discord("", null))) {
                assertThat(jobResumeFacade.checkResponder(signedToken(jobId), responder))
                    .isEqualTo(JobResumeOutcome.OK);
            }

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testCheckRefusesWhenTheTaskIsMissing(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            jdbcTemplate.update("DELETE FROM task_execution");

            assertThat(jobResumeFacade.checkResponder(signedToken(jobId), ANA))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testCheckNeedsTheSignedTokenOfTheCurrentSuspend(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ANA_ENTRY));

            String signedToken = signedToken(jobId);

            assertThat(jobResumeFacade.checkResponder(getStoredJobResumeId(jobId), ANA))
                .isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.checkResponder("not-a-token", ANA)).isEqualTo(JobResumeOutcome.INVALID_ID);

            assertThat(jobResumeFacade.resumeJob(signedToken, kind.data, ANA)).isEqualTo(JobResumeOutcome.OK);
            assertThat(jobResumeFacade.checkResponder(signedToken, ANA)).isEqualTo(JobResumeOutcome.GONE);

            suspendAgain(jobId, kind, kind.continueParameters(withRespondents(Map.of(), List.of(BOB_ENTRY))));

            assertThat(jobResumeFacade.checkResponder(signedToken, ANA)).isEqualTo(JobResumeOutcome.INVALID_ID);
            assertThat(jobResumeFacade.checkResponder(signedToken(jobId), ANA))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            assertThat(jobResumeFacade.checkResponder(signedToken(jobId), BOB)).isEqualTo(JobResumeOutcome.OK);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testCheckOfAnExpiredRequestSaysItIsGone(Kind kind) {
            Instant now = Instant.now();

            long jobId = saveKindJob(
                kind, withRespondents(Map.of(), List.of(ANA_ENTRY)), now.minusSeconds(60));

            assertThat(jobResumeFacade.checkResponder(signedToken(jobId), ANA)).isEqualTo(JobResumeOutcome.GONE);
            assertThat(jobResumeFacade.checkResponder(signedToken(jobId), BOB)).isEqualTo(JobResumeOutcome.GONE);

            assertStillOpen(jobId);
        }

        @Test
        void testRefusedAnswerIsNotLogged() {
            long jobId = saveRestrictedJob(Kind.FORM, List.of(ANA_ENTRY));

            ListAppender<ILoggingEvent> listAppender = attachJobResumeFacadeLogAppender();

            try {
                assertRefused(jobId, Map.of("reason", "the secret reason"), BOB);

                assertThat(listAppender.list)
                    .isNotEmpty()
                    .noneMatch(loggingEvent -> loggingEvent.getFormattedMessage()
                        .contains("secret"));
            } finally {
                detachJobResumeFacadeLogAppender(listAppender);
            }
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSignedInListedPersonIsAccepted(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY));

            assertThat(
                jobResumeFacade.resumeRestrictedJob(
                    signedToken(jobId), kind.data, Responder.byteChef("Admin@localhost.com", "admin")))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData("admin"));
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSignedInPersonNotOnTheListIsRefusedAndTheRequestStaysOpen(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY, ANA_ENTRY));

            for (Responder responder : List.of(
                Responder.byteChef("user@localhost.com", "admin@localhost.com"), Responder.byteChef("", "admin"),
                Responder.byteChef("U1", "@ana"))) {

                assertThat(jobResumeFacade.resumeRestrictedJob(signedToken(jobId), kind.data, responder))
                    .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
            }

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSignedInAnswerToARequestWithoutAListIsUnknown(Kind kind) {
            Responder admin = Responder.byteChef("admin@localhost.com", "admin@localhost.com");

            long expiredJobId = saveKindJob(
                kind, Map.of(), Instant.now()
                    .minusSeconds(60));

            assertThat(jobResumeFacade.resumeRestrictedJob(signedToken(expiredJobId), kind.data, admin))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(expiredJobId);

            long jobId = saveJobWithoutAList(kind);

            assertThat(jobResumeFacade.resumeRestrictedJob(signedToken(jobId), kind.data, admin))
                .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);

            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), kind.data)).isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, kind.resumeData(null));
        }

        @Test
        void testSignedInAnswerToAPlainSuspendIsUnknown() {
            long jobId = saveJob(Job.Status.WAITING, true, null);

            assertThat(
                jobResumeFacade.resumeRestrictedJob(
                    signedToken(jobId), Map.of(), Responder.byteChef("admin@localhost.com", "admin")))
                        .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSignedInAnswerNeedsTheSignedToken(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY));

            assertThat(
                jobResumeFacade.resumeRestrictedJob(
                    getStoredJobResumeId(jobId), kind.data, Responder.byteChef("admin@localhost.com", "admin")))
                        .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobId);
        }

        @ParameterizedTest
        @EnumSource(Kind.class)
        void testSignedInPersonOfAnotherTenantIsRefused(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY));

            String signedToken = signedToken(jobId);

            JobResumeOutcome outcome = TenantContext.callWithTenantId(
                TENANT_ID, () -> jobResumeFacade.resumeRestrictedJob(
                    signedToken, kind.data, Responder.byteChef("admin@localhost.com", "admin@localhost.com")));

            assertThat(outcome).isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);
        }

        @Test
        void testSignedInApprovalNeverCountsAsTheReviewerOfARule() {
            List<Map<String, Object>> respondents = List.of(
                ADMIN_ENTRY, Map.of("place", "BYTECHEF", "id", "starter@localhost.com"),
                Map.of("place", "BYTECHEF", "id", "user@localhost.com"));

            long jobId = saveKindJob(
                Kind.APPROVAL,
                withRespondents(Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true), respondents),
                expiresInAnHour());

            putJobMetadata(jobId, Map.of(MetadataConstants.RESTARTED_BY, "starter@localhost.com"));

            String signedToken = signedToken(jobId);

            for (String login : List.of("admin@localhost.com", "starter@localhost.com", "user@localhost.com")) {
                assertThat(
                    jobResumeFacade.resumeRestrictedJob(
                        signedToken, Map.of("approved", true, "approvedBy", login), Responder.byteChef(login, login)))
                            .isEqualTo(JobResumeOutcome.REVIEWER_REQUIRED);
            }

            assertStillOpen(jobId);

            assertThat(
                jobResumeFacade.resumeJob(
                    signedToken, Map.of("approved", true),
                    Responder.byteChef("admin@localhost.com", "admin@localhost.com")))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", true, "approvedBy", "admin@localhost.com"));
        }

        @Test
        void testSignedInListedPersonDiscardsARuleApproval() {
            long jobId = saveKindJob(
                Kind.APPROVAL,
                withRespondents(Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true), List.of(ADMIN_ENTRY)),
                expiresInAnHour());

            assertThat(
                jobResumeFacade.resumeRestrictedJob(
                    signedToken(jobId), Map.of("approved", false), Responder.byteChef("admin@localhost.com", "admin")))
                        .isEqualTo(JobResumeOutcome.OK);

            assertResumedWithTaskExecution(jobId, Map.of("approved", false, "approvedBy", "admin"));
        }

        @Test
        void testSignedInAnswerKeepsQuestionsAndApprovalsApart() {
            Responder admin = Responder.byteChef("admin@localhost.com", "admin");

            for (Kind kind : List.of(Kind.QUESTION, Kind.FORM)) {
                long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY));

                String signedToken = signedToken(jobId);

                assertThatThrownBy(
                    () -> jobResumeFacade.resumeRestrictedJob(signedToken, Map.of("approved", true), admin))
                        .isInstanceOf(ApprovalInputException.class);

                assertStillOpen(jobId);
            }

            long approvalJobId = saveRestrictedJob(Kind.APPROVAL, List.of(ADMIN_ENTRY));

            assertThat(
                jobResumeFacade.resumeRestrictedJob(signedToken(approvalJobId), Kind.QUESTION.data, admin))
                    .isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(approvalJobId);
        }

        private void assertRefused(long jobId, Map<String, Object> data, Responder responder) {
            assertThat(jobResumeFacade.resumeJob(signedToken(jobId), data, responder))
                .isEqualTo(JobResumeOutcome.NOT_ALLOWED);

            assertStillOpen(jobId);
        }

        private void assertStillOpen(long jobId) {
            assertThat(getConsumedJobResumeId(jobId)).isNull();
            assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.WAITING);

            assertNothingResumed();
        }

        private static Instant expiresInAnHour() {
            return Instant.now()
                .plus(Duration.ofHours(1));
        }

        private void putTaskMetadata(long jobId, Map<String, ?> metadata) {
            TaskExecution taskExecution = taskExecutionService.getTaskExecution(getStoredTaskExecutionId(jobId));

            taskExecution.setMetadata(metadata);

            taskExecutionService.update(taskExecution);
        }

        private void removeStoredTaskExecutionId(long jobId) {
            Map<String, Object> jobMetadata = new HashMap<>(getJobMetadata(jobId));

            jobMetadata.remove(MetadataConstants.TASK_EXECUTION_RESUME_ID);

            updateJobMetadata(jobId, jobMetadata);
        }

        private long saveJobWithoutASuspend(Kind kind, Map<String, ?> taskParameters) {
            long jobId = saveJob(Job.Status.WAITING, true, false, taskParameters, Map.of());

            putJobMetadata(jobId, kind.jobMetadata());

            return jobId;
        }

        private long saveJobWithoutAList(Kind kind) {
            return saveKindJob(kind, Map.of(), expiresInAnHour());
        }

        private long saveKindJob(Kind kind, Map<String, Object> additionalContinueParameters, Instant expiresAt) {
            Suspend suspend = new Suspend(kind.continueParameters(additionalContinueParameters), expiresAt);

            long jobId = saveJob(
                Job.Status.WAITING, true, false, Map.of(), Map.of(MetadataConstants.SUSPEND, suspend));

            putJobMetadata(jobId, kind.jobMetadata());

            taskStateFacade.save(JobResumeId.parse(getStoredJobResumeId(jobId)), suspend);

            return jobId;
        }

        private long saveRestrictedJob(Kind kind, Object respondents) {
            return saveKindJob(kind, withRespondents(Map.of(), respondents), expiresInAnHour());
        }

        private void setJobWaiting(long jobId) {
            Job job = jobService.getJob(jobId);

            job.setStatus(Job.Status.WAITING);

            jobService.update(job);
        }

        private String signedApprovalToken(long jobId, boolean approved) {
            ApprovalId approvalId = ApprovalId.of(jobId, approved);

            return approvalTokens.toSignedToken(approvalId.toString(), Duration.ofHours(1));
        }

        private String signedToken(long jobId) {
            return approvalTokens.toSignedToken(getStoredJobResumeId(jobId), Duration.ofHours(1));
        }

        private long saveStreamedRestrictedJob(Kind kind) {
            long jobId = saveRestrictedJob(kind, List.of(ADMIN_ENTRY));

            putJobMetadata(jobId, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

            return jobId;
        }

        private void suspendAgain(long jobId, Kind kind, Map<String, Object> continueParameters) {
            JobResumeId jobResumeId = JobResumeId.of(jobId);

            Suspend suspend = new Suspend(continueParameters, expiresInAnHour());

            putTaskMetadata(jobId, Map.of(MetadataConstants.SUSPEND, suspend));

            taskStateFacade.save(jobResumeId, suspend);

            putJobMetadata(jobId, kind.jobMetadata());
            putJobMetadata(jobId, Map.of(MetadataConstants.JOB_RESUME_ID, jobResumeId.toString()));
            setJobWaiting(jobId);
        }

        private static Map<String, Object> withRespondents(
            Map<String, Object> additionalContinueParameters, Object respondents) {

            Map<String, Object> continueParameters = new HashMap<>(additionalContinueParameters);

            continueParameters.put(MetadataConstants.RESPONDENT_CONNECTION_IDS, List.of(10L));
            continueParameters.put(MetadataConstants.RESPONDENTS, respondents);

            return continueParameters;
        }

        private enum Kind {

            APPROVAL(Map.of("approved", true), Map.of("approved", true), "approvedBy", Map.of("formTitle", "Approve")),
            FORM(
                Map.of("reason", "ok"), Map.of("reason", "ok"), "answeredBy",
                Map.of(
                    "inputs",
                    List.of(Map.of("fieldName", "reason", "fieldLabel", "Reason", "fieldType", 6, "required", true)),
                    "requestKind", "FORM")),
            QUESTION(
                Map.of("question_0", "option_1"), Map.of("question_0", "option_1", "question_0_other", ""),
                "answeredBy", Map.of("inputs", Question.INPUTS, "requestKind", "QUESTION"));

            private final String byKey;
            private final Map<String, Object> data;
            private final Map<String, Object> formParameters;
            private final Map<String, Object> resolvedData;

            Kind(
                Map<String, Object> data, Map<String, Object> resolvedData, String byKey,
                Map<String, Object> formParameters) {

                this.byKey = byKey;
                this.data = data;
                this.formParameters = formParameters;
                this.resolvedData = resolvedData;
            }

            private Map<String, Object> continueParameters(Map<String, Object> additionalContinueParameters) {
                Map<String, Object> continueParameters = new HashMap<>(additionalContinueParameters);

                continueParameters.put(
                    this == APPROVAL ? MetadataConstants.APPROVAL_RESUME : MetadataConstants.QUESTION_RESUME, true);
                continueParameters.put(MetadataConstants.APPROVAL_FORM_PARAMETERS, formParameters);

                return continueParameters;
            }

            private Map<String, Object> jobMetadata() {
                return Map.of(
                    MetadataConstants.APPROVAL_RESUME, this == APPROVAL, MetadataConstants.QUESTION_RESUME,
                    this != APPROVAL);
            }

            private Map<String, Object> resumeData(String displayName) {
                Map<String, Object> resumeData = new HashMap<>(resolvedData);

                if (displayName != null) {
                    resumeData.put(byKey, displayName);
                }

                if (this == FORM) {
                    resumeData.put("answered", true);
                }

                return resumeData;
            }
        }
    }

    @Nested
    class CardDecision {

        @ParameterizedTest
        @ValueSource(booleans = {
            true, false
        })
        void testDecisionNeverAnswersAQuestion(boolean approved) {
            JobResumeId jobResumeId = saveWaitingJob("QUESTION", "question_0", false);

            assertThatThrownBy(() -> decide(jobResumeId, approved)).isInstanceOf(ApprovalInputException.class);

            assertStillOpen(jobResumeId);
        }

        @ParameterizedTest
        @ValueSource(booleans = {
            true, false
        })
        void testDecisionNeverAnswersAForm(boolean approved) {
            JobResumeId requiredJobResumeId = saveWaitingJob("FORM", "reason", true);

            assertThatThrownBy(() -> decide(requiredJobResumeId, approved)).isInstanceOf(ApprovalInputException.class);

            assertStillOpen(requiredJobResumeId);

            JobResumeId optionalJobResumeId = saveWaitingJob("FORM", "reason", false);

            assertThat(decide(optionalJobResumeId, approved)).isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(optionalJobResumeId);
        }

        @Test
        void testDecisionNeverAnswersAFormWithAFieldNamedApproved() {
            JobResumeId jobResumeId = saveWaitingJob("FORM", "approved", false);

            assertThat(decide(jobResumeId, true)).isEqualTo(JobResumeOutcome.INVALID_ID);

            assertStillOpen(jobResumeId);
        }

        private void assertStillOpen(JobResumeId jobResumeId) {
            Job job = jobService.getJob(jobResumeId.getJobId());

            assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
            assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(jobResumeId.toString());
            assertThat(applicationEvents.stream(JobResumedEvent.class)).isEmpty();
            assertThat(applicationEvents.stream(ResumeJobEvent.class)).isEmpty();
        }

        private JobResumeOutcome decide(JobResumeId jobResumeId, boolean approved) {
            String signedToken = approvalTokens.toSignedToken(jobResumeId.toString(), Duration.ofHours(1));

            return jobResumeFacade.resumeJob(signedToken, Map.of("approved", approved), TEAMS_ANA);
        }

        private JobResumeId saveWaitingJob(String requestKind, String fieldName, boolean required) {
            Job job = new Job();

            job.setStatus(Job.Status.WAITING);
            job.setWorkflowId("workflow-1");

            job = jobRepository.save(job);

            long jobId = Validate.notNull(job.getId(), "id");
            Instant expiresAt = Instant.now()
                .plus(Duration.ofHours(1));

            JobResumeId jobResumeId = JobResumeId.of(jobId);

            job.setMetadata(
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, false, MetadataConstants.JOB_RESUME_ID, jobResumeId.toString(),
                    MetadataConstants.QUESTION_RESUME, true, MetadataConstants.TASK_EXECUTION_RESUME_ID,
                    saveSuspendedTaskExecution(jobId, expiresAt)));

            jobService.update(job);

            Map<String, Object> input = Map.of(
                "fieldName", fieldName, "fieldLabel", "Field", "fieldType", 6, "required", required);

            taskStateFacade.save(
                jobResumeId,
                new Suspend(
                    Map.of(
                        MetadataConstants.QUESTION_RESUME, true, MetadataConstants.APPROVAL_FORM_PARAMETERS,
                        Map.of("inputs", List.of(input), "requestKind", requestKind)),
                    expiresAt));

            return jobResumeId;
        }

        private long saveSuspendedTaskExecution(long jobId, Instant expiresAt) {
            TaskExecution taskExecution = TaskExecution.builder()
                .jobId(jobId)
                .metadata(Map.of(MetadataConstants.SUSPEND, Map.of("expiresAt", expiresAt.toEpochMilli())))
                .status(TaskExecution.Status.STARTED)
                .workflowTask(
                    new WorkflowTask(
                        Map.of("name", "form_1", "type", "form/v1/requestForm", "parameters", Map.of())))
                .build();

            taskExecution = taskExecutionService.create(taskExecution);

            return Validate.notNull(taskExecution.getId(), "id");
        }
    }

    private void assertNothingResumed() {
        assertThat(getResumeJobEvents()).isEmpty();
        assertThat(getJobResumedEvents()).isEmpty();
    }

    private void assertRestartRejected(long jobId, @Nullable Instant failedStartDate, Reason reason) {
        assertRestartRejected(jobResumeFacade, jobId, failedStartDate, reason);
    }

    private static void assertRestartRejected(
        JobResumeFacade restartingJobResumeFacade, long jobId, @Nullable Instant failedStartDate, Reason reason) {

        assertThatThrownBy(() -> restartingJobResumeFacade.restartFailedJob(jobId, failedStartDate))
            .isInstanceOfSatisfying(
                JobRestartRejectedException.class,
                exception -> assertThat(exception.getReason()).isEqualTo(reason));
    }

    private void assertResumedWithTaskExecution(long jobId, Map<String, ?> data) {
        List<ResumeJobEvent> resumeJobEvents = getResumeJobEvents();

        assertThat(resumeJobEvents).hasSize(1);

        ResumeJobEvent resumeJobEvent = resumeJobEvents.getFirst();

        assertThat(resumeJobEvent.getJobId()).isEqualTo(jobId);
        assertThat(resumeJobEvent.getTaskExecutionId()).isEqualTo(getStoredTaskExecutionId(jobId));
        assertThat(resumeJobEvent.getData()).isEqualTo(data);
        assertThat(resumeJobEvent.isStarted()).isTrue();
        assertThat(getJobStatus(jobId)).isEqualTo(Job.Status.STARTED);
    }

    private ObjectProvider<ApprovalTokens> approvalTokensProvider(ApprovalTokens providedApprovalTokens) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (providedApprovalTokens != null) {
            beanFactory.addBean("approvalTokens", providedApprovalTokens);
        }

        return beanFactory.getBeanProvider(ApprovalTokens.class);
    }

    /**
     * Commits {@code jobConsumer}'s change in a second transaction, between the read and the first save of the job.
     *
     * @return the number of times the job was saved through the job service from now on
     */
    private AtomicInteger changeJobBeforeItsFirstUpdate(long jobId, Consumer<Job> jobConsumer) {
        return runBeforeTheFirstJobUpdate(jobId, () -> updateStoredJob(jobId, jobConsumer));
    }

    private static ApprovalTokens createApprovalTokens(boolean required) {
        return new ApprovalTokensImpl(
            Clock.systemUTC(), SIGNING_SECRET, List.of(), Duration.ofHours(1), Duration.ofSeconds(30), required);
    }

    private JobResumeFacade createJobResumeFacade(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, TransactionOperations transactionOperations) {

        return createJobResumeFacade(
            approvalTokensProvider, jobFacade, jobService, transactionOperations, taskStateFacade);
    }

    private JobResumeFacade createJobResumeFacade(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, TransactionOperations transactionOperations,
        TaskStateFacade usedTaskStateFacade) {

        return createJobResumeFacade(
            approvalTokensProvider, jobFacade, jobService, transactionOperations, usedTaskStateFacade);
    }

    private JobResumeFacade createJobResumeFacade(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, JobFacade resumingJobFacade,
        JobService resumingJobService, TransactionOperations transactionOperations) {

        return createJobResumeFacade(
            approvalTokensProvider, resumingJobFacade, resumingJobService, transactionOperations, taskStateFacade);
    }

    private JobResumeFacade createJobResumeFacade(
        ObjectProvider<ApprovalTokens> approvalTokensProvider, JobFacade resumingJobFacade,
        JobService resumingJobService, TransactionOperations transactionOperations,
        TaskStateFacade usedTaskStateFacade) {

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("meterRegistry", meterRegistry);

        ObjectProvider<MeterRegistry> meterRegistryProvider = beanFactory.getBeanProvider(MeterRegistry.class);

        return new JobResumeFacadeImpl(
            applicationEventPublisher, approvalTokensProvider, resumingJobFacade, resumingJobService,
            meterRegistryProvider, transactionOperations, taskExecutionService, usedTaskStateFacade, tempFileStorage);
    }

    private static String encodeToken(String tenantId, long jobId, UUID uuid) {
        return EncodingUtils.base64EncodeToString(tenantId + ":" + jobId + ":" + uuid);
    }

    private String getConsumedJobResumeId(long jobId) {
        return (String) getJobMetadata(jobId).get(MetadataConstants.CONSUMED_JOB_RESUME_ID);
    }

    private static ListAppender<ILoggingEvent> attachJobResumeFacadeLogAppender() {
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        for (Class<?> loggerClass : List.of(
            JobResumeFacadeImpl.class, ResponderAccessResolver.class, VersionedWriteRetries.class)) {

            Logger logger = (Logger) LoggerFactory.getLogger(loggerClass);

            logger.addAppender(listAppender);
        }

        return listAppender;
    }

    private static void detachJobResumeFacadeLogAppender(ListAppender<ILoggingEvent> listAppender) {
        for (Class<?> loggerClass : List.of(
            JobResumeFacadeImpl.class, ResponderAccessResolver.class, VersionedWriteRetries.class)) {

            Logger logger = (Logger) LoggerFactory.getLogger(loggerClass);

            logger.detachAppender(listAppender);
        }

        listAppender.stop();
    }

    private static ILoggingEvent findLoggingEvent(ListAppender<ILoggingEvent> listAppender, String messagePart) {
        return listAppender.list.stream()
            .filter(loggingEvent -> {
                String formattedMessage = loggingEvent.getFormattedMessage();

                return formattedMessage.contains(messagePart);
            })
            .findFirst()
            .orElseThrow(() -> new AssertionError("No log message contains '" + messagePart + "'"));
    }

    private List<JobApprovalClosedEvent> getJobApprovalClosedEvents() {
        return applicationEvents.stream(JobApprovalClosedEvent.class)
            .toList();
    }

    private Map<String, ?> getJobMetadata(long jobId) {
        Job job = jobService.getJob(jobId);

        return job.getMetadata();
    }

    private Job.Status getJobStatus(long jobId) {
        Job job = jobService.getJob(jobId);

        return job.getStatus();
    }

    private List<Job.Status> getJobStatusApplicationEventStatuses() {
        return applicationEvents.stream(JobStatusApplicationEvent.class)
            .map(JobStatusApplicationEvent::getStatus)
            .toList();
    }

    private int getJobVersion(long jobId) {
        Integer version = jdbcTemplate.queryForObject("SELECT version FROM job WHERE id = ?", Integer.class, jobId);

        return Validate.notNull(version, "version");
    }

    private List<JobResumedEvent> getJobResumedEvents() {
        return applicationEvents.stream(JobResumedEvent.class)
            .toList();
    }

    private List<ResumeJobEvent> getResumeJobEvents() {
        return applicationEvents.stream(ResumeJobEvent.class)
            .toList();
    }

    private String getStoredJobResumeId(long jobId) {
        return (String) getJobMetadata(jobId).get(MetadataConstants.JOB_RESUME_ID);
    }

    private Instant getStoredStartDate(long jobId) {
        Job job = jobService.getJob(jobId);

        return job.getStartDate();
    }

    private Long getStoredTaskExecutionId(long jobId) {
        Number taskExecutionId = (Number) getJobMetadata(jobId).get(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        return taskExecutionId == null ? null : taskExecutionId.longValue();
    }

    private TaskExecution.Status getStoredTaskExecutionStatus(long jobId) {
        long taskExecutionId = Validate.notNull(getStoredTaskExecutionId(jobId), "taskExecutionId");

        TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        return taskExecution.getStatus();
    }

    private void putJobMetadata(long jobId, Map<String, ?> additionalMetadata) {
        Map<String, Object> metadata = new HashMap<>(getJobMetadata(jobId));

        metadata.putAll(additionalMetadata);

        updateJobMetadata(jobId, metadata);
    }

    private long saveApprovalJob(Map<String, ?> taskParameters, Map<String, ?> taskMetadata) {
        long jobId = saveJob(Job.Status.WAITING, true, null, taskParameters, taskMetadata);

        putJobMetadata(jobId, Map.of(MetadataConstants.APPROVAL_RESUME, true));

        return jobId;
    }

    /**
     * Commits a complete later attempt of the job, as another request would.
     */
    private void restartAndFailAgain(long jobId) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(transactionStatus -> jobService.restartToStatusStarted(jobId));

        updateStoredJob(jobId, job -> job.setStatus(Job.Status.FAILED));
    }

    /**
     * Runs {@code runnable} in the transaction of the first save of the job, before the save.
     *
     * @return the number of times the job was saved through the job service from now on
     */
    private AtomicInteger runBeforeTheFirstJobUpdate(long jobId, Runnable runnable) {
        AtomicInteger updateCount = new AtomicInteger();

        doAnswer(invocation -> {
            if (updateCount.incrementAndGet() == 1) {
                runnable.run();
            }

            return invocation.callRealMethod();
        }).when(jobService)
            .update(argThat(job -> job != null && Objects.equals(job.getId(), jobId)));

        return updateCount;
    }

    private long saveFailedJob() {
        long jobId = saveJob(Job.Status.FAILED, false, null);

        updateStoredJob(jobId, job -> {
            job.setCurrentTask(FAILED_JOB_CURRENT_TASK);
            job.setError(new ExecutionError(FAILED_JOB_ERROR_MESSAGE, List.of()));
            job.setStartDate(Instant.parse("2026-01-01T10:00:00.123456Z"));
        });

        return jobId;
    }

    private List<Long> getStopJobEventJobIds() {
        return applicationEvents.stream(StopJobEvent.class)
            .map(StopJobEvent::getJobId)
            .toList();
    }

    private long saveStoppedJobWithAnOpenSuspend() {
        long jobId = saveJob(Job.Status.STARTED, true, null);

        Job job = jobService.getJob(jobId);

        job.setStatus(Job.Status.STOPPED);

        jobService.update(job);

        return jobId;
    }

    private long saveSubflowWaitJob(Long subflowJobId) {
        long jobId = saveJob(Job.Status.WAITING, true, null);

        putJobMetadata(jobId, Map.of(MetadataConstants.SUBFLOW_RESUME, true));

        if (subflowJobId != null) {
            Job job = jobService.getJob(jobId);

            JobSuspends.setSubflowJob(job, subflowJobId);

            jobService.update(job);
        }

        return jobId;
    }

    private long saveSubflowBatchWaitJob(Long doneChildJobId, List<Long> runningChildJobIds) {
        long jobId = saveSubflowWaitJob(null);

        Job job = jobService.getJob(jobId);

        List<String> requestIds = new ArrayList<>();

        requestIds.add("request-done");

        for (int index = 0; index < runningChildJobIds.size(); index++) {
            requestIds.add("request-" + index);
        }

        SubflowBatch subflowBatch = SubflowBatch.pending(getStoredJobResumeId(jobId), requestIds)
            .withDone(
                "request-done", doneChildJobId, doneChildJobId == null ? null : Job.Status.COMPLETED,
                doneChildJobId == null ? "Error: could not start sub-workflow 'missing'" : null);

        for (int index = 0; index < runningChildJobIds.size(); index++) {
            subflowBatch = subflowBatch.withChildJobId("request-" + index, runningChildJobIds.get(index));
        }

        subflowBatch.writeTo(job);

        jobService.update(job);

        return jobId;
    }

    private long saveJob(Job.Status status, boolean storeJobResumeId, Boolean streamingResume) {
        return saveJob(status, storeJobResumeId, streamingResume, Map.of(), Map.of());
    }

    private long saveJob(
        Job.Status status, boolean storeJobResumeId, Boolean streamingResume, Map<String, ?> taskParameters,
        Map<String, ?> taskMetadata) {

        return saveJob(status, storeJobResumeId, streamingResume, taskParameters, taskMetadata, Map.of());
    }

    private long saveJob(
        Job.Status status, boolean storeJobResumeId, Boolean streamingResume, Map<String, ?> taskParameters,
        Map<String, ?> taskMetadata, Map<String, ?> taskExtensions) {

        Job job = new Job();

        job.setStatus(status);
        job.setWorkflowId("workflow-1");

        job = jobRepository.save(job);

        long jobId = Validate.notNull(job.getId(), "id");

        Map<String, Object> metadata = new HashMap<>();

        if (storeJobResumeId) {
            metadata.put(
                MetadataConstants.JOB_RESUME_ID, JobResumeId.of(jobId)
                    .toString());
            metadata.put(
                MetadataConstants.TASK_EXECUTION_RESUME_ID,
                saveTaskExecution(jobId, taskParameters, taskMetadata, taskExtensions));
        }

        if (streamingResume != null) {
            metadata.put(MetadataConstants.STREAMING_RESUME, streamingResume);
        }

        updateJobMetadata(jobId, metadata);

        return jobId;
    }

    private long saveTaskExecution(
        long jobId, Map<String, ?> parameters, Map<String, ?> metadata, Map<String, ?> extensions) {

        Map<String, Object> workflowTaskMap = new HashMap<>(extensions);

        workflowTaskMap.put("name", "approval_1");
        workflowTaskMap.put("type", "approval/v1/requestApproval");
        workflowTaskMap.put("parameters", parameters);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .metadata(metadata)
            .status(TaskExecution.Status.STARTED)
            .workflowTask(new WorkflowTask(workflowTaskMap))
            .build();

        taskExecution = taskExecutionService.create(taskExecution);

        return Validate.notNull(taskExecution.getId(), "id");
    }

    private static String tamperSignature(String signedToken) {
        int signatureStart = signedToken.lastIndexOf('.') + 1;
        char replacement = signedToken.charAt(signatureStart) == 'A' ? 'B' : 'A';

        return signedToken.substring(0, signatureStart) + replacement + signedToken.substring(signatureStart + 1);
    }

    private TransactionOperations tenantRecordingTransactionOperations(List<String> transactionTenantIds) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        return new TransactionOperations() {

            @Override
            public <T> T execute(TransactionCallback<T> transactionCallback) {
                transactionTenantIds.add(TenantContext.getCurrentTenantId());

                return transactionTemplate.execute(transactionCallback);
            }
        };
    }

    private void updateJobMetadata(long jobId, Map<String, ?> metadata) {
        Job job = jobService.getJob(jobId);

        job.setMetadata(metadata);

        jobService.update(job);
    }

    private void updateStoredJob(long jobId, Consumer<Job> jobConsumer) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            Job job = jobRepository.findById(jobId)
                .orElseThrow();

            jobConsumer.accept(job);

            jobRepository.save(job);
        });
    }

    private static String createSigningSecret() {
        byte[] secretBytes = new byte[32];

        SECURE_RANDOM.nextBytes(secretBytes);

        return EncodingUtils.base64EncodeToString(secretBytes);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class JobServiceTestConfiguration {

        @Bean
        JobService jobService(JobRepository jobRepository) {
            return new JobServiceImpl(jobRepository);
        }

        @Bean
        DeliveredResumeJobEventRecorder deliveredResumeJobEventRecorder() {
            return new DeliveredResumeJobEventRecorder();
        }
    }

    /**
     * Records only events of committed transactions, while {@link ApplicationEvents} also records rolled back ones.
     */
    static class DeliveredResumeJobEventRecorder {

        private final List<Long> jobIds = new CopyOnWriteArrayList<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onResumeJobEvent(ResumeJobEvent resumeJobEvent) {
            jobIds.add(resumeJobEvent.getJobId());
        }

        void clear() {
            jobIds.clear();
        }

        List<Long> getJobIds() {
            return List.copyOf(jobIds);
        }
    }
}
