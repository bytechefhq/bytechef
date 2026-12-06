/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.automation.configuration.security.ResourceOwnershipResolver;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubToolApprovalOwnershipResolver implements ResourceOwnershipResolver {

    private final AiHubChatRepository aiHubChatRepository;
    private final AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalOwnershipResolver(AiHubChatRepository aiHubChatRepository,
        AiHubToolApprovalRepository aiHubToolApprovalRepository) {
        this.aiHubChatRepository = aiHubChatRepository;
        this.aiHubToolApprovalRepository = aiHubToolApprovalRepository;
    }

    @Override
    public String resourceType() {
        return "AiHubToolApproval";
    }

    @Override
    public ResourceOwner resolveOwner(long id) {
        return aiHubToolApprovalRepository.findById(id)
            .map(AiHubToolApproval::getChatId)
            .flatMap(aiHubChatRepository::findById)
            .map(AiHubChatOwnershipResolver::toResourceOwner)
            .orElseGet(ResourceOwner::unknown);
    }
}
