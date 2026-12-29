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

package com.bytechef.platform.workflow.execution.event;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.platform.workflow.execution.JobSuspends;
import java.util.Objects;
import java.util.Set;

/**
 * Published when a run waiting on an approval or a question ends without a decision or an answer, because the approval
 * expired or the run was stopped. It names the closed waits, because the run may have been restarted since and wait on
 * a new approval or question.
 *
 * @author Ivica Cardic
 */
public record JobApprovalClosedEvent(long jobId, Set<String> jobResumeIds) {

    public JobApprovalClosedEvent {
        jobResumeIds = Set.copyOf(jobResumeIds);
    }

    public static JobApprovalClosedEvent of(Job job) {
        return new JobApprovalClosedEvent(Objects.requireNonNull(job.getId(), "id"), JobSuspends.getJobResumeIds(job));
    }
}
