/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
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
public class CreateAiAgentEvalJudgeToolCallback
    extends AbstractAiAgentEvalToolCallback<CreateAiAgentEvalJudgeToolCallback.Input> {

    static final String TOOL_NAME = "createAiAgentEvalJudge";

    private static final String DESCRIPTION = """
        Create a judge. Pass workflowNodeName for an agent-level judge, which checks every scenario of every test of
        that agent, or scenarioId for a judge of one scenario. Judge names must be unique per agent and scenario. A
        judge model and connection cannot be set here; an LLM_RULE judge uses the agent's own model unless the user
        picks another in the judge dialog. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the agent step, with workflowNodeName for an agent judge"},
                    "workflowNodeName": {"type": "string", "description": "The name of the AI Agent or Spring Agent step in the workflow, for example aiAgent_1 or springAgent_1"},
                    "scenarioId": {"type": "integer", "description": "Set for a scenario judge, instead of workflowNodeName"},
                    "name": {"type": "string"},
                    "type": {"type": "string", "enum": ["LLM_RULE", "CONTAINS_TEXT", "REGEX_MATCH", "RESPONSE_LENGTH", "JSON_SCHEMA", "SIMILARITY", "STRING_EQUALS", "TOOL_USAGE"], "description": "The judge type"},
                    "configuration": {"type": "object", "description": "Type-specific settings. LLM_RULE: rule. CONTAINS_TEXT: text, mode (MUST_CONTAIN or MUST_NOT_CONTAIN). REGEX_MATCH: pattern, mode (MUST_MATCH or MUST_NOT_MATCH). RESPONSE_LENGTH: minLength and/or maxLength in characters. JSON_SCHEMA: schema (a JSON Schema object; only valid JSON and its required fields are checked). SIMILARITY: expectedOutput (omit it to compare with the expectedOutput of the scenario), threshold (0 to 1, default 0.8), algorithm (COSINE or EDIT_DISTANCE). STRING_EQUALS: expectedValue, caseSensitive (default true). TOOL_USAGE: toolName, position (ANYWHERE, FIRST or LAST), comparison (AT_LEAST, AT_MOST or EXACTLY), count (default 1)."}
                },
                "required": ["name", "type", "configuration"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateAiAgentEvalJudgeToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        AiAgentJudgeInputDTO judgeInput = new AiAgentJudgeInputDTO(input.name(), input.type(), input.configuration());

        Long scenarioId = input.scenarioId();

        if (scenarioId != null) {
            if (input.workflowNodeName() != null) {
                throw new IllegalArgumentException("Pass either workflowNodeName or scenarioId, not both");
            }

            return AiAgentEvalToolOutputs.toJudgeOutput(
                aiAgentEvalFacade.createScenarioJudge(scenarioId, judgeInput, false));
        }

        return AiAgentEvalToolOutputs.toJudgeOutput(
            aiAgentEvalFacade.createAgentJudge(
                requireText(input.workflowId(), "workflowId or scenarioId"),
                requireText(input.workflowNodeName(), "workflowNodeName or scenarioId"), judgeInput, false));
    }

    @SuppressFBWarnings("EI")
    public record Input(@Nullable String workflowId, @Nullable String workflowNodeName, @Nullable Long scenarioId,
        @Nullable String name, @Nullable AiAgentJudgeType type, @Nullable Map<String, Object> configuration) {
    }
}
