/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.dto.AiHubChatUserDTO;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatSharingFacade {

    List<AiHubChatUserDTO> getChatGrants(long workspaceId, long chatId);

    List<AiHubChatUserDTO> getChatUsers(Collection<Long> userIds);

    Set<Long> getParticipantChatIds(Collection<AiHubChat> aiHubChats);

    List<AiHubChat> getSharedChats(long workspaceId, int environment);

    AiHubChat grantChatAccess(long workspaceId, long chatId, long userId);

    AiHubChat revokeChatAccess(long workspaceId, long chatId, long userId);

    AiHubChat setChatVisibility(
        long workspaceId, long chatId, ResourceVisibility visibility, AiHubChatParticipation participation);
}
