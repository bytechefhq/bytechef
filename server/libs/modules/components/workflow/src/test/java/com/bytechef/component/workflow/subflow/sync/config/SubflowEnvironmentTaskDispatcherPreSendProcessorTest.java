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

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubflowEnvironmentTaskDispatcherPreSendProcessorTest {

    private final JobService jobService = mock(JobService.class);
    private final SubflowEnvironmentTaskDispatcherPreSendProcessor processor =
        new SubflowEnvironmentTaskDispatcherPreSendProcessor(jobService);

    @Test
    void testAStepGetsTheEnvironmentAndTheWorkflowOfItsJob() {
        TaskExecution taskExecution = mockTaskExecution(Map.of(MetadataConstants.ENVIRONMENT_ID, 2));

        assertThat(processor.canProcess(taskExecution)).isTrue();

        TaskExecution processedTaskExecution = processor.process(taskExecution);

        Map<String, ?> metadata = processedTaskExecution.getMetadata();

        assertThat(metadata.get(MetadataConstants.ENVIRONMENT_ID)).isEqualTo(2L);
        assertThat(metadata.get(MetadataConstants.WORKFLOW_ID)).isEqualTo("workflow-1");
    }

    @Test
    void testAStepOfAJobWithoutAnEnvironmentIsNotProcessed() {
        assertThat(processor.canProcess(mockTaskExecution(Map.of()))).isFalse();
    }

    private TaskExecution mockTaskExecution(Map<String, ?> jobMetadata) {
        Job job = new Job();

        job.setMetadata(jobMetadata);
        job.setWorkflowId("workflow-1");

        when(jobService.getJob(1L)).thenReturn(job);

        TaskExecution taskExecution = new TaskExecution();

        taskExecution.setJobId(1L);

        return taskExecution;
    }
}
