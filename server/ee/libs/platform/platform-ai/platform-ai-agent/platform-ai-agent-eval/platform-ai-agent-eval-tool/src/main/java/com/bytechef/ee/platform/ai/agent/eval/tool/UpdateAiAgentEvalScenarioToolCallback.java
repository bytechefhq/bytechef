/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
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
public class UpdateAiAgentEvalScenarioToolCallback
    extends AbstractAiAgentEvalToolCallback<UpdateAiAgentEvalScenarioToolCallback.Input> {

    static final String TOOL_NAME = "updateAiAgentEvalScenario";

    private static final String DESCRIPTION = """
        Change a scenario. Omitted fields keep their value; an empty string clears an optional text field. Judges and
        tool simulations are changed with their own tools. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                    "scenarioId": {"type": "integer"},
                    "name": {"type": "string"},
                    "type": {"type": "string", "enum": ["SINGLE_TURN", "MULTI_TURN"]},
                    "userMessage": {"type": "string", "description": "SINGLE_TURN: the user's message (required). MULTI_TURN: an optional fixed first message"},
                    "expectedOutput": {"type": "string", "description": "What a good answer says; a SIMILARITY judge without its own expectedOutput compares with it"},
                    "personaPrompt": {"type": "string", "description": "MULTI_TURN: who the simulated user is and what they want (required)"},
                    "maxTurns": {"type": "integer", "description": "MULTI_TURN: 1 to 50, default 10"},
                    "numberOfRuns": {"type": "integer", "description": "How many times to run the scenario, 1 to 20, default 1"}
                },
                "required": ["workflowId", "scenarioId"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAiAgentEvalScenarioToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        AiAgentEvalScenario aiAgentEvalScenario = aiAgentEvalFacade.updateScenario(
            requireText(input.workflowId(), "workflowId"), requireId(input.scenarioId(), "scenarioId"),
            new AiAgentEvalScenarioInputDTO(
                input.name(), input.type(), input.userMessage(), input.expectedOutput(), input.personaPrompt(),
                input.maxTurns(), input.numberOfRuns(), null, null));

        return AiAgentEvalToolOutputs.toScenarioOutput(aiAgentEvalScenario, List.of(), List.of());
    }

    public record Input(@Nullable String workflowId, @Nullable Long scenarioId, @Nullable String name,
        @Nullable AiAgentScenarioType type,
        @Nullable String userMessage, @Nullable String expectedOutput, @Nullable String personaPrompt,
        @Nullable Integer maxTurns, @Nullable Integer numberOfRuns) {
    }
}
