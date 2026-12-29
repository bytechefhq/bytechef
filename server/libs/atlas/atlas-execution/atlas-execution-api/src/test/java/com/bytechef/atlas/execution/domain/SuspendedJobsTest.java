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

package com.bytechef.atlas.execution.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SuspendedJobsTest {

    @Test
    void testLastExecutionDateOfAWaitingJobIsItsStart() {
        Instant startDate = Instant.parse("2026-01-01T10:00:00Z");
        Instant endDate = Instant.parse("2026-01-01T10:05:00Z");

        Job job = new Job(1L);

        job.setStartDate(startDate);
        job.setStatus(Job.Status.WAITING);

        assertThat(SuspendedJobs.getLastExecutionDate(job)).isEqualTo(startDate);

        job.setStatus(Job.Status.STARTED);

        assertThat(SuspendedJobs.getLastExecutionDate(job)).isNull();

        job.setEndDate(endDate);
        job.setStatus(Job.Status.COMPLETED);

        assertThat(SuspendedJobs.getLastExecutionDate(job)).isEqualTo(endDate);
    }

    @Test
    void testOnlyAWaitingJobIsSuspended() {
        Map<String, Object> metadata = Map.of(
            SuspendedJobs.JOB_RESUME_ID, "resume-id", SuspendedJobs.WAIT_FOR_APPROVAL, true);

        for (Job.Status status : Job.Status.values()) {
            assertThat(SuspendedJobs.isSuspended(createJob(status, metadata)))
                .as(status.name())
                .isEqualTo(status == Job.Status.WAITING);
        }
    }

    @Test
    void testAWaitingJobCanRunTheTasksOfItsOtherBranches() {
        Job job = createJob(Job.Status.WAITING, Map.of(SuspendedJobs.JOB_RESUME_ID, "resume-id"));

        assertThat(SuspendedJobs.canRunTasks(job)).isTrue();
    }

    @Test
    void testAStoppedJobCannotRunTasksWhateverItsMetadata() {
        Job job = createJob(
            Job.Status.STOPPED,
            Map.of(SuspendedJobs.JOB_RESUME_ID, "resume-id", SuspendedJobs.WAIT_FOR_APPROVAL, true));

        assertThat(SuspendedJobs.canRunTasks(job)).isFalse();
    }

    @Test
    void testClosingACancelledWaitSpendsTheResumeId() {
        Job job = createJob(
            Job.Status.WAITING,
            Map.of(
                SuspendedJobs.JOB_RESUME_ID, "resume-id", SuspendedJobs.TASK_EXECUTION_RESUME_ID, 7L,
                SuspendedJobs.WAIT_FOR_APPROVAL, true, "type", "AUTOMATION"));

        SuspendedJobs.closeCancelledWait(job);

        assertThat(job.getMetadata()).isEqualTo(
            Map.of(
                SuspendedJobs.CANCELLED_JOB_RESUME_ID, "resume-id", SuspendedJobs.CONSUMED_JOB_RESUME_ID, "resume-id",
                SuspendedJobs.JOB_RESUME_ID, "resume-id", SuspendedJobs.LAST_RESUMED_TASK_EXECUTION_ID, 7L,
                SuspendedJobs.TASK_EXECUTION_RESUME_ID, 7L, "type", "AUTOMATION"));
    }

    @Test
    void testClosingACancelledWaitWithoutAResumeIdOnlyForgetsTheApproval() {
        Job job = createJob(Job.Status.WAITING, Map.of(SuspendedJobs.WAIT_FOR_APPROVAL, true));

        SuspendedJobs.closeCancelledWait(job);

        assertThat(job.getMetadata()).isEmpty();
    }

    @Test
    void testStartedJobCanRunTasks() {
        Job job = createJob(Job.Status.STARTED, Map.of());

        assertThat(SuspendedJobs.isSuspended(job)).isFalse();
        assertThat(SuspendedJobs.canRunTasks(job)).isTrue();
    }

    @Test
    void testEndedJobsCannotRunTasksEvenWithAResumeId() {
        for (Job.Status status : new Job.Status[] {
            Job.Status.CANCELLED, Job.Status.COMPLETED, Job.Status.FAILED, Job.Status.STOPPED
        }) {
            Job job = createJob(status, Map.of(SuspendedJobs.JOB_RESUME_ID, "resume-id"));

            assertThat(SuspendedJobs.canRunTasks(job)).isFalse();
        }
    }

    @Test
    void testSuspendedTaskExecutionIdIsThePendingSuspendsTaskExecution() {
        Job job = createJob(
            Job.Status.STARTED,
            Map.of(SuspendedJobs.JOB_RESUME_ID, "resume-id", SuspendedJobs.TASK_EXECUTION_RESUME_ID, 7));

        assertThat(SuspendedJobs.getSuspendedTaskExecutionId(job)).isEqualTo(7L);
    }

    @Test
    void testSuspendedTaskExecutionIdIsNullOnceTheSuspendWasConsumed() {
        Job job = createJob(Job.Status.STARTED, Map.of(SuspendedJobs.TASK_EXECUTION_RESUME_ID, 7L));

        assertThat(SuspendedJobs.getSuspendedTaskExecutionId(job)).isNull();
    }

    private static Job createJob(Job.Status status, Map<String, Object> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);
        job.setStatus(status);

        return job;
    }
}
