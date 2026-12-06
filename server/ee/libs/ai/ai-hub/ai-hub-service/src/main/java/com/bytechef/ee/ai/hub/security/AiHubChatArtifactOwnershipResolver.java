/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatArtifactOwnershipResolver implements ResourceOwnershipResolver {

    private final AiHubChatRepository aiHubChatRepository;
    private final AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @SuppressFBWarnings("EI")
    public AiHubChatArtifactOwnershipResolver(AiHubChatRepository aiHubChatRepository,
        AiHubChatArtifactRepository aiHubChatArtifactRepository) {
        this.aiHubChatRepository = aiHubChatRepository;
        this.aiHubChatArtifactRepository = aiHubChatArtifactRepository;
    }

    @Override
    public String resourceType() {
        return "AiHubChatArtifact";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return aiHubChatArtifactRepository.findById(id)
            .map(AiHubChatArtifact::getChatId)
            .flatMap(aiHubChatRepository::findById)
            .map(AiHubChatOwnershipResolver::toResourceOwner)
            .orElseGet(ResourceOwner::unknown);
    }
}
