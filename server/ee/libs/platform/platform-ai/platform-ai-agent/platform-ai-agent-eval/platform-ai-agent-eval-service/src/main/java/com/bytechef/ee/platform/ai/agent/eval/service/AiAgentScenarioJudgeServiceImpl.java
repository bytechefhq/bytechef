/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioJudgeRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
class AgentScenarioJudgeServiceImpl implements AiAgentScenarioJudgeService {

    private final AiAgentScenarioJudgeRepository agentScenarioJudgeRepository;

    AgentScenarioJudgeServiceImpl(AiAgentScenarioJudgeRepository agentScenarioJudgeRepository) {
        this.agentScenarioJudgeRepository = agentScenarioJudgeRepository;
    }

    @Override
    public AiAgentScenarioJudge createAiAgentScenarioJudge(AiAgentScenarioJudge agentScenarioJudge) {
        return agentScenarioJudgeRepository.save(agentScenarioJudge);
    }

    @Override
    public void deleteAiAgentScenarioJudge(long id) {
        agentScenarioJudgeRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentScenarioJudge getAgentScenarioJudge(long id) {
        return agentScenarioJudgeRepository.findById(id)
            .orElseThrow(
                () -> new IllegalArgumentException("AiAgentScenarioJudge not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentScenarioJudge> getAgentScenarioJudges(long agentEvalScenarioId) {
        return agentScenarioJudgeRepository.findByAgentEvalScenarioId(agentEvalScenarioId);
    }

    @Override
    public AiAgentScenarioJudge updateAiAgentScenarioJudge(AiAgentScenarioJudge agentScenarioJudge) {
        return agentScenarioJudgeRepository.save(agentScenarioJudge);
    }
}
