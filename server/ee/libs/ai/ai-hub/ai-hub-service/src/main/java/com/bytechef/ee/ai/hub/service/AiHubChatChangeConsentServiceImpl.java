/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChatChangeConsent;
import com.bytechef.ee.ai.hub.repository.AiHubChatChangeConsentRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubChatChangeConsentServiceImpl implements AiHubChatChangeConsentService {

    private final AiHubChatChangeConsentRepository aiHubChatChangeConsentRepository;

    @SuppressFBWarnings("EI")
    public AiHubChatChangeConsentServiceImpl(AiHubChatChangeConsentRepository aiHubChatChangeConsentRepository) {
        this.aiHubChatChangeConsentRepository = aiHubChatChangeConsentRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void allowChange(long chatId, String resourceType, String resourceId) {
        if (!isChangeAllowed(chatId, resourceType, resourceId)) {
            aiHubChatChangeConsentRepository.save(new AiHubChatChangeConsent(chatId, resourceType, resourceId));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isChangeAllowed(long chatId, String resourceType, String resourceId) {
        return aiHubChatChangeConsentRepository.existsByChatIdAndResourceTypeAndResourceId(
            chatId, resourceType, resourceId);
    }
}
