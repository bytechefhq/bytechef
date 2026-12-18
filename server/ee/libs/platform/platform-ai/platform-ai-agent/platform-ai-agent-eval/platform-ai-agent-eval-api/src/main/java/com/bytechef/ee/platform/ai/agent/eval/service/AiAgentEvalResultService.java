/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalResultService {

    AiAgentEvalResult createAgentEvalResult(AiAgentEvalResult aiAgentEvalResult);

    void deleteAgentEvalResult(long id);

    Optional<AiAgentEvalResult> fetchAgentEvalResult(long id);

    AiAgentEvalResult getAgentEvalResult(long id);

    List<AiAgentEvalResult> getAgentEvalResults(long agentEvalRunId);

    AiAgentEvalResult updateAgentEvalResult(AiAgentEvalResult aiAgentEvalResult);
}
