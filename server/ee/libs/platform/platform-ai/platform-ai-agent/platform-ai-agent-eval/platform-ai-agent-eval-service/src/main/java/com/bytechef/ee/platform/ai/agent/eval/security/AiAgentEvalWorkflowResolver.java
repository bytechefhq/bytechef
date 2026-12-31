/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.security;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component("aiAgentEvalWorkflowResolver")
public class AiAgentEvalWorkflowResolver {

    static final String UNKNOWN_WORKFLOW_ID = "";

    private final AiAgentEvalRunService aiAgentEvalRunService;
    private final AiAgentEvalWorkflowService aiAgentEvalWorkflowService;

    @SuppressFBWarnings("EI")
    public AiAgentEvalWorkflowResolver(
        AiAgentEvalRunService aiAgentEvalRunService, AiAgentEvalWorkflowService aiAgentEvalWorkflowService) {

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
        if (!"AiAgentEvalRun".equals(resourceType)) {
            throw new IllegalArgumentException("Unsupported resource type: " + resourceType);
        }

        return aiAgentEvalRunService.fetchAgentEvalRun(id)
            .map(AiAgentEvalRun::getEnvironmentId)
            .orElse(null);
    }
}
