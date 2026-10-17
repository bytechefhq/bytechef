/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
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
        String threadId, long userId, String kind,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata);

    AiHubChatArtifact recordReference(
        long chatId, long workspaceId, String kind, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata);

    void deleteReference(long artifactId, long workspaceId);

    List<AiHubChatArtifact> listByChat(long chatId, long workspaceId);

    void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, String kind,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName);
}
