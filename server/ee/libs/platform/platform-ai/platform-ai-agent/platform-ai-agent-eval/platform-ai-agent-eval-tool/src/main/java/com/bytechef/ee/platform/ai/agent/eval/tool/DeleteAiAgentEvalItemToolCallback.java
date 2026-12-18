/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class DeleteAiAgentEvalItemToolCallback
    extends AbstractAiAgentEvalToolCallback<DeleteAiAgentEvalItemToolCallback.Input> {

    static final String TOOL_NAME = "deleteAiAgentEvalItem";

    private static final String DESCRIPTION = """
        Delete one evaluation item: a TEST (with its scenarios and runs), a SCENARIO (with its judges and tool
        simulations), an AGENT_JUDGE, a SCENARIO_JUDGE or a TOOL_SIMULATION. It cannot be undone, so name the item and
        get the user's confirmation first. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "kind": {"type": "string", "enum": ["TEST", "SCENARIO", "AGENT_JUDGE", "SCENARIO_JUDGE", "TOOL_SIMULATION"]},
                    "id": {"type": "integer"}
                },
                "required": ["kind", "id"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DeleteAiAgentEvalItemToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        long id = requireId(input.id(), "id");

        Kind kind = input.kind();

        if (kind == null) {
            throw new IllegalArgumentException(
                "kind is required: TEST, SCENARIO, AGENT_JUDGE, SCENARIO_JUDGE or TOOL_SIMULATION");
        }

        switch (kind) {
            case TEST -> aiAgentEvalFacade.deleteTest(id);
            case SCENARIO -> aiAgentEvalFacade.deleteScenario(id);
            case AGENT_JUDGE -> aiAgentEvalFacade.deleteAgentJudge(id);
            case SCENARIO_JUDGE -> aiAgentEvalFacade.deleteScenarioJudge(id);
            case TOOL_SIMULATION -> aiAgentEvalFacade.deleteToolSimulation(id);
            default -> throw new IllegalArgumentException("Unsupported kind " + kind);
        }

        return Map.of("deleted", true, "kind", kind, "id", id);
    }

    public enum Kind {
        AGENT_JUDGE, SCENARIO, SCENARIO_JUDGE, TEST, TOOL_SIMULATION
    }

    public record Input(@Nullable Kind kind, @Nullable Long id) {
    }
}
