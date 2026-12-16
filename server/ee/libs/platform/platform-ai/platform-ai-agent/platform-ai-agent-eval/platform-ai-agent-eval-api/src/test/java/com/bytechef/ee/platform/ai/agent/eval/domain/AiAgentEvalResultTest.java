/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultConclusion;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalResultTest {

    @Test
    void testStoredConclusionWins() {
        AiAgentEvalResult evalResult = buildResult(AiAgentEvalResultStatus.COMPLETED, null);

        evalResult.setConclusion(AiAgentEvalResultConclusion.INCONCLUSIVE);

        assertEquals(AiAgentEvalResultConclusion.INCONCLUSIVE, evalResult.getConclusion());
    }

    @Test
    void testRowWithoutConclusionIsDerivedFromScore() {
        assertEquals(
            AiAgentEvalResultConclusion.PASS,
            buildResult(AiAgentEvalResultStatus.COMPLETED, 1.0).getConclusion());
        assertEquals(
            AiAgentEvalResultConclusion.FAIL,
            buildResult(AiAgentEvalResultStatus.COMPLETED, 0.5).getConclusion());
    }

    @Test
    void testRowWithoutConclusionOrScoreHasNoConclusion() {
        assertNull(buildResult(AiAgentEvalResultStatus.COMPLETED, null).getConclusion());
        assertNull(buildResult(AiAgentEvalResultStatus.FAILED, 1.0).getConclusion());
    }

    private static AiAgentEvalResult buildResult(AiAgentEvalResultStatus status, Double score) {
        AiAgentEvalResult evalResult = new AiAgentEvalResult();

        evalResult.setStatus(status);
        evalResult.setScore(score);

        return evalResult;
    }
}
