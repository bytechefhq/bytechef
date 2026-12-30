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
public class CreateAiAgentEvalTestToolCallback
    extends AbstractAiAgentEvalToolCallback<CreateAiAgentEvalTestToolCallback.Input> {

    static final String TOOL_NAME = "createAiAgentEvalTest";

    private static final String DESCRIPTION =
        """
            Create an evaluation test, a named group of scenarios, for one AI Agent or Spring Agent step. Returns the new test. Add its
            scenarios with createAiAgentEvalScenarios. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the agent step"},
                    "workflowNodeName": {"type": "string", "description": "The name of the AI Agent or Spring Agent step in the workflow, for example aiAgent_1 or springAgent_1"},
                    "name": {"type": "string"},
                    "description": {"type": "string"}
                },
                "required": ["workflowId", "workflowNodeName", "name"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateAiAgentEvalTestToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        AiAgentEvalTest aiAgentEvalTest = aiAgentEvalFacade.createTest(
            requireText(input.workflowId(), "workflowId"), requireText(input.workflowNodeName(), "workflowNodeName"),
            requireText(input.name(), "name"), input.description());

        return AiAgentEvalToolOutputs.toTestOutput(aiAgentEvalTest, List.of());
    }

    public record Input(@Nullable String workflowId, @Nullable String workflowNodeName, @Nullable String name,
        @Nullable String description) {
    }
}
