/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.consent;

import com.bytechef.ai.tool.consent.ToolChangeConsents;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatChangeConsentService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubToolChangeConsentsImpl implements ToolChangeConsents {

    private static final Logger log = LoggerFactory.getLogger(AiHubToolChangeConsentsImpl.class);

    private final AiHubChatChangeConsentService aiHubChatChangeConsentService;
    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI")
    public AiHubToolChangeConsentsImpl(
        AiHubChatChangeConsentService aiHubChatChangeConsentService, AiHubChatService aiHubChatService) {

        this.aiHubChatChangeConsentService = aiHubChatChangeConsentService;
        this.aiHubChatService = aiHubChatService;
    }

    @Override
    public boolean allowChange(@Nullable String threadId, @Nullable Long userId, String type, String id) {
        try {
            Optional<AiHubChat> chatOptional = fetchChat(threadId, userId);

            if (chatOptional.isEmpty()) {
                return false;
            }

            AiHubChat aiHubChat = chatOptional.get();

            aiHubChatChangeConsentService.allowChange(aiHubChat.getId(), type, id);

            return true;
        } catch (RuntimeException exception) {
            log.warn("Could not store that {} {} may change in threadId={}", type, id, threadId, exception);

            return isChangeAllowed(threadId, userId, type, id);
        }
    }

    @Override
    public boolean isChangeAllowed(@Nullable String threadId, @Nullable Long userId, String type, String id) {
        try {
            Optional<AiHubChat> chatOptional = fetchChat(threadId, userId);

            return chatOptional
                .map(aiHubChat -> aiHubChatChangeConsentService.isChangeAllowed(aiHubChat.getId(), type, id))
                .orElse(false);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to read whether the change of {} {} is allowed in threadId={}", type, id, threadId, exception);

            return false;
        }
    }

    private Optional<AiHubChat> fetchChat(@Nullable String threadId, @Nullable Long userId) {
        if (threadId == null || userId == null) {
            return Optional.empty();
        }

        return aiHubChatService.findByThreadIdAndUserId(threadId, userId);
    }
}
