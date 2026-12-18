/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalScenarioService {

    AiAgentEvalScenario createAiAgentEvalScenario(AiAgentEvalScenario aiAgentEvalScenario);

    void deleteAiAgentEvalScenario(long id);

    AiAgentEvalScenario getAgentEvalScenario(long id);

    List<AiAgentEvalScenario> getAgentEvalScenarios(long agentEvalTestId);

    AiAgentEvalScenario updateAiAgentEvalScenario(AiAgentEvalScenario aiAgentEvalScenario);
}
