/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.judge.AiAgentJudgeFactory;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.AiAgentTestResult;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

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

    private final AiAgentEvalResultService agentEvalResultService = mock(AiAgentEvalResultService.class);
    private final AiAgentEvalRunService agentEvalRunService = mock(AiAgentEvalRunService.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final AiAgentEvalScenarioService agentEvalScenarioService = mock(AiAgentEvalScenarioService.class);
    private final AiAgentJudgeService agentJudgeService = mock(AiAgentJudgeService.class);
    private final AiAgentTestFacade aiAgentTestFacade = mock(AiAgentTestFacade.class);
    private final ChatModel chatModel = mock(ChatModel.class);
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade =
        mock(ClusterElementDefinitionFacade.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkflowTestConfigurationService workflowTestConfigurationService =
        mock(WorkflowTestConfigurationService.class);
    private final ModelFunction modelFunction = mock(ModelFunction.class);

    private final AiAgentEvalRunExecutor aiAgentEvalRunExecutor = new AiAgentEvalRunExecutor(
        mock(AiAgentEvalFileStorage.class), agentEvalResultService, agentEvalRunService, agentEvalScenarioService,
        new AiAgentJudgeFactory(), agentJudgeService, mock(AiAgentJudgeVerdictService.class),
        mock(AiAgentScenarioJudgeService.class), mock(AiAgentScenarioToolSimulationService.class), aiAgentTestFacade,
        clusterElementDefinitionFacade, clusterElementDefinitionService, connectionService, workflowService,
        workflowTestConfigurationService);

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

    @Test
    void testExecuteRunFailsTheResultWhenTheModelOfAJudgeIsDisabled() throws Exception {
        mockScenario(AiAgentJudgeType.LLM_RULE, Map.of("rule", "Polite", "connectionId", 3L));

        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            "Component 'anthropic' is disabled by an administrator and cannot be executed.",
            mock(ErrorType.class));

        doThrow(componentDisabledException).when(clusterElementDefinitionFacade)
            .checkToolEnabled("anthropic", 1, "model");

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.FAILED);
        assertThat(aiAgentEvalResult.getErrorMessage()).contains(
            "Component 'anthropic' is disabled by an administrator");

        verifyNoInteractions(chatModel);
    }

    @Test
    void testExecuteRunFailsTheResultWhenTheAgentModelOfAJudgeIsDisabled() throws Exception {
        mockScenario(AiAgentJudgeType.LLM_RULE, Map.of("rule", "Polite"));

        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            "Component 'openAi' is disabled by an administrator and cannot be executed.",
            mock(ErrorType.class));

        doThrow(componentDisabledException).when(clusterElementDefinitionFacade)
            .checkToolEnabled("openAi", 1, "model");

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.FAILED);
        assertThat(aiAgentEvalResult.getErrorMessage()).contains("Component 'openAi' is disabled by an administrator");

        verifyNoInteractions(chatModel, modelFunction);
    }

    @Test
    void testExecuteRunFailsTheResultWhenTheWorkerCannotCheckTheModelOfAJudge() throws Exception {
        mockScenario(AiAgentJudgeType.LLM_RULE, Map.of("rule", "Polite", "connectionId", 3L));

        doThrow(new IllegalStateException("UNIMPLEMENTED: unknown method")).when(clusterElementDefinitionFacade)
            .checkToolEnabled("anthropic", 1, "model");

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.FAILED);
        assertThat(aiAgentEvalResult.getErrorMessage())
            .contains("could not check whether an administrator disabled")
            .doesNotContain("UNIMPLEMENTED");

        verifyNoInteractions(chatModel);
    }

    @Test
    void testExecuteRunJudgesWithTheAgentModelWhenTheComponentOfAJudgeHasNoModel() throws Exception {
        mockScenario(AiAgentJudgeType.LLM_RULE, Map.of("rule", "Polite", "connectionId", 3L));
        mockMissingModel(1);

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.COMPLETED);

        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void testExecuteRunJudgesWithTheAgentModelWhenTheComponentVersionOfAJudgeIsUnknown() throws Exception {
        mockScenario(
            AiAgentJudgeType.LLM_RULE, Map.of("rule", "Polite", "connectionId", 3L, "componentVersion", 9));
        mockMissingModel(9);

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.COMPLETED);

        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void testExecuteRunJudgesWithoutAModelWhenTheAgentModelIsDisabled() throws Exception {
        mockScenario(AiAgentJudgeType.CONTAINS_TEXT, Map.of("text", "Hello", "mode", "MUST_CONTAIN"));

        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            "disabled", mock(ErrorType.class));

        doThrow(componentDisabledException).when(clusterElementDefinitionFacade)
            .checkToolEnabled("openAi", 1, "model");

        AiAgentEvalResult aiAgentEvalResult = executeRun();

        assertThat(aiAgentEvalResult.getStatus()).isEqualTo(AiAgentEvalResultStatus.COMPLETED);
    }

    private AiAgentEvalResult executeRun() {
        aiAgentEvalRunExecutor.executeRunAsync(5L, List.of(), List.of());

        ArgumentCaptor<AiAgentEvalResult> aiAgentEvalResultCaptor = ArgumentCaptor.forClass(AiAgentEvalResult.class);

        verify(agentEvalResultService).updateAgentEvalResult(aiAgentEvalResultCaptor.capture());

        return aiAgentEvalResultCaptor.getValue();
    }

    private void mockMissingModel(int componentVersion) {
        IllegalArgumentException modelMissingException = new IllegalArgumentException("The model does not exist");

        doThrow(modelMissingException).when(clusterElementDefinitionFacade)
            .checkToolEnabled("anthropic", componentVersion, "model");
        when(clusterElementDefinitionService.getClusterElement("anthropic", componentVersion, "model"))
            .thenThrow(modelMissingException);

        ChatOptions.Builder<?> chatOptionsBuilder = ChatOptions.builder();

        when(chatModel.getOptions()).thenReturn(chatOptionsBuilder.build());
        when(chatModel.call(any(Prompt.class))).thenReturn(
            new ChatResponse(List.of(new Generation(new AssistantMessage("YES")))));
    }

    private void mockScenario(AiAgentJudgeType aiAgentJudgeType, Map<String, Object> configuration) throws Exception {
        mockAgent(List.of(new WorkflowTestConfigurationConnection(2L, "openAi_1", "aiAgent_1")));

        Connection connection = mock(Connection.class);

        when(clusterElementDefinitionService.getClusterElement("anthropic", 1, "model")).thenReturn(modelFunction);
        when(connection.getComponentName()).thenReturn("anthropic");
        when(connection.getConnectionVersion()).thenReturn(1);
        when(connectionService.getConnection(3L)).thenReturn(connection);

        AiAgentEvalScenario aiAgentEvalScenario = new AiAgentEvalScenario();

        aiAgentEvalScenario.setId(9L);
        aiAgentEvalScenario.setName("Greeting");
        aiAgentEvalScenario.setNumberOfRuns(1);
        aiAgentEvalScenario.setType(AiAgentScenarioType.SINGLE_TURN);
        aiAgentEvalScenario.setUserMessage("Hi");

        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setConfiguration(configuration);
        aiAgentJudge.setName("Judge");
        aiAgentJudge.setType(aiAgentJudgeType);

        when(agentEvalResultService.createAgentEvalResult(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
        when(agentEvalResultService.updateAgentEvalResult(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
        when(agentEvalScenarioService.getAgentEvalScenarios(7L)).thenReturn(List.of(aiAgentEvalScenario));
        when(agentJudgeService.getAgentJudges("workflow1", "aiAgent_1")).thenReturn(List.of(aiAgentJudge));
        when(aiAgentTestFacade.executeAiAgentActionWithUsage(any(), any(), anyLong(), any(), any(), any(), any()))
            .thenReturn(new AiAgentTestResult("Hello", 1, 1, List.of(), List.of()));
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
        doReturn(chatModel).when(modelFunction)
            .apply(any(Parameters.class), any(Parameters.class), eq(false));
        when(workflowService.getWorkflow("workflow1")).thenReturn(
            new Workflow("workflow1", WORKFLOW_DEFINITION, Workflow.Format.JSON));
        when(workflowTestConfigurationService.getWorkflowTestConfigurationConnections("workflow1", "aiAgent_1", 0L))
            .thenReturn(connections);
    }
}
