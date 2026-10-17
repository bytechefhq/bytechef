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

    private final AiHubChatStreamer aiHubChatStreamer;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final AiHubAgents aiHubAgents;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubContinuationStarter(
        AiHubChatStreamer aiHubChatStreamer, InFlightAiHubRunRegistry inFlightAiHubRunRegistry,
        AiHubAgents aiHubAgents) {

        this.aiHubChatStreamer = aiHubChatStreamer;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.aiHubAgents = aiHubAgents;
    }

    public Optional<Runnable> holdThread(String threadId) {
        Optional<InFlightRun> runOptional = inFlightAiHubRunRegistry.tryStart(threadId, null);

        return runOptional.map(run -> run::complete);
    }

    public Optional<String> startContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, String message) {

        AiHubSpringAIAgent aiHubSpringAIAgent = aiHubAgents.get(Mode.valueOf(aiHubToolApproval.getMode()));

        String threadId = aiHubChat.getThreadId();
        String runId = UUID.randomUUID()
            .toString();

        Optional<InFlightRun> runOptional = inFlightAiHubRunRegistry.tryStart(threadId, runId);

        if (runOptional.isEmpty()) {
            return Optional.empty();
        }

        UserMessage userMessage = new UserMessage();

        userMessage.setId(UUID.randomUUID()
            .toString());
        userMessage.setContent(message);

        State state = new State();

        if (aiHubToolApproval.getLlmProvider() != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, aiHubToolApproval.getLlmProvider());
        }

        if (aiHubToolApproval.getLlmModel() != null) {
            state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, aiHubToolApproval.getLlmModel());
        }

        AiHubRunState.inject(
            state, aiHubToolApproval.getRequestedByUserId(), workspaceId, threadId, aiHubChat.getEnvironmentId(),
            TenantContext.getCurrentTenantId());

        AgUiParameters agUiParameters = new AgUiParameters();

        agUiParameters.setThreadId(threadId);
        agUiParameters.setRunId(runId);
        agUiParameters.setMessages(List.of(userMessage));
        agUiParameters.setState(state);

        try {
            aiHubChatStreamer.start(aiHubSpringAIAgent, agUiParameters, runOptional.get());
        } catch (RuntimeException exception) {
            runOptional.get()
                .complete();

            throw exception;
        }

        return Optional.of(runId);
    }
}
