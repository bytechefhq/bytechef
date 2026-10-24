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

package com.bytechef.automation.configuration.subflow;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.definition.BaseProperty;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class SubflowDataSourceTest {

    private static final String WORKFLOW_UUID = "test-workflow-uuid";
    private static final String WORKFLOW_ID = "workflow-id-123";

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    private SubflowDataSourceImpl subflowDataSource;

    @BeforeEach
    void setUp() {
        subflowDataSource = new SubflowDataSourceImpl(projectService, projectWorkflowService, workflowService);
    }

    @Test
    void testGetSubWorkflowInputSchemaReturnsNullWhenNoCallableTrigger() {
        when(projectWorkflowService.getLastWorkflowId(WORKFLOW_UUID)).thenReturn(WORKFLOW_ID);

        Workflow workflow = mock(Workflow.class);

        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);

        try (MockedStatic<WorkflowTrigger> mockedWorkflowTrigger = mockStatic(WorkflowTrigger.class)) {
            mockedWorkflowTrigger.when(() -> WorkflowTrigger.ofEnabled(workflow))
                .thenReturn(List.of());

            BaseProperty.BaseValueProperty<?> result = subflowDataSource.getSubWorkflowInputSchema(WORKFLOW_UUID);

            assertNull(result);
        }
    }

    @Test
    void testGetSubWorkflowInputSchemaReturnsNullWhenNoInputSchema() {
        when(projectWorkflowService.getLastWorkflowId(WORKFLOW_UUID)).thenReturn(WORKFLOW_ID);

        Workflow workflow = mock(Workflow.class);

        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);

        WorkflowTrigger callableTrigger = mock(WorkflowTrigger.class);

        when(callableTrigger.getType()).thenReturn("workflow/v1/newWorkflowCall");
        when(callableTrigger.getParameters()).thenReturn(Map.of());

        try (MockedStatic<WorkflowTrigger> mockedWorkflowTrigger = mockStatic(WorkflowTrigger.class);
            MockedStatic<MapUtils> mockedMapUtils = mockStatic(MapUtils.class)) {

            mockedWorkflowTrigger.when(() -> WorkflowTrigger.ofEnabled(workflow))
                .thenReturn(List.of(callableTrigger));
            mockedMapUtils
                .when(() -> MapUtils.getString(callableTrigger.getParameters(), WorkflowConstants.INPUT_SCHEMA))
                .thenReturn(null);

            BaseProperty.BaseValueProperty<?> result = subflowDataSource.getSubWorkflowInputSchema(WORKFLOW_UUID);

            assertNull(result);
        }
    }

    @Test
    void testGetSubWorkflowOutputSchemaReturnsNullWhenNoCallableResponseTask() {
        when(projectWorkflowService.getLastWorkflowId(WORKFLOW_UUID)).thenReturn(WORKFLOW_ID);

        Workflow workflow = mock(Workflow.class);

        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);
        when(workflow.getTasks(true)).thenReturn(List.of());

        BaseProperty.BaseValueProperty<?> result = subflowDataSource.getSubWorkflowOutputSchema(WORKFLOW_UUID);

        assertNull(result);
    }

    @Test
    void testGetSubWorkflowOutputSchemaReturnsNullWhenNoOutputSchema() {
        when(projectWorkflowService.getLastWorkflowId(WORKFLOW_UUID)).thenReturn(WORKFLOW_ID);

        Workflow workflow = mock(Workflow.class);

        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);

        WorkflowTask callableResponseTask = mock(WorkflowTask.class);

        when(callableResponseTask.getType()).thenReturn("workflow/v1/responseToWorkflowCall");
        when(callableResponseTask.getParameters()).thenReturn(Map.of());
        when(workflow.getTasks(true)).thenReturn(List.of(callableResponseTask));

        try (MockedStatic<MapUtils> mockedMapUtils = mockStatic(MapUtils.class)) {
            mockedMapUtils
                .when(() -> MapUtils.getString(callableResponseTask.getParameters(), WorkflowConstants.OUTPUT_SCHEMA))
                .thenReturn(null);

            BaseProperty.BaseValueProperty<?> result = subflowDataSource.getSubWorkflowOutputSchema(WORKFLOW_UUID);

            assertNull(result);
        }
    }
}
