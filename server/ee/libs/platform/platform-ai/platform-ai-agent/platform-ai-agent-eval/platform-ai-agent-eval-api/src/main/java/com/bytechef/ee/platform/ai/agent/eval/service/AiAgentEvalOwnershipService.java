/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.service;

import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiAgentEvalOwnershipService {

    Optional<String> fetchResultWorkflowId(long resultId);

    Optional<String> fetchRunWorkflowId(long runId);

    Optional<String> fetchTestWorkflowId(long testId);

    String getAgentJudgeWorkflowId(long judgeId);

    String getRunWorkflowId(long runId);

    String getScenarioJudgeWorkflowId(long judgeId);

    String getScenarioWorkflowId(long scenarioId);

    String getTestWorkflowId(long testId);

    String getToolSimulationWorkflowId(long toolSimulationId);
}
