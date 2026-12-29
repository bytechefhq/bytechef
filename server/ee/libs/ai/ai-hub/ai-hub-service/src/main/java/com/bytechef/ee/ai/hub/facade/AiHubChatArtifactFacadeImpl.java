/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
public class AiHubChatArtifactFacadeImpl implements AiHubChatArtifactFacade {

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatArtifactService aiHubChatArtifactService;
    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI")
    public AiHubChatArtifactFacadeImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatArtifactService aiHubChatArtifactService,
        AiHubChatService aiHubChatService) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatArtifactService = aiHubChatArtifactService;
        this.aiHubChatService = aiHubChatService;
    }

    @Override
    @PreAuthorize("hasPermission(#artifactId, 'AiHubChatArtifact', 'AI_HUB_VIEW') and "
        + "isResourceOwner(#artifactId, 'AiHubChatArtifact')")
    public void deleteArtifact(long workspaceId, long artifactId) {
        aiHubChatArtifactService.delete(artifactId, workspaceId);
    }

    @Override
    @PreAuthorize("isPlatformUser() and hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW')")
    public AiHubChatArtifact recordReferencedArtifact(
        long workspaceId, long chatId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName, Map<String, Object> metadata) {

        AiHubChat aiHubChat = aiHubChatService.getChat(chatId, workspaceId);

        if (!aiHubChatAccessService.canParticipate(aiHubChat)) {
            throw new AccessDeniedException("You can only view this chat");
        }

        return aiHubChatArtifactService.recordReference(
            chatId, workspaceId, aiHubChatArtifactType, artifactId, artifactName, metadata);
    }
}
