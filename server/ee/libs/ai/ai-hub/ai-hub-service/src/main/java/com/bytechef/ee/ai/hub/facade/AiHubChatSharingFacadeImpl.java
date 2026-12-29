/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.audit.AiHubAuditEvents;
import com.bytechef.ee.ai.hub.audit.AiHubAuditMapper;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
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
public class AiHubChatSharingFacadeImpl implements AiHubChatSharingFacade {

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatService aiHubChatService;
    private final ResourceGrantService resourceGrantService;
    private final ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry;
    private final UserService userService;
    private final WorkspaceUserService workspaceUserService;

    @SuppressFBWarnings("EI")
    public AiHubChatSharingFacadeImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatService aiHubChatService,
        ResourceGrantService resourceGrantService, ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry,
        UserService userService, WorkspaceUserService workspaceUserService) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatService = aiHubChatService;
        this.resourceGrantService = resourceGrantService;
        this.resourceVisibilityPolicyRegistry = resourceVisibilityPolicyRegistry;
        this.userService = userService;
        this.workspaceUserService = workspaceUserService;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public List<AiHubChatUserDTO> getChatGrants(long workspaceId, long chatId) {
        getOwnChat(workspaceId, chatId);

        return toChatUsers(resourceGrantService.getGrantedUserIds(AiHubChatAccessService.AI_HUB_CHAT, chatId));
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("isPlatformUser()")
    public List<AiHubChatUserDTO> getChatUsers(Collection<Long> userIds) {
        return toChatUsers(userIds);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("isPlatformUser()")
    public Set<Long> getParticipantChatIds(Collection<AiHubChat> aiHubChats) {
        return aiHubChatAccessService.getParticipantChatIds(aiHubChats, currentUserId());
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public List<AiHubChat> getSharedChats(long workspaceId, int environment) {
        long currentUserId = currentUserId();

        return aiHubChatService.getSharedChats(
            workspaceId, currentUserId, environment,
            resourceGrantService.getGrantedResourceIds(AiHubChatAccessService.AI_HUB_CHAT, currentUserId));
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_ACCESS_GRANTED, data = {
        @AuditData(key = "chatId", value = "#chatId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "targetUserId", value = "#userId")
    })
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public AiHubChat grantChatAccess(long workspaceId, long chatId, long userId) {
        AiHubChat aiHubChat = getOwnChat(workspaceId, chatId);

        requireShareable(aiHubChat);

        if (userId == aiHubChat.getUserId() || !workspaceUserService.isWorkspaceMember(userId, workspaceId)) {
            throw new ConfigurationException(
                "User id=%s cannot be given access to chat id=%s".formatted(userId, chatId),
                AiHubChatErrorType.INVALID_GRANTEE);
        }

        resourceGrantService.grant(AiHubChatAccessService.AI_HUB_CHAT, chatId, userId);

        return aiHubChat;
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_ACCESS_REVOKED, data = {
        @AuditData(key = "chatId", value = "#chatId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "targetUserId", value = "#userId")
    })
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public AiHubChat revokeChatAccess(long workspaceId, long chatId, long userId) {
        AiHubChat aiHubChat = getOwnChat(workspaceId, chatId);

        resourceGrantService.revoke(AiHubChatAccessService.AI_HUB_CHAT, chatId, userId);

        return aiHubChat;
    }

    @Override
    @Audited(event = AiHubAuditEvents.AI_HUB_CHAT_VISIBILITY_CHANGED, mapper = AiHubAuditMapper.class, data = {
        @AuditData(key = "chatId", value = "#chatId"),
        @AuditData(key = "workspaceId", value = "#workspaceId"),
        @AuditData(key = "toVisibility", value = "#visibility"),
        @AuditData(key = "participation", value = "#participation")
    })
    @PreAuthorize("hasPermission(#chatId, 'AiHubChat', 'AI_HUB_VIEW') and isResourceOwner(#chatId, 'AiHubChat')")
    public AiHubChat setChatVisibility(
        long workspaceId, long chatId, ResourceVisibility visibility, AiHubChatParticipation participation) {

        AiHubChat aiHubChat = getOwnChat(workspaceId, chatId);

        requireShareable(aiHubChat);

        if (!resourceVisibilityPolicyRegistry.supports(AiHubChatAccessService.AI_HUB_CHAT, visibility)) {
            throw new ConfigurationException(
                "AiHubChat does not support %s visibility".formatted(visibility),
                AiHubChatErrorType.UNSUPPORTED_VISIBILITY);
        }

        if (visibility == ResourceVisibility.PRIVATE && aiHubChat.getVisibility() != ResourceVisibility.PRIVATE) {
            aiHubChatAccessService.removeChatGrants(chatId);
        }

        return aiHubChatService.updateSharing(chatId, workspaceId, visibility, participation);
    }

    private long currentUserId() {
        User user = userService.getCurrentUser();

        return Objects.requireNonNull(user.getId());
    }

    private AiHubChat getOwnChat(long workspaceId, long chatId) {
        AiHubChat aiHubChat = aiHubChatService.getChat(chatId, workspaceId);

        if (aiHubChat.getUserId() != currentUserId()) {
            throw new AccessDeniedException("Only the owner of a chat can share it");
        }

        return aiHubChat;
    }

    private static void requireShareable(AiHubChat aiHubChat) {
        AiHubChatKind aiHubChatKind = aiHubChat.getKind();

        if (aiHubChatKind.isWebhookBridged()) {
            throw new ConfigurationException(
                "Workflow chat id=%s cannot be shared".formatted(aiHubChat.getId()),
                AiHubChatErrorType.CHAT_NOT_SHAREABLE);
        }
    }

    private List<AiHubChatUserDTO> toChatUsers(Collection<Long> userIds) {
        return userIds.stream()
            .distinct()
            .map(userService::fetchUser)
            .flatMap(Optional::stream)
            .map(AiHubChatSharingFacadeImpl::toChatUser)
            .toList();
    }

    private static AiHubChatUserDTO toChatUser(User user) {
        String fullName = StringUtils.trimToEmpty(
            StringUtils.defaultString(user.getFirstName()) + " " + StringUtils.defaultString(user.getLastName()));

        return new AiHubChatUserDTO(
            Objects.requireNonNull(user.getId()), fullName.isEmpty() ? user.getLogin() : fullName);
    }
}
