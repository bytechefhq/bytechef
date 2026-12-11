/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.ai.skill.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public class SkillsSpringAIAgent extends CopilotSpringAIAgent {

    static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - If state.workflowExecutionError is not empty, there is an error and you must instruct the user on how to fix it. The user can't modify the code, only the input parameters. If it's impossible to fix the error, instruct the user to raise an issue on our GitHub https://github.com/bytechefhq/bytechef/issues.
            """;

    private static final String CREATE_SKILL_INSTRUCTION =
        "The user created skill %1$s from the Create With AI dialog, and their first message is the brief for it. " +
            "The skill already exists with a placeholder name and body: do not call createAiSkill. Build it now from " +
            "the brief: write the complete SKILL.md with updateAiSkillContent(%1$s, \"SKILL.md\", ...), set a concise "
            +
            "name and description with updateAiSkill(%1$s, ...), and add bundled files with " +
            "createAdditionalFilesInSkill(%1$s, ...) when the skill needs them. Ask a follow-up question only when the "
            +
            "brief is too vague to build anything. After that, keep helping the user refine skill %1$s.";

    private static final Pattern SKILL_ID_PATTERN = Pattern.compile("^[0-9]{1,19}$");

    protected SkillsSpringAIAgent(Builder<SkillsSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<SkillsSpringAIAgent> builder() {
        return new Builder<>(SkillsSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        return buildSystemMessage(state, contexts, createIntentMessage(state), ADDITIONAL_RULES);
    }

    private String createIntentMessage(State state) {
        if (!(state.get("parameters") instanceof Map<?, ?> parameters)) {
            return "";
        }

        if (!"create_skill".equals(parameters.get("intent")) || getAgentId().endsWith("_ask")) {
            return "";
        }

        if (!(parameters.get("skillId") instanceof String skillId) || !SKILL_ID_PATTERN.matcher(skillId)
            .matches()) {

            return "";
        }

        return CREATE_SKILL_INSTRUCTION.formatted(skillId);
    }
}
