/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalConfigurationDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalRunDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTranscriptDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalFacade {

    AiAgentEvalRun cancelRun(long runId);

    AiAgentJudge createAgentJudge(
        String workflowId, String workflowNodeName, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentScenarioJudge createScenarioJudge(
        long scenarioId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    List<AiAgentEvalScenarioDTO> createScenarios(long testId, List<AiAgentEvalScenarioInputDTO> scenarioInputs);

    AiAgentEvalTest createTest(
        String workflowId, String workflowNodeName, String name, @Nullable String description);

    void deleteAgentJudge(long judgeId);

    void deleteScenario(long scenarioId);

    void deleteScenarioJudge(long judgeId);

    void deleteTest(long testId);

    void deleteToolSimulation(long toolSimulationId);

    Optional<AiAgentEvalRun> fetchEvalRun(long runId);

    Optional<AiAgentEvalResult> fetchResult(long resultId);

    Optional<AiAgentEvalTest> fetchTest(long testId);

    List<AiAgentJudge> getAgentJudges(String workflowId, String workflowNodeName);

    AiAgentEvalConfigurationDTO getConfiguration(String workflowId, String workflowNodeName);

    AiAgentEvalRunDTO getRun(long runId);

    List<AiAgentEvalRun> getRuns(long testId);

    List<AiAgentEvalTest> getTests(String workflowId, String workflowNodeName);

    AiAgentEvalTranscriptDTO getTranscript(long resultId);

    AiAgentScenarioToolSimulation saveToolSimulation(
        long scenarioId, AiAgentToolSimulationInputDTO toolSimulationInput);

    AiAgentEvalRun startRun(
        long testId, String name, long environmentId, List<Long> scenarioIds, List<Long> agentJudgeIds);

    AiAgentJudge updateAgentJudge(long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentEvalScenario updateScenario(long scenarioId, AiAgentEvalScenarioInputDTO scenarioInput);

    AiAgentScenarioJudge updateScenarioJudge(
        long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentEvalTest updateTest(long testId, @Nullable String name, @Nullable String description);

    AiAgentScenarioToolSimulation updateToolSimulation(
        long toolSimulationId, AiAgentToolSimulationInputDTO toolSimulationInput);
}
