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

package com.bytechef.platform.workflow.test.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class TransientTestWorkflowServiceTest {

    private static final String DEFINITION = """
        {"tasks": []}
        """;
    private static final String SAVED_WORKFLOW_ID = "workflow1";

    private final TransientTestWorkflows transientTestWorkflows = new TransientTestWorkflows();

    @Mock
    private WorkflowService workflowService;

    private TransientTestWorkflowService transientTestWorkflowService;

    @BeforeEach
    void beforeEach() {
        transientTestWorkflowService = new TransientTestWorkflowService(transientTestWorkflows, workflowService);
    }

    @Test
    void testTransientIdsComeFromTheRegistry() {
        String id = transientTestWorkflows.register(DEFINITION);

        Workflow workflow = transientTestWorkflowService.getWorkflow(id);

        assertThat(workflow.getId()).isEqualTo(id);
        verifyNoInteractions(workflowService);
    }

    @Test
    void testOtherIdsGoToTheDelegate() {
        Workflow savedWorkflow = createSavedWorkflow();

        when(workflowService.getWorkflow(SAVED_WORKFLOW_ID)).thenReturn(savedWorkflow);

        assertThat(transientTestWorkflowService.getWorkflow(SAVED_WORKFLOW_ID)).isSameAs(savedWorkflow);

        transientTestWorkflowService.refreshCache(SAVED_WORKFLOW_ID);

        verify(workflowService).refreshCache(SAVED_WORKFLOW_ID);
    }

    @Test
    void testFetchWorkflowToo() {
        String id = transientTestWorkflows.register(DEFINITION);
        Workflow savedWorkflow = createSavedWorkflow();

        when(workflowService.fetchWorkflow(SAVED_WORKFLOW_ID)).thenReturn(Optional.of(savedWorkflow));

        assertThat(transientTestWorkflowService.fetchWorkflow(id))
            .hasValueSatisfying(workflow -> assertThat(workflow.getId()).isEqualTo(id));
        assertThat(transientTestWorkflowService.fetchWorkflow(SAVED_WORKFLOW_ID)).containsSame(savedWorkflow);
    }

    @Test
    void testGetWorkflowsMixesTransientAndSavedIds() {
        String id = transientTestWorkflows.register(DEFINITION);
        Workflow savedWorkflow = createSavedWorkflow();

        when(workflowService.getWorkflows(List.of(SAVED_WORKFLOW_ID))).thenReturn(List.of(savedWorkflow));

        List<Workflow> workflows = transientTestWorkflowService.getWorkflows(List.of(id, SAVED_WORKFLOW_ID));

        assertThat(workflows)
            .extracting(Workflow::getId)
            .containsExactlyInAnyOrder(id, SAVED_WORKFLOW_ID);
    }

    private static Workflow createSavedWorkflow() {
        return new Workflow(SAVED_WORKFLOW_ID, DEFINITION, Workflow.Format.JSON);
    }
}
