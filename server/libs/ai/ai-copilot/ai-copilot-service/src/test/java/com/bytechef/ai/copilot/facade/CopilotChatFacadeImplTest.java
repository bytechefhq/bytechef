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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.agui.server.spring.AgUiService;
import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;
import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer.WorkflowAccessScope;
import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Ivica Cardic
 */
class CopilotChatFacadeImplTest {

    private final AgUiService agUiService = mock(AgUiService.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private final CopilotChatFacadeImpl facade = newFacade(
        agUiService, List.of(localAgent("converter_build"), localAgent("workflow_editor_ask")),
        Optional.of(permissionService), Optional.of(projectWorkflowService), Optional.empty());

    @Test
    void testChatDeniedWhenUserLacksWorkflowScope() {
        AgUiParameters parameters = parameters(Map.<String, Object>of("workflowId", "wf1", "mode", "ASK"));

        givenWorkflowProject("wf1", 42L);

        when(permissionService.hasWorkspaceScopeForProject(42L, "WORKFLOW_VIEW")).thenReturn(false);

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Access denied to workflow wf1");

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatBuildRequiresWorkflowEditScope() {
        AgUiParameters parameters = parameters(Map.<String, Object>of("workflowId", "wf1", "mode", "BUILD"));

        givenWorkflowProject("wf1", 42L);

        when(permissionService.hasWorkspaceScopeForProject(42L, "WORKFLOW_EDIT")).thenReturn(false);

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionService).hasWorkspaceScopeForProject(42L, "WORKFLOW_EDIT");
    }

    @Test
    void testChatAllowedWhenUserHasScope() {
        AgUiParameters parameters = parameters(Map.<String, Object>of("workflowId", "wf1", "mode", "ASK"));

        givenWorkflowProject("wf1", 42L);

        when(permissionService.hasWorkspaceScopeForProject(42L, "WORKFLOW_VIEW")).thenReturn(true);
        when(agUiService.runAgent(any(), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_editor", parameters);

        verify(agUiService).runAgent(any(), any());
    }

    @Test
    void testChatWithoutWorkflowIdSkipsAuthorization() {
        AgUiParameters parameters = parameters(Map.<String, Object>of("mode", "BUILD"));

        when(agUiService.runAgent(any(), any())).thenReturn(new SseEmitter());

        facade.chat("converter", parameters);

        verify(agUiService).runAgent(any(), any());
        verify(permissionService, never()).hasWorkspaceScopeForProject(anyLong(), any());
    }

    @Test
    void testChatFailsClosedWhenAuthorizationServicesAbsent() {
        CopilotChatFacadeImpl facadeWithoutServices = newFacade(
            agUiService, List.of(), Optional.empty(), Optional.empty(), Optional.empty());

        AgUiParameters parameters = parameters(Map.<String, Object>of("workflowId", "wf1", "mode", "ASK"));

        assertThatThrownBy(() -> facadeWithoutServices.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Workflow authorization is not available");

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatRoutesWorkflowCodeEditorAsk() {
        LocalAgent agent = localAgent("workflow_code_editor_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_code_editor", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesWorkflowCodeEditorBuild() {
        LocalAgent agent = localAgent("workflow_code_editor_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_code_editor", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesWorkflowEditorEmbeddedAsk() {
        LocalAgent agent = localAgent("workflow_editor_embedded_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_editor_embedded", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesWorkflowEditorEmbeddedBuild() {
        LocalAgent agent = localAgent("workflow_editor_embedded_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_editor_embedded", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesWorkflowExecutionEmbeddedAsk() {
        LocalAgent agent = localAgent("workflow_execution_embedded_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_execution_embedded", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesWorkflowExecutionEmbeddedBuild() {
        LocalAgent agent = localAgent("workflow_execution_embedded_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_execution_embedded", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesCodeWorkflowAsk() {
        LocalAgent agent = localAgent("code_workflow_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("code_workflow", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesCodeWorkflowBuild() {
        LocalAgent agent = localAgent("code_workflow_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("code_workflow", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesCodeWorkflowEmbeddedAsk() {
        LocalAgent agent = localAgent("code_workflow_embedded_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("code_workflow_embedded", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesCodeWorkflowEmbeddedBuild() {
        LocalAgent agent = localAgent("code_workflow_embedded_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("code_workflow_embedded", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesProjectToBuildByDefaultRule() {
        LocalAgent agent = localAgent("project_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("project", agUiParameters("BUILD"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesConverterToBuildRegardlessOfMode() {
        LocalAgent agent = localAgent("converter_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("converter", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRoutesMcpServerToBuildRegardlessOfMode() {
        LocalAgent agent = localAgent("mcp_server_build");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("mcp_server", agUiParameters("ASK"));

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatSeedsTenantIdAndAuthenticatedUserIdIntoState() {
        LocalAgent agent = localAgent("workflow_editor_ask");

        UserService userService = mock(UserService.class);
        User user = mock(User.class);

        when(user.getId()).thenReturn(7L);
        when(userService.fetchUserByLogin("someone@localhost.com")).thenReturn(Optional.of(user));

        CopilotChatFacadeImpl facade = newFacade(
            agUiService, List.of(agent), Optional.empty(), Optional.empty(), Optional.of(userService));

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        SecurityUtils.runAs(
            "someone@localhost.com", List.of(), () -> facade.chat("workflow_editor", agUiParameters("ASK")));

        ArgumentCaptor<AgUiParameters> parametersArgumentCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(eq(agent), parametersArgumentCaptor.capture());

        AgUiParameters capturedParameters = parametersArgumentCaptor.getValue();

        State capturedState = capturedParameters.getState();

        assertThat(capturedState.getState())
            .containsEntry(CopilotConstants.STATE_TENANT_ID, TenantContext.getCurrentTenantId())
            .containsEntry(CopilotConstants.STATE_AUTHENTICATED_USER_ID, 7L);
    }

    @Test
    void testChatDeniedWhenUserIsNotWorkspaceViewer() {
        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_WORKSPACE_ID, "5", "mode", "ASK"));

        when(permissionService.hasWorkspaceRole(5L, "VIEWER")).thenReturn(false);

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Access denied to workspace 5");

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatBuildRequiresWorkspaceEditorRole() {
        LocalAgent agent = localAgent("data_table_build");
        CopilotChatFacadeImpl facade = newFacade(
            agUiService, List.of(agent), Optional.of(permissionService), Optional.of(projectWorkflowService),
            Optional.empty());

        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_WORKSPACE_ID, "5", "mode", "BUILD"));

        when(permissionService.hasWorkspaceRole(5L, "VIEWER")).thenReturn(true);
        when(permissionService.hasWorkspaceRole(5L, "EDITOR")).thenReturn(false);

        assertThatThrownBy(() -> facade.chat("data_table", parameters))
            .isInstanceOf(AccessDeniedException.class);

        verify(permissionService).hasWorkspaceRole(5L, "EDITOR");
        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatAllowedWhenUserIsWorkspaceMember() {
        LocalAgent agent = localAgent("data_table_ask");
        CopilotChatFacadeImpl facade = newFacade(
            agUiService, List.of(agent), Optional.of(permissionService), Optional.of(projectWorkflowService),
            Optional.empty());

        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_WORKSPACE_ID, 5, "mode", "ASK"));

        when(permissionService.hasWorkspaceRole(5L, "VIEWER")).thenReturn(true);
        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("data_table", parameters);

        verify(agUiService).runAgent(eq(agent), any());
    }

    @Test
    void testChatRejectsMalformedWorkspaceId() {
        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_WORKSPACE_ID, "abc", "mode", "ASK"));

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Invalid workspace id");

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatWorkspaceCheckFailsClosedWhenAuthorizationServicesAbsent() {
        CopilotChatFacadeImpl facadeWithoutServices = newFacade(
            agUiService, List.of(), Optional.empty(), Optional.empty(), Optional.empty());

        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_WORKSPACE_ID, "5", "mode", "ASK"));

        assertThatThrownBy(() -> facadeWithoutServices.chat("workflow_editor", parameters))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Workspace authorization is not available");

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatDropsClientSuppliedAuthenticatedUserId() {
        LocalAgent agent = localAgent("workflow_editor_ask");
        CopilotChatFacadeImpl facade = facadeWith(agent);

        AgUiParameters parameters = parameters(
            Map.<String, Object>of(CopilotConstants.STATE_AUTHENTICATED_USER_ID, 99L, "mode", "ASK"));

        when(agUiService.runAgent(eq(agent), any())).thenReturn(new SseEmitter());

        facade.chat("workflow_editor", parameters);

        State state = parameters.getState();

        assertThat(state.getState()).doesNotContainKey(CopilotConstants.STATE_AUTHENTICATED_USER_ID);
    }

    @Test
    void testChatRejectsUnknownModeWithClientError() {
        AgUiParameters parameters = parameters(Map.<String, Object>of("mode", "EDIT"));

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(ResponseStatusException.class)
            .hasFieldOrPropertyWithValue("statusCode", HttpStatus.BAD_REQUEST);

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatRejectsMissingModeWithClientError() {
        AgUiParameters parameters = parameters(Map.<String, Object>of());

        assertThatThrownBy(() -> facade.chat("workflow_editor", parameters))
            .isInstanceOf(ResponseStatusException.class)
            .hasFieldOrPropertyWithValue("statusCode", HttpStatus.BAD_REQUEST);

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    void testChatRejectsUnregisteredAgentWithClientError() {
        CopilotChatFacadeImpl facadeWithoutAgents = newFacade(
            agUiService, List.of(), Optional.empty(), Optional.empty(), Optional.empty());

        assertThatThrownBy(() -> facadeWithoutAgents.chat("workflow_editor", agUiParameters("ASK")))
            .isInstanceOf(ResponseStatusException.class)
            .hasFieldOrPropertyWithValue("statusCode", HttpStatus.NOT_FOUND);

        verify(agUiService, never()).runAgent(any(), any());
    }

    private AgUiParameters agUiParameters(String mode) {
        return parameters(Map.<String, Object>of("mode", mode));
    }

    private LocalAgent localAgent(String agentId) {
        LocalAgent localAgent = mock(LocalAgent.class);

        when(localAgent.getAgentId()).thenReturn(agentId);

        return localAgent;
    }

    private CopilotChatFacadeImpl facadeWith(LocalAgent localAgent) {
        return newFacade(agUiService, List.of(localAgent), Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static CopilotChatFacadeImpl newFacade(
        AgUiService agUiService, List<LocalAgent> localAgents, Optional<PermissionService> permissionService,
        Optional<ProjectWorkflowService> projectWorkflowService, Optional<UserService> userService) {

        List<CopilotWorkflowAccessAuthorizer> workflowAccessAuthorizers = new ArrayList<>();

        if (permissionService.isPresent() && projectWorkflowService.isPresent()) {
            workflowAccessAuthorizers.add(
                projectWorkflowAccessAuthorizer(permissionService.get(), projectWorkflowService.get()));
        }

        Optional<WorkspaceAccessChecker> workspaceAccessChecker = permissionService.map(
            CopilotChatFacadeImplTest::workspaceAccessChecker);

        return new CopilotChatFacadeImpl(
            agUiService, localAgents, workspaceAccessChecker, userService, workflowAccessAuthorizers);
    }

    private static CopilotWorkflowAccessAuthorizer projectWorkflowAccessAuthorizer(
        PermissionService permissionService, ProjectWorkflowService projectWorkflowService) {

        return new CopilotWorkflowAccessAuthorizer() {

            @Override
            public WorkflowOwner workflowOwner() {
                return WorkflowOwner.DEFAULT;
            }

            @Override
            public WorkflowAccessScope authorize(String workflowId, boolean build) {
                ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

                if (!permissionService.hasWorkspaceScopeForProject(
                    projectWorkflow.getProjectId(), build ? "WORKFLOW_EDIT" : "WORKFLOW_VIEW")) {

                    throw new AccessDeniedException("Access denied to workflow " + workflowId);
                }

                return WorkflowAccessScope.NONE;
            }
        };
    }

    private static WorkspaceAccessChecker workspaceAccessChecker(PermissionService permissionService) {
        return new WorkspaceAccessChecker() {

            @Override
            public boolean hasWorkspaceRole(long workspaceId, String minimumRole) {
                return permissionService.hasWorkspaceRole(workspaceId, minimumRole);
            }

            @Override
            public boolean hasWorkspaceScope(long workspaceId, String scope) {
                return permissionService.hasWorkspaceScope(workspaceId, scope);
            }
        };
    }

    private AgUiParameters parameters(Map<String, Object> stateMap) {
        State state = mock(State.class);

        when(state.getState()).thenReturn(new HashMap<>(stateMap));

        AgUiParameters parameters = mock(AgUiParameters.class);

        when(parameters.getState()).thenReturn(state);

        return parameters;
    }

    private void givenWorkflowProject(String workflowId, long projectId) {
        ProjectWorkflow projectWorkflow = mock(ProjectWorkflow.class);

        when(projectWorkflow.getProjectId()).thenReturn(projectId);
        when(projectWorkflowService.getWorkflowProjectWorkflow(workflowId)).thenReturn(projectWorkflow);
    }
}
