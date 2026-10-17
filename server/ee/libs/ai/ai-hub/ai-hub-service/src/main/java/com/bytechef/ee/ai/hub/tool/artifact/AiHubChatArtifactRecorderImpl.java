/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactKind;
import com.bytechef.ee.ai.hub.service.AiHubChatArtifactService;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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

        aiHubChatArtifactService.record(
            threadId, userId, AiHubChatArtifactKind.valueOf(artifactKind), artifactId, artifactName, metadata);
    }

    @Override
    public void recordWorkflowArtifact(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null || invocationContext.conversationId() == null) {
            return;
        }

        AiHubChatArtifactKind aiHubChatArtifactKind = created
            ? AiHubChatArtifactKind.WORKFLOW_CREATED : AiHubChatArtifactKind.WORKFLOW_UPDATED;

        try {
            aiHubChatArtifactService.recordWorkflowArtifact(
                invocationContext.conversationId(), invocationContext.userId(), aiHubChatArtifactKind, workflowId,
                projectId,
                projectWorkflowId, workflowName);
        } catch (RuntimeException exception) {
            log.warn("Failed to record workflow artifact (workflowId={})", workflowId, exception);
        }
    }

    @Override
    public void recordWorkflowReference(
        String threadId, @Nullable Long userId, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {

        aiHubChatArtifactService.recordWorkflowArtifact(
            threadId, userId, AiHubChatArtifactKind.WORKFLOW_REFERENCED, workflowId, projectId, projectWorkflowId,
            workflowName);
    }

    @Override
    public void recordReference(
        String threadId, @Nullable Long userId, String artifactKind, String artifactId, String artifactName) {

        if (userId == null) {
            return;
        }

        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadIdAndUserId(threadId, userId);

        chatOptional.ifPresent(chat -> aiHubChatArtifactService.recordReference(
            chat.getId(), Objects.requireNonNull(chat.getWorkspaceId()), AiHubChatArtifactKind.valueOf(artifactKind),
            artifactId, artifactName,
            null));
    }
}
