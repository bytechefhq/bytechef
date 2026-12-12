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

package com.bytechef.component.workflow.subflow.sync.config;

import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.Objects;

/**
 * @author Ivica Cardic
 */
class SubflowEnvironmentTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

    private final JobService jobService;

    SubflowEnvironmentTaskDispatcherPreSendProcessor(JobService jobService) {
        this.jobService = jobService;
    }

    @Override
    public TaskExecution process(TaskExecution taskExecution) {
        Job job = getJob(taskExecution);

        taskExecution.putMetadata(
            MetadataConstants.ENVIRONMENT_ID, MapUtils.getLong(job.getMetadata(), MetadataConstants.ENVIRONMENT_ID));
        taskExecution.putMetadata(MetadataConstants.WORKFLOW_ID, job.getWorkflowId());

        return taskExecution;
    }

    @Override
    public boolean canProcess(TaskExecution taskExecution) {
        Job job = getJob(taskExecution);

        return MapUtils.getLong(job.getMetadata(), MetadataConstants.ENVIRONMENT_ID) != null;
    }

    private Job getJob(TaskExecution taskExecution) {
        return jobService.getJob(Objects.requireNonNull(taskExecution.getJobId(), "jobId"));
    }
}
