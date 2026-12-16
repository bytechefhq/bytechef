/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentScenarioToolSimulationRepository;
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
class AgentScenarioToolSimulationServiceImpl implements AiAgentScenarioToolSimulationService {

    private final AiAgentScenarioToolSimulationRepository agentScenarioToolSimulationRepository;

    AgentScenarioToolSimulationServiceImpl(
        AiAgentScenarioToolSimulationRepository agentScenarioToolSimulationRepository) {

        this.agentScenarioToolSimulationRepository = agentScenarioToolSimulationRepository;
    }

    @Override
    public AiAgentScenarioToolSimulation createAiAgentScenarioToolSimulation(
        AiAgentScenarioToolSimulation toolSimulation) {

        return agentScenarioToolSimulationRepository.save(toolSimulation);
    }

    @Override
    public void deleteAiAgentScenarioToolSimulation(long id) {
        agentScenarioToolSimulationRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiAgentScenarioToolSimulation getAgentScenarioToolSimulation(long id) {
        return agentScenarioToolSimulationRepository.findById(id)
            .orElseThrow(
                () -> new IllegalArgumentException("AiAgentScenarioToolSimulation not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiAgentScenarioToolSimulation> getAgentScenarioToolSimulations(long agentEvalScenarioId) {
        return agentScenarioToolSimulationRepository.findByAgentEvalScenarioId(agentEvalScenarioId);
    }

    @Override
    public AiAgentScenarioToolSimulation updateAiAgentScenarioToolSimulation(
        AiAgentScenarioToolSimulation toolSimulation) {

        return agentScenarioToolSimulationRepository.save(toolSimulation);
    }
}
