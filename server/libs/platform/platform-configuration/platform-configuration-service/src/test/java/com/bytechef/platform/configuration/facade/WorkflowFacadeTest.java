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

package com.bytechef.platform.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowFacadeTest {

    private static final String WORKFLOW_ID = "workflow-1";

    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private WorkflowFacade workflowFacade;

    @BeforeEach
    void beforeEach() {
        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.empty());

        workflowFacade = new WorkflowFacadeImpl(
            mock(ComponentConnectionFacade.class), componentDefinitionService, mock(WorkflowValidatorFacade.class),
            workflowService);
    }

    @Test
    void testWorkflowThatCanPauseHasSseStreamResponse() {
        WorkflowTask agentWithApprovalGate = new WorkflowTask(
            Map.of(
                "name", "agent", "type", "aiAgent/v1/chat",
                "clusterElements", Map.of(
                    "tools", List.of(
                        Map.of(
                            "name", "gate", "type", "aiAgentUtils/v1/approvalGate",
                            "clusterElements", Map.of(
                                "tools", List.of(Map.of("name", "send", "type", "gmail/v1/sendEmail"))))))));

        givenWorkflowTasks(agentWithApprovalGate);

        assertThat(workflowFacade.hasSseStreamResponse(WORKFLOW_ID)).isTrue();
    }

    @Test
    void testWorkflowWithARequestApprovalStepHasSseStreamResponse() {
        givenWorkflowTasks(new WorkflowTask(Map.of("name", "approval", "type", "approval/v1/requestApproval")));

        assertThat(workflowFacade.hasSseStreamResponse(WORKFLOW_ID)).isTrue();
    }

    @Test
    void testWorkflowThatNeitherStreamsNorPausesHasNoSseStreamResponse() {
        givenWorkflowTasks(new WorkflowTask(Map.of("name", "agent", "type", "aiAgent/v1/chat")));

        assertThat(workflowFacade.hasSseStreamResponse(WORKFLOW_ID)).isFalse();
    }

    private void givenWorkflowTasks(WorkflowTask... workflowTasks) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getTasks(true)).thenReturn(List.of(workflowTasks));
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);
    }
}
