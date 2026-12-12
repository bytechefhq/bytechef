/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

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
public class ListAiAgentEvalRunsToolCallback
    extends AbstractAiAgentEvalToolCallback<ListAiAgentEvalRunsToolCallback.Input> {

    static final String TOOL_NAME = "listAiAgentEvalRuns";

    private static final String DESCRIPTION = """
        List the runs of one evaluation test, newest first, with each run's status, average score (0 to 1), progress,
        agent version and environment. Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "testId": {"type": "integer", "description": "The evaluation test id"}
            },
            "required": ["testId"]
        }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListAiAgentEvalRunsToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        List<AiAgentEvalRun> runs = aiAgentEvalFacade.getRuns(requireId(input.testId(), "testId"));

        return runs.stream()
            .map(AiAgentEvalToolOutputs::toRunOutput)
            .toList();
    }

    @Override
    protected boolean isWrite() {
        return false;
    }

    public record Input(@Nullable Long testId) {
    }
}
