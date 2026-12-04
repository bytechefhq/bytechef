/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.chat;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatService {

    AiHubChat create(long workspaceId, long userId, int environment, String threadId);

    AiHubChat createWorkflowChat(
        long workspaceId, long userId, int environment, String workflowExecutionId, long projectDeploymentId,
        @Nullable String title);

    int bulkArchiveWorkflowChatAiHubChats(long workspaceId, long userId, int environment);

    boolean cancelWorkflowChatTurn(long chatId, long requesterWorkspaceId, long requesterUserId);

    List<AiHubChat> list(long workspaceId, long userId, int environment, @Nullable AiHubChatStatus status);

    List<AiHubChatMessage> loadMessages(long chatId, long requesterWorkspaceId, long requesterUserId);

    AiHubChat patch(long chatId, long requesterWorkspaceId, long requesterUserId, AiHubChatPatch chatPatch);

    void delete(long chatId, long requesterWorkspaceId, long requesterUserId);

    OptionalInt truncateMessages(
        long chatId, long requesterWorkspaceId, long requesterUserId, String messageId, boolean keepMessage);

    boolean containsActiveToolCall(
        String threadId, @Nullable String toolCallId, String toolName, String arguments);

    void appendAssistantMessage(long chatId, long requesterWorkspaceId, long requesterUserId, String content);

    boolean cancelAiHubRun(long chatId, long requesterWorkspaceId, long requesterUserId, @Nullable String runId);

    Optional<AiHubChat> findByThreadId(String threadId);

    Optional<AiHubChat> findNotDeletedByThreadId(String threadId);

    Optional<AiHubChat> findByThreadIdViewable(String threadId, long requesterUserId);

    Map<String, AiHubChat> findAllByThreadIdViewable(Collection<String> threadIds, long requesterUserId);

    long getWorkspaceId(long chatId);

    String getThreadId(long chatId);

    AiHubChat getById(long chatId, long requesterWorkspaceId, long requesterUserId);

    AiHubChat getViewable(long chatId, long requesterWorkspaceId, long requesterUserId);

    AiHubChat getManageable(long chatId, long requesterWorkspaceId, long requesterUserId);

    record AiHubChatPatch(
        @Nullable String title,
        @Nullable String lastPreview,
        @Nullable Integer messageCount,
        @Nullable AiHubChatStatus status) {

        public AiHubChatPatch {
            if (title == null && lastPreview == null && messageCount == null && status == null) {
                throw new IllegalArgumentException(
                    "AiHubChatPatch requires at least one of title, lastPreview, messageCount, status");
            }
        }
    }

    record AiHubChatMessage(
        String id, String role, String content, Instant timestamp, @Nullable String toolEventsJson) {

        public AiHubChatMessage(String id, String role, String content, Instant timestamp) {
            this(id, role, content, timestamp, null);
        }
    }
}
