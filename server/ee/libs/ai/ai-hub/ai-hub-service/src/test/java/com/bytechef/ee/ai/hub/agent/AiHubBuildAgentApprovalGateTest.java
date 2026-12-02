/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.bytechef.ee.ai.hub.config.AiHubAgentFixtures;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.tool.AiHubToolApprovalPolicy;
import com.bytechef.ee.ai.hub.tool.AiHubToolCallbackWrappers;
import com.bytechef.ee.ai.hub.toolsearch.AiHubGlobalToolCatalog;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubBuildAgentApprovalGateTest {

    private static final long CHAT_ID = 5L;
    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 10L;
    private static final long WORKSPACE_ID = 7L;

    @AfterEach
    void resetTenantContext() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testDeleteProjectCalledWithTheAgentToolContextIsHeldForApproval() throws Exception {
        AiHubAgentFixtures aiHubAgentFixtures = AiHubAgentFixtures.withBuildWorkflow();

        AiHubChat aiHubChat = new AiHubChat();

        aiHubChat.setId(CHAT_ID);
        aiHubChat.setThreadId(THREAD_ID);
        aiHubChat.setUserId(USER_ID);

        when(aiHubAgentFixtures.aiHubChatService.findNotDeletedByThreadId(THREAD_ID))
            .thenReturn(Optional.of(aiHubChat));
        when(aiHubAgentFixtures.aiHubToolApprovalPolicy.decide(WORKSPACE_ID))
            .thenReturn(new AiHubToolApprovalPolicy.Decision(Set.of(), Set.of()));
        when(aiHubAgentFixtures.aiHubToolApprovalService.createPending(any())).thenAnswer(invocation -> {
            AiHubToolApproval aiHubToolApproval = invocation.getArgument(0);

            aiHubToolApproval.setId(99L);

            return aiHubToolApproval;
        });

        AiHubSpringAIAgent buildAgent = aiHubAgentFixtures.buildAgent();

        Map<String, Object> toolContext = buildAgent.toolContext(createInput());

        AiHubGlobalToolCatalog buildGlobalToolCatalog = aiHubAgentFixtures.buildGlobalToolCatalog();

        ToolCallback deleteProject = buildGlobalToolCatalog.toolCallbacks()
            .stream()
            .filter(toolCallback -> "deleteProject".equals(toolCallback.getToolDefinition()
                .name()))
            .map(toolCallback -> AiHubToolCallbackWrappers.wrap(
                toolCallback, aiHubAgentFixtures.securityContextRehydrator, aiHubAgentFixtures.aiHubApprovalGate))
            .findFirst()
            .orElseThrow();

        String result = deleteProject.call("{\"projectId\":42}", new ToolContext(toolContext));

        ArgumentCaptor<AiHubToolApproval> approvalCaptor = ArgumentCaptor.forClass(AiHubToolApproval.class);

        verify(aiHubAgentFixtures.aiHubToolApprovalService).createPending(approvalCaptor.capture());
        verify(aiHubAgentFixtures.projectFacade, never()).deleteProject(anyLong());
        verify(aiHubAgentFixtures.projectFacade, never()).getProject(anyLong());

        AiHubToolApproval aiHubToolApproval = approvalCaptor.getValue();

        assertThat(aiHubToolApproval.getStatus()).isEqualTo(AiHubToolApproval.Status.PENDING);
        assertThat(aiHubToolApproval.getToolName()).isEqualTo("deleteProject");
        assertThat(aiHubToolApproval.getChatId()).isEqualTo(CHAT_ID);
        assertThat(aiHubToolApproval.getRequestedByUserId()).isEqualTo(USER_ID);
        assertThat(aiHubToolApproval.getMode()).isEqualTo("BUILD");
        assertThat(result).contains("\"awaitingApproval\":true");
        assertThat(buildAgent.endsTurn(new ToolResponseMessage.ToolResponse("call-1", "deleteProject", result)))
            .isTrue();
    }

    private static RunAgentInput createInput() {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, WORKSPACE_ID);
        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, USER_ID);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, THREAD_ID);
        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "public");

        UserMessage userMessage = new UserMessage();

        userMessage.setContent("Delete the Sales project");

        return new RunAgentInput(
            THREAD_ID, "run", state, List.of((BaseMessage) userMessage), List.of(), List.of(), null);
    }
}
