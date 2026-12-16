/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentScenarioJudgeService {

    AiAgentScenarioJudge createAiAgentScenarioJudge(AiAgentScenarioJudge agentScenarioJudge);

    void deleteAiAgentScenarioJudge(long id);

    AiAgentScenarioJudge getAgentScenarioJudge(long id);

    List<AiAgentScenarioJudge> getAgentScenarioJudges(long agentEvalScenarioId);

    AiAgentScenarioJudge updateAiAgentScenarioJudge(AiAgentScenarioJudge agentScenarioJudge);
}
