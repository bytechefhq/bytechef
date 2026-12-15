/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.service.AiHubDisabledToolService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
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
public class AiHubDisabledToolFacadeImpl implements AiHubDisabledToolFacade {

    private final AiHubDisabledToolService aiHubDisabledToolService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public AiHubDisabledToolFacadeImpl(AiHubDisabledToolService aiHubDisabledToolService, UserService userService) {
        this.aiHubDisabledToolService = aiHubDisabledToolService;
        this.userService = userService;
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public List<AiHubDisabledTool> getDisabledTools(long workspaceId, @Nullable String threadId) {
        return aiHubDisabledToolService.getDisabledTools(currentUserId(), workspaceId, threadId);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'AI_HUB_VIEW') and isPlatformUser()")
    public void updateEnabled(
        long workspaceId, @Nullable String threadId, String componentName, @Nullable String toolName,
        boolean enabled) {

        if (StringUtils.isBlank(componentName)) {
            throw new IllegalArgumentException("componentName is required");
        }

        if (threadId != null && StringUtils.isBlank(threadId)) {
            throw new IllegalArgumentException("threadId must not be blank");
        }

        aiHubDisabledToolService.updateEnabled(
            currentUserId(), workspaceId, threadId, componentName, StringUtils.trimToNull(toolName), enabled);
    }

    private long currentUserId() {
        User user = userService.getCurrentUser();

        return Objects.requireNonNull(user.getId());
    }
}
