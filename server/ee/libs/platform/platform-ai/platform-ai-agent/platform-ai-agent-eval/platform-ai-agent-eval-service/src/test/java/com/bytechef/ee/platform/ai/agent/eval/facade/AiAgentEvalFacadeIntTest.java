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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.config.AiAgentEvalIntTestConfiguration;
import com.bytechef.ee.platform.ai.agent.eval.config.AiAgentEvalIntTestConfiguration.WorkspaceGrants;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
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
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalResultDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalRunDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTranscriptDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalScenarioRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalTestRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentJudgeRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioJudgeRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioToolSimulationRepository;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = AiAgentEvalIntTestConfiguration.class, properties = "bytechef.edition=ee")
public class AiAgentEvalFacadeIntTest {

    private static final long FOREIGN_CONNECTION_ID = 102L;
    private static final String NODE_NAME = "aiAgent_1";
    private static final long UNRESOLVED_CONNECTION_ID = 103L;
    private static final long PRODUCTION_CONNECTION_ID = 104L;
    private static final long WORKSPACE_CONNECTION_ID = 101L;
    private static final String OTHER_WORKFLOW_ID = "workflow2";
    private static final String PROVIDER_WORKFLOW_ID = "workflow3";
    private static final String WORKFLOW = "Workflow";
    private static final String WORKFLOW_EDIT = "WORKFLOW_EDIT";
    private static final String WORKFLOW_ID = "workflow1";
    private static final String WORKFLOW_VIEW = "WORKFLOW_VIEW";
    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final long WORKSPACE_ID = 1L;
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

    @Autowired
    private AiAgentEvalFacade aiAgentEvalFacade;

    @Autowired
    private AiAgentEvalFileStorage aiAgentEvalFileStorage;

    @Autowired
    private AiAgentEvalResultRepository aiAgentEvalResultRepository;

    @Autowired
    private AiAgentEvalResultService aiAgentEvalResultService;

    @MockitoBean
    private AiAgentEvalRunFacade aiAgentEvalRunFacade;

    @Autowired
    private AiAgentEvalRunRepository aiAgentEvalRunRepository;

    @Autowired
    private AiAgentEvalRunService aiAgentEvalRunService;

    @Autowired
    private AiAgentEvalScenarioRepository aiAgentEvalScenarioRepository;

    @Autowired
    private AiAgentEvalTestRepository aiAgentEvalTestRepository;

    @Autowired
    private AiAgentJudgeRepository aiAgentJudgeRepository;

    @Autowired
    private AiAgentScenarioJudgeRepository aiAgentScenarioJudgeRepository;

    @Autowired
    private AiAgentScenarioToolSimulationRepository aiAgentScenarioToolSimulationRepository;

    @MockitoBean
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @MockitoBean
    private ConnectionService connectionService;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private WorkflowConnectionAccessResolver workflowConnectionAccessResolver;

    @MockitoBean
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceGrants workspaceGrants;

    @BeforeEach
    void beforeEach() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", "n/a", "ROLE_USER"));

        SecurityContextHolder.setContext(securityContext);

        workspaceGrants.grant(WORKSPACE_ID, WORKFLOW_VIEW, WORKFLOW_EDIT);

        when(permissionService.fetchResourceWorkspaceId(WORKFLOW_ID, WORKFLOW))
            .thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(permissionService.fetchResourceWorkspaceId(PROVIDER_WORKFLOW_ID, WORKFLOW))
            .thenReturn(OptionalLong.of(WORKSPACE_ID));
        when(permissionService.fetchResourceWorkspaceId(OTHER_WORKFLOW_ID, WORKFLOW))
            .thenReturn(OptionalLong.of(OTHER_WORKSPACE_ID));

        when(permissionService.hasWorkflowScopeIfProjectWorkflow(anyString(), anyString(), any(Environment.class)))
            .thenAnswer(invocation -> isGranted(invocation.getArgument(0), invocation.getArgument(1)));

        when(workflowService.getWorkflow(WORKFLOW_ID))
            .thenReturn(new Workflow(WORKFLOW_ID, DEFINITION, Workflow.Format.JSON));
        when(workflowService.getWorkflow(OTHER_WORKFLOW_ID))
            .thenReturn(new Workflow(OTHER_WORKFLOW_ID, DEFINITION, Workflow.Format.JSON));
        when(workflowService.getWorkflow(PROVIDER_WORKFLOW_ID))
            .thenReturn(new Workflow(PROVIDER_WORKFLOW_ID, PROVIDER_DEFINITION, Workflow.Format.JSON));

        ClusterElementDefinition toolDefinition = mock(ClusterElementDefinition.class);
        ClusterElementDefinition toolsProviderDefinition = mock(ClusterElementDefinition.class);

        when(toolsProviderDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition(any(), anyInt(), any()))
            .thenReturn(toolDefinition);
        when(clusterElementDefinitionService.getClusterElementDefinition(eq("mcpClient"), anyInt(), any()))
            .thenReturn(toolsProviderDefinition);

        mockConnection(WORKSPACE_CONNECTION_ID, 0, ConnectionAccess.GRANTED);
        mockConnection(FOREIGN_CONNECTION_ID, 0, ConnectionAccess.DENIED);
        mockConnection(UNRESOLVED_CONNECTION_ID, 0, ConnectionAccess.ABSTAIN);
        mockConnection(PRODUCTION_CONNECTION_ID, 1, ConnectionAccess.GRANTED);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        workspaceGrants.revokeAll();

        aiAgentEvalResultRepository.deleteAll();
        aiAgentEvalRunRepository.deleteAll();
        aiAgentScenarioToolSimulationRepository.deleteAll();
        aiAgentScenarioJudgeRepository.deleteAll();
        aiAgentEvalScenarioRepository.deleteAll();
        aiAgentEvalTestRepository.deleteAll();
        aiAgentJudgeRepository.deleteAll();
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
    void testGetConfigurationRejectsAnUnknownNode() {
        assertThatThrownBy(() -> aiAgentEvalFacade.getConfiguration(WORKFLOW_ID, "aiAgent_2"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("aiAgent_2");
    }

    @Test
    void testSaveToolSimulationAcceptsAToolOfAToolsProvider() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(PROVIDER_WORKFLOW_ID);

        AiAgentScenarioToolSimulation toolSimulation = aiAgentEvalFacade.saveToolSimulation(
            aiAgentEvalScenario.getId(), new AiAgentToolSimulationInputDTO("search_issues", "Return two issues", null));

        assertThat(toolSimulation.getToolName()).isEqualTo("search_issues");
    }

    @Test
    void testSaveToolSimulationRejectsAToolTheAgentDoesNotHave() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        assertThatThrownBy(
            () -> aiAgentEvalFacade.saveToolSimulation(
                aiAgentEvalScenario.getId(), new AiAgentToolSimulationInputDTO("httpClient", "Return an order", null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("HTTPCLIENT_POST");

        assertThat(aiAgentScenarioToolSimulationRepository.count()).isZero();
    }

    @Test
    void testCreateScenariosSavesJudgesAndToolSimulations() {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(WORKFLOW_ID, NODE_NAME, "Greetings", null);

        List<AiAgentEvalScenarioDTO> scenarios = aiAgentEvalFacade.createScenarios(
            aiAgentEvalTest.getId(),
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
            .containsExactly(aiAgentEvalScenario.getId());
        assertThat(scenarioDTO.toolSimulations()).extracting(AiAgentScenarioToolSimulation::getToolName)
            .containsExactly("HTTPCLIENT_POST");
        assertThat(aiAgentScenarioJudgeRepository.count()).isEqualTo(1);
        assertThat(aiAgentScenarioToolSimulationRepository.count()).isEqualTo(1);
    }

    @Test
    void testCreateScenariosRejectsAnIncompleteScenario() {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(WORKFLOW_ID, NODE_NAME, "Greetings", null);

        long testId = aiAgentEvalTest.getId();

        assertScenarioRejected(
            testId,
            new AiAgentEvalScenarioInputDTO(
                "No message", AiAgentScenarioType.SINGLE_TURN, " ", null, null, null, null, null, null),
            "needs a userMessage");
        assertScenarioRejected(
            testId,
            new AiAgentEvalScenarioInputDTO(
                "No persona", AiAgentScenarioType.MULTI_TURN, "Hi", null, null, null, null, null, null),
            "needs a personaPrompt");
        assertScenarioRejected(
            testId,
            new AiAgentEvalScenarioInputDTO(
                "Too long", AiAgentScenarioType.MULTI_TURN, null, null, "A customer", 51, null, null, null),
            "maxTurns");
        assertScenarioRejected(
            testId,
            new AiAgentEvalScenarioInputDTO(
                "Too many", AiAgentScenarioType.SINGLE_TURN, "Hi", null, null, null, 21, null, null),
            "numberOfRuns");

        assertThat(aiAgentEvalScenarioRepository.count()).isZero();
    }

    @Test
    void testCreateAgentJudgeRejectsTheNameOfAScenarioJudge() {
        createScenarioWithJudge("Polite");

        assertThatThrownBy(
            () -> aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, judgeInput("Polite"), false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        assertThat(aiAgentEvalFacade.getAgentJudges(WORKFLOW_ID, NODE_NAME)).isEmpty();
    }

    @Test
    void testCreateScenarioJudgeRejectsTheNameOfAnAgentJudge() {
        aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, judgeInput("Polite"), false);

        AiAgentEvalScenarioDTO scenarioDTO = createScenarioWithJudge("Concise");

        AiAgentEvalScenario aiAgentEvalScenario = scenarioDTO.scenario();

        long scenarioId = aiAgentEvalScenario.getId();

        assertThatThrownBy(() -> aiAgentEvalFacade.createScenarioJudge(scenarioId, judgeInput("Polite"), false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("already exists");
    }

    @Test
    void testUpdateAgentJudgeRejectsTheNameOfAScenarioJudge() {
        createScenarioWithJudge("Polite");

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(
            WORKFLOW_ID, NODE_NAME, judgeInput("Concise"), false);

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateAgentJudge(
                aiAgentJudge.getId(), new AiAgentJudgeInputDTO("Polite", null, null), false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already exists");

        AiAgentJudge updatedAiAgentJudge = aiAgentEvalFacade.updateAgentJudge(
            aiAgentJudge.getId(), new AiAgentJudgeInputDTO("Concise", null, null), false);

        assertThat(updatedAiAgentJudge.getName()).isEqualTo("Concise");
    }

    @Test
    void testUpdateAgentJudgeRejectsATypeChange() {
        AiAgentJudge aiAgentJudge = createLlmRuleAgentJudge("Polite");

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateAgentJudge(
                aiAgentJudge.getId(), new AiAgentJudgeInputDTO(null, AiAgentJudgeType.STRING_EQUALS, null), false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("cannot change");

        assertThat(aiAgentJudgeRepository.findById(aiAgentJudge.getId()))
            .hasValueSatisfying(savedAiAgentJudge -> assertThat(savedAiAgentJudge.getType())
                .isEqualTo(AiAgentJudgeType.LLM_RULE));
    }

    @Test
    void testUpdateAgentJudgeChecksTheNameAgainstTheOtherJudges() {
        AiAgentJudge aiAgentJudge = createLlmRuleAgentJudge("Polite");

        createLlmRuleAgentJudge("Concise");

        AiAgentJudge updatedAiAgentJudge = aiAgentEvalFacade.updateAgentJudge(
            aiAgentJudge.getId(), new AiAgentJudgeInputDTO("Polite", null, Map.of("rule", "Is very polite")), false);

        assertThat(updatedAiAgentJudge.getConfiguration())
            .containsEntry("rule", "Is very polite")
            .containsEntry("model", "gpt");

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateAgentJudge(
                aiAgentJudge.getId(), new AiAgentJudgeInputDTO("Concise", null, null), false))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already exists");
    }

    @Test
    void testOnlyTheJudgeDialogPicksTheJudgeModel() {
        AiAgentJudgeInputDTO judgeInput = new AiAgentJudgeInputDTO(
            "Polite", AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is polite", "model", "gpt"));

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, judgeInput, true);

        assertThat(aiAgentJudge.getConfiguration()).containsEntry("model", "gpt");

        AiAgentJudgeInputDTO otherJudgeInput = new AiAgentJudgeInputDTO(
            "Concise", AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is concise", "model", "gpt"));

        assertThatThrownBy(() -> aiAgentEvalFacade.createAgentJudge(WORKFLOW_ID, NODE_NAME, otherJudgeInput, false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("'model' cannot be set");
    }

    @Test
    void testUpdateToolSimulationRejectsAToolTheAgentDoesNotHave() {
        AiAgentScenarioToolSimulation toolSimulation = createToolSimulation(createScenario(WORKFLOW_ID));

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateToolSimulation(
                toolSimulation.getId(), new AiAgentToolSimulationInputDTO("httpClient", null, null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("HTTPCLIENT_POST");
    }

    @Test
    void testUpdateToolSimulationRejectsAToolTheScenarioAlreadySimulates() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(PROVIDER_WORKFLOW_ID);

        createToolSimulation(aiAgentEvalScenario);

        AiAgentScenarioToolSimulation otherToolSimulation = aiAgentEvalFacade.saveToolSimulation(
            aiAgentEvalScenario.getId(), new AiAgentToolSimulationInputDTO("search_issues", "Return two issues", null));

        assertThatThrownBy(
            () -> aiAgentEvalFacade.updateToolSimulation(
                otherToolSimulation.getId(), new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", null, null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already simulates");

        assertThat(aiAgentScenarioToolSimulationRepository.findById(otherToolSimulation.getId()))
            .hasValueSatisfying(toolSimulation -> assertThat(toolSimulation.getToolName())
                .isEqualTo("search_issues"));
    }

    @Test
    void testUpdateToolSimulationSavesTheChanges() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        AiAgentScenarioToolSimulation toolSimulation = aiAgentEvalFacade.saveToolSimulation(
            aiAgentEvalScenario.getId(),
            new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", "Return an order", "gpt"));

        AiAgentScenarioToolSimulation updatedToolSimulation = aiAgentEvalFacade.updateToolSimulation(
            toolSimulation.getId(), new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", "Return an error", ""));

        assertThat(updatedToolSimulation.getResponsePrompt()).isEqualTo("Return an error");
        assertThat(updatedToolSimulation.getSimulationModel()).isNull();
    }

    @Test
    void testStartRunChecksTheScenarios() {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(WORKFLOW_ID, NODE_NAME, "Greetings", null);

        long testId = aiAgentEvalTest.getId();

        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(testId, "Run", 0, List.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no scenarios");

        AiAgentEvalScenarioDTO scenarioDTO = createScenario(testId, List.of());

        AiAgentEvalScenario aiAgentEvalScenario = scenarioDTO.scenario();

        long scenarioId = aiAgentEvalScenario.getId();

        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(testId, "Run", 0, List.of(scenarioId + 1), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not belong to test " + testId);

        aiAgentEvalFacade.startRun(testId, "Run", 0, List.of(scenarioId), List.of());

        verify(aiAgentEvalRunFacade).startEvalRun(testId, "Run", 0L, List.of(scenarioId), List.of());
    }

    @Test
    void testStartRunRejectsAnAgentJudgeOfAnotherWorkflow() {
        workspaceGrants.grant(OTHER_WORKSPACE_ID, WORKFLOW_EDIT);

        AiAgentJudge otherAiAgentJudge = aiAgentEvalFacade.createAgentJudge(
            OTHER_WORKFLOW_ID, NODE_NAME, judgeInput("Polite"), false);

        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        long testId = aiAgentEvalScenario.getAgentEvalTestId();

        assertThatThrownBy(
            () -> aiAgentEvalFacade.startRun(
                testId, "Run", 0, List.of(aiAgentEvalScenario.getId()), List.of(otherAiAgentJudge.getId())))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to the agent test");

        verify(aiAgentEvalRunFacade, never()).startEvalRun(anyLong(), anyString(), anyLong(), anyList(), anyList());
    }

    @Test
    void testUpdateScenarioKeepsOmittedFields() {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(WORKFLOW_ID, NODE_NAME, "Greetings", null);

        List<AiAgentEvalScenarioDTO> scenarioDTOs = aiAgentEvalFacade.createScenarios(
            aiAgentEvalTest.getId(),
            List.of(
                new AiAgentEvalScenarioInputDTO(
                    "Greeting", AiAgentScenarioType.SINGLE_TURN, "Hi", "An apology", null, null, null, null, null)));

        AiAgentEvalScenarioDTO scenarioDTO = scenarioDTOs.getFirst();

        AiAgentEvalScenario aiAgentEvalScenario = scenarioDTO.scenario();

        AiAgentEvalScenario updatedScenario = aiAgentEvalFacade.updateScenario(
            aiAgentEvalScenario.getId(),
            new AiAgentEvalScenarioInputDTO(null, null, null, "", null, null, 3, null, null));

        assertThat(updatedScenario.getUserMessage()).isEqualTo("Hi");
        assertThat(updatedScenario.getExpectedOutput()).isNull();
        assertThat(updatedScenario.getNumberOfRuns()).isEqualTo(3);
    }

    @Test
    void testGetRunAndTranscriptReadTheStoredResult() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        AiAgentEvalRun aiAgentEvalRun = createRun(aiAgentEvalScenario.getAgentEvalTestId(), WORKFLOW_ID);

        AiAgentEvalResult aiAgentEvalResult = createResult(aiAgentEvalRun, aiAgentEvalScenario, "User: Hi");

        AiAgentEvalRunDTO runDTO = aiAgentEvalFacade.getRun(aiAgentEvalRun.getId());

        assertThat(runDTO.results()).extracting(AiAgentEvalResultDTO::scenarioName)
            .containsExactly("Greeting");

        AiAgentEvalTranscriptDTO transcriptDTO = aiAgentEvalFacade.getTranscript(aiAgentEvalResult.getId());

        AiAgentEvalScenario transcriptScenario = transcriptDTO.scenario();

        assertThat(transcriptDTO.transcript()).isEqualTo("User: Hi");
        assertThat(transcriptScenario.getId()).isEqualTo(aiAgentEvalScenario.getId());
        assertThat(aiAgentEvalFacade.fetchResult(aiAgentEvalResult.getId())).isPresent();
        assertThat(aiAgentEvalFacade.fetchEvalRun(aiAgentEvalRun.getId())).isPresent();
        assertThat(aiAgentEvalFacade.getRuns(aiAgentEvalScenario.getAgentEvalTestId()))
            .extracting(AiAgentEvalRun::getId)
            .containsExactly(aiAgentEvalRun.getId());
    }

    @Test
    void testEntitiesOfAWorkflowInAnotherWorkspaceAreDenied() {
        workspaceGrants.grant(OTHER_WORKSPACE_ID, WORKFLOW_VIEW, WORKFLOW_EDIT);

        AiAgentEvalScenarioDTO scenarioDTO = createScenarioWithJudge(OTHER_WORKFLOW_ID, "Polite");

        AiAgentEvalScenario aiAgentEvalScenario = scenarioDTO.scenario();

        long scenarioId = aiAgentEvalScenario.getId();
        long testId = aiAgentEvalScenario.getAgentEvalTestId();

        List<AiAgentScenarioJudge> scenarioJudges = scenarioDTO.judges();

        AiAgentScenarioJudge aiAgentScenarioJudge = scenarioJudges.getFirst();

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(
            OTHER_WORKFLOW_ID, NODE_NAME, judgeInput("Concise"), false);
        AiAgentScenarioToolSimulation toolSimulation = createToolSimulation(aiAgentEvalScenario);
        AiAgentEvalRun aiAgentEvalRun = createRun(testId, OTHER_WORKFLOW_ID);

        AiAgentEvalResult aiAgentEvalResult = createResult(aiAgentEvalRun, aiAgentEvalScenario, "User: Hi");

        workspaceGrants.revokeAll();
        workspaceGrants.grant(WORKSPACE_ID, WORKFLOW_VIEW, WORKFLOW_EDIT);

        long runId = aiAgentEvalRun.getId();
        long resultId = aiAgentEvalResult.getId();

        assertDenied(() -> aiAgentEvalFacade.deleteTest(testId));
        assertDenied(() -> aiAgentEvalFacade.fetchTest(testId));
        assertDenied(() -> aiAgentEvalFacade.getRuns(testId));
        assertDenied(() -> aiAgentEvalFacade.updateTest(testId, "Renamed", null));
        assertDenied(() -> aiAgentEvalFacade.fetchEvalRun(runId));
        assertDenied(() -> aiAgentEvalFacade.getRun(runId));
        assertDenied(() -> aiAgentEvalFacade.cancelRun(runId));
        assertDenied(() -> aiAgentEvalFacade.fetchResult(resultId));
        assertDenied(() -> aiAgentEvalFacade.getTranscript(resultId));
        assertDenied(() -> aiAgentEvalFacade.deleteScenario(scenarioId));
        assertDenied(() -> aiAgentEvalFacade.deleteAgentJudge(aiAgentJudge.getId()));
        assertDenied(() -> aiAgentEvalFacade.deleteScenarioJudge(aiAgentScenarioJudge.getId()));
        assertDenied(() -> aiAgentEvalFacade.deleteToolSimulation(toolSimulation.getId()));

        assertThat(aiAgentEvalTestRepository.findById(testId)).isPresent();
        assertThat(aiAgentEvalScenarioRepository.findById(scenarioId)).isPresent();
        assertThat(aiAgentJudgeRepository.findById(aiAgentJudge.getId())).isPresent();
        assertThat(aiAgentScenarioJudgeRepository.findById(aiAgentScenarioJudge.getId())).isPresent();
        assertThat(aiAgentScenarioToolSimulationRepository.findById(toolSimulation.getId())).isPresent();

        verify(aiAgentEvalRunFacade, never()).cancelEvalRun(anyLong());
    }

    @Test
    void testAnUnknownIdIsDenied() {
        assertDenied(() -> aiAgentEvalFacade.fetchTest(Long.MAX_VALUE));
        assertDenied(() -> aiAgentEvalFacade.deleteScenario(Long.MAX_VALUE));
    }

    @Test
    void testReadingNeedsTheViewPermission() {
        workspaceGrants.revokeAll();

        clearInvocations(workflowService);

        assertDenied(() -> aiAgentEvalFacade.getConfiguration(WORKFLOW_ID, NODE_NAME));

        verifyNoInteractions(workflowService);
    }

    @Test
    void testReadingATestByIdNeedsTheViewPermission() {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(WORKFLOW_ID, NODE_NAME, "Greetings", null);

        workspaceGrants.revokeAll();

        assertDenied(() -> aiAgentEvalFacade.fetchTest(aiAgentEvalTest.getId()));
    }

    @Test
    void testWritingNeedsTheEditPermission() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        long testId = aiAgentEvalScenario.getAgentEvalTestId();

        workspaceGrants.revokeAll();
        workspaceGrants.grant(WORKSPACE_ID, WORKFLOW_VIEW);

        assertThat(aiAgentEvalFacade.getRuns(testId)).isEmpty();

        assertDenied(
            () -> aiAgentEvalFacade.startRun(testId, "Run", 0, List.of(aiAgentEvalScenario.getId()), List.of()));

        verifyNoInteractions(aiAgentEvalRunFacade);
    }

    @Test
    void testCancellingARunNeedsTheEditPermission() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        AiAgentEvalRun aiAgentEvalRun = createRun(aiAgentEvalScenario.getAgentEvalTestId(), WORKFLOW_ID);

        workspaceGrants.revokeAll();
        workspaceGrants.grant(WORKSPACE_ID, WORKFLOW_VIEW);

        assertDenied(() -> aiAgentEvalFacade.cancelRun(aiAgentEvalRun.getId()));

        verifyNoInteractions(aiAgentEvalRunFacade);
    }

    @Test
    void testARunNeedsTheEditPermissionInItsOwnEnvironment() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        long testId = aiAgentEvalScenario.getAgentEvalTestId();

        AiAgentEvalRun aiAgentEvalRun = createRun(testId, WORKFLOW_ID);

        aiAgentEvalRun.setEnvironmentId((long) Environment.PRODUCTION.ordinal());

        aiAgentEvalRunRepository.save(aiAgentEvalRun);

        doReturn(false)
            .when(permissionService)
            .hasWorkflowScopeIfProjectWorkflow(WORKFLOW_ID, WORKFLOW_EDIT, Environment.PRODUCTION);

        assertDenied(
            () -> aiAgentEvalFacade.startRun(
                testId, "Run", Environment.PRODUCTION.ordinal(), List.of(aiAgentEvalScenario.getId()), List.of()));
        assertDenied(() -> aiAgentEvalFacade.cancelRun(aiAgentEvalRun.getId()));

        verifyNoInteractions(aiAgentEvalRunFacade);
    }

    @Test
    void testAJudgeCannotUseAConnectionOfAnotherWorkspace() {
        assertDenied(
            () -> aiAgentEvalFacade.createAgentJudge(
                WORKFLOW_ID, NODE_NAME, llmRuleJudgeInput("Polite", FOREIGN_CONNECTION_ID, "openAi"), true));

        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        assertDenied(
            () -> aiAgentEvalFacade.createScenarioJudge(
                aiAgentEvalScenario.getId(), llmRuleJudgeInput("Polite", FOREIGN_CONNECTION_ID, "openAi"), true));

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(
            WORKFLOW_ID, NODE_NAME, llmRuleJudgeInput("Concise", WORKSPACE_CONNECTION_ID, "openAi"), true);

        assertDenied(
            () -> aiAgentEvalFacade.updateAgentJudge(
                aiAgentJudge.getId(), llmRuleJudgeInput("Concise", FOREIGN_CONNECTION_ID, "openAi"), true));

        AiAgentScenarioJudge aiAgentScenarioJudge = aiAgentEvalFacade.createScenarioJudge(
            aiAgentEvalScenario.getId(), llmRuleJudgeInput("Friendly", WORKSPACE_CONNECTION_ID, null), true);

        assertDenied(
            () -> aiAgentEvalFacade.updateScenarioJudge(
                aiAgentScenarioJudge.getId(), llmRuleJudgeInput("Friendly", FOREIGN_CONNECTION_ID, null), true));

        assertThat(aiAgentJudgeRepository.findById(aiAgentJudge.getId()))
            .hasValueSatisfying(savedAiAgentJudge -> assertThat(savedAiAgentJudge.getConfiguration())
                .containsEntry("connectionId", (int) WORKSPACE_CONNECTION_ID));
        assertThat(aiAgentJudgeRepository.count()).isEqualTo(1);
        assertThat(aiAgentScenarioJudgeRepository.count()).isEqualTo(1);
    }

    @Test
    void testAJudgeCannotUseAConnectionNoResolverGrants() {
        assertDenied(
            () -> aiAgentEvalFacade.createAgentJudge(
                WORKFLOW_ID, NODE_NAME, llmRuleJudgeInput("Polite", UNRESOLVED_CONNECTION_ID, "openAi"), true));

        assertThat(aiAgentJudgeRepository.count()).isZero();
    }

    @Test
    void testAJudgeModelComponentMustMatchItsConnection() {
        assertThatThrownBy(
            () -> aiAgentEvalFacade.createAgentJudge(
                WORKFLOW_ID, NODE_NAME, llmRuleJudgeInput("Polite", WORKSPACE_CONNECTION_ID, "anthropic"), true))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not match the component openAi");

        AiAgentJudge aiAgentJudge = aiAgentEvalFacade.createAgentJudge(
            WORKFLOW_ID, NODE_NAME, llmRuleJudgeInput("Polite", WORKSPACE_CONNECTION_ID, "openAi"), true);

        assertThat(aiAgentJudge.getConfiguration()).containsEntry("componentName", "openAi");
        assertThat(aiAgentJudgeRepository.count()).isEqualTo(1);
    }

    @Test
    void testStartRunChecksTheJudgeConnectionsAgainstTheRunEnvironment() {
        AiAgentEvalScenario aiAgentEvalScenario = createScenario(WORKFLOW_ID);

        long testId = aiAgentEvalScenario.getAgentEvalTestId();

        aiAgentEvalFacade.createScenarioJudge(
            aiAgentEvalScenario.getId(), llmRuleJudgeInput("Polite", PRODUCTION_CONNECTION_ID, "openAi"), true);

        assertThatThrownBy(() -> aiAgentEvalFacade.startRun(testId, "Run", 0, List.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("does not belong to environment 0");

        verify(aiAgentEvalRunFacade, never()).startEvalRun(anyLong(), anyString(), anyLong(), anyList(), anyList());

        aiAgentEvalFacade.startRun(testId, "Run", 1, List.of(), List.of());

        verify(aiAgentEvalRunFacade).startEvalRun(testId, "Run", 1L, List.of(), List.of());
    }

    @Test
    void testEveryFacadeMethodIsGuarded() throws NoSuchMethodException {
        for (Method method : AiAgentEvalFacade.class.getMethods()) {
            Method implementationMethod = AiAgentEvalFacadeImpl.class.getMethod(
                method.getName(), method.getParameterTypes());

            PreAuthorize preAuthorize = implementationMethod.getAnnotation(PreAuthorize.class);

            assertThat(preAuthorize).as(method.getName())
                .isNotNull();

            String methodName = method.getName();

            String permission = methodName.startsWith("get") || methodName.startsWith("fetch")
                ? WORKFLOW_VIEW : WORKFLOW_EDIT;

            assertThat(preAuthorize.value()).as(methodName)
                .contains(permission);
        }
    }

    private boolean isGranted(String workflowId, String scope) {
        OptionalLong workspaceId = permissionService.fetchResourceWorkspaceId(workflowId, WORKFLOW);

        return workspaceId.isPresent() && workspaceGrants.isGranted(workspaceId.getAsLong(), scope);
    }

    private static void assertDenied(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable).isInstanceOf(AccessDeniedException.class);
    }

    private void assertScenarioRejected(long testId, AiAgentEvalScenarioInputDTO scenarioInput, String message) {
        assertThatThrownBy(() -> aiAgentEvalFacade.createScenarios(testId, List.of(scenarioInput)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    private static AiAgentJudgeInputDTO llmRuleJudgeInput(
        String name, long connectionId, @Nullable String componentName) {

        Map<String, Object> configuration = new HashMap<>();

        configuration.put("rule", "Is polite");
        configuration.put("connectionId", connectionId);

        if (componentName != null) {
            configuration.put("componentName", componentName);
        }

        return new AiAgentJudgeInputDTO(name, AiAgentJudgeType.LLM_RULE, configuration);
    }

    private void mockConnection(long connectionId, int environmentId, ConnectionAccess access) {
        Connection connection = new Connection();

        connection.setId(connectionId);
        connection.setComponentName("openAi");
        connection.setEnvironmentId(environmentId);

        when(connectionService.getConnection(connectionId)).thenReturn(connection);
        when(workflowConnectionAccessResolver.resolveConnectionAccess(WORKFLOW_ID, connectionId, environmentId))
            .thenReturn(access);
    }

    private AiAgentJudge createLlmRuleAgentJudge(String name) {
        return aiAgentEvalFacade.createAgentJudge(
            WORKFLOW_ID, NODE_NAME,
            new AiAgentJudgeInputDTO(name, AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is polite", "model", "gpt")),
            true);
    }

    private AiAgentEvalResult createResult(
        AiAgentEvalRun aiAgentEvalRun, AiAgentEvalScenario aiAgentEvalScenario, String transcript) {

        FileEntry transcriptFileEntry = aiAgentEvalFileStorage.storeTranscriptFile(
            "transcript.txt", transcript.getBytes(StandardCharsets.UTF_8));

        AiAgentEvalResult aiAgentEvalResult = new AiAgentEvalResult();

        aiAgentEvalResult.setAgentEvalRunId(aiAgentEvalRun.getId());
        aiAgentEvalResult.setAgentEvalScenarioId(aiAgentEvalScenario.getId());
        aiAgentEvalResult.setStatus(AiAgentEvalResultStatus.COMPLETED);
        aiAgentEvalResult.setTranscriptFileEntry(transcriptFileEntry);

        return aiAgentEvalResultService.createAgentEvalResult(aiAgentEvalResult);
    }

    private AiAgentEvalRun createRun(long testId, String workflowId) {
        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setAgentEvalTestId(testId);
        aiAgentEvalRun.setEnvironmentId(0L);
        aiAgentEvalRun.setName("Run");
        aiAgentEvalRun.setStatus(AiAgentEvalRunStatus.COMPLETED);
        aiAgentEvalRun.setWorkflowId(workflowId);
        aiAgentEvalRun.setWorkflowNodeName(NODE_NAME);

        return aiAgentEvalRunService.createAgentEvalRun(aiAgentEvalRun);
    }

    private AiAgentEvalScenario createScenario(String workflowId) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(workflowId, NODE_NAME, "Greetings", null);

        AiAgentEvalScenarioDTO scenarioDTO = createScenario(aiAgentEvalTest.getId(), List.of());

        return scenarioDTO.scenario();
    }

    private AiAgentEvalScenarioDTO createScenario(long testId, List<AiAgentJudgeInputDTO> judgeInputs) {
        List<AiAgentEvalScenarioDTO> scenarioDTOs = aiAgentEvalFacade.createScenarios(
            testId,
            List.of(
                new AiAgentEvalScenarioInputDTO(
                    "Greeting", AiAgentScenarioType.SINGLE_TURN, "Hi", null, null, null, null, judgeInputs, null)));

        return scenarioDTOs.getFirst();
    }

    private AiAgentEvalScenarioDTO createScenarioWithJudge(String judgeName) {
        return createScenarioWithJudge(WORKFLOW_ID, judgeName);
    }

    private AiAgentEvalScenarioDTO createScenarioWithJudge(String workflowId, String judgeName) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(workflowId, NODE_NAME, "Greetings", null);

        return createScenario(aiAgentEvalTest.getId(), List.of(judgeInput(judgeName)));
    }

    private AiAgentScenarioToolSimulation createToolSimulation(AiAgentEvalScenario aiAgentEvalScenario) {
        return aiAgentEvalFacade.saveToolSimulation(
            aiAgentEvalScenario.getId(), new AiAgentToolSimulationInputDTO("HTTPCLIENT_POST", "Return an order", null));
    }

    private static AiAgentJudgeInputDTO judgeInput(String name) {
        return new AiAgentJudgeInputDTO(name, AiAgentJudgeType.CONTAINS_TEXT, Map.of("text", "Hello"));
    }
}
