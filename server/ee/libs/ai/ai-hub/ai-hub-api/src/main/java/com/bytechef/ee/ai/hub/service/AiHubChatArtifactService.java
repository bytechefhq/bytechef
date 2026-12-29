/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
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
        String threadId, long userId, AiHubChatArtifactType aiHubChatArtifactType,
        AiHubChatArtifactAction aiHubChatArtifactAction, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata);

    void recordThreadReference(
        String threadId, long userId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName);

    AiHubChatArtifact recordReference(
        long chatId, long workspaceId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName, @Nullable Map<String, Object> metadata);

    void delete(long artifactId, long workspaceId);

    List<AiHubChatArtifact> listByChat(long chatId, long workspaceId);

    void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, AiHubChatArtifactAction aiHubChatArtifactAction,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName);
}
