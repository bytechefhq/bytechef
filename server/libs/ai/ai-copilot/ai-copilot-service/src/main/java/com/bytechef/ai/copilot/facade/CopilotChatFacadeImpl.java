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
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;
import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer.WorkflowAccessScope;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.copilot.util.Source;
import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.ai.copilot.util.SourceRegistry;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
@ConditionalOnCopilot
class CopilotChatFacadeImpl implements CopilotChatFacade {

    private static final Logger log = LoggerFactory.getLogger(CopilotChatFacadeImpl.class);

    private final Map<String, LocalAgent> localAgentMap;
    private final AgUiService agUiService;
    private final WorkspaceAccessChecker workspaceAccessChecker;
    private final Map<WorkflowOwner, CopilotWorkflowAccessAuthorizer> workflowAccessAuthorizerMap;
    private final SourceRegistry sourceRegistry;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    CopilotChatFacadeImpl(
        AgUiService agUiService, List<LocalAgent> localAgents, Optional<WorkspaceAccessChecker> workspaceAccessChecker,
        Optional<UserService> userService, List<CopilotWorkflowAccessAuthorizer> workflowAccessAuthorizers,
        SourceRegistry sourceRegistry, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        this.agUiService = agUiService;
        this.localAgentMap = localAgents.stream()
            .collect(Collectors.toMap(LocalAgent::getAgentId, localAgent -> localAgent));
        this.workspaceAccessChecker = workspaceAccessChecker.orElse(null);
        this.sourceRegistry = sourceRegistry;
        this.userService = userService.orElse(null);
        this.workflowAccessAuthorizerMap = new HashMap<>();

        for (LocalAgent localAgent : localAgents) {
            if (localAgent instanceof CopilotSpringAIAgent copilotSpringAIAgent) {
                copilotSpringAIAgent.setWorkspaceGuardrailsProviders(workspaceGuardrailsProviders);
            }
        }

        for (CopilotWorkflowAccessAuthorizer workflowAccessAuthorizer : workflowAccessAuthorizers) {
            this.workflowAccessAuthorizerMap.put(workflowAccessAuthorizer.workflowOwner(), workflowAccessAuthorizer);
        }
    }

    @Override
    public SseEmitter chat(String agentId, AgUiParameters agUiParameters) {
        if (NonPlatformUserAuthentication.isCurrent()) {
            throw new AccessDeniedException("The current user cannot use the Copilot");
        }

        State state = agUiParameters.getState();
        Map<String, Object> stateMap = state.getState();

        Source source = sourceRegistry.fromId(agentId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown agentId: " + agentId));

        Mode mode = resolveMode(source, parseMode(stateMap.get("mode")));

        String resolvedAgentId = source.agentId(mode);

        LocalAgent localAgent = localAgentMap.get(resolvedAgentId);

        if (localAgent == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown agentId: " + resolvedAgentId);
        }

        boolean build = mode == Mode.BUILD;

        WorkflowAccessScope workflowAccessScope = authorizeWorkflowAccess(source.workflowOwner(), stateMap, build);

        if (workflowAccessScope.workspaceId() != null) {
            stateMap.put(CopilotConstants.STATE_WORKSPACE_ID, workflowAccessScope.workspaceId());
        }

        authorizeWorkspaceAccess(stateMap, build);

        if (!source.isEmbedded() && stateMap.get(CopilotConstants.STATE_WORKSPACE_ID) == null) {
            throw new AccessDeniedException("The Copilot run has no workspace");
        }

        stateMap.remove(CopilotConstants.STATE_AUTHENTICATED_USER_ID);
        stateMap.remove(CopilotConstants.STATE_CONVERSATION_SCOPE);
        stateMap.remove(CopilotConstants.STATE_EMBEDDED);
        stateMap.remove(CopilotConstants.STATE_SCOPED_PROJECT_ID);

        if (workflowAccessScope.projectId() != null) {
            stateMap.put(CopilotConstants.STATE_SCOPED_PROJECT_ID, workflowAccessScope.projectId());
        }

        if (source.isEmbedded()) {
            stateMap.put(CopilotConstants.STATE_EMBEDDED, true);
        }

        String login = SecurityUtils.fetchCurrentUserLogin()
            .orElseThrow(() -> new AccessDeniedException("The Copilot run has no authenticated user"));
        String tenantId = TenantContext.getCurrentTenantId();

        Long userId = injectAuthenticatedUserId(stateMap, login);

        stateMap.put(CopilotConstants.STATE_TENANT_ID, tenantId);
        stateMap.put(
            CopilotConstants.STATE_CONVERSATION_SCOPE,
            userId == null
                ? String.join(":", "app", tenantId, "login", URLEncoder.encode(login, StandardCharsets.UTF_8))
                : String.join(":", "app", tenantId, "user", String.valueOf(userId)));

        return agUiService.runAgent(localAgent, agUiParameters);
    }

    private static Mode resolveMode(Source source, @Nullable Mode mode) {
        try {
            return source.resolveMode(mode);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The run state has no mode", exception);
        }
    }

    private @Nullable Long injectAuthenticatedUserId(Map<String, Object> stateMap, String login) {
        if (userService == null) {
            return null;
        }

        Optional<Long> userId = userService.fetchUserByLogin(login)
            .map(User::getId);

        if (userId.isEmpty()) {
            log.warn(
                "No user resolved for login '{}'; the Copilot run state carries no authenticated user id", login);

            return null;
        }

        stateMap.put(CopilotConstants.STATE_AUTHENTICATED_USER_ID, userId.get());

        return userId.get();
    }

    private WorkflowAccessScope authorizeWorkflowAccess(
        WorkflowOwner workflowOwner, Map<String, Object> stateMap, boolean build) {

        if (!(stateMap.get("workflowId") instanceof String workflowId) || workflowId.isBlank()) {
            if (workflowOwner.workflowRequired()) {
                throw new AccessDeniedException("The Copilot run has no workflow");
            }

            return WorkflowAccessScope.NONE;
        }

        CopilotWorkflowAccessAuthorizer workflowAccessAuthorizer = workflowAccessAuthorizerMap.get(workflowOwner);

        if (workflowAccessAuthorizer == null) {
            throw new AccessDeniedException("Workflow authorization is not available");
        }

        try {
            return workflowAccessAuthorizer.authorize(workflowId, build);
        } catch (IllegalArgumentException exception) {
            throw new AccessDeniedException("Access denied to workflow " + workflowId, exception);
        }
    }

    private void authorizeWorkspaceAccess(Map<String, Object> stateMap, boolean build) {
        Object workspaceIdValue = stateMap.get(CopilotConstants.STATE_WORKSPACE_ID);

        if (workspaceIdValue == null) {
            return;
        }

        long workspaceId = parseWorkspaceId(workspaceIdValue);

        if (workspaceAccessChecker == null) {
            throw new AccessDeniedException("Workspace authorization is not available");
        }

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
            throw new AccessDeniedException("Invalid workspace id", exception);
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
