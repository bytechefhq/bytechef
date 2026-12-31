/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.facade;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Evals belong to an AI agent node of a workflow, and a run executes the agent's model with the workflow's test
 * connections, so every change needs {@code WORKFLOW_EDIT} on the workflow the eval belongs to, and every read
 * {@code WORKFLOW_VIEW}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiAgentEvalFacadeAuthorizationTest {

    private static final String IN_DEVELOPMENT = "'WORKFLOW_EDIT', "
        + "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)";

    @Test
    void testEveryEvalOperationNeedsAScopeOfTheEvalsWorkflow() {
        assertThat(getGates(AiAgentEvalFacadeImpl.class)).isEqualTo(Map.ofEntries(
            Map.entry(
                "cancelRun",
                "hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
                    + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalRun', #runId), 'WORKFLOW_EDIT', "
                    + "@aiAgentEvalWorkflowResolver.getEnvironmentId('AiAgentEvalRun', #runId))"),
            Map.entry(
                "createAgentJudge",
                "hasWorkflowScopeIfProjectWorkflowInEnvironment(#workflowId, " + IN_DEVELOPMENT),
            Map.entry("createScenarioJudge", resolved("AiAgentEvalScenario", "#scenarioId")),
            Map.entry("createScenarios", resolved("AiAgentEvalTest", "#testId")),
            Map.entry(
                "createTest",
                "hasWorkflowScopeIfProjectWorkflowInEnvironment(#workflowId, " + IN_DEVELOPMENT),
            Map.entry("deleteAgentJudge", resolved("AiAgentJudge", "#judgeId")),
            Map.entry("deleteScenario", resolved("AiAgentEvalScenario", "#scenarioId")),
            Map.entry("deleteScenarioJudge", resolved("AiAgentScenarioJudge", "#judgeId")),
            Map.entry("deleteTest", resolved("AiAgentEvalTest", "#testId")),
            Map.entry("deleteToolSimulation", resolved("AiAgentScenarioToolSimulation", "#toolSimulationId")),
            Map.entry("fetchEvalRun", viewed("AiAgentEvalRun", "#runId")),
            Map.entry("fetchResult", viewed("AiAgentEvalResult", "#resultId")),
            Map.entry("fetchTest", viewed("AiAgentEvalTest", "#testId")),
            Map.entry("getAgentJudges", "hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')"),
            Map.entry("getConfiguration", "hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')"),
            Map.entry("getRun", viewed("AiAgentEvalRun", "#runId")),
            Map.entry("getRuns", viewed("AiAgentEvalTest", "#testId")),
            Map.entry("getTests", "hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')"),
            Map.entry("getTranscript", viewed("AiAgentEvalResult", "#resultId")),
            Map.entry("saveToolSimulation", resolved("AiAgentEvalScenario", "#scenarioId")),
            Map.entry(
                "startRun",
                "hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
                    + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #testId), 'WORKFLOW_EDIT', "
                    + "#environmentId)"),
            Map.entry("updateAgentJudge", resolved("AiAgentJudge", "#judgeId")),
            Map.entry("updateScenario", resolved("AiAgentEvalScenario", "#scenarioId")),
            Map.entry("updateScenarioJudge", resolved("AiAgentScenarioJudge", "#judgeId")),
            Map.entry("updateTest", resolved("AiAgentEvalTest", "#testId")),
            Map.entry("updateToolSimulation", resolved("AiAgentScenarioToolSimulation", "#toolSimulationId"))));
    }

    @Test
    void testARunNeedsTheWorkflowEditScopeInTheEnvironmentItRunsIn() {
        // Recovering orphaned runs happens at startup, with no user to check.
        assertThat(getGates(AiAgentEvalRunFacadeImpl.class)).isEqualTo(Map.of(
            "cancelEvalRun",
            "hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
                + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalRun', #id), 'WORKFLOW_EDIT', "
                + "@aiAgentEvalWorkflowResolver.getEnvironmentId('AiAgentEvalRun', #id))",
            "startEvalRun",
            "hasWorkflowScopeIfProjectWorkflowInEnvironmentId("
                + "@aiAgentEvalWorkflowResolver.getWorkflowId('AiAgentEvalTest', #agentEvalTestId), "
                + "'WORKFLOW_EDIT', #environmentId)"));
    }

    private static Map<String, String> getGates(Class<?> facadeClass) {
        return Arrays.stream(facadeClass.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()) && !method.isSynthetic())
            .filter(method -> method.isAnnotationPresent(PreAuthorize.class))
            .collect(Collectors.toMap(
                Method::getName, method -> method.getAnnotation(PreAuthorize.class)
                    .value()));
    }

    private static String resolved(String resourceType, String idExpression) {
        return "hasWorkflowScopeIfProjectWorkflowInEnvironment(@aiAgentEvalWorkflowResolver.getWorkflowId('"
            + resourceType + "', " + idExpression + "), " + IN_DEVELOPMENT;
    }

    private static String viewed(String resourceType, String idExpression) {
        return "hasWorkflowScope(@aiAgentEvalWorkflowResolver.getWorkflowId('" + resourceType + "', " + idExpression
            + "), 'WORKFLOW_VIEW')";
    }
}
