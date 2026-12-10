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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.context.Context;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
class WorkflowEditorSpringAIAgentTest {

    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade = mock(WorkflowNodeOutputFacade.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    @Test
    void testCreateSystemMessageDeniesInaccessibleWorkflow() throws Exception {
        runSupplierInline();

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(false);

        WorkflowEditorSpringAIAgent agent = newAgent();

        State state = newState("wf-1", 7L);

        assertThatThrownBy(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .isInstanceOf(AccessDeniedException.class);

        verify(workflowService, never()).getWorkflow(anyString());
    }

    @Test
    void testCreateSystemMessageAllowsAccessibleWorkflow() throws Exception {
        runSupplierInline();

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn("{}");
        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);
        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs("wf-1", null, 0)).thenReturn(List.of());

        WorkflowEditorSpringAIAgent agent = newAgent();

        State state = newState("wf-1", 7L);

        assertThatCode(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .doesNotThrowAnyException();

        verify(workflowService).getWorkflow("wf-1");
    }

    @Test
    void testCreateSystemMessageContent() throws Exception {
        stubAccessibleWorkflow();

        State state = newState("wf-1", 7L);
        List<Context> contexts = new ArrayList<>();

        SystemMessage systemMessage = newAgent().createSystemMessage(state, contexts);

        assertThat(contexts).extracting(Context::description)
            .containsExactly("Current Workflow Definition", "Current Outputs");
        assertThat(systemMessage.getContent()).isEqualTo(
            "%s%n%s%n%nState:%n%s%n%nContext:%n%s%n".formatted(
                "system", WorkflowEditorSpringAIAgent.ADDITIONAL_RULES, state, joinContexts(contexts)));
        assertThat(systemMessage.getId()).isNotBlank();
    }

    @Test
    void testCreateSystemMessageAppendsAdditionalSystemPrompt() throws Exception {
        stubAccessibleWorkflow();

        State state = newState("wf-1", 7L);

        state.set(CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT, "  Prefer HTTP components.  ");

        List<Context> contexts = new ArrayList<>();

        SystemMessage systemMessage = newAgent().createSystemMessage(state, contexts);

        assertThat(systemMessage.getContent()).isEqualTo(
            "%s%n%s%n%nState:%n%s%n%nContext:%n%s%n".formatted(
                "system", WorkflowEditorSpringAIAgent.ADDITIONAL_RULES, state, joinContexts(contexts)) +
                "\n\n" + WorkflowEditorSpringAIAgent.ADDITIONAL_SYSTEM_PROMPT_HEADER + "\n\nPrefer HTTP components.");
    }

    @Test
    void testPreviousWorkflowNodeOutputsReadInsideSecurityContext() throws Exception {
        AtomicBoolean insideSecurityContext = new AtomicBoolean(false);

        when(securityContextRehydrator.withUserSecurityContext(eq(7L), any()))
            .thenAnswer(invocation -> {
                insideSecurityContext.set(true);

                try {
                    return ((Supplier<?>) invocation.getArgument(1)).get();
                } finally {
                    insideSecurityContext.set(false);
                }
            });

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn("{}");
        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);

        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs("wf-1", null, 0))
            .thenAnswer(invocation -> {
                assertThat(insideSecurityContext.get())
                    .withFailMessage("getPreviousWorkflowNodeOutputs must run inside the rehydrated SecurityContext")
                    .isTrue();

                return List.of();
            });

        WorkflowEditorSpringAIAgent agent = newAgent();

        State state = newState("wf-1", 7L);

        assertThatCode(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .doesNotThrowAnyException();

        verify(workflowNodeOutputFacade).getPreviousWorkflowNodeOutputs("wf-1", null, 0);
    }

    @Test
    void testCreateSystemMessageSkipsNothingForEmbeddedRun() throws Exception {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn("{}");
        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);

        AtomicBoolean skipInside = new AtomicBoolean(true);

        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs("wf-1", null, 0))
            .thenAnswer(invocation -> {
                skipInside.set(AutomationAuthorizationContext.isSkipChecks());

                return List.of();
            });

        WorkflowEditorSpringAIAgent agent = newAgent();

        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", "wf-1");
        stateMap.put(CopilotConstants.STATE_AUTHENTICATION, mock(Authentication.class));

        State state = new State(stateMap);

        assertThatCode(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .doesNotThrowAnyException();

        verify(permissionService, never()).hasWorkflowScope(anyString(), anyString());
        verify(workflowService).getWorkflow("wf-1");

        assertThat(skipInside).isFalse();
    }

    @Test
    void testCreateSystemMessageDeniesWhenNoUserIdAndNoAuthentication() throws Exception {
        WorkflowEditorSpringAIAgent agent = newAgent();

        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", "wf-1");

        State state = new State(stateMap);

        assertThatThrownBy(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .isInstanceOf(AccessDeniedException.class);

        verify(workflowService, never()).getWorkflow(anyString());
    }

    private void stubAccessibleWorkflow() {
        runSupplierInline();

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn("{\"tasks\":[]}");
        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);
        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs("wf-1", null, 0)).thenReturn(List.of());
    }

    private static String joinContexts(List<Context> contexts) {
        List<String> contextStrings = contexts.stream()
            .map(Context::toString)
            .toList();

        return String.join("\n", contextStrings);
    }

    private void runSupplierInline() {
        when(securityContextRehydrator.withUserSecurityContext(eq(7L), any()))
            .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get());
    }

    private WorkflowEditorSpringAIAgent newAgent() throws Exception {
        return WorkflowEditorSpringAIAgent.builder(
            workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator)
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("system")
            .state(new State(new HashMap<>()))
            .build();
    }

    private static State newState(String workflowId, long userId) {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", workflowId);
        stateMap.put(CopilotConstants.STATE_AUTHENTICATED_USER_ID, userId);

        return new State(stateMap);
    }
}
