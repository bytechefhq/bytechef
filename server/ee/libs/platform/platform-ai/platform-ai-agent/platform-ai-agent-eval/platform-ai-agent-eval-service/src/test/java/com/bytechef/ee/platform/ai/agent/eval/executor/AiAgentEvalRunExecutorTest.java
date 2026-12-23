/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.judge.AiAgentJudgeFactory;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalRunExecutorTest {

    private static final String WORKFLOW_DEFINITION = """
        {
            "tasks": [
                {
                    "name": "aiAgent_1",
                    "type": "aiAgent/v1/chat",
                    "clusterElements": {
                        "model": {
                            "name": "openAi_1",
                            "type": "openAi/v1/model",
                            "parameters": {
                                "model": "gpt-5"
                            }
                        }
                    }
                }
            ]
        }
        """;

    private final AiAgentEvalRunService agentEvalRunService = mock(AiAgentEvalRunService.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkflowTestConfigurationService workflowTestConfigurationService =
        mock(WorkflowTestConfigurationService.class);
    private final ModelFunction modelFunction = mock(ModelFunction.class);

    private final AiAgentEvalRunExecutor aiAgentEvalRunExecutor = new AiAgentEvalRunExecutor(
        mock(AiAgentEvalFileStorage.class), mock(AiAgentEvalResultService.class), agentEvalRunService,
        mock(AiAgentEvalScenarioService.class), mock(AiAgentJudgeFactory.class), mock(AiAgentJudgeService.class),
        mock(AiAgentJudgeVerdictService.class), mock(AiAgentScenarioJudgeService.class),
        mock(AiAgentScenarioToolSimulationService.class), mock(AiAgentTestFacade.class),
        clusterElementDefinitionService, connectionService, workflowService, workflowTestConfigurationService);

    @Test
    void testExecuteRunUsesTheTestConnectionOfTheAgentModel() throws Exception {
        mockAgent(
            List.of(
                new WorkflowTestConfigurationConnection(1L, "slack_1", "aiAgent_1"),
                new WorkflowTestConfigurationConnection(2L, "openAi_1", "aiAgent_1")));

        aiAgentEvalRunExecutor.executeRunAsync(5L, List.of(), List.of());

        verify(modelFunction).apply(
            argThat(parameters -> "gpt-5".equals(parameters.getString("model"))),
            argThat(parameters -> "secret".equals(parameters.getString("token"))), eq(false));
    }

    @Test
    void testExecuteRunBuildsNoModelWithoutATestConnectionOfTheAgentModel() throws Exception {
        mockAgent(List.of(new WorkflowTestConfigurationConnection(1L, "slack_1", "aiAgent_1")));

        aiAgentEvalRunExecutor.executeRunAsync(5L, List.of(), List.of());

        verify(modelFunction, never()).apply(any(Parameters.class), any(Parameters.class), eq(false));
    }

    private void mockAgent(List<WorkflowTestConfigurationConnection> connections) throws Exception {
        Connection connection = mock(Connection.class);

        doReturn(Map.of("token", "secret")).when(connection)
            .getParameters();

        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setAgentEvalTestId(7L);
        aiAgentEvalRun.setEnvironmentId(0L);
        aiAgentEvalRun.setWorkflowId("workflow1");
        aiAgentEvalRun.setWorkflowNodeName("aiAgent_1");

        when(agentEvalRunService.getAgentEvalRun(5L)).thenReturn(aiAgentEvalRun);
        when(agentEvalRunService.updateAgentEvalRun(aiAgentEvalRun)).thenReturn(aiAgentEvalRun);
        when(clusterElementDefinitionService.getClusterElement("openAi", 1, "model")).thenReturn(modelFunction);
        when(connectionService.getConnection(2L)).thenReturn(connection);
        doReturn(mock(ChatModel.class)).when(modelFunction)
            .apply(any(Parameters.class), any(Parameters.class), eq(false));
        when(workflowService.getWorkflow("workflow1")).thenReturn(
            new Workflow("workflow1", WORKFLOW_DEFINITION, Workflow.Format.JSON));
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections("workflow1", "aiAgent_1", 0L))
            .thenReturn(connections);
    }
}
