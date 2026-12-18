/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultConclusion;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeScope;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeVerdictStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalAgentDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalAgentElementDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalConfigurationDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalResultDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalRunDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTestDTO;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiAgentEvalToolOutputs {

    private AiAgentEvalToolOutputs() {
    }

    public static AgentOutput toAgentOutput(AiAgentEvalAgentDTO agent) {
        List<AiAgentEvalAgentElementDTO> elements = agent.elements();

        return new AgentOutput(
            agent.workflowNodeName(), agent.label(), agent.parameters(),
            elements.stream()
                .map(AiAgentEvalToolOutputs::toElementOutput)
                .toList());
    }

    public static ConfigurationOutput
        toConfigurationOutput(String workflowId, AiAgentEvalConfigurationDTO configuration) {

        List<AiAgentJudge> judges = configuration.judges();
        List<AiAgentEvalTestDTO> tests = configuration.tests();

        return new ConfigurationOutput(
            workflowId, toAgentOutput(configuration.agent()),
            judges.stream()
                .map(AiAgentEvalToolOutputs::toJudgeOutput)
                .toList(),
            tests.stream()
                .map(AiAgentEvalToolOutputs::toTestOutput)
                .toList());
    }

    public static JudgeOutput toJudgeOutput(AiAgentJudge aiAgentJudge) {
        AiAgentJudgeType type = aiAgentJudge.getType();

        return new JudgeOutput(
            aiAgentJudge.getId(), "AGENT", aiAgentJudge.getName(), type.name(), aiAgentJudge.getConfiguration());
    }

    public static JudgeOutput toJudgeOutput(AiAgentScenarioJudge aiAgentScenarioJudge) {
        AiAgentJudgeType type = aiAgentScenarioJudge.getType();

        return new JudgeOutput(
            aiAgentScenarioJudge.getId(), "SCENARIO", aiAgentScenarioJudge.getName(), type.name(),
            aiAgentScenarioJudge.getConfiguration());
    }

    public static ResultOutput toResultOutput(AiAgentEvalResultDTO resultDTO) {
        AiAgentEvalResult aiAgentEvalResult = resultDTO.result();

        AiAgentEvalResultConclusion conclusion = aiAgentEvalResult.getConclusion();
        AiAgentEvalResultStatus status = aiAgentEvalResult.getStatus();
        List<AiAgentJudgeVerdict> verdicts = resultDTO.verdicts();

        return new ResultOutput(
            aiAgentEvalResult.getId(), aiAgentEvalResult.getAgentEvalScenarioId(), resultDTO.scenarioName(),
            aiAgentEvalResult.getRunIndex(), status.name(), conclusion == null ? null : conclusion.name(),
            aiAgentEvalResult.getScore(), aiAgentEvalResult.getErrorMessage(),
            verdicts.stream()
                .map(AiAgentEvalToolOutputs::toVerdictOutput)
                .toList());
    }

    public static RunOutput toRunOutput(AiAgentEvalRun aiAgentEvalRun) {
        Long environmentId = aiAgentEvalRun.getEnvironmentId();

        String environment = null;

        if (environmentId != null && environmentId >= 0 && environmentId < Environment.values().length) {
            Environment runEnvironment = Environment.values()[Math.toIntExact(environmentId)];

            environment = runEnvironment.name();
        }

        AiAgentEvalRunStatus status = aiAgentEvalRun.getStatus();

        return new RunOutput(
            aiAgentEvalRun.getId(), aiAgentEvalRun.getAgentEvalTestId(), aiAgentEvalRun.getName(), status.name(),
            aiAgentEvalRun.getAverageScore(), aiAgentEvalRun.getCompletedScenarios(),
            aiAgentEvalRun.getTotalScenarios(), aiAgentEvalRun.getAgentVersion(), environment,
            aiAgentEvalRun.getStartedDate(), aiAgentEvalRun.getCompletedDate(), aiAgentEvalRun.getTotalInputTokens(),
            aiAgentEvalRun.getTotalOutputTokens());
    }

    public static RunDetailOutput toRunDetailOutput(AiAgentEvalRunDTO runDTO) {
        List<AiAgentEvalResultDTO> results = runDTO.results();

        return new RunDetailOutput(
            toRunOutput(runDTO.run()),
            results.stream()
                .map(AiAgentEvalToolOutputs::toResultOutput)
                .toList());
    }

    public static ScenarioOutput toScenarioOutput(AiAgentEvalScenarioDTO scenarioDTO) {
        return toScenarioOutput(
            scenarioDTO.scenario(), scenarioDTO.judges(), scenarioDTO.toolSimulations());
    }

    public static ScenarioOutput toScenarioOutput(
        AiAgentEvalScenario aiAgentEvalScenario, List<AiAgentScenarioJudge> judges,
        List<AiAgentScenarioToolSimulation> toolSimulations) {

        AiAgentScenarioType type = aiAgentEvalScenario.getType();

        return new ScenarioOutput(
            aiAgentEvalScenario.getId(), aiAgentEvalScenario.getName(), type.name(),
            aiAgentEvalScenario.getUserMessage(), aiAgentEvalScenario.getExpectedOutput(),
            aiAgentEvalScenario.getPersonaPrompt(), aiAgentEvalScenario.getMaxTurns(),
            aiAgentEvalScenario.getNumberOfRuns(),
            judges.stream()
                .map(AiAgentEvalToolOutputs::toJudgeOutput)
                .toList(),
            toolSimulations.stream()
                .map(AiAgentEvalToolOutputs::toToolSimulationOutput)
                .toList());
    }

    public static TestOutput toTestOutput(AiAgentEvalTest aiAgentEvalTest, List<ScenarioOutput> scenarios) {
        return new TestOutput(
            aiAgentEvalTest.getId(), aiAgentEvalTest.getWorkflowNodeName(), aiAgentEvalTest.getName(),
            aiAgentEvalTest.getDescription(), scenarios);
    }

    public static ToolSimulationOutput toToolSimulationOutput(AiAgentScenarioToolSimulation toolSimulation) {
        return new ToolSimulationOutput(
            toolSimulation.getId(), toolSimulation.getAgentEvalScenarioId(), toolSimulation.getToolName(),
            toolSimulation.getResponsePrompt(), toolSimulation.getSimulationModel());
    }

    public static VerdictOutput toVerdictOutput(AiAgentJudgeVerdict aiAgentJudgeVerdict) {
        AiAgentJudgeScope judgeScope = aiAgentJudgeVerdict.getJudgeScope();
        AiAgentJudgeType judgeType = aiAgentJudgeVerdict.getJudgeType();
        AiAgentJudgeVerdictStatus status = aiAgentJudgeVerdict.getStatus();

        return new VerdictOutput(
            aiAgentJudgeVerdict.getJudgeName(), judgeType == null ? null : judgeType.name(),
            judgeScope == null ? null : judgeScope.name(), status == null ? null : status.name(),
            aiAgentJudgeVerdict.getScore(), aiAgentJudgeVerdict.getReasonCode(), aiAgentJudgeVerdict.getExplanation());
    }

    private static ElementOutput toElementOutput(AiAgentEvalAgentElementDTO element) {
        List<AiAgentEvalAgentElementDTO> elements = element.elements();

        return new ElementOutput(
            element.kind(), element.componentName(), element.elementName(), element.label(), element.toolName(),
            element.toolsProvider(), element.parameters(),
            elements.stream()
                .map(AiAgentEvalToolOutputs::toElementOutput)
                .toList());
    }

    private static TestOutput toTestOutput(AiAgentEvalTestDTO testDTO) {
        List<AiAgentEvalScenarioDTO> scenarios = testDTO.scenarios();

        return toTestOutput(
            testDTO.test(),
            scenarios.stream()
                .map(AiAgentEvalToolOutputs::toScenarioOutput)
                .toList());
    }

    @SuppressFBWarnings("EI")
    public record AgentOutput(
        String workflowNodeName, @Nullable String label, Map<String, ?> parameters, List<ElementOutput> elements) {
    }

    @SuppressFBWarnings("EI")
    public record ConfigurationOutput(
        String workflowId, AgentOutput agent, List<JudgeOutput> agentJudges, List<TestOutput> tests) {
    }

    @SuppressFBWarnings("EI")
    public record ElementOutput(
        String kind, String componentName, String elementName, @Nullable String label, @Nullable String toolName,
        boolean toolsProvider, Map<String, ?> parameters, List<ElementOutput> elements) {
    }

    @SuppressFBWarnings("EI")
    public record JudgeOutput(
        @Nullable Long id, String scope, String name, String type, Map<String, ?> configuration) {
    }

    @SuppressFBWarnings("EI")
    public record ResultOutput(
        @Nullable Long id, @Nullable Long scenarioId, @Nullable String scenarioName, int runIndex, String status,
        @Nullable String conclusion, @Nullable Double score, @Nullable String errorMessage,
        List<VerdictOutput> verdicts) {
    }

    @SuppressFBWarnings("EI")
    public record RunDetailOutput(RunOutput run, List<ResultOutput> results) {
    }

    public record RunOutput(
        @Nullable Long id, @Nullable Long testId, @Nullable String name, String status, @Nullable Double averageScore,
        int completedScenarioRuns, int totalScenarioRuns, @Nullable String agentVersion, @Nullable String environment,
        @Nullable Instant startedDate, @Nullable Instant completedDate, int inputTokens, int outputTokens) {
    }

    @SuppressFBWarnings("EI")
    public record ScenarioOutput(
        @Nullable Long id, String name, String type, @Nullable String userMessage, @Nullable String expectedOutput,
        @Nullable String personaPrompt, int maxTurns, int numberOfRuns, List<JudgeOutput> judges,
        List<ToolSimulationOutput> toolSimulations) {
    }

    @SuppressFBWarnings("EI")
    public record TestOutput(
        @Nullable Long id, String workflowNodeName, String name, @Nullable String description,
        List<ScenarioOutput> scenarios) {
    }

    public record ToolSimulationOutput(
        @Nullable Long id, @Nullable Long scenarioId, String toolName, String responsePrompt,
        @Nullable String simulationModel) {
    }

    public record VerdictOutput(
        String judgeName, @Nullable String type, @Nullable String scope, @Nullable String status,
        @Nullable Double score, @Nullable String reasonCode, @Nullable String explanation) {
    }
}
