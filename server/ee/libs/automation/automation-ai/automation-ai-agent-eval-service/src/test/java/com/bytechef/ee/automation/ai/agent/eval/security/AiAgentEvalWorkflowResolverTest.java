/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.agent.eval.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalWorkflowService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalWorkflowResolverTest {

    private static final long PRODUCTION_ENVIRONMENT_ID = 2;
    private static final long RESULT_ID = 7;
    private static final long RUN_ID = 6;
    private static final String WORKFLOW_ID = "workflow-1";

    private final AiAgentEvalResultService aiAgentEvalResultService = mock(AiAgentEvalResultService.class);
    private final AiAgentEvalRunService aiAgentEvalRunService = mock(AiAgentEvalRunService.class);
    private final AiAgentEvalWorkflowService aiAgentEvalWorkflowService = mock(AiAgentEvalWorkflowService.class);

    private final AiAgentEvalWorkflowResolver aiAgentEvalWorkflowResolver = new AiAgentEvalWorkflowResolver(
        aiAgentEvalResultService, aiAgentEvalRunService, aiAgentEvalWorkflowService);

    @BeforeEach
    void beforeEach() {
        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setEnvironmentId(PRODUCTION_ENVIRONMENT_ID);

        when(aiAgentEvalRunService.fetchAgentEvalRun(RUN_ID)).thenReturn(Optional.of(aiAgentEvalRun));
        when(aiAgentEvalWorkflowService.fetchEvalRunWorkflowId(RUN_ID)).thenReturn(Optional.of(WORKFLOW_ID));

        AiAgentEvalResult aiAgentEvalResult = new AiAgentEvalResult();

        aiAgentEvalResult.setAgentEvalRunId(RUN_ID);

        when(aiAgentEvalResultService.fetchAgentEvalResult(RESULT_ID)).thenReturn(Optional.of(aiAgentEvalResult));
        when(aiAgentEvalWorkflowService.fetchEvalResultWorkflowId(RESULT_ID)).thenReturn(Optional.of(WORKFLOW_ID));
    }

    @Test
    void testARunResolvesToItsWorkflowAndEnvironment() {
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalRun", RUN_ID)).isEqualTo(WORKFLOW_ID);
        assertThat(aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalRun", RUN_ID))
            .isEqualTo(PRODUCTION_ENVIRONMENT_ID);
    }

    @Test
    void testAResultResolvesThroughItsRun() {
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalResult", RESULT_ID)).isEqualTo(WORKFLOW_ID);
        assertThat(aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalResult", RESULT_ID))
            .isEqualTo(PRODUCTION_ENVIRONMENT_ID);
    }

    @Test
    void testAnUnknownIdResolvesToNoWorkflow() {
        assertThat(aiAgentEvalWorkflowResolver.getWorkflowId("AiAgentEvalRun", 99)).isEmpty();
        assertThat(aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalRun", 99)).isNull();
    }

    @Test
    void testAnUnknownResourceTypeIsRejected() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> aiAgentEvalWorkflowResolver.getWorkflowId("Workflow", 1));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> aiAgentEvalWorkflowResolver.getEnvironmentId("AiAgentEvalTest", 1));
    }
}
