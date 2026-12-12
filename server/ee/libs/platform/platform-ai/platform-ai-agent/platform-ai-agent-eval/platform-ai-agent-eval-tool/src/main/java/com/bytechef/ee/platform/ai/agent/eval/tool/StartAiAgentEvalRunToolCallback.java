/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class StartAiAgentEvalRunToolCallback
    extends AbstractAiAgentEvalToolCallback<StartAiAgentEvalRunToolCallback.Input> {

    static final String TOOL_NAME = "startAiAgentEvalRun";

    private static final String DESCRIPTION = """
        Start a run of an evaluation test. It runs the real agent, with its real tools except the simulated ones, once
        per scenario run, and uses model tokens, so confirm with the user first. Optionally limit it to some scenarios
        and some agent-level judges; by default all of them take part. The run continues in the background: check it
        with listAiAgentEvalRuns and getAiAgentEvalRun.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                    "testId": {"type": "integer"},
                    "name": {"type": "string", "description": "A short name for the run, for example 'After prompt change'"},
                    "environment": {"type": "string", "description": "DEVELOPMENT, STAGING or PRODUCTION: whose test connections the run uses. Defaults to the current environment."},
                    "scenarioIds": {"type": "array", "items": {"type": "integer"}},
                    "agentJudgeIds": {"type": "array", "items": {"type": "integer"}}
                },
                "required": ["workflowId", "testId", "name"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public StartAiAgentEvalRunToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        long environmentId = ToolEnvironmentContext.resolveEnvironmentId(input.environment(), toolContext);

        AiAgentEvalRun aiAgentEvalRun = aiAgentEvalFacade.startRun(
            requireText(input.workflowId(), "workflowId"), requireId(input.testId(), "testId"),
            requireText(input.name(), "name"), environmentId,
            input.scenarioIds() == null ? List.of() : input.scenarioIds(),
            input.agentJudgeIds() == null ? List.of() : input.agentJudgeIds());

        return AiAgentEvalToolOutputs.toRunOutput(aiAgentEvalRun);
    }

    @SuppressFBWarnings("EI")
    public record Input(@Nullable String workflowId, @Nullable Long testId, @Nullable String name,
        @Nullable String environment,
        @Nullable List<Long> scenarioIds, @Nullable List<Long> agentJudgeIds) {
    }
}
