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
public class GetAiAgentEvalConfigurationToolCallback
    extends AbstractAiAgentEvalToolCallback<GetAiAgentEvalConfigurationToolCallback.Input> {

    static final String TOOL_NAME = "getAiAgentEvalConfiguration";

    private static final String DESCRIPTION =
        """
            Read everything about the evaluations of one AI Agent or Spring Agent step: the agent itself (its parameters, its model,
            and its tools with the toolName a tool simulation or TOOL_USAGE judge must use; a toolsProvider element names
            its tools only at run time, as the toolCalls of a run transcript show), the agent-level judges that apply to
            every scenario, and every test with its scenarios, scenario judges and tool simulations. Read-only.
            Call it before you suggest, create or change scenarios or judges.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the agent step"},
                    "workflowNodeName": {"type": "string", "description": "The name of the AI Agent or Spring Agent step in the workflow, for example aiAgent_1 or springAgent_1"}
                },
                "required": ["workflowId", "workflowNodeName"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetAiAgentEvalConfigurationToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        String workflowId = requireText(input.workflowId(), "workflowId");

        return AiAgentEvalToolOutputs.toConfigurationOutput(
            workflowId,
            aiAgentEvalFacade.getConfiguration(workflowId, requireText(input.workflowNodeName(), "workflowNodeName")));
    }

    @Override
    protected boolean isWrite() {
        return false;
    }

    public record Input(@Nullable String workflowId, @Nullable String workflowNodeName) {
    }
}
