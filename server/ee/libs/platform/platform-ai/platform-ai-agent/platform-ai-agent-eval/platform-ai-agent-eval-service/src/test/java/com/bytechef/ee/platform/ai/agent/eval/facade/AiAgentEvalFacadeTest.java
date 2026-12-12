/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalAgentDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalAgentElementDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalConfigurationDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalTestService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalFacadeTest {

    private static final String NODE_NAME = "aiAgent_1";
    private static final String PROVIDER_WORKFLOW_ID = "workflow3";
    private static final String WORKFLOW_ID = "workflow1";
    private static final String DEFINITION = """
        {
            "label": "Support",
            "tasks": [
                {
                    "name": "aiAgent_1",
                    "type": "aiAgent/v1/chat",
                    "parameters": {"systemPrompt": "Be polite"},
                    "clusterElements": {
                        "tools": [
                            {"name": "httpClient_1", "type": "httpClient/v1/post", "parameters": {}}
                        ]
                    }
                }
            ]
        }
        """;
    private static final String PROVIDER_DEFINITION = """
        {
            "label": "Support",
            "tasks": [
                {
                    "name": "aiAgent_1",
                    "type": "aiAgent/v1/chat",
                    "parameters": {},
                    "clusterElements": {
                        "tools": [
                            {"name": "httpClient_1", "type": "httpClient/v1/post", "parameters": {}},
                            {"name": "mcpClient_1", "type": "mcpClient/v1/mcpTools", "parameters": {}}
                        ]
                    }
                }
            ]
        }
        """;

    private final AiAgentEvalFileStorage aiAgentEvalFileStorage = mock(AiAgentEvalFileStorage.class);
    private final AiAgentEvalResultService aiAgentEvalResultService = mock(AiAgentEvalResultService.class);
    private final AiAgentEvalRunFacade aiAgentEvalRunFacade = mock(AiAgentEvalRunFacade.class);
    private final AiAgentEvalRunService aiAgentEvalRunService = mock(AiAgentEvalRunService.class);
    private final AiAgentEvalScenarioService aiAgentEvalScenarioService = mock(AiAgentEvalScenarioService.class);
    private final AiAgentEvalTestService aiAgentEvalTestService = mock(AiAgentEvalTestService.class);
    private final AiAgentJudgeService aiAgentJudgeService = mock(AiAgentJudgeService.class);
    private final AiAgentJudgeVerdictService aiAgentJudgeVerdictService = mock(AiAgentJudgeVerdictService.class);
    private final AiAgentScenarioJudgeService aiAgentScenarioJudgeService = mock(AiAgentScenarioJudgeService.class);
    private final AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService =
        mock(AiAgentScenarioToolSimulationService.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private AiAgentEvalFacade aiAgentEvalFacade;

    @BeforeEach
    void setUp() {
        aiAgentEvalFacade = new AiAgentEvalFacadeImpl(
            aiAgentEvalFileStorage, aiAgentEvalResultService, aiAgentEvalRunFacade, aiAgentEvalRunService,
            aiAgentEvalScenarioService, aiAgentEvalTestService, aiAgentJudgeService, aiAgentJudgeVerdictService,
            aiAgentScenarioJudgeService, aiAgentScenarioToolSimulationService, clusterElementDefinitionService,
            workflowService);

        Workflow workflow = new Workflow(WORKFLOW_ID, DEFINITION, Workflow.Format.JSON);

        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);

        Workflow providerWorkflow = new Workflow(PROVIDER_WORKFLOW_ID, PROVIDER_DEFINITION, Workflow.Format.JSON);

        when(workflowService.getWorkflow(PROVIDER_WORKFLOW_ID)).thenReturn(providerWorkflow);

        ClusterElementDefinition toolDefinition = mock(ClusterElementDefinition.class);
        ClusterElementDefinition toolsProviderDefinition = mock(ClusterElementDefinition.class);

        when(toolsProviderDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition(any(), anyInt(), any()))
            .thenReturn(toolDefinition);
        when(clusterElementDefinitionService.getClusterElementDefinition(eq("mcpClient"), anyInt(), any()))
            .thenReturn(toolsProviderDefinition);
        when(aiAgentEvalTestService.getAgentEvalTest(anyLong())).thenReturn(test(WORKFLOW_ID));
        when(aiAgentEvalScenarioService.createAiAgentEvalScenario(any())).thenAnswer(invocation -> {
            AiAgentEvalScenario aiAgentEvalScenario = invocation.getArgument(0);

            aiAgentEvalScenario.setId(5L);

            return aiAgentEvalScenario;
        });
        when(aiAgentScenarioJudgeService.createAiAgentScenarioJudge(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
        when(aiAgentScenarioToolSimulationService.createAiAgentScenarioToolSimulation(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
    }

    @Test
    void testGetConfigurationReportsTheToolNamesOfTheAgent() {
        AiAgentEvalConfigurationDTO configuration = aiAgentEvalFacade.getConfiguration(WORKFLOW_ID, NODE_NAME);

        AiAgentEvalAgentDTO agent = configuration.agent();

        Map<String, ?> parameters = agent.parameters();

        assertThat(parameters.get("systemPrompt")).isEqualTo("Be polite");
        assertThat(agent.elements()).extracting(AiAgentEvalAgentElementDTO::toolName)
            .containsExactly("HTTPCLIENT_POST");
    }

    @Test
    void testGetConfigurationMarksToolsProviders() {
        AiAgentEvalConfigurationDTO configuration = aiAgentEvalFacade.getConfiguration(PROVIDER_WORKFLOW_ID, NODE_NAME);

        AiAgentEvalAgentDTO agent = configuration.agent();

        assertThat(agent.elements())
            .extracting(AiAgentEvalAgentElementDTO::toolName, AiAgentEvalAgentElementDTO::toolsProvider)
            .containsExactly(tuple("HTTPCLIENT_POST", false), tuple(null, true));
    }

    @Test
    void testSaveToolSimulationAcceptsAToolOfAToolsProvider() {
        when(aiAgentEvalTestService.getAgentEvalTest(anyLong())).thenReturn(test(PROVIDER_WORKFLOW_ID));
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        AiAgentScenarioToolSimulation toolSimulation = aiAgentEvalFacade.saveToolSimulation(
            PROVIDER_WORKFLOW_ID, 5L, new AiAgentToolSimulationInputDTO("search_issues", "Return two issues", null));

        assertThat(toolSimulation.getToolName()).isEqualTo("search_issues");
    }

    @Test
    void testGetConfigurationRejectsAnUnknownNode() {
        assertThatThrownBy(() -> aiAgentEvalFacade.getConfiguration(WORKFLOW_ID, "aiAgent_2"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("aiAgent_2");
    }

    @Test
    void testCreateScenariosSavesJudgesAndToolSimulations() {
        List<AiAgentEvalScenarioDTO> scenarios = aiAgentEvalFacade.createScenarios(
            WORKFLOW_ID, 1L,
            List.of(
                new AiAgentEvalScenarioInputDTO(
                    "Angry customer", AiAgentScenarioType.MULTI_TURN, null, null, "An angry customer", 4, 2,
                    List.of(judgeInput("Polite")),
                    List.of(new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", "Return an order", null)))));

        assertThat(scenarios).hasSize(1);

        AiAgentEvalScenarioDTO scenarioDTO = scenarios.getFirst();

        AiAgentEvalScenario aiAgentEvalScenario = scenarioDTO.scenario();

        assertThat(aiAgentEvalScenario.getMaxTurns()).isEqualTo(4);
        assertThat(aiAgentEvalScenario.getNumberOfRuns()).isEqualTo(2);
        assertThat(scenarioDTO.judges()).extracting(AiAgentScenarioJudge::getAgentEvalScenarioId)
            .containsExactly(5L);
        assertThat(scenarioDTO.toolSimulations()).extracting(AiAgentScenarioToolSimulation::getToolName)
            .containsExactly("HTTPCLIENT_POST");
    }

    @Test
    void testCreateScenariosRejectsAnIncompleteScenario() {
        assertScenarioRejected(
            new AiAgentEvalScenarioInputDTO(
                "No message", AiAgentScenarioType.SINGLE_TURN, " ", null, null, null, null, null, null),
            "needs a userMessage");
        assertScenarioRejected(
            new AiAgentEvalScenarioInputDTO(
                "No persona", AiAgentScenarioType.MULTI_TURN, "Hi", null, null, null, null, null, null),
            "needs a personaPrompt");
        assertScenarioRejected(
            new AiAgentEvalScenarioInputDTO(
                "Too long", AiAgentScenarioType.MULTI_TURN, null, null, "A customer", 51, null, null, null),
            "maxTurns");
        assertScenarioRejected(
            new AiAgentEvalScenarioInputDTO(
                "Too many", AiAgentScenarioType.SINGLE_TURN, "Hi", null, null, null, 21, null, null),
            "numberOfRuns");

        verify(aiAgentEvalScenarioService, never()).createAiAgentEvalScenario(any());
    }

    @Test
    void testCreateScenarioJudgeRejectsTheNameOfAnAgentJudge() {
        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setId(3L);
        aiAgentJudge.setName("Polite");

        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());
        when(aiAgentJudgeService.getAgentJudges(WORKFLOW_ID, NODE_NAME)).thenReturn(List.of(aiAgentJudge));

        assertThatThrownBy(() -> aiAgentEvalFacade.createScenarioJudge(WORKFLOW_ID, 5L, judgeInput("Polite"), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("already exists");
    }

    @Test
    void testSaveToolSimulationRejectsAToolTheAgentDoesNotHave() {
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        assertThatThrownBy(
            () -> aiAgentEvalFacade.saveToolSimulation(
                WORKFLOW_ID, 5L, new AiAgentToolSimulationInputDTO("httpClient", "Return an order", null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("HTTPCLIENT_POST");
    }

    @Test
    void testEntitiesOfAnotherWorkflowAreRejected() {
        when(aiAgentEvalTestService.getAgentEvalTest(1L)).thenReturn(test("workflow2"));
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        AiAgentEvalRun aiAgentEvalRun = mock(AiAgentEvalRun.class);

        when(aiAgentEvalRun.getWorkflowId()).thenReturn("workflow2");
        when(aiAgentEvalRunService.getAgentEvalRun(9L)).thenReturn(aiAgentEvalRun);

        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setWorkflowId("workflow2");

        when(aiAgentJudgeService.getAgentJudge(3L)).thenReturn(aiAgentJudge);

        AiAgentEvalResult aiAgentEvalResult = mock(AiAgentEvalResult.class);

        when(aiAgentEvalResult.getAgentEvalRunId()).thenReturn(9L);
        when(aiAgentEvalResultService.getAgentEvalResult(4L)).thenReturn(aiAgentEvalResult);

        assertNotOwned(() -> aiAgentEvalFacade.deleteTest(WORKFLOW_ID, 1L));
        assertNotOwned(() -> aiAgentEvalFacade.getTest(WORKFLOW_ID, 1L));
        assertNotOwned(() -> aiAgentEvalFacade.getEvalRun(WORKFLOW_ID, 9L));
        assertNotOwned(() -> aiAgentEvalFacade.getResult(WORKFLOW_ID, 4L));
        assertNotOwned(() -> aiAgentEvalFacade.cancelRun(WORKFLOW_ID, 9L));
        assertNotOwned(() -> aiAgentEvalFacade.deleteScenario(WORKFLOW_ID, 5L));
        assertNotOwned(() -> aiAgentEvalFacade.deleteAgentJudge(WORKFLOW_ID, 3L));
        assertNotOwned(() -> aiAgentEvalFacade.getRun(WORKFLOW_ID, 9L));
        assertNotOwned(() -> aiAgentEvalFacade.getRuns(WORKFLOW_ID, 1L));

        verify(aiAgentEvalTestService, never()).deleteAiAgentEvalTest(anyLong());
        verify(aiAgentEvalScenarioService, never()).deleteAiAgentEvalScenario(anyLong());
        verify(aiAgentJudgeService, never()).deleteAiAgentJudge(anyLong());
        verify(aiAgentEvalRunFacade, never()).cancelEvalRun(anyLong());
    }

    @Test
    void testUpdateToolSimulationRejectsAToolTheAgentDoesNotHave() {
        AiAgentScenarioToolSimulation toolSimulation = new AiAgentScenarioToolSimulation();

        toolSimulation.setAgentEvalScenarioId(5L);

        when(aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulation(8L)).thenReturn(toolSimulation);
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateToolSimulation(
                WORKFLOW_ID, 8L, new AiAgentToolSimulationInputDTO("httpClient", null, null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("HTTPCLIENT_POST");

        verify(aiAgentScenarioToolSimulationService, never()).updateAiAgentScenarioToolSimulation(any());
    }

    @Test
    void testUpdateToolSimulationRejectsAToolTheScenarioAlreadySimulates() {
        AiAgentScenarioToolSimulation toolSimulation = toolSimulation(8L, "OTHER_TOOL");
        AiAgentScenarioToolSimulation siblingToolSimulation = toolSimulation(9L, "HTTPCLIENT_POST");

        when(aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulation(8L)).thenReturn(toolSimulation);
        when(aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulations(5L))
            .thenReturn(List.of(toolSimulation, siblingToolSimulation));
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateToolSimulation(
                WORKFLOW_ID, 8L, new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", null, null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already simulates");

        verify(aiAgentScenarioToolSimulationService, never()).updateAiAgentScenarioToolSimulation(any());
    }

    @Test
    void testUpdateToolSimulationSavesTheChanges() {
        AiAgentScenarioToolSimulation toolSimulation = toolSimulation(8L, "HTTPCLIENT_POST");

        when(aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulation(8L)).thenReturn(toolSimulation);
        when(aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulations(5L))
            .thenReturn(List.of(toolSimulation));
        when(aiAgentScenarioToolSimulationService.updateAiAgentScenarioToolSimulation(any())).thenAnswer(
            invocation -> invocation.getArgument(0));
        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(scenario());

        AiAgentScenarioToolSimulation updatedToolSimulation = aiAgentEvalFacade.updateToolSimulation(
            WORKFLOW_ID, 8L, new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", "Return an error", ""));

        assertThat(updatedToolSimulation.getResponsePrompt()).isEqualTo("Return an error");
        assertThat(updatedToolSimulation.getSimulationModel()).isNull();
    }

    @Test
    void testUpdateAgentJudgeRejectsATypeChange() {
        when(aiAgentJudgeService.getAgentJudge(3L)).thenReturn(agentJudge());

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateAgentJudge(
                WORKFLOW_ID, 3L, new AiAgentJudgeInputDTO(null, AiAgentJudgeType.STRING_EQUALS, null), false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("cannot change");

        verify(aiAgentJudgeService, never()).updateAiAgentJudge(any());
    }

    @Test
    void testUpdateAgentJudgeChecksTheNameAgainstTheOtherJudges() {
        AiAgentJudge aiAgentJudge = agentJudge();
        AiAgentJudge otherAiAgentJudge = agentJudge();

        otherAiAgentJudge.setId(4L);
        otherAiAgentJudge.setName("Concise");

        when(aiAgentJudgeService.getAgentJudge(3L)).thenReturn(aiAgentJudge);
        when(aiAgentJudgeService.getAgentJudges(WORKFLOW_ID, NODE_NAME))
            .thenReturn(List.of(aiAgentJudge, otherAiAgentJudge));
        when(aiAgentJudgeService.updateAiAgentJudge(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AiAgentJudge updatedAiAgentJudge = aiAgentEvalFacade.updateAgentJudge(
            WORKFLOW_ID, 3L, new AiAgentJudgeInputDTO("Polite", null, Map.of("rule", "Is very polite")), false);

        assertThat(updatedAiAgentJudge.getConfiguration())
            .containsEntry("rule", "Is very polite")
            .containsEntry("model", "gpt");

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateAgentJudge(
                WORKFLOW_ID, 3L, new AiAgentJudgeInputDTO("Concise", null, null), false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already exists");
    }

    @Test
    void testOnlyTheJudgeDialogPicksTheJudgeModel() {
        when(aiAgentJudgeService.createAiAgentJudge(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AiAgentJudgeInputDTO judgeInput = new AiAgentJudgeInputDTO(
            "Polite", AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is polite", "model", "gpt"));

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, judgeInput, true);

        assertThat(aiAgentJudge.getConfiguration()).containsEntry("model", "gpt");

        assertThatThrownBy(() -> aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, judgeInput, false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("'model' cannot be set");
    }

    @Test
    void testStartRunChecksTheScenarios() {
        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(WORKFLOW_ID, 1L, "Run", 0, List.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no scenarios");

        when(aiAgentEvalScenarioService.getAgentEvalScenarios(1L)).thenReturn(List.of(scenario()));

        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(WORKFLOW_ID, 1L, "Run", 0, List.of(6L), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not belong to test 1");

        aiAgentEvalFacade.startRun(WORKFLOW_ID, 1L, "Run", 0, List.of(5L), List.of());

        verify(aiAgentEvalRunFacade).startEvalRun(1L, "Run", 0L, List.of(5L), List.of());
    }

    @Test
    void testUpdateScenarioKeepsOmittedFields() {
        AiAgentEvalScenario aiAgentEvalScenario = scenario();

        aiAgentEvalScenario.setExpectedOutput("An apology");

        when(aiAgentEvalScenarioService.getAgentEvalScenario(5L)).thenReturn(aiAgentEvalScenario);
        when(aiAgentEvalScenarioService.updateAiAgentEvalScenario(any())).thenAnswer(
            invocation -> invocation.getArgument(0));

        AiAgentEvalScenario updatedScenario = aiAgentEvalFacade.updateScenario(
            WORKFLOW_ID, 5L,
            new AiAgentEvalScenarioInputDTO(null, null, null, "", null, null, 3, null, null));

        assertThat(updatedScenario.getUserMessage()).isEqualTo("Hi");
        assertThat(updatedScenario.getExpectedOutput()).isNull();
        assertThat(updatedScenario.getNumberOfRuns()).isEqualTo(3);
    }

    private static void assertNotOwned(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not belong to workflow " + WORKFLOW_ID);
    }

    private void assertScenarioRejected(AiAgentEvalScenarioInputDTO scenarioInput, String message) {
        assertThatThrownBy(() -> aiAgentEvalFacade.createScenarios(WORKFLOW_ID, 1L, List.of(scenarioInput)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    private static AiAgentJudge agentJudge() {
        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setId(3L);
        aiAgentJudge.setWorkflowId(WORKFLOW_ID);
        aiAgentJudge.setWorkflowNodeName(NODE_NAME);
        aiAgentJudge.setName("Polite");
        aiAgentJudge.setType(AiAgentJudgeType.LLM_RULE);
        aiAgentJudge.setConfiguration(Map.of("rule", "Is polite", "model", "gpt"));

        return aiAgentJudge;
    }

    private static AiAgentJudgeInputDTO judgeInput(String name) {
        return new AiAgentJudgeInputDTO(name, AiAgentJudgeType.LLM_RULE, Map.of("rule", "The reply is polite"));
    }

    private static AiAgentEvalScenario scenario() {
        AiAgentEvalScenario aiAgentEvalScenario = new AiAgentEvalScenario();

        aiAgentEvalScenario.setId(5L);
        aiAgentEvalScenario.setAgentEvalTestId(1L);
        aiAgentEvalScenario.setName("Greeting");
        aiAgentEvalScenario.setType(AiAgentScenarioType.SINGLE_TURN);
        aiAgentEvalScenario.setUserMessage("Hi");
        aiAgentEvalScenario.setMaxTurns(10);
        aiAgentEvalScenario.setNumberOfRuns(1);

        return aiAgentEvalScenario;
    }

    private static AiAgentScenarioToolSimulation toolSimulation(long id, String toolName) {
        AiAgentScenarioToolSimulation toolSimulation = new AiAgentScenarioToolSimulation();

        toolSimulation.setId(id);
        toolSimulation.setAgentEvalScenarioId(5L);
        toolSimulation.setToolName(toolName);
        toolSimulation.setResponsePrompt("Return an order");

        return toolSimulation;
    }

    private static AiAgentEvalTest test(String workflowId) {
        AiAgentEvalTest aiAgentEvalTest = new AiAgentEvalTest();

        aiAgentEvalTest.setId(1L);
        aiAgentEvalTest.setWorkflowId(workflowId);
        aiAgentEvalTest.setWorkflowNodeName(NODE_NAME);

        return aiAgentEvalTest;
    }
}
