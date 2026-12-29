/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.automation.configuration.service.CurrentUserResolver;
import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry;
import com.bytechef.ee.ai.hub.agent.AiHubChatPresenceRegistry.Presence;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.ActiveRun;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceDTO;
import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceState;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
public class AiHubChatStatusFacadeImpl implements AiHubChatStatusFacade {

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatPresenceRegistry aiHubChatPresenceRegistry;
    private final AiHubChatService aiHubChatService;
    private final AiHubChatSharingFacade aiHubChatSharingFacade;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final CurrentUserResolver currentUserResolver;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;

    @SuppressFBWarnings("EI")
    public AiHubChatStatusFacadeImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatPresenceRegistry aiHubChatPresenceRegistry,
        AiHubChatService aiHubChatService, AiHubChatSharingFacade aiHubChatSharingFacade,
        AiHubToolApprovalService aiHubToolApprovalService, CurrentUserResolver currentUserResolver,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatPresenceRegistry = aiHubChatPresenceRegistry;
        this.aiHubChatService = aiHubChatService;
        this.aiHubChatSharingFacade = aiHubChatSharingFacade;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.currentUserResolver = currentUserResolver;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
    }

    @Override
    @PreAuthorize("isPlatformUser()")
    public List<AiHubChatStatusDTO> getChatStatuses(Collection<String> threadIds) {
        return threadIds.stream()
            .distinct()
            .map(aiHubChatService::findNotDeletedByThreadId)
            .flatMap(Optional::stream)
            .filter(aiHubChatAccessService::canView)
            .map(this::toChatStatus)
            .toList();
    }

    @Override
    @PreAuthorize("isPlatformUser()")
    public boolean updatePresence(String threadId, String clientId, AiHubChatPresenceState presenceState) {
        OptionalLong currentUserId = currentUserResolver.fetchCurrentUserId();

        if (currentUserId.isEmpty()) {
            return false;
        }

        if (presenceState == AiHubChatPresenceState.LEFT) {
            aiHubChatPresenceRegistry.leave(threadId, currentUserId.getAsLong(), clientId);

            return true;
        }

        boolean visible = aiHubChatService.findNotDeletedByThreadId(threadId)
            .filter(aiHubChatAccessService::canView)
            .isPresent();

        if (visible) {
            aiHubChatPresenceRegistry.see(
                threadId, currentUserId.getAsLong(), clientId, presenceState == AiHubChatPresenceState.TYPING);
        }

        return visible;
    }

    private static List<AiHubChatPresenceDTO> toChatPresences(
        List<Presence> presences, Map<Long, String> userNames) {

        return presences.stream()
            .filter(presence -> userNames.containsKey(presence.userId()))
            .map(presence -> new AiHubChatPresenceDTO(
                presence.userId(), userNames.get(presence.userId()), presence.typing()))
            .toList();
    }

    private AiHubChatStatusDTO toChatStatus(AiHubChat aiHubChat) {
        String threadId = aiHubChat.getThreadId();

        ActiveRun activeRun = inFlightAiHubRunRegistry.fetchActiveRun(threadId)
            .orElse(null);

        Long activeRunUserId = activeRun == null ? null : activeRun.userId();

        List<Presence> otherPresences = getOtherPresences(threadId);

        Map<Long, String> userNames = getUserNames(otherPresences, activeRunUserId);

        return new AiHubChatStatusDTO(
            threadId, aiHubChatService.getEventVersion(threadId), activeRun == null ? null : activeRun.runId(),
            activeRunUserId, activeRunUserId == null ? null : userNames.get(activeRunUserId),
            aiHubToolApprovalService.hasPending(Objects.requireNonNull(aiHubChat.getId())),
            toChatPresences(otherPresences, userNames));
    }

    private List<Presence> getOtherPresences(String threadId) {
        long currentUserId = currentUserResolver.fetchCurrentUserId()
            .orElse(-1);

        return aiHubChatPresenceRegistry.getPresences(threadId)
            .stream()
            .filter(presence -> presence.userId() != currentUserId)
            .toList();
    }

    private Map<Long, String> getUserNames(List<Presence> presences, @Nullable Long activeRunUserId) {
        Set<Long> userIds = presences.stream()
            .map(Presence::userId)
            .collect(Collectors.toSet());

        if (activeRunUserId != null) {
            userIds.add(activeRunUserId);
        }

        if (userIds.isEmpty()) {
            return Map.of();
        }

        return aiHubChatSharingFacade.getChatUsers(userIds)
            .stream()
            .collect(Collectors.toMap(AiHubChatUserDTO::id, AiHubChatUserDTO::displayName));
    }
}
