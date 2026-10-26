/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.tool.artifact.AiHubChatArtifactKinds;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnAiHub
@Transactional
public class AiHubChatArtifactServiceImpl implements AiHubChatArtifactService {

    private static final int LIST_LIMIT = 100;

    private static final Logger log = LoggerFactory.getLogger(AiHubChatArtifactServiceImpl.class);

    private final AiHubChatArtifactRepository chatArtifactRepository;
    private final AiHubChatService chatService;
    private final Clock clock;
    private final JsonMapper jsonMapper;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatArtifactServiceImpl(
        AiHubChatArtifactRepository chatArtifactRepository, AiHubChatService chatService, JsonMapper jsonMapper,
        ProjectWorkflowService projectWorkflowService) {

        this.chatArtifactRepository = chatArtifactRepository;
        this.chatService = chatService;
        this.clock = Clock.systemUTC();
        this.jsonMapper = jsonMapper;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void record(
        String threadId, long userId, String kind,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata) {

        AiHubChatArtifactKinds.requireKnown(kind);

        Optional<AiHubChat> chatOptional = chatService.findByThreadIdAndUserId(threadId, userId);

        if (chatOptional.isEmpty()) {
            log.warn(
                "No chat found for threadId={} userId={} kind={} artifactId={} artifactName={}; " +
                    "DROPPING artifact record. The underlying mutation has already committed; the user will not " +
                    "see an undo entry for it.",
                threadId, userId, kind, artifactId, artifactName);

            return;
        }

        AiHubChat chat = chatOptional.get();

        chatArtifactRepository.save(newArtifact(chat.getId(), kind, artifactId, artifactName, metadata));
    }

    @Override
    public void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, String kind,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName) {

        if (userId == null) {
            log.warn(
                "recordWorkflowArtifact called without a bound userId; skipping (threadId={}, workflowId={}). "
                    + "The persist has already committed; the user will not see an artifact for it.",
                threadId, workflowId);

            return;
        }

        Optional<AiHubChat> chatOptional = chatService.findByThreadIdAndUserId(threadId, userId);

        if (chatOptional.isEmpty()) {
            log.warn(
                "No chat found for threadId={} userId={}; DROPPING workflow artifact (workflowId={}, name={}).",
                threadId, userId, workflowId, workflowName);

            return;
        }

        AiHubChat chat = chatOptional.get();

        Map<String, Object> metadata = new HashMap<>();

        metadata.put("projectId", String.valueOf(projectId));

        if (projectWorkflowId != null) {
            metadata.put("projectWorkflowId", projectWorkflowId);
        }

        Optional<AiHubChatArtifact> existingOptional =
            chatArtifactRepository.findFirstByChatIdAndArtifactIdAndKindIn(
                chat.getId(), workflowId, AiHubChatArtifactKinds.WORKFLOW_KINDS);

        AiHubChatArtifact artifact;

        if (existingOptional.isPresent()) {
            artifact = existingOptional.get();

            artifact.setArtifactName(workflowName);
            artifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        } else {
            artifact = newArtifact(chat.getId(), kind, workflowId, workflowName, metadata);
        }

        chatArtifactRepository.save(artifact);
    }

    @Override
    public AiHubChatArtifact recordReference(
        long chatId, long workspaceId, String kind, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata) {

        AiHubChatArtifactKinds.requireKnown(kind);

        chatService.getChat(chatId, workspaceId);

        Optional<AiHubChatArtifact> existing = chatArtifactRepository.findFirstByChatIdAndArtifactIdAndKindIn(
            chatId, artifactId, AiHubChatArtifactKinds.sameArtifactKinds(kind));

        if (existing.isPresent()) {
            return existing.get();
        }

        return chatArtifactRepository.save(newArtifact(chatId, kind, artifactId, artifactName, metadata));
    }

    @Override
    public void deleteReference(long artifactId, long workspaceId) {
        Optional<AiHubChatArtifact> artifactOptional = chatArtifactRepository.findById(artifactId);

        if (artifactOptional.isEmpty()) {
            return;
        }

        AiHubChatArtifact artifact = artifactOptional.get();

        chatService.getChat(artifact.getChatId(), workspaceId);

        String kind = artifact.getKind();

        if (!AiHubChatArtifactKinds.isRemovableReference(kind)) {
            throw new IllegalArgumentException(
                "Only removable reference artifacts can be deleted via this surface; got kind=" + kind);
        }

        chatArtifactRepository.deleteById(artifactId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChatArtifact> listByChat(long chatId, long workspaceId) {
        chatService.getChat(chatId, workspaceId);

        List<AiHubChatArtifact> artifacts = chatArtifactRepository.findByChatIdOrderByCreatedAtDesc(
            chatId, Limit.of(LIST_LIMIT));

        return withoutDeletedWorkflows(artifacts);
    }

    private AiHubChatArtifact newArtifact(
        long chatId, String kind, String artifactId, String artifactName, @Nullable Map<String, Object> metadata) {

        AiHubChatArtifact artifact = new AiHubChatArtifact();

        artifact.setChatId(chatId);
        artifact.setKind(kind);
        artifact.setArtifactId(artifactId);
        artifact.setArtifactName(artifactName);
        artifact.setCreatedAt(LocalDateTime.now(clock));

        if (metadata != null && !metadata.isEmpty()) {
            artifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        }

        return artifact;
    }

    private List<AiHubChatArtifact> withoutDeletedWorkflows(List<AiHubChatArtifact> artifacts) {
        List<String> workflowIds = artifacts.stream()
            .filter(AiHubChatArtifactServiceImpl::isWorkflowArtifact)
            .map(AiHubChatArtifact::getArtifactId)
            .distinct()
            .toList();

        if (workflowIds.isEmpty()) {
            return artifacts;
        }

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getWorkflowProjectWorkflows(workflowIds);

        Set<String> existingWorkflowIds = projectWorkflows.stream()
            .map(ProjectWorkflow::getWorkflowId)
            .collect(Collectors.toSet());

        return artifacts.stream()
            .filter(artifact -> !isWorkflowArtifact(artifact) || existingWorkflowIds.contains(artifact.getArtifactId()))
            .toList();
    }

    private static boolean isWorkflowArtifact(AiHubChatArtifact artifact) {
        String kind = artifact.getKind();

        return kind != null && AiHubChatArtifactKinds.WORKFLOW_KINDS.contains(kind);
    }
}
