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
public interface AiAgentEvalWorkflowService {

    Optional<String> fetchEvalResultWorkflowId(long id);

    Optional<String> fetchEvalRunWorkflowId(long id);

    Optional<String> fetchEvalScenarioWorkflowId(long id);

    Optional<String> fetchEvalTestWorkflowId(long id);

    Optional<String> fetchJudgeWorkflowId(long id);

    Optional<String> fetchScenarioJudgeWorkflowId(long id);

    Optional<String> fetchScenarioToolSimulationWorkflowId(long id);
}
