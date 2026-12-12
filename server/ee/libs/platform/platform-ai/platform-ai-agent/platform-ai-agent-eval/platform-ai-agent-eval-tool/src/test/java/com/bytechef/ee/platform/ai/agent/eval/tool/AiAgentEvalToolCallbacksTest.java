/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultConclusion;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalResultDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalRunDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTranscriptDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentEvalToolCallbacksTest {

    private final AiAgentEvalFacade aiAgentEvalFacade = mock(AiAgentEvalFacade.class);

    @Test
    void testEveryToolHasAValidObjectSchema() {
        AiAgentEvalToolCallbacksFactory aiAgentEvalToolCallbacksFactory = new AiAgentEvalToolCallbacksFactory(
            aiAgentEvalFacade);

        List<String> names = new ArrayList<>();

        for (ToolCallback toolCallback : aiAgentEvalToolCallbacksFactory.writeToolCallbacks()) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            Map<String, ?> schema = JsonUtils.readMap(toolDefinition.inputSchema());

            assertThat(schema.get("type")).as(toolDefinition.name())
                .isEqualTo("object");
            assertThat(((Map<?, ?>) schema.get("properties")).keySet()
                .containsAll((List<?>) schema.get("required"))).as(toolDefinition.name())
                    .isTrue();

            names.add(toolDefinition.name());
        }

        assertThat(names).hasSize(14)
            .doesNotHaveDuplicates();
        assertThat(aiAgentEvalToolCallbacksFactory.readToolCallbacks()).hasSize(5);
    }

    @Test
    void testCreateScenariosPassesNestedJudges() {
        when(aiAgentEvalFacade.createScenarios(anyLong(), any())).thenReturn(List.of());

        CreateAiAgentEvalScenariosToolCallback toolCallback = new CreateAiAgentEvalScenariosToolCallback(
            aiAgentEvalFacade);

        String result = toolCallback.call("""
            {
                "testId": 1,
                "scenarios": [{
                    "name": "Refund", "type": "SINGLE_TURN", "userMessage": "I want a refund",
                    "judges": [{"name": "Polite", "type": "LLM_RULE", "configuration": {"rule": "Is polite"}}]
                }]
            }
            """);

        assertThat(result).isEqualTo("[]");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AiAgentEvalScenarioInputDTO>> argumentCaptor = ArgumentCaptor.forClass(List.class);

        verify(aiAgentEvalFacade).createScenarios(eq(1L), argumentCaptor.capture());

        List<AiAgentEvalScenarioInputDTO> scenarioInputs = argumentCaptor.getValue();

        AiAgentEvalScenarioInputDTO scenarioInput = scenarioInputs.getFirst();

        assertThat(scenarioInput.type()).isEqualTo(AiAgentScenarioType.SINGLE_TURN);
        assertThat(scenarioInput.judges()).containsExactly(
            new AiAgentJudgeInputDTO("Polite", AiAgentJudgeType.LLM_RULE, Map.of("rule", "Is polite")));
    }

    @Test
    void testCreateJudgeChoosesTheScopeFromTheTarget() {
        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setName("Polite");
        aiAgentJudge.setType(AiAgentJudgeType.LLM_RULE);
        aiAgentJudge.setConfiguration(Map.of("rule", "Is polite"));

        when(aiAgentEvalFacade.createAgentJudge(eq("workflow1"), eq("aiAgent_1"), any(), eq(false)))
            .thenReturn(aiAgentJudge);

        CreateAiAgentEvalJudgeToolCallback toolCallback = new CreateAiAgentEvalJudgeToolCallback(aiAgentEvalFacade);

        assertThat(toolCallback.call("""
            {
                "workflowId": "workflow1", "workflowNodeName": "aiAgent_1", "name": "Polite", "type": "LLM_RULE",
                "configuration": {"rule": "Is polite"}
            }
            """)).contains("\"scope\":\"AGENT\"");

        assertThat(toolCallback.call("""
            {
                "workflowNodeName": "aiAgent_1", "scenarioId": 5, "name": "Polite",
                "type": "LLM_RULE", "configuration": {"rule": "Is polite"}
            }
            """)).contains("not both");
    }

    @Test
    void testMissingAndMalformedInputIsReported() {
        ListAiAgentEvalRunsToolCallback toolCallback = new ListAiAgentEvalRunsToolCallback(aiAgentEvalFacade);

        assertThat(toolCallback.call("{}")).contains("testId is required");
        assertThat(toolCallback.call("{\"testId\": \"x\"}")).contains("error");

        verifyNoInteractions(aiAgentEvalFacade);
    }

    @Test
    void testAccessDeniedIsReported() {
        when(aiAgentEvalFacade.getRuns(1L)).thenThrow(new AccessDeniedException("Denied"));

        ListAiAgentEvalRunsToolCallback toolCallback = new ListAiAgentEvalRunsToolCallback(aiAgentEvalFacade);

        assertThat(toolCallback.call("{\"testId\": 1}"))
            .contains("Access denied: the current user cannot view");
    }

    @Test
    void testStartRunUsesTheEnvironmentOfTheChat() {
        AiAgentEvalRun aiAgentEvalRun = run(1L);

        when(aiAgentEvalFacade.startRun(anyLong(), anyString(), anyLong(), any(), any()))
            .thenReturn(aiAgentEvalRun);

        StartAiAgentEvalRunToolCallback toolCallback = new StartAiAgentEvalRunToolCallback(aiAgentEvalFacade);

        toolCallback.call(
            "{\"testId\": 1, \"name\": \"Run\", \"environment\": \"STAGING\"}",
            new ToolContext(Map.of()));

        verify(aiAgentEvalFacade).startRun(1L, "Run", 1L, List.of(), List.of());
    }

    @Test
    void testCompareRunsFindsRegressions() {
        AiAgentEvalRunDTO baseRun = new AiAgentEvalRunDTO(
            run(1L),
            List.of(
                result(10L, AiAgentEvalResultConclusion.PASS), result(11L, AiAgentEvalResultConclusion.FAIL),
                result(12L, AiAgentEvalResultConclusion.INCONCLUSIVE)));
        AiAgentEvalRunDTO candidateRun = new AiAgentEvalRunDTO(
            run(1L),
            List.of(
                result(10L, AiAgentEvalResultConclusion.PASS), result(10L, AiAgentEvalResultConclusion.FAIL),
                result(11L, AiAgentEvalResultConclusion.PASS), result(12L, AiAgentEvalResultConclusion.PASS),
                result(13L, AiAgentEvalResultConclusion.PASS)));

        when(aiAgentEvalFacade.getRun(1L)).thenReturn(baseRun);
        when(aiAgentEvalFacade.getRun(2L)).thenReturn(candidateRun);

        CompareAiAgentEvalRunsToolCallback toolCallback = new CompareAiAgentEvalRunsToolCallback(aiAgentEvalFacade);

        Map<String, ?> output = JsonUtils.readMap(
            toolCallback.call("{\"baseRunId\": 1, \"candidateRunId\": 2}"));

        assertThat((List<?>) output.get("scenarios"))
            .extracting(scenario -> ((Map<?, ?>) scenario).get("change"))
            .isEqualTo(List.of("REGRESSED", "IMPROVED", "NOT_COMPARABLE", "ONLY_IN_CANDIDATE"));
    }

    @Test
    void testCompareRunsCountsFailedAttemptsAsNotPassed() {
        List<AiAgentEvalResultDTO> baseResults = new ArrayList<>();
        List<AiAgentEvalResultDTO> candidateResults = new ArrayList<>();

        candidateResults.add(result(10L, AiAgentEvalResultConclusion.PASS));

        for (int i = 0; i < 10; i++) {
            baseResults.add(result(10L, AiAgentEvalResultConclusion.PASS));
        }

        for (int i = 0; i < 9; i++) {
            candidateResults.add(failedResult(10L));
        }

        AiAgentEvalRunDTO baseRun = new AiAgentEvalRunDTO(run(1L), baseResults);
        AiAgentEvalRunDTO candidateRun = new AiAgentEvalRunDTO(run(1L), candidateResults);

        when(aiAgentEvalFacade.getRun(1L)).thenReturn(baseRun);
        when(aiAgentEvalFacade.getRun(2L)).thenReturn(candidateRun);

        CompareAiAgentEvalRunsToolCallback toolCallback = new CompareAiAgentEvalRunsToolCallback(aiAgentEvalFacade);

        Map<String, ?> output = JsonUtils.readMap(
            toolCallback.call("{\"baseRunId\": 1, \"candidateRunId\": 2}"));

        List<?> scenarios = (List<?>) output.get("scenarios");

        Map<?, ?> scenario = (Map<?, ?>) scenarios.getFirst();

        assertThat(scenario.get("change")).isEqualTo("REGRESSED");

        Map<?, ?> candidate = (Map<?, ?>) scenario.get("candidate");

        assertThat(candidate.get("erroredRuns")).isEqualTo(9);
        assertThat(candidate.get("passRate")).isEqualTo(0.1);

        Map<?, ?> base = (Map<?, ?>) scenario.get("base");

        assertThat(base.get("erroredRuns")).isEqualTo(0);
        assertThat(base.get("passRate")).isEqualTo(1.0);
    }

    @Test
    void testCompareRunsRejectsDifferentTests() {
        AiAgentEvalRunDTO baseRun = new AiAgentEvalRunDTO(run(1L), List.of());
        AiAgentEvalRunDTO candidateRun = new AiAgentEvalRunDTO(run(2L), List.of());

        when(aiAgentEvalFacade.getRun(1L)).thenReturn(baseRun);
        when(aiAgentEvalFacade.getRun(2L)).thenReturn(candidateRun);

        CompareAiAgentEvalRunsToolCallback toolCallback = new CompareAiAgentEvalRunsToolCallback(aiAgentEvalFacade);

        assertThat(
            toolCallback.call("{\"baseRunId\": 1, \"candidateRunId\": 2}"))
                .contains("same evaluation test");
    }

    @Test
    void testLongTranscriptsAreCut() {
        AiAgentEvalResultDTO resultDTO = result(10L, AiAgentEvalResultConclusion.FAIL);

        when(aiAgentEvalFacade.getTranscript(4L)).thenReturn(
            new AiAgentEvalTranscriptDTO(resultDTO.result(), null, List.of(), "a".repeat(20001)));

        GetAiAgentEvalTranscriptToolCallback toolCallback = new GetAiAgentEvalTranscriptToolCallback(
            aiAgentEvalFacade);

        Map<String, ?> output = JsonUtils.readMap(
            toolCallback.call("{\"resultId\": 4}"));

        assertThat((String) output.get("transcript")).hasSize(20000);
        assertThat(output.get("truncated")).isEqualTo(true);
    }

    private static AiAgentEvalResultDTO result(long scenarioId, AiAgentEvalResultConclusion conclusion) {
        AiAgentEvalResult aiAgentEvalResult = mock(AiAgentEvalResult.class);

        when(aiAgentEvalResult.getAgentEvalScenarioId()).thenReturn(scenarioId);
        when(aiAgentEvalResult.getConclusion()).thenReturn(conclusion);
        when(aiAgentEvalResult.getStatus()).thenReturn(AiAgentEvalResultStatus.COMPLETED);

        return new AiAgentEvalResultDTO(aiAgentEvalResult, "Scenario " + scenarioId, List.of());
    }

    private static AiAgentEvalResultDTO failedResult(long scenarioId) {
        AiAgentEvalResult aiAgentEvalResult = mock(AiAgentEvalResult.class);

        when(aiAgentEvalResult.getAgentEvalScenarioId()).thenReturn(scenarioId);
        when(aiAgentEvalResult.getStatus()).thenReturn(AiAgentEvalResultStatus.FAILED);

        return new AiAgentEvalResultDTO(aiAgentEvalResult, "Scenario " + scenarioId, List.of());
    }

    private static AiAgentEvalRun run(long testId) {
        AiAgentEvalRun aiAgentEvalRun = mock(AiAgentEvalRun.class);

        when(aiAgentEvalRun.getAgentEvalTestId()).thenReturn(testId);
        when(aiAgentEvalRun.getStatus()).thenReturn(AiAgentEvalRunStatus.COMPLETED);

        return aiAgentEvalRun;
    }
}
