/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.ee.ai.hub.facade.AiHubChatSharingFacade;
import com.bytechef.ee.ai.hub.service.AiHubChatService.AiHubChatMessage;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnAiHub
public class AiHubChatSharingGraphQlController {

    private final AiHubChatSharingFacade aiHubChatSharingFacade;

    @SuppressFBWarnings("EI")
    public AiHubChatSharingGraphQlController(AiHubChatSharingFacade aiHubChatSharingFacade) {
        this.aiHubChatSharingFacade = aiHubChatSharingFacade;
    }

    @QueryMapping
    public List<AiHubChatUserDTO> aiHubChatGrants(@Argument long workspaceId, @Argument long chatId) {
        return aiHubChatSharingFacade.getChatGrants(workspaceId, chatId);
    }

    @QueryMapping
    public List<AiHubChat> aiHubSharedChats(@Argument long workspaceId, @Argument int environment) {
        return aiHubChatSharingFacade.getSharedChats(workspaceId, environment);
    }

    @MutationMapping
    public AiHubChat grantAiHubChatAccess(
        @Argument long workspaceId, @Argument long chatId, @Argument long userId) {

        return aiHubChatSharingFacade.grantChatAccess(workspaceId, chatId, userId);
    }

    @MutationMapping
    public AiHubChat revokeAiHubChatAccess(
        @Argument long workspaceId, @Argument long chatId, @Argument long userId) {

        return aiHubChatSharingFacade.revokeChatAccess(workspaceId, chatId, userId);
    }

    @MutationMapping
    public AiHubChat setAiHubChatVisibility(
        @Argument long workspaceId, @Argument long chatId, @Argument ResourceVisibility visibility,
        @Argument AiHubChatParticipation participation) {

        return aiHubChatSharingFacade.setChatVisibility(workspaceId, chatId, visibility, participation);
    }

    @BatchMapping(typeName = "AiHubChat", field = "canParticipate")
    public List<Boolean> chatCanParticipate(List<AiHubChat> aiHubChats) {
        Set<Long> participantChatIds = aiHubChatSharingFacade.getParticipantChatIds(aiHubChats);

        return aiHubChats.stream()
            .map(aiHubChat -> participantChatIds.contains(aiHubChat.getId()))
            .toList();
    }

    @BatchMapping(typeName = "AiHubChat", field = "owner")
    public Map<AiHubChat, AiHubChatUserDTO> chatOwner(List<AiHubChat> aiHubChats) {
        return getChatUsers(aiHubChats, AiHubChat::getUserId);
    }

    @BatchMapping(typeName = "AiHubChatMessage", field = "author")
    public Map<AiHubChatMessage, AiHubChatUserDTO> messageAuthor(List<AiHubChatMessage> aiHubChatMessages) {
        return getChatUsers(aiHubChatMessages, AiHubChatMessage::authorUserId);
    }

    private <T> Map<T, AiHubChatUserDTO> getChatUsers(List<T> sources, Function<T, @Nullable Long> userIdFunction) {
        Set<Long> userIds = sources.stream()
            .map(userIdFunction)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        Map<Long, AiHubChatUserDTO> chatUserMap = aiHubChatSharingFacade.getChatUsers(userIds)
            .stream()
            .collect(Collectors.toMap(AiHubChatUserDTO::id, Function.identity()));

        Map<T, AiHubChatUserDTO> sourceChatUserMap = new HashMap<>();

        for (T source : sources) {
            Long userId = userIdFunction.apply(source);
            AiHubChatUserDTO aiHubChatUserDTO = userId == null ? null : chatUserMap.get(userId);

            if (aiHubChatUserDTO != null) {
                sourceChatUserMap.put(source, aiHubChatUserDTO);
            }
        }

        return sourceChatUserMap;
    }
}
