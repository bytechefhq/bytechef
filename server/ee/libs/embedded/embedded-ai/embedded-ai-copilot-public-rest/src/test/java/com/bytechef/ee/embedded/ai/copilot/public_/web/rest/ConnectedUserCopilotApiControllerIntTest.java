/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.copilot.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.agui.json.ObjectMapperFactory;
import com.agui.server.LocalAgent;
import com.agui.server.spring.AgUiParameters;
import com.agui.server.spring.AgUiService;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ee.embedded.configuration.dto.CopilotChatContextDTO;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        ConnectedUserCopilotApiController.class, JacksonConfiguration.class,
        ConnectedUserCopilotApiControllerIntTest.CopilotTestConfiguration.class
    })
@TestPropertySource(properties = {
    "bytechef.edition=ee",
    "bytechef.ai.copilot.enabled=true"
})
@WebMvcTest(ConnectedUserCopilotApiController.class)
public class ConnectedUserCopilotApiControllerIntTest {

    private static final String WORKFLOW_UUID = "uuid-1";

    @MockitoBean
    private EnvironmentService environmentService;

    @Autowired
    private AgUiService agUiService;

    @MockitoBean
    private ConnectedUserProjectFacade connectedUserProjectFacade;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() {
        Mockito.reset(agUiService, connectedUserProjectFacade);

        when(environmentService.getEnvironment(any()))
            .thenReturn(Environment.PRODUCTION);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatAuthorizesResolvesStateAndRunsBuildAgent() throws Exception {
        SseEmitter completedEmitter = new SseEmitter();

        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(completedEmitter);

        MvcResult mvcResult = mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"state\":{}}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/event-stream")))
            .andReturn();

        // SSE endpoints are async — verify the async result is a SseEmitter (not the response body).
        assertThat(mvcResult.getRequest()
            .isAsyncStarted()).isTrue();

        verify(connectedUserProjectFacade).prepareCopilotChat("ext-user-1", WORKFLOW_UUID, Environment.PRODUCTION);

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);
        ArgumentCaptor<LocalAgent> agentCaptor = ArgumentCaptor.forClass(LocalAgent.class);

        verify(agUiService).runAgent(agentCaptor.capture(), parametersCaptor.capture());

        assertThat(agentCaptor.getValue()
            .getAgentId()).isEqualTo("workflow_editor_build");

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        assertThat(stateMap).containsEntry("workflowId", "wf-99");
        assertThat(stateMap).containsEntry("mode", "BUILD");
        assertThat(stateMap).containsEntry("autonomous", false);
        assertThat(stateMap).containsKey(CopilotConstants.STATE_TENANT_ID);
        assertThat(stateMap).containsEntry(
            AgentStateConstants.STATE_ENVIRONMENT_ID, (long) Environment.PRODUCTION.ordinal());
        assertThat(stateMap).containsKey(CopilotConstants.STATE_AUTHENTICATION);
        assertThat(stateMap).containsEntry(
            AgentStateConstants.STATE_ENVIRONMENT_ID, (long) Environment.PRODUCTION.ordinal());
        assertThat(stateMap).containsEntry(CopilotConstants.STATE_SCOPED_PROJECT_ID, 1114L);
        assertThat(stateMap.get(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY))
            .isEqualTo(Set.of("slack"));
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatRunsTheAskAgentWhenAskModeIsRequested() throws Exception {
        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"mode\":\"ASK\"}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);
        ArgumentCaptor<LocalAgent> agentCaptor = ArgumentCaptor.forClass(LocalAgent.class);

        verify(agUiService).runAgent(agentCaptor.capture(), parametersCaptor.capture());

        assertThat(agentCaptor.getValue()
            .getAgentId()).isEqualTo("workflow_editor_ask");

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        assertThat(stateMap).containsEntry("mode", "ASK");
        assertThat(stateMap).containsEntry(CopilotConstants.STATE_SCOPED_PROJECT_ID, 1114L);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatRejectsAnUnknownMode() throws Exception {
        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"mode\":\"ADMIN\"}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isBadRequest());

        verify(agUiService, never()).runAgent(any(), any());
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatDropsClientSuppliedAuthenticatedUserId() throws Exception {
        Map<String, Object> stateMap = runWithClientState(
            "{\"" + CopilotConstants.STATE_AUTHENTICATED_USER_ID + "\":999}", Set.of("slack"));

        assertThat(stateMap).doesNotContainKey(CopilotConstants.STATE_AUTHENTICATED_USER_ID);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatDropsClientSuppliedWorkspaceId() throws Exception {
        Map<String, Object> stateMap = runWithClientState(
            "{\"" + CopilotConstants.STATE_WORKSPACE_ID + "\":999}", Set.of("slack"));

        assertThat(stateMap).doesNotContainKey(CopilotConstants.STATE_WORKSPACE_ID);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatDropsClientSuppliedAllowedComponentNames() throws Exception {
        Map<String, Object> stateMap = runWithClientState(
            "{\"" + AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY + "\":[\"salesforce\"]}",
            Set.of());

        assertThat(stateMap).doesNotContainKey(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatScopesTheConversationToTheConnectedUserAndWorkflow() throws Exception {
        Map<String, Object> stateMap = runWithClientState(
            "{\"" + CopilotConstants.STATE_CONVERSATION_SCOPE + "\":\"embedded:000001:victim:workflow\"}",
            Set.of("slack"));

        assertThat(stateMap.get(CopilotConstants.STATE_CONVERSATION_SCOPE))
            .asString()
            .startsWith("embedded:")
            .contains(":ext-user-1:")
            .doesNotContain("victim");
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatDropsToolsDeclaredByTheClient() throws Exception {
        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"threadId\":\"thread-1\",\"state\":{\"state\":{}},\"tools\":[{\"name\":\"updateWorkflow\"," +
                            "\"description\":\"Saves\",\"parameters\":{\"type\":\"object\",\"properties\":{}," +
                            "\"required\":[]}}]}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        AgUiParameters agUiParameters = parametersCaptor.getValue();

        assertThat(agUiParameters.getTools()).isEmpty();
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatKeepsOnlyServerDerivedStateAndThePrompt() throws Exception {
        Map<String, Object> stateMap = runWithClientState(
            "{\"" + AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER + "\":\"openai\",\"" +
                CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT + "\":\"Prefer Slack.\",\"anything\":true}",
            Set.of("slack"));

        assertThat(stateMap.keySet()).containsExactlyInAnyOrder(
            "workflowId", "mode", "autonomous", CopilotConstants.STATE_EMBEDDED, CopilotConstants.STATE_TENANT_ID,
            CopilotConstants.STATE_CONVERSATION_SCOPE, AgentStateConstants.STATE_ENVIRONMENT_ID,
            CopilotConstants.STATE_SCOPED_PROJECT_ID,
            CopilotConstants.STATE_AUTHENTICATION, CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT,
            AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatScopesTheRunToTheConnectedUsersProjectRegardlessOfClientState() throws Exception {
        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of()));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"scopedProjectId\":7}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        assertThat(stateMap).containsEntry(CopilotConstants.STATE_SCOPED_PROJECT_ID, 1114L);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatCarriesRequestEnvironmentIntoAgentState() throws Exception {
        when(environmentService.getEnvironment("DEVELOPMENT"))
            .thenReturn(Environment.DEVELOPMENT);

        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.DEVELOPMENT)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of()));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"state\":{}}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        assertThat(stateMap).containsEntry(
            AgentStateConstants.STATE_ENVIRONMENT_ID, (long) Environment.DEVELOPMENT.ordinal());
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatRefusesAnUnknownEnvironment() throws Exception {
        when(environmentService.getEnvironment("UNKNOWN"))
            .thenThrow(new IllegalArgumentException("Unknown environment"));

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .header("X-Environment", "UNKNOWN")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":{\"state\":{}}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isBadRequest());

        verify(agUiService, never()).runAgent(any(LocalAgent.class), any(AgUiParameters.class));
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatTrimsClientAdditionalSystemPrompt() throws Exception {
        SseEmitter completedEmitter = new SseEmitter();

        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(completedEmitter);

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"threadId\":\"thread-1\",\"state\":{\"additionalSystemPrompt\":\"  Prefer Slack.  \"}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        // The client-supplied additionalSystemPrompt is trimmed before being forwarded to the agent.
        assertThat(stateMap).containsEntry(CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT, "Prefer Slack.");
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatCapsOverlongAdditionalSystemPrompt() throws Exception {
        SseEmitter completedEmitter = new SseEmitter();

        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, Set.of("slack")));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(completedEmitter);

        String overlongPrompt = "a".repeat(CopilotConstants.ADDITIONAL_SYSTEM_PROMPT_MAX_LENGTH + 100);

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"threadId\":\"thread-1\",\"state\":{\"additionalSystemPrompt\":\"" + overlongPrompt + "\"}}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        Map<String, Object> stateMap = parametersCaptor.getValue()
            .getState()
            .getState();

        // Oversized prompts are truncated to the maximum allowed length before reaching the agent.
        assertThat((String) stateMap.get(CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT))
            .hasSize(CopilotConstants.ADDITIONAL_SYSTEM_PROMPT_MAX_LENGTH);
    }

    @Test
    @WithMockUser(username = "ext-user-1")
    public void testCopilotChatBlocksAccessForForeignWorkflowUuid() throws Exception {
        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq("foreign-uuid"), eq(Environment.PRODUCTION)))
                .thenThrow(new AccessDeniedException("Access denied"));

        // In the @WebMvcTest slice, AccessDeniedException is wrapped in a ServletException rather than
        // translated to 403 (no full Spring Security ExceptionTranslationFilter). The important invariant
        // is that runAgent is NEVER called when the ownership check fails — ownership comes before agent dispatch.
        boolean exceptionThrown = false;

        try {
            mockMvc
                .perform(
                    post("/v1/automation/workflows/{workflowUuid}/copilot/chat", "foreign-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"thread-1\",\"state\":{\"state\":{}}}")
                        .accept(MediaType.TEXT_EVENT_STREAM));
        } catch (Exception exception) {
            assertThat(exception.getCause()).isInstanceOf(AccessDeniedException.class);
            exceptionThrown = true;
        }

        assertThat(exceptionThrown).isTrue();

        verify(agUiService, never()).runAgent(any(), any());
    }

    private Map<String, Object> runWithClientState(String clientStateJson, Set<String> allowedComponentNames)
        throws Exception {

        when(connectedUserProjectFacade.prepareCopilotChat(
            eq("ext-user-1"), eq(WORKFLOW_UUID), eq(Environment.PRODUCTION)))
                .thenReturn(new CopilotChatContextDTO("wf-99", 1114L, allowedComponentNames));

        when(agUiService.runAgent(any(LocalAgent.class), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        mockMvc
            .perform(
                post("/v1/automation/workflows/{workflowUuid}/copilot/chat", WORKFLOW_UUID)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"threadId\":\"thread-1\",\"state\":" + clientStateJson + "}")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        ArgumentCaptor<AgUiParameters> parametersCaptor = ArgumentCaptor.forClass(AgUiParameters.class);

        verify(agUiService).runAgent(any(LocalAgent.class), parametersCaptor.capture());

        return parametersCaptor.getValue()
            .getState()
            .getState();
    }

    @Configuration
    static class CopilotTestConfiguration {

        @Bean
        @Primary
        public JsonMapper jsonMapper() {
            return JsonMapper.builder()
                .addModule(ObjectMapperFactory.createModule())
                .build();
        }

        @Bean
        public AgUiService agUiService() {
            return mock(AgUiService.class);
        }

        @Bean
        public LocalAgent workflowEditorAskAgent() {
            LocalAgent agent = mock(LocalAgent.class);

            when(agent.getAgentId()).thenReturn("workflow_editor_ask");

            return agent;
        }

        @Bean
        public LocalAgent workflowEditorBuildAgent() {
            LocalAgent agent = mock(LocalAgent.class);

            when(agent.getAgentId()).thenReturn("workflow_editor_build");

            return agent;
        }
    }
}
