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

/**
 * @author Ivica Cardic
 */
public class ProjectSpringAIAgent extends CopilotSpringAIAgent {

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - If state.workflowExecutionError is not empty, there is an error and you must instruct the user on how to fix it. The user can't modify the code, only the input parameters. If it's impossible to fix the error, instruct the user to raise an issue on our GitHub https://github.com/bytechefhq/bytechef/issues.
            """;

    protected ProjectSpringAIAgent(Builder<ProjectSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<ProjectSpringAIAgent> builder() {
        return new Builder<>(ProjectSpringAIAgent::new);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        return buildSystemMessage(state, contexts, createScopeAndIntentMessage(state), ADDITIONAL_RULES);
    }

    private String createScopeAndIntentMessage(State state) {
        if (!(state.get("parameters") instanceof Map<?, ?> parameters)) {
            return "";
        }

        StringBuilder message = new StringBuilder();

        Object projectId = parameters.get("projectId");

        if (projectId != null) {
            message.append(
                "The user is working in the project with id %s. Create and modify workflows in that project unless they name a different one."
                    .formatted(projectId));
        }

        String agentId = getAgentId();

        if ("generate_workflow".equals(parameters.get("intent")) && !agentId.endsWith("_ask")) {
            if (!message.isEmpty()) {
                message.append("\n");
            }

            message.append(
                "The user opened this conversation to create a new workflow. Do not wait for a detailed brief — open by asking what the workflow should do, then build it.");
        }

        return message.toString();
    }
}
