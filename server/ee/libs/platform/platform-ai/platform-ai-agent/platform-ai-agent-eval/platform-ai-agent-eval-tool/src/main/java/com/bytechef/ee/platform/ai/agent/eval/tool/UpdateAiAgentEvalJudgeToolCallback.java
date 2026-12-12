/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeScope;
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
public class UpdateAiAgentEvalJudgeToolCallback
    extends AbstractAiAgentEvalToolCallback<UpdateAiAgentEvalJudgeToolCallback.Input> {

    static final String TOOL_NAME = "updateAiAgentEvalJudge";

    private static final String DESCRIPTION = """
        Rename a judge or replace its configuration. scope says which kind it is: AGENT or SCENARIO, as
        getAiAgentEvalConfiguration reports it. The type cannot change; delete the judge and create a new one instead.
        A configuration you pass replaces the old one, so pass every setting. Writes to the database.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "workflowId": {"type": "string", "description": "The id of the workflow that contains the AI Agent"},
                    "judgeId": {"type": "integer"},
                    "scope": {"type": "string", "enum": ["AGENT", "SCENARIO"]},
                    "name": {"type": "string"},
                    "configuration": {"type": "object", "description": "Type-specific settings. LLM_RULE: rule. CONTAINS_TEXT: text, mode (MUST_CONTAIN or MUST_NOT_CONTAIN). REGEX_MATCH: pattern, mode (MUST_MATCH or MUST_NOT_MATCH). RESPONSE_LENGTH: minLength and/or maxLength in characters. JSON_SCHEMA: schema (a JSON Schema object; only valid JSON and its required fields are checked). SIMILARITY: expectedOutput (omit it to compare with the expectedOutput of the scenario), threshold (0 to 1, default 0.8), algorithm (COSINE or EDIT_DISTANCE). STRING_EQUALS: expectedValue, caseSensitive (default true). TOOL_USAGE: toolName, position (ANYWHERE, FIRST or LAST), comparison (AT_LEAST, AT_MOST or EXACTLY), count (default 1)."}
                },
                "required": ["workflowId", "judgeId", "scope"]
            }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAiAgentEvalJudgeToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        String workflowId = requireText(input.workflowId(), "workflowId");
        long judgeId = requireId(input.judgeId(), "judgeId");

        AiAgentJudgeInputDTO judgeInput = new AiAgentJudgeInputDTO(input.name(), null, input.configuration());

        if (input.scope() == null) {
            throw new IllegalArgumentException("scope is required: AGENT or SCENARIO");
        }

        if (input.scope() == AiAgentJudgeScope.SCENARIO) {
            return AiAgentEvalToolOutputs.toJudgeOutput(
                aiAgentEvalFacade.updateScenarioJudge(workflowId, judgeId, judgeInput, false));
        }

        return AiAgentEvalToolOutputs.toJudgeOutput(
            aiAgentEvalFacade.updateAgentJudge(workflowId, judgeId, judgeInput, false));
    }

    @SuppressFBWarnings("EI")
    public record Input(@Nullable String workflowId, @Nullable Long judgeId, @Nullable AiAgentJudgeScope scope,
        @Nullable String name,
        @Nullable Map<String, Object> configuration) {
    }
}
