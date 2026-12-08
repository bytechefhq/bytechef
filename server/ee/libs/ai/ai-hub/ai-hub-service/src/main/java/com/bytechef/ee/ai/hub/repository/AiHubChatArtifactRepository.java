/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.repository.CrudRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatArtifactRepository
    extends CrudRepository<AiHubChatArtifact, Long> {

    List<AiHubChatArtifact> findByChatIdOrderByCreatedAtDesc(long chatId, Limit limit);

    Optional<AiHubChatArtifact> findFirstByChatIdAndTypeAndArtifactId(long chatId, int type, String artifactId);
}
