/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
class AiAgentEvalOwnershipServiceImpl implements AiAgentEvalOwnershipService {

    private final AiAgentEvalResultService aiAgentEvalResultService;
    private final AiAgentEvalRunService aiAgentEvalRunService;
    private final AiAgentEvalScenarioService aiAgentEvalScenarioService;
    private final AiAgentEvalTestService aiAgentEvalTestService;
    private final AiAgentJudgeService aiAgentJudgeService;
    private final AiAgentScenarioJudgeService aiAgentScenarioJudgeService;
    private final AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService;

    @SuppressFBWarnings("EI")
    AiAgentEvalOwnershipServiceImpl(
        AiAgentEvalResultService aiAgentEvalResultService, AiAgentEvalRunService aiAgentEvalRunService,
        AiAgentEvalScenarioService aiAgentEvalScenarioService, AiAgentEvalTestService aiAgentEvalTestService,
        AiAgentJudgeService aiAgentJudgeService, AiAgentScenarioJudgeService aiAgentScenarioJudgeService,
        AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService) {

        this.aiAgentEvalResultService = aiAgentEvalResultService;
        this.aiAgentEvalRunService = aiAgentEvalRunService;
        this.aiAgentEvalScenarioService = aiAgentEvalScenarioService;
        this.aiAgentEvalTestService = aiAgentEvalTestService;
        this.aiAgentJudgeService = aiAgentJudgeService;
        this.aiAgentScenarioJudgeService = aiAgentScenarioJudgeService;
        this.aiAgentScenarioToolSimulationService = aiAgentScenarioToolSimulationService;
    }

    @Override
    public Optional<String> fetchResultWorkflowId(long resultId) {
        Optional<AiAgentEvalResult> aiAgentEvalResult = aiAgentEvalResultService.fetchAgentEvalResult(resultId);

        return aiAgentEvalResult.flatMap(result -> fetchRunWorkflowId(result.getAgentEvalRunId()));
    }

    @Override
    public Optional<String> fetchRunWorkflowId(long runId) {
        Optional<AiAgentEvalRun> aiAgentEvalRun = aiAgentEvalRunService.fetchAgentEvalRun(runId);

        return aiAgentEvalRun.map(AiAgentEvalRun::getWorkflowId);
    }

    @Override
    public Optional<String> fetchTestWorkflowId(long testId) {
        Optional<AiAgentEvalTest> aiAgentEvalTest = aiAgentEvalTestService.fetchAgentEvalTest(testId);

        return aiAgentEvalTest.map(AiAgentEvalTest::getWorkflowId);
    }

    @Override
    public String getAgentJudgeWorkflowId(long judgeId) {
        AiAgentJudge aiAgentJudge = aiAgentJudgeService.getAgentJudge(judgeId);

        return aiAgentJudge.getWorkflowId();
    }

    @Override
    public String getRunWorkflowId(long runId) {
        AiAgentEvalRun aiAgentEvalRun = aiAgentEvalRunService.getAgentEvalRun(runId);

        return aiAgentEvalRun.getWorkflowId();
    }

    @Override
    public String getScenarioJudgeWorkflowId(long judgeId) {
        AiAgentScenarioJudge aiAgentScenarioJudge = aiAgentScenarioJudgeService.getAgentScenarioJudge(judgeId);

        return getScenarioWorkflowId(aiAgentScenarioJudge.getAgentEvalScenarioId());
    }

    @Override
    public String getScenarioWorkflowId(long scenarioId) {
        AiAgentEvalScenario aiAgentEvalScenario = aiAgentEvalScenarioService.getAgentEvalScenario(scenarioId);

        return getTestWorkflowId(aiAgentEvalScenario.getAgentEvalTestId());
    }

    @Override
    public String getTestWorkflowId(long testId) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalTestService.getAgentEvalTest(testId);

        return aiAgentEvalTest.getWorkflowId();
    }

    @Override
    public String getToolSimulationWorkflowId(long toolSimulationId) {
        AiAgentScenarioToolSimulation toolSimulation =
            aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulation(toolSimulationId);

        return getScenarioWorkflowId(toolSimulation.getAgentEvalScenarioId());
    }
}
