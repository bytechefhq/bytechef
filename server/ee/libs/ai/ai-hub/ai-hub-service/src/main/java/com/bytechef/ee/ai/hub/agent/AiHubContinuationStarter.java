/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubContinuationStarter {

    public static final String CONTINUATION_PREFIX = "[tool-approval #";

    private final AiHubChatStreamer chatStreamer;
    private final InFlightAiHubRunRegistry inFlightRunRegistry;
    private final AiHubAgents agents;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubContinuationStarter(
        AiHubChatStreamer chatStreamer, InFlightAiHubRunRegistry inFlightRunRegistry, AiHubAgents agents) {

        this.chatStreamer = chatStreamer;
        this.inFlightRunRegistry = inFlightRunRegistry;
        this.agents = agents;
    }

    public Optional<Runnable> holdThread(String threadId) {
        Optional<InFlightRun> runOptional = inFlightRunRegistry.tryStart(threadId, null);

        return runOptional.map(run -> run::complete);
    }

    public Optional<String> startContinuation(
        AiHubToolApproval approval, AiHubChat chat, long workspaceId, String message) {

        AiHubSpringAIAgent agent = agents.get(Mode.valueOf(approval.getMode()));

        String threadId = chat.getThreadId();
        String runId = UUID.randomUUID()
            .toString();

        Optional<InFlightRun> runOptional = inFlightRunRegistry.tryStart(threadId, runId);

        if (runOptional.isEmpty()) {
            return Optional.empty();
        }

        UserMessage userMessage = new UserMessage();

        userMessage.setId(UUID.randomUUID()
            .toString());
        userMessage.setContent(message);

        State state = new State();

        if (approval.getLlmProvider() != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, approval.getLlmProvider());
        }

        if (approval.getLlmModel() != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, approval.getLlmModel());
        }

        AiHubRunState.inject(
            state, approval.getRequestedByUserId(), workspaceId, threadId, chat.getEnvironmentId(),
            TenantContext.getCurrentTenantId());

        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setThreadId(threadId);
        agUiParameters.setRunId(runId);
        agUiParameters.setMessages(List.of(userMessage));
        agUiParameters.setState(state);

        try {
            chatStreamer.start(agent, agUiParameters, runOptional.get());
        } catch (RuntimeException exception) {
            runOptional.get()
                .complete();

            throw exception;
        }

        return Optional.of(runId);
    }
}
