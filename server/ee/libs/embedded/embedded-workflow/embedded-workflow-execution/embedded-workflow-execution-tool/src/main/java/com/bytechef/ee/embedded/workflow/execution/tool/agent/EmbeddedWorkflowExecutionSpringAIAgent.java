/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedWorkflowExecutionSpringAIAgent extends CopilotSpringAIAgent {

    private static final Logger log = LoggerFactory.getLogger(EmbeddedWorkflowExecutionSpringAIAgent.class);

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - You are diagnosing and (in BUILD mode) helping fix embedded integration workflow executions. Always inspect the actual run before drawing conclusions: call getIntegrationWorkflowExecution with the workflowExecutionId from state, or listIntegrationWorkflowExecutions to resolve a run the user describes.
            - Ground every claim about a failure in the task execution's real error / input / output. Do not speculate about causes you have not read from the execution data.
            - A run belongs to one connected user's integration instance. When the cause is that user's connection or input, say so instead of changing the integration workflow, because a workflow change affects every connected user.
            - In ASK mode, explain the failure and the fix in plain language; do not mutate the workflow.
            - In BUILD mode, you may modify the integration workflow to fix the problem, then summarise the change and why it addresses the observed error.
            - Do not produce diagrams, charts, or other visual representations.
            """;

    protected EmbeddedWorkflowExecutionSpringAIAgent(Builder<EmbeddedWorkflowExecutionSpringAIAgent> builder)
        throws AGUIException {

        super(builder);
    }

    public static Builder<EmbeddedWorkflowExecutionSpringAIAgent> builder() {
        return new Builder<>(EmbeddedWorkflowExecutionSpringAIAgent::new);
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Object parametersObject = state.get("parameters");

        String executionLine = "";

        if (parametersObject instanceof Map<?, ?> parameters) {
            Object workflowExecutionId = parameters.get("workflowExecutionId");

            if (workflowExecutionId != null) {
                executionLine =
                    "The embedded workflow execution currently on screen has id %s. Inspect it with getIntegrationWorkflowExecution."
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
            putLong(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY,
                parameters.get("environmentId"));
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
