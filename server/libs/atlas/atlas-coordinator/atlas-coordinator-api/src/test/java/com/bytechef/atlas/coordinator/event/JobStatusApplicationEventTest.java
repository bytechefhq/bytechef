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

package com.bytechef.atlas.coordinator.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class JobStatusApplicationEventTest {

    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();

    @Test
    void testSuspendedJobStatusApplicationEventIsReadAsWaiting() {
        JobStatusApplicationEvent readJobStatusApplicationEvent = jsonMapper.readValue(
            jsonMapper.writeValueAsString(JobStatusApplicationEvent.suspended(7L)), JobStatusApplicationEvent.class);

        assertThat(readJobStatusApplicationEvent.getJobId()).isEqualTo(7L);
        assertThat(readJobStatusApplicationEvent.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(readJobStatusApplicationEvent.isSuspended()).isTrue();
    }

    @Test
    void testAnEventOfAnOlderVersionWithTheSuspendedFlagIsReadAsWaiting() {
        JobStatusApplicationEvent readJobStatusApplicationEvent = jsonMapper.readValue(
            "{\"jobId\":7,\"status\":\"STOPPED\",\"suspended\":true}", JobStatusApplicationEvent.class);

        assertThat(readJobStatusApplicationEvent.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(readJobStatusApplicationEvent.isSuspended()).isTrue();
    }

    @Test
    void testAStoppedEventCarriesTheWaitThatTheStopClosed() {
        Job job = new Job(1L);

        job.setMetadata(Map.of(SuspendedJobs.JOB_RESUME_ID, "resumeId"));
        job.setStatus(Job.Status.STOPPED);

        SuspendedJobs.closeCancelledWait(job);

        JobStatusApplicationEvent jobStatusApplicationEvent = jsonMapper.readValue(
            jsonMapper.writeValueAsString(JobStatusApplicationEvent.stopped(job)), JobStatusApplicationEvent.class);

        SuspendedJobs.clearSuspends(job);

        assertThat(jobStatusApplicationEvent.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(jobStatusApplicationEvent.fetchJobStoppedWhileWaiting()).hasValueSatisfying(
            stoppedJob -> assertThat(stoppedJob.getMetadata(SuspendedJobs.JOB_RESUME_ID)).isEqualTo("resumeId"));
    }

    @Test
    void testAStoppedEventOfAJobThatDidNotWaitCarriesNoWait() {
        Job job = new Job(1L);

        job.setStatus(Job.Status.STOPPED);

        JobStatusApplicationEvent jobStatusApplicationEvent = JobStatusApplicationEvent.stopped(job);

        assertThat(jobStatusApplicationEvent.fetchJobStoppedWhileWaiting()).isEmpty();
    }

    @Test
    void testAStoppedEventIsNotSuspended() {
        JobStatusApplicationEvent readJobStatusApplicationEvent = jsonMapper.readValue(
            jsonMapper.writeValueAsString(new JobStatusApplicationEvent(7L, Job.Status.STOPPED)),
            JobStatusApplicationEvent.class);

        assertThat(readJobStatusApplicationEvent.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(readJobStatusApplicationEvent.isSuspended()).isFalse();
    }
}
