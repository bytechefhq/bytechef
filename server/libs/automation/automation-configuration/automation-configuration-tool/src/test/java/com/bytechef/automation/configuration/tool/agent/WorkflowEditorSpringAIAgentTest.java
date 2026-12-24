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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.core.context.Context;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.WorkflowOutlineRenderer;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.security.web.authentication.TestNonPlatformUserAuthentication;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowEditorSpringAIAgentTest {

    private static final String OUTLINE_DEFINITION = """
        {"tasks": [{"name": "httpClient_1", "type": "httpClient/v1/get",
            "parameters": {"uri": "https://example.com/v1"}}]}""";

    private static final String OTHER_USERS_WORKFLOW_ID = "workflow-of-bob";
    private static final String OWN_WORKFLOW_ID = "workflow-of-alice";

    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade = mock(WorkflowNodeOutputFacade.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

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
    void testOutlineAgentSendsTheOutlineWithoutTheDefinition() throws Exception {
        stubAccessibleWorkflow(OUTLINE_DEFINITION);

        List<Context> contexts = new ArrayList<>();

        SystemMessage systemMessage = newOutlineAgent(null).createSystemMessage(newState("wf-1", 7L), contexts);

        assertThat(contexts).extracting(Context::description)
            .containsExactly("Current Workflow Outline", "Current Outputs");
        assertThat(contexts.getFirst()
            .value()).isEqualTo("version 4\ntask  httpClient_1  httpClient/v1/get");
        assertThat(systemMessage.getContent()).contains(WorkflowEditorSpringAIAgent.OUTLINE_RULE)
            .doesNotContain("https://example.com/v1");
    }

    @Test
    void testOutlineRuleAsksForTheDefinitionOnlyWhenOperationsCannotMakeTheChange() {
        assertThat(WorkflowEditorSpringAIAgent.OUTLINE_RULE)
            .contains("call `updateWorkflow` with `operations` and the outline's version")
            .contains("For any other change, read the whole definition with `getWorkflow(workflowId)`");
    }

    @Test
    void testOutlineCarriesCheckerMarkersOfTheEnvironmentOfThePanel() throws Exception {
        stubAccessibleWorkflow(OUTLINE_DEFINITION);

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);
        List<Environment> environments = new ArrayList<>();

        when(persistedWorkflowChecker.check("wf-1")).thenAnswer(invocation -> {
            environments.add(EnvironmentContext.fetchCurrentEnvironment());

            return List.of(new PersistedWorkflowChecker.Issue("httpClient_1", "bad uri", false));
        });

        State state = newState("wf-1", 7L);

        state.set("environmentId", "1");

        List<Context> contexts = new ArrayList<>();

        newOutlineAgent(persistedWorkflowChecker).createSystemMessage(state, contexts);

        assertThat(contexts.getFirst()
            .value()).isEqualTo("version 4\ntask  httpClient_1  httpClient/v1/get  ! bad uri");
        assertThat(environments).containsExactly(Environment.STAGING);
        assertThat(EnvironmentContext.fetchCurrentEnvironment()).isNull();
    }

    @Test
    void testOutlineSurvivesAFailingCheck() throws Exception {
        stubAccessibleWorkflow(OUTLINE_DEFINITION);

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenThrow(new IllegalStateException("boom"));

        State state = newState("wf-1", 7L);

        state.set("environmentId", "1");

        List<Context> contexts = new ArrayList<>();

        newOutlineAgent(persistedWorkflowChecker).createSystemMessage(state, contexts);

        assertThat(contexts.getFirst()
            .value()).startsWith(
                "version 4\ntask  httpClient_1  httpClient/v1/get\nnot checked for errors: the check failed");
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
        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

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

        verify(permissionService).hasWorkflowScope("wf-1", "WORKFLOW_VIEW");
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

    @Test
    void testConnectedUsersRunOnAnotherUsersWorkflowIsDenied() throws Exception {
        Authentication alice = TestNonPlatformUserAuthentication.of("alice");
        AtomicReference<Authentication> checkedAs = new AtomicReference<>();

        when(permissionService.hasWorkflowScope(OTHER_USERS_WORKFLOW_ID, "WORKFLOW_VIEW")).thenAnswer(invocation -> {
            checkedAs.set(getCurrentAuthentication());

            return false;
        });

        WorkflowEditorSpringAIAgent agent = newAgent();

        State state = newState(OTHER_USERS_WORKFLOW_ID, alice);

        assertThatThrownBy(() -> agent.createSystemMessage(state, new ArrayList<>()))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(checkedAs.get()).isSameAs(alice);

        verify(workflowService, never()).getWorkflow(anyString());
    }

    @Test
    void testConnectedUsersRunOnOwnWorkflowReadsOutputsAsTheUserWithoutSkippingChecks() throws Exception {
        Authentication alice = TestNonPlatformUserAuthentication.of("alice");
        AtomicReference<Authentication> readAs = new AtomicReference<>();
        AtomicBoolean skipChecksDuringRead = new AtomicBoolean(true);
        Workflow workflow = mock(Workflow.class);

        when(permissionService.hasWorkflowScope(OWN_WORKFLOW_ID, "WORKFLOW_VIEW")).thenReturn(true);
        when(workflow.getDefinition()).thenReturn("{}");
        when(workflowService.getWorkflow(OWN_WORKFLOW_ID)).thenReturn(workflow);
        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(OWN_WORKFLOW_ID, null, 0))
            .thenAnswer(invocation -> {
                readAs.set(getCurrentAuthentication());
                skipChecksDuringRead.set(AutomationAuthorizationContext.isSkipChecks());

                return List.of();
            });

        WorkflowEditorSpringAIAgent agent = newAgent();

        agent.createSystemMessage(newState(OWN_WORKFLOW_ID, alice), new ArrayList<>());

        assertThat(readAs.get()).isSameAs(alice);
        assertThat(skipChecksDuringRead.get()).isFalse();
    }

    @Test
    void testCarriedAuthenticationWinsOverAClientSuppliedUserId() throws Exception {
        Authentication alice = TestNonPlatformUserAuthentication.of("alice");
        AtomicReference<Authentication> checkedAs = new AtomicReference<>();
        AtomicReference<Authentication> readAs = new AtomicReference<>();
        Workflow workflow = mock(Workflow.class);

        when(permissionService.hasWorkflowScope(OWN_WORKFLOW_ID, "WORKFLOW_VIEW")).thenAnswer(invocation -> {
            checkedAs.set(getCurrentAuthentication());

            return true;
        });
        when(workflow.getDefinition()).thenReturn("{}");
        when(workflowService.getWorkflow(OWN_WORKFLOW_ID)).thenReturn(workflow);
        when(workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(OWN_WORKFLOW_ID, null, 0))
            .thenAnswer(invocation -> {
                readAs.set(getCurrentAuthentication());

                return List.of();
            });

        State state = newState(OWN_WORKFLOW_ID, alice);

        state.set(CopilotConstants.STATE_AUTHENTICATED_USER_ID, 1L);

        newAgent().createSystemMessage(state, new ArrayList<>());

        assertThat(checkedAs.get()).isSameAs(alice);
        assertThat(readAs.get()).isSameAs(alice);

        verifyNoInteractions(securityContextRehydrator);
    }

    private void stubAccessibleWorkflow() {
        stubAccessibleWorkflow("{\"tasks\":[]}");
    }

    private void stubAccessibleWorkflow(String definition) {
        runSupplierInline();

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn(definition);
        when(workflow.getVersion()).thenReturn(4);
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

    private WorkflowEditorSpringAIAgent newOutlineAgent(PersistedWorkflowChecker persistedWorkflowChecker)
        throws Exception {

        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        if (persistedWorkflowChecker != null) {
            beanFactory.registerSingleton("persistedWorkflowChecker", persistedWorkflowChecker);
        }

        return WorkflowEditorSpringAIAgent.builder(
            workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator,
            new WorkflowOutlineRenderer(beanFactory.getBeanProvider(PersistedWorkflowChecker.class)))
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("system")
            .state(new State(new HashMap<>()))
            .build();
    }

    private static Authentication getCurrentAuthentication() {
        return SecurityContextHolder.getContext()
            .getAuthentication();
    }

    private static State newState(String workflowId, Authentication authentication) {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", workflowId);
        stateMap.put(CopilotConstants.STATE_AUTHENTICATION, authentication);

        return new State(stateMap);
    }

    private static State newState(String workflowId, long userId) {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("workflowId", workflowId);
        stateMap.put(CopilotConstants.STATE_AUTHENTICATED_USER_ID, userId);

        return new State(stateMap);
    }
}
