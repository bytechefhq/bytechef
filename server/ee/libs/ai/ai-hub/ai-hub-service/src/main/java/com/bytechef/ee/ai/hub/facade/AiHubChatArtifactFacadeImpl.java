/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactKind;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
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

    private final AiHubChatArtifactService aiHubChatArtifactService;

    @SuppressFBWarnings("EI")
    public AiHubChatArtifactFacadeImpl(AiHubChatArtifactService aiHubChatArtifactService) {
        this.aiHubChatArtifactService = aiHubChatArtifactService;
    }

    @Override
    @PreAuthorize("hasPermission(#artifactId, 'AiHubChatArtifact', 'AI_HUB_VIEW') and "
        + "isResourceOwner(#artifactId, 'AiHubChatArtifact')")
    public void deleteReferencedArtifact(long workspaceId, long artifactId) {
        aiHubChatArtifactService.deleteReference(artifactId, workspaceId);
    }

    @Override
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public AiHubChatArtifact recordReferencedArtifact(
        long workspaceId, long chatId, AiHubChatArtifactKind aiHubChatArtifactKind, String artifactId,
        String artifactName,
        Map<String, Object> metadata) {

        return aiHubChatArtifactService.recordReference(chatId, workspaceId, aiHubChatArtifactKind, artifactId,
            artifactName, metadata);
    }
}
