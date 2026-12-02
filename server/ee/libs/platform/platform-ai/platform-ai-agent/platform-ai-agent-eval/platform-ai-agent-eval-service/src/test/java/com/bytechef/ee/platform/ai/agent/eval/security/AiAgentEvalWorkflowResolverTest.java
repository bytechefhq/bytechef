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

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalResultRepository;
import com.bytechef.ee.platform.ai.agent.eval.repository.AiAgentEvalRunRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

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

    private final AiAgentEvalResultRepository aiAgentEvalResultRepository = mock(AiAgentEvalResultRepository.class);
    private final AiAgentEvalRunRepository aiAgentEvalRunRepository = mock(AiAgentEvalRunRepository.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<PermissionService> permissionServiceProvider = mock(ObjectProvider.class);

    private final AiAgentEvalRunOwnershipResolver aiAgentEvalRunOwnershipResolver =
        new AiAgentEvalRunOwnershipResolver(aiAgentEvalRunRepository, permissionServiceProvider);

    private final AiAgentEvalWorkflowResolver aiAgentEvalWorkflowResolver = new AiAgentEvalWorkflowResolver(
        aiAgentEvalResultRepository, aiAgentEvalRunRepository,
        List.of(
            new AiAgentEvalResultOwnershipResolver(
                aiAgentEvalResultRepository, aiAgentEvalRunOwnershipResolver, permissionServiceProvider),
            aiAgentEvalRunOwnershipResolver));

    @BeforeEach
    void beforeEach() {
        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setEnvironmentId(PRODUCTION_ENVIRONMENT_ID);
        aiAgentEvalRun.setWorkflowId(WORKFLOW_ID);

        when(aiAgentEvalRunRepository.findById(RUN_ID)).thenReturn(Optional.of(aiAgentEvalRun));

        AiAgentEvalResult aiAgentEvalResult = new AiAgentEvalResult();

        aiAgentEvalResult.setAgentEvalRunId(RUN_ID);

        when(aiAgentEvalResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(aiAgentEvalResult));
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
