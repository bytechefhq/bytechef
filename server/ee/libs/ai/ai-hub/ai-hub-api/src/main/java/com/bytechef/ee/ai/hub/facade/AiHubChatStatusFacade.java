/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceState;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import java.util.Collection;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatStatusFacade {

    List<AiHubChatStatusDTO> getChatStatuses(Collection<String> threadIds);

    boolean updatePresence(String threadId, String clientId, AiHubChatPresenceState presenceState);
}
