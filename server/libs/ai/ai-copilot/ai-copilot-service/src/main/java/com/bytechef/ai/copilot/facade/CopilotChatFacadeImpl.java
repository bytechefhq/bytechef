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

package com.bytechef.ai.copilot.facade;

import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.agui.server.spring.AgUiService;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnProperty(prefix = "bytechef.ai.copilot", name = "enabled", havingValue = "true")
class CopilotChatFacadeImpl implements CopilotChatFacade {

    private final Map<String, LocalAgent> localAgentMap;
    private final AgUiService agUiService;
    private final WorkspaceAccessChecker workspaceAccessChecker;
    private final Map<WorkflowOwner, CopilotWorkflowAccessAuthorizer> workflowAccessAuthorizerMap;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    CopilotChatFacadeImpl(
        AgUiService agUiService, List<LocalAgent> localAgents, Optional<WorkspaceAccessChecker> workspaceAccessChecker,
        Optional<UserService> userService, List<CopilotWorkflowAccessAuthorizer> workflowAccessAuthorizers) {

        this.agUiService = agUiService;
        this.localAgentMap = localAgents.stream()
            .collect(Collectors.toMap(LocalAgent::getAgentId, localAgent -> localAgent));
        this.workspaceAccessChecker = workspaceAccessChecker.orElse(null);
        this.userService = userService.orElse(null);
        this.workflowAccessAuthorizerMap = new HashMap<>();

        for (CopilotWorkflowAccessAuthorizer workflowAccessAuthorizer : workflowAccessAuthorizers) {
            this.workflowAccessAuthorizerMap.put(workflowAccessAuthorizer.workflowOwner(), workflowAccessAuthorizer);
        }
    }

    @Override
    public SseEmitter chat(String agentId, AgUiParameters agUiParameters) {
        State state = agUiParameters.getState();
        Map<String, Object> stateMap = state.getState();
        Mode mode = parseMode(stateMap.get("mode"));

        authorizeWorkflowAccess(stateMap, mode);
        authorizeWorkspaceAccess(stateMap, mode);

        stateMap.remove(CopilotConstants.STATE_AUTHENTICATED_USER_ID);

        injectAuthenticatedUserId(stateMap);
        stateMap.put(CopilotConstants.STATE_TENANT_ID, TenantContext.getCurrentTenantId());

        String resolvedAgentId;

        if (agentId.equals("converter")) {
            resolvedAgentId = "converter_build";
        } else if (agentId.equals("mcp_server")) {
            resolvedAgentId = "mcp_server_build";
        } else if (mode == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The run state has no mode");
        } else {
            resolvedAgentId = agentId + "_" + mode.name()
                .toLowerCase();
        }

        LocalAgent localAgent = localAgentMap.get(resolvedAgentId);

        if (localAgent == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown agentId: " + resolvedAgentId);
        }

        return agUiService.runAgent(localAgent, agUiParameters);
    }

    private void injectAuthenticatedUserId(Map<String, Object> stateMap) {
        if (userService == null) {
            return;
        }

        SecurityUtils.fetchCurrentUserLogin()
            .flatMap(userService::fetchUserByLogin)
            .map(User::getId)
            .ifPresent(userId -> stateMap.put(CopilotConstants.STATE_AUTHENTICATED_USER_ID, userId));
    }

    private void authorizeWorkflowAccess(Map<String, Object> stateMap, @Nullable Mode mode) {
        if (!(stateMap.get("workflowId") instanceof String workflowId) || workflowId.isBlank()) {
            return;
        }

        CopilotWorkflowAccessAuthorizer workflowAccessAuthorizer =
            workflowAccessAuthorizerMap.get(WorkflowOwner.DEFAULT);

        if (workflowAccessAuthorizer == null) {
            throw new AccessDeniedException("Workflow authorization is not available");
        }

        workflowAccessAuthorizer.authorize(workflowId, mode == Mode.BUILD);
    }

    private void authorizeWorkspaceAccess(Map<String, Object> stateMap, @Nullable Mode mode) {
        Object workspaceIdValue = stateMap.get(CopilotConstants.STATE_WORKSPACE_ID);

        if (workspaceIdValue == null) {
            return;
        }

        long workspaceId = parseWorkspaceId(workspaceIdValue);

        if (workspaceAccessChecker == null) {
            throw new AccessDeniedException("Workspace authorization is not available");
        }

        boolean build = mode == Mode.BUILD;

        if (!workspaceAccessChecker.hasWorkspaceRole(workspaceId, build ? "EDITOR" : "VIEWER")) {
            throw new AccessDeniedException("Access denied to workspace " + workspaceId);
        }
    }

    private static long parseWorkspaceId(Object workspaceIdValue) {
        if (workspaceIdValue instanceof Number number) {
            return number.longValue();
        }

        try {
            return Long.parseLong(String.valueOf(workspaceIdValue));
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Invalid workspace id");
        }
    }

    private static @Nullable Mode parseMode(@Nullable Object mode) {
        if (mode == null) {
            return null;
        }

        try {
            return Mode.valueOf(String.valueOf(mode));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown mode: " + mode);
        }
    }
}
