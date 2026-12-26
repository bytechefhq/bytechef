/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.agent.eval.security;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Resolves the workflow and the environment an eval entity belongs to for the {@code @PreAuthorize} expressions of the
 * eval facade. An id that does not exist resolves to a workflow id no workflow has, so the permission check denies it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("aiAgentEvalWorkflowResolver")
public class AiAgentEvalWorkflowResolver {

    private static final String UNKNOWN_WORKFLOW_ID = "";

    private final AiAgentEvalResultService aiAgentEvalResultService;
    private final AiAgentEvalRunService aiAgentEvalRunService;
    private final AiAgentEvalWorkflowService aiAgentEvalWorkflowService;

    @SuppressFBWarnings("EI")
    AiAgentEvalWorkflowResolver(
        AiAgentEvalResultService aiAgentEvalResultService, AiAgentEvalRunService aiAgentEvalRunService,
        AiAgentEvalWorkflowService aiAgentEvalWorkflowService) {

        this.aiAgentEvalResultService = aiAgentEvalResultService;
        this.aiAgentEvalRunService = aiAgentEvalRunService;
        this.aiAgentEvalWorkflowService = aiAgentEvalWorkflowService;
    }

    public String getWorkflowId(String resourceType, long id) {
        Optional<String> workflowId = switch (resourceType) {
            case "AiAgentEvalResult" -> aiAgentEvalWorkflowService.fetchEvalResultWorkflowId(id);
            case "AiAgentEvalRun" -> aiAgentEvalWorkflowService.fetchEvalRunWorkflowId(id);
            case "AiAgentEvalScenario" -> aiAgentEvalWorkflowService.fetchEvalScenarioWorkflowId(id);
            case "AiAgentEvalTest" -> aiAgentEvalWorkflowService.fetchEvalTestWorkflowId(id);
            case "AiAgentJudge" -> aiAgentEvalWorkflowService.fetchJudgeWorkflowId(id);
            case "AiAgentScenarioJudge" -> aiAgentEvalWorkflowService.fetchScenarioJudgeWorkflowId(id);
            case "AiAgentScenarioToolSimulation" ->
                aiAgentEvalWorkflowService.fetchScenarioToolSimulationWorkflowId(id);
            default -> throw new IllegalArgumentException("Unsupported resource type: " + resourceType);
        };

        return workflowId.orElse(UNKNOWN_WORKFLOW_ID);
    }

    public @Nullable Long getEnvironmentId(String resourceType, long id) {
        Optional<AiAgentEvalRun> aiAgentEvalRun = switch (resourceType) {
            case "AiAgentEvalResult" -> {
                Optional<AiAgentEvalResult> aiAgentEvalResult = aiAgentEvalResultService.fetchAgentEvalResult(id);

                yield aiAgentEvalResult.flatMap(
                    result -> aiAgentEvalRunService.fetchAgentEvalRun(result.getAgentEvalRunId()));
            }
            case "AiAgentEvalRun" -> aiAgentEvalRunService.fetchAgentEvalRun(id);
            default -> throw new IllegalArgumentException("Unsupported resource type: " + resourceType);
        };

        return aiAgentEvalRun.map(AiAgentEvalRun::getEnvironmentId)
            .orElse(null);
    }
}
