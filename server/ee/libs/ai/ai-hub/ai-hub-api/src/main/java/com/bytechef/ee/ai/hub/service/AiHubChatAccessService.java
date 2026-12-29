/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatAccessService {

    String AI_HUB_CHAT = "AiHubChat";

    String AI_HUB_CHAT_THREAD = "AiHubChatThread";

    boolean canParticipate(AiHubChat aiHubChat);

    boolean canView(AiHubChat aiHubChat);

    Optional<AiHubChat> fetchParticipantChat(String threadId, long userId);

    Set<Long> getParticipantChatIds(Collection<AiHubChat> aiHubChats, long userId);

    void removeChatGrants(long chatId);

    void removeWorkspaceUser(long workspaceId, long userId);
}
