/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import edu.umd.cs.findbugs.annotations.Nullable;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalRunFacade {

    AiAgentEvalRun startEvalRun(
        long agentEvalTestId, String name, long environmentId,
        @Nullable List<Long> scenarioIds, @Nullable List<Long> aiAgentJudgeIds);

    AiAgentEvalRun cancelEvalRun(long id);

    void recoverOrphanedRuns();
}
