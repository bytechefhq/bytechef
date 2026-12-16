/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentScenarioToolSimulationService {

    AiAgentScenarioToolSimulation createAiAgentScenarioToolSimulation(AiAgentScenarioToolSimulation toolSimulation);

    void deleteAiAgentScenarioToolSimulation(long id);

    AiAgentScenarioToolSimulation getAgentScenarioToolSimulation(long id);

    List<AiAgentScenarioToolSimulation> getAgentScenarioToolSimulations(long agentEvalScenarioId);

    AiAgentScenarioToolSimulation updateAiAgentScenarioToolSimulation(AiAgentScenarioToolSimulation toolSimulation);
}
