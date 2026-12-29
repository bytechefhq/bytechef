/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OwnerOnlyAiHubChatAccessService implements AiHubChatAccessService {

    private final AiHubChatService aiHubChatService;
    private final LongSupplier currentUserIdSupplier;

    @SuppressFBWarnings("EI")
    public OwnerOnlyAiHubChatAccessService(AiHubChatService aiHubChatService, LongSupplier currentUserIdSupplier) {
        this.aiHubChatService = aiHubChatService;
        this.currentUserIdSupplier = currentUserIdSupplier;
    }

    @Override
    public boolean canParticipate(AiHubChat aiHubChat) {
        return canView(aiHubChat);
    }

    @Override
    public boolean canView(AiHubChat aiHubChat) {
        return aiHubChat.getUserId() == currentUserIdSupplier.getAsLong();
    }

    @Override
    public Optional<AiHubChat> fetchParticipantChat(String threadId, long userId) {
        return aiHubChatService.findByThreadIdAndUserId(threadId, userId);
    }

    @Override
    public Set<Long> getParticipantChatIds(Collection<AiHubChat> aiHubChats, long userId) {
        return aiHubChats.stream()
            .filter(aiHubChat -> aiHubChat.getUserId() == userId)
            .map(AiHubChat::getId)
            .collect(Collectors.toSet());
    }

    @Override
    public void removeChatGrants(long chatId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void removeWorkspaceUser(long workspaceId, long userId) {
        throw new UnsupportedOperationException();
    }
}
