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
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatVisibilityProvider implements ResourceVisibilityProvider {

    private final AiHubChatService aiHubChatService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AiHubChatVisibilityProvider(AiHubChatService aiHubChatService, UserService userService) {
        this.aiHubChatService = aiHubChatService;
        this.userService = userService;
    }

    @Override
    public String resourceType() {
        return "AiHubChat";
    }

    @Override
    public Optional<VisibilityRecord> fetchVisibility(long id) {
        return aiHubChatService.fetchChat(id)
            .flatMap(aiHubChat -> toVisibilityRecord(aiHubChat, userService));
    }

    static Optional<VisibilityRecord> toVisibilityRecord(AiHubChat aiHubChat, UserService userService) {
        return userService.fetchUser(aiHubChat.getUserId())
            .map(User::getLogin)
            .map(login -> new VisibilityRecord(
                Objects.requireNonNull(aiHubChat.getId()), aiHubChat.getVisibility(), login));
    }
}
