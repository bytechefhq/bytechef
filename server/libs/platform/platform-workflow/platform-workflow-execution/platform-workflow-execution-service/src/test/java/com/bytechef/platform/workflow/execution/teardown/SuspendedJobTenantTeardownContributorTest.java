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

package com.bytechef.platform.workflow.execution.teardown;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SuspendedJobTenantTeardownContributorTest {

    private final JobService jobService = mock(JobService.class);
    private final TriggerScheduler triggerScheduler = mock(TriggerScheduler.class);
    private final SuspendedJobTenantTeardownContributor suspendedJobTenantTeardownContributor =
        new SuspendedJobTenantTeardownContributor(jobService, triggerScheduler);

    @Test
    void testTearDownCancelsTheTimerOfEachPausedJob() {
        List<Job> jobs = List.of(
            stoppedJob(1L, Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1")), stoppedJob(2L, Map.of()),
            stoppedJob(3L, Map.of(MetadataConstants.JOB_RESUME_ID, "resume-3")));

        when(jobService.getStaleJobs(eq(Job.Status.STOPPED), any())).thenReturn(jobs);

        doThrow(new IllegalStateException("scheduler is down"))
            .when(triggerScheduler)
            .cancelOneTimeTask(1L);

        assertThat(suspendedJobTenantTeardownContributor.tearDown())
            .containsExactly("timer of job 1: scheduler is down");

        verify(triggerScheduler, never()).cancelOneTimeTask(2L);
        verify(triggerScheduler).cancelOneTimeTask(3L);
    }

    private static Job stoppedJob(long id, Map<String, Object> metadata) {
        Job job = new Job(id);

        job.setMetadata(metadata);
        job.setStatus(Job.Status.STOPPED);

        return job;
    }
}
