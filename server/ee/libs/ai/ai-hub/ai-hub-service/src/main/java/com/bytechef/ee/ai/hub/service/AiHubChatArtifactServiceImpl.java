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
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.platform.data.table.configuration.domain.DataTable;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    private final AiHubChatAccessService aiHubChatAccessService;
    private final AiHubChatArtifactRepository aiHubChatArtifactRepository;
    private final AiHubChatService aiHubChatService;
    private final Clock clock;
    private final DataTableService dataTableService;
    private final JsonMapper jsonMapper;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubChatArtifactServiceImpl(
        AiHubChatAccessService aiHubChatAccessService, AiHubChatArtifactRepository aiHubChatArtifactRepository,
        AiHubChatService aiHubChatService, DataTableService dataTableService, JsonMapper jsonMapper,
        ProjectWorkflowService projectWorkflowService) {

        this.aiHubChatAccessService = aiHubChatAccessService;
        this.aiHubChatArtifactRepository = aiHubChatArtifactRepository;
        this.aiHubChatService = aiHubChatService;
        this.clock = Clock.systemUTC();
        this.dataTableService = dataTableService;
        this.jsonMapper = jsonMapper;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public void record(
        String threadId, long userId, AiHubChatArtifactType aiHubChatArtifactType,
        AiHubChatArtifactAction aiHubChatArtifactAction, String artifactId, String artifactName,
        @Nullable Map<String, Object> metadata) {

        Optional<AiHubChat> chatOptional = aiHubChatAccessService.fetchParticipantChat(threadId, userId);

        if (chatOptional.isEmpty()) {
            log.warn(
                "No chat found for threadId={} userId={} type={} action={} artifactId={} artifactName={}; " +
                    "DROPPING artifact record. The underlying mutation has already committed; the user will not " +
                    "see an undo entry for it.",
                threadId, userId, aiHubChatArtifactType, aiHubChatArtifactAction, artifactId, artifactName);

            return;
        }

        AiHubChat aiHubChat = chatOptional.get();

        saveArtifact(
            aiHubChat.getId(), aiHubChatArtifactType, aiHubChatArtifactAction, artifactId, artifactName, metadata);
    }

    @Override
    public void recordWorkflowArtifact(
        String threadId, @Nullable Long userId, AiHubChatArtifactAction aiHubChatArtifactAction,
        String workflowId, long projectId, @Nullable Long projectWorkflowId, String workflowName) {

        if (userId == null) {
            log.warn(
                "recordWorkflowArtifact called without a bound userId; skipping (threadId={}, workflowId={}). "
                    + "The persist has already committed; the user will not see an artifact for it.",
                threadId, workflowId);

            return;
        }

        Optional<AiHubChat> chatOptional = aiHubChatAccessService.fetchParticipantChat(threadId, userId);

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

        saveArtifact(
            aiHubChat.getId(), AiHubChatArtifactType.WORKFLOW, aiHubChatArtifactAction, workflowId, workflowName,
            metadata);
    }

    @Override
    public void recordThreadReference(
        String threadId, long userId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName) {

        Optional<AiHubChat> chatOptional = aiHubChatAccessService.fetchParticipantChat(threadId, userId);

        if (chatOptional.isEmpty()) {
            return;
        }

        AiHubChat aiHubChat = chatOptional.get();

        recordReference(
            aiHubChat.getId(), Objects.requireNonNull(aiHubChat.getWorkspaceId()), aiHubChatArtifactType, artifactId,
            artifactName, null);
    }

    @Override
    public AiHubChatArtifact recordReference(
        long chatId, long workspaceId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId,
        String artifactName, @Nullable Map<String, Object> metadata) {

        aiHubChatService.getChat(chatId, workspaceId);

        Optional<AiHubChatArtifact> existingOptional = findExistingArtifact(
            chatId, aiHubChatArtifactType, artifactId);

        if (existingOptional.isPresent()) {
            return existingOptional.get();
        }

        return aiHubChatArtifactRepository.save(
            createArtifact(
                chatId, aiHubChatArtifactType, AiHubChatArtifactAction.REFERENCED, artifactId, artifactName,
                metadata));
    }

    @Override
    public void delete(long artifactId, long workspaceId) {
        Optional<AiHubChatArtifact> artifactOptional = aiHubChatArtifactRepository.findById(artifactId);

        if (artifactOptional.isEmpty()) {
            return;
        }

        AiHubChatArtifact aiHubChatArtifact = artifactOptional.get();

        aiHubChatService.getChat(aiHubChatArtifact.getChatId(), workspaceId);

        aiHubChatArtifactRepository.deleteById(artifactId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiHubChatArtifact> listByChat(long chatId, long workspaceId) {
        aiHubChatService.getChat(chatId, workspaceId);

        List<AiHubChatArtifact> artifacts = aiHubChatArtifactRepository.findByChatIdOrderByCreatedAtDesc(
            chatId, Limit.of(LIST_LIMIT));

        return withoutDeletedDataTables(withoutDeletedWorkflows(artifacts), workspaceId);
    }

    private void saveArtifact(
        long chatId, AiHubChatArtifactType aiHubChatArtifactType, AiHubChatArtifactAction aiHubChatArtifactAction,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata) {

        Optional<AiHubChatArtifact> existingOptional = findExistingArtifact(
            chatId, aiHubChatArtifactType, artifactId);

        if (existingOptional.isEmpty()) {
            aiHubChatArtifactRepository.save(
                createArtifact(
                    chatId, aiHubChatArtifactType, aiHubChatArtifactAction, artifactId, artifactName, metadata));

            return;
        }

        AiHubChatArtifact aiHubChatArtifact = existingOptional.get();

        if (aiHubChatArtifact.getAction() == AiHubChatArtifactAction.REFERENCED) {
            aiHubChatArtifact.setAction(aiHubChatArtifactAction);
        }

        aiHubChatArtifact.setArtifactName(artifactName);

        if (metadata != null && !metadata.isEmpty()) {
            aiHubChatArtifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        }

        aiHubChatArtifactRepository.save(aiHubChatArtifact);
    }

    private AiHubChatArtifact createArtifact(
        long chatId, AiHubChatArtifactType aiHubChatArtifactType, AiHubChatArtifactAction aiHubChatArtifactAction,
        String artifactId, String artifactName, @Nullable Map<String, Object> metadata) {

        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(chatId);
        aiHubChatArtifact.setType(aiHubChatArtifactType);
        aiHubChatArtifact.setAction(aiHubChatArtifactAction);
        aiHubChatArtifact.setArtifactId(artifactId);
        aiHubChatArtifact.setArtifactName(artifactName);
        aiHubChatArtifact.setCreatedAt(LocalDateTime.now(clock));

        if (metadata != null && !metadata.isEmpty()) {
            aiHubChatArtifact.setMetadataJson(jsonMapper.writeValueAsString(metadata));
        }

        return aiHubChatArtifact;
    }

    private Optional<AiHubChatArtifact> findExistingArtifact(
        long chatId, AiHubChatArtifactType aiHubChatArtifactType, String artifactId) {

        Optional<AiHubChatArtifact> artifactOptional = aiHubChatArtifactRepository
            .findFirstByChatIdAndTypeAndArtifactId(chatId, aiHubChatArtifactType.ordinal(), artifactId);

        if (artifactOptional.isPresent()) {
            return artifactOptional;
        }

        return switch (aiHubChatArtifactType) {
            case BINARY_FILE -> aiHubChatArtifactRepository.findFirstByChatIdAndTypeAndArtifactId(
                chatId, AiHubChatArtifactType.FILE.ordinal(), artifactId);
            case FILE -> aiHubChatArtifactRepository.findFirstByChatIdAndTypeAndArtifactId(
                chatId, AiHubChatArtifactType.BINARY_FILE.ordinal(), artifactId);
            default -> Optional.empty();
        };
    }

    private List<AiHubChatArtifact> withoutDeletedDataTables(List<AiHubChatArtifact> artifacts, long workspaceId) {
        boolean hasDataTableArtifacts = artifacts.stream()
            .anyMatch(AiHubChatArtifactServiceImpl::isDataTableArtifact);

        if (!hasDataTableArtifacts) {
            return artifacts;
        }

        List<DataTable> dataTables = dataTableService.getWorkspaceDataTables(workspaceId);

        Set<String> existingDataTableIds = dataTables.stream()
            .map(dataTable -> String.valueOf(dataTable.getId()))
            .collect(Collectors.toSet());

        return artifacts.stream()
            .filter(aiHubChatArtifact -> !isDataTableArtifact(aiHubChatArtifact)
                || existingDataTableIds.contains(aiHubChatArtifact.getArtifactId()))
            .toList();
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

    private static boolean isDataTableArtifact(AiHubChatArtifact aiHubChatArtifact) {
        return aiHubChatArtifact.getType() == AiHubChatArtifactType.DATA_TABLE;
    }

    private static boolean isWorkflowArtifact(AiHubChatArtifact aiHubChatArtifact) {
        return aiHubChatArtifact.getType() == AiHubChatArtifactType.WORKFLOW;
    }
}
