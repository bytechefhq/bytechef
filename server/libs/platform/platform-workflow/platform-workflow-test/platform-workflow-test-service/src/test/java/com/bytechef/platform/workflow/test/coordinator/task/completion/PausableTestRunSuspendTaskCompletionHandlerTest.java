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
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class PausableTestRunSuspendTaskCompletionHandlerTest {

    private static final long JOB_ID = 1L;

    private final JobService jobService = mock(JobService.class);
    private final TaskFileStorage taskFileStorage = new TaskFileStorageImpl(new Base64FileStorageService());
    private final PausableTestRunSuspendTaskCompletionHandler pausableTestRunSuspendTaskCompletionHandler =
        new PausableTestRunSuspendTaskCompletionHandler(
            mock(ContextService.class), mock(ApplicationEventPublisher.class), jobService,
            mock(TaskExecutionService.class), taskFileStorage, new InMemoryTaskStateFacade());

    @Test
    void testHandlesASuspendingTaskOfAPausableJob() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createSuspendingTaskExecution())).isTrue();
    }

    @Test
    void testDoesNotHandleASuspendingTaskOfAJobWithoutPausable() {
        mockJob(Map.of());

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createSuspendingTaskExecution())).isFalse();
    }

    @Test
    void testDoesNotHandleASuspendWithoutAnInteraction() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createSuspendingTaskExecution(Map.of())))
            .isFalse();
    }

    @Test
    void testHandlesAnAgentThatWaitsForAWorkflowItCalls() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(
            pausableTestRunSuspendTaskCompletionHandler.canHandle(
                createSuspendingTaskExecution(Map.of(MetadataConstants.SUBFLOW_RESUME, true)))).isTrue();
    }

    @Test
    void testDoesNotHandleASuspendWhoseInteractionHasNoType() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        for (Map<String, String> interaction : List.of(Map.of("toolName", "sendEmail"), Map.of("type", " "))) {
            TaskExecution taskExecution = createSuspendingTaskExecution(
                Map.of(MetadataConstants.TEST_RUN_INTERACTION, interaction));

            assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(taskExecution)).isFalse();
        }
    }

    @Test
    void testDoesNotHandleATaskThatDoesNotSuspend() {
        mockJob(Map.of(MetadataConstants.PAUSABLE_TEST_RUN, true));

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createTaskExecution())).isFalse();
    }

    @Test
    void testDoesNotHandleATaskOfADeletedJob() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(pausableTestRunSuspendTaskCompletionHandler.canHandle(createSuspendingTaskExecution())).isFalse();
    }

    private TaskExecution createSuspendingTaskExecution() {
        return createSuspendingTaskExecution(
            Map.of(MetadataConstants.TEST_RUN_INTERACTION, Map.of("type", "approval_request")));
    }

    private TaskExecution createSuspendingTaskExecution(Map<String, ?> continueParameters) {
        TaskExecution taskExecution = createTaskExecution();

        taskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, "jobResumeId");
        taskExecution.setOutput(
            taskFileStorage.storeTaskExecutionOutput(JOB_ID, 1L, new Suspend(continueParameters, null)));

        return taskExecution;
    }

    private static TaskExecution createTaskExecution() {
        return TaskExecution.builder()
            .jobId(JOB_ID)
            .build();
    }

    private void mockJob(Map<String, ?> metadata) {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setMetadata(metadata);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
