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
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalScenarioRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalTestRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentJudgeRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioJudgeRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioToolSimulationRepository;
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
public class AiAgentEvalWorkflowServiceImpl implements AiAgentEvalWorkflowService {

    private final AiAgentEvalResultRepository aiAgentEvalResultRepository;
    private final AiAgentEvalRunRepository aiAgentEvalRunRepository;
    private final AiAgentEvalScenarioRepository aiAgentEvalScenarioRepository;
    private final AiAgentEvalTestRepository aiAgentEvalTestRepository;
    private final AiAgentJudgeRepository aiAgentJudgeRepository;
    private final AiAgentScenarioJudgeRepository aiAgentScenarioJudgeRepository;
    private final AiAgentScenarioToolSimulationRepository aiAgentScenarioToolSimulationRepository;

    @SuppressFBWarnings("EI")
    public AiAgentEvalWorkflowServiceImpl(
        AiAgentEvalResultRepository aiAgentEvalResultRepository, AiAgentEvalRunRepository aiAgentEvalRunRepository,
        AiAgentEvalScenarioRepository aiAgentEvalScenarioRepository,
        AiAgentEvalTestRepository aiAgentEvalTestRepository, AiAgentJudgeRepository aiAgentJudgeRepository,
        AiAgentScenarioJudgeRepository aiAgentScenarioJudgeRepository,
        AiAgentScenarioToolSimulationRepository aiAgentScenarioToolSimulationRepository) {

        this.aiAgentEvalResultRepository = aiAgentEvalResultRepository;
        this.aiAgentEvalRunRepository = aiAgentEvalRunRepository;
        this.aiAgentEvalScenarioRepository = aiAgentEvalScenarioRepository;
        this.aiAgentEvalTestRepository = aiAgentEvalTestRepository;
        this.aiAgentJudgeRepository = aiAgentJudgeRepository;
        this.aiAgentScenarioJudgeRepository = aiAgentScenarioJudgeRepository;
        this.aiAgentScenarioToolSimulationRepository = aiAgentScenarioToolSimulationRepository;
    }

    @Override
    public Optional<String> fetchEvalResultWorkflowId(long id) {
        Optional<AiAgentEvalResult> aiAgentEvalResult = aiAgentEvalResultRepository.findById(id);

        return aiAgentEvalResult.flatMap(result -> fetchEvalRunWorkflowId(result.getAgentEvalRunId()));
    }

    @Override
    public Optional<String> fetchEvalRunWorkflowId(long id) {
        Optional<AiAgentEvalRun> aiAgentEvalRun = aiAgentEvalRunRepository.findById(id);

        return aiAgentEvalRun.map(AiAgentEvalRun::getWorkflowId);
    }

    @Override
    public Optional<String> fetchEvalScenarioWorkflowId(long id) {
        Optional<AiAgentEvalScenario> aiAgentEvalScenario = aiAgentEvalScenarioRepository.findById(id);

        return aiAgentEvalScenario.flatMap(scenario -> fetchEvalTestWorkflowId(scenario.getAgentEvalTestId()));
    }

    @Override
    public Optional<String> fetchEvalTestWorkflowId(long id) {
        Optional<AiAgentEvalTest> aiAgentEvalTest = aiAgentEvalTestRepository.findById(id);

        return aiAgentEvalTest.map(AiAgentEvalTest::getWorkflowId);
    }

    @Override
    public Optional<String> fetchJudgeWorkflowId(long id) {
        Optional<AiAgentJudge> aiAgentJudge = aiAgentJudgeRepository.findById(id);

        return aiAgentJudge.map(AiAgentJudge::getWorkflowId);
    }

    @Override
    public Optional<String> fetchScenarioJudgeWorkflowId(long id) {
        Optional<AiAgentScenarioJudge> aiAgentScenarioJudge = aiAgentScenarioJudgeRepository.findById(id);

        return aiAgentScenarioJudge
            .flatMap(scenarioJudge -> fetchEvalScenarioWorkflowId(scenarioJudge.getAgentEvalScenarioId()));
    }

    @Override
    public Optional<String> fetchScenarioToolSimulationWorkflowId(long id) {
        Optional<AiAgentScenarioToolSimulation> aiAgentScenarioToolSimulation =
            aiAgentScenarioToolSimulationRepository.findById(id);

        return aiAgentScenarioToolSimulation
            .flatMap(toolSimulation -> fetchEvalScenarioWorkflowId(toolSimulation.getAgentEvalScenarioId()));
    }
}
