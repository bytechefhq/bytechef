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

package com.bytechef.platform.workflow.test.coordinator.task.dispatcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.evaluator.ExpressionEvaluationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Marko Kriskovic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TestTaskDispatcherPreSendProcessorTest {

    private static final long JOB_ID = 1L;
    private static final String WORKFLOW_ID = "workflow1";
    private static final String TASK_NAME = "action1";

    @Mock
    private JobService jobService;

    @Mock
    private WorkflowNodeOutputFacade workflowNodeOutputFacade;

    @Mock
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    private TestTaskDispatcherPreSendProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new TestTaskDispatcherPreSendProcessor(
            jobService, workflowNodeOutputFacade, workflowTestConfigurationService);
    }

    @Test
    void processSuccessfully() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());
        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(null);

        TaskExecution result = processor.process(taskExecution);

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.ENVIRONMENT_ID)).isEqualTo(Environment.DEVELOPMENT.ordinal());
        assertThat(metadata.get(MetadataConstants.EDITOR_ENVIRONMENT)).isEqualTo(true);
        assertThat(metadata.get(MetadataConstants.WORKFLOW_ID)).isEqualTo(WORKFLOW_ID);
    }

    @Test
    void processHandlesExpressionEvaluationExceptionGracefully() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());
        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenThrow(new ExpressionEvaluationException("Invalid expression: ${range(1, ${config.linesPerRow)}"));

        TaskExecution result = processor.process(taskExecution);

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.ENVIRONMENT_ID)).isEqualTo(Environment.DEVELOPMENT.ordinal());
        assertThat(metadata.get(MetadataConstants.EDITOR_ENVIRONMENT)).isEqualTo(true);
        assertThat(metadata.get(MetadataConstants.WORKFLOW_ID)).isEqualTo(WORKFLOW_ID);
        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isNull();
    }

    @Test
    void processWithConnectionIdsPutsConnectionMetadata() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);

        WorkflowTestConfigurationConnection connection =
            new WorkflowTestConfigurationConnection(42L, "connKey", TASK_NAME);

        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of(connection));
        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(null);

        TaskExecution result = processor.process(taskExecution);

        @SuppressWarnings("unchecked")
        Map<String, Long> connectionIds = (Map<String, Long>) result.getMetadata()
            .get(MetadataConstants.CONNECTION_IDS);

        assertThat(connectionIds).containsEntry("connKey", 42L);
    }

    @Test
    void processDoesNotPutConnectionMetadataWhenConnectionsEmpty() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());
        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(null);

        TaskExecution result = processor.process(taskExecution);

        assertThat(result.getMetadata()
            .get(MetadataConstants.CONNECTION_IDS)).isNull();
    }

    @Test
    void processDoesNotSetResumeMetadataWhenSampleOutputIsNotMap() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());

        WorkflowNodeOutputDTO workflowNodeOutputDTO = new WorkflowNodeOutputDTO(
            null, null, new OutputResponse(null, "not-a-map", null), false, null, false, null, TASK_NAME);

        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(workflowNodeOutputDTO);

        TaskExecution result = processor.process(taskExecution);

        assertThat(result.getMetadata()
            .get(MetadataConstants.RESUME_DATA)).isNull();
        assertThat(result.getMetadata()
            .get(MetadataConstants.SUSPEND)).isNull();
    }

    @Test
    void processSetsResumeAndSuspendMetadataWhenSampleOutputHasResumedTrue() {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();

        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());

        Map<String, Object> resumeData = Map.of("key", "value");
        ResumeResponse resumeResponse = ResumeResponse.of(resumeData);

        WorkflowNodeOutputDTO workflowNodeOutputDTO = new WorkflowNodeOutputDTO(
            null, null, new OutputResponse(null, resumeResponse, null), false, null, false, null, TASK_NAME);

        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(workflowNodeOutputDTO);

        TaskExecution result = processor.process(taskExecution);

        assertThat(result.getMetadata()
            .get(MetadataConstants.RESUME_DATA)).isEqualTo(resumeData);
        assertThat(result.getMetadata()
            .get(MetadataConstants.SUSPEND)).isInstanceOf(ActionContext.Suspend.class);
    }

    @Test
    void testPausableRunKeepsTheSampleOutputResumeOfAWaitStep() {
        Job job = mockJob(true);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());

        Map<String, Object> resumeData = Map.of("key", "value");

        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(createResumedWorkflowNodeOutputDTO(resumeData));

        TaskExecution result = processor.process(createTaskExecution("wait/v1/onWebhookCall"));

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.PAUSABLE_TEST_RUN)).isEqualTo(true);
        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isEqualTo(resumeData);
        assertThat(metadata.get(MetadataConstants.SUSPEND)).isInstanceOf(ActionContext.Suspend.class);
    }

    @Test
    void testPausableRunSkipsTheSampleOutputResumeOfAnApprovalStep() {
        assertPausableRunSkipsTheSampleOutputResume("approval/v1/requestApproval");
    }

    @Test
    void testPausableRunSkipsTheSampleOutputResumeOfAnAiAgentStep() {
        assertPausableRunSkipsTheSampleOutputResume("aiAgent/v1/chat");
    }

    @Test
    void testPausableRunSkipsTheSampleOutputResumeOfAnAskAndWaitStep() {
        assertPausableRunSkipsTheSampleOutputResume("wait/v1/askAndWait");
    }

    @Test
    void testSampleOutputDoesNotReplaceARealResume() {
        Job job = mockJob(true);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());
        lenient().when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(createResumedWorkflowNodeOutputDTO(Map.of("key", "sample")));

        ActionContext.Suspend suspend = new ActionContext.Suspend(Map.of("key", "value"), null);
        Map<String, Object> resumeData = Map.of("key", "real");

        TaskExecution taskExecution = createTaskExecution("wait/v1/onWebhookCall");

        taskExecution.putMetadata(MetadataConstants.SUSPEND, suspend);
        taskExecution.putMetadata(MetadataConstants.RESUME_DATA, resumeData);

        TaskExecution result = processor.process(taskExecution);

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isEqualTo(resumeData);
        assertThat(metadata.get(MetadataConstants.SUSPEND)).isEqualTo(suspend);
    }

    @Test
    void testResumedTaskIsNotHandledYet() {
        Job job = mockJob(true);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());

        TaskExecution taskExecution = createTaskExecution();

        taskExecution.setHandled(true);

        TaskExecution result = processor.process(taskExecution);

        assertThat(result.isHandled()).isFalse();
    }

    @Test
    void testRunWithoutPausableKeepsTheSampleOutputResume() {
        Job job = mockJob(false);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());

        Map<String, Object> resumeData = Map.of("key", "value");

        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(createResumedWorkflowNodeOutputDTO(resumeData));

        TaskExecution result = processor.process(createTaskExecution());

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.PAUSABLE_TEST_RUN)).isNull();
        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isEqualTo(resumeData);
        assertThat(metadata.get(MetadataConstants.SUSPEND)).isInstanceOf(ActionContext.Suspend.class);
    }

    @Test
    void testTransientRunUsesTheRealWorkflowIdForOutputsConnectionsAndWorkflowId() {
        Job job = createTransientJob(Environment.DEVELOPMENT.ordinal());

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of(new WorkflowTestConfigurationConnection(42L, "connKey", TASK_NAME)));

        Map<String, Object> resumeData = Map.of("key", "value");

        when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
                .thenReturn(createResumedWorkflowNodeOutputDTO(resumeData));

        TaskExecution result = processor.process(createTaskExecution());

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.WORKFLOW_ID)).isEqualTo(WORKFLOW_ID);
        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS)).isEqualTo(Map.of("connKey", 42L));
        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isEqualTo(resumeData);
    }

    @Test
    void testTransientRunUsesTheRequestEnvironment() {
        Job job = createTransientJob(10L);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 10))
            .thenReturn(List.of(new WorkflowTestConfigurationConnection(42L, "connKey", TASK_NAME)));
        when(workflowNodeOutputFacade.getWorkflowNodeOutput(WORKFLOW_ID, TASK_NAME, 10))
            .thenReturn(null);

        TaskExecution result = processor.process(createTaskExecution());

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.ENVIRONMENT_ID)).isEqualTo(10);
        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS)).isEqualTo(Map.of("connKey", 42L));
    }

    private static Job createTransientJob(Number environmentId) {
        Job job = new Job();

        job.setId(JOB_ID);
        job.setMetadata(
            Map.of(
                MetadataConstants.TEST_RUN_WORKFLOW_ID, WORKFLOW_ID, MetadataConstants.TEST_RUN_ENVIRONMENT_ID,
                environmentId));
        job.setWorkflowId("aiAgentTest:00000000-0000-0000-0000-000000000000");

        return job;
    }

    private void assertPausableRunSkipsTheSampleOutputResume(String type) {
        Job job = mockJob(true);

        when(jobService.getJob(JOB_ID)).thenReturn(job);
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections(WORKFLOW_ID, TASK_NAME, 0))
            .thenReturn(List.of());
        lenient().when(workflowNodeOutputFacade.getWorkflowNodeOutput(
            WORKFLOW_ID, TASK_NAME, Environment.DEVELOPMENT.ordinal()))
            .thenReturn(createResumedWorkflowNodeOutputDTO(Map.of("key", "value")));

        TaskExecution result = processor.process(createTaskExecution(type));

        Map<String, ?> metadata = result.getMetadata();

        assertThat(metadata.get(MetadataConstants.PAUSABLE_TEST_RUN)).isEqualTo(true);
        assertThat(metadata.get(MetadataConstants.RESUME_DATA)).isNull();
        assertThat(metadata.get(MetadataConstants.SUSPEND)).isNull();
    }

    private static WorkflowNodeOutputDTO createResumedWorkflowNodeOutputDTO(Map<String, Object> resumeData) {
        return new WorkflowNodeOutputDTO(
            null, null, new OutputResponse(null, ResumeResponse.of(resumeData), null), false, null, false, null,
            TASK_NAME);
    }

    private static TaskExecution createTaskExecution() {
        return createTaskExecution(null);
    }

    private static TaskExecution createTaskExecution(@Nullable String type) {
        WorkflowTask workflowTask = mock(WorkflowTask.class);

        when(workflowTask.getName()).thenReturn(TASK_NAME);
        lenient().when(workflowTask.getType())
            .thenReturn(type);

        return TaskExecution.builder()
            .jobId(JOB_ID)
            .workflowTask(workflowTask)
            .build();
    }

    private static Job mockJob(boolean pausableTestRun) {
        Job job = mock(Job.class);

        when(job.getWorkflowId()).thenReturn(WORKFLOW_ID);
        lenient().when(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN))
            .thenReturn(pausableTestRun);

        return job;
    }
}
