/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalRunService {

    AiAgentEvalRun createAgentEvalRun(AiAgentEvalRun aiAgentEvalRun);

    void deleteAgentEvalRun(long id);

    Optional<AiAgentEvalRun> fetchAgentEvalRun(long id);

    AiAgentEvalRun getAgentEvalRun(long id);

    List<AiAgentEvalRun> getAgentEvalRuns(long agentEvalTestId);

    List<AiAgentEvalRun> getAgentEvalRunsByStatus(AiAgentEvalRunStatus status);

    AiAgentEvalRun updateAgentEvalRun(AiAgentEvalRun aiAgentEvalRun);
}
