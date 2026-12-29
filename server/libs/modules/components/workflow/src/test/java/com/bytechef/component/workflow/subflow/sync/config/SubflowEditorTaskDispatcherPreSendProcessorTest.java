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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubflowEditorTaskDispatcherPreSendProcessorTest {

    private final JobService jobService = mock(JobService.class);
    private final WorkflowTestConfigurationService workflowTestConfigurationService =
        mock(WorkflowTestConfigurationService.class);
    private final SubflowEditorTaskDispatcherPreSendProcessor processor =
        new SubflowEditorTaskDispatcherPreSendProcessor(jobService, workflowTestConfigurationService);

    @Test
    void testAStepOfAnEditorRunGetsTheTestConnectionsOfItsWorkflow() {
        TaskExecution taskExecution = mockTaskExecution(
            Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true, MetadataConstants.ENVIRONMENT_ID, 1));

        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections("workflow-1", "aiAgent_1", 1))
            .thenReturn(List.of(new WorkflowTestConfigurationConnection(7L, "ollama_1", "aiAgent_1")));

        assertThat(processor.canProcess(taskExecution)).isTrue();

        TaskExecution processedTaskExecution = processor.process(taskExecution);

        Map<String, ?> metadata = processedTaskExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS)).isEqualTo(Map.of("ollama_1", 7L));
        assertThat(metadata.get(MetadataConstants.EDITOR_ENVIRONMENT)).isEqualTo(true);
    }

    @Test
    void testAStepOfAnEditorRunWithoutAnEnvironmentGetsTheDevelopmentTestConnections() {
        when(
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                "workflow-1", "aiAgent_1", Environment.DEVELOPMENT.ordinal()))
                    .thenReturn(List.of(new WorkflowTestConfigurationConnection(7L, "ollama_1", "aiAgent_1")));

        TaskExecution processedTaskExecution = processor.process(
            mockTaskExecution(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        Map<String, ?> metadata = processedTaskExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS)).isEqualTo(Map.of("ollama_1", 7L));
    }

    @Test
    void testAStepWithoutTestConnectionsGetsNone() {
        TaskExecution processedTaskExecution = processor.process(
            mockTaskExecution(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        Map<String, ?> metadata = processedTaskExecution.getMetadata();

        assertThat(metadata.containsKey(MetadataConstants.CONNECTION_IDS)).isFalse();
    }

    @Test
    void testAStepOfAnEditorRunGetsTheIdOfItsWorkflow() {
        TaskExecution processedTaskExecution = processor.process(
            mockTaskExecution(Map.of(MetadataConstants.EDITOR_ENVIRONMENT, true)));

        Map<String, ?> metadata = processedTaskExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.WORKFLOW_ID)).isEqualTo("workflow-1");
    }

    @Test
    void testAStepOfADeployedRunIsNotProcessed() {
        assertThat(processor.canProcess(mockTaskExecution(Map.of(MetadataConstants.ENVIRONMENT_ID, 1)))).isFalse();
    }

    private TaskExecution mockTaskExecution(Map<String, ?> jobMetadata) {
        Job job = new Job();

        job.setMetadata(jobMetadata);
        job.setWorkflowId("workflow-1");

        when(jobService.getJob(1L)).thenReturn(job);

        WorkflowTask workflowTask = new WorkflowTask(
            Map.of("name", "aiAgent_1", "type", "aiAgent/v1/streamChat"));

        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(workflowTask)
            .build();

        taskExecution.setJobId(1L);

        return taskExecution;
    }
}
