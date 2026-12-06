/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatOwnershipResolver implements ResourceOwnershipResolver {

    private final AiHubChatRepository aiHubChatRepository;

    @SuppressFBWarnings("EI")
    public AiHubChatOwnershipResolver(AiHubChatRepository aiHubChatRepository) {
        this.aiHubChatRepository = aiHubChatRepository;
    }

    @Override
    public String resourceType() {
        return "AiHubChat";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return aiHubChatRepository.findById(id)
            .map(AiHubChatOwnershipResolver::toResourceOwner)
            .orElseGet(ResourceOwner::unknown);
    }

    static ResourceOwner toResourceOwner(AiHubChat aiHubChat) {
        Long workspaceId = aiHubChat.getWorkspaceId();

        return ResourceOwner.of(
            workspaceId == null ? OptionalLong.empty() : OptionalLong.of(workspaceId),
            OptionalLong.of(aiHubChat.getUserId()));
    }
}
