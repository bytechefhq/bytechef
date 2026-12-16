/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalTestService {

    AiAgentEvalTest createAiAgentEvalTest(AiAgentEvalTest aiAgentEvalTest);

    void deleteAiAgentEvalTest(long id);

    void deleteAgentEvalTestsByWorkflowId(String workflowId);

    Optional<AiAgentEvalTest> fetchAgentEvalTest(long id);

    AiAgentEvalTest getAgentEvalTest(long id);

    List<AiAgentEvalTest> getAgentEvalTests(String workflowId, String workflowNodeName);

    AiAgentEvalTest updateAiAgentEvalTest(AiAgentEvalTest aiAgentEvalTest);
}
