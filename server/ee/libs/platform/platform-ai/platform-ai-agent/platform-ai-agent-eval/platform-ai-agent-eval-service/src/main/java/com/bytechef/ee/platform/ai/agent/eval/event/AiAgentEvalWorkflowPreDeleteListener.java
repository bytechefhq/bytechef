/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.event;

import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalTestService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Cleans up all agent eval data (tests, judges, runs, results, transcript files) when a workflow is deleted. Tests
 * cascade to scenarios, runs, results, and verdicts via database foreign keys. Transcript files are cleaned up by
 * {@link AiAgentEvalResultBeforeDeleteEventListener}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class AiAgentEvalWorkflowPreDeleteListener implements WorkflowPreDeleteListener {

    private static final Logger log = LoggerFactory.getLogger(AiAgentEvalWorkflowPreDeleteListener.class);

    private final AiAgentEvalTestService agentEvalTestService;
    private final AiAgentJudgeService agentJudgeService;

    AiAgentEvalWorkflowPreDeleteListener(
        AiAgentEvalTestService agentEvalTestService, AiAgentJudgeService agentJudgeService) {

        this.agentEvalTestService = agentEvalTestService;
        this.agentJudgeService = agentJudgeService;
    }

    @Override
    public void onWorkflowPreDelete(String workflowId) {
        log.debug("Cleaning up agent eval data for workflow {}", workflowId);

        agentEvalTestService.deleteAgentEvalTestsByWorkflowId(workflowId);
        agentJudgeService.deleteAgentJudgesByWorkflowId(workflowId);
    }
}
