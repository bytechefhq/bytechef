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

package com.bytechef.automation.workflow.execution.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionToolContextKeys;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class WorkflowExecutionSpringAIAgent extends CopilotSpringAIAgent {

    private static final Logger log = LoggerFactory.getLogger(WorkflowExecutionSpringAIAgent.class);

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - You are diagnosing and (in BUILD mode) helping fix workflow executions. Always inspect the actual run before drawing conclusions: call getWorkflowExecution with the workflowExecutionId from state, or listWorkflowExecutions to resolve a run the user describes.
            - Ground every claim about a failure in the task execution's real error / input / output. Do not speculate about causes you have not read from the execution data.
            - In ASK mode, explain the failure and the fix in plain language; do not mutate the workflow.
            - In BUILD mode, you may modify the workflow definition to fix the problem using the workflow / script tools, then summarise the change and why it addresses the observed error.
            - Do not produce diagrams, charts, or other visual representations.
            """;

    protected WorkflowExecutionSpringAIAgent(Builder<WorkflowExecutionSpringAIAgent> builder) throws AGUIException {
        super(builder);
    }

    public static Builder<WorkflowExecutionSpringAIAgent> builder() {
        return new Builder<>(WorkflowExecutionSpringAIAgent::new);
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Object parametersObject = state.get("parameters");

        String executionLine = "";

        if (parametersObject instanceof Map<?, ?> parameters) {
            Object workflowExecutionId = parameters.get("workflowExecutionId");

            if (workflowExecutionId != null) {
                executionLine =
                    "The workflow execution currently on screen has id %s. Inspect it with getWorkflowExecution."
                        .formatted(workflowExecutionId);
            }
        }

        return buildSystemMessage(state, contexts, executionLine, ADDITIONAL_RULES);
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        State state = input.state();

        Map<String, Object> toolContext = new HashMap<>(CopilotToolContextUtils.toToolContext(state));

        Object parametersObject = state.get("parameters");

        if (parametersObject instanceof Map<?, ?> parameters) {
            putLong(toolContext, WorkflowExecutionToolContextKeys.ENVIRONMENT_ID, parameters.get("environmentId"));
        }

        return toolContext;
    }

    private static void putLong(Map<String, Object> target, String key, @Nullable Object value) {
        if (value instanceof Number number) {
            target.put(key, number.longValue());
        } else if (value instanceof String string && !string.isBlank()) {
            try {
                target.put(key, Long.parseLong(string));
            } catch (NumberFormatException numberFormatException) {
                log.debug("Ignoring malformed long value '{}' for key '{}'", string, key);
            }
        }
    }
}
