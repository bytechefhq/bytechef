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
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactKind;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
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

    private final AiHubChatArtifactRepository aiHubChatArtifactRepository;
    private final AiHubChatService aiHubChatService;
    private final Clock clock;
    private final JsonMapper jsonMapper;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatArtifactServiceImpl(
        AiHubChatArtifactRepository aiHubChatArtifactRepository, AiHubChatService aiHubChatService,
        JsonMapper jsonMapper,
        ProjectWorkflowService projectWorkflowService) {

        this.aiHubChatArtifactRepository = aiHubChatArtifactRepository;
        this.aiHubChatService = aiHubChatService;
        this.clock = Clock.systemUTC();
        this.jsonMapper = jsonMapper;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void record(
        String threadId, long userId, AiHubChatArtifactKind aiHubChatArtifactKind,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata) {

        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadIdAndUserId(threadId, userId);

        if (chatOptional.isEmpty()) {
            log.warn(
                "No chat found for threadId={} userId={} kind={} artifactId={} artifactName={}; " +
                    "DROPPING artifact record. The underlying mutation has already committed; the user will not " +
                    "see an undo entry for it.",
                threadId, userId, aiHubChatArtifactKind, artifactId, artifactName);

            return;
        }

        AiHubChat aiHubChat = chatOptional.get();

        aiHubChatArtifactRepository
            .save(createArtifact(aiHubChat.getId(), aiHubChatArtifactKind, artifactId, artifactName, metadata));
    }

    @Override
    public void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, AiHubChatArtifactKind aiHubChatArtifactKind,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName) {

        if (userId == null) {
            log.warn(
                "recordWorkflowArtifact called without a bound userId; skipping (threadId={}, workflowId={}). "
                    + "The persist has already committed; the user will not see an artifact for it.",
                threadId, workflowId);

            return;
        }

        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadIdAndUserId(threadId, userId);

        if (chatOptional.isEmpty()) {
            log.warn(
                "No chat found for threadId={} userId={}; DROPPING workflow artifact (workflowId={}, name={}).",
                threadId, userId, workflowId, workflowName);

            return;
        }

        AiHubChat aiHubChat = chatOptional.get();

        Map<String, Object> metadata = new HashMap<>();

        metadata.put("projectId", String.valueOf(projectId));

        if (projectWorkflowId != null) {
            metadata.put("projectWorkflowId", projectWorkflowId);
        }

        Optional<AiHubChatArtifact> existingOptional =
            aiHubChatArtifactRepository.findFirstByChatIdAndArtifactIdAndKindIn(
                aiHubChat.getId(), workflowId, toOrdinals(AiHubChatArtifactKind.WORKFLOW_KINDS));

        AiHubChatArtifact aiHubChatArtifact;

        if (existingOptional.isPresent()) {
            aiHubChatArtifact = existingOptional.get();

            aiHubChatArtifact.setArtifactName(workflowName);
            aiHubChatArtifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        } else {
            aiHubChatArtifact =
                createArtifact(aiHubChat.getId(), aiHubChatArtifactKind, workflowId, workflowName, metadata);
        }

        aiHubChatArtifactRepository.save(aiHubChatArtifact);
    }

    @Override
    public AiHubChatArtifact recordReference(
        long chatId, long workspaceId, AiHubChatArtifactKind aiHubChatArtifactKind, String artifactId,
        String artifactName,
        @Nullable Map<String, Object> metadata) {

        aiHubChatService.getChat(chatId, workspaceId);

        Optional<AiHubChatArtifact> existing = aiHubChatArtifactRepository.findFirstByChatIdAndArtifactIdAndKindIn(
            chatId, artifactId, toOrdinals(AiHubChatArtifactKind.WORKFLOW_KINDS));

        if (existing.isPresent()) {
            return existing.get();
        }

        return aiHubChatArtifactRepository
            .save(createArtifact(chatId, aiHubChatArtifactKind, artifactId, artifactName, metadata));
    }

    @Override
    public void deleteReference(long artifactId, long workspaceId) {
        Optional<AiHubChatArtifact> artifactOptional = aiHubChatArtifactRepository.findById(artifactId);

        if (artifactOptional.isEmpty()) {
            return;
        }

        AiHubChatArtifact aiHubChatArtifact = artifactOptional.get();

        aiHubChatService.getChat(aiHubChatArtifact.getChatId(), workspaceId);

        AiHubChatArtifactKind aiHubChatArtifactKind = aiHubChatArtifact.getKind();

        if (!aiHubChatArtifactKind.isRemovableReference()) {
            throw new IllegalArgumentException(
                "Only removable reference artifacts can be deleted via this surface; got kind="
                    + aiHubChatArtifactKind);
        }

        aiHubChatArtifactRepository.deleteById(artifactId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChatArtifact> listByChat(long chatId, long workspaceId) {
        aiHubChatService.getChat(chatId, workspaceId);

        List<AiHubChatArtifact> artifacts = aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(
            chatId, Limit.of(LIST_LIMIT));

        return withoutDeletedWorkflows(artifacts);
    }

    private AiHubChatArtifact createArtifact(
        long chatId, AiHubChatArtifactKind aiHubChatArtifactKind, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata) {

        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(chatId);
        aiHubChatArtifact.setKind(aiHubChatArtifactKind);
        aiHubChatArtifact.setArtifactId(artifactId);
        aiHubChatArtifact.setArtifactName(artifactName);
        aiHubChatArtifact.setCreatedAt(LocalDateTime.now(clock));

        if (metadata != null && !metadata.isEmpty()) {
            aiHubChatArtifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        }

        return aiHubChatArtifact;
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
            .filter(aiHubChatArtifact -> !isWorkflowArtifact(aiHubChatArtifact)
                || existingWorkflowIds.contains(aiHubChatArtifact.getArtifactId()))
            .toList();
    }

    private static boolean isWorkflowArtifact(AiHubChatArtifact aiHubChatArtifact) {
        AiHubChatArtifactKind aiHubChatArtifactKind = aiHubChatArtifact.getKind();

        return aiHubChatArtifactKind.isWorkflow();
    }

    private static List<Integer> toOrdinals(Set<AiHubChatArtifactKind> kinds) {
        return kinds.stream()
            .map(AiHubChatArtifactKind::ordinal)
            .toList();
    }
}
