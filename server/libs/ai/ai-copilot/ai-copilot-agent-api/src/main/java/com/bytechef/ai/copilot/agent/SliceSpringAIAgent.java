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

package com.bytechef.ai.copilot.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.Role;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.NumberUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class SliceSpringAIAgent extends CopilotSpringAIAgent {

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - If state.workflowExecutionError is not empty, there is an error and you must instruct the user on how to fix it. The user can't modify the code, only the input parameters. If it's impossible to fix the error, instruct the user to raise an issue on our GitHub https://github.com/bytechefhq/bytechef/issues.
            """;

    private final @Nullable String agentSource;

    protected SliceSpringAIAgent(Builder<SliceSpringAIAgent> builder, @Nullable String agentSource)
        throws AGUIException {

        super(builder);

        this.agentSource = agentSource;
    }

    public static Builder<SliceSpringAIAgent> builder() {
        return builder(null);
    }

    public static Builder<SliceSpringAIAgent> builder(@Nullable String agentSource) {
        return new Builder<>(builder -> new SliceSpringAIAgent(builder, agentSource));
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        State state = input.state();

        Map<String, Object> toolContext = new HashMap<>(CopilotToolContextUtils.toToolContext(state));

        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY,
            NumberUtils.asLong(state.get(CopilotConstants.STATE_WORKSPACE_ID)));
        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_USER_ID_KEY,
            NumberUtils.asLong(state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID)));
        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY,
            NumberUtils.asLong(state.get(AgentStateConstants.STATE_ENVIRONMENT_ID)));
        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_AGENT_SOURCE_KEY, agentSource);
        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_LAST_USER_PROMPT_KEY,
            lastUserPrompt(input.messages()));

        return toolContext;
    }

    private static void putIfNotNull(Map<String, Object> toolContext, String key, @Nullable Object value) {
        if (value != null) {
            toolContext.put(key, value);
        }
    }

    private static @Nullable String lastUserPrompt(@Nullable List<BaseMessage> messages) {
        if (CollectionUtils.isEmpty(messages)) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            BaseMessage message = messages.get(index);

            if (message instanceof UserMessage userMessage && Role.user.equals(userMessage.getRole())) {
                return userMessage.getContent();
            }
        }

        return null;
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        return buildSystemMessage(state, contexts, ADDITIONAL_RULES);
    }
}
