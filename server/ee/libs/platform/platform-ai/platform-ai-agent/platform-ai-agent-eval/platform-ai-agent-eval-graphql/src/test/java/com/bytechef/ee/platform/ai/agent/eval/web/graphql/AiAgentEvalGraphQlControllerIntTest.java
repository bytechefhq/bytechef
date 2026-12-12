/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.ee.platform.ai.agent.eval.web.graphql.config.AiAgentEvalGraphQlTestConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AiAgentEvalGraphQlTestConfiguration.class, AiAgentEvalGraphQlController.class
})
@GraphQlTest(
    controllers = AiAgentEvalGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiAgentEvalGraphQlControllerIntTest {

    @MockitoBean
    private AiAgentEvalFacade aiAgentEvalFacade;

    @MockitoBean
    private AiAgentEvalResultService aiAgentEvalResultService;

    @MockitoBean
    private AiAgentEvalScenarioService aiAgentEvalScenarioService;

    @MockitoBean
    private AiAgentJudgeVerdictService aiAgentJudgeVerdictService;

    @MockitoBean
    private AiAgentScenarioJudgeService aiAgentScenarioJudgeService;

    @MockitoBean
    private AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService;

    @Autowired
    private GraphQlTester graphQlTester;

    @Test
    void testAnIdOnlyMutationPassesTheIdToTheFacade() {
        graphQlTester
            .document("""
                mutation {
                    deleteAiAgentEvalTest(id: "5")
                }
                """)
            .execute()
            .path("deleteAiAgentEvalTest")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiAgentEvalFacade).deleteTest(5L);
    }

    @Test
    void testADeniedFacadeCallIsForbidden() {
        when(aiAgentEvalFacade.cancelRun(9L)).thenThrow(new AccessDeniedException("Access Denied"));

        graphQlTester
            .document("""
                mutation {
                    cancelAiAgentEvalRun(id: "9") {
                        id
                    }
                }
                """)
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(error -> assertThat(error.getErrorType()).isEqualTo(ErrorType.FORBIDDEN)));
    }

    @Test
    void testAMissingTestReadsAsNull() {
        when(aiAgentEvalFacade.fetchTest(5L)).thenReturn(Optional.empty());

        graphQlTester
            .document("""
                query {
                    aiAgentEvalTest(id: "5") {
                        name
                    }
                }
                """)
            .execute()
            .path("aiAgentEvalTest")
            .valueIsNull();
    }

    @Test
    void testATestIsReadThroughTheFacade() {
        AiAgentEvalTest aiAgentEvalTest = new AiAgentEvalTest();

        aiAgentEvalTest.setId(5L);
        aiAgentEvalTest.setName("Refunds");

        when(aiAgentEvalFacade.fetchTest(5L)).thenReturn(Optional.of(aiAgentEvalTest));
        when(aiAgentEvalScenarioService.getAgentEvalScenarios(5L)).thenReturn(List.of());

        graphQlTester
            .document("""
                query {
                    aiAgentEvalTest(id: "5") {
                        name
                        scenarios {
                            name
                        }
                    }
                }
                """)
            .execute()
            .path("aiAgentEvalTest.name")
            .entity(String.class)
            .isEqualTo("Refunds")
            .path("aiAgentEvalTest.scenarios")
            .entityList(Object.class)
            .hasSize(0);
    }

    @Test
    void testTheJudgeDialogMayPickTheJudgeModel() {
        Map<String, Object> configuration = Map.of("rule", "Is polite", "model", "gpt");

        AiAgentJudge aiAgentJudge = new AiAgentJudge();

        aiAgentJudge.setName("Polite");
        aiAgentJudge.setType(AiAgentJudgeType.LLM_RULE);
        aiAgentJudge.setConfiguration(configuration);

        when(
            aiAgentEvalFacade.createAgentJudge(
                "workflow1", "aiAgent_1", new AiAgentJudgeInputDTO("Polite", AiAgentJudgeType.LLM_RULE, configuration),
                true)).thenReturn(aiAgentJudge);

        graphQlTester
            .document("""
                mutation {
                    createAiAgentJudge(
                        workflowId: "workflow1", workflowNodeName: "aiAgent_1", name: "Polite", type: LLM_RULE,
                        configuration: {rule: "Is polite", model: "gpt"}
                    ) {
                        name
                        type
                    }
                }
                """)
            .execute()
            .path("createAiAgentJudge.name")
            .entity(String.class)
            .isEqualTo("Polite")
            .path("createAiAgentJudge.type")
            .entity(String.class)
            .isEqualTo("LLM_RULE");
    }

    @Test
    void testStartingARunWithoutAFilterRunsEverything() {
        AiAgentEvalRun aiAgentEvalRun = new AiAgentEvalRun();

        aiAgentEvalRun.setName("Run");

        when(aiAgentEvalFacade.startRun(1L, "Run", 2L, List.of(), List.of())).thenReturn(aiAgentEvalRun);

        graphQlTester
            .document("""
                mutation {
                    startAiAgentEvalRun(agentEvalTestId: "1", name: "Run", environmentId: "2") {
                        name
                    }
                }
                """)
            .execute()
            .path("startAiAgentEvalRun.name")
            .entity(String.class)
            .isEqualTo("Run");
    }
}
