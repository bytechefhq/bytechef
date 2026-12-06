/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.Serializable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatThreadOwnershipResolver implements ResourceOwnershipResolver {

    private final AiHubChatRepository aiHubChatRepository;

    @SuppressFBWarnings("EI")
    public AiHubChatThreadOwnershipResolver(AiHubChatRepository aiHubChatRepository) {
        this.aiHubChatRepository = aiHubChatRepository;
    }

    @Override
    public String resourceType() {
        return "AiHubChatThread";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return ResourceOwner.unknown();
    }

    @Override
    public ResourceOwner resolveOwner(Serializable id) {
        if (!(id instanceof String threadId)) {
            return ResourceOwner.unknown();
        }

        return aiHubChatRepository.findByThreadId(threadId)
            .map(AiHubChatOwnershipResolver::toResourceOwner)
            .orElseGet(ResourceOwner::unknown);
    }
}
