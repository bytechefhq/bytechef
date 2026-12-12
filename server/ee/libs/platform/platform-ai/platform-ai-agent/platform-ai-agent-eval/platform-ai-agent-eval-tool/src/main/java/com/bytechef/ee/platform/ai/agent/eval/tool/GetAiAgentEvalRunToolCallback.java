/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GetAiAgentEvalRunToolCallback
    extends AbstractAiAgentEvalToolCallback<GetAiAgentEvalRunToolCallback.Input> {

    static final String TOOL_NAME = "getAiAgentEvalRun";

    private static final String DESCRIPTION = """
        Read one evaluation run in full: its summary and, for every scenario run, the status, conclusion (PASS, FAIL,
        INCONCLUSIVE or NOT_APPLICABLE), score, error message and each judge's verdict with its explanation. Use it to
        explain why scenarios failed. Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                "runId": {"type": "integer", "description": "The evaluation run id"}
            },
            "required": ["workflowId", "runId"]
        }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetAiAgentEvalRunToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        return AiAgentEvalToolOutputs.toRunDetailOutput(
            aiAgentEvalFacade.getRun(requireText(input.workflowId(), "workflowId"), requireId(input.runId(), "runId")));
    }

    @Override
    protected boolean isWrite() {
        return false;
    }

    public record Input(@Nullable String workflowId, @Nullable Long runId) {
    }
}
