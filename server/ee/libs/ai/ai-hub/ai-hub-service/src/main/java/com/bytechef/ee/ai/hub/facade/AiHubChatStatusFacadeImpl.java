/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.ActiveRun;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
public class AiHubChatStatusFacadeImpl implements AiHubChatStatusFacade {

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatService aiHubChatService;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @SuppressFBWarnings("EI")
    public AiHubChatStatusFacadeImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatService aiHubChatService,
        AiHubToolApprovalService aiHubToolApprovalService, InFlightAiHubRunRegistry inFlightAiHubRunRegistry) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatService = aiHubChatService;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
    }

    @Override
    @PreAuthorize("isPlatformUser()")
    public List<AiHubChatStatusDTO> getChatStatuses(Collection<String> threadIds) {
        return threadIds.stream()
            .distinct()
            .map(aiHubChatService::findNotDeletedByThreadId)
            .flatMap(Optional::stream)
            .filter(aiHubChatAccessService::canView)
            .map(this::toChatStatus)
            .toList();
    }

    private AiHubChatStatusDTO toChatStatus(AiHubChat aiHubChat) {
        String threadId = aiHubChat.getThreadId();

        ActiveRun activeRun = inFlightAiHubRunRegistry.fetchActiveRun(threadId)
            .orElse(null);

        return new AiHubChatStatusDTO(
            threadId, aiHubChatService.getEventVersion(threadId), activeRun == null ? null : activeRun.runId(),
            activeRun == null ? null : activeRun.userId(),
            aiHubToolApprovalService.hasPending(Objects.requireNonNull(aiHubChat.getId())));
    }
}
