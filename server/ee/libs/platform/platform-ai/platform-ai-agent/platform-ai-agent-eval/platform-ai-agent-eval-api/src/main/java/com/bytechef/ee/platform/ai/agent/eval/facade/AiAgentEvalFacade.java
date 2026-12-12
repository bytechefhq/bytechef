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
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalFacade {

    AiAgentEvalRun cancelRun(String workflowId, long runId);

    AiAgentJudge createAgentJudge(
        String workflowId, String workflowNodeName, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentScenarioJudge createScenarioJudge(
        String workflowId, long scenarioId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    List<AiAgentEvalScenarioDTO> createScenarios(
        String workflowId, long testId, List<AiAgentEvalScenarioInputDTO> scenarioInputs);

    AiAgentEvalTest createTest(
        String workflowId, String workflowNodeName, String name, @Nullable String description);

    void deleteAgentJudge(String workflowId, long judgeId);

    void deleteScenario(String workflowId, long scenarioId);

    void deleteScenarioJudge(String workflowId, long judgeId);

    void deleteTest(String workflowId, long testId);

    void deleteToolSimulation(String workflowId, long toolSimulationId);

    List<AiAgentJudge> getAgentJudges(String workflowId, String workflowNodeName);

    AiAgentEvalConfigurationDTO getConfiguration(String workflowId, String workflowNodeName);

    AiAgentEvalRun getEvalRun(String workflowId, long runId);

    AiAgentEvalResult getResult(String workflowId, long resultId);

    AiAgentEvalRunDTO getRun(String workflowId, long runId);

    List<AiAgentEvalRun> getRuns(String workflowId, long testId);

    AiAgentEvalTest getTest(String workflowId, long testId);

    List<AiAgentEvalTest> getTests(String workflowId, String workflowNodeName);

    AiAgentEvalTranscriptDTO getTranscript(String workflowId, long resultId);

    AiAgentScenarioToolSimulation saveToolSimulation(
        String workflowId, long scenarioId, AiAgentToolSimulationInputDTO toolSimulationInput);

    AiAgentEvalRun startRun(
        String workflowId, long testId, String name, long environmentId, List<Long> scenarioIds,
        List<Long> agentJudgeIds);

    AiAgentJudge updateAgentJudge(
        String workflowId, long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentEvalScenario updateScenario(
        String workflowId, long scenarioId, AiAgentEvalScenarioInputDTO scenarioInput);

    AiAgentScenarioJudge updateScenarioJudge(
        String workflowId, long judgeId, AiAgentJudgeInputDTO judgeInput, boolean judgeModelEditable);

    AiAgentEvalTest updateTest(
        String workflowId, long testId, @Nullable String name, @Nullable String description);

    AiAgentScenarioToolSimulation updateToolSimulation(
        String workflowId, long toolSimulationId, AiAgentToolSimulationInputDTO toolSimulationInput);
}
