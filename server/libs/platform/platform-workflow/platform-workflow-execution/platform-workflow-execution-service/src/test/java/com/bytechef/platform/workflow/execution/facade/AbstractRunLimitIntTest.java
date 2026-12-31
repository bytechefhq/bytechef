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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.config.RunLimitIntTestConfiguration.MutablePlanLimitsProvider;
import com.bytechef.platform.workflow.execution.config.RunLimitIntTestConfiguration.StartedJobRecorder;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.tenant.TenantContext;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
abstract class AbstractRunLimitIntTest {

    private static final long PRINCIPAL_ID = 7L;
    private static final Duration STALE_EXECUTION_AFTER = Duration.ofHours(25);
    private static final String WORKFLOW_ID = "wf-99";

    @MockitoBean
    private ContextService contextService;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private JobService jobService;

    @Autowired
    private MutablePlanLimitsProvider planLimitsProvider;

    @Autowired
    private PrincipalJobFacade principalJobFacade;

    @Autowired
    private StartedJobRecorder startedJobRecorder;

    @MockitoBean
    private TaskExecutionService taskExecutionService;

    @MockitoBean
    private TaskFileStorage taskFileStorage;

    private String tenantId;

    @MockitoBean
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        UUID uuid = UUID.randomUUID();

        String uuidString = uuid.toString();

        tenantId = uuidString.replace("-", "");

        Workflow workflow = mock(Workflow.class);

        when(workflow.getId()).thenReturn(WORKFLOW_ID);
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);
    }

    @AfterEach
    void afterEach() {
        planLimitsProvider.setPlanLimits(PlanLimits.UNLIMITED);
        startedJobRecorder.clear();

        jdbcTemplate.update("DELETE FROM principal_job");
        jdbcTemplate.update("UPDATE job SET parent_task_execution_id = NULL");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");
    }

    @Test
    @Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testParallelStartsCreateExactlyTheAllowedNumberOfJobs() throws Exception {
        limitConcurrentRuns(3);

        int refusedCount = countRefusedParallelStarts(
            12, () -> createJob(JobStartSource.CALLER));

        assertThat(refusedCount).isEqualTo(9);
        assertThat(countJobs()).isEqualTo(3);
        assertThat(startedJobRecorder.getStartedJobIds()).hasSize(3);
    }

    @Test
    @Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testParallelSyncStartsCreateExactlyTheAllowedNumberOfJobs() throws Exception {
        limitConcurrentRuns(3);

        int refusedCount = countRefusedParallelStarts(12, () -> createSyncJob(JobStartSource.REQUEST));

        assertThat(refusedCount).isEqualTo(9);
        assertThat(countJobs()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(Job.Status.class)
    void testOnlyCreatedAndStartedJobsKeepAPlace(Job.Status status) {
        limitConcurrentRuns(1);

        long jobId = createJob(JobStartSource.CALLER);

        jdbcTemplate.update("UPDATE job SET status = ? WHERE id = ?", status.ordinal(), jobId);

        if (status == Job.Status.CREATED || status == Job.Status.STARTED) {
            assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
            assertConcurrentRunRefused(() -> createSyncJob(JobStartSource.REQUEST));

            assertThat(countJobs()).isEqualTo(1);
        } else {
            assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
        }
    }

    @Test
    void testAJobWithoutProgressFreesItsPlace() {
        limitConcurrentRuns(1);

        long jobId = createJob(JobStartSource.CALLER);

        setStatus(jobId, Job.Status.STARTED);
        setLastModifiedDate(jobId, STALE_EXECUTION_AFTER.minusMinutes(10));

        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));

        setLastModifiedDate(jobId, STALE_EXECUTION_AFTER.plusMinutes(10));

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testAJobThatNeverStartedFreesItsPlaceSoon() {
        limitConcurrentRuns(1);

        when(taskFileStorage.storeContextValue(anyLong(), any(), any()))
            .thenThrow(new IllegalStateException("The storage is not available"))
            .thenReturn(null);

        assertThatThrownBy(() -> createJob(JobStartSource.CALLER)).hasMessageContaining("storage");
        assertThat(countJobs()).isEqualTo(1);

        long jobId = getLastJobId();

        setLastModifiedDate(jobId, Duration.ofMinutes(10));

        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));

        setLastModifiedDate(jobId, Duration.ofMinutes(20));

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testARunThatResumesAfterALongWaitTakesAPlace() {
        limitConcurrentRuns(1);

        long jobId = createJob(JobStartSource.CALLER);

        setStatus(jobId, Job.Status.WAITING);
        setLastModifiedDate(jobId, Duration.ofDays(30));

        assertThat(jobService.tryClaimResume(jobService.getJob(jobId))).isTrue();

        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
    }

    @Test
    void testASavedRunTakesAPlaceAgain() {
        limitConcurrentRuns(1);

        long jobId = createJob(JobStartSource.CALLER);

        setStatus(jobId, Job.Status.STARTED);
        setLastModifiedDate(jobId, STALE_EXECUTION_AFTER.plusMinutes(10));

        jobService.update(jobService.getJob(jobId));

        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
    }

    @Test
    void testAConcurrentRunRefusalDoesNotUseTheRunRate() {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, 2, null, 1, null, 1, STALE_EXECUTION_AFTER));

        long jobId = createJob(JobStartSource.CALLER);

        for (int i = 0; i < 3; i++) {
            assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
            assertConcurrentRunRefused(() -> createSyncJob(JobStartSource.CALLER));
        }

        setStatus(jobId, Job.Status.COMPLETED);

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testLaterItemsOfARequestAreNeitherCountedPerMinuteNorRefused() {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, 1, null, 1, null, 1, STALE_EXECUTION_AFTER));

        createSyncJob(JobStartSource.REQUEST);

        for (int i = 0; i < 3; i++) {
            createSyncJob(JobStartSource.REQUEST_ITEM);
        }

        assertThat(countJobs()).isEqualTo(4);

        jdbcTemplate.update("UPDATE job SET status = ?", Job.Status.COMPLETED.ordinal());

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testASubflowRunsUnderAParentThatHoldsTheOnlyPlace() {
        limitConcurrentRuns(1);

        long parentJobId = createJob(JobStartSource.CALLER);

        long taskExecutionId = insertTaskExecution(parentJobId);

        JobParametersDTO childJobParametersDTO = new JobParametersDTO(WORKFLOW_ID, taskExecutionId, Map.of());

        for (JobStartSource jobStartSource : JobStartSource.values()) {
            principalJobFacade.createJob(
                childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource);
            principalJobFacade.createSyncJob(
                childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource);
        }

        principalJobFacade.createJob(childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION);
        principalJobFacade.createSyncJob(childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION);
        principalJobFacade.createChildJob(parentJobId, childJobParametersDTO, PlatformType.AUTOMATION);

        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
    }

    @Test
    void testRunningSubflowsDoNotTakeAPlace() {
        limitConcurrentRuns(1);

        long parentJobId = createJob(JobStartSource.CALLER);

        principalJobFacade.createChildJob(
            parentJobId, new JobParametersDTO(WORKFLOW_ID, insertTaskExecution(parentJobId), Map.of()),
            PlatformType.AUTOMATION);

        jdbcTemplate.update(
            "UPDATE job SET status = ? WHERE id = ?", Job.Status.COMPLETED.ordinal(), parentJobId);

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testSubflowsAreNotCountedPerMinute() {
        limitRunsPerMinute(2);

        long parentJobId = createJob(JobStartSource.TRIGGER);

        JobParametersDTO childJobParametersDTO = new JobParametersDTO(
            WORKFLOW_ID, insertTaskExecution(parentJobId), Map.of());

        for (JobStartSource jobStartSource : JobStartSource.values()) {
            callWithTenantId(
                () -> principalJobFacade.createJob(
                    childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource));
            callWithTenantId(
                () -> principalJobFacade.createSyncJob(
                    childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource));
        }

        callWithTenantId(
            () -> principalJobFacade.createJob(childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION));
        callWithTenantId(
            () -> principalJobFacade.createChildJob(parentJobId, childJobParametersDTO, PlatformType.AUTOMATION));
        callWithTenantId(
            () -> principalJobFacade.createJobWithoutStarting(
                childJobParametersDTO, PRINCIPAL_ID, PlatformType.AUTOMATION, jobId -> {}));

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
        assertRunRateRefused(() -> createJob(JobStartSource.CALLER));
    }

    @Test
    void testTriggerRunsCountTowardsBothLimitsAndAreNeverRefused() {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, 2, null, 2, null, 1, STALE_EXECUTION_AFTER));

        for (int i = 0; i < 5; i++) {
            callWithTenantId(
                () -> principalJobFacade.createJob(newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION));
        }

        assertThat(countJobs()).isEqualTo(5);
        assertThat(startedJobRecorder.getStartedJobIds()).hasSize(5);

        assertRunRateRefused(() -> createJob(JobStartSource.AGENT));
        assertConcurrentRunRefused(() -> createJob(JobStartSource.CALLER));
        assertConcurrentRunRefused(() -> createSyncJob(JobStartSource.REQUEST));

        assertThat(countJobs()).isEqualTo(5);
    }

    @Test
    void testJobsCreatedWithoutStartingCountAndAreNeverRefused() {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, 1, null, 1, null, 1, STALE_EXECUTION_AFTER));

        for (int i = 0; i < 3; i++) {
            callWithTenantId(
                () -> principalJobFacade.createJobWithoutStarting(
                    newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION, jobId -> {}));
        }

        assertThat(countJobs()).isEqualTo(3);

        assertRunRateRefused(() -> createJob(JobStartSource.AGENT));
        assertConcurrentRunRefused(() -> createSyncJob(JobStartSource.REQUEST));
    }

    @Test
    void testAgentRunsAreRefusedPerMinuteButNotForConcurrency() {
        limitConcurrentRuns(1);

        long referenceJobId = createJob(JobStartSource.CALLER);

        Callable<Long> linkedJobCallable = () -> principalJobFacade.createPrincipalLinkedJob(
            referenceJobId, newJobParameters(), PlatformType.AUTOMATION);

        callWithTenantId(linkedJobCallable);
        callWithTenantId(
            () -> principalJobFacade.createPrincipalLinkedJob(
                newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION));

        assertThat(countJobs()).isEqualTo(3);

        limitRunsPerMinute(1);

        createJob(JobStartSource.TRIGGER);

        assertRunRateRefused(() -> callWithTenantIdUnwrapped(linkedJobCallable));
        assertRunRateRefused(() -> createSyncJob(JobStartSource.AGENT));

        assertThat(countJobs()).isEqualTo(4);
        assertThat(startedJobRecorder.getStartedJobIds()).hasSize(4);
    }

    @Test
    void testRequestRunsAreNotCountedPerMinute() {
        limitRunsPerMinute(1);

        for (int i = 0; i < 3; i++) {
            createJob(JobStartSource.REQUEST);
            createSyncJob(JobStartSource.REQUEST);
        }

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
        assertRunRateRefused(() -> createJob(JobStartSource.CALLER));

        assertThat(countJobs()).isEqualTo(7);
    }

    @Test
    void testTheRunRateIsCountedPerTenant() {
        limitRunsPerMinute(1);

        createJob(JobStartSource.CALLER);

        assertRunRateRefused(() -> createJob(JobStartSource.CALLER));

        tenantId = "other" + tenantId;

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testFailedRunRecordsAreNeitherCountedPerMinuteNorRefused() {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, 1, null, 1, null, 1, STALE_EXECUTION_AFTER));

        for (int i = 0; i < 3; i++) {
            Job job = callWithTenantId(
                () -> principalJobFacade.createSyncJob(newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION));

            jdbcTemplate.update("UPDATE job SET status = ? WHERE id = ?", Job.Status.FAILED.ordinal(), job.getId());
        }

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    @Test
    void testJobsWithoutAPrincipalDoNotTakeAPlace() {
        limitConcurrentRuns(1);

        jobService.create(newJobParameters(), workflowService.getWorkflow(WORKFLOW_ID));

        assertThatCode(() -> createJob(JobStartSource.CALLER)).doesNotThrowAnyException();
    }

    private void assertConcurrentRunRefused(Callable<?> callable) {
        assertThatThrownBy(callable::call).isInstanceOfSatisfying(
            RunLimitExceededException.class,
            runLimitExceededException -> assertThat(runLimitExceededException.getRetryAfter()).isNull());
    }

    private void assertRunRateRefused(Callable<?> callable) {
        assertThatThrownBy(callable::call).isInstanceOfSatisfying(
            RunLimitExceededException.class,
            runLimitExceededException -> assertThat(runLimitExceededException.getRetryAfter()).isPositive());
    }

    private <V> V callWithTenantId(Callable<V> callable) {
        return TenantContext.callWithTenantId(tenantId, callable);
    }

    private <V> V callWithTenantIdUnwrapped(Callable<V> callable) {
        try {
            return callWithTenantId(callable);
        } catch (RuntimeException runtimeException) {
            if (runtimeException.getCause() instanceof RunLimitExceededException runLimitExceededException) {
                throw runLimitExceededException;
            }

            throw runtimeException;
        }
    }

    private long countJobs() {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM job", Long.class));
    }

    private int countRefusedParallelStarts(int startCount, Callable<?> callable) throws InterruptedException {
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        int refusedCount = 0;

        try (ExecutorService executorService = Executors.newFixedThreadPool(startCount)) {
            for (int i = 0; i < startCount; i++) {
                futures.add(executorService.submit(() -> {
                    assertThat(startLatch.await(30, TimeUnit.SECONDS)).isTrue();

                    return callable.call();
                }));
            }

            startLatch.countDown();

            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException executionException) {
                    assertThat(executionException).hasCauseInstanceOf(RunLimitExceededException.class);

                    refusedCount++;
                }
            }
        }

        return refusedCount;
    }

    private long createJob(JobStartSource jobStartSource) {
        return callWithTenantIdUnwrapped(
            () -> principalJobFacade.createJob(
                newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource));
    }

    private Job createSyncJob(JobStartSource jobStartSource) {
        return callWithTenantIdUnwrapped(
            () -> principalJobFacade.createSyncJob(
                newJobParameters(), PRINCIPAL_ID, PlatformType.AUTOMATION, jobStartSource));
    }

    private long getLastJobId() {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT MAX(id) FROM job", Long.class));
    }

    private long insertTaskExecution(long jobId) {
        jdbcTemplate.update(
            """
                INSERT INTO task_execution (
                    job_id, status, progress, priority, max_retries, retry_attempts, retry_delay, retry_delay_factor,
                    execution_time, workflow_task, task_number, created_date, created_by, last_modified_date,
                    last_modified_by
                ) VALUES (?, 1, 0, 0, 0, 0, '1s', 2, 0, '{}', 0, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test')
                """,
            jobId);

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT MAX(id) FROM task_execution WHERE job_id = ?", Long.class, jobId));
    }

    private void limitConcurrentRuns(int maxConcurrentExecutions) {
        planLimitsProvider.setPlanLimits(
            new PlanLimits(null, null, null, maxConcurrentExecutions, null, 1, STALE_EXECUTION_AFTER));
    }

    private void limitRunsPerMinute(int asyncRequestsPerMinute) {
        planLimitsProvider.setPlanLimits(new PlanLimits(null, asyncRequestsPerMinute, null, null, null, 1, null));
    }

    private static JobParametersDTO newJobParameters() {
        return new JobParametersDTO(WORKFLOW_ID, Map.of(), Map.of());
    }

    private void setStatus(long jobId, Job.Status status) {
        jdbcTemplate.update("UPDATE job SET status = ? WHERE id = ?", status.ordinal(), jobId);
    }

    private void setLastModifiedDate(long jobId, Duration age) {
        Instant now = Instant.now();

        jdbcTemplate.update(
            "UPDATE job SET last_modified_date = ? WHERE id = ?", Timestamp.from(now.minus(age)), jobId);
    }
}
