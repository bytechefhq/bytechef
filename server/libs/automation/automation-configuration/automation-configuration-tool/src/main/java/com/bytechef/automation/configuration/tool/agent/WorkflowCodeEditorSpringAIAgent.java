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

package com.bytechef.automation.configuration.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class WorkflowCodeEditorSpringAIAgent extends CopilotSpringAIAgent {

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - You assist with the full workflow definition (its triggers, tasks, component `type` references, `parameters`, and `${...}` datapill references), NOT with a single script component's code.
            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - When you produce a workflow definition, validate it first and return it as a single fenced code block in the editor's format. If it's impossible to resolve an error, instruct the user to raise an issue on our GitHub https:
            """;

    protected WorkflowCodeEditorSpringAIAgent(Builder<WorkflowCodeEditorSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<WorkflowCodeEditorSpringAIAgent> builder() {
        return new Builder<>(WorkflowCodeEditorSpringAIAgent::new);
    }

    static String formatInstruction(@Nullable String format) {
        if (Objects.equals(format, "yaml")) {
            return "The workflow definition format you have to assist with is YAML.";
        }

        return "The workflow definition format you have to assist with is JSON.";
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Map<?, ?> parameters = (Map<?, ?>) state.get("parameters");

        String formatInstruction = formatInstruction(parameters == null ? null : (String) parameters.get("format"));

        return buildSystemMessage(state, contexts, formatInstruction, ADDITIONAL_RULES);
    }
}
