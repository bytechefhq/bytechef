/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactKind;
import com.bytechef.ee.ai.hub.facade.AiHubChatArtifactFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnAiHub
public class AiHubChatArtifactGraphQlController {

    private static final Logger log = LoggerFactory.getLogger(AiHubChatArtifactGraphQlController.class);

    private final AiHubChatArtifactFacade aiHubChatArtifactFacade;
    private final JsonMapper jsonMapper;

    @SuppressFBWarnings("EI")
    public AiHubChatArtifactGraphQlController(AiHubChatArtifactFacade aiHubChatArtifactFacade, JsonMapper jsonMapper) {
        this.aiHubChatArtifactFacade = aiHubChatArtifactFacade;
        this.jsonMapper = jsonMapper;
    }

    @MutationMapping
    public AiHubChatArtifact recordReferencedAiHubChatArtifact(
        @Argument RecordReferencedAiHubChatArtifactInput input) {

        return aiHubChatArtifactFacade.recordReferencedArtifact(
            input.workspaceId(), input.chatId(), input.kind(), input.artifactId(), input.artifactName(),
            parseMetadataJson(input.metadataJson()));
    }

    @MutationMapping
    public boolean deleteAiHubChatArtifact(@Argument DeleteAiHubChatArtifactInput input) {
        aiHubChatArtifactFacade.deleteReferencedArtifact(input.workspaceId(), input.artifactId());

        return true;
    }

    @SchemaMapping(typeName = "AiHubChatArtifact", field = "createdAt")
    public @Nullable Long createdAt(AiHubChatArtifact aiHubChatArtifact) {
        LocalDateTime createdAt = aiHubChatArtifact.getCreatedAt();

        if (createdAt == null) {
            return null;
        }

        Instant createdAtInstant = createdAt.toInstant(ZoneOffset.UTC);

        return createdAtInstant.toEpochMilli();
    }

    private Map<String, Object> parseMetadataJson(@Nullable String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return Map.of();
        }

        try {
            return jsonMapper.readValue(metadataJson, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException jacksonException) {
            log.warn("Failed to parse metadataJson on recordReferencedAiHubChatArtifact; ignoring", jacksonException);

            return Map.of();
        }
    }

    public record RecordReferencedAiHubChatArtifactInput(
        long workspaceId, long chatId, AiHubChatArtifactKind kind, String artifactId, String artifactName,
        @Nullable String metadataJson) {
    }

    public record DeleteAiHubChatArtifactInput(long workspaceId, long artifactId) {
    }
}
