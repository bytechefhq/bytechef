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

package com.bytechef.automation.ai.tool;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public record AutomationToolInvocationContext(
    @Nullable Long workspaceId, @Nullable Long environmentId, @Nullable Long userId, @Nullable String agentSource,
    @Nullable String lastUserPrompt, @Nullable String threadId) {

    private static final Logger log = LoggerFactory.getLogger(AutomationToolInvocationContext.class);

    public static final String APP_CALLABLE_KEY = "bytechef.workflowEditor.appCallable";
    public static final String TOOL_CONTEXT_WORKSPACE_ID_KEY = ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY;
    public static final String TOOL_CONTEXT_ENVIRONMENT_ID_KEY = ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY;
    public static final String TOOL_CONTEXT_PROJECT_OWNER_KEY = ScopedToolContextKeys.TOOL_CONTEXT_PROJECT_OWNER_KEY;
    public static final String TOOL_CONTEXT_USER_ID_KEY = ScopedToolContextKeys.TOOL_CONTEXT_USER_ID_KEY;
    public static final String TOOL_CONTEXT_AGENT_SOURCE_KEY = ScopedToolContextKeys.TOOL_CONTEXT_AGENT_SOURCE_KEY;
    public static final String TOOL_CONTEXT_LAST_USER_PROMPT_KEY =
        ScopedToolContextKeys.TOOL_CONTEXT_LAST_USER_PROMPT_KEY;
    public static final String TOOL_CONTEXT_THREAD_ID_KEY = ScopedToolContextKeys.TOOL_CONTEXT_THREAD_ID_KEY;

    public static final String WORKSPACE_ID_DESCRIPTION =
        "The workspace ID. Optional inside a Copilot chat, which defaults to the chat's workspace; otherwise " +
            "required - call listWorkspaces to find it.";

    public AutomationToolInvocationContext(@Nullable Long workspaceId, @Nullable Long environmentId) {
        this(workspaceId, environmentId, null, null, null, null);
    }

    public static @Nullable AutomationToolInvocationContext fromToolContext(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> map = toolContext.getContext();

        if (map == null || map.isEmpty()) {
            return null;
        }

        Long workspaceId = asLong(map.get(TOOL_CONTEXT_WORKSPACE_ID_KEY));
        Long environmentId = asLong(map.get(TOOL_CONTEXT_ENVIRONMENT_ID_KEY));

        if (workspaceId == null && environmentId == null) {
            return null;
        }

        Long userId = asLong(map.get(TOOL_CONTEXT_USER_ID_KEY));
        String agentSource = asString(map.get(TOOL_CONTEXT_AGENT_SOURCE_KEY));
        String lastUserPrompt = asString(map.get(TOOL_CONTEXT_LAST_USER_PROMPT_KEY));
        String threadId = asString(map.get(TOOL_CONTEXT_THREAD_ID_KEY));

        return new AutomationToolInvocationContext(
            workspaceId, environmentId, userId, agentSource, lastUserPrompt, threadId);
    }

    public static int resolveEnvironmentOrDefault(@Nullable AutomationToolInvocationContext context) {
        Long environmentId = context == null ? null : context.environmentId();

        if (environmentId == null) {
            return 0;
        }

        return environmentId.intValue();
    }

    public static @Nullable Long resolveWorkspaceId(
        @Nullable Long requestedWorkspaceId, @Nullable ToolContext toolContext, WorkspaceFacade workspaceFacade) {

        AutomationToolInvocationContext context = fromToolContext(toolContext);

        Long contextWorkspaceId = context == null ? null : context.workspaceId();

        ApiKeyBoundPrincipal apiKeyBoundPrincipal = ApiKeyBoundPrincipal.fetchCurrent()
            .orElse(null);

        if (apiKeyBoundPrincipal != null && requestedWorkspaceId != null &&
            requestedWorkspaceId != apiKeyBoundPrincipal.workspaceId()) {

            throw new WorkspaceNotAccessibleException(
                "Workspace " + requestedWorkspaceId + " is not the workspace " + apiKeyBoundPrincipal.workspaceId() +
                    " this API key belongs to.");
        }

        if (requestedWorkspaceId == null) {
            if (contextWorkspaceId == null && apiKeyBoundPrincipal != null) {
                return apiKeyBoundPrincipal.workspaceId();
            }

            return contextWorkspaceId;
        }

        if (contextWorkspaceId != null) {
            if (!requestedWorkspaceId.equals(contextWorkspaceId)) {
                throw new WorkspaceNotAccessibleException(
                    "Workspace " + requestedWorkspaceId + " is not the workspace " + contextWorkspaceId +
                        " this conversation is scoped to.");
            }

            return contextWorkspaceId;
        }

        List<Workspace> workspaces = workspaceFacade.getMyWorkspaces();

        boolean accessible = workspaces.stream()
            .anyMatch(workspace -> requestedWorkspaceId.equals(workspace.getId()));

        if (!accessible) {
            throw new WorkspaceNotAccessibleException(
                "Workspace " + requestedWorkspaceId + " is not accessible to the caller.");
        }

        return requestedWorkspaceId;
    }

    public static long resolveEnvironmentId(@Nullable String requestedEnvironment, @Nullable ToolContext toolContext) {
        return ToolEnvironmentContext.resolveEnvironmentId(requestedEnvironment, toolContext);
    }

    public static Map<String, Object> toForwardedContext(
        @Nullable ToolContext toolContext, long workspaceId, long environmentId) {

        Map<String, Object> forwardedContext = new HashMap<>();

        if (toolContext != null) {
            forwardedContext.putAll(toolContext.getContext());
        }

        forwardedContext.put(TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
        forwardedContext.put(TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
        forwardedContext.putAll(
            AgentToolInvocationContext.builder()
                .workspaceId(workspaceId)
                .environmentId(environmentId)
                .build()
                .toToolContext());

        return forwardedContext;
    }

    public static <T> T callInEnvironment(long environmentId, Supplier<T> call) {
        return ToolEnvironmentContext.callInEnvironment(environmentId, call);
    }

    public static Map<String, Object> withEnvironment(@Nullable ToolContext toolContext, long environmentId) {
        return ToolEnvironmentContext.withEnvironment(toolContext, environmentId);
    }

    private static @Nullable Long asLong(@Nullable Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof Number numberValue) {
            return numberValue.longValue();
        }

        if (value instanceof String stringValue && !stringValue.isBlank()) {
            try {
                return Long.parseLong(stringValue);
            } catch (NumberFormatException exception) {
                log.warn("Ignoring malformed numeric tool context value '{}'", stringValue);

                return null;
            }
        }

        Class<?> valueClass = value.getClass();

        log.warn("Ignoring tool context value of unsupported type {}", valueClass.getName());

        return null;
    }

    private static @Nullable String asString(@Nullable Object value) {
        return value == null ? null : value.toString();
    }
}
