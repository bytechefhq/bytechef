/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.event.AiHubChatDeletedEvent;
import com.bytechef.ee.ai.hub.repository.AiHubDisabledToolRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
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
public class AiHubDisabledToolServiceImpl implements AiHubDisabledToolService {

    private final AiHubDisabledToolRepository aiHubDisabledToolRepository;

    @SuppressFBWarnings("EI")
    public AiHubDisabledToolServiceImpl(AiHubDisabledToolRepository aiHubDisabledToolRepository) {
        this.aiHubDisabledToolRepository = aiHubDisabledToolRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubDisabledTool> getDisabledTools(long userId, long workspaceId, @Nullable String threadId) {
        return aiHubDisabledToolRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId, threadId);
    }

    @Override
    public void updateEnabled(
        long userId, long workspaceId, @Nullable String threadId, String componentName, @Nullable String toolName,
        boolean enabled) {

        if (enabled) {
            aiHubDisabledToolRepository.deleteByTool(userId, workspaceId, threadId, componentName, toolName);
        } else {
            aiHubDisabledToolRepository.insertIfAbsent(userId, workspaceId, threadId, componentName, toolName);
        }
    }

    @EventListener
    public void onAiHubChatDeleted(AiHubChatDeletedEvent aiHubChatDeletedEvent) {
        aiHubDisabledToolRepository.deleteByThreadId(aiHubChatDeletedEvent.threadId());
    }
}
