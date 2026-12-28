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

package com.bytechef.atlas.execution.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.config.AtlasExecutionServiceIntTestConfiguration;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.error.ExecutionError;
import com.bytechef.test.util.PostgreSQLLockUtils;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AtlasExecutionServiceIntTestConfiguration.class)
public class JobServiceIntTest {

    private static final Instant ORIGINAL_START_DATE = Instant.parse("2026-09-07T18:47:00Z");
    private static final String UUID_PATTERN = "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Test
    public void testCreateGivesEveryJobItsOwnRandomIdempotencySeed() {
        Job firstJob = getPersistedJob(createJob(new JobParametersDTO("demo:1234")));
        Job secondJob = getPersistedJob(createJob(new JobParametersDTO("demo:1234")));

        assertThat(firstJob.getIdempotencySeed()).matches(UUID_PATTERN);
        assertThat(secondJob.getIdempotencySeed()).matches(UUID_PATTERN);
        assertThat(firstJob.getIdempotencySeed()).isNotEqualTo(secondJob.getIdempotencySeed());
    }

    @Test
    public void testCreateStoresThePassedIdempotencySeed() {
        JobParametersDTO jobParametersDTO = new JobParametersDTO("demo:1234");

        Job job = createJob(jobParametersDTO.withIdempotencySeed("0123456789abcdef0123456789abcdef"));

        assertThat(job.getIdempotencySeed()).isEqualTo("0123456789abcdef0123456789abcdef");
        assertThat(getPersistedJob(job).getIdempotencySeed()).isEqualTo("0123456789abcdef0123456789abcdef");
    }

    @Test
    public void testUpdateNeverChangesTheStoredIdempotencySeed() {
        Job job = createJob(new JobParametersDTO("demo:1234"));

        String idempotencySeed = job.getIdempotencySeed();

        job.setIdempotencySeed(null);
        job.setLabel("Changed");

        jobService.update(job);

        Job persistedJob = getPersistedJob(job);

        assertThat(persistedJob.getLabel()).isEqualTo("Changed");
        assertThat(persistedJob.getIdempotencySeed())
            .isNotNull()
            .isEqualTo(idempotencySeed);
    }

    @Test
    public void testGetChildJobsLooksUpJobsByParentTaskExecutionIds() {
        Job parentJob = jobRepository.save(newJob(Job.Status.STARTED));

        long parentJobId = Validate.notNull(parentJob.getId(), "id");

        long firstTaskExecutionId = saveTaskExecution(parentJobId);
        long secondTaskExecutionId = saveTaskExecution(parentJobId);
        long unrelatedTaskExecutionId = saveTaskExecution(parentJobId);

        long firstChildJobId = saveChildJob(firstTaskExecutionId);
        long secondChildJobId = saveChildJob(secondTaskExecutionId);

        saveChildJob(unrelatedTaskExecutionId);

        List<Job> childJobs = jobService.getChildJobs(List.of(firstTaskExecutionId, secondTaskExecutionId));

        assertThat(childJobs)
            .extracting(Job::getId)
            .containsExactlyInAnyOrder(firstChildJobId, secondChildJobId);
        assertThat(childJobs)
            .extracting(Job::getParentTaskExecutionId)
            .containsExactlyInAnyOrder(firstTaskExecutionId, secondTaskExecutionId);
    }

    @Test
    public void testRestartToStatusStartedRestartsFailedJobFromCurrentTask() {
        long jobId = saveRestartableJob(Job.Status.FAILED);

        Job failedJob = jobRepository.findById(jobId)
            .orElseThrow();

        failedJob.setError(new ExecutionError("The pending approval expired", List.of()));

        jobRepository.save(failedJob);

        Job restartedJob = jobService.restartToStatusStarted(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(persistedJob.getCurrentTask()).isEqualTo(2);
        assertThat(persistedJob.getEndDate()).isNull();
        assertThat(persistedJob.getError()).isNull();
        assertThat(persistedJob.getStartDate()).isAfter(ORIGINAL_START_DATE);
    }

    @Test
    public void testRestartToStatusStartedForgetsTheSuspendsOfAFailedJob() {
        long jobId = saveRestartableJob(Job.Status.FAILED);

        saveSuspends(jobId);

        jobService.restartToStatusStarted(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getMetadata()).containsOnlyKeys("type");
    }

    @Test
    public void testRestartToStatusStartedForgetsTheSuspendsOfAStoppedJob() {
        long jobId = saveRestartableJob(Job.Status.STOPPED);

        saveSuspends(jobId);

        jobService.restartToStatusStarted(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getMetadata()).containsOnlyKeys("type");
    }

    @Test
    public void testRestartToStatusStartedContinuesStoppedJob() {
        long jobId = saveRestartableJob(Job.Status.STOPPED);

        Job restartedJob = jobService.restartToStatusStarted(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(persistedJob.getEndDate()).isNull();
        assertThat(persistedJob.getStartDate()).isEqualTo(ORIGINAL_START_DATE);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "CREATED", "STARTED", "WAITING"
    })
    public void testRestartToStatusStartedRejectsAJobThatIsNotStoppedOrFailed(Job.Status status) {
        long jobId = saveRestartableJob(status);

        Job originalJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThatThrownBy(() -> jobService.restartToStatusStarted(jobId))
            .isInstanceOf(IllegalArgumentException.class);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(status);
        assertThat(persistedJob.getEndDate()).isEqualTo(originalJob.getEndDate());
        assertThat(persistedJob.getLastModifiedDate()).isEqualTo(originalJob.getLastModifiedDate());
    }

    @Test
    public void testRestartToStatusStartedContinuesStoppedSubflowChild() {
        long jobId = saveRestartableChildJob(Job.Status.STOPPED);

        Job restartedJob = jobService.restartToStatusStarted(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(persistedJob.getEndDate()).isNull();
    }

    @Test
    public void testRestartToStatusStartedRejectsFailedSubflowChild() {
        long jobId = saveRestartableChildJob(Job.Status.FAILED);

        Job originalJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThatThrownBy(() -> jobService.restartToStatusStarted(jobId))
            .isInstanceOf(IllegalArgumentException.class);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(persistedJob.getLastModifiedDate()).isEqualTo(originalJob.getLastModifiedDate());
    }

    @Test
    public void testSetStatusToStoppedCancelsAJobThatNeverStarted() {
        long jobId = saveRestartableJob(Job.Status.CREATED);

        jobService.setStatusToStopped(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.CANCELLED);
        assertThat(persistedJob.getEndDate()).isNotNull();
    }

    @Test
    public void testSetStatusToStoppedStopsARunningJobAndKeepsItsMetadata() {
        long jobId = saveRestartableJob(Job.Status.STARTED);

        saveSuspends(jobId);

        jobService.setStatusToStopped(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(persistedJob.getMetadata()).doesNotContainKey(SuspendedJobs.CANCELLED_JOB_RESUME_ID);
    }

    @Test
    public void testSetStatusToStoppedClosesTheWaitOfAWaitingJobInTheSameWrite() {
        long jobId = saveRestartableJob(Job.Status.WAITING);

        saveSuspends(jobId);

        Job waitingJob = jobRepository.findById(jobId)
            .orElseThrow();

        jobService.setStatusToStopped(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(persistedJob.getEndDate()).isNotNull();
        assertThat(persistedJob.getMetadata(SuspendedJobs.CANCELLED_JOB_RESUME_ID)).isEqualTo("resume-id");
        assertThat(persistedJob.getMetadata(SuspendedJobs.CONSUMED_JOB_RESUME_ID)).isEqualTo("resume-id");
        assertThat(persistedJob.getVersion()).isEqualTo(waitingJob.getVersion() + 1);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED", "STARTED", "WAITING"
    }, mode = EnumSource.Mode.EXCLUDE)
    public void testSetStatusToStoppedRejectsAnEndedJob(Job.Status status) {
        long jobId = saveRestartableJob(status);

        assertThatThrownBy(() -> jobService.setStatusToStopped(jobId))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testSetStatusToStartedRefusedByGuardRequiresPayment() {
        long jobId = saveRestartableJob(Job.Status.CREATED);

        JobService refusingJobService = newRefusingJobService(new AtomicInteger());

        assertThat(refusingJobService.setStatusToStarted(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.PAYMENT_REQUIRED);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.PAYMENT_REQUIRED);
        assertThat(persistedJob.getCurrentTask()).isZero();
        assertThat(persistedJob.getEndDate()).isNotNull();
    }

    @Test
    public void testSetStatusToStartedWithoutGuards() {
        long jobId = saveRestartableJob(Job.Status.CREATED);

        assertThat(jobService.setStatusToStarted(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.STARTED);
    }

    @Test
    public void testSetStatusToStartedOnlyOnce() {
        AtomicInteger guardCallCount = new AtomicInteger();
        long jobId = saveRestartableJob(Job.Status.CREATED);
        JobService acceptingJobService = newAcceptingJobService(guardCallCount);

        assertThat(acceptingJobService.setStatusToStarted(jobId)).isPresent();
        assertThat(acceptingJobService.setStatusToStarted(jobId)).isEmpty();
        assertThat(guardCallCount).hasValue(1);
    }

    @Test
    public void testSetStatusToStartedConcurrently() throws Exception {
        AtomicInteger guardCallCount = new AtomicInteger();
        long jobId = saveRestartableJob(Job.Status.CREATED);
        JobService acceptingJobService = newAcceptingJobService(guardCallCount);
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            AtomicReference<Future<Optional<Job>>> secondFutureReference = new AtomicReference<>();

            Optional<Job> firstJobOptional = transactionTemplate.execute(status -> {
                Optional<Job> jobOptional = acceptingJobService.setStatusToStarted(jobId);

                secondFutureReference.set(
                    executorService.submit(
                        () -> transactionTemplate.execute(
                            secondStatus -> acceptingJobService.setStatusToStarted(jobId))));

                PostgreSQLLockUtils.awaitBlockedTransaction(jdbcTemplate, "job");

                return jobOptional;
            });

            Future<Optional<Job>> secondFuture = secondFutureReference.get();

            assertThat(firstJobOptional).isPresent();
            assertThat(secondFuture.get(30, TimeUnit.SECONDS)).isEmpty();
        }

        assertThat(guardCallCount).hasValue(1);
    }

    @Test
    public void testSetStatusToStartedSetsFirstTaskAndStartDate() {
        long jobId = saveRestartableJob(Job.Status.CREATED);

        Job createdJob = jobRepository.findById(jobId)
            .orElseThrow();

        Instant beforeStart = Instant.now()
            .minusSeconds(1);

        Job startedJob = jobService.setStatusToStarted(jobId)
            .orElseThrow();

        Instant afterStart = Instant.now()
            .plusSeconds(1);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(persistedJob.getCurrentTask()).isZero();
        assertThat(persistedJob.getStartDate()).isBetween(beforeStart, afterStart);
        assertThat(persistedJob.getLastModifiedDate()).isEqualTo(persistedJob.getStartDate());
        assertThat(persistedJob.getVersion()).isEqualTo(createdJob.getVersion() + 1);
        assertThat(startedJob.getCurrentTask()).isZero();
        assertThat(startedJob.getStartDate()).isEqualTo(persistedJob.getStartDate());
        assertThat(startedJob.getVersion()).isEqualTo(persistedJob.getVersion());
    }

    @Test
    public void testSetStatusToStartedLeavesTheJobCreatedWhenAGuardThrows() {
        long jobId = saveRestartableJob(Job.Status.CREATED);

        JobService throwingJobService = new JobServiceImpl(jobRepository, List.of(job -> {
            throw new IllegalStateException("No subscription found");
        }));

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(
            () -> transactionTemplate.execute(status -> throwingJobService.setStatusToStarted(jobId)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No subscription found");

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.CREATED);
        assertThat(persistedJob.getCurrentTask()).isEqualTo(2);
        assertThat(persistedJob.getStartDate()).isEqualTo(ORIGINAL_START_DATE);
    }

    @Test
    public void testSetStatusToStartedRejectsAnUnknownJob() {
        assertThatThrownBy(() -> jobService.setStatusToStarted(Long.MAX_VALUE))
            .hasMessageContaining("Unknown job " + Long.MAX_VALUE);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED"
    }, mode = EnumSource.Mode.EXCLUDE)
    public void testSetStatusToStartedLeavesAnotherJobAlone(Job.Status status) {
        AtomicInteger guardCallCount = new AtomicInteger();

        long jobId = saveRestartableJob(status);

        Job originalJob = jobRepository.findById(jobId)
            .orElseThrow();

        JobService refusingJobService = newRefusingJobService(guardCallCount);

        assertThat(refusingJobService.setStatusToStarted(jobId)).isEmpty();
        assertThat(guardCallCount).hasValue(0);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(status);
        assertThat(persistedJob.getCurrentTask()).isEqualTo(originalJob.getCurrentTask());
        assertThat(persistedJob.getEndDate()).isEqualTo(originalJob.getEndDate());
        assertThat(persistedJob.getStartDate()).isEqualTo(originalJob.getStartDate());
        assertThat(persistedJob.getVersion()).isEqualTo(originalJob.getVersion());
    }

    @Test
    public void testRestartToStatusStartedRestartsPaymentRequiredJob() {
        long jobId = saveRestartableJob(Job.Status.PAYMENT_REQUIRED);

        jobService.restartToStatusStarted(jobId);

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(persistedJob.getEndDate()).isNull();
        assertThat(persistedJob.getStartDate()).isAfter(ORIGINAL_START_DATE);
    }

    @Test
    public void testRestartToStatusStartedRechecksGuardForFailedAndPaymentRequiredJobs() {
        AtomicInteger guardCallCount = new AtomicInteger();

        JobService refusingJobService = newRefusingJobService(guardCallCount);

        long failedJobId = saveRestartableJob(Job.Status.FAILED);

        Job failedJob = refusingJobService.restartToStatusStarted(failedJobId);

        assertThat(failedJob.getStatus()).isEqualTo(Job.Status.PAYMENT_REQUIRED);

        long paymentRequiredJobId = saveRestartableJob(Job.Status.PAYMENT_REQUIRED);

        refusingJobService.restartToStatusStarted(paymentRequiredJobId);

        Job persistedJob = jobRepository.findById(paymentRequiredJobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.PAYMENT_REQUIRED);
        assertThat(persistedJob.getEndDate()).isNotNull();
        assertThat(guardCallCount).hasValue(2);
    }

    @Test
    public void testRestartToStatusStartedNeverChecksGuardForStoppedJob() {
        AtomicInteger guardCallCount = new AtomicInteger();

        long jobId = saveRestartableJob(Job.Status.STOPPED);

        Job restartedJob = newRefusingJobService(guardCallCount).restartToStatusStarted(jobId);

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(guardCallCount).hasValue(0);
    }

    private JobService newAcceptingJobService(AtomicInteger guardCallCount) {
        return new JobServiceImpl(jobRepository, List.of(job -> {
            guardCallCount.incrementAndGet();

            return true;
        }));
    }

    private Job createJob(JobParametersDTO jobParametersDTO) {
        return jobService.create(jobParametersDTO, new Workflow("demo:1234", "{\"tasks\": []}", Workflow.Format.JSON));
    }

    private Job getPersistedJob(Job job) {
        return jobService.getJob(Validate.notNull(job.getId(), "id"));
    }

    private JobService newRefusingJobService(AtomicInteger guardCallCount) {
        return new JobServiceImpl(jobRepository, List.of(job -> {
            guardCallCount.incrementAndGet();

            return false;
        }));
    }

    private static Job newJob(Job.Status status) {
        Job job = new Job();

        job.setStatus(status);
        job.setWorkflowId("demo:1234");

        return job;
    }

    private long saveChildJob(long parentTaskExecutionId) {
        Job childJob = newJob(Job.Status.STARTED);

        childJob.setParentTaskExecutionId(parentTaskExecutionId);

        childJob = jobRepository.save(childJob);

        return Validate.notNull(childJob.getId(), "id");
    }

    private long saveRestartableChildJob(Job.Status status) {
        Job parentJob = jobRepository.save(newJob(Job.Status.STOPPED));

        long parentTaskExecutionId = saveTaskExecution(Validate.notNull(parentJob.getId(), "id"));

        Job job = newJob(status);

        job.setEndDate(Instant.now());
        job.setParentTaskExecutionId(parentTaskExecutionId);
        job.setStartDate(ORIGINAL_START_DATE);

        job = jobRepository.save(job);

        return Validate.notNull(job.getId(), "id");
    }

    private long saveRestartableJob(Job.Status status) {
        Job job = newJob(status);

        job.setCurrentTask(2);
        job.setEndDate(Instant.now());
        job.setStartDate(ORIGINAL_START_DATE);

        job = jobRepository.save(job);

        return Validate.notNull(job.getId(), "id");
    }

    private void saveSuspends(long jobId) {
        Job job = jobRepository.findById(jobId)
            .orElseThrow();

        job.setMetadata(
            Map.of(
                SuspendedJobs.JOB_RESUME_ID, "resume-id",
                SuspendedJobs.QUEUED_SUSPENDS, List.of(Map.of(SuspendedJobs.JOB_RESUME_ID, "queued-resume-id")),
                SuspendedJobs.TASK_EXECUTION_RESUME_ID, 7L,
                "type", "AUTOMATION"));

        jobRepository.save(job);
    }

    private long saveTaskExecution(long jobId) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .taskNumber(1)
            .workflowTask(new WorkflowTask(Map.of("name", "task1", "type", "test/v1/noop")))
            .build();

        taskExecution = taskExecutionRepository.save(taskExecution);

        return Validate.notNull(taskExecution.getId(), "id");
    }
}
