/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SaveAiAgentEvalToolSimulationToolCallback
    extends AbstractAiAgentEvalToolCallback<SaveAiAgentEvalToolSimulationToolCallback.Input> {

    static final String TOOL_NAME = "saveAiAgentEvalToolSimulation";

    private static final String DESCRIPTION = """
        Make one of the agent's tools return a simulated result in one scenario, so the scenario does not call the
        real service. A model writes the result from the tool call's input and the instructions in
        responsePrompt. Saving a simulation for a tool that already has
        one in the scenario replaces it. toolName must be one of the agent's tool names from
        getAiAgentEvalConfiguration. Writes to the database.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                "scenarioId": {"type": "integer"},
                "toolName": {"type": "string"},
                "responsePrompt": {"type": "string"},
                "simulationModel": {"type": "string"}
            },
            "required": ["workflowId", "scenarioId", "toolName", "responsePrompt"]
        }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public SaveAiAgentEvalToolSimulationToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        return AiAgentEvalToolOutputs.toToolSimulationOutput(
            aiAgentEvalFacade.saveToolSimulation(
                requireText(input.workflowId(), "workflowId"), requireId(input.scenarioId(), "scenarioId"),
                new AiAgentToolSimulationInputDTO(input.toolName(), input.responsePrompt(), input.simulationModel())));
    }

    public record Input(@Nullable String workflowId, @Nullable Long scenarioId, @Nullable String toolName,
        @Nullable String responsePrompt, @Nullable String simulationModel) {
    }
}
