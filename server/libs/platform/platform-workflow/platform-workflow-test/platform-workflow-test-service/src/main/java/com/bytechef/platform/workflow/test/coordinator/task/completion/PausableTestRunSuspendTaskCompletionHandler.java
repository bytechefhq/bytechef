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
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.test.util.TestRunInteractionUtils;
import com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
public class PausableTestRunSuspendTaskCompletionHandler extends SuspendTaskCompletionHandler {

    private final JobService jobService;
    private final TaskFileStorage taskFileStorage;

    @SuppressFBWarnings("EI")
    public PausableTestRunSuspendTaskCompletionHandler(
        ContextService contextService, ApplicationEventPublisher eventPublisher, JobService jobService,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage, TaskStateFacade taskStateFacade) {

        super(contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage, taskStateFacade);

        this.jobService = jobService;
        this.taskFileStorage = taskFileStorage;
    }

    @Override
    public boolean canHandle(TaskExecution taskExecution) {
        if (!super.canHandle(taskExecution)) {
            return false;
        }

        Optional<Job> jobOptional = jobService.fetchJob(Validate.notNull(taskExecution.getJobId(), "jobId"));

        boolean pausable = jobOptional
            .map(job -> Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN)))
            .orElse(false);

        return pausable && isResumable(taskExecution);
    }

    private boolean isResumable(TaskExecution taskExecution) {
        FileEntry outputFileEntry = taskExecution.getOutput();

        if (outputFileEntry == null) {
            return false;
        }

        Suspend suspend = ConvertUtils.convertValue(
            taskFileStorage.readTaskExecutionOutput(outputFileEntry), Suspend.class);

        Map<String, ?> continueParameters = suspend.continueParameters();

        if (Boolean.TRUE.equals(continueParameters.get(MetadataConstants.SUBFLOW_RESUME))) {
            return true;
        }

        Optional<Map<?, ?>> interactionOptional = TestRunInteractionUtils.fetchInteraction(suspend);

        return interactionOptional.isPresent();
    }
}
