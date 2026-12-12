/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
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
public class UpdateAiAgentEvalTestToolCallback
    extends AbstractAiAgentEvalToolCallback<UpdateAiAgentEvalTestToolCallback.Input> {

    static final String TOOL_NAME = "updateAiAgentEvalTest";

    private static final String DESCRIPTION = """
        Rename an evaluation test or change its description. Omitted fields keep their value; an empty description
        clears it. Writes to the database.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                "testId": {"type": "integer"},
                "name": {"type": "string"},
                "description": {"type": "string"}
            },
            "required": ["workflowId", "testId"]
        }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAiAgentEvalTestToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.updateTest(
            requireText(input.workflowId(), "workflowId"), requireId(input.testId(), "testId"), input.name(),
            input.description());

        return AiAgentEvalToolOutputs.toTestOutput(aiAgentEvalTest, List.of());
    }

    public record Input(@Nullable String workflowId, @Nullable Long testId, @Nullable String name,
        @Nullable String description) {
    }
}
