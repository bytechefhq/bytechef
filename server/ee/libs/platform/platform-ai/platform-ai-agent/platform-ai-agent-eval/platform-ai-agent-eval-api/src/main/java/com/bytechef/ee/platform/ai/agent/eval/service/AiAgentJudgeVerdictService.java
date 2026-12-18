/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentJudgeVerdictService {

    AiAgentJudgeVerdict createAgentJudgeVerdict(AiAgentJudgeVerdict agentJudgeVerdict);

    void deleteAgentJudgeVerdict(long id);

    AiAgentJudgeVerdict getAgentJudgeVerdict(long id);

    List<AiAgentJudgeVerdict> getAgentJudgeVerdicts(long agentEvalResultId);
}
