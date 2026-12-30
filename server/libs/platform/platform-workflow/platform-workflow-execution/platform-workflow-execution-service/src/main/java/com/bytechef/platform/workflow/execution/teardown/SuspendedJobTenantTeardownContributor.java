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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Cancels the one-time timers that would resume the tenant's paused jobs. The jobs themselves stay paused.
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnMultiTenant
public class SuspendedJobTenantTeardownContributor implements TenantTeardownContributor {

    private final JobService jobService;
    private final TriggerScheduler triggerScheduler;

    @SuppressFBWarnings("EI")
    public SuspendedJobTenantTeardownContributor(JobService jobService, TriggerScheduler triggerScheduler) {
        this.jobService = jobService;
        this.triggerScheduler = triggerScheduler;
    }

    @Override
    public List<String> tearDown() {
        List<String> failures = new ArrayList<>();

        for (Job job : jobService.getStaleJobs(Job.Status.WAITING, Instant.now())) {
            if (!JobSuspends.isWaitingOnSuspend(job)) {
                continue;
            }

            long jobId = Objects.requireNonNull(job.getId(), "id");

            try {
                triggerScheduler.cancelOneTimeTask(jobId);
            } catch (RuntimeException runtimeException) {
                failures.add("timer of job " + jobId + ": " + runtimeException.getMessage());
            }
        }

        return failures;
    }
}
