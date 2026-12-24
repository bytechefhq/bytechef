/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalWorkflowService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalWorkflowResolverTest {

    private final AiAgentEvalRunService aiAgentEvalRunService = mock(AiAgentEvalRunService.class);
    private final AiAgentEvalWorkflowService aiAgentEvalWorkflowService = mock(AiAgentEvalWorkflowService.class);

    private final AiAgentEvalWorkflowResolver aiAgentEvalWorkflowResolver = new AiAgentEvalWorkflowResolver(
        aiAgentEvalRunService, aiAgentEvalWorkflowService);

    @Test
    void testGetWorkflowIdAsksForTheWorkflowOfEachResourceType() {
        when(aiAgentEvalWorkflowService.fetchEvalResultWorkflowId(1L)).thenReturn(Optional.of("result-workflow"));
        when(aiAgentEvalWorkflowService.fetchEvalRunWorkflowId(1L)).thenReturn(Optional.of("run-workflow"));
        when(aiAgentEvalWorkflowService.fetchEvalScenarioWorkflowId(1L)).thenReturn(Optional.of("scenario-workflow"));
        when(aiAgentEvalWorkflowService.fetchEvalTestWorkflowId(1L)).thenReturn(Optional.of("test-workflow"));
        when(aiAgentEvalWorkflowService.fetchJudgeWorkflowId(1L)).thenReturn(Optional.of("judge-workflow"));
        when(aiAgentEvalWorkflowService.fetchScenarioJudgeWorkflowId(1L))
            .thenReturn(Optional.of("scenario-judge-workflow"));
        when(aiAgentEvalWorkflowService.fetchScenarioToolSimulationWorkflowId(1L))
            .thenReturn(Optional.of("tool-simulation-workflow"));

        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalResult", 1L)).isEqualTo("result-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalRun", 1L)).isEqualTo("run-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalScenario", 1L))
            .isEqualTo("scenario-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalTest", 1L)).isEqualTo("test-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentJudge", 1L)).isEqualTo("judge-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentScenarioJudge", 1L))
            .isEqualTo("scenario-judge-workflow");
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentScenarioToolSimulation", 1L))
            .isEqualTo("tool-simulation-workflow");
    }

    @Test
    void testAMissingEntityResolvesToNoRealWorkflow() {
        when(aiAgentEvalWorkflowService.fetchEvalTestWorkflowId(7L)).thenReturn(Optional.empty());
        when(aiAgentEvalRunService.fetchAgentEvalRun(7L)).thenReturn(Optional.empty());

        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalTest", 7L)).isEmpty();
        assertThat(aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalRun", 7L)).isNull();
    }

    @Test
    void testGetEnvironmentIdOfARun() {
        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setEnvironmentId(2L);

        when(aiAgentEvalRunService.fetchAgentEvalRun(6L)).thenReturn(Optional.of(aiAgentEvalRun));

        assertThat(aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalRun", 6L)).isEqualTo(2L);
    }

    @Test
    void testAnUnknownResourceTypeIsRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> aiAgentEvalWorkflowResolver.getWorkflowId("Workflow", 1L));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalTest", 1L));
    }
}
