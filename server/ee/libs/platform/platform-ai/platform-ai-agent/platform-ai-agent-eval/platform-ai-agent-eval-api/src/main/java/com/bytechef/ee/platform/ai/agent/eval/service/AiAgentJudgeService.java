/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentJudgeService {

    AiAgentJudge createAiAgentJudge(AiAgentJudge agentJudge);

    void deleteAiAgentJudge(long id);

    void deleteAgentJudgesByWorkflowId(String workflowId);

    AiAgentJudge getAgentJudge(long id);

    List<AiAgentJudge> getAgentJudges(String workflowId, String workflowNodeName);

    AiAgentJudge updateAiAgentJudge(AiAgentJudge agentJudge);
}
