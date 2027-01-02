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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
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
    void testIdempotencyKeyIsPassedToExecutePerform() throws TaskExecutionException {
        ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);

        ComponentTaskHandler componentTaskHandler = new ComponentTaskHandler(
            "example", 1, "perform", actionDefinitionFacade);

        TaskExecution taskExecution = TaskExecution.builder()
            .idempotencyKey("step-key")
            .jobId(1L)
            .workflowTask(mock(WorkflowTask.class))
            .build();

        componentTaskHandler.handle(taskExecution);

        verify(actionDefinitionFacade).executePerform(
            eq("example"), eq(1), eq("perform"), any(), any(), eq(1L), any(), any(), any(), any(), any(), any(),
            any(), anyBoolean(), any(), any(), any(), eq(false), eq("step-key"));
    }
}
