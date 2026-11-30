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

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.copilot.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@Component
public class WorkspaceScopeResolver {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final UserService userService;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public WorkspaceScopeResolver(UserService userService, WorkspaceFacade workspaceFacade) {
        this.userService = userService;
        this.workspaceFacade = workspaceFacade;
    }

    public WorkspaceScope resolve(@Nullable Long requestedWorkspaceId, @Nullable String requestedEnvironment) {
        Optional<List<Workspace>> candidateWorkspaces = getCandidateWorkspaces();

        if (candidateWorkspaces.isEmpty()) {
            return new Rejected(
                ToolErrors.toolError(jsonMapper, "No authenticated user — the workspace cannot be resolved."));
        }

        Optional<ApiKeyBoundPrincipal> apiKeyBoundPrincipalOptional = ApiKeyBoundPrincipal.fetchCurrent();

        ApiKeyBoundPrincipal apiKeyBoundPrincipal = apiKeyBoundPrincipalOptional.orElse(null);

        if (apiKeyBoundPrincipal != null && requestedWorkspaceId != null &&
            requestedWorkspaceId != apiKeyBoundPrincipal.workspaceId()) {

            return new Rejected(
                ToolErrors.toolError(
                    jsonMapper,
                    "Workspace " + requestedWorkspaceId + " is not the workspace " +
                        apiKeyBoundPrincipal.workspaceId() + " this API key belongs to."));
        }

        Long targetWorkspaceId = apiKeyBoundPrincipal == null
            ? requestedWorkspaceId : Long.valueOf(apiKeyBoundPrincipal.workspaceId());

        List<Workspace> workspaces = candidateWorkspaces.get();
        long workspaceId;

        if (targetWorkspaceId != null) {
            boolean accessible = workspaces.stream()
                .anyMatch(workspace -> Objects.equals(workspace.getId(), targetWorkspaceId));

            if (!accessible) {
                return new Rejected(
                    ToolErrors.toolError(
                        jsonMapper, "Workspace " + targetWorkspaceId + " is not accessible to the caller."));
            }

            workspaceId = targetWorkspaceId;
        } else if (workspaces.size() == 1) {
            Workspace workspace = workspaces.getFirst();

            workspaceId = Objects.requireNonNull(workspace.getId());
        } else {
            return new Rejected(
                jsonMapper.writeValueAsString(
                    Map.of(
                        "error", "workspace_required",
                        "message",
                        "No single workspace could be auto-selected — retry with an explicit workspaceId from the list.",
                        "workspaces", workspaces.stream()
                            .map(workspace -> Map.of("id", workspace.getId(), "name", workspace.getName()))
                            .toList())));
        }

        Environment environment = apiKeyBoundPrincipal == null
            ? Environment.DEVELOPMENT : apiKeyBoundPrincipal.environment();

        if (requestedEnvironment != null && !requestedEnvironment.isBlank()) {
            try {
                environment = Environment.valueOf(requestedEnvironment.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                return new Rejected(
                    ToolErrors.toolError(
                        jsonMapper,
                        "Unknown environment '" + requestedEnvironment
                            + "'. Supported: DEVELOPMENT, STAGING, PRODUCTION"));
            }

            if (apiKeyBoundPrincipal != null && environment != apiKeyBoundPrincipal.environment()) {
                return new Rejected(
                    ToolErrors.toolError(
                        jsonMapper,
                        "Environment " + environment + " is not the environment " +
                            apiKeyBoundPrincipal.environment() + " this API key belongs to."));
            }
        }

        long environmentId = environment.ordinal();

        return new Resolved(workspaceId, environmentId);
    }

    public WorkspaceScope resolveWorkspace(@Nullable Long requestedWorkspaceId, @Nullable ToolContext toolContext) {
        AutomationToolInvocationContext invocationContext = AutomationToolInvocationContext.fromToolContext(
            toolContext);

        Long contextWorkspaceId = invocationContext == null ? null : invocationContext.workspaceId();

        if (contextWorkspaceId == null) {
            return resolve(requestedWorkspaceId, null);
        }

        if (requestedWorkspaceId != null && !requestedWorkspaceId.equals(contextWorkspaceId)) {
            return new Rejected(
                ToolErrors.toolError(
                    jsonMapper,
                    "Workspace " + requestedWorkspaceId + " is not the workspace " + contextWorkspaceId +
                        " this conversation is scoped to."));
        }

        return resolve(contextWorkspaceId, null);
    }

    private Optional<List<Workspace>> getCandidateWorkspaces() {
        Optional<User> currentUser = userService.fetchCurrentUser();

        return currentUser.map(user -> workspaceFacade.getUserWorkspaces(Objects.requireNonNull(user.getId())));
    }

    public sealed interface WorkspaceScope permits Resolved, Rejected {
    }

    public record Resolved(long workspaceId, long environmentId) implements WorkspaceScope {

        public Map<String, Object> toForwardedContext(@Nullable ToolContext toolContext) {
            Map<String, Object> forwardedContext = new HashMap<>();

            if (toolContext != null) {
                forwardedContext.putAll(toolContext.getContext());
            }

            forwardedContext.put(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
            forwardedContext.put(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
            forwardedContext.putAll(
                AgentToolInvocationContext.builder()
                    .workspaceId(workspaceId)
                    .environmentId(environmentId)
                    .build()
                    .toToolContext());

            return forwardedContext;
        }
    }

    public record Rejected(String response) implements WorkspaceScope {
    }
}
