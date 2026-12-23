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

package com.bytechef.platform.workflow.test.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentTestFacadeTest {

    private final ActionDefinitionFacade actionDefinitionFacade = mock(ActionDefinitionFacade.class);
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade = mock(WorkflowNodeOutputFacade.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final AiAgentTestFacade aiAgentTestFacade = new AiAgentTestFacadeImpl(
        actionDefinitionFacade, SpelEvaluator.create(), mock(EditorTempFileStorage.class),
        mock(TestWorkflowExecutor.class), mock(TransientTestWorkflows.class), workflowNodeOutputFacade,
        workflowService, mock(WorkflowTestConfigurationService.class));

    @Test
    void testExecuteAiAgentActionWithUsageRunsTheAgentsOfAContainer() {
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of(
                "name", "springAgent_1", "type", "springAgent/v1/streamRun", "clusterElements",
                Map.of(
                    "agents",
                    List.of(
                        Map.of("name", "triage", "type", "springAgent/v1/agent"),
                        Map.of(
                            "name", "reply", "type", "springAgent/v1/agent", "parameters",
                            Map.of("userPrompt", "=triage.category"))))));

        Workflow workflow = mock(Workflow.class);

        when(workflow.getTasks(true)).thenReturn(List.of(workflowTask));
        when(workflowService.getWorkflow("workflow1")).thenReturn(workflow);
        when(
            actionDefinitionFacade.executePerform(
                any(), anyInt(), eq("run"), any(), any(), any(), any(), any(), any(), any(), any(), anyLong(), any(),
                anyBoolean(), any(), any(), any()))
                    .thenAnswer(invocation -> {
                        ToolCallHolder.recordAgent(
                            "Triage", () -> ToolCallHolder.record("search", "{}", () -> "found"));

                        return String.valueOf(invocation.<Object>getArgument(10));
                    });

        AiAgentTestResult aiAgentTestResult = aiAgentTestFacade.executeAiAgentActionWithUsage(
            "workflow1", "springAgent_1", 0, "conversation1", "Hi", List.of(), Map.of());

        // only the running container knows what an agent has answered
        assertThat(String.valueOf(aiAgentTestResult.output())).contains(MemberExpressions.EXPRESSION);
        assertThat(aiAgentTestResult.agentReplies()).containsExactly(new AiAgentReply("Triage", "found"));
        assertThat(aiAgentTestResult.toolCalls()).containsExactly(
            new AiAgentToolCall("Triage", "search", "{}", "found"));
    }

    @Test
    void testAnAgentThatReadsThePromptFromTheTriggerGetsTheMessage() {
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of(
                "name", "springAgent_1", "type", "springAgent/v1/streamRun", "parameters",
                Map.of("userPrompt", "${trigger_1.body.message}"), "clusterElements",
                Map.of(
                    "agents",
                    List.of(
                        Map.of(
                            "name", "reply", "type", "springAgent/v1/agent", "parameters",
                            Map.of("userPrompt", "${trigger_1.body.message} from ${trigger_1.body.sender}"))))));

        Workflow workflow = mock(Workflow.class);

        when(workflow.getTasks(true)).thenReturn(List.of(workflowTask));
        when(workflowService.getWorkflow("workflow1")).thenReturn(workflow);
        doReturn(Map.of("trigger_1", Map.of("body", Map.of("message", "sample", "sender", "Ann"))))
            .when(workflowNodeOutputFacade)
            .getPreviousWorkflowNodeSampleOutputs("workflow1", "springAgent_1", 0);
        when(
            actionDefinitionFacade.executePerform(
                any(), anyInt(), eq("run"), any(), any(), any(), any(), any(), any(), any(), any(), anyLong(), any(),
                anyBoolean(), any(), any(), any()))
                    .thenAnswer(invocation -> String.valueOf(invocation.<Object>getArgument(10)));

        Object output = aiAgentTestFacade.executeAiAgentAction(
            "workflow1", "springAgent_1", 0, "conversation1", "Hi", List.of(), Map.of());

        assertThat(String.valueOf(output)).contains("Hi from Ann");
    }
}
