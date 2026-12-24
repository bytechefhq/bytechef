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

package com.bytechef.platform.component.task.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.task.TaskKey;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class ComponentTaskHandlerTest {

    @Disabled
    @Test
    public void testHandle() {
        // TODO
    }

    @Test
    void testPausableMetadataIsPassedToExecutePerform() throws TaskExecutionException {
        ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);

        ComponentTaskHandler componentTaskHandler = new ComponentTaskHandler(
            "example", 1, "perform", actionDefinitionFacade);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(1L)
            .workflowTask(mock(WorkflowTask.class))
            .build();

        taskExecution.putMetadata(MetadataConstants.PAUSABLE_TEST_RUN, true);

        componentTaskHandler.handle(taskExecution);

        verify(actionDefinitionFacade).executePerform(
            eq("example"), eq(1), eq("perform"), any(), any(), eq(1L), any(), any(), any(), any(), any(), any(),
            any(), anyBoolean(), any(), any(), any(), eq(true), any());
    }

    @Test
    void testARetryHasTheTaskKeyOfTheFirstTry() throws TaskExecutionException {
        ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);

        ComponentTaskHandler componentTaskHandler = new ComponentTaskHandler(
            "example", 1, "perform", actionDefinitionFacade);

        for (long id = 10; id < 12; id++) {
            WorkflowTask workflowTask = mock(WorkflowTask.class);

            when(workflowTask.getName()).thenReturn("example_1");

            TaskExecution taskExecution = TaskExecution.builder()
                .id(id)
                .jobId(1L)
                .parentId(5L)
                .taskNumber(2)
                .workflowTask(workflowTask)
                .build();

            componentTaskHandler.handle(taskExecution);
        }

        verify(actionDefinitionFacade, times(2)).executePerform(
            any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            anyBoolean(), any(), any(), any(), anyBoolean(), eq(new TaskKey("5/2/example_1")));
    }

    @Test
    void testTheTaskKeyHasThePathAndTheEarlierJobsOfASubflow() throws TaskExecutionException {
        ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);

        ComponentTaskHandler componentTaskHandler = new ComponentTaskHandler(
            "example", 1, "perform", actionDefinitionFacade);

        TaskExecution taskExecution = TaskExecution.builder()
            .id(10L)
            .jobId(3L)
            .workflowTask(mock(WorkflowTask.class))
            .build();

        // the message broker turns small numbers into integers

        taskExecution.putMetadata(MetadataConstants.EARLIER_JOB_IDS, List.of(2, 1));
        taskExecution.putMetadata(MetadataConstants.TASK_PATH, "0:example_1");

        componentTaskHandler.handle(taskExecution);

        verify(actionDefinitionFacade).executePerform(
            any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            anyBoolean(), any(), any(), any(), anyBoolean(),
            eq(new TaskKey(ActionContextAware.TASK_PATH_PREFIX + "0:example_1", List.of(2L, 1L))));
    }
}
