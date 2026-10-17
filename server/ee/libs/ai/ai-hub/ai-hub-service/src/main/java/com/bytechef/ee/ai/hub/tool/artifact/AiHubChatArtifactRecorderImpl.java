/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubChatArtifactRecorderImpl implements ToolArtifactRecorder {

    private static final Logger log = LoggerFactory.getLogger(AiHubChatArtifactRecorderImpl.class);

    private final AiHubChatArtifactService chatArtifactService;
    private final AiHubChatService chatService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatArtifactRecorderImpl(
        AiHubChatArtifactService chatArtifactService, AiHubChatService chatService) {

        this.chatArtifactService = chatArtifactService;
        this.chatService = chatService;
    }

    @Override
    public void record(
        String threadId, Long userId, String artifactKind, String artifactId, String artifactName) {

        record(threadId, userId, artifactKind, artifactId, artifactName, null);
    }

    @Override
    public void record(
        String threadId, Long userId, String artifactKind, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata) {

        if (userId == null) {
            log.warn(
                "ToolArtifactRecorder.record called without a bound userId; skipping artifact record" +
                    " (threadId={}, kind={}, artifactId={}, artifactName={}). The mutation has already committed; " +
                    "ensure the tool context carries a threadId before invoking the tool.",
                threadId, artifactKind, artifactId, artifactName);

            return;
        }

        chatArtifactService.record(threadId, userId, artifactKind, artifactId, artifactName, metadata);
    }

    @Override
    public void recordWorkflowReference(
        String threadId, @Nullable Long userId, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        chatArtifactService.recordWorkflowArtifact(
            threadId, userId, AiHubChatArtifactKinds.WORKFLOW_REFERENCED, workflowId, projectId, projectWorkflowId,
            workflowName);
    }

    @Override
    public void recordReference(
        String threadId, @Nullable Long userId, String artifactKind, String artifactId, String artifactName) {

        if (userId == null) {
            return;
        }

        Optional<AiHubChat> chatOptional = chatService.findByThreadIdAndUserId(threadId, userId);

        chatOptional.ifPresent(chat -> chatArtifactService.recordReference(
            chat.getId(), Objects.requireNonNull(chat.getWorkspaceId()), artifactKind, artifactId, artifactName,
            null));
    }
}
