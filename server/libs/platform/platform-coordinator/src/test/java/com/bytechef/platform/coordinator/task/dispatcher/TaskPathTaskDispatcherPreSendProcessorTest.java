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

package com.bytechef.platform.coordinator.task.dispatcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TaskPathTaskDispatcherPreSendProcessorTest {

    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskPathTaskDispatcherPreSendProcessor processor = new TaskPathTaskDispatcherPreSendProcessor(
        taskExecutionService);

    @Test
    void testOnlyASpringAgentInsideAnotherTaskGetsAPath() {
        assertThat(processor.canProcess(createTaskExecution("springAgent/v1/run", 7L))).isTrue();
        assertThat(processor.canProcess(createTaskExecution("springAgent/v1/run", null))).isFalse();
        assertThat(processor.canProcess(createTaskExecution("aiAgent/v1/chat", 7L))).isFalse();
    }

    @Test
    void testARetryKeepsThePathOfItsFirstAttempt() {
        TaskExecution taskExecution = createTaskExecution("springAgent/v1/run", 7L);

        taskExecution.putMetadata(MetadataConstants.TASK_PATH, "1:loop_1/0:springAgent_1:1");

        assertThat(processor.canProcess(taskExecution)).isFalse();
    }

    @Test
    void testThePathIsSentAndSaved() {
        TaskExecution taskExecution = createTaskExecution("springAgent/v1/run", 7L);
        TaskExecution storedTaskExecution = createTaskExecution("springAgent/v1/run", 7L);

        when(taskExecutionService.getTaskExecution(1L)).thenReturn(storedTaskExecution);
        when(taskExecutionService.getTaskPath(1L)).thenReturn("1:loop_1/0:springAgent_1:1");

        TaskExecution processedTaskExecution = processor.process(taskExecution);

        assertThat(processedTaskExecution.getMetadata()
            .get(MetadataConstants.TASK_PATH)).isEqualTo("1:loop_1/0:springAgent_1:1");
        assertThat(storedTaskExecution.getMetadata()
            .get(MetadataConstants.TASK_PATH)).isEqualTo("1:loop_1/0:springAgent_1:1");

        verify(taskExecutionService).update(storedTaskExecution);
    }

    private static TaskExecution createTaskExecution(String type, Long parentId) {
        TaskExecution taskExecution = TaskExecution.builder()
            .parentId(parentId)
            .workflowTask(new WorkflowTask(Map.of("name", "springAgent_1", "type", type)))
            .build();

        taskExecution.setId(1L);

        return taskExecution;
    }
}
