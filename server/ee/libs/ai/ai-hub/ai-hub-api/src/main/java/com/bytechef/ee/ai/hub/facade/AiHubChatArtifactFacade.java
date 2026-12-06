/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactKind;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatArtifactFacade {

    void deleteReferencedArtifact(long workspaceId, long artifactId);

    AiHubChatArtifact recordReferencedArtifact(
        long workspaceId, long chatId, AiHubChatArtifactKind aiHubChatArtifactKind, String artifactId,
        String artifactName,
        Map<String, Object> metadata);
}
