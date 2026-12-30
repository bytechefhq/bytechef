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

package com.bytechef.platform.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @author Ivica Cardic
 */
class JobSuspendsTest {

    @Test
    void testGetJobResumeIdsReturnsTheCurrentAndTheQueuedSuspends() {
        Job job = new Job(1L);

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "current",
                MetadataConstants.QUEUED_SUSPENDS, List.of(Map.of(MetadataConstants.JOB_RESUME_ID, "queued"))));

        assertThat(JobSuspends.getJobResumeIds(job)).containsExactlyInAnyOrder("current", "queued");
        assertThat(JobSuspends.getJobResumeIds(new Job(2L))).isEmpty();
    }

    @Test
    void testSuspendKeysMatchTheOnesSuspendedJobsUses() {
        assertThat(MetadataConstants.JOB_RESUME_ID).isEqualTo(SuspendedJobs.JOB_RESUME_ID);
        assertThat(MetadataConstants.QUEUED_SUSPENDS).isEqualTo(SuspendedJobs.QUEUED_SUSPENDS);
        assertThat(MetadataConstants.TASK_EXECUTION_RESUME_ID).isEqualTo(SuspendedJobs.TASK_EXECUTION_RESUME_ID);
    }

    @Test
    void testATaskExecutionWithAJobResumeIdIsSuspending() {
        TaskExecution suspendingTaskExecution = new TaskExecution();

        suspendingTaskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, "resume-1");

        assertThat(JobSuspends.isSuspending(suspendingTaskExecution)).isTrue();
        assertThat(JobSuspends.isSuspending(new TaskExecution())).isFalse();
    }

    @Test
    void testAWaitingJobSuspendedForASubflowIsAwaitingTheSubflow() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, true));

        assertThat(JobSuspends.isAwaitingSubflow(job)).isTrue();
    }

    @Test
    void testAWaitingJobSuspendedForAWaitIsNotAwaitingASubflow() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, false));

        assertThat(JobSuspends.isAwaitingSubflow(job)).isFalse();
    }

    @Test
    void testAWaitingJobWhoseSubflowResumeIsInFlightIsStillAwaitingTheSubflow() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, true,
                MetadataConstants.CONSUMED_JOB_RESUME_ID, "resume-1"));

        assertThat(JobSuspends.isAwaitingSubflow(job)).isTrue();
    }

    @Test
    void testAJobAlreadyResumedFromASubflowSuspendWasSuspendedForASubflow() {
        Job job = job(Job.Status.STARTED, Map.of(MetadataConstants.SUBFLOW_RESUME, true));

        assertThat(JobSuspends.isSuspendedForSubflow(job)).isTrue();
    }

    @Test
    void testAJobSuspendedForAWaitWasNotSuspendedForASubflow() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, false));

        assertThat(JobSuspends.isSuspendedForSubflow(job)).isFalse();
    }

    @Test
    void testARunningJobIsNotAwaitingASubflow() {
        Job job = job(
            Job.Status.STARTED,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, true));

        assertThat(JobSuspends.isAwaitingSubflow(job)).isFalse();
    }

    @Test
    void testAJobWaitingOnAWaitForApprovalTaskDoesNotWaitOnASuspend() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, "resume-1",
                SuspendedJobs.WAIT_FOR_APPROVAL, true));

        assertThat(JobSuspends.isWaitingOnSuspend(job)).isFalse();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = "WAITING", mode = EnumSource.Mode.EXCLUDE)
    void testAJobInAnotherStatusWaitsOnNothingWhateverItsMetadata(Job.Status status) {
        Job job = job(
            status, Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, "resume-1"));

        assertThat(JobSuspends.isWaitingOnSuspend(job)).isFalse();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
        assertThat(JobSuspends.isWaitingWithoutApproval(job)).isFalse();
    }

    @Test
    void testAJobWaitingOnATimerWaitsWithoutAnApproval() {
        Job job = job(Job.Status.WAITING, Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1"));

        assertThat(JobSuspends.isWaitingWithoutApproval(job)).isTrue();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
    }

    @Test
    void testOnlyAStopThatClosedTheCurrentWaitIsAStopWhileWaiting() {
        Job stoppedWhileWaitingJob = job(
            Job.Status.STOPPED,
            Map.of(
                MetadataConstants.CANCELLED_JOB_RESUME_ID, "resume-1", MetadataConstants.JOB_RESUME_ID, "resume-1"));
        Job stoppedWhileRunningJob = job(Job.Status.STOPPED, Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1"));

        assertThat(JobSuspends.isStoppedWhileWaiting(stoppedWhileWaitingJob)).isTrue();
        assertThat(JobSuspends.isStoppedWhileWaiting(stoppedWhileRunningJob)).isFalse();
    }

    @Test
    void testAnApprovalQueuedBehindATimerIsOpen() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.QUEUED_SUSPENDS,
                List.of(Map.of(MetadataConstants.JOB_RESUME_ID, "resume-2"))));

        assertThat(JobSuspends.hasOpenApproval(job)).isTrue();
        assertThat(JobSuspends.hasOpenApproval(job(Job.Status.WAITING, Map.of()))).isFalse();
    }

    @Test
    void testTheCalledWorkflowOfTheCurrentWaitIsStillRunning() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, true));

        JobSuspends.setSubflowJob(job, 7L);

        assertThat(JobSuspends.fetchRunningSubflowJobIds(job)).containsExactly(7L);
        assertThat(JobSuspends.fetchRunningSubflowJobIds(job(Job.Status.WAITING, Map.of()))).isEmpty();
    }

    @Test
    void testAWaitingJobSuspendedForAQuestionIsAwaitingTheQuestionOnly() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.QUESTION_RESUME, true));

        assertThat(JobSuspends.isSuspendedForQuestion(job)).isTrue();
        assertThat(JobSuspends.isAwaitingQuestion(job)).isTrue();
        assertThat(JobSuspends.isSuspendedForApproval(job)).isFalse();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
    }

    @Test
    void testAWaitingJobSuspendedForAnApprovalIsNotAwaitingAQuestion() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.APPROVAL_RESUME, true,
                MetadataConstants.QUESTION_RESUME, false));

        assertThat(JobSuspends.isSuspendedForQuestion(job)).isFalse();
        assertThat(JobSuspends.isAwaitingQuestion(job)).isFalse();
    }

    @Test
    void testAnApprovalBesideAnOutdatedQuestionMarkerIsNotAQuestion() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.APPROVAL_RESUME, true,
                MetadataConstants.QUESTION_RESUME, true));

        assertThat(JobSuspends.isSuspendedForQuestion(job)).isFalse();
        assertThat(JobSuspends.isAwaitingQuestion(job)).isFalse();
        assertThat(JobSuspends.isAwaitingApproval(job)).isTrue();
    }

    @Test
    void testARunningJobIsNotAwaitingAQuestion() {
        Job job = job(
            Job.Status.STARTED,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.QUESTION_RESUME, true));

        assertThat(JobSuspends.isSuspendedForQuestion(job)).isTrue();
        assertThat(JobSuspends.isAwaitingQuestion(job)).isFalse();
    }

    @Test
    void testAQuestionInTheStreamIsAwaitedOnlyThere() {
        Job job = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.STREAMING_RESUME, true));

        assertThat(JobSuspends.isAwaitingQuestionInStream(job)).isTrue();
        assertThat(JobSuspends.isAwaitingQuestion(job)).isFalse();
        assertThat(JobSuspends.isAwaitingApproval(job)).isFalse();
    }

    @Test
    void testAnApprovalATimerAndASubflowAreNoQuestionInTheStream() {
        Job approvalJob = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.APPROVAL_RESUME, true,
                MetadataConstants.STREAMING_RESUME, true));
        Job timerJob = job(
            Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.STREAMING_RESUME, false));
        Job subflowJob = job(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.STREAMING_RESUME, true,
                MetadataConstants.SUBFLOW_RESUME, true));

        assertThat(List.of(approvalJob, timerJob, subflowJob))
            .noneMatch(JobSuspends::isAwaitingQuestionInStream);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = "WAITING", mode = EnumSource.Mode.EXCLUDE)
    void testAJobThatDoesNotWaitAwaitsNoQuestionInTheStream(Job.Status status) {
        Job job = job(
            status, Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.STREAMING_RESUME, true));

        assertThat(JobSuspends.isAwaitingQuestionInStream(job)).isFalse();
    }

    private static Job job(Job.Status status, Map<String, ?> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);
        job.setStatus(status);

        return job;
    }
}
