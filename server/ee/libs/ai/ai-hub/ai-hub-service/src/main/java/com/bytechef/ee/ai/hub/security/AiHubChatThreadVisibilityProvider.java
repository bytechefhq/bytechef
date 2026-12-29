/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.automation.configuration.security.ResourceVisibilityProvider;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver.VisibilityRecord;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.Serializable;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatThreadVisibilityProvider implements ResourceVisibilityProvider {

    private final AiHubChatService aiHubChatService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AiHubChatThreadVisibilityProvider(AiHubChatService aiHubChatService, UserService userService) {
        this.aiHubChatService = aiHubChatService;
        this.userService = userService;
    }

    @Override
    public String resourceType() {
        return "AiHubChatThread";
    }

    @Override
    public Optional<VisibilityRecord> fetchVisibility(long id) {
        return Optional.empty();
    }

    @Override
    public Optional<VisibilityRecord> fetchVisibility(Serializable id) {
        if (!(id instanceof String threadId)) {
            return Optional.empty();
        }

        return aiHubChatService.findByThreadId(threadId)
            .flatMap(aiHubChat -> AiHubChatVisibilityProvider.toVisibilityRecord(aiHubChat, userService));
    }

    @Override
    public String visibilityResourceType() {
        return "AiHubChat";
    }
}
