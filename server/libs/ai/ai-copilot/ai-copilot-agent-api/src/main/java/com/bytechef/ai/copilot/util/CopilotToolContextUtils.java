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

package com.bytechef.ai.copilot.util;

import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.tool.context.LookupPropertyTracker;
import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;

/**
 * Maps per-run agent {@link State} entries into the Spring AI {@code ToolContext} map handed to copilot tools.
 *
 * @author Ivica Cardic
 */
public final class CopilotToolContextUtils {

    private static final Logger log = LoggerFactory.getLogger(CopilotToolContextUtils.class);

    private CopilotToolContextUtils() {
    }

    public static Map<String, Object> toToolContext(@Nullable State state) {
        if (state == null) {
            return Map.of();
        }

        Map<String, Object> toolContext = new HashMap<>();

        Object allowedComponentNames = state.get(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY);

        if (allowedComponentNames != null) {
            toolContext.put(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, allowedComponentNames);
        }

        Long workspaceId = NumberUtils.asLong(state.get(CopilotConstants.STATE_WORKSPACE_ID));
        Long userId = NumberUtils.asLong(state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID));
        Long environmentId = NumberUtils.asLong(state.get(AgentStateConstants.STATE_ENVIRONMENT_ID));
        String tenantId = StringUtils.asString(state.get(CopilotConstants.STATE_TENANT_ID));
        Authentication authentication = state.get(CopilotConstants.STATE_AUTHENTICATION) instanceof Authentication value
            ? value : null;

        String llmProvider = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER));
        String llmModel = StringUtils.asString(state.get(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL));
        ReasoningEffort reasoningEffort = ReasoningEffort.parse(
            state.get(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT));

        if (llmProvider == null || llmModel == null) {
            if ((llmProvider == null) != (llmModel == null)) {
                log.warn(
                    "Copilot user-selected LLM half-set (provider={}, model={}); not propagating a model override "
                        + "into the tool context",
                    llmProvider, llmModel);
            }

            llmProvider = null;
            llmModel = null;
        }

        toolContext.putAll(
            AgentToolInvocationContext.builder()
                .workspaceId(workspaceId)
                .userId(userId)
                .environmentId(environmentId)
                .tenantId(tenantId)
                .authentication(authentication)
                .llmProvider(llmProvider)
                .llmModel(llmModel)
                .llmReasoningEffort(reasoningEffort)
                .build()
                .toToolContext());

        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
        putIfNotNull(toolContext, ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
        putIfNotNull(
            toolContext, ScopedToolContextKeys.TOOL_CONTEXT_WORKFLOW_ID_KEY,
            StringUtils.asString(state.get("workflowId")));
        putIfNotNull(
            toolContext, ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY,
            StringUtils.asString(state.get(CopilotConstants.STATE_PROJECT_OWNER)));
        putIfNotNull(
            toolContext, ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY,
            NumberUtils.asLong(state.get(CopilotConstants.STATE_SCOPED_PROJECT_ID)));

        if (!toolContext.isEmpty()) {
            LookupPropertyTracker.install(toolContext);
        }

        return toolContext;
    }

    private static void putIfNotNull(Map<String, Object> toolContext, String key, @Nullable Object value) {
        if (value != null) {
            toolContext.put(key, value);
        }
    }
}
