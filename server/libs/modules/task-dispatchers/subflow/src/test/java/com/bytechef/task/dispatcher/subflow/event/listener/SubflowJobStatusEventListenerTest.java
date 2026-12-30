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

package com.bytechef.task.dispatcher.subflow.event.listener;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubflowJobStatusEventListenerTest {

    private static final long CHILD_JOB_ID = 2L;
    private static final long PARENT_JOB_ID = 1L;
    private static final long PARENT_TASK_EXECUTION_ID = 7L;

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final JobService jobService = mock(JobService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final SubflowJobStatusEventListener subflowJobStatusEventListener = new SubflowJobStatusEventListener(
        mock(Evaluator.class), eventPublisher, jobService, taskExecutionService, mock(TaskFileStorage.class));

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testLeavesAWorkflowCalledByAnAgentToTheAgent(Job.Status status) {
        AgentSubflowLink agentSubflowLink = new AgentSubflowLink(PARENT_JOB_ID, "agent-resume-id", "request-1");

        mockChildJob(agentSubflowLink.toMetadata());

        subflowJobStatusEventListener.onApplicationEvent(new JobStatusApplicationEvent(CHILD_JOB_ID, status));

        verifyNoInteractions(eventPublisher, taskExecutionService);
    }

    @Test
    void testStopsTheCallerOfAStoppedWorkflow() {
        mockChildJob(Map.of());

        when(taskExecutionService.getTaskExecution(PARENT_TASK_EXECUTION_ID)).thenReturn(
            TaskExecution.builder()
                .jobId(PARENT_JOB_ID)
                .build());

        subflowJobStatusEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(CHILD_JOB_ID, Job.Status.STOPPED));

        verify(eventPublisher).publishEvent(any(StopJobEvent.class));
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testDoesNotTellTheCallerWhoseCallWasCancelled(Job.Status status) {
        mockChildJob(Map.of());

        when(taskExecutionService.getTaskExecution(PARENT_TASK_EXECUTION_ID)).thenReturn(
            TaskExecution.builder()
                .id(PARENT_TASK_EXECUTION_ID)
                .jobId(PARENT_JOB_ID)
                .status(TaskExecution.Status.CANCELLED)
                .build());

        subflowJobStatusEventListener.onApplicationEvent(new JobStatusApplicationEvent(CHILD_JOB_ID, status));

        verifyNoInteractions(eventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "COMPLETED", "FAILED", "STOPPED"
    })
    void testDoesNotTellTheCallerThatFailed(Job.Status status) {
        mockChildJob(Map.of());

        when(taskExecutionService.getTaskExecution(PARENT_TASK_EXECUTION_ID)).thenReturn(
            TaskExecution.builder()
                .id(PARENT_TASK_EXECUTION_ID)
                .jobId(PARENT_JOB_ID)
                .status(TaskExecution.Status.STARTED)
                .build());

        Job parentJob = new Job(PARENT_JOB_ID);

        parentJob.setStatus(Job.Status.FAILED);

        when(jobService.fetchJob(PARENT_JOB_ID)).thenReturn(Optional.of(parentJob));

        subflowJobStatusEventListener.onApplicationEvent(new JobStatusApplicationEvent(CHILD_JOB_ID, status));

        verifyNoInteractions(eventPublisher);
    }

    private void mockChildJob(Map<String, ?> metadata) {
        Job childJob = new Job();

        childJob.setId(CHILD_JOB_ID);
        childJob.setMetadata(metadata);
        childJob.setParentTaskExecutionId(PARENT_TASK_EXECUTION_ID);

        when(jobService.getJob(CHILD_JOB_ID)).thenReturn(childJob);
    }
}
