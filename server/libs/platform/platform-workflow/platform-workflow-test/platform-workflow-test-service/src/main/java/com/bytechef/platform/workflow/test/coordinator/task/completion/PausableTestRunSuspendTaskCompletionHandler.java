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

package com.bytechef.platform.workflow.test.coordinator.task.completion;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
public class PausableTestRunSuspendTaskCompletionHandler extends SuspendTaskCompletionHandler {

    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public PausableTestRunSuspendTaskCompletionHandler(
        ContextService contextService, ApplicationEventPublisher eventPublisher, JobService jobService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage, TaskStateFacade taskStateFacade) {

        super(contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage, taskStateFacade);

        this.jobService = jobService;
    }

    @Override
    public boolean canHandle(TaskExecution taskExecution) {
        if (!super.canHandle(taskExecution)) {
            return false;
        }

        Optional<Job> jobOptional = jobService.fetchJob(Validate.notNull(taskExecution.getJobId(), "jobId"));

        return jobOptional
            .map(job -> Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)))
            .orElse(false);
    }
}
