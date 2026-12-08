/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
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

    private final AiHubChatArtifactService aiHubChatArtifactService;
    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatArtifactRecorderImpl(
        AiHubChatArtifactService aiHubChatArtifactService, AiHubChatService aiHubChatService) {

        this.aiHubChatArtifactService = aiHubChatArtifactService;
        this.aiHubChatService = aiHubChatService;
    }

    @Override
    public void record(
        String threadId, @Nullable Long userId, String artifactType, ToolArtifactAction action, String artifactId,
        String artifactName) {

        record(threadId, userId, artifactType, action, artifactId, artifactName, null);
    }

    @Override
    public void record(
        String threadId, @Nullable Long userId, String artifactType, ToolArtifactAction action, String artifactId,
        String artifactName, @Nullable Map<String, Object> metadata) {

        AiHubChatArtifactType aiHubChatArtifactType = toArtifactType(artifactType, threadId, artifactId);

        if (aiHubChatArtifactType == null) {
            return;
        }

        AiHubChatArtifactAction aiHubChatArtifactAction = AiHubChatArtifactAction.valueOf(action.name());

        recordSafely(
            threadId, userId, aiHubChatArtifactType, artifactId, artifactName,
            boundUserId -> aiHubChatArtifactService.record(
                threadId, boundUserId, aiHubChatArtifactType, aiHubChatArtifactAction, artifactId, artifactName,
                metadata));
    }

    @Override
    public void recordReference(
        String threadId, @Nullable Long userId, String artifactType, String artifactId, String artifactName) {

        AiHubChatArtifactType aiHubChatArtifactType = toArtifactType(artifactType, threadId, artifactId);

        if (aiHubChatArtifactType == null) {
            return;
        }

        recordSafely(threadId, userId, aiHubChatArtifactType, artifactId, artifactName, boundUserId -> {
            Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadIdAndUserId(threadId, boundUserId);

            chatOptional.ifPresent(chat -> aiHubChatArtifactService.recordReference(
                chat.getId(), Objects.requireNonNull(chat.getWorkspaceId()), aiHubChatArtifactType, artifactId,
                artifactName, null));
        });
    }

    @Override
    public void recordWorkflowArtifact(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return;
        }

        String threadId = invocationContext.conversationId();

        if (threadId == null) {
            return;
        }

        AiHubChatArtifactAction aiHubChatArtifactAction =
            created ? AiHubChatArtifactAction.CREATED : AiHubChatArtifactAction.UPDATED;

        recordWorkflow(
            threadId, invocationContext.userId(), aiHubChatArtifactAction, workflowId, projectId, projectWorkflowId,
            workflowName);
    }

    @Override
    public void recordWorkflowReference(
        String threadId, @Nullable Long userId, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        recordWorkflow(
            threadId, userId, AiHubChatArtifactAction.REFERENCED, workflowId, projectId, projectWorkflowId,
            workflowName);
    }

    private void recordWorkflow(
        String threadId, @Nullable Long userId, AiHubChatArtifactAction aiHubChatArtifactAction, String workflowId,
        long projectId, @Nullable Long projectWorkflowId, String workflowName) {

        recordSafely(
            threadId, userId, AiHubChatArtifactType.WORKFLOW, workflowId, workflowName,
            boundUserId -> aiHubChatArtifactService.recordWorkflowArtifact(
                threadId, boundUserId, aiHubChatArtifactAction, workflowId, projectId, projectWorkflowId,
                workflowName));
    }

    private static void recordSafely(
        String threadId, @Nullable Long userId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName, LongConsumer recording) {

        if (userId == null) {
            log.warn(
                "Skipping the {} artifact {} ({}) of threadId={}: the tool context carries no user",
                aiHubChatArtifactType, artifactId, artifactName, threadId);

            return;
        }

        try {
            recording.accept(userId);
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to record the {} artifact {} ({}) of threadId={}", aiHubChatArtifactType, artifactId,
                artifactName, threadId, exception);
        }
    }

    private static @Nullable AiHubChatArtifactType toArtifactType(
        String artifactType, String threadId, String artifactId) {

        try {
            return AiHubChatArtifactType.valueOf(artifactType);
        } catch (IllegalArgumentException exception) {
            log.debug(
                "Skipping the artifact {} of threadId={}: the AI Hub does not track the type {}", artifactId, threadId,
                artifactType);

            return null;
        }
    }
}
