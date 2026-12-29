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

package com.bytechef.task.dispatcher.suspend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.task.dispatcher.suspend.config.SuspendIntTestConfiguration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = SuspendIntTestConfiguration.class)
class JobSuspenderIntTest {

    private static final Instant FIRST_EXPIRES_AT = Instant.parse("2030-01-01T00:00:00Z");
    private static final long FIRST_TASK_EXECUTION_ID = 1L;
    private static final Instant SECOND_EXPIRES_AT = Instant.parse("2031-01-01T00:00:00Z");
    private static final long SECOND_TASK_EXECUTION_ID = 2L;
    private static final long THIRD_TASK_EXECUTION_ID = 3L;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    private final List<Object> publishedEvents = new CopyOnWriteArrayList<>();
    private final InMemoryTaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
    private final TriggerScheduler triggerScheduler = mock(TriggerScheduler.class);

    private JobSuspender jobSuspender;
    private volatile long jobId;

    @BeforeEach
    void beforeEach() {
        jobSuspender = new JobSuspender(publishedEvents::add, jobService, taskStateFacade, triggerScheduler);

        Job job = new Job();

        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId("demo:1234");

        job = jobRepository.save(job);

        jobId = Objects.requireNonNull(job.getId());
    }

    @Test
    void testSuspendMakesTheJobWaitOnTheTaskThatAskedForIt() {
        String jobResumeId = suspend(
            FIRST_TASK_EXECUTION_ID, Map.of(MetadataConstants.APPROVAL_RESUME, true), FIRST_EXPIRES_AT);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(jobResumeId);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(FIRST_TASK_EXECUTION_ID);
        assertThat(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).isEqualTo(true);
        assertThat(job.getEndDate()).isNull();
        assertThat(publishedEvents).singleElement()
            .isInstanceOf(JobStatusApplicationEvent.class);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "STOPPED"
    })
    void testSuspendDoesNotMakeAStoppedJobWait(Job.Status status) {
        Job job = getJob();

        job.setStatus(status);

        jobRepository.save(job);

        assertThatThrownBy(() -> suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(getJob().getStatus()).isEqualTo(status);
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void testQueuingASuspendRestoresTheTimeoutOfTheSuspendTheJobWaitsOn() {
        String firstJobResumeId = suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);
        String secondJobResumeId = suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        Job job = getJob();

        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(firstJobResumeId);
        assertThat(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS))
            .asList()
            .singleElement()
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry(MetadataConstants.JOB_RESUME_ID, secondJobResumeId);

        verify(triggerScheduler).scheduleOneTimeTask(
            FIRST_EXPIRES_AT, Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, firstJobResumeId), jobId);
    }

    @Test
    void testPromotingAQueuedSuspendStoredInTheJobMakesItTheJobsSuspend() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);

        String secondJobResumeId = suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        resumeTheSuspendTheJobWaitsOn();

        jobSuspender.suspendOnNextQueuedSuspend(jobId);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(secondJobResumeId);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(SECOND_TASK_EXECUTION_ID);
        assertThat(job.getMetadata()).doesNotContainKey(MetadataConstants.QUEUED_SUSPENDS);

        verify(triggerScheduler).scheduleOneTimeTask(
            SECOND_EXPIRES_AT, Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, secondJobResumeId), jobId);
    }

    @Test
    void testQuestionMarkerIsClearedByALaterApproval() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(MetadataConstants.QUESTION_RESUME, true), FIRST_EXPIRES_AT);

        Job questionJob = getJob();

        assertThat(questionJob.getMetadata(MetadataConstants.QUESTION_RESUME)).isEqualTo(true);
        assertThat(questionJob.getMetadata(MetadataConstants.APPROVAL_RESUME)).isEqualTo(false);

        suspend(SECOND_TASK_EXECUTION_ID, Map.of(MetadataConstants.APPROVAL_RESUME, true), SECOND_EXPIRES_AT);

        resumeTheSuspendTheJobWaitsOn();

        jobSuspender.suspendOnNextQueuedSuspend(jobId);

        Job approvalJob = getJob();

        assertThat(approvalJob.getMetadata(MetadataConstants.QUESTION_RESUME)).isEqualTo(false);
        assertThat(approvalJob.getMetadata(MetadataConstants.APPROVAL_RESUME)).isEqualTo(true);
    }

    @Test
    void testPromotingAQueuedQuestionMakesTheJobWaitForItsAnswer() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(MetadataConstants.APPROVAL_RESUME, true), FIRST_EXPIRES_AT);

        String questionJobResumeId = suspend(
            SECOND_TASK_EXECUTION_ID, Map.of(MetadataConstants.QUESTION_RESUME, true), SECOND_EXPIRES_AT);

        assertThat(JobSuspends.isAwaitingApproval(getJob())).isTrue();
        assertThat(JobSuspends.isAwaitingQuestion(getJob())).isFalse();

        resumeTheSuspendTheJobWaitsOn();

        jobSuspender.suspendOnNextQueuedSuspend(jobId);

        Job job = getJob();

        assertThat(JobSuspends.isAwaitingQuestion(job)).isTrue();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(questionJobResumeId);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(SECOND_TASK_EXECUTION_ID);

        verify(triggerScheduler).scheduleOneTimeTask(
            SECOND_EXPIRES_AT, Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, questionJobResumeId), jobId);
    }

    @Test
    void testQueuingASuspendBehindOneWithoutATimeoutCancelsTheQueuedTimeout() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(), null);
        suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        verify(triggerScheduler).cancelOneTimeTask(jobId);
        verify(triggerScheduler, never()).scheduleOneTimeTask(any(), any(), anyLong());
    }

    @Test
    void testConcurrentLedgerWriteDuringASuspendIsKept() {
        JobResumeId jobResumeId = JobResumeId.of(jobId);
        SubflowBatch batch = SubflowBatch.pending(jobResumeId.toString(), List.of("request-1"));

        JobSuspender racingJobSuspender = racingJobSuspender(
            call -> call == 1, () -> writeLedger(batch));

        Suspend suspend = new Suspend(Map.of(), FIRST_EXPIRES_AT);

        taskStateFacade.save(jobResumeId, suspend);

        racingJobSuspender.suspend(jobId, FIRST_TASK_EXECUTION_ID, jobResumeId.toString(), suspend);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(jobResumeId.toString());
        assertThat(SubflowBatch.fetch(job)).contains(batch);
        assertThat(publishedEvents).singleElement()
            .isInstanceOf(JobStatusApplicationEvent.class);
    }

    @Test
    void testConcurrentSuspendIsQueuedNotOverwritten() {
        JobSuspender racingJobSuspender = racingJobSuspender(
            call -> call == 1, () -> suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT));

        JobResumeId secondJobResumeId = JobResumeId.of(jobId);
        Suspend secondSuspend = new Suspend(Map.of(), SECOND_EXPIRES_AT);

        taskStateFacade.save(secondJobResumeId, secondSuspend);

        racingJobSuspender.suspend(jobId, SECOND_TASK_EXECUTION_ID, secondJobResumeId.toString(), secondSuspend);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(FIRST_TASK_EXECUTION_ID);
        assertThat(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS))
            .asList()
            .singleElement()
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry(MetadataConstants.JOB_RESUME_ID, secondJobResumeId.toString());
        assertThat(publishedEvents).hasSize(1);
    }

    @Test
    void testConcurrentLedgerWriteDuringAQueuedSuspendIsKept() {
        String firstJobResumeId = suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);
        SubflowBatch batch = SubflowBatch.pending(firstJobResumeId, List.of("request-1"));

        JobSuspender racingJobSuspender = racingJobSuspender(call -> call == 1, () -> writeLedger(batch));

        JobResumeId secondJobResumeId = JobResumeId.of(jobId);
        Suspend secondSuspend = new Suspend(Map.of(), SECOND_EXPIRES_AT);

        racingJobSuspender.suspend(jobId, SECOND_TASK_EXECUTION_ID, secondJobResumeId.toString(), secondSuspend);

        Job job = getJob();

        assertThat(SubflowBatch.fetch(job)).contains(batch);
        assertThat(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS)).asList()
            .hasSize(1);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(firstJobResumeId);
    }

    @Test
    void testConcurrentLedgerWriteDuringPromotionIsKept() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);

        String secondJobResumeId = suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        resumeTheSuspendTheJobWaitsOn();

        SubflowBatch batch = SubflowBatch.pending(secondJobResumeId, List.of("request-1"));

        JobSuspender racingJobSuspender = racingJobSuspender(call -> call == 1, () -> writeLedger(batch));

        racingJobSuspender.suspendOnNextQueuedSuspend(jobId);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(secondJobResumeId);
        assertThat(job.getMetadata()).doesNotContainKey(MetadataConstants.QUEUED_SUSPENDS);
        assertThat(SubflowBatch.fetch(job)).contains(batch);
    }

    @Test
    void testGivesUpAfterFiveConflicts() {
        AtomicInteger writes = new AtomicInteger();

        JobSuspender racingJobSuspender = racingJobSuspender(call -> true, () -> {
            Job concurrentJob = jobService.getJob(jobId);

            Map<String, Object> jobMetadata = new HashMap<>(concurrentJob.getMetadata());

            jobMetadata.put("concurrentWrite", writes.incrementAndGet());

            concurrentJob.setMetadata(jobMetadata);

            jobService.update(concurrentJob);
        });

        JobResumeId jobResumeId = JobResumeId.of(jobId);
        Suspend suspend = new Suspend(Map.of(), FIRST_EXPIRES_AT);

        assertThatThrownBy(
            () -> racingJobSuspender.suspend(jobId, FIRST_TASK_EXECUTION_ID, jobResumeId.toString(), suspend))
                .isInstanceOf(OptimisticLockingFailureException.class);

        Job job = getJob();

        assertThat(writes.get()).isEqualTo(5);
        assertThat(job.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(job.getMetadata()).doesNotContainKey(MetadataConstants.JOB_RESUME_ID);
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void testPromotionRetryAfterAConflictKeepsTheSameQueuedSuspend() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);

        String secondJobResumeId = suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);
        String thirdJobResumeId = suspend(THIRD_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        resumeTheSuspendTheJobWaitsOn();

        JobService racingJobService = mock(JobService.class, AdditionalAnswers.delegatesTo(jobService));
        AtomicInteger getJobCalls = new AtomicInteger();

        doAnswer(invocation -> {
            Job staleJob = jobService.getJob(jobId);

            if (getJobCalls.incrementAndGet() == 1) {
                writeLedger(SubflowBatch.pending(secondJobResumeId, List.of("request-1")));
            }

            return staleJob;
        }).when(racingJobService)
            .getJob(jobId);

        doThrow(new OptimisticLockingFailureException("conflict"))
            .doAnswer(invocation -> jobService.setStatusToStopped(jobId))
            .when(racingJobService)
            .setStatusToStopped(jobId);

        new JobSuspender(publishedEvents::add, racingJobService, taskStateFacade, triggerScheduler)
            .suspendOnNextQueuedSuspend(jobId);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(secondJobResumeId);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(SECOND_TASK_EXECUTION_ID);
        assertThat(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS))
            .asList()
            .singleElement()
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry(MetadataConstants.JOB_RESUME_ID, thirdJobResumeId);
    }

    @Test
    void testPromotionDoesNothingWhenTheJobIsAlreadyWaitingOnAnotherSuspend() {
        suspend(FIRST_TASK_EXECUTION_ID, Map.of(), FIRST_EXPIRES_AT);

        String queuedJobResumeId = suspend(SECOND_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        resumeTheSuspendTheJobWaitsOn();

        String freshJobResumeId = suspend(THIRD_TASK_EXECUTION_ID, Map.of(), SECOND_EXPIRES_AT);

        jobSuspender.suspendOnNextQueuedSuspend(jobId);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(freshJobResumeId);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(THIRD_TASK_EXECUTION_ID);
        assertThat(job.getMetadata(MetadataConstants.QUEUED_SUSPENDS))
            .asList()
            .singleElement()
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry(MetadataConstants.JOB_RESUME_ID, queuedJobResumeId);
    }

    private JobSuspender racingJobSuspender(Predicate<Integer> raceOnCall, Runnable concurrentWrite) {
        JobService racingJobService = mock(JobService.class, AdditionalAnswers.delegatesTo(jobService));
        AtomicInteger getJobCalls = new AtomicInteger();

        doAnswer(invocation -> {
            Job staleJob = jobService.getJob(jobId);

            if (raceOnCall.test(getJobCalls.incrementAndGet())) {
                concurrentWrite.run();
            }

            return staleJob;
        }).when(racingJobService)
            .getJob(jobId);

        return new JobSuspender(publishedEvents::add, racingJobService, taskStateFacade, triggerScheduler);
    }

    private void writeLedger(SubflowBatch batch) {
        Job concurrentJob = jobService.getJob(jobId);

        batch.writeTo(concurrentJob);

        jobService.update(concurrentJob);
    }

    private Job getJob() {
        return jobRepository.findById(jobId)
            .orElseThrow();
    }

    private void resumeTheSuspendTheJobWaitsOn() {
        assertThat(jobService.tryClaimResume(getJob())).isTrue();

        Job job = getJob();

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.remove(MetadataConstants.JOB_RESUME_ID);

        job.setMetadata(jobMetadata);

        jobService.update(job);
    }

    private String suspend(long taskExecutionId, Map<String, ?> continueParameters, @Nullable Instant expiresAt) {
        JobResumeId jobResumeId = JobResumeId.of(jobId);
        Suspend suspend = new Suspend(continueParameters, expiresAt);

        taskStateFacade.save(jobResumeId, suspend);

        String jobResumeIdString = jobResumeId.toString();

        jobSuspender.suspend(jobId, taskExecutionId, jobResumeIdString, suspend);

        return jobResumeIdString;
    }
}
