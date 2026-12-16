/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.core.task.TaskExecutor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubSpringAIAgentTenantContextTest {

    private static final String CALLER_TENANT_ID = "acme";

    @BeforeEach
    @AfterEach
    void resetTenantContext() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testRunBindsTheCarriedTenantOnTheAgentThread() throws AGUIException {
        AtomicReference<String> capturedTenantId = new AtomicReference<>();

        TenantCapturingAgent agent = createAgent(capturedTenantId);

        RunAgentInput input = createInput(stateWithTenantId(CALLER_TENANT_ID));

        TaskExecutor taskExecutor = workerThreadExecutor();

        taskExecutor.execute(() -> agent.run(input, new AgentSubscriber() {}));

        assertThat(capturedTenantId.get()).isEqualTo(CALLER_TENANT_ID);
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testRunBindsTheAiUsageContextOfTheChat() throws AGUIException {
        State state = stateWithTenantId(CALLER_TENANT_ID);

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 7L);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, "thread-1");
        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 3L);

        TenantCapturingAgent agent = createAgent(new AtomicReference<>());

        agent.run(createInput(state), new AgentSubscriber() {});

        AiUsageContext aiUsageContext = agent.capturedAiUsageContext.get();

        assertThat(aiUsageContext.source()).isEqualTo(AiUsageSource.AI_HUB);
        assertThat(aiUsageContext.agentId()).isEqualTo("ai_hub");
        assertThat(aiUsageContext.conversationId()).isEqualTo("thread-1");
        assertThat(aiUsageContext.tenantId()).isEqualTo(CALLER_TENANT_ID);
        assertThat(aiUsageContext.userId()).isEqualTo(7L);
        assertThat(aiUsageContext.workspaceId()).isEqualTo(3L);
        assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
    }

    @Test
    void testRunRestoresAPreExistingTenant() throws AGUIException {
        TenantContext.setCurrentTenantId("other");

        AtomicReference<String> capturedTenantId = new AtomicReference<>();

        createAgent(capturedTenantId).run(createInput(stateWithTenantId(CALLER_TENANT_ID)), new AgentSubscriber() {});

        assertThat(capturedTenantId.get()).isEqualTo(CALLER_TENANT_ID);
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("other");
    }

    @Test
    void testRunFailsWhenTheStateCarriesNoTenant() throws AGUIException {
        TenantContext.setCurrentTenantId("ambient");

        AtomicReference<String> capturedTenantId = new AtomicReference<>();
        List<String> lifecycle = new ArrayList<>();

        createAgent(capturedTenantId).run(createInput(new State()), new AgentSubscriber() {

            @Override
            public void onRunErrorEvent(RunErrorEvent event) {
                lifecycle.add("error");
            }

            @Override
            public void onRunFinalized(AgentSubscriberParams params) {
                lifecycle.add("finalized");
            }
        });

        assertThat(capturedTenantId.get()).isNull();
        assertThat(lifecycle).containsExactly("error", "finalized");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("ambient");
    }

    private static TaskExecutor workerThreadExecutor() {
        return runnable -> {
            TenantContext.resetCurrentTenantId();

            runnable.run();
        };
    }

    private static State stateWithTenantId(String tenantId) {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, tenantId);

        return state;
    }

    private static RunAgentInput createInput(State state) {
        UserMessage userMessage = new UserMessage();

        userMessage.setId("message-1");
        userMessage.setContent("Draft a spec");

        List<BaseMessage> messages = new ArrayList<>();

        messages.add(userMessage);

        return new RunAgentInput("thread", "run", state, messages, List.of(), List.of(), null);
    }

    private static TenantCapturingAgent createAgent(AtomicReference<String> capturedTenantId) throws AGUIException {
        AiHubSpringAIAgent.Builder builder = AiHubSpringAIAgent.builder()
            .agentId("ai_hub")
            .chatModel(mock(ChatModel.class))
            .systemMessage("test")
            .state(new State())
            .mode(Mode.ASK)
            .chatClientResolver(mock(AiHubChatClientResolver.class))
            .securityContextRehydrator(mock(SecurityContextRehydrator.class))
            .approvalGate(mock(AiHubApprovalGate.class));

        return new TenantCapturingAgent(builder, capturedTenantId);
    }

    private static final class TenantCapturingAgent extends AiHubSpringAIAgent {

        private final AtomicReference<AiUsageContext> capturedAiUsageContext = new AtomicReference<>();
        private final AtomicReference<String> capturedTenantId;

        private TenantCapturingAgent(Builder builder, AtomicReference<String> capturedTenantId) throws AGUIException {
            super(builder);

            this.capturedTenantId = capturedTenantId;
        }

        @Override
        protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
            capturedAiUsageContext.set(AiUsageContextHolder.fetchCurrent());
            capturedTenantId.set(TenantContext.getCurrentTenantId());

            throw new SystemMessageReachedException();
        }
    }

    private static final class SystemMessageReachedException extends RuntimeException {
    }
}
