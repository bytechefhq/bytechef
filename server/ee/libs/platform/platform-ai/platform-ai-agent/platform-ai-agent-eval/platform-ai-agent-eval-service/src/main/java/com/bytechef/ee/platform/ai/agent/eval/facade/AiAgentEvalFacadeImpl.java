/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.platform.ai.agent.eval.audit.AiAgentEvalAuditEvents;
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
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTestDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTranscriptDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.judge.AiAgentJudgeConfigurations;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalTestService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.tool.util.ToolNameUtils;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver;
import com.bytechef.platform.configuration.security.WorkflowConnectionAccessResolver.ConnectionAccess;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
class AiAgentEvalFacadeImpl implements AiAgentEvalFacade {

    private static final String DEVELOPMENT =
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";
    private static final int MAX_NUMBER_OF_RUNS = 20;
    private static final int MAX_TURNS = 50;
    private static final int DEFAULT_MAX_TURNS = 10;
    private static final String TOOLS = "tools";

    private final AiAgentEvalFileStorage aiAgentEvalFileStorage;
    private final AiAgentEvalResultService aiAgentEvalResultService;
    private final AiAgentEvalRunFacade aiAgentEvalRunFacade;
    private final AiAgentEvalRunService aiAgentEvalRunService;
    private final AiAgentEvalScenarioService aiAgentEvalScenarioService;
    private final AiAgentEvalTestService aiAgentEvalTestService;
    private final AiAgentJudgeService aiAgentJudgeService;
    private final AiAgentJudgeVerdictService aiAgentJudgeVerdictService;
    private final AiAgentScenarioJudgeService aiAgentScenarioJudgeService;
    private final AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ConnectionService connectionService;
    private final ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers;
    private final WorkflowService workflowService;

    AiAgentEvalFacadeImpl(
        AiAgentEvalFileStorage aiAgentEvalFileStorage, AiAgentEvalResultService aiAgentEvalResultService,
        AiAgentEvalRunFacade aiAgentEvalRunFacade, AiAgentEvalRunService aiAgentEvalRunService,
        AiAgentEvalScenarioService aiAgentEvalScenarioService, AiAgentEvalTestService aiAgentEvalTestService,
        AiAgentJudgeService aiAgentJudgeService, AiAgentJudgeVerdictService aiAgentJudgeVerdictService,
        AiAgentScenarioJudgeService aiAgentScenarioJudgeService,
        AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService,
        ClusterElementDefinitionService clusterElementDefinitionService, ConnectionService connectionService,
        ObjectProvider<WorkflowConnectionAccessResolver> workflowConnectionAccessResolvers,
        WorkflowService workflowService) {

        this.aiAgentEvalFileStorage = aiAgentEvalFileStorage;
        this.aiAgentEvalResultService = aiAgentEvalResultService;
        this.aiAgentEvalRunFacade = aiAgentEvalRunFacade;
        this.aiAgentEvalRunService = aiAgentEvalRunService;
        this.aiAgentEvalScenarioService = aiAgentEvalScenarioService;
        this.aiAgentEvalTestService = aiAgentEvalTestService;
        this.aiAgentJudgeService = aiAgentJudgeService;
        this.aiAgentJudgeVerdictService = aiAgentJudgeVerdictService;
        this.aiAgentScenarioJudgeService = aiAgentScenarioJudgeService;
        this.aiAgentScenarioToolSimulationService = aiAgentScenarioToolSimulationService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.connectionService = connectionService;
        this.workflowConnectionAccessResolvers = workflowConnectionAccessResolvers;
        this.workflowService = workflowService;
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalRun', #runId), 'WORKFLOW_EDIT', "
        + "@aiAgentEvalWorkflowResolver.getEnvironmentId('AiAgentEvalRun', #runId))")
    public AiAgentEvalRun cancelRun(long runId) {
        return aiAgentEvalRunFacade.cancelEvalRun(runId);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_JUDGE_CREATED, data = {
        @AuditData(key = "aiAgentJudgeId", value = "#result?.id"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "workflowNodeName", value = "#workflowNodeName")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentJudge createAgentJudge(
        String workflowId, String workflowNodeName, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable) {

        getAgentTask(workflowId, workflowNodeName);

        AiAgentJudgeType type = getRequiredType(judgeInput);
        String name = getRequiredText(judgeInput.name(), "The judge name");

        validateUniqueJudgeName(name, getAllJudgeNames(workflowId, workflowNodeName, null));

        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setWorkflowId(workflowId);
        aiAgentJudge.setWorkflowNodeName(workflowNodeName);
        aiAgentJudge.setName(name);
        aiAgentJudge.setType(type);
        aiAgentJudge.setConfiguration(toConfiguration(type, judgeInput, Map.of(), judgeModelEditable));

        validateJudgeConnection(workflowId, aiAgentJudge.getConfiguration(), null);

        return aiAgentJudgeService.createAiAgentJudge(aiAgentJudge);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_JUDGE_CREATED, data = {
        @AuditData(key = "aiAgentScenarioJudgeId", value = "#result?.id"),
        @AuditData(key = "aiAgentEvalScenarioId", value = "#scenarioId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalScenario', #scenarioId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentScenarioJudge createScenarioJudge(
        long scenarioId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable) {

        return createScenarioJudge(getScenarioTest(scenarioId), scenarioId, judgeInput, judgeModelEditable);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_SCENARIO_CREATED, data = {
        @AuditData(key = "aiAgentEvalTestId", value = "#testId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public List<AiAgentEvalScenarioDTO> createScenarios(
        long testId, List<AiAgentEvalScenarioInputDTO> scenarioInputs) {

        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalTestService.getAgentEvalTest(testId);

        if (scenarioInputs.isEmpty()) {
            throw new IllegalArgumentException("At least one scenario is required");
        }

        List<AiAgentEvalScenarioDTO> scenarios = new ArrayList<>();

        for (AiAgentEvalScenarioInputDTO scenarioInput : scenarioInputs) {
            AiAgentEvalScenario aiAgentEvalScenario = new AiAgentEvalScenario();

            aiAgentEvalScenario.setAgentEvalTestId(testId);
            aiAgentEvalScenario.setMaxTurns(DEFAULT_MAX_TURNS);
            aiAgentEvalScenario.setNumberOfRuns(1);

            applyScenarioInput(aiAgentEvalScenario, scenarioInput);
            validateScenario(aiAgentEvalScenario);

            AiAgentEvalScenario savedScenario = aiAgentEvalScenarioService.createAiAgentEvalScenario(
                aiAgentEvalScenario);

            List<AiAgentScenarioJudge> judges = new ArrayList<>();

            for (AiAgentJudgeInputDTO judgeInput : nullToEmpty(scenarioInput.judges())) {
                judges.add(createScenarioJudge(aiAgentEvalTest, savedScenario.getId(), judgeInput, false));
            }

            List<AiAgentScenarioToolSimulation> toolSimulations = new ArrayList<>();

            for (AiAgentToolSimulationInputDTO toolSimulationInput : nullToEmpty(scenarioInput.toolSimulations())) {
                toolSimulations.add(saveToolSimulation(aiAgentEvalTest, savedScenario.getId(), toolSimulationInput));
            }

            scenarios.add(new AiAgentEvalScenarioDTO(savedScenario, judges, toolSimulations));
        }

        return scenarios;
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_TEST_CREATED, data = {
        @AuditData(key = "aiAgentEvalTestId", value = "#result?.id"),
        @AuditData(key = "name", value = "#name"),
        @AuditData(key = "workflowId", value = "#workflowId"),
        @AuditData(key = "workflowNodeName", value = "#workflowNodeName")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentEvalTest createTest(
        String workflowId, String workflowNodeName, String name, @Nullable String description) {

        getAgentTask(workflowId, workflowNodeName);

        AiAgentEvalTest aiAgentEvalTest = new AiAgentEvalTest();

        aiAgentEvalTest.setWorkflowId(workflowId);
        aiAgentEvalTest.setWorkflowNodeName(workflowNodeName);
        aiAgentEvalTest.setName(getRequiredText(name, "The test name"));
        aiAgentEvalTest.setDescription(StringUtils.trimToNull(description));

        return aiAgentEvalTestService.createAiAgentEvalTest(aiAgentEvalTest);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_JUDGE_DELETED, data = {
        @AuditData(key = "aiAgentJudgeId", value = "#judgeId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentJudge', #judgeId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void deleteAgentJudge(long judgeId) {
        aiAgentJudgeService.deleteAiAgentJudge(judgeId);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_SCENARIO_DELETED, data = {
        @AuditData(key = "aiAgentEvalScenarioId", value = "#scenarioId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalScenario', #scenarioId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void deleteScenario(long scenarioId) {
        aiAgentEvalScenarioService.deleteAiAgentEvalScenario(scenarioId);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_JUDGE_DELETED, data = {
        @AuditData(key = "aiAgentScenarioJudgeId", value = "#judgeId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentScenarioJudge', #judgeId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void deleteScenarioJudge(long judgeId) {
        aiAgentScenarioJudgeService.deleteAiAgentScenarioJudge(judgeId);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_TEST_DELETED, data = {
        @AuditData(key = "aiAgentEvalTestId", value = "#testId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void deleteTest(long testId) {
        aiAgentEvalTestService.deleteAiAgentEvalTest(testId);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_TOOL_SIMULATION_DELETED, data = {
        @AuditData(key = "aiAgentScenarioToolSimulationId", value = "#toolSimulationId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentScenarioToolSimulation', #toolSimulationId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public void deleteToolSimulation(long toolSimulationId) {
        aiAgentScenarioToolSimulationService.deleteAiAgentScenarioToolSimulation(toolSimulationId);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalRun', #runId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalRun> fetchEvalRun(long runId) {
        return aiAgentEvalRunService.fetchAgentEvalRun(runId);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalResult', #resultId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalResult> fetchResult(long resultId) {
        return aiAgentEvalResultService.fetchAgentEvalResult(resultId);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AiAgentEvalTest> fetchTest(long testId) {
        return aiAgentEvalTestService.fetchAgentEvalTest(testId);
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<AiAgentJudge> getAgentJudges(String workflowId, String workflowNodeName) {
        return aiAgentJudgeService.getAgentJudges(workflowId, workflowNodeName);
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public AiAgentEvalConfigurationDTO getConfiguration(String workflowId, String workflowNodeName) {
        WorkflowTask workflowTask = getAgentTask(workflowId, workflowNodeName);

        AiAgentEvalAgentDTO agent = new AiAgentEvalAgentDTO(
            workflowNodeName, workflowTask.getLabel(), workflowTask.getParameters(),
            toElements(workflowTask.getExtensions()));

        List<AiAgentEvalTestDTO> tests = new ArrayList<>();

        for (AiAgentEvalTest aiAgentEvalTest : aiAgentEvalTestService.getAgentEvalTests(
            workflowId, workflowNodeName)) {

            tests.add(new AiAgentEvalTestDTO(aiAgentEvalTest, getScenarios(aiAgentEvalTest.getId())));
        }

        return new AiAgentEvalConfigurationDTO(
            agent, aiAgentJudgeService.getAgentJudges(workflowId, workflowNodeName), tests);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalRun', #runId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public AiAgentEvalRunDTO getRun(long runId) {
        AiAgentEvalRun aiAgentEvalRun = aiAgentEvalRunService.getAgentEvalRun(runId);

        Map<Long, String> scenarioNames = new HashMap<>();

        for (AiAgentEvalScenario aiAgentEvalScenario : aiAgentEvalScenarioService.getAgentEvalScenarios(
            aiAgentEvalRun.getAgentEvalTestId())) {

            scenarioNames.put(aiAgentEvalScenario.getId(), aiAgentEvalScenario.getName());
        }

        List<AiAgentEvalResultDTO> results = new ArrayList<>();

        for (AiAgentEvalResult aiAgentEvalResult : aiAgentEvalResultService.getAgentEvalResults(runId)) {
            results.add(
                new AiAgentEvalResultDTO(
                    aiAgentEvalResult, scenarioNames.get(aiAgentEvalResult.getAgentEvalScenarioId()),
                    aiAgentJudgeVerdictService.getAgentJudgeVerdicts(aiAgentEvalResult.getId())));
        }

        return new AiAgentEvalRunDTO(aiAgentEvalRun, results);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<AiAgentEvalRun> getRuns(long testId) {
        return aiAgentEvalRunService.getAgentEvalRuns(testId);
    }

    @Override
    @PreAuthorize("hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public List<AiAgentEvalTest> getTests(String workflowId, String workflowNodeName) {
        return aiAgentEvalTestService.getAgentEvalTests(workflowId, workflowNodeName);
    }

    @Override
    @PreAuthorize("hasWorkflowScope("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalResult', #resultId), 'WORKFLOW_VIEW')")
    @Transactional(readOnly = true)
    public AiAgentEvalTranscriptDTO getTranscript(long resultId) {
        AiAgentEvalResult aiAgentEvalResult = aiAgentEvalResultService.getAgentEvalResult(resultId);

        AiAgentEvalRun aiAgentEvalRun = aiAgentEvalRunService.getAgentEvalRun(aiAgentEvalResult.getAgentEvalRunId());

        AiAgentEvalScenario resultScenario = null;

        for (AiAgentEvalScenario aiAgentEvalScenario : aiAgentEvalScenarioService.getAgentEvalScenarios(
            aiAgentEvalRun.getAgentEvalTestId())) {

            if (Objects.equals(aiAgentEvalScenario.getId(), aiAgentEvalResult.getAgentEvalScenarioId())) {
                resultScenario = aiAgentEvalScenario;
            }
        }

        FileEntry transcriptFileEntry = aiAgentEvalResult.getTranscriptFileEntry();

        String transcript = null;

        if (transcriptFileEntry != null) {
            transcript = new String(
                aiAgentEvalFileStorage.readTranscriptFile(transcriptFileEntry), StandardCharsets.UTF_8);
        }

        return new AiAgentEvalTranscriptDTO(
            aiAgentEvalResult, resultScenario, aiAgentJudgeVerdictService.getAgentJudgeVerdicts(resultId), transcript);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_TOOL_SIMULATION_CREATED, data = {
        @AuditData(key = "aiAgentScenarioToolSimulationId", value = "#result?.id"),
        @AuditData(key = "aiAgentEvalScenarioId", value = "#scenarioId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalScenario', #scenarioId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentScenarioToolSimulation saveToolSimulation(
        long scenarioId, AiAgentToolSimulationInputDTO toolSimulationInput) {

        return saveToolSimulation(getScenarioTest(scenarioId), scenarioId, toolSimulationInput);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), 'WORKFLOW_EDIT', "
        + "#environmentId)")
    public AiAgentEvalRun startRun(
        long testId, String name, long environmentId, List<Long> scenarioIds, List<Long> agentJudgeIds) {

        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalTestService.getAgentEvalTest(testId);

        Set<Long> testScenarioIds = new HashSet<>();

        for (AiAgentEvalScenario aiAgentEvalScenario : aiAgentEvalScenarioService.getAgentEvalScenarios(testId)) {
            testScenarioIds.add(aiAgentEvalScenario.getId());
        }

        if (testScenarioIds.isEmpty()) {
            throw new IllegalArgumentException("Evaluation test " + testId + " has no scenarios to run");
        }

        for (Long scenarioId : scenarioIds) {
            if (!testScenarioIds.contains(scenarioId)) {
                throw new IllegalArgumentException(
                    "Evaluation scenario " + scenarioId + " does not belong to test " + testId);
            }
        }

        for (Long agentJudgeId : agentJudgeIds) {
            AiAgentJudge aiAgentJudge = aiAgentJudgeService.getAgentJudge(agentJudgeId);

            if (!Objects.equals(aiAgentJudge.getWorkflowId(), aiAgentEvalTest.getWorkflowId()) ||
                !Objects.equals(aiAgentJudge.getWorkflowNodeName(), aiAgentEvalTest.getWorkflowNodeName())) {

                throw new IllegalArgumentException(
                    "Agent judge " + agentJudgeId + " does not belong to the agent test " + testId + " evaluates");
            }
        }

        validateRunJudgeConnections(aiAgentEvalTest, environmentId, scenarioIds, agentJudgeIds, testScenarioIds);

        return aiAgentEvalRunFacade.startEvalRun(
            testId, getRequiredText(name, "The run name"), environmentId, scenarioIds, agentJudgeIds);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_JUDGE_UPDATED, data = {
        @AuditData(key = "aiAgentJudgeId", value = "#judgeId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentJudge', #judgeId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentJudge updateAgentJudge(long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable) {
        AiAgentJudge aiAgentJudge = aiAgentJudgeService.getAgentJudge(judgeId);

        validateUnchangedType(judgeInput, aiAgentJudge.getType());

        if (judgeInput.name() != null) {
            String name = getRequiredText(judgeInput.name(), "The judge name");

            validateUniqueJudgeName(
                name, getAllJudgeNames(aiAgentJudge.getWorkflowId(), aiAgentJudge.getWorkflowNodeName(), judgeId));

            aiAgentJudge.setName(name);
        }

        if (judgeInput.configuration() != null) {
            aiAgentJudge.setConfiguration(
                toConfiguration(
                    aiAgentJudge.getType(), judgeInput, aiAgentJudge.getConfiguration(), judgeModelEditable));

            validateJudgeConnection(aiAgentJudge.getWorkflowId(), aiAgentJudge.getConfiguration(), null);
        }

        return aiAgentJudgeService.updateAiAgentJudge(aiAgentJudge);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_SCENARIO_UPDATED, data = {
        @AuditData(key = "aiAgentEvalScenarioId", value = "#scenarioId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalScenario', #scenarioId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentEvalScenario updateScenario(long scenarioId, AiAgentEvalScenarioInputDTO scenarioInput) {
        AiAgentEvalScenario aiAgentEvalScenario = aiAgentEvalScenarioService.getAgentEvalScenario(scenarioId);

        applyScenarioInput(aiAgentEvalScenario, scenarioInput);
        validateScenario(aiAgentEvalScenario);

        return aiAgentEvalScenarioService.updateAiAgentEvalScenario(aiAgentEvalScenario);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_JUDGE_UPDATED, data = {
        @AuditData(key = "aiAgentScenarioJudgeId", value = "#judgeId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentScenarioJudge', #judgeId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentScenarioJudge updateScenarioJudge(
        long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable) {

        AiAgentScenarioJudge aiAgentScenarioJudge = aiAgentScenarioJudgeService.getAgentScenarioJudge(judgeId);

        validateUnchangedType(judgeInput, aiAgentScenarioJudge.getType());

        if (judgeInput.name() != null) {
            String name = getRequiredText(judgeInput.name(), "The judge name");
            long scenarioId = aiAgentScenarioJudge.getAgentEvalScenarioId();

            validateUniqueJudgeName(name, getScenarioJudgeNames(getScenarioTest(scenarioId), scenarioId, judgeId));

            aiAgentScenarioJudge.setName(name);
        }

        if (judgeInput.configuration() != null) {
            aiAgentScenarioJudge.setConfiguration(
                toConfiguration(
                    aiAgentScenarioJudge.getType(), judgeInput, aiAgentScenarioJudge.getConfiguration(),
                    judgeModelEditable));

            AiAgentEvalTest aiAgentEvalTest = getScenarioTest(aiAgentScenarioJudge.getAgentEvalScenarioId());

            validateJudgeConnection(
                aiAgentEvalTest.getWorkflowId(), aiAgentScenarioJudge.getConfiguration(), null);
        }

        return aiAgentScenarioJudgeService.updateAiAgentScenarioJudge(aiAgentScenarioJudge);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_EVAL_TEST_UPDATED, data = {
        @AuditData(key = "aiAgentEvalTestId", value = "#testId"),
        @AuditData(key = "name", value = "#name")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentEvalTest updateTest(long testId, @Nullable String name, @Nullable String description) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalTestService.getAgentEvalTest(testId);

        if (name != null) {
            aiAgentEvalTest.setName(getRequiredText(name, "The test name"));
        }

        if (description != null) {
            aiAgentEvalTest.setDescription(StringUtils.trimToNull(description));
        }

        return aiAgentEvalTestService.updateAiAgentEvalTest(aiAgentEvalTest);
    }

    @Override
    @Audited(event = AiAgentEvalAuditEvents.AI_AGENT_SCENARIO_TOOL_SIMULATION_UPDATED, data = {
        @AuditData(key = "aiAgentScenarioToolSimulationId", value = "#toolSimulationId")
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironment("
        + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentScenarioToolSimulation', #toolSimulationId), "
        + "'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public AiAgentScenarioToolSimulation updateToolSimulation(
        long toolSimulationId, AiAgentToolSimulationInputDTO toolSimulationInput) {

        AiAgentScenarioToolSimulation toolSimulation =
            aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulation(toolSimulationId);

        AiAgentEvalTest aiAgentEvalTest = getScenarioTest(toolSimulation.getAgentEvalScenarioId());

        String toolName = toolSimulationInput.toolName();

        if (toolName != null) {
            String agentToolName = getAgentToolName(aiAgentEvalTest, toolName);

            for (AiAgentScenarioToolSimulation siblingToolSimulation : aiAgentScenarioToolSimulationService
                .getAgentScenarioToolSimulations(toolSimulation.getAgentEvalScenarioId())) {

                if (!Objects.equals(siblingToolSimulation.getId(), toolSimulationId) &&
                    Objects.equals(siblingToolSimulation.getToolName(), agentToolName)) {

                    throw new IllegalArgumentException(
                        "The scenario already simulates the tool '" + agentToolName + "'");
                }
            }

            toolSimulation.setToolName(agentToolName);
        }

        String responsePrompt = toolSimulationInput.responsePrompt();

        if (responsePrompt != null) {
            toolSimulation.setResponsePrompt(
                getRequiredText(responsePrompt, "The response prompt of the simulated tool"));
        }

        if (toolSimulationInput.simulationModel() != null) {
            toolSimulation.setSimulationModel(StringUtils.trimToNull(toolSimulationInput.simulationModel()));
        }

        return aiAgentScenarioToolSimulationService.updateAiAgentScenarioToolSimulation(toolSimulation);
    }

    private static void applyScenarioInput(
        AiAgentEvalScenario aiAgentEvalScenario, AiAgentEvalScenarioInputDTO scenarioInput) {

        if (scenarioInput.name() != null) {
            aiAgentEvalScenario.setName(scenarioInput.name());
        }

        if (scenarioInput.type() != null) {
            aiAgentEvalScenario.setType(scenarioInput.type());
        }

        if (scenarioInput.userMessage() != null) {
            aiAgentEvalScenario.setUserMessage(StringUtils.trimToNull(scenarioInput.userMessage()));
        }

        if (scenarioInput.expectedOutput() != null) {
            aiAgentEvalScenario.setExpectedOutput(StringUtils.trimToNull(scenarioInput.expectedOutput()));
        }

        if (scenarioInput.personaPrompt() != null) {
            aiAgentEvalScenario.setPersonaPrompt(StringUtils.trimToNull(scenarioInput.personaPrompt()));
        }

        Integer maxTurns = scenarioInput.maxTurns();

        if (maxTurns != null) {
            aiAgentEvalScenario.setMaxTurns(maxTurns);
        }

        Integer numberOfRuns = scenarioInput.numberOfRuns();

        if (numberOfRuns != null) {
            aiAgentEvalScenario.setNumberOfRuns(numberOfRuns);
        }
    }

    private AiAgentScenarioJudge createScenarioJudge(
        AiAgentEvalTest aiAgentEvalTest, long scenarioId, AiAgentJudgeInputDTO judgeInput,
        boolean judgeModelEditable) {

        AiAgentJudgeType type = getRequiredType(judgeInput);
        String name = getRequiredText(judgeInput.name(), "The judge name");

        validateUniqueJudgeName(name, getScenarioJudgeNames(aiAgentEvalTest, scenarioId, null));

        AiAgentScenarioJudge aiAgentScenarioJudge = new AiAgentScenarioJudge();

        aiAgentScenarioJudge.setAgentEvalScenarioId(scenarioId);
        aiAgentScenarioJudge.setName(name);
        aiAgentScenarioJudge.setType(type);
        aiAgentScenarioJudge.setConfiguration(toConfiguration(type, judgeInput, Map.of(), judgeModelEditable));

        validateJudgeConnection(aiAgentEvalTest.getWorkflowId(), aiAgentScenarioJudge.getConfiguration(), null);

        return aiAgentScenarioJudgeService.createAiAgentScenarioJudge(aiAgentScenarioJudge);
    }

    private String getAgentToolName(AiAgentEvalTest aiAgentEvalTest, @Nullable String toolName) {
        String requiredToolName = getRequiredText(toolName, "The simulated tool name");

        WorkflowTask workflowTask = getAgentTask(
            aiAgentEvalTest.getWorkflowId(), aiAgentEvalTest.getWorkflowNodeName());

        List<AiAgentEvalAgentElementDTO> elements = toElements(workflowTask.getExtensions());

        if (hasToolsProvider(elements)) {
            return requiredToolName;
        }

        Set<String> toolNames = new TreeSet<>();

        collectToolNames(elements, toolNames);

        if (!toolNames.contains(requiredToolName)) {
            throw new IllegalArgumentException(
                "The agent has no tool named '" + requiredToolName + "'. Its tools are " + toolNames);
        }

        return requiredToolName;
    }

    private Set<String> getAgentJudgeNames(
        String workflowId, String workflowNodeName, @Nullable Long excludedJudgeId) {

        Set<String> names = new HashSet<>();

        for (AiAgentJudge aiAgentJudge : aiAgentJudgeService.getAgentJudges(workflowId, workflowNodeName)) {
            if (!Objects.equals(excludedJudgeId, aiAgentJudge.getId())) {
                names.add(aiAgentJudge.getName());
            }
        }

        return names;
    }

    private Set<String> getAllJudgeNames(
        String workflowId, String workflowNodeName, @Nullable Long excludedAgentJudgeId) {

        Set<String> names = getAgentJudgeNames(workflowId, workflowNodeName, excludedAgentJudgeId);

        List<AiAgentEvalTest> aiAgentEvalTests = aiAgentEvalTestService.getAgentEvalTests(
            workflowId, workflowNodeName);

        for (AiAgentEvalTest aiAgentEvalTest : aiAgentEvalTests) {
            List<AiAgentEvalScenario> aiAgentEvalScenarios = aiAgentEvalScenarioService.getAgentEvalScenarios(
                aiAgentEvalTest.getId());

            for (AiAgentEvalScenario aiAgentEvalScenario : aiAgentEvalScenarios) {
                List<AiAgentScenarioJudge> aiAgentScenarioJudges = aiAgentScenarioJudgeService.getAgentScenarioJudges(
                    aiAgentEvalScenario.getId());

                for (AiAgentScenarioJudge aiAgentScenarioJudge : aiAgentScenarioJudges) {
                    names.add(aiAgentScenarioJudge.getName());
                }
            }
        }

        return names;
    }

    private WorkflowTask getAgentTask(String workflowId, String workflowNodeName) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            if (Objects.equals(workflowTask.getName(), workflowNodeName)) {
                return workflowTask;
            }
        }

        throw new IllegalArgumentException(
            "Workflow " + workflowId + " has no AI Agent step named '" + workflowNodeName + "'");
    }

    private static String getRequiredText(@Nullable String text, String description) {
        String requiredText = StringUtils.stripToNull(text);

        if (requiredText == null) {
            throw new IllegalArgumentException(description + " is required");
        }

        return requiredText;
    }

    private static AiAgentJudgeType getRequiredType(AiAgentJudgeInputDTO judgeInput) {
        AiAgentJudgeType type = judgeInput.type();

        if (type == null) {
            throw new IllegalArgumentException("The judge type is required");
        }

        return type;
    }

    private Set<String> getScenarioJudgeNames(
        AiAgentEvalTest aiAgentEvalTest, long scenarioId, @Nullable Long excludedJudgeId) {

        Set<String> names = getAgentJudgeNames(
            aiAgentEvalTest.getWorkflowId(), aiAgentEvalTest.getWorkflowNodeName(), null);

        for (AiAgentScenarioJudge aiAgentScenarioJudge : aiAgentScenarioJudgeService.getAgentScenarioJudges(
            scenarioId)) {

            if (!Objects.equals(excludedJudgeId, aiAgentScenarioJudge.getId())) {
                names.add(aiAgentScenarioJudge.getName());
            }
        }

        return names;
    }

    private AiAgentEvalTest getScenarioTest(long scenarioId) {
        AiAgentEvalScenario aiAgentEvalScenario = aiAgentEvalScenarioService.getAgentEvalScenario(scenarioId);

        return aiAgentEvalTestService.getAgentEvalTest(aiAgentEvalScenario.getAgentEvalTestId());
    }

    private List<AiAgentEvalScenarioDTO> getScenarios(long testId) {
        List<AiAgentEvalScenarioDTO> scenarios = new ArrayList<>();

        for (AiAgentEvalScenario aiAgentEvalScenario : aiAgentEvalScenarioService.getAgentEvalScenarios(testId)) {
            long scenarioId = aiAgentEvalScenario.getId();

            scenarios.add(
                new AiAgentEvalScenarioDTO(
                    aiAgentEvalScenario, aiAgentScenarioJudgeService.getAgentScenarioJudges(scenarioId),
                    aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulations(scenarioId)));
        }

        return scenarios;
    }

    private static <T> List<T> nullToEmpty(@Nullable List<T> list) {
        return list == null ? List.of() : list;
    }

    private AiAgentScenarioToolSimulation saveToolSimulation(
        AiAgentEvalTest aiAgentEvalTest, long scenarioId, AiAgentToolSimulationInputDTO toolSimulationInput) {

        String toolName = getAgentToolName(aiAgentEvalTest, toolSimulationInput.toolName());
        String responsePrompt = getRequiredText(
            toolSimulationInput.responsePrompt(), "The response prompt of the simulated tool");

        for (AiAgentScenarioToolSimulation toolSimulation : aiAgentScenarioToolSimulationService
            .getAgentScenarioToolSimulations(scenarioId)) {

            if (Objects.equals(toolName, toolSimulation.getToolName())) {
                toolSimulation.setResponsePrompt(responsePrompt);

                if (toolSimulationInput.simulationModel() != null) {
                    toolSimulation.setSimulationModel(StringUtils.trimToNull(toolSimulationInput.simulationModel()));
                }

                return aiAgentScenarioToolSimulationService.updateAiAgentScenarioToolSimulation(toolSimulation);
            }
        }

        AiAgentScenarioToolSimulation toolSimulation = new AiAgentScenarioToolSimulation();

        toolSimulation.setAgentEvalScenarioId(scenarioId);
        toolSimulation.setToolName(toolName);
        toolSimulation.setResponsePrompt(responsePrompt);
        toolSimulation.setSimulationModel(StringUtils.trimToNull(toolSimulationInput.simulationModel()));

        return aiAgentScenarioToolSimulationService.createAiAgentScenarioToolSimulation(toolSimulation);
    }

    private static void collectToolNames(List<AiAgentEvalAgentElementDTO> elements, Set<String> toolNames) {
        for (AiAgentEvalAgentElementDTO element : elements) {
            if (element.toolName() != null) {
                toolNames.add(element.toolName());
            }

            collectToolNames(element.elements(), toolNames);
        }
    }

    private static Map<String, Object> toConfiguration(
        AiAgentJudgeType type, AiAgentJudgeInputDTO judgeInput, Map<String, ?> existingConfiguration,
        boolean judgeModelEditable) {

        Map<String, Object> configuration = judgeInput.configuration();

        return AiAgentJudgeConfigurations.toConfiguration(
            type, configuration == null ? Map.of() : configuration, existingConfiguration, judgeModelEditable);
    }

    private static boolean hasToolsProvider(List<AiAgentEvalAgentElementDTO> elements) {
        for (AiAgentEvalAgentElementDTO element : elements) {
            if (element.toolsProvider() || hasToolsProvider(element.elements())) {
                return true;
            }
        }

        return false;
    }

    private AiAgentEvalAgentElementDTO toElement(String kind, ClusterElement clusterElement) {
        Map<String, ?> parameters = clusterElement.getParameters();

        String toolName = null;
        boolean toolsProvider = false;

        if (TOOLS.equals(kind)) {
            ClusterElementDefinition clusterElementDefinition =
                clusterElementDefinitionService.getClusterElementDefinition(
                    clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                    clusterElement.getClusterElementName());

            toolsProvider = clusterElementDefinition.isToolsProvider();
        }

        if (TOOLS.equals(kind) && !toolsProvider) {
            toolName = ToolNameUtils.getCustomToolName(parameters);

            if (toolName == null) {
                toolName = ToolNameUtils.getDefaultToolName(
                    clusterElement.getComponentName(), clusterElement.getClusterElementName());
            }
        }

        return new AiAgentEvalAgentElementDTO(
            kind, clusterElement.getComponentName(), clusterElement.getClusterElementName(), clusterElement.getLabel(),
            toolName, toolsProvider, parameters, toElements(clusterElement.getExtensions()));
    }

    private List<AiAgentEvalAgentElementDTO> toElements(Map<String, ?> extensions) {
        List<AiAgentEvalAgentElementDTO> elements = new ArrayList<>();

        Map<String, Object> clusterElementMap = new TreeMap<>(ClusterElementMap.of(extensions));

        for (Map.Entry<String, Object> entry : clusterElementMap.entrySet()) {
            if (entry.getValue() instanceof ClusterElement clusterElement) {
                elements.add(toElement(entry.getKey(), clusterElement));
            } else if (entry.getValue() instanceof List<?> clusterElements) {
                for (Object item : clusterElements) {
                    if (item instanceof ClusterElement clusterElement) {
                        elements.add(toElement(entry.getKey(), clusterElement));
                    }
                }
            }
        }

        return elements;
    }

    private static void validateScenario(AiAgentEvalScenario aiAgentEvalScenario) {
        String name = getRequiredText(aiAgentEvalScenario.getName(), "The scenario name");

        if (aiAgentEvalScenario.getType() == null) {
            throw new IllegalArgumentException("Scenario '" + name + "' needs a type: SINGLE_TURN or MULTI_TURN");
        }

        if (aiAgentEvalScenario.getType() == AiAgentScenarioType.SINGLE_TURN
            && aiAgentEvalScenario.getUserMessage() == null) {

            throw new IllegalArgumentException("SINGLE_TURN scenario '" + name + "' needs a userMessage");
        }

        if (aiAgentEvalScenario.getType() == AiAgentScenarioType.MULTI_TURN
            && aiAgentEvalScenario.getPersonaPrompt() == null) {

            throw new IllegalArgumentException("MULTI_TURN scenario '" + name + "' needs a personaPrompt");
        }

        if (aiAgentEvalScenario.getMaxTurns() < 1 || aiAgentEvalScenario.getMaxTurns() > MAX_TURNS) {
            throw new IllegalArgumentException(
                "maxTurns of scenario '" + name + "' must be between 1 and " + MAX_TURNS);
        }

        if (aiAgentEvalScenario.getNumberOfRuns() < 1
            || aiAgentEvalScenario.getNumberOfRuns() > MAX_NUMBER_OF_RUNS) {

            throw new IllegalArgumentException(
                "numberOfRuns of scenario '" + name + "' must be between 1 and " + MAX_NUMBER_OF_RUNS);
        }
    }

    private static void validateUnchangedType(AiAgentJudgeInputDTO judgeInput, AiAgentJudgeType type) {
        if (judgeInput.type() != null && judgeInput.type() != type) {
            throw new IllegalArgumentException(
                "The type of a judge cannot change from " + type + " to " + judgeInput.type()
                    + " - delete the judge and create a new one");
        }
    }

    private void checkJudgeConnectionAccess(String workflowId, long connectionId, long environmentId) {
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {
            return;
        }

        ConnectionAccess connectionAccess = workflowConnectionAccessResolvers.orderedStream()
            .map(resolver -> resolver.resolveConnectionAccess(workflowId, connectionId, environmentId))
            .filter(curConnectionAccess -> curConnectionAccess != ConnectionAccess.ABSTAIN)
            .findFirst()
            .orElse(ConnectionAccess.DENIED);

        if (connectionAccess != ConnectionAccess.GRANTED) {
            throw new AccessDeniedException(
                "Connection %d cannot be used by the judges of workflow %s in environment %d".formatted(
                    connectionId, workflowId, environmentId));
        }
    }

    private void validateJudgeConnection(
        String workflowId, Map<String, ?> configuration, @Nullable Long environmentId) {

        Object connectionIdValue = configuration.get("connectionId");

        if (connectionIdValue == null) {
            return;
        }

        if (!(connectionIdValue instanceof Number connectionIdNumber)) {
            throw new IllegalArgumentException("The judge connectionId must be a number");
        }

        long connectionId = connectionIdNumber.longValue();

        Connection connection = connectionService.getConnection(connectionId);

        long connectionEnvironmentId = connection.getEnvironmentId();

        if (environmentId != null && connectionEnvironmentId != environmentId) {
            throw new IllegalArgumentException(
                "The judge connection " + connectionId + " does not belong to environment " + environmentId);
        }

        checkJudgeConnectionAccess(workflowId, connectionId, connectionEnvironmentId);

        Object componentName = configuration.get("componentName");

        if (componentName != null && !Objects.equals(componentName, connection.getComponentName())) {
            throw new IllegalArgumentException(
                "The judge componentName " + componentName + " does not match the component " +
                    connection.getComponentName() + " of connection " + connectionId);
        }
    }

    private void validateRunJudgeConnections(
        AiAgentEvalTest aiAgentEvalTest, long environmentId, List<Long> scenarioIds, List<Long> agentJudgeIds,
        Set<Long> testScenarioIds) {

        String workflowId = aiAgentEvalTest.getWorkflowId();

        List<AiAgentJudge> aiAgentJudges = aiAgentJudgeService.getAgentJudges(
            workflowId, aiAgentEvalTest.getWorkflowNodeName());

        for (AiAgentJudge aiAgentJudge : aiAgentJudges) {
            if (agentJudgeIds.isEmpty() || agentJudgeIds.contains(aiAgentJudge.getId())) {
                validateJudgeConnection(workflowId, aiAgentJudge.getConfiguration(), environmentId);
            }
        }

        Collection<Long> runScenarioIds = scenarioIds.isEmpty() ? testScenarioIds : scenarioIds;

        for (Long scenarioId : runScenarioIds) {
            List<AiAgentScenarioJudge> aiAgentScenarioJudges = aiAgentScenarioJudgeService.getAgentScenarioJudges(
                scenarioId);

            for (AiAgentScenarioJudge aiAgentScenarioJudge : aiAgentScenarioJudges) {
                validateJudgeConnection(workflowId, aiAgentScenarioJudge.getConfiguration(), environmentId);
            }
        }
    }

    private static void validateUniqueJudgeName(String name, Set<String> existingNames) {
        if (existingNames.contains(name)) {
            throw new IllegalArgumentException(
                "A judge named '" + name + "' already exists for this agent or scenario");
        }
    }
}
