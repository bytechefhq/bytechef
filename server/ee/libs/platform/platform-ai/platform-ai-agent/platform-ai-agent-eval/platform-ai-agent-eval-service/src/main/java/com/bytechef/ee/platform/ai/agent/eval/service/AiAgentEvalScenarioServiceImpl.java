/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalScenarioRepository;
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
class AgentEvalScenarioServiceImpl implements AiAgentEvalScenarioService {

    private final AiAgentEvalScenarioRepository agentEvalScenarioRepository;

    AgentEvalScenarioServiceImpl(AiAgentEvalScenarioRepository agentEvalScenarioRepository) {
        this.agentEvalScenarioRepository = agentEvalScenarioRepository;
    }

    @Override
    public AiAgentEvalScenario createAiAgentEvalScenario(AiAgentEvalScenario aiAgentEvalScenario) {
        int maxTurns = aiAgentEvalScenario.getMaxTurns();

        if (maxTurns < 1 || maxTurns > 50) {
            aiAgentEvalScenario.setMaxTurns(10);
        }

        return agentEvalScenarioRepository.save(aiAgentEvalScenario);
    }

    @Override
    public void deleteAiAgentEvalScenario(long id) {
        agentEvalScenarioRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentEvalScenario getAgentEvalScenario(long id) {
        return agentEvalScenarioRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiAgentEvalScenario not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentEvalScenario> getAgentEvalScenarios(long agentEvalTestId) {
        return agentEvalScenarioRepository.findByAgentEvalTestId(agentEvalTestId);
    }

    @Override
    public AiAgentEvalScenario updateAiAgentEvalScenario(AiAgentEvalScenario aiAgentEvalScenario) {
        int maxTurns = aiAgentEvalScenario.getMaxTurns();

        if (maxTurns < 1 || maxTurns > 50) {
            aiAgentEvalScenario.setMaxTurns(10);
        }

        return agentEvalScenarioRepository.save(aiAgentEvalScenario);
    }
}
