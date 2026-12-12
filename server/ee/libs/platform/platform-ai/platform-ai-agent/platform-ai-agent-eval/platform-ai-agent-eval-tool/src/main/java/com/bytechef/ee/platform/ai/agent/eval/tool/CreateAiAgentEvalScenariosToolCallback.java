/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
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
public class CreateAiAgentEvalScenariosToolCallback
    extends AbstractAiAgentEvalToolCallback<CreateAiAgentEvalScenariosToolCallback.Input> {

    static final String TOOL_NAME = "createAiAgentEvalScenarios";

    private static final String DESCRIPTION = """
        Add one or more scenarios to an evaluation test, each optionally with its own judges and tool simulations, in
        one transaction: if any scenario is invalid nothing is saved. A SINGLE_TURN scenario sends userMessage once
        and judges the reply. A MULTI_TURN scenario lets a simulated user, described by personaPrompt, talk to the
        agent for up to maxTurns turns; it needs a model connection on the agent to simulate the user. LLM_RULE
        judges read the whole conversation, the other judges only the agent's last reply. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                    "testId": {"type": "integer"},
                    "scenarios": {"type": "array", "items": {"type": "object", "properties": {"name": {"type": "string"}, "type": {"type": "string", "enum": ["SINGLE_TURN", "MULTI_TURN"]}, "userMessage": {"type": "string", "description": "SINGLE_TURN: the user's message (required). MULTI_TURN: an optional fixed first message"}, "expectedOutput": {"type": "string", "description": "What a good answer says; a SIMILARITY judge without its own expectedOutput compares with it"}, "personaPrompt": {"type": "string", "description": "MULTI_TURN: who the simulated user is and what they want (required)"}, "maxTurns": {"type": "integer", "description": "MULTI_TURN: 1 to 50, default 10"}, "numberOfRuns": {"type": "integer", "description": "How many times to run the scenario, 1 to 20, default 1"}, "judges": {"type": "array", "items": {"type": "object", "properties": {"name": {"type": "string"}, "type": {"type": "string", "enum": ["LLM_RULE", "CONTAINS_TEXT", "REGEX_MATCH", "RESPONSE_LENGTH", "JSON_SCHEMA", "SIMILARITY", "STRING_EQUALS", "TOOL_USAGE"], "description": "The judge type"}, "configuration": {"type": "object", "description": "Type-specific settings. LLM_RULE: rule. CONTAINS_TEXT: text, mode (MUST_CONTAIN or MUST_NOT_CONTAIN). REGEX_MATCH: pattern, mode (MUST_MATCH or MUST_NOT_MATCH). RESPONSE_LENGTH: minLength and/or maxLength in characters. JSON_SCHEMA: schema (a JSON Schema object; only valid JSON and its required fields are checked). SIMILARITY: expectedOutput (omit it to compare with the expectedOutput of the scenario), threshold (0 to 1, default 0.8), algorithm (COSINE or EDIT_DISTANCE). STRING_EQUALS: expectedValue, caseSensitive (default true). TOOL_USAGE: toolName, position (ANYWHERE, FIRST or LAST), comparison (AT_LEAST, AT_MOST or EXACTLY), count (default 1)."}}, "required": ["name", "type", "configuration"]}}, "toolSimulations": {"type": "array", "items": {"type": "object", "properties": {"toolName": {"type": "string", "description": "A tool name exactly as getAiAgentEvalConfiguration lists it"}, "responsePrompt": {"type": "string", "description": "Instructions for the model that writes the tool result, for example what it returns or which error it reports"}, "simulationModel": {"type": "string", "description": "Optional model name, when the agent's own model should not write the result"}}, "required": ["toolName", "responsePrompt"]}}}, "required": ["name", "type"]}}
                },
                "required": ["workflowId", "testId", "scenarios"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateAiAgentEvalScenariosToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        List<AiAgentEvalScenarioDTO> scenarios = aiAgentEvalFacade.createScenarios(
            requireText(input.workflowId(), "workflowId"), requireId(input.testId(), "testId"),
            input.scenarios() == null ? List.of() : input.scenarios());

        return scenarios.stream()
            .map(AiAgentEvalToolOutputs::toScenarioOutput)
            .toList();
    }

    @SuppressFBWarnings("EI")
    public record Input(@Nullable String workflowId, @Nullable Long testId,
        @Nullable List<AiAgentEvalScenarioInputDTO> scenarios) {
    }
}
