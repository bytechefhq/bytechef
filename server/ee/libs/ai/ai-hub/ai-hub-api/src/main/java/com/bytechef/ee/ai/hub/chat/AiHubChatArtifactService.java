/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.chat;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatArtifactService {

    void record(
        String threadId, long userId, AiHubChatArtifactKind kind,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata);

    AiHubChatArtifact recordReference(
        long chatId, long requesterWorkspaceId, long requesterUserId,
        AiHubChatArtifactKind kind,
        String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata);

    /**
     * Removes a previously-recorded {@code WORKFLOW_REFERENCED} or {@code AI_AGENT_REFERENCED} artifact. Idempotent:
     * returns silently when the row is already gone. Verifies the parent chat is viewable by the requester in
     * {@code requesterWorkspaceId}, same authorization shape as {@link #recordReference}.
     *
     * <p>
     * Throws {@link com.bytechef.ee.ai.hub.exception.NotFoundException} when the chat is not viewable and
     * {@link IllegalArgumentException} when the artifact is any other kind; agent-driven rows are immutable history and
     * must not be deleted through the user-facing surface.
     * </p>
     */
    void deleteReference(long artifactId, long requesterWorkspaceId, long requesterUserId);

    List<AiHubChatArtifact> listByChat(
        long chatId, long requesterWorkspaceId, long requesterUserId);

    long countByChat(long chatId);

    void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, AiHubChatArtifactKind kind,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName);

    @Nullable
    AiHubChatArtifact recordReferenceByThread(
        String threadId, @Nullable Long userId, AiHubChatArtifactKind kind, String artifactId,
        String artifactName);
}
