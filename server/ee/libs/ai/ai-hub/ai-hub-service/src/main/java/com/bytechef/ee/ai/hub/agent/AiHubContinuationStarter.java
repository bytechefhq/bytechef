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
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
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

    private static final Logger log = LoggerFactory.getLogger(AiHubContinuationStarter.class);

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatService aiHubChatService;
    private final AiHubChatStreamer aiHubChatStreamer;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final AiHubAgents aiHubAgents;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubContinuationStarter(
        AiHubChatStreamer aiHubChatStreamer, InFlightAiHubRunRegistry inFlightAiHubRunRegistry, AiHubAgents aiHubAgents,
        AiHubChatAccessService aiHubChatAccessService, AiHubChatService aiHubChatService) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatService = aiHubChatService;
        this.aiHubChatStreamer = aiHubChatStreamer;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.aiHubAgents = aiHubAgents;
    }

    public Optional<Runnable> holdThread(String threadId) {
        Optional<InFlightRun> runOptional = inFlightAiHubRunRegistry.tryStart(threadId, null);

        return runOptional.map(run -> run::complete);
    }

    public String startContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, String message) {

        String runId = UUID.randomUUID()
            .toString();

        startContinuation(aiHubToolApproval, aiHubChat, workspaceId, message, runId);

        return runId;
    }

    private void startContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, String message, String runId) {

        AiHubSpringAIAgent aiHubSpringAIAgent = aiHubAgents.get(Mode.valueOf(aiHubToolApproval.getMode()));

        String threadId = aiHubChat.getThreadId();

        Optional<InFlightRun> runOptional = inFlightAiHubRunRegistry.tryStart(
            threadId, runId, aiHubToolApproval.getRequestedByUserId());

        if (runOptional.isEmpty()) {
            inFlightAiHubRunRegistry.markPending(runId);

            deferContinuation(aiHubToolApproval, aiHubChat, workspaceId, message, runId);

            return;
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

        ReasoningEffort llmReasoningEffort = aiHubToolApproval.getLlmReasoningEffort();

        if (llmReasoningEffort != null) {
            state.set(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY, llmReasoningEffort.name());
        }

        List<Long> appliedSkillIds = aiHubToolApproval.getAppliedSkillIds();

        if (!appliedSkillIds.isEmpty()) {
            List<String> selectedSkillIds = new ArrayList<>();

            for (Long appliedSkillId : appliedSkillIds) {
                selectedSkillIds.add(String.valueOf(appliedSkillId));
            }

            state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, selectedSkillIds);
        }

        AiHubRunState.inject(
            state, aiHubToolApproval.getRequestedByUserId(), aiHubChat.getUserId(), workspaceId, threadId,
            aiHubChat.getEnvironmentId(), TenantContext.getCurrentTenantId());

        state.set(AiHubStateKeys.SYSTEM_MESSAGE, true);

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
    }

    private void deferContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, String message, String runId) {

        String tenantId = TenantContext.getCurrentTenantId();

        SecurityContext currentSecurityContext = SecurityContextHolder.getContext();
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(currentSecurityContext.getAuthentication());

        Runnable deferredContinuation = () -> TenantContext.runWithTenantId(
            tenantId, () -> startDeferredContinuation(aiHubToolApproval, aiHubChat, workspaceId, message, runId));

        inFlightAiHubRunRegistry.runWhenReleased(
            aiHubChat.getThreadId(), new DelegatingSecurityContextRunnable(deferredContinuation, securityContext));
    }

    private void startDeferredContinuation(
        AiHubToolApproval aiHubToolApproval, AiHubChat aiHubChat, long workspaceId, String message, String runId) {

        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadId(aiHubChat.getThreadId());

        if (chatOptional.isEmpty()) {
            log.info(
                "Dropping the deferred continuation of approval id={}: chat thread={} no longer exists",
                aiHubToolApproval.getId(), aiHubChat.getThreadId());

            inFlightAiHubRunRegistry.unmarkPending(runId);

            return;
        }

        AiHubChat currentChat = chatOptional.get();

        if (!aiHubChatAccessService.canParticipate(currentChat)) {
            log.warn(
                "Dropping the deferred continuation of approval id={}: requesting user {} can no longer send in chat"
                    + " id={}",
                aiHubToolApproval.getId(), aiHubToolApproval.getRequestedByUserId(), currentChat.getId());

            inFlightAiHubRunRegistry.unmarkPending(runId);

            aiHubChatService.appendToolApprovalNotice(aiHubToolApproval);

            return;
        }

        startContinuation(aiHubToolApproval, currentChat, workspaceId, message, runId);
    }
}
