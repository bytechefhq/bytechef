/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalOwnershipService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalGraphQlControllerIntTest {

    private static final String WORKFLOW_ID = "workflow1";

    private final AiAgentEvalFacade aiAgentEvalFacade = mock(AiAgentEvalFacade.class);
    private final AiAgentEvalOwnershipService aiAgentEvalOwnershipService = mock(AiAgentEvalOwnershipService.class);

    private AiAgentEvalGraphQlController aiAgentEvalGraphQlController;

    @BeforeEach
    void setUp() {
        aiAgentEvalGraphQlController = new AiAgentEvalGraphQlController(
            aiAgentEvalFacade, aiAgentEvalOwnershipService, mock(AiAgentEvalResultService.class),
            mock(AiAgentEvalScenarioService.class), mock(AiAgentJudgeVerdictService.class),
            mock(AiAgentScenarioJudgeService.class), mock(AiAgentScenarioToolSimulationService.class));
    }

    @Test
    void testAnIdOnlyMutationIsAuthorizedAgainstTheOwningWorkflow() {
        when(aiAgentEvalOwnershipService.getTestWorkflowId(5L)).thenReturn(WORKFLOW_ID);

        aiAgentEvalGraphQlController.deleteAiAgentEvalTest(5L);

        verify(aiAgentEvalFacade).deleteTest(WORKFLOW_ID, 5L);
    }

    @Test
    void testADeniedFacadeCallIsNotSwallowed() {
        when(aiAgentEvalOwnershipService.getRunWorkflowId(9L)).thenReturn(WORKFLOW_ID);
        doThrow(new AccessDeniedException("Access Denied")).when(aiAgentEvalFacade)
            .cancelRun(WORKFLOW_ID, 9L);

        assertThatThrownBy(() -> aiAgentEvalGraphQlController.cancelAiAgentEvalRun(9L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAMissingTestReadsAsNullWithoutReachingTheFacade() {
        when(aiAgentEvalOwnershipService.fetchTestWorkflowId(5L)).thenReturn(Optional.empty());

        assertThat(aiAgentEvalGraphQlController.aiAgentEvalTest(5L)).isNull();

        verifyNoInteractions(aiAgentEvalFacade);
    }

    @Test
    void testATestIsReadThroughTheFacade() {
        AiAgentEvalTest aiAgentEvalTest = new AiAgentEvalTest();

        when(aiAgentEvalOwnershipService.fetchTestWorkflowId(5L)).thenReturn(Optional.of(WORKFLOW_ID));
        when(aiAgentEvalFacade.getTest(WORKFLOW_ID, 5L)).thenReturn(aiAgentEvalTest);

        assertThat(aiAgentEvalGraphQlController.aiAgentEvalTest(5L)).isSameAs(aiAgentEvalTest);
    }

    @Test
    void testTheJudgeDialogMayPickTheJudgeModel() {
        Map<String, Object> configuration = Map.of("rule", "Is polite", "model", "gpt");

        aiAgentEvalGraphQlController.createAiAgentJudge(
            WORKFLOW_ID, "aiAgent_1", "Polite", AiAgentJudgeType.LLM_RULE, configuration);

        ArgumentCaptor<AiAgentJudgeInputDTO> judgeInputCaptor = ArgumentCaptor.forClass(AiAgentJudgeInputDTO.class);

        verify(aiAgentEvalFacade).createAgentJudge(eq(WORKFLOW_ID), eq("aiAgent_1"), judgeInputCaptor.capture(),
            eq(true));

        AiAgentJudgeInputDTO judgeInput = judgeInputCaptor.getValue();

        assertThat(judgeInput.configuration()).isEqualTo(configuration);
    }

    @Test
    void testStartingARunWithoutAFilterRunsEverything() {
        when(aiAgentEvalOwnershipService.getTestWorkflowId(1L)).thenReturn(WORKFLOW_ID);

        aiAgentEvalGraphQlController.startAiAgentEvalRun(1L, "Run", 2L, null, null);

        verify(aiAgentEvalFacade).startRun(WORKFLOW_ID, 1L, "Run", 2L, List.of(), List.of());
    }

    @Test
    void testAnUnknownIdStopsBeforeTheFacade() {
        when(aiAgentEvalOwnershipService.getScenarioWorkflowId(5L)).thenThrow(
            new IllegalArgumentException("AiAgentEvalScenario not found with id: 5"));

        assertThatThrownBy(() -> aiAgentEvalGraphQlController.deleteAiAgentEvalScenario(5L))
            .isInstanceOf(IllegalArgumentException.class);

        verify(aiAgentEvalFacade, never()).deleteScenario(anyString(), anyLong());
        verify(aiAgentEvalFacade, never()).updateScenario(anyString(), anyLong(), any());
    }
}
