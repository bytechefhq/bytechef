/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.automation.configuration.service.CurrentUserResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubChatAccessServiceImpl implements AiHubChatAccessService {

    private static final String AI_HUB_VIEW_SCOPE = "AI_HUB_VIEW";

    private final AiHubChatService aiHubChatService;
    private final CurrentUserResolver currentUserResolver;
    private final PermissionService permissionService;
    private final ResourceGrantService resourceGrantService;

    @SuppressFBWarnings("EI")
    public AiHubChatAccessServiceImpl(
        AiHubChatService aiHubChatService, CurrentUserResolver currentUserResolver,
        PermissionService permissionService, ResourceGrantService resourceGrantService) {

        this.aiHubChatService = aiHubChatService;
        this.currentUserResolver = currentUserResolver;
        this.permissionService = permissionService;
        this.resourceGrantService = resourceGrantService;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canParticipate(AiHubChat aiHubChat) {
        OptionalLong currentUserId = currentUserResolver.fetchCurrentUserId();

        return currentUserId.isPresent() && isParticipant(aiHubChat, currentUserId.getAsLong())
            && canView(aiHubChat);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canView(AiHubChat aiHubChat) {
        return permissionService.hasResourceScope(
            Objects.requireNonNull(aiHubChat.getId()), AI_HUB_CHAT, AI_HUB_VIEW_SCOPE);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiHubChat> fetchParticipantChat(String threadId, long userId) {
        return aiHubChatService.findNotDeletedByThreadId(threadId)
            .filter(aiHubChat -> isParticipant(aiHubChat, userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getParticipantChatIds(Collection<AiHubChat> aiHubChats, long userId) {
        Set<Long> participantChatIds = new HashSet<>();
        Set<Long> grantRequiringChatIds = new HashSet<>();

        for (AiHubChat aiHubChat : aiHubChats) {
            Long chatId = Objects.requireNonNull(aiHubChat.getId());

            if (aiHubChat.getUserId() == userId) {
                participantChatIds.add(chatId);
            } else if (isOpenForParticipants(aiHubChat)) {
                if (aiHubChat.getVisibility() == ResourceVisibility.WORKSPACE) {
                    participantChatIds.add(chatId);
                } else {
                    grantRequiringChatIds.add(chatId);
                }
            }
        }

        if (!grantRequiringChatIds.isEmpty()) {
            participantChatIds.addAll(
                resourceGrantService.filterGrantedResourceIds(AI_HUB_CHAT, userId, grantRequiringChatIds));
        }

        return participantChatIds;
    }

    @Override
    public void removeChatGrants(long chatId) {
        resourceGrantService.deleteGrants(AI_HUB_CHAT, chatId);
    }

    @Override
    public void removeWorkspaceUser(long workspaceId, long userId) {
        Set<Long> grantedChatIds = resourceGrantService.getGrantedResourceIds(AI_HUB_CHAT, userId);

        resourceGrantService.revokeUserGrants(
            AI_HUB_CHAT, userId, aiHubChatService.filterWorkspaceChatIds(workspaceId, grantedChatIds));

        List<Long> ownedChatIds = aiHubChatService.unshareUserChats(workspaceId, userId);

        for (Long ownedChatId : ownedChatIds) {
            resourceGrantService.deleteGrants(AI_HUB_CHAT, ownedChatId);
        }
    }

    private static boolean isOpenForParticipants(AiHubChat aiHubChat) {
        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        return !aiHubChatKind.isWebhookBridged()
            && aiHubChat.getParticipation() == AiHubChatParticipation.PARTICIPATE;
    }

    private boolean isParticipant(AiHubChat aiHubChat, long userId) {
        Set<Long> participantChatIds = getParticipantChatIds(List.of(aiHubChat), userId);

        return participantChatIds.contains(aiHubChat.getId());
    }
}
