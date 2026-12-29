/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.listener;

import com.bytechef.automation.configuration.event.WorkspaceUserRemovedEvent;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.service.AiHubChatAccessService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatGrantCleanupListener {

    private final AiHubChatAccessService aiHubChatAccessService;

    @SuppressFBWarnings("EI")
    public AiHubChatGrantCleanupListener(AiHubChatAccessService aiHubChatAccessService) {
        this.aiHubChatAccessService = aiHubChatAccessService;
    }

    @EventListener
    public void onChatDeleted(AiHubChatDeletedEvent aiHubChatDeletedEvent) {
        aiHubChatAccessService.removeChatGrants(aiHubChatDeletedEvent.chatId());
    }

    @EventListener
    public void onWorkspaceUserRemoved(WorkspaceUserRemovedEvent workspaceUserRemovedEvent) {
        aiHubChatAccessService.removeWorkspaceUser(
            workspaceUserRemovedEvent.workspaceId(), workspaceUserRemovedEvent.userId());
    }
}
