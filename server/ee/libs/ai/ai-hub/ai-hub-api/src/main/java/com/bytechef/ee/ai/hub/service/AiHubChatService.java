/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatParticipation;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatService {

    void appendToolApprovalNotice(AiHubToolApproval aiHubToolApproval);

    AiHubChat create(long workspaceId, long userId, int environment, String threadId);

    AiHubChat createWorkflowChat(
        long workspaceId, long userId, int environment, String workflowExecutionId, @Nullable String title);

    int bulkArchiveWorkflowChatAiHubChats(long workspaceId, long userId, int environment);

    boolean cancelWorkflowChatTurn(long chatId, long workspaceId);

    Optional<AiHubChat> fetchChat(long chatId);

    Set<Long> filterWorkspaceChatIds(long workspaceId, Collection<Long> chatIds);

    List<AiHubChat> getSharedChats(long workspaceId, long userId, int environment, Collection<Long> grantedChatIds);

    List<AiHubChat> list(long workspaceId, long userId, int environment, AiHubChatStatus status);

    List<AiHubChatMessage> loadMessages(long chatId, long workspaceId);

    AiHubChat patch(long chatId, long workspaceId, AiHubChatPatch aiHubChatPatch);

    void delete(long chatId, long workspaceId);

    OptionalInt truncateMessages(
        long chatId, long workspaceId, String messageId, boolean keepMessage);

    OptionalInt truncateOwnMessages(
        long chatId, long workspaceId, String messageId, boolean keepMessage, long authorUserId);

    boolean containsActiveToolCall(
        String threadId, @Nullable String toolCallId, String toolName, String arguments);

    boolean cancelAiHubRun(long chatId, long workspaceId, @Nullable String runId);

    Optional<AiHubChat> findByThreadId(String threadId);

    Optional<AiHubChat> findNotDeletedByThreadId(String threadId);

    Optional<AiHubChat> findByThreadIdAndUserId(String threadId, long userId);

    String getThreadId(long chatId);

    AiHubChat getChat(long chatId, long workspaceId);

    long getEventVersion(String threadId);

    void recordTurn(long chatId, @Nullable String lastPreview);

    List<Long> unshareUserChats(long workspaceId, long userId);

    AiHubChat updateSharing(
        long chatId, long workspaceId, ResourceVisibility visibility, AiHubChatParticipation participation);

    record AiHubChatPatch(
        @Nullable String title,
        @Nullable String lastPreview,
        @Nullable AiHubChatStatus status) {

        public AiHubChatPatch {
            if (title == null && lastPreview == null && status == null) {
                throw new IllegalArgumentException(
                    "AiHubChatPatch requires at least one of title, lastPreview, status");
            }
        }
    }

    record AiHubChatMessage(
        String id, String role, String content, Instant timestamp, @Nullable String toolEventsJson,
        @Nullable String referencedResourcesJson, @Nullable Long authorUserId, boolean systemMessage) {

        public AiHubChatMessage(
            String id, String role, String content, Instant timestamp, @Nullable String toolEventsJson) {

            this(id, role, content, timestamp, toolEventsJson, null, null, false);
        }
    }
}
