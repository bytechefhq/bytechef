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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class PausableTestRunSuspendTaskCompletionHandlerTest {

    private static final long JOB_ID = 1L;

    private final JobService jobService = mock(JobService.class);
    private final PausableTestRunSuspendTaskCompletionHandler pausableTestRunSuspendTaskCompletionHandler =
        new PausableTestRunSuspendTaskCompletionHandler(
            mock(ContextService.class), mock(ApplicationEventPublisher.class), jobService,
            mock(TaskExecutionService.class), mock(TaskFileStorage.class), new InMemoryTaskStateFacade());

    @Test
    void testHandlesASuspendingTaskOfAPausableJob() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createTaskExecution(true))).isTrue();
    }

    @Test
    void testDoesNotHandleASuspendingTaskOfAJobWithoutPausable() {
        mockJob(Map.of());

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createTaskExecution(true))).isFalse();
    }

    @Test
    void testDoesNotHandleATaskThatDoesNotSuspend() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createTaskExecution(false))).isFalse();
    }

    @Test
    void testDoesNotHandleATaskOfADeletedJob() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createTaskExecution(true))).isFalse();
    }

    private static TaskExecution createTaskExecution(boolean suspending) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .build();

        if (suspending) {
            taskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, "jobResumeId");
        }

        return taskExecution;
    }

    private void mockJob(Map<String, ?> metadata) {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setMetadata(metadata);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
